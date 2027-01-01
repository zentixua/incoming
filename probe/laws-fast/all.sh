#!/bin/sh
# Every number of docs/design/laws/fast.md, one after the other (some 50 minutes, nothing else running): results/.
cd "$(dirname "$0")"; mkdir -p results
b() { o=$1; shift; echo "[$o]"; OPT="$o" ./run.sh Burst "$@"; }
s() { o=$1; shift; echo "[$o]"; OPT="$o" ./run.sh Salvo "$@"; }
./run.sh Light .4 > results/light.txt
export BUILT=1
./run.sh Swift .4 > results/swift.txt
./run.sh Stiff > results/stiff.txt
./run.sh Fields 5000 4 > results/fields.txt
./cold.sh 36 > results/cold-fields.txt
./run.sh Open > results/open.txt
./run.sh Breath 1 19 > results/breath.txt
{ b "" 5000 110 0 3 known out near doubt doubt; b "" 95000 150 0 3 known out doubt doubt
  for t in 10000 25000 50000; do b "" $t 110 0 3 known doubt; done
  b "" 95000 60 60 3 known doubt; b "" 95000 0 0 3 known doubt
  b -Dpitch=18 5000 100 0 3 known doubt; b -Dpitch=18 25000 110 0 3 known doubt; b -Dpitch=18 95000 150 0 3 known doubt; b "-Dpitch=18 -Dseed=5" 10000 90 30 3 known doubt
  b "" 95000 150 0 3 each doubt; for t in 1 2 4; do b "" 95000 150 0 $t known doubt; done; b -Dstrength=.25 95000 150 0 3 known doubt; } > results/burst.txt
{ for k in 1 2 3; do b -Dcold=true 95000 150 0 3 known doubt; done; b -Dcold=true 5000 110 0 3 known doubt; } > results/cold.txt
{ for kg in 1 5 19; do s "" $kg 100 0 0 3 doubt; done; s -Dsalvo=3 5 100 40 40 3 doubt; for kg in 1 5; do s -Dhalf=80 $kg 100 0 0 3 doubt; done; } > results/salvo.txt
{ s "" 1 100 0 0 4 doubt; s "-Dwhole=true -Dreach=60" 1 100 0 0 4 doubt; } > results/reach.txt
{ ./run.sh Ahead 95000 150 0 3 12 0 4 30 180; for e in 1 2 3; do OPT=-Dedits=$e ./run.sh Ahead 95000 150 0 3 12 0 60; done; ./run.sh Ahead 95000 150 0 3 0 0 60; } > results/ahead.txt
{ ./run.sh Today 5000 110 0 3; ./run.sh Today 95000 150 0 3; } > results/today.txt
./run.sh Foretold 5000 95000 > results/foretold.txt
{ ./run.sh Steps 5000 4 99 0 -.5 -.25; ./run.sh Steps 95000 8 99 0 -.5; } > results/steps.txt
{ ./run.sh All 5000 200 light 1; ./run.sh All 95000 200 light 1; } > results/all.txt
./run.sh Airs 1 > results/airs.txt
./run.sh Indoors .4 1 > results/indoors.txt
./run.sh Nudge 1 9 > results/nudge.txt
