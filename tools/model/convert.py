"""Turns chesscog's published occupancy classifier (a pickled PyTorch ResNet18) into ONNX.

Needs only numpy. The pickle is read with every class replaced by an empty stand-in, so
nothing from the downloaded file is executed.

    python3 convert.py ResNet.pt occupancy.onnx
"""
import io
import pickle
import struct
import sys
import zipfile

import numpy as np


class Stub:
    def __init__(self, *args):
        self.args = args

    def __setstate__(self, state):
        self.__dict__.update(state)


def rebuild_tensor(storage, offset, size, stride, *_):
    if not size:
        return storage[offset]
    return np.lib.stride_tricks.as_strided(
        storage[offset:], size, [s * storage.itemsize for s in stride]).copy()


def load_model(path):
    archive = zipfile.ZipFile(path)
    root = archive.namelist()[0].split("/")[0]

    class Reader(pickle.Unpickler):
        def find_class(self, module, name):
            if name == "_rebuild_tensor_v2":
                return rebuild_tensor
            if name == "_rebuild_parameter":
                return lambda data, *_: data
            if name == "OrderedDict":
                return dict
            if name == "set":
                return set
            if name in ("FloatStorage", "LongStorage"):
                return np.float32 if name == "FloatStorage" else np.int64
            return type(name, (Stub,), {})

        def persistent_load(self, pid):
            _, dtype, key, _, count = pid
            return np.frombuffer(archive.read(f"{root}/data/{key}"), dtype=dtype, count=count)

    return Reader(io.BytesIO(archive.read(f"{root}/data.pkl"))).load()


# --- Just enough of the protocol buffer format to write an ONNX file ---

def varint(n):
    out = b""
    while True:
        n, low = n >> 7, n & 127
        out += bytes([low | (128 if n else 0)])
        if not n:
            return out


def number(field, value):
    return varint(field << 3) + varint(value)


def blob(field, value):
    if isinstance(value, str):
        value = value.encode()
    return varint(field << 3 | 2) + varint(len(value)) + value


def attribute(name, value):
    if isinstance(value, float):
        return blob(1, name) + varint(2 << 3 | 5) + struct.pack("<f", value) + number(20, 1)
    if isinstance(value, int):
        return blob(1, name) + number(3, value) + number(20, 2)
    return blob(1, name) + b"".join(number(8, v) for v in value) + number(20, 7)


def value_info(name, shape):
    dims = b"".join(
        blob(1, blob(2, d) if isinstance(d, str) else number(1, d)) for d in shape)
    return blob(1, name) + blob(2, blob(1, number(1, 1) + blob(2, dims)))


class Graph:
    def __init__(self):
        self.nodes, self.weights, self.count = [], [], 0

    def weight(self, array):
        self.count += 1
        name = f"w{self.count}"
        array = np.ascontiguousarray(array, dtype=np.float32)
        self.weights.append(b"".join(number(1, d) for d in array.shape) + number(2, 1)
                            + blob(8, name) + blob(9, array.tobytes()))
        return name

    def node(self, op, inputs, output=None, **attributes):
        self.count += 1
        output = output or f"n{self.count}"
        self.nodes.append(b"".join(blob(1, i) for i in inputs) + blob(2, output) + blob(4, op)
                          + b"".join(blob(5, attribute(k, v)) for k, v in attributes.items()))
        return output


def pair(v):
    return list(v) if isinstance(v, (tuple, list)) else [v, v]


def export(model):
    net = model._modules["model"]._modules
    g = Graph()

    def conv(x, m):
        pad = pair(m.padding)
        return g.node("Conv", [x, g.weight(m._parameters["weight"])], kernel_shape=pair(m.kernel_size),
                      strides=pair(m.stride), pads=pad + pad)

    def norm(x, m):
        inputs = [x] + [g.weight(m._parameters[k]) for k in ("weight", "bias")] \
            + [g.weight(m._buffers[k]) for k in ("running_mean", "running_var")]
        return g.node("BatchNormalization", inputs, epsilon=float(m.eps))

    x = g.node("Relu", [norm(conv("squares", net["conv1"]), net["bn1"])])
    x = g.node("MaxPool", [x], kernel_shape=[3, 3], strides=[2, 2], pads=[1, 1, 1, 1])
    for layer in ("layer1", "layer2", "layer3", "layer4"):
        for block in net[layer]._modules.values():
            b = block._modules
            y = g.node("Relu", [norm(conv(x, b["conv1"]), b["bn1"])])
            y = norm(conv(y, b["conv2"]), b["bn2"])
            if b.get("downsample") is not None:
                down = b["downsample"]._modules
                x = norm(conv(x, down["0"]), down["1"])
            x = g.node("Relu", [g.node("Add", [y, x])])
    x = g.node("Flatten", [g.node("GlobalAveragePool", [x])])
    fc = net["fc"]._parameters
    g.node("Gemm", [x, g.weight(fc["weight"]), g.weight(fc["bias"])], "scores", transB=1)

    graph = (b"".join(blob(1, n) for n in g.nodes) + blob(2, "occupancy")
             + b"".join(blob(5, w) for w in g.weights)
             + blob(11, value_info("squares", ["n", 3, 100, 100]))
             + blob(12, value_info("scores", ["n", 2])))
    return number(1, 7) + blob(8, blob(1, "") + number(2, 13)) + blob(7, graph)


if __name__ == "__main__":
    source, target = sys.argv[1:]
    data = export(load_model(source))
    with open(target, "wb") as out:
        out.write(data)
    print(f"wrote {target}, {len(data)} bytes")
