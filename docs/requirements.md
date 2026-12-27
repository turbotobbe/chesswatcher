# Requirements: MVP proof of concept

## Purpose

Find out whether the chesscog pretrained occupancy model works on a phone, with a real board.

## The app

- Full-screen camera view.
- One button, with a camera icon, that takes a photo.
- From the photo, work out which of the 64 squares are occupied, on the phone.

Nothing else: no piece types, no game following, no saving or export.

## Model

The pretrained occupancy classifier (ResNet18, MIT licence) as published by the author,
without fine-tuning. See [occupancy classification](../knowledge/paper/occupancy-classification.md).

## Open

- **Finding the board.** The model needs the four board corners. Either tap them on the photo
  (simple, proposed) or port the paper's [automatic finder](../knowledge/paper/board-localisation.md).
- **Showing the result.** Proposed: mark the occupied squares on the photo.

## Not decided

Development process, later features and timeline.
