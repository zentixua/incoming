#!/bin/sh
# The trial of docs/design/laws/trial-force.md, on plain Java 21. ./run.sh <part>: hand mast brace push bridge mined order <0-3> sweep <from> <to> exact blow wild whole near speed <0 or storeys>.
# What they printed: results/. First: cd ../../mod && ./gradlew :effects:joltData. BUILT=1: do not compile again. counter <part>: what the reviewer broke (group <0.01 or 1>, wild, near, hang, house, reach, store, break, inv <fine> <strength> <tough> <corner|bridge|cottage>).
# falls <folder> <part> <of>: the game's own buildings, as text made from the client jar: python3 ../destruction-law/gallery/nbt2txt.py client.jar build/in $(cat buildings.txt); its rows: falls.py.
set -e
cd "$(dirname "$0")"
[ -f ../destruction-law/build/classpath ] || (cd ../destruction-law && ../../mod/gradlew -q classpath)
cp=$(cat ../destruction-law/build/classpath)
mkdir -p build/classes
[ -n "$BUILT" ] || javac -nowarn -d build/classes -cp "$cp" java/ua/zentix/destruction/law/*.java ../destruction-law/gallery/java/ua/zentix/destruction/law/Names.java 2>&1 | grep -v "JAVA_\|_JAVA" || true
# EVEN=1: today's law without what it draws by place (uneven strength, which of two blocks is crushed), to tell that from a real dependence on the axes
if [ -n "$EVEN" ]; then
  mkdir -p build/even
  sed 's/return .85 + .3 \* hash(x, y, z);/return 1;/' ../../mod/effects/src/destruction/java/ua/zentix/destruction/law/Break.java | sed 's/return ((h ^ h >>> 32) & 0xFFFFFF) .*/return .4;/' > build/even/Break.java
  javac -nowarn -d build/even -cp "$cp" build/even/Break.java 2>&1 | grep -v "JAVA_\|_JAVA" || true
  cp="build/even:$cp"
fi
main=Trial
if [ "$1" = counter ]; then main=Counter; shift; fi
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
exec java ${JVM:--Xmx6g} -cp "$cp:build/classes" ua.zentix.destruction.law.$main "$@"
