#!/bin/sh
# The rough core behind the outer contract: ./run.sh Scenes | Clock | Strangers. Uses the common air in ../air.
set -e
cd "$(dirname "$0")"; out=${TMPDIR:-/tmp}/laws-one-core; mkdir -p $out; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
[ -n "$BUILT" ] || javac -nowarn -d $out ua/zentix/laws/v1/*.java ../air/*.java *.java $EXTRA 2>&1 | grep -v ^Note || true
exec java -cp $out "$@"
