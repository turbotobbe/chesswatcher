#!/bin/sh
# Downloads the diagram pieces (by Cburnett, CC BY-SA 3.0) from Wikimedia Commons.
set -e
DIR=app/src/main/res/drawable-nodpi
mkdir -p "$DIR"
for p in k q r b n p; do
  for c in l d; do
    out="$DIR/piece_${p}${c}.png"
    [ -s "$out" ] || curl -fsSL --retry 5 --retry-delay 10 \
      -A "chesswatcher-build (https://github.com/turbotobbe/chesswatcher)" \
      -o "$out" "https://commons.wikimedia.org/wiki/Special:FilePath/Chess_${p}${c}t60.png"
    head -c 4 "$out" | grep -q PNG
    sleep 1
  done
done
