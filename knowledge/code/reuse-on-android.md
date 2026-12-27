---
type: Analysis
title: Reusing chesscog on a phone
description: What can be carried over, what must be rewritten, and code details to watch.
status: draft
generated: { by: claude-code/claude-sonnet-5-6, at: "2026-12-27T22:04:48Z" }
sources:
  - id: code
    resource: https://github.com/georgw777/chesscog/tree/4e9c22d76c75615d4e9a4cd567679f4caa00dec7
    title: "chesscog source code and result files, MIT licence, commit 4e9c22d"
---

# Reusing chesscog on a phone

This is our reading of the code, not something the authors claim. None of it is tested.[^code]

| Part | On Android |
| --- | --- |
| Trained networks | Can likely be exported from PyTorch (ONNX or ExecuTorch) and run as they are |
| Crop geometry | Small, rewrite in Kotlin and keep the numbers identical |
| Normalisation | Keep ImageNet mean and deviation |
| Corner finding | Rewrite using OpenCV for Android; clustering steps need their own code. Or let the user tap corners |
| Fine-tuning | The open problem: designed for a GPU |

Details to watch:

- `sort_corner_points` and the `--white` / `--black` flag fix the orientation; a camera at the
  side of the board needs the warped image turned first.
- `_quantize_points` filters rows with `xmin`/`xmax` where `ymin`/`ymax` looks intended.
- `_classify_occupancy` always runs on all 64 squares; pieces only on occupied ones.

[^code]: chesscog source code and result files, MIT licence, commit 4e9c22d
