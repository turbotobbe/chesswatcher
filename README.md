# Chesswatcher

Reads a video of an over-the-board game and saves it as PGN. Kotlin, Android 8.1 or later.

## Recording

- Phone on a stand, as close to straight above the board as you can. Do not move it.
- Start recording with the pieces in the starting position and hands away.
- Take your hand off the board between moves; the app needs about a second of stillness.
- Even light, no moving shadows. Keep the clock and captured pieces off the board.

## Using the app

1. Choose the video.
2. Move the slider to the starting position and tap the board's corners: a1, h1, h8, a8
   (outer corners of the squares, not of the wooden frame).
3. Find the moves. Tap a wrong move to correct it, or change the sensitivity slider.
4. Save or share the PGN.

## Live game

1. Set up the stand with the pieces in the starting position and open "Live".
2. Wait for the green grid. Check that a1 is at White's left; drag corners or press "Turn"
   if not, then press "Corners OK". If the board is not found, tap a1, h1, h8, a8 yourself.
3. Press "Start game" and play. The diagram and move list update as you go.
4. If a move is wrong, press "Fix a move". Don't move the phone during a game.

Moves are read from which squares change and the rules of chess. The piece model
is a visual check only, until we know how well it works on your set.
The game is also saved after each move in the app's files (`live.pgn`).

## Limits of this version

- Not yet tested on real video.
- Under-promotion must be corrected by hand (a queen is assumed).
- Very fast play will lose moves.

## Build

GitHub Actions builds the APK on every push (Actions tab, latest run, `chesswatcher-apk`).
Unzip the download and open the APK on the phone. Android will ask to allow installing it.
The signing key is kept in the Actions cache. If the cache expires, uninstall the old app before
installing a new build (save your PGN files first).

`sh run-core-tests.sh` runs the logic tests.
