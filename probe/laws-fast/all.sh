#!/bin/sh
# Every number of docs/design/laws/fast.md, one after the other (some 20 minutes, nothing else running): results/.
cd "$(dirname "$0")"; mkdir -p results
./run.sh Light .4 > results/light.txt
export BUILT=1
./run.sh Swift .4 > results/swift.txt
./run.sh Stiff > results/stiff.txt
./run.sh Fields 5000 4 > results/fields.txt
./run.sh Open > results/open.txt
./run.sh Breath 1 19 > results/breath.txt
{ ./run.sh Burst 5000 110 0 3 known out near doubt doubt doubt; ./run.sh Burst 95000 150 0 3 known out doubt doubt doubt; ./run.sh Burst 95000 60 60 3 known doubt; OPT=-Dpitch=18 ./run.sh Burst 5000 100 0 3 known doubt; OPT=-Dpitch=18 ./run.sh Burst 95000 150 0 3 known doubt; ./run.sh Burst 5000 110 0 3 once doubt; ./run.sh Burst 95000 150 0 3 each doubt; for t in 1 2 4; do ./run.sh Burst 95000 150 0 $t known doubt; done; OPT=-Dstrength=.25 ./run.sh Burst 95000 150 0 3 known doubt; } > results/burst.txt
{ for kg in 1 5 19; do ./run.sh Salvo $kg 100 0 0 3 doubt doubt; done; ./run.sh Salvo 1 100 0 0 1 doubt; } > results/salvo.txt
./run.sh Ahead 95000 150 0 3 12 0 4 30 180 > results/ahead.txt
{ ./run.sh Today 5000 110 0 3; ./run.sh Today 95000 150 0 3; } > results/today.txt
./run.sh Foretold 5000 95000 > results/foretold.txt
{ ./run.sh Steps 5000 4 99 0 -.5 -.25; ./run.sh Steps 95000 8 99 0 -.5; } > results/steps.txt
./run.sh Indoors .4 1 > results/indoors.txt
./run.sh Nudge 1 9 > results/nudge.txt
