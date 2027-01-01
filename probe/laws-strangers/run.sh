#!/bin/sh
# The strangers' mods on the rough core: ./run.sh Runs [firedamp guns magic ...] | Grow. Java 21 and python3, nothing else.
set -e
cd "$(dirname "$0")"; out=${TMPDIR:-/tmp}/laws-strangers; rm -rf $out; mkdir -p $out/o; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
python3 mend.py ../laws-one/core/Core.java $out/Rough.java
javac -nowarn -d $out/o ../laws-one/core/ua/zentix/laws/v1/*.java ../laws-one/air/*.java $out/Rough.java strangers/*/src/*/*.java *.java 2>&1 | grep -v ^Note || true
exec java -cp $out/o "$@"
