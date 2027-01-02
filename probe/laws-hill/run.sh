#!/bin/sh
# ./run.sh <class of ua.zentix.destruction.law> [args]: the law on land that is not flat. Once before: ../laws-solid-c/run.sh Run, ../laws-one/house/run.sh Home .4 4 1 5 1 (../laws-lead/joined/run.sh says how).
# OLD=1: with the lead's own Blown and Stand, for what has to be the same. STAND=1: with its Stand alone. BUILT=1: as built.
set -e
L=$(cd "$(dirname "$0")" && pwd); R=$(cd "$L/../.." && pwd); out=${TMPDIR:-/tmp}/laws-hill${OLD:+-old}${STAND:+-stand}; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
cp="$R/probe/laws-solid-c/build/classes:$R/probe/laws-one/house/build:$(cat $R/probe/destruction-law/build/classpath):$R/probe/laws-one/solid/build"
if [ -z "$BUILT" ]; then
  rm -rf $out; mkdir -p $out/src
  { echo "package air;"; cat $R/probe/laws-one/air/Euler.java; } > $out/src/Euler.java
  law=$(ls $R/probe/laws-lead/joined/*.java | grep -v /Blown.java)
  if [ -n "$OLD" ]; then mine=$R/probe/laws-lead/joined/Blown.java; else mine=$(ls $L/law/*.java $L/java/*.java); [ -z "$STAND" ] || mine=$(echo "$mine" | grep -v law/Stand); fi
  javac -nowarn -d $out -cp "$cp" $out/src/Euler.java $L/air/*.java $R/probe/laws-lead/twenty/*.java $R/probe/laws-lead/laws/Through.java $law $L/flat/*.java $mine 2>&1 | grep -v '^Note' || true
fi
main=$1; shift
exec java $OPT -Ddoor=ua.zentix.destruction.law.Joined -Xmx${HEAP:-6g} -cp "$out:$cp" ua.zentix.destruction.law.$main "$@"
