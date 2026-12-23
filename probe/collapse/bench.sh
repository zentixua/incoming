#!/bin/sh
# bench.sh <scene> <copies>: cost of simultaneous collapses on a dedicated server
cd "$(dirname "$0")"; export PROBE_SCENE=$1 PROBE_COPIES=$2 PROBE_DIR=run/bench-$1-$2
mkdir -p $PROBE_DIR; echo eula=true > $PROBE_DIR/eula.txt; cp server.properties $PROBE_DIR/
exec ./gradlew --daemon runServer > /tmp/bench-$1-$2.log 2>&1
