#!/usr/bin/env bash
# The reference of the trial: what a rigid wall (shade.cpp) and a slit (slit.cpp) leave of a blast, by the Euler equations. Three minutes on four cores.
set -e
cd "$(dirname "$0")" && mkdir -p out && cd out
g++ -O3 -march=native -fopenmp -w ../shade.cpp -o shade && g++ -O3 -march=native -w ../slit.cpp -o slit
export OMP_NUM_THREADS=1
( ./shade 4 .25 13 9 .04 32 > w4_.25.txt; ./shade 8 .5 16 10 .05 40 > w8_.5.txt ) &
( ./shade 4 .5 13 9 .04 32 > w4_.5.txt; ./shade 8 1 16 10 .05 40 > w8_1.txt ) &
( ./shade 4 1 13 9 .04 32 > w4_1.txt; ./shade 8 2 16 10 .05 40 > w8_2.txt ) &
( ./shade 4 2 13 9 .04 32 > w4_2.txt; ./shade 8 4 16 10 .05 40 > w8_4.txt ) &
wait
./shade 0 0 13 9 .04 32 > f4.txt & ./shade 0 0 16 10 .05 40 > f8.txt & wait
for l in 5 20; do for g in 2 8 99; do ./slit $g $l 35000 > s_${g}_$l.txt & done; wait; done
