#!/bin/sh
# The solid's law of forces and moments made quick: ./run.sh [main class]. Needs probe/laws-trial-force beside it and, once, cd ../../../mod && ./gradlew :effects:joltData
set -e
cd "$(dirname "$0")"
[ -f ../../destruction-law/build/classpath ] || (cd ../../destruction-law && ../../mod/gradlew -q classpath)
cp=$(cat ../../destruction-law/build/classpath)
mkdir -p build
T=../../laws-trial-force/java/ua/zentix/destruction/law/Trial.java
[ -n "$BUILT" ] || javac -nowarn -d build -cp "$cp" *.java $T ../../destruction-law/gallery/java/ua/zentix/destruction/law/Names.java 2>&1 | grep -v JAVA_ || true
unset JAVA_TOOL_OPTIONS
main=${1:-Fast}; [ $# -gt 0 ] && shift
exec java $OPT -Xmx6g -cp "$cp:build" ua.zentix.destruction.law.$main "$@"
