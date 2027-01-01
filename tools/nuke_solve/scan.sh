#!/usr/bin/env bash
# Causes one by one in the slice round the axis, side by side on one card: scan.sh <folder>, prints each one's marks
cd "$(dirname "$0")"; O=$1; mkdir -p "$O"
go() { n=$1; shift; uv run -q solve.py --round --mix .1 --till 150 --out "$O/$n" "$@" > "$O/$n.log" 2>&1 & while [ "$(jobs -r | wc -l)" -ge "${SIDE:-6}" ]; do wait -n; done; }
if [ -z "${2:-}" ]; then
go base; go layer0 --layer 0; go light18 --light .18; go light25 --light .25; go ready --ready; go mixed3 --mixed 3000
go mix05 --mix .05; go mix15 --mix .15; go cell8 --cell 8; go cell18 --cell 18; go heat100 --heat 1 --light .35; go mixed3light18 --mixed 3000 --light .18
else shift; while read -r n rest; do go "$n" $rest; done <<< "$*"; fi
wait; uv run -q measure.py "$O"/*/
