#!/bin/sh
# Every trial of solid-b.md into results/, at full and half strength: some minutes on four cores.
cd "$(dirname "$0")"; mkdir -p results; ./run.sh Peek > results/asks.txt
./run.sh Books > results/books.txt
for k in 1 .5; do
  export OPT=-Dstrength=$k
  ./all.sh > results/scenes-$k.txt; ./run.sh Where > results/where-$k.txt
  for t in value charge same solver numbers hair near cuts; do ./run.sh Laws $t > results/$t-$k.txt; done
done
export OPT=-Dstrength=.25; ./run.sh Laws cuts > results/cuts-.25.txt; ./run.sh Laws near > results/near-.25.txt
# the mark T2, its charges and places drawn from the hash of the commit
export OPT=-Dstrength=.5; c=${1:-$(git rev-parse HEAD)}; for b in wood brick tower; do ./run.sh Mark $c "^$b" > results/mark-$b.txt; done
unset OPT; ./versus.sh > results/versus.txt
sed -i '/^Picked up/d' results/*.txt; echo done > out/done
OPT=-Dstrength=.5 ./run.sh Mark $c '^flats' > results/mark-flats.txt
