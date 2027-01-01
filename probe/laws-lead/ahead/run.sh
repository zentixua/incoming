#!/bin/sh
# ./run.sh 8 8: a burst said ahead (runs, kg). Town.java here is the trials' own with a note of what is asked.
set -e
cd "$(dirname "$0")"; R=$(cd ../../.. && pwd); cp="$R/probe/laws-one/house/build:$(cat $R/probe/destruction-law/build/classpath):$R/probe/laws-one/solid/build"; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
rm -rf build; mkdir -p build; javac -nowarn -d build -cp "$cp" *.java ../twenty/Twenty.java
exec java -Xmx4g -cp "build:$cp" ua.zentix.destruction.law.Ahead "$@"
