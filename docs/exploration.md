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

## Phone photos of 28 December

Six photos of the starting position, camera at the side: the model read 1 to 19 squares wrong
per photo, mostly pieces seen as empty. Its answers on the phone matched Python's, so the model
is the limit, not the app.

## Comparing pictures instead (built 28 December)

On 50 recorded moves: model alone 36 right, picture difference alone 34, both together 47, and
49 after allowing for pieces leaning into the squares behind them. Real moves changed their
squares at least six times more than pictures with no move did.
