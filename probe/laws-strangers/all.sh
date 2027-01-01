#!/bin/sh
# Every scene, side by side, into results/. About a minute on four cores.
cd "$(dirname "$0")"; mkdir -p results; ./run.sh Runs none >/dev/null
o=${TMPDIR:-/tmp}/laws-strangers/o; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
printf '%s\n' ${*:-tornado pairs warehouse ages gasway firedamp guns magic quench stars boulder clock weather fences filled spared rail} | xargs -P 4 -I{} sh -c "java -cp $o Runs {} > results/{}.txt 2>&1"
cat $(ls results/*.txt | grep -v grow) | grep -c '^   yes' | sed 's/$/ as asked/'; cat $(ls results/*.txt | grep -v grow) | grep '^   NO'
