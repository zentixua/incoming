#!/bin/sh
# bench.sh <copies>: cost of that many houses blown up in one tick on a dedicated server
cd "$(dirname "$0")"; export PROBE_COPIES=$1 PROBE_DIR=run/bench-$1
[ -d ext ] || ./fetch.sh; mkdir -p $PROBE_DIR; echo eula=true > $PROBE_DIR/eula.txt; cp server.properties $PROBE_DIR/
exec ./gradlew --daemon runServer > run/bench-$1.log 2>&1
