#!/bin/sh
# laws/trials.sh [at once]: every line of the engine's mark over made-up worlds (docs/design/laws/laws-core.md), each run held against the one in which nobody waits. Results in laws/build/trials; prints what is not the same.
# One of them: ./gradlew :laws:trial --args="Trials order -9 0 20". Scenes: -1 to -8 alone, -9 all in one place, from 0 towns drawn by chance. FULL=1: as many runs as the page says, an hour and more; else some minutes.
set -e
cd "$(dirname "$0")/.."
./gradlew -q :laws:testClasses
O=laws/build/trials; rm -rf $O; mkdir -p $O/classes
# a build beside it does not disturb it
cp -r laws/build/classes/java/main/. laws/build/classes/java/test/. $O/classes
many() { [ -n "$FULL" ] && echo "$1" || echo "$2"; }
cat > $O/jobs <<L
order-cases Trials order -9 0 $(many 20 4)
order-towns Trials order 0 $(many 20 8) 4
threads-cases Trials threads -9 0
threads-towns Trials threads 0 $(many 20 6)
together Trials together -9 $(many 12 4) 2
ahead-cases Trials ahead -9 0 $(many 20 4)
ahead-towns Trials ahead 0 $(many 20 6) 4
keeping Trials keeping -9 0 $(many 20 4)
moved Trials moved -9 $(many 12 4)
stop-cases Cuts stop -9 0 $(many 20 6)
stop-towns Cuts stop 0 $(many 10 4) $(many 20 8)
kill-each1 Cuts each -8 -6 $(many 1 40) 0
kill-each2 Cuts each -6 -4 $(many 1 40) 0
kill-each3 Cuts each -4 -2 $(many 1 40) 0
kill-each4 Cuts each -2 0 $(many 1 40) 0
kill-towns Cuts kill 0 $(many 20 6) $(many 100 12)
outside-cases Outside -8 0 $(many 30 6)
outside-towns Outside 0 $(many 10 3) $(many 30 6)
same-outside Outside 0 $(many 20 4) $(many 20 5) same
hands Hands 0 $(many 12 4) 4
leap Attack order leap 0 $(many 30 8) 3
far Attack order far 0 $(many 20 6) 3
edge Attack order edge 0 6 3
top Attack order top 0 $(many 10 4) 3
border Attack order border 0 $(many 30 8) 3
drop Attack order drop 0 $(many 60 10) 3
creep Attack order creep 0 $(many 40 8) 3
slam Attack order slam 0 $(many 20 6) 3
slow Attack order slow 0 $(many 20 6) 3
dunes Attack order dunes 0 $(many 20 6) 4
dunes-threads Attack threads dunes 0 $(many 10 3) 4
dunes-outside Outside 0 $(many 20 6) $(many 20 5) same dunes
dunes-moved Attack moved dunes 0 $(many 10 3) 4
dunes-kill Attack kill2 dunes 0 $(many 10 3) $(many 20 4)
quiet Attack order quiet 0 $(many 20 6) 3
violent Attack order violent 0 $(many 20 5) 2
shaken Attack order shaken 0 $(many 12 4) 3
shaken-threads Attack threads shaken 0 $(many 8 3) 3
violent-threads Attack threads violent 0 $(many 10 3) 4
twice Attack order twice 0 $(many 10 3) 2
two Attack kill1 two 0 4 $(many 60 10)
kill-two Attack kill2 town 0 4 $(many 60 10)
kill-three Attack kill3 town 4 8 $(many 60 10)
kill-threads Attack killt town 0 4 $(many 30 6)
L
xargs -P "${1:-3}" -L 1 sh -c 'n=$0; java -ea -Xmx2g -XX:+UseSerialGC -cp '$O'/classes ua.zentix.laws.core.Trial "$@" > '$O'/$n.txt 2>&1 || echo "$n: ended by a fault" >> '$O'/$n.txt' < $O/jobs
# every run ends with its count: "in 5 of 5", "bad 0 of 5"; one that says none has not come to its end
all=0
for n in $(cut -d' ' -f1 $O/jobs); do
  awk -v n="$n" 'match($0, /(in|bad) [0-9]+ of [0-9]+/) { split(substr($0, RSTART, RLENGTH), w, " "); seen = 1; if (w[1] == "bad" ? w[2] > 0 : w[2] != w[4]) wrong = 1; line = $0 } END { print (wrong || !seen ? "NO  " : "ok  ") n ": " (seen ? line : "no result"); exit wrong || !seen }' "$O/$n.txt" || all=1
done
exit $all
