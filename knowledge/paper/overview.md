---
type: Paper
title: Determining chess game state from an image
description: What the paper does and its three-stage pipeline.
status: draft
generated: { by: claude-code/claude-sonnet-5-6, at: "2026-12-27T22:04:48Z" }
sources:
  - id: paper
    resource: https://doi.org/10.3390/jimaging7060094
    title: "Wölflein & Arandjelović, Determining Chess Game State From an Image, J. Imaging 7(6):94, 2021 (CC BY 4.0)"
  - id: thesis
    resource: https://github.com/georg-wolflein/chesscog-report
    title: "Georg Wölflein's thesis, LaTeX source of the longer account of the same work"
---

# Determining chess game state from an image

Goal: turn **one photo** of a real board into a FEN position.[^paper]

Pipeline:

1. [Find the board](board-localisation.md): classic computer vision, no neural network.
2. [Is each square occupied?](occupancy-classification.md): a two-class network.
3. [Which piece is it?](piece-classification.md): a twelve-class network, run on occupied squares only.

The networks learn from [rendered 3D images](synthetic-dataset.md). A new real chess set needs
[fine-tuning on two photos](transfer-learning.md). Figures are in [results](results.md).

It does not follow a game: each photo is read on its own, with no memory of earlier positions
and no use of chess rules to correct the answer.[^thesis]

[^paper]: Wölflein & Arandjelović, Determining Chess Game State From an Image, J. Imaging 7(6):94, 2021 (CC BY 4.0)
[^thesis]: Georg Wölflein's thesis, LaTeX source of the longer account of the same work
