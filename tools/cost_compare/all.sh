#!/usr/bin/env bash
# all.sh run… : every table of parts_cost.sh runs kept in $COST_OUT (default mod/run/partscost-out), and what the render thread did in frames over 50 ms
set -u; cd "$(dirname "$0")/../.."; O=$(realpath "${COST_OUT:-mod/run/partscost-out}"); export COST_OUT=$O; H=tools/cost_compare; J=${JAVA_HOME:?}/bin; T=$(mktemp -d)
echo "## raid 3-17"; python3 $H/window.py raid 3 17 "$@"; python3 $H/raid_2s.py "$@"
for s in blast house flats fires raid; do echo "## $s whole"; for r in "$@"; do python3 $H/window.py $s 0 60 "$r" 2>/dev/null || echo "$r: no such scene, or not readable"; done; done
python3 $H/table.py "$@" > "$T/t.txt"; grep -E '^##|>50' "$T/t.txt" | cut -c1-700; "$J/javac" -d "$T" $H/LongFrames.java $H/FlowFree.java
for r in "$@"; do "$J/java" -cp "$T" LongFrames "$O/$r" "$T/t.txt" | cut -c1-180; done; "$J/java" -cp "$T" FlowFree $(for r in "$@"; do echo "$O/$r"; done)
python3 $H/smoke_clock.py "$@"; python3 $H/flames.py "$@"
