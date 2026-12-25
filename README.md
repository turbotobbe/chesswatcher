# Chesswatcher

Reads a video of an over-the-board game and saves it as PGN. Kotlin, Android 8.1 or later.

## Recording

- Phone on a stand, as close to straight above the board as you can. Do not move it.
- Start recording with the pieces in the starting position and hands away.
- Take your hand off the board between moves; the app needs about a second of stillness.
- Even light, no moving shadows. Keep the clock and captured pieces off the board.

## Live game (the start screen)

1. Set up the stand with the pieces in the starting position.
2. Tap the outer corners of a1, h1, h8 and a8. Drag a corner to adjust.
3. Check that the piece letters sit on the right squares, then press "Start game".
4. Play. The app asks which piece a pawn was promoted to. Don't move the phone during a game.

- Undo button (curved arrow): correct or remove the last move.
- Tap any move in the list to correct it.
- Send button (paper plane): names and result, then Lichess, a file or share.
  Games sent to Lichess can be seen by anyone who has the link.
- Reset button (round arrow): new game, or set the corners again.

Marks on the diagram: × capture, + check, # mate, ⇄ castling, ★ promotion, ⚠ the app is unsure.

## From a video

Press "Video", choose the recording, move the slider to the starting position, tap the corners,
then "Find the moves". Save or share the PGN.

## Limits of this version

- The video screen is not yet tested on real video.
- Moves are read from square changes and chess rules; pieces are not recognised by sight.
- Under-promotion must be corrected by hand (a queen is assumed).
- Very fast play will lose moves.

## Build

GitHub Actions builds the app on every push. In the Actions tab, open the latest run and
download `chesswatcher.apk`.
The signing key is kept in the Actions cache, which GitHub drops after 7 days without use.
If that happens, uninstall the old app before installing a new build (save your PGN files first).

`sh run-core-tests.sh` runs the logic tests.

## Credits

Diagram pieces by Cburnett, [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/), from
[Wikimedia Commons](https://commons.wikimedia.org/wiki/Category:PNG_chess_pieces/Standard_transparent).
