#!/bin/sh
# ./run.sh <main class> [args]: what the air costs and what makes it quick. Once before: what ../laws-rooms/run.sh says. BUILT=1: as it was built. OPT: for java. JAVA: another one.
set -e
H=$(cd "$(dirname "$0")" && pwd); R=$(cd "$H/../.." && pwd); L=${LAW:-$R/probe/laws-lead}; out=${OUT:-$H/build}; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
cp="$R/probe/laws-solid-c/build/classes:$R/probe/laws-one/house/build:$(cat $R/probe/destruction-law/build/classpath):$R/probe/laws-one/solid/build"
[ -n "$BUILT" ] || { rm -rf $out; mkdir -p $out; javac -nowarn -d $out -cp "$cp" $L/twenty/*.java $L/joined/*.java $L/laws/Through.java $R/probe/laws-rooms/java/*.java $H/java/*.java; }
main=$1; shift
exec ${JAVA:-java} -Xmx8g -Ddoor=ua.zentix.destruction.law.Joined $OPT -cp "$out:$cp" ua.zentix.destruction.law.$main "$@"
