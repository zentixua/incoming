#!/bin/sh
# ./run.sh [main class] [args]: the lead's trials of the solid. Needs probe/laws-trial-force of #1669 beside it, once `cd mod && ./gradlew :effects:joltData`, and ../laws-one/house/run.sh built once.
set -e
cd "$(dirname "$0")"
R=$(cd ../.. && pwd)
cp="$R/probe/laws-one/house/build:$(cat $R/probe/destruction-law/build/classpath):$R/probe/laws-one/solid/build"
unset JAVA_TOOL_OPTIONS
if [ -z "$BUILT" ]; then rm -rf build; mkdir -p build; javac -nowarn -d build -cp "$cp" $(find twenty laws seam -name '*.java' 2>/dev/null) 2>&1 | grep -v JAVA_ || true; fi
main=$1; shift
exec java $OPT -Xmx6g -cp "build:$cp" $main "$@"
