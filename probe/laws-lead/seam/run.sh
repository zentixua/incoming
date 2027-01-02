#!/bin/sh
# ./run.sh Near .25 [cases]: the wall near a charge. Uses the air and the equations of ../../laws-one/air.
set -e
cd "$(dirname "$0")"; out=${TMPDIR:-/tmp}/laws-lead-seam; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
[ -n "$BUILT" ] || { rm -rf $out; mkdir -p $out; javac -nowarn -d $out -cp ../../laws-solid-c/build/classes ../joined/Gas.java ../joined/Air.java ../joined/Rooms.java ../../laws-one/air/*.java *.java 2>&1 | grep -v ^Note || true; }
exec java -cp $out:../../laws-solid-c/build/classes "$@"
