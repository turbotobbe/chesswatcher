# Requirements: game recorder

## Purpose

Record an over-the-board game with an Android phone and get it in chess notation.

## The app

- Full-screen camera view; setup by tapping the four board corners, with auto-snap and reset.
- All pieces are on the board at the start. The user presses the camera button for the
  starting position and after every move.
- The move is found by comparing the last two pictures, with the model's help. Only one or two
  pieces moving (castling) and captures are considered; no move rules.
- A bug button shows a board with discs to correct; the game is updated to match.
- A done button gives the notation, to copy, share or send to Lichess.
- The camera mostly stands at the side of the board.

## Model

The pretrained occupancy classifier (ResNet18, MIT licence) as published by the author,
without fine-tuning. See [occupancy classification](../knowledge/paper/occupancy-classification.md).

## Not decided

Development process, later features and timeline.
