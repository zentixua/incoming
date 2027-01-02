#!/bin/sh
# ./blast.sh Burst [metres a second of a flame through still gas] [wrinkles]: F8, gas lit in a room, on the blast's own air.
# ./blast.sh Same kW seconds: L2, one fire in one room by the slow air and by the blast's.
set -e
H=$(cd "$(dirname "$0")" && pwd); L=$H/../../mod/laws/src; out=${OUT:-$H/build}/blast; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS; rm -rf "$out"; mkdir -p "$out"
javac -nowarn -d "$out" $(find "$L/law/java" "$L/main/java" -name '*.java') "$H"/trial2/*.java
case $1 in Burst) m=ua.zentix.destruction.law.Burst;; *) m=ua.zentix.fire.law.$1;; esac; shift
exec java -cp "$out" $m "$@"
