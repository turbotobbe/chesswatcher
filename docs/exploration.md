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
  there). Not yet tried on a real phone.
- See [reusing chesscog on a phone](../knowledge/code/reuse-on-android.md).
