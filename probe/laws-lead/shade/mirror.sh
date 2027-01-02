#!/bin/sh
# ./mirror.sh 20 1 100 900 1 : the front at the same places of drawn houses, turned and mirrored all eight ways. Args: how many, seed, charge at most so far off, kg at most, 1: nothing breaks. Once before: ../joined/run.sh says what.
set -e
cd "$(dirname "$0")"; R=$(cd ../../.. && pwd); out=${TMPDIR:-/tmp}/laws-lead-mirror; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
cp="$R/probe/laws-solid-c/build/classes:$R/probe/laws-one/house/build:$(cat $R/probe/destruction-law/build/classpath)"; rm -rf "$out"; mkdir -p "$out"; javac -nowarn -d "$out" -cp "$cp" $R/probe/laws-one/house/java/front/OneFront.java mirror/Mir.java
exec java -cp "$out:$cp" front.Mir "$@"
