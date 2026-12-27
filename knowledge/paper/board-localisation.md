---
type: Method
title: Finding the board
description: Edges, lines, clustering and RANSAC give the four corners.
status: draft
generated: { by: claude-code/claude-sonnet-5-6, at: "2026-12-27T22:04:48Z" }
sources:
  - id: paper
    resource: https://doi.org/10.3390/jimaging7060094
    title: "Wölflein & Arandjelović, Determining Chess Game State From an Image, J. Imaging 7(6):94, 2021 (CC BY 4.0)"
  - id: code
    resource: https://github.com/georgw777/chesscog/tree/4e9c22d76c75615d4e9a4cd567679f4caa00dec7
    title: "chesscog source code and result files, MIT licence, commit 4e9c22d"
---

# Finding the board

The image is resized to 1200 px wide.[^code]

1. Greyscale, then Canny edges (thresholds 90 and 400).
2. Hough lines (threshold 150). The code also drops lines more than 30 degrees from
   horizontal or vertical. More than 400 lines counts as failure.
3. Agglomerative clustering by angle splits them into horizontal and vertical.
4. Near-duplicates are merged: DBSCAN on where they cross the mean perpendicular line.
5. RANSAC: pick two horizontal and two vertical lines, compute the homography, and count the
   crossings that land on an integer grid (square spans of 1 to 8 are tried).
6. Refit the homography on all inliers.
7. If fewer than nine lines were found each way, add rows or columns on whichever side has
   the stronger edges until the board is 8 x 8.

A corner is correct within 1 % of the image width. The paper reports 13 failures in 4,400
training images, none in validation, and 99.71 % on the test set.[^paper]

[^paper]: Wölflein & Arandjelović, Determining Chess Game State From an Image, J. Imaging 7(6):94, 2021 (CC BY 4.0)
[^code]: chesscog source code and result files, MIT licence, commit 4e9c22d
