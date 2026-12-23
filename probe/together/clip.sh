#!/bin/sh
# clip.sh <out.mp4> <kbit/s>: the filmed frames with their sound at a size a phone opens
set -e; cd "$(dirname "$0")"; F=run/film/out; A=~/.gradle/caches/neoformruntime/assets
uv run -q sound.py $F/site.csv ../../mod/src/main/resources/assets/incoming/sounds $A/objects $A/indexes/17.json $F/house.wav
for p in 1 2; do ffmpeg -loglevel error -y -i $F/house.mp4 -i $F/house.wav -c:v libx264 -preset veryslow -b:v ${2:-1000}k -pass $p -passlogfile $F/pass -pix_fmt yuv420p -c:a aac -b:a 128k -shortest -movflags +faststart $1; done
ls -l $1
