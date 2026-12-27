---
type: Method
title: Empty or occupied
description: ResNet18 on square crops with surrounding context, 99.96 % in validation.
status: draft
generated: { by: claude-code/claude-sonnet-5-6, at: "2026-12-27T22:04:48Z" }
sources:
  - id: paper
    resource: https://doi.org/10.3390/jimaging7060094
    title: "Wölflein & Arandjelović, Determining Chess Game State From an Image, J. Imaging 7(6):94, 2021 (CC BY 4.0)"
  - id: thesis
    resource: https://github.com/georg-wolflein/chesscog-report
    title: "Georg Wölflein's thesis, LaTeX source of the longer account of the same work"
  - id: code
    resource: https://github.com/georgw777/chesscog/tree/4e9c22d76c75615d4e9a4cd567679f4caa00dec7
    title: "chesscog source code and result files, MIT licence, commit 4e9c22d"
---

# Empty or occupied

The board is warped to a top-down view with 50 px squares. Each crop is the square enlarged by
50 % on every side (100 x 100 px).[^code] The extra context helped every model tested.[^thesis]

Why a separate step: without it, many empty squares were read as pieces, because a tall crop
of an empty square can contain the neighbour's piece.[^thesis]

Six small networks and three ImageNet-pretrained ones were compared. **ResNet** won with
99.96 % validation accuracy (4 errors). The best small network reached 99.71 %.[^paper]

Pretrained training: 1 epoch on the new last layer (learning rate 0.001), then 2 epochs on
all layers (0.0001), Adam.

[^paper]: Wölflein & Arandjelović, Determining Chess Game State From an Image, J. Imaging 7(6):94, 2021 (CC BY 4.0)
[^thesis]: Georg Wölflein's thesis, LaTeX source of the longer account of the same work
[^code]: chesscog source code and result files, MIT licence, commit 4e9c22d
