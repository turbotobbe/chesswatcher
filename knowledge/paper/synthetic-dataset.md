---
type: Dataset
title: Rendered training data
description: 4,888 positions rendered in 3D with automatic labels.
status: draft
generated: { by: claude-code/claude-sonnet-5-6, at: "2026-12-27T22:04:48Z" }
sources:
  - id: thesis
    resource: https://github.com/georg-wolflein/chesscog-report
    title: "Georg Wölflein's thesis, LaTeX source of the longer account of the same work"
  - id: paper
    resource: https://doi.org/10.3390/jimaging7060094
    title: "Wölflein & Arandjelović, Determining Chess Game State From an Image, J. Imaging 7(6):94, 2021 (CC BY 4.0)"
---

# Rendered training data

- **Positions:** 2 % of the positions in 2,851 games by Magnus Carlsen, duplicates removed: 4,888.[^thesis]
- **Split:** 90 % training, 3 % validation, 7 % test (4,400 / 146 / 342 images).[^paper]
- **Pieces:** random rotation, and a random offset from the square's centre (normal, variance 0.1 square units).
- **Camera:** behind the player to move, **45 to 60 degrees** above the board, 11 square widths
  from its centre, with a sideways jitter (standard deviation 0.8).
- **Light:** either a flash at the camera, or two spotlights at random places.
- **Labels:** FEN, the four board corners and piece bounding boxes, exported with each render.

The data set is published at https://doi.org/10.17605/OSF.IO/XF3KA.

[^thesis]: Georg Wölflein's thesis, LaTeX source of the longer account of the same work
[^paper]: Wölflein & Arandjelović, Determining Chess Game State From an Image, J. Imaging 7(6):94, 2021 (CC BY 4.0)
