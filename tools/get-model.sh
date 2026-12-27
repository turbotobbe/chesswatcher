#!/bin/sh
# Downloads chesscog's pretrained occupancy classifier (MIT, (c) Georg Wölflein) and converts it.
set -e
dir=$(mktemp -d)
curl -sSfL -o "$dir/model.zip" https://github.com/georg-wolflein/chesscog/releases/download/0.1.0/occupancy_classifier.zip
unzip -q "$dir/model.zip" ResNet.pt -d "$dir"
echo "3bacbf8ac88b0bfd15e7b4806e8c0b2bc5de7f903fe133fdb34cd1d7094ad64b  $dir/ResNet.pt" | sha256sum -c -
mkdir -p app/src/main/assets
python3 tools/model/convert.py "$dir/ResNet.pt" app/src/main/assets/occupancy.onnx
rm -rf "$dir"
