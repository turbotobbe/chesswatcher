---
type: Code Repository
title: chesscog
description: Official Python and PyTorch code, MIT licence, with downloadable trained models.
status: draft
generated: { by: claude-code/claude-sonnet-5-6, at: "2026-12-27T22:04:48Z" }
sources:
  - id: code
    resource: https://github.com/georgw777/chesscog/tree/4e9c22d76c75615d4e9a4cd567679f4caa00dec7
    title: "chesscog source code and result files, MIT licence, commit 4e9c22d"
---

# chesscog

MIT licence: may be used and changed if the copyright notice is kept.[^code]

| Folder | Holds |
| --- | --- |
| `chesscog/corner_detection` | [board finding](../paper/board-localisation.md) |
| `chesscog/occupancy_classifier` | crops, models, training |
| `chesscog/piece_classifier` | crops, models, training |
| `chesscog/transfer_learning` | [fine-tuning](../paper/transfer-learning.md) |
| `chesscog/recognition` | the whole pipeline, photo to FEN |
| `config` | all settings |
| `results` | per-board result files |

Trained models are release downloads:

- [occupancy, rendered data](https://github.com/georg-wolflein/chesscog/releases/download/0.1.0/occupancy_classifier.zip)
- [pieces, rendered data](https://github.com/georg-wolflein/chesscog/releases/download/0.1.0/piece_classifier.zip)
- [both, fine-tuned to the author's real set](https://github.com/georg-wolflein/chesscog/releases/download/0.2.7/transfer_learning_models.zip) (about 132 MB)

It depends on PyTorch 1.9, torchvision 0.10, OpenCV, scikit-learn and the author's `recap`
configuration library. Python 3.8 to 3.10. Last commit January 2025. Nothing has been run by us.

[^code]: chesscog source code and result files, MIT licence, commit 4e9c22d
