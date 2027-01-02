#!/bin/sh
# ./run.sh <main class> [args]: several charges in one air (Many.java). Once before: as ../laws-lead/joined/run.sh says (laws-solid-c with fastutil and the annotations in its build/jars, laws-one/solid, laws-one/house).
# BUILT=1: as it was built. OPT: for java. FROZEN=1 with Same: the law alone on its own air, to be held against the same without.
set -e
H=$(cd "$(dirname "$0")" && pwd); R=$(cd "$H/../.." && pwd); L=$R/probe/laws-lead; out=${OUT:-$H/build}; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
cp="$R/probe/laws-solid-c/build/classes:$R/probe/laws-one/house/build:$(cat $R/probe/destruction-law/build/classpath):$R/probe/laws-one/solid/build"
[ -n "$BUILT" ] || { rm -rf $out; mkdir -p $out; E=$out.src; rm -rf $E; mkdir -p $E; { echo "package air;"; sed "s/^final class Euler/public final class Euler/" $R/probe/laws-one/air/Euler.java; } > $E/Euler.java; javac -nowarn -d $out -cp "$cp" $L/twenty/*.java $(ls $L/joined/*.java | grep -v '/Air.java\|/Rooms.java') $([ -n "$FROZEN" ] && echo $L/joined/Air.java $L/joined/Rooms.java || echo $H/java/Air.java $H/java/Rooms.java) $([ -n "$FROZEN" ] && echo $H/java/Same.java || ls $H/java/*.java | grep -v '/Air.java\|/Rooms.java') $H/java/air/*.java $E/Euler.java; }
main=$1; shift
exec java -Xmx10g $OPT -cp "$out:$cp" ua.zentix.destruction.law.$main "$@"
