#!/bin/sh
# take.sh <folder of the strangers>: brings what they wrote here as it is, nothing edited.
cd "$(dirname "$0")"
for d in anna boris clara dmitri edith felix; do mkdir -p strangers/$d/src; cp -r "$1"/$d/src/$d strangers/$d/src/; for f in DIARY WANTS EXPECT ANSWERS; do [ -f "$1"/$d/$f.md ] && cp "$1"/$d/$f.md strangers/$d/; done; done; true
