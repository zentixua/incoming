#!/bin/sh
# Every row of EXPECTED.md in four processes, printed in order. OPT as in run.sh.
cd "$(dirname "$0")"; ./run.sh Peek > /dev/null
d=$(mktemp -d); i=0
for p in '^(0|1[01])' '^(1[2-9])' '^(2[01,4-7])' '^2[23]'; do i=$((i+1)); ./run.sh Scenes "$p" $1 > $d/$i & done; wait
head -1 $d/1 | grep -v JAVA; cat $d/? | grep -v -E 'JAVA|^building|as expected'; echo "$(cat $d/? | grep -c ' yes ') of $(cat $d/? | grep -c -E ' (yes|NO) ') as expected"; rm -r $d
