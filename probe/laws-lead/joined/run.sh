#!/bin/sh
# ./run.sh : front, air and solid in three houses. ./run.sh twenty | blast fine rough turns ... : the lead's judge on them. Once before: ../../laws-solid-c/run.sh Run, ../../laws-one/house/run.sh Home .4 4 1 5 1
set -e
L=$(cd "$(dirname "$0")/.." && pwd); R=$(cd "$L/../.." && pwd); D=${SOLID:-$R/probe/laws-solid-c/build/classes}; out=${TMPDIR:-/tmp}/laws-lead-joined; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
cp="$D:$R/probe/laws-one/house/build:$(cat $R/probe/destruction-law/build/classpath):$R/probe/laws-one/solid/build"
[ -n "$BUILT" ] || { rm -rf $out; mkdir -p $out; javac -nowarn -d $out -cp "$cp" $L/joined/Joined.java; }
[ $# -gt 0 ] || exec java -cp "$out:$cp" ua.zentix.destruction.law.Joined
exec $L/road.sh "$out:$D:$R/probe/laws-one/house/build" ua.zentix.destruction.law.Joined "$@"
