#!/bin/sh
# ./run.sh <trial> [args]: the fire's laws outside the game. Trials: trial/*.java, each says its own args.
set -e
H=$(cd "$(dirname "$0")" && pwd); out=${OUT:-$H/build}; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
[ -n "$BUILT" ] || { rm -rf "$out"; mkdir -p "$out"; javac -Xlint:all -nowarn -d "$out" $(find "$H/java" "$H/trial" -name '*.java'); }
m=$1; shift
exec java -ea -Xmx4g $OPT -cp "$out" "$m" "$@"
