#!/usr/bin/env bash
# Films of the trial of the new law of bursts (lab/Burst): one house, one TNT, the same view; today's way, the new law with its wait, the new law said ahead.
#   tools/burst_films.sh <inside|wall|post> <1|4|19> [--fps 60] [--seconds 20] [brick] [first]
# The sandbox must run: tools/sandbox.sh start gpu --exact --size 1920x1080. Seconds are from the lit fuse, which burns four; the wait of the new law is in its film, uncut:
# that of a game's later bursts of the same weight, with `first` the longer one of the first, for which the law also works out the charge on bare ground.
# Out: mod/run/sandbox/fx/out/burst-<place>-<kg>-<today|law|ahead>/clip.mp4, and the three beside each other as burst-<place>-<kg>.mp4 in fx/out.
set -euo pipefail
cd "$(dirname "$0")/.."
place=${1:?place} kg=${2:?kilograms}; shift 2
fps=60 seconds=20 more=
while [ $# -gt 0 ]; do
  case "$1" in
    --fps) fps=$2; shift 2 ;;
    --seconds) seconds=$2; shift 2 ;;
    brick|first) more+=" $1"; shift ;;
    *) echo "unknown: $1" >&2; exit 2 ;;
  esac
done
out=mod/run/sandbox/fx/out name=burst-$place-$kg${more// /-}
# `film`, never `clip`: on a card a clip's smoke runs ahead of its frames (tools/rented_box.sh)
for way in today law ahead; do tools/sandbox.sh fx clear 'time day' 'overlay off' "film $name-$way $fps 0 $seconds" "burst $place $kg $way$more"; done
# today | the new law | the new law said ahead
ffmpeg -y -nostdin -loglevel error -i "$out/$name-today/clip.mp4" -i "$out/$name-law/clip.mp4" -i "$out/$name-ahead/clip.mp4" \
  -filter_complex "[0:v][1:v][2:v]hstack=3,scale=3840:-2[v]" -map "[v]" -c:v libx264 -crf 18 -preset veryfast -pix_fmt yuv420p -movflags +faststart "$out/$name.mp4"
echo "beside each other: $out/$name.mp4"
