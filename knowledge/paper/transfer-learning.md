---
type: Method
title: Adapting to a new chess set
description: Fine-tuning from two photos of the starting position.
status: draft
generated: { by: claude-code/claude-sonnet-5-6, at: "2026-12-27T22:04:48Z" }
sources:
  - id: thesis
    resource: https://github.com/georg-wolflein/chesscog-report
    title: "Georg Wölflein's thesis, LaTeX source of the longer account of the same work"
  - id: paper
    resource: https://doi.org/10.3390/jimaging7060094
    title: "Wölflein & Arandjelović, Determining Chess Game State From an Image, J. Imaging 7(6):94, 2021 (CC BY 4.0)"
  - id: code
    resource: https://github.com/georgw777/chesscog/tree/4e9c22d76c75615d4e9a4cd567679f4caa00dec7
    title: "chesscog source code and result files, MIT licence, commit 4e9c22d"
---

# Adapting to a new chess set

**Input:** two photos of the starting position, one from each player's side, at 45 to 60
degrees. The position is known, so nothing is labelled by hand.[^thesis] That gives 128 square
samples and 64 piece samples (only 2 per king, 16 per pawn colour).

**Training:** first only the last layer (learning rate 0.001), then all layers (0.0001).
100 + 100 epochs for occupancy, 100 + 150 for pieces.[^code] The thesis says this takes a few
minutes **on a GPU**.[^thesis]

**Augmentation**, which matters a lot (boards read perfectly: 44 % without, 89 % with):[^thesis]

- shear between -0.1 and 0.25, keeping the bottom of the crop still (the biggest gain)
- scale 0.8 to 1.2
- shift -3 % to +10 %
- colour jitter (brightness, contrast, saturation, hue)

The corner finder needs no retraining.

[^thesis]: Georg Wölflein's thesis, LaTeX source of the longer account of the same work
[^paper]: Wölflein & Arandjelović, Determining Chess Game State From an Image, J. Imaging 7(6):94, 2021 (CC BY 4.0)
[^code]: chesscog source code and result files, MIT licence, commit 4e9c22d
