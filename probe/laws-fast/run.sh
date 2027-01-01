#!/bin/sh
# The trial of docs/design/laws/fast.md: ./run.sh <main class> [arguments]. Plain Java 21, no game. Needs what ../laws-one/house/run.sh needs (git archive origin/claude/laws-trial-force probe/laws-trial-force | tar x, :effects:joltData). BUILT=1: do not compile again. OPT: for the JVM.
set -e
cd "$(dirname "$0")"
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
[ -d ../laws-one/solid/build/ua ] || ../laws-one/solid/run.sh Table .4 > /dev/null
[ -d ../laws-one/house/build/ua ] || (cd ../laws-one/house && ./run.sh Home .4 4 1 5 1 > /dev/null)
cp=../laws-one/house/build:$(cat ../destruction-law/build/classpath):../laws-one/solid/build
if [ -z "$BUILT" ]; then
  mkdir -p build/src
  # laws-one's own solid, which can be handed a rest state found before (q and proof) instead of finding it; nothing else is changed
  python3 rest.py ../laws-one/solid build/src
  javac -nowarn -d build -cp "$cp" build/src/*.java java/*.java java/swift/*.java
fi
main=$1; shift
exec java $OPT -Xmx8g -cp "build:$cp" ua.zentix.destruction.law.$main "$@"
