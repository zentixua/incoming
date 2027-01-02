#!/bin/sh
# ./run.sh 5000 110 0 3 : kg, player x z, workers. Once before: ../../laws-fast/run.sh Today 5000 110 0 3, ../../laws-solid-c/run.sh Run
set -e
cd "$(dirname "$0")"; P=$(cd ../.. && pwd); out=${TMPDIR:-/tmp}/laws-lead-burst; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
cp="$P/laws-solid-c/build/classes:$P/laws-fast/build:$P/laws-one/house/build:$(cat $P/destruction-law/build/classpath):$P/laws-one/solid/build"
mkdir -p $out; javac -nowarn -d $out -cp "$cp" Told.java
exec java -Xmx6g -cp "$out:$cp" ua.zentix.destruction.law.Told "$@"
