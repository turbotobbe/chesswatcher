# Exploration (27 December 2026)

## The key finding

Learning one set from its starting position has been done. The chesscog paper fine-tuned on
**two photos** of the starting position of a new set and reached **99.83 % per square**
(89 % of 27 test boards fully correct, the rest one mistake).
https://arxiv.org/pdf/2104.14963 and https://github.com/georgw777/chesscog (MIT licence). Details are in [the knowledge folder](../knowledge/index.md).
That training was not done on a phone, and its set and camera angles differ from ours.

## Design that follows

- **Scan:** many frames from around the board. The board grid gives each frame's viewpoint,
  so every piece can be cut out and labelled automatically.
- **Recognise per square:** once the corners are known, the app only has to say what stands
  on each square. A small classifier is enough; a YOLO detector is probably not needed.
- **Follow:** compare each still picture with what each legal move would look like.

## Ways to learn on the phone (to test, in this order)

1. Image embeddings and nearest neighbour. A ready-made network turns a cut-out into numbers;
   the scan supplies the examples. No training step.
   https://developers.google.com/edge/mediapipe/solutions/vision/image_embedder/android
2. Train only a small last layer on top of those numbers.
3. A 3D shape per piece type from the scan (turned wooden pieces are round, knights aside),
   compared with what the fixed camera sees. More work; keep in reserve.

ARCore can report the camera's position during the scan
(https://developers.google.com/ar/reference/java/com/google/ar/core/Camera), if the board
grid alone is not enough.

## Risks

- Pawns and bishops of the user's set look alike.
- Pieces hide each other when the fixed camera is low.
- Light changes between scan and game.
- A piece in mid-board is seen from an angle or in light the scan did not cover.

## Proposed steps

| Date | Step | Passes if |
| --- | --- | --- |
| Mon 28 Dec | Scan screen that saves labelled cut-outs | User scans the set |
| Tue 29 Dec | Recognition test on the user's set | Pieces named well enough to continue |
| Wed 30 Dec | Fixed-phone following | Moves appear during a game |
| Thu 31 Dec | PGN and test games | A full game with at most one correction |
| Fri 1 Jan | Buffer | |

The 29 December test decides whether this approach continues.
