#!/bin/sh
# ./all.sh [at once]: everything the page says, into results/. Some hour and a half on four threads; what is timed runs alone at the end.
cd "$(dirname "$0")"; ./run.sh First 9 8; export BUILT=1 HEAP=2g; mkdir -p results; rm -f results/*.txt
cat > build/jobs <<'L'
order-cases Trials order -9 0 20
order-towns-a Trials order 0 10 4
order-towns-b Trials order 10 20 4
threads-cases Trials threads -9 0
threads-towns-a Trials threads 0 10
threads-towns-b Trials threads 10 20
together-cases Trials together -9 0 4
together-towns Trials together 0 12 2
keeping Trials keeping -9 0 20
moved Trials moved -9 12
stop-cases Cuts stop -9 0 20
stop-towns Cuts stop 0 10 20
kill-each-cases-a Cuts each -8 0 3 0
kill-each-cases-b Cuts each -8 0 3 1
kill-each-cases-c Cuts each -8 0 3 2
kill-each-street-a Cuts each -9 -8 3 0
kill-each-street-b Cuts each -9 -8 3 1
kill-each-street-c Cuts each -9 -8 3 2
kill-towns-a Cuts kill 0 7 100
kill-towns-b Cuts kill 7 14 100
kill-towns-c Cuts kill 14 20 100
kill-lax Cuts lax -8 0 12
kill-bare Cuts bare -8 0 12
control-walk Trials control -2 0 NONE,STRAIGHT,UNREAD_IS_HARMLESS
control-fire Trials control -4 -3 NONE,SLOW_IS_DONE
hands Hands 0 12 4
attack-leap Attack order leap 0 30 6
attack-far Attack order far 0 20 4
attack-edge Attack order edge 0 6 4
attack-top-high Attack order top 2000 2020 2
attack-moved-towns Attack moved town 0 8 8
attack-two Attack kill1 two 0 4 60
attack-gaps Attack gaps stale 1000 1010 20
attack-quiet Attack order quiet 0 20 10
attack-slow Attack order slow 0 20 6
attack-slam Attack order slam 0 20 4
attack-cap Attack order cap 0 20 4
attack-border Attack order border 0 30 4
attack-rest Attack order rest 0 20 4
attack-drop Attack order drop 0 60 4
attack-creep Attack order creep 0 40 6
attack-top Attack order top 0 10 3
attack-violent Attack order violent 0 20 2
attack-violent-moved Attack moved violent 0 6 8
attack-violent-threads Attack threads violent 0 10 4
attack-twice Attack order twice 0 10 2
attack-kill-two Attack kill2 town 0 4 60
attack-kill-three Attack kill3 town 4 8 60
attack-kill-threads Attack killt town 0 4 30
attack-kill-twice Attack kill2 twice 0 6 20
L
xargs -P "${1:-3}" -L 1 sh -c 'n=$0; ./run.sh "$@" > results/$n.txt 2>&1' < build/jobs
for s in 300 700 1000; do ./run.sh Leave $s 100; done > results/leave.txt 2>&1
OPT=-Drule=OLD_LOOK_HOLDS ./run.sh Attack gaps stale 1000 1010 20 > results/control-after.txt 2>&1
for r in NO_STORES NOT_AS_ONE NO_HEAD; do echo "without $r:"; for k in "leap 0 6 4" "far 4 8 4" "rest 0 8 4" "twice 0 4 3" "slam 0 15 4" "violent 0 6 3"; do OPT=-Drule=$r ./run.sh Attack order $k; done; done > results/control-not-noticed.txt 2>&1
{ ./run.sh Clock -9 60 0; ./run.sh Clock -9 60 -1; } > results/clock.txt 2>&1
{ ./run.sh Load 1 3; ./run.sh Load 100 3; HEAP=11g ./run.sh Load 5000 3; } > results/load.txt 2>&1
