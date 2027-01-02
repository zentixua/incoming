#!/bin/sh
# Everything in results/, an hour, nothing else running.
cd "$(dirname "$0")"; ./run.sh Damage > results/damage.txt
export BUILT=1
for o in fine=.5 fine=.25 shut=true indoors=true; do OPT=-D$o ./run.sh Damage > "results/damage-$(echo $o | sed "s/=true//; s/=[.]/-/").txt"; done
for k in "15 5" "1000 5" "1000 2"; do for side in 0 700; do ./run.sh Rush $k 3 player 20 1000 $side > "results/rush-$(echo $k | tr ' ' -)-$side.txt"; done; done
./run.sh Rush 15 5 4 player > results/rush-15-5-four.txt
for o in "3 player" "3 wave" "3 list" "1 player" "4 wave"; do ./run.sh Rush 15 5 $o 20 300 | head -2 | tail -1; ./run.sh Rush 1000 5 $o 20 300 | head -2 | tail -1; done > results/same.txt
./run.sh Pushes > results/pushes.txt
./run.sh Diff > results/short-with-gas.txt; OPT=-Dnear=0 ./run.sh Diff > results/short-no-gas.txt
unset BUILT
./street/run.sh .5; BUILT=1 ./run.sh Open build/tnt-0-.5.txt > results/street-open.txt
./game/run.sh
./run.sh Shade > results/shade.txt
# today's planner, a sudden burst over a dense city, its own bench
(cd ../../mod && ./gradlew --daemon runGameTestServer -PgametestOnly=nuke_city_lag) 2>&1 | grep "CITYLAG\|Ruin cost" | sed 's/.*\/\]: //' | awk '/Ruin|burst/ || /CITYLAG [0-9]/ && NR % 8 == 1' > results/today-sudden.txt
