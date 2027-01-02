#!/bin/sh
# ./loops.sh: which loop of the metre grid takes how much, per cent and ns a cell a call.
BUILT=1 OPT="$OPT -XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints -XX:StartFlightRecording=filename=/tmp/l.jfr,settings=/tmp/fast.jfc" ./run.sh Loops | tail -1
jfr print --events jdk.ExecutionSample --stack-depth 2 /tmp/l.jfr 2>/dev/null | grep -A1 'stackTrace = \[' | grep -o 'law\.[A-Za-z$]*\.[a-zA-Z]*(' | sort | uniq -c | sort -rn | awk '{n+=$1; l[NR]=$0} END {for(i=1;i<=18&&i<=NR;i++){split(l[i],q," "); printf "%s %.1f; ", q[2], 100*q[1]/n} print ""}'
