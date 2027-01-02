#!/bin/sh
# The wave from far off (mod/laws, Wash) on houses, outside the game: ./run.sh <class>. OPT: for the JVM. Each some seconds to a minute:
# Damage: published houses at published pressures (probe/build-city/MARK.md, M3). Nine: what nine storeys cost; argument: rounds, the last is told (4). Pushes: one peak, a longer and longer push. Turn: a house turned and mirrored
# (OPT=-Dopen=true: under a front that nothing weakens). Alone: TNT's front asked at once, as it was before, beside the wave. Why: why gas took so much more at a far house.
# Over: charges overhead and small ones beside a house, by the wave, by the front at once and by the gas.
set -e
cd "$(dirname "$0")"; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS; R=../../mod; N=$R/src/main/java/ua/zentix/incoming/nuclear/model; O=${TMPDIR:-/tmp}/build-push
rm -rf "$O"; mkdir -p "$O"
javac -nowarn -d "$O" $(find $R/laws/src/main $R/laws/src/law $R/laws/src/test -name '*.java' | grep -v 'Test\.java$') java/*.java $N/HobBlast.java $N/BlastModel.java $N/Solve.java 2>&1 | grep -v '^Note' || true
main=$1; shift
exec java $OPT -cp "$O" "ua.zentix.destruction.law.$main" "$@"
