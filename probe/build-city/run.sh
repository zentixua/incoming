#!/bin/sh
# A city under one great burst, outside the game: ./run.sh <main class> [arguments]; what each does stands at its head. BUILT=1: do not compile again. OPT: for the JVM.
# Once before: ./get.sh
set -e
cd "$(dirname "$0")"; P=$PWD/lead/probe; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
cp="$P/laws-solid-c/build/classes:$P/laws-fast/build:$P/laws-one/house/build:$(cat $P/destruction-law/build/classpath):$P/laws-one/solid/build"
if [ -z "$BUILT" ]; then
  rm -rf build; mkdir -p build
  M=lead/mod/src/main/java/ua/zentix/incoming/nuclear/model
  javac -nowarn -d build -cp "$cp" java/*.java lead/probe/laws-lead/joined/Blown.java lead/probe/laws-lead/joined/Air.java lead/probe/laws-lead/joined/Gas.java $M/HobBlast.java $M/BlastModel.java $M/Solve.java
fi
main=$1; shift
exec java -Xmx8g $OPT -cp "build:$cp" ua.zentix.destruction.law.$main "$@"
