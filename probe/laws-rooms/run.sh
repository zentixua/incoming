#!/bin/sh
# ./run.sh <main class> [args]: many houses with charges inside. Once before: ../laws-solid-c/run.sh Run, ../laws-one/solid/run.sh Table .3, ../laws-one/house/run.sh Home .4 4 1 5 1. BUILT=1: as it was built. OPT: for java.
set -e
H=$(cd "$(dirname "$0")" && pwd); R=$(cd "$H/../.." && pwd); L=$R/probe/laws-lead; out=${OUT:-$H/build}; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
cp="$R/probe/laws-solid-c/build/classes:$R/probe/laws-one/house/build:$(cat $R/probe/destruction-law/build/classpath):$R/probe/laws-one/solid/build"
[ -n "$BUILT" ] || { rm -rf $out; mkdir -p $out; javac -nowarn -d $out -cp "$cp" $L/twenty/*.java $L/joined/*.java $L/laws/Through.java $H/java/*.java; }
main=$1; shift
exec java -Xmx8g -Ddoor=ua.zentix.destruction.law.RoomsDoor $OPT -cp "$out:$cp" ua.zentix.destruction.law.$main "$@"
