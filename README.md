# Chesswatcher

Read a chess position from a phone camera, building on the
[chesscog paper](https://doi.org/10.3390/jimaging7060094) and its
[pretrained models](https://github.com/georgw777/chesscog).

## What it does

Records an over-the-board game: one picture per move, turned into chess notation on the phone.
See the [requirements](docs/requirements.md).

## Install

Open the latest run under [Actions](https://github.com/turbotobbe/chesswatcher/actions) on the
phone (branch `piece-recognition`), tap `board-squares.apk` under Artifacts and install it. It
installs as **Chess recorder**, next to the earlier app.

## Use

1. Put the phone on a stand, in landscape (see below).
2. Tap the four corners of the playing squares, not of the wooden frame. The grid snaps to the
   board. Drag a corner if it is off.
3. With the pieces in the starting position, press the camera button.
4. After **every** move, press the camera button once, with hands off the board.
5. If a move was read wrong, press the bug button and put the discs right (each tap: empty,
   white, black), then save.
6. The done button shows the notation: copy it, send it to Lichess or share it. **Send photos**
   packs the game's pictures into a zip, for finding out why moves were read wrong.

The game is kept if the app is closed. The red button only resets the corners.

## How a move is found

The new picture is compared with the previous one, square by square, and the occupancy model's
opinion of each square is weighed in. One piece moving, a capture, or castling is considered;
the rules for how pieces move are not. A move that breaks them is flagged.

On four games recorded earlier with another app (50 moves, same board) this found 49. The
method was tuned on those same games, so expect worse on new ones. The model alone found 36.
`tools/replay` reruns this; the pictures are not stored here.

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
