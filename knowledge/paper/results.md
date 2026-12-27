---
type: Results
title: Accuracy and speed
description: Rendered test set, real chess set before and after fine-tuning, and timings.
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

# Accuracy and speed

## Rendered test set (342 boards)

| Measure | Value |
| --- | --- |
| Boards fully correct | 93.86 % |
| Boards with at most one wrong square | 99.71 % |
| Wrong squares | 0.23 % |

With the corners found, the piece classifier made only 3 mistakes.[^thesis]

## A real, unseen chess set (27 photos of one game)[^thesis]

| Measure | No fine-tuning | Fine-tuned on 2 photos |
| --- | --- | --- |
| Wrong squares per board | 9.33 | 0.11 |
| Boards fully correct | 0 % | 88.89 % (24 of 27) |
| Occupancy accuracy | 99.88 % | 99.88 % |
| Piece accuracy | 85.52 % | 99.94 % |

**Occupancy carries over to a new set without any training. The pieces do not.**

This is one chess set, one game and 27 photos, taken from the player's side.

## Time per photo (means computed from the result files)[^code]

| Stage | With GPU | CPU only |
| --- | --- | --- |
| Find board | 0.13 s | 0.13 s |
| Occupancy | 0.05 s | 0.33 s |
| Pieces | 0.17 s | 1.65 s |

These are from a lab computer, not a phone.

[^paper]: Wölflein & Arandjelović, Determining Chess Game State From an Image, J. Imaging 7(6):94, 2021 (CC BY 4.0)
[^thesis]: Georg Wölflein's thesis, LaTeX source of the longer account of the same work
[^code]: chesscog source code and result files, MIT licence, commit 4e9c22d
