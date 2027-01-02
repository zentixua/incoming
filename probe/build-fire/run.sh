#!/bin/sh
# ./run.sh <trial> [args]: the fire's laws outside the game. Trials: trial/*.java, each says its own args. Uses the sources of the game's own law (`mod/laws`).
set -e
H=$(cd "$(dirname "$0")" && pwd); R=$(cd "$H/../.." && pwd); out=${OUT:-$H/build}; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
C=$HOME/.gradle/caches/modules-2/files-2.1; cp=
for j in junit-jupiter-api-5 junit-platform-commons-1 opentest4j-1 apiguardian-api-1; do cp=$cp:$(find "$C" -name "$j*.jar" -not -name '*sources*' | head -1); done
L=$R/mod/laws/src
[ -n "$BUILT" ] || { rm -rf "$out"; mkdir -p "$out"; javac -nowarn -d "$out" -cp "$cp" $(ls $L/main/java/ua/zentix/fire/law/*.java | grep -v Burning) $L/main/java/ua/zentix/laws/keys/*.java $L/main/java/ua/zentix/base/api/Roofs.java $L/main/java/ua/zentix/base/api/Indoors.java "$H"/trial/*.java $L/test/java/ua/zentix/fire/law/*.java; }
m=$1; shift
exec java -ea -Xmx4g $OPT -cp "$out:$cp" "ua.zentix.fire.law.$m" "$@"
