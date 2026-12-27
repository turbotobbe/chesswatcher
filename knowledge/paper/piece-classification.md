---
type: Method
title: Which piece
description: InceptionV3 on tall crops that follow the perspective, 12 classes.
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

# Which piece

The crop is taller and wider than the square, because a standing piece leans in the warped
view.[^thesis] In the code, with 50 px squares:[^code]

- Height above the square: from 1 square (nearest row) to 3 squares (farthest row).
- Width: extended to the left for the left four columns and to the right for the right four,
  by 0.25 square next to the middle and 1 square at the edge.
- Left-half crops are mirrored, so the piece's own square is always bottom left.
- The crop is padded to a fixed 100 x 200 px canvas.

"Nearest" and "left" are as seen by the camera, so the method assumes the camera is at a
**player's side**, and it must be told which one (`--white` or `--black`).[^code]

**InceptionV3** was chosen (no validation errors). VGG made 2, ResNet 3, AlexNet 31, the two
small networks about 97.[^paper] ResNet18 is under half InceptionV3's size (11 M against 24 M
parameters) with 99.91 % accuracy.[^code]

[^paper]: Wölflein & Arandjelović, Determining Chess Game State From an Image, J. Imaging 7(6):94, 2021 (CC BY 4.0)
[^thesis]: Georg Wölflein's thesis, LaTeX source of the longer account of the same work
[^code]: chesscog source code and result files, MIT licence, commit 4e9c22d
