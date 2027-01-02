#!/bin/sh
# ./run.sh : the front's two numbers against the 130 places they were fitted to (#1668). The reference is worked out first, some three minutes on four cores, and kept in $KEEP. Once before: ../joined/run.sh says what.
set -e
cd "$(dirname "$0")"; R=$(cd ../../.. && pwd); KEEP=${KEEP:-${TMPDIR:-/tmp}/laws-lead-shade}; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
mkdir -p "$KEEP"; [ -f "$KEEP/out/s_99_20.txt" ] || { cp reference.sh shade.cpp slit.cpp "$KEEP"; bash "$KEEP/reference.sh" > /dev/null; }
cp="$R/probe/laws-one/house/build:$(cat $R/probe/destruction-law/build/classpath)"; rm -rf "$KEEP/java"; mkdir -p "$KEEP/java"; javac -nowarn -d "$KEEP/java" -cp "$cp" TrialFit.java
exec java -Dreference="$KEEP/out" -cp "$KEEP/java:$cp" ua.zentix.destruction.law.TrialFit ${@:-0.7:2 2:2}
