# Requirements (draft, 27 December 2026)

## Goal

Record an over-the-board game with an Android phone, by recognising the pieces of the set
in use, so it can be analysed later.

## Flow

1. **Pre-game scan.** With the pieces in the starting position, move the phone around the
   board. The app learns this board and these pieces.
2. **Set up.** Fix the phone in the best available place and set the board edges.
3. **Follow the game.** The app reads the position as moves are made.
4. **Afterwards.** Save the game for analysis.

## Must

- Learn the set from the pre-game scan alone. Only the scanned set has to work.
- No manual labelling: the starting position says which piece is on which square.
- A first usable version by Friday 1 January 2027.

## Assumed, please correct

- Learning happens on the phone, in about a minute, with no computer or network.
- The phone does not move after set-up.
- Output is PGN, as in the original project.
- Only chess rules decide between readings; a promotion is assumed to be a queen.

## Open

- How accurate is good enough? Proposed: a full casual game with at most one correction.
- Which Android phone model?
