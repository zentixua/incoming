#!/bin/sh
# The front in streets beside the gas equations in three dimensions: ./run.sh [cell m]; results/street-tnt.txt, street-long.txt. About ten minutes at .5.
set -e
cd "$(dirname "$0")/.."; h=${1:-.5}
[ -n "$BUILT" ] || ./run.sh Nothing > /dev/null 2>&1 || true
g++ -O3 -march=native -fopenmp -o build/street street/street.cpp
for w in tnt long; do for k in 1 0; do build/street $w $h $k > build/$w-$k-$h.txt; done; BUILT=1 ./run.sh Street $w build/$w-1-$h.txt build/$w-0-$h.txt > results/street-$w.txt; done
