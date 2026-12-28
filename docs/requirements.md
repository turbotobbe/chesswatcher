# Requirements: MVP proof of concept

## Purpose

Find out whether the chesscog pretrained occupancy model works on a phone, with a real board.

## The app

- Full-screen camera view.
- Setup: tap the four board corners; the grid snaps to the real board; corners can be dragged.
- A reset button that starts the setup again.
- A button with a camera icon that takes a photo.
- The camera mostly stands at the side of the board; snapping works from any side.
- A bug button shows the reading as a board with discs; squares are corrected by tapping, saved,
  and sent as a zip for testing.
- From the photo, work out which of the 64 squares are occupied, on the phone.

Nothing else: no piece types, no game following, no saving or export.

## Model

The pretrained occupancy classifier (ResNet18, MIT licence) as published by the author,
without fine-tuning. See [occupancy classification](../knowledge/paper/occupancy-classification.md).

## Decided

- **Finding the board:** tapping with auto-snap, as in the earlier app. The paper's
  [automatic finder](../knowledge/paper/board-localisation.md) is not used.
- **Showing the result:** occupied squares are marked on the photo.

## Not decided

Development process, later features and timeline.
