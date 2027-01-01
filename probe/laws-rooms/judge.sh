#!/bin/sh
# Everything the page rests on, one after the other, nothing else running: some three hours. SEED: of the draw.
cd "$(dirname "$0")"; S=${SEED:-2fff10d}; export BUILT=; ./run.sh Mirror > results/mirror.txt; export BUILT=1
./run.sh Houses 20 3 1,4,19,0 new 3 5 > results/houses.txt; ./run.sh Houses 20 3 1,19,0 older 1 2 >> results/houses.txt
./run.sh Mark Through $S blast fine rough turns > results/mark-new.txt; ./run.sh Workers $S > results/workers.txt
./wall.sh > results/wall.txt; ./run.sh Shut > results/shut.txt; ./run.sh Towards 1 2 4 19 > results/towards.txt; ./run.sh AsOlder > results/as-older.txt
./run.sh Crowd 20 0 1 0 3 24 100 0 1 0 3 24 100 0 4 0 3 24 100 0 19 0 3 24 100 0 0 0 3 24 > results/crowd.txt; OPT=-Dnear=400 ./run.sh Crowd 100 0 1 0 3 24 100 0 4 0 3 24 >> results/crowd.txt
./run.sh Crowd 1000 .3 4 90 3 32 1000 .3 0 90 3 32 1000 .3 0 180 3 32 2000 .3 4 180 3 32 1000 .3 4 0 3 32 > results/city.txt
./run.sh SameRuin $S quarter > results/same-ruin.txt
echo judged
