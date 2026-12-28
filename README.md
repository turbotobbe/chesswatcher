# Chesswatcher

Read a chess position from a phone camera, building on the
[chesscog paper](https://doi.org/10.3390/jimaging7060094) and its
[pretrained models](https://github.com/georgw777/chesscog).

## MVP proof of concept

One thing only: **take a photo of a board and show which squares are occupied**, using the
pretrained model on the phone. See the [requirements](docs/requirements.md).

## Install

Open the latest run under [Actions](https://github.com/turbotobbe/chesswatcher/actions) on the
phone (branch `piece-recognition`), tap `board-squares.apk` under Artifacts and install it. It
installs as **Board squares**, next to the earlier app.

## Use

1. Put the phone on a stand, in landscape (see below).
2. Tap the four corners of the playing squares, not of the wooden frame. The grid snaps to the
   board. Drag a corner if it is off.
3. Press the camera button. Occupied squares are marked on the photo. Press again to go back.
4. The red button resets the corners.

## Collect test images

1. When you see an error, press the orange bug button (in live view it takes a new photo).
2. A board shows a disc on each square the model read as occupied. Tap the wrong squares to
   change them.
3. Press the blue save button.
4. Back in live view, the purple button packs the saved images into a zip in Downloads and
   offers to share it.

The zip holds each photo with its corners, the model's reading and the corrected answer. These
photos are not to be committed here; the repository is public.

## Build

GitHub Actions builds on every push: it downloads the pretrained model, converts it to ONNX
(`tools/get-model.sh`), builds the app and tries it on an emulator (`tools/smoke-test.sh`).
The model is not stored here. It is chesscog's, MIT licence
([copy](tools/model/LICENSE-chesscog)).

## Where to put the camera

The model learned from rendered images, so copy their camera:

| | Aim for |
| --- | --- |
| Side | Any side of the board, roughly centred on it |
| Angle | 45 to 60 degrees above the table |
| Distance | About 11 square widths from the centre of the board |
| Aim | At the centre of the board |
| Framing | Landscape, all four corners visible, room above the far row for tall pieces |
| Light | Even light without strong glare |

With 5 cm squares that is about **55 cm from the centre, 40 to 50 cm above the board, and
10 to 20 cm behind your edge of it**. Scale this to your own square size. The camera
may also stand at the side of the board, which is how we mostly use it; see that the chess
clock does not block the view.

The angle, distance and side come from the paper's image renderer (which used 1200 x 800
images); framing margin and glare are our own advice. None of it is tested with our app yet.

## Documents

- [Requirements](docs/requirements.md)
- [Exploration](docs/exploration.md)
- [Knowledge](knowledge/index.md): the paper and code, in Open Knowledge Format

The earlier app, which follows a game by watching squares change, is on the `master` branch.
