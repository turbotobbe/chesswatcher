# Exploration (27 December 2026)

## Questions to answer first

1. Can a detector trained on photos of the actual set name the pieces reliably?
2. How many photos does that take?
3. Is it fast enough on the phone?

## Found so far

- A ready-made small YOLO model (yamero999/chess-piece-detection-yolo11n, Apache-2.0 on its
  card) named only 7 of 32 pieces in one screenshot from the earlier app, most of them wrong.
  The way it was fed was not verified.
- https://huggingface.co/NAKSTStudio/yolov8m-chess-piece-detection : larger, AGPL-3.0, no accuracy figures.
- https://universe.roboflow.com/joseph-nelson/chess-pieces-new : public domain labelled photos,
  one camera angle, reports 98.9% mAP@50.
- https://arxiv.org/html/2608.30762v1 (ChessQueries): reads a whole board with a large model;
  99.2% of boards fully correct on its main real-photo set. Untested on phones.
- https://www.ultralytics.com/licensing : free use of YOLOv8/11 requires publishing the whole
  project under AGPL-3.0.
- 3D scanning with ARCore depth needs the phone to move; it looks poorly suited to a stand.
