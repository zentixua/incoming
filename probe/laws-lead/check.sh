#!/bin/sh
# Everything quick about the solid at once: its author's fifty, the lead's twenty, the other roads' cases.
L=$(cd "$(dirname "$0")" && pwd); C=$L/../laws-solid-c; $C/run.sh Run 2>&1 | grep " NO \|held"
D=$C/build/classes; $L/road.sh $D ua.zentix.destruction.law.Door twenty 2>&1 | grep "OUT\|bands"
MAIN="Theirs Through" BUILT=1 $L/road.sh $D ua.zentix.destruction.law.Door $L/theirs/cases/A.txt $L/theirs/cases/C.txt 2>&1 | grep "OUT\|as written"
