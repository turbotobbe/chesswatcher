---
okf_version: "0.3"
title: Chesswatcher knowledge
description: What we know about reading a chess position from a photo.
---

## Paper

- [Determining chess game state from an image](paper/overview.md) - What the paper does and its three-stage pipeline.
- [Rendered training data](paper/synthetic-dataset.md) - 4,888 positions rendered in 3D with automatic labels.
- [Finding the board](paper/board-localisation.md) - Edges, lines, clustering and RANSAC give the four corners.
- [Empty or occupied](paper/occupancy-classification.md) - ResNet18 on square crops with surrounding context, 99.96 % in validation.
- [Which piece](paper/piece-classification.md) - InceptionV3 on tall crops that follow the perspective, 12 classes.
- [Adapting to a new chess set](paper/transfer-learning.md) - Fine-tuning from two photos of the starting position.
- [Accuracy and speed](paper/results.md) - Rendered test set, real chess set before and after fine-tuning, and timings.

## Code

- [chesscog](code/repository.md) - Official Python and PyTorch code, MIT licence, with downloadable trained models.
- [Reusing chesscog on a phone](code/reuse-on-android.md) - What can be carried over, what must be rewritten, and code details to watch.

## Project

- [What this means for Chesswatcher](project/chesswatcher.md) - How the paper compares with what we want, and the open decisions.
