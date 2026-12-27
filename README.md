# Chesswatcher

Read a chess position from a phone camera, building on the
[chesscog paper](https://doi.org/10.3390/jimaging7060094) and its
[pretrained models](https://github.com/georgw777/chesscog).

## MVP proof of concept

One thing only: **take a photo of a board and show which squares are occupied**, using the
pretrained model on the phone. See the [requirements](docs/requirements.md). Not built yet.

## Where to put the camera

The model learned from rendered images, so copy their camera:

| | Aim for |
| --- | --- |
| Side | Behind one of the players, roughly centred. Not at the side of the board |
| Angle | 45 to 60 degrees above the table |
| Distance | About 11 square widths from the centre of the board |
| Aim | At the centre of the board |
| Framing | Landscape, all four corners visible, room above the far row for tall pieces |
| Light | Even light without strong glare |

With 5 cm squares that is about **55 cm from the centre, 40 to 50 cm above the board, and
10 to 20 cm behind your edge of it**. Scale this to your own square size.

The angle, distance and side come from the paper's image renderer (which used 1200 x 800
images); framing margin and glare are our own advice. None of it is tested with our app yet.

## Documents

- [Requirements](docs/requirements.md)
- [Exploration](docs/exploration.md)
- [Knowledge](knowledge/index.md): the paper and code, in Open Knowledge Format

The earlier app, which follows a game by watching squares change, is on the `master` branch.
