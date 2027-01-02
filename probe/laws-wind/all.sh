#!/bin/sh
# QUICK=1 leaves the 110 out (they take a minute).
# The real cases, the twenty and the other roads' 110 on this folder's law, misses and sums alone. OFF as in run.sh.
cd "$(dirname "$0")"; [ -n "$BUILT" ] || ./run.sh build; export BUILT=1; T=${TMPDIR:-/tmp}/laws-wind-$$; mkdir -p $T
(./run.sh Exam > $T/1; ./run.sh Exam again > $T/2) & (./run.sh TwentyAll > $T/3; [ -n "$QUICK" ] || ./run.sh Theirs JoinedDoor ../laws-lead/theirs/cases/A.txt ../laws-lead/theirs/cases/C.txt > $T/4) & wait
for k in 1 2 3; do grep "in their" $T/$k; done; [ -n "$QUICK" ] || grep "as written" $T/4; grep -h "^OUT\|^UNT" $T/1 $T/2 $T/3 | sed 's/^OUT *//' | cut -c1-${W:-5} | tr '\n' ';'; echo; [ -z "$KEEP" ] || cat $T/* > $KEEP; rm -r $T
