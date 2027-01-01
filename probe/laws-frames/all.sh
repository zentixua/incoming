#!/bin/sh
# ./all.sh : every run of docs/design/laws/laws-frames.md into results/. Most of an hour on four cores the first time: the grids of 0.25 m (kept in build-ref) take most of it. ONLY=<pattern>: those alone.
cd "$(dirname "$0")"; mkdir -p results; BUILT= ./run.sh Price 1 > /dev/null 2>&1; export BUILT=1
do_() { grep -E "${ONLY:-.}" | xargs -P4 -I{} sh -c 'n=${1%%=*}; r=${1#*=}; o=${r%%|*}; OPT="$o" ./run.sh ${r#*|} > results/$n.txt 2>&1' _ {}; }
do_ <<'L'
f1-straight=|Gas2 in 0 0 1 two
f1-half=|Gas2 in 0 .5 .5 two 1
f1-half-beside=|Gas2 beside 0 .5 .5 two 1
f2-control=|Gas2 in 0 0 .25 1 .5
f2-control-beside=|Gas2 beside 0 0 .25 1 .5
f2-in=|Gas2 in 30 0 .25 hull:.25 two 1 hull:1 two:2
f2-slant=|Gas2 any 30 0 .25 hull:.25 two 1 hull:1 two:2
f2-beside=|Gas2 beside 30 0 .25 hull:.25 two 1 hull:1 two:2
f2-door=|Gas2 door 30 0 .25 two
f2-in-looks2=-Dlooks=2|Gas2 in 30 0 .25 two
f2-beside-looks2=-Dlooks=2|Gas2 beside 30 0 .25 two
f2-in-looks3=-Dlooks=3|Gas2 in 30 0 .25 two
f2-beside-looks3=-Dlooks=3|Gas2 beside 30 0 .25 two
f3-1=|Moves 1 x 0 1 1
f3-20=|Moves 20 x 0 1 1
f3-20-back=|Moves 20 -x 0 1 1
f3-20-up=|Moves 20 y 0 1 1
f3-20-steps=-Dtick=.0125|Moves 20 x 0 1 1
f3-20-drag=|Moves 20 x 0 0 1
f3-20-control=|Moves 20 x 0 1 .5 one
f3-20-turned=|Moves 20 x 30 1 .5
f6=|InTwo .5 1 4
f6-bears=|Bears
f6-apart=|Apart
f7=|Flies
f8=|Thin
attack-1=|Attack1
attack-2=|Attack2
attack-4=|Attack4
f9=|Front2
L
do_ <<'L'
f5-same=|Whole same
f10=|Price 1 2 3 4
attack-3=|Attack3
f5-gate=|Gate
L
# these use all cores themselves
for r in "f5-in|Whole 30 in 1" "f5-beside|Whole 30 out 1" "f5-in-4|Whole 30 in 4" "f5-any-in|Whole any in 1" "f5-any-beside|Whole any out 1"; do echo "${r%%|*}" | grep -qE "${ONLY:-.}" && ./run.sh ${r#*|} > results/${r%%|*}.txt 2>&1; done
