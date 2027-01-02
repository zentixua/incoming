#!/bin/sh
# laws/trials.sh [at once]: every line of the engine's mark over made-up worlds (docs/design/laws/laws-core.md), each run held against the one in which nobody waits. Results in laws/build/trials; prints what is not the same.
# One of them: ./gradlew :laws:trial --args="Trials order -9 0 20". Scenes: -1 to -8 alone, -9 all in one place, from 0 towns drawn by chance. FULL=1: as many runs as the page says, hours; else some minutes. ONLY=kill-each: the lines whose names begin so.
# A cut before every write: FULL=1 ONLY=kill-each laws/trials.sh 4. In parts of some minutes each (ONLY=kill-each4-07 is one); in the end it is counted that together they have cut before every write there is.
set -e
cd "$(dirname "$0")/.."
./gradlew -q :laws:testClasses
O=laws/build/trials; rm -rf $O; mkdir -p $O/classes
# a build beside it does not disturb it
cp -r laws/build/classes/java/main/. laws/build/classes/java/test/. $O/classes
# one line of cuts in so many parts when all are run, else every fortieth in one: name, from, to, parts
each() { if [ -n "$FULL" ]; then for k in $(seq 0 $(($4 - 1))); do printf '%s-%02d Cuts each %s %s %s %s\n' "$1" "$k" "$2" "$3" "$4" "$k"; done; else echo "$1 Cuts each $2 $3 40 0"; fi; }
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
$(each kill-each1 -8 -6 4)
$(each kill-each2 -6 -4 12)
$(each kill-each3 -4 -2 3)
$(each kill-each4 -2 -1 20)
$(each kill-each5 -1 0 20)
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
[ -z "$ONLY" ] || { grep "^$ONLY" $O/jobs > $O/only; mv $O/only $O/jobs; }
xargs -P "${1:-3}" -L 1 sh -c 'n=$0; java -ea -Xmx2g -XX:+UseSerialGC -cp '$O'/classes ua.zentix.laws.core.Trial "$@" > '$O'/$n.txt 2>&1 || echo "$n: ended by a fault" >> '$O'/$n.txt' < $O/jobs
# every run ends with its count: "in 5 of 5", "bad 0 of 5"; one that says none has not come to its end
all=0
for n in $(cut -d' ' -f1 $O/jobs); do
  awk -v n="$n" 'match($0, /(in|bad) [0-9]+ of [0-9]+/) { split(substr($0, RSTART, RLENGTH), w, " "); seen = 1; if (w[1] == "bad" ? w[2] > 0 : w[2] != w[4]) wrong = 1; line = $0 } END { print (wrong || !seen ? "NO  " : "ok  ") n ": " (seen ? line : "no result"); exit wrong || !seen }' "$O/$n.txt" || all=1
done
# the parts of one line: their cuts together are the writes of its scenes, which every part has counted for itself
case "$ONLY" in kill-each?-*) ;; *) if [ -n "$FULL" ]; then for n in $(sed -n 's/^\(kill-each[0-9]*\)-.*/\1/p' $O/jobs | sort -u); do
  sed -n 's/.*; cut before \([0-9]*\) of \([0-9]*\) writes.*/\1 \2/p' $O/$n-*.txt | awk -v n="$n" '{ cuts += $1; if (NR > 1 && $2 != w) odd = 1; w = $2 } END { no = odd || !NR || cuts != w; print (no ? "NO  " : "ok  ") n ": " cuts + 0 " cuts before " w + 0 " writes, in " NR " parts"; exit no }' || all=1
done; fi ;; esac
exit $all
