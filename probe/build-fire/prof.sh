#!/bin/sh
# ./prof.sh <trial> [args]: where its time goes, by method on top and by our own method under it.
H=$(cd "$(dirname "$0")" && pwd); f=${TMPDIR:-/tmp}/fire.jfr; rm -f "$f"
OPT="$OPT -XX:StartFlightRecording=filename=$f,settings=profile -Xlog:jfr*=off" BUILT=1 "$H/run.sh" "$@" | cut -c1-200
jfr print --events jdk.ExecutionSample --stack-depth 12 "$f" | awk '/stackTrace = \[/{getline; t=$0; sub(/line:.*/,"",t); gsub(/^ +/,"",t); top[t]++; n++; o=$0; while (o !~ /zentix/ && (getline o) > 0 && o !~ /\]/); sub(/^ +/,"",o); ours[o]++} END{for (k in top) printf "%5.1f%% top  %s\n", 100*top[k]/n, k; for (k in ours) printf "%5.1f%% ours %s\n", 100*ours[k]/n, k}' | sort -rn | head -${LINES_SHOWN:-45}
