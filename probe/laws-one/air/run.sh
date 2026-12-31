#!/bin/sh
# The common air of the air trial (its sources, with two changes marked in Flow.java and Mesh.java), asked at 20 places of the cubes and with whirls.
#   ./run.sh Stir 200 long        (Stir <kg> <cave|long> [judge]; AIR="-Dstir=.02 -Dparts=50 -Dguess=true")   ./run.sh Where
set -e
cd "$(dirname "$0")"; out=${TMPDIR:-/tmp}/laws-one-air; mkdir -p $out; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
[ -n "$BUILT" ] || javac -nowarn -d $out *.java 2>&1 | grep -v ^Note || true
exec java $AIR -cp $out "$@"
