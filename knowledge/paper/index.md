# Paper

- [Determining chess game state from an image](overview.md) - What the paper does and its three-stage pipeline.
- [Rendered training data](synthetic-dataset.md) - 4,888 positions rendered in 3D with automatic labels.
- [Finding the board](board-localisation.md) - Edges, lines, clustering and RANSAC give the four corners.
- [Empty or occupied](occupancy-classification.md) - ResNet18 on square crops with surrounding context, 99.96 % in validation.
- [Which piece](piece-classification.md) - InceptionV3 on tall crops that follow the perspective, 12 classes.
- [Adapting to a new chess set](transfer-learning.md) - Fine-tuning from two photos of the starting position.
- [Accuracy and speed](results.md) - Rendered test set, real chess set before and after fine-tuning, and timings.
