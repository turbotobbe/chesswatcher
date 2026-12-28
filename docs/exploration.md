# Exploration

## Why the occupancy model first

On the author's real chess set, which the model had not been trained on, occupancy was
**99.88 %** correct per square without any fine-tuning. Piece type was only 85.52 %.
See [results](../knowledge/paper/results.md). That is one set and 27 photos.

## What the proof of concept has to show

1. The PyTorch model can be converted to run on Android.
2. The crops made on the phone match the ones made in Python.
3. The accuracy holds with our board, set and light.

## Known so far

- The published occupancy model is a 42 MB download.
- It was trained on camera views from a player's side, 45 to 60 degrees up.
- The occupancy model, converted to ONNX, gave the same output as a separate numpy
  calculation of the network (random input, largest difference 0.000003).
- On one photo of our own board it read all 64 squares correctly (corners marked by hand).
  The app's own Kotlin cropping, with snapped corners, gave the same 64 answers on that photo.
- The app runs on an Android emulator: corners, photo and model all work (3.5 s per photo
  there). Not yet tried on a real phone at that point.
- First try on a phone (27 Dec): many squares were wrong, for example a dark pawn behind a
  dark bishop, and a light pawn on a light square.

## Using the game to correct the reading (idea, not built)

The starting position is known and each turn allows only a few dozen legal moves. Pick the legal
move whose expected occupancy fits the model's probabilities best, instead of trusting single
squares. Captures can be ambiguous from occupancy alone (the target stays occupied), so the
look of the target square is needed too. The app on `master` already matches changes against
legal moves.
- See [reusing chesscog on a phone](../knowledge/code/reuse-on-android.md).
