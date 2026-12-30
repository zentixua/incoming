#!/usr/bin/env bash
# What of the smoke a weak card pays for: steps, light, picture by pass, by the size of the screen, the bricks and the share of the view that smoke fills.
#   tools/matter_lab/weak.sh [output folder] [word=value ...]          about five minutes on a GTX 1650 or RTX 3050; the words: LabWeak in mod/src/strikeLab
# Without a display of its own (a rented machine): under what gives the card to a program there, as `on-gpu tools/matter_lab/weak.sh`. The table is also <output folder>/weak.txt.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); out=$(realpath -m "${1:-/tmp/weak}"); [ $# -eq 0 ] || shift; mkdir -p "$out"
"$here/run.sh" weak "$out" "$@" | tee "$out/weak.txt"
