#!/bin/sh
# ./run.sh 8 8: a burst said ahead (runs, kg), by the law as it stands (../joined). Once before: what ../joined/run.sh asks.
set -e
cd "$(dirname "$0")"; R=$(cd ../../.. && pwd); cp="${SOLID:-$R/probe/laws-solid-c/build/classes}:${HOUSE:-$R/probe/laws-one/house/build}:$(cat $R/probe/destruction-law/build/classpath):$R/probe/laws-one/solid/build"; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
out=${TMPDIR:-/tmp}/laws-lead-ahead; rm -rf $out; mkdir -p $out; javac -nowarn -d $out -cp "$cp" Ahead.java ../joined/Blown.java ../joined/Air.java ../joined/Rooms.java ../joined/Wash.java ../joined/Joined.java ../joined/Gas.java ../twenty/Twenty.java
exec java -Xmx4g -cp "$out:$cp" ua.zentix.destruction.law.Ahead "$@"
