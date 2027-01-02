#!/bin/sh
# probe/near-wall/run.sh [kg,kg...] [told]: the flats with a charge nearer and nearer (Nearer.java), on the law that is in mod/laws now.
cd "$(dirname "$0")/../.."; unset JAVA_TOOL_OPTIONS; O=$(mktemp -d); trap 'rm -rf "$O"' EXIT
javac -nowarn -d "$O" $(find mod/laws/src/main mod/laws/src/law mod/laws/src/test -name '*.java' | grep -v 'Test\.java$') probe/near-wall/*.java && java -Xmx6g -cp "$O" ua.zentix.destruction.law.${MAIN:-Nearer} "$@"
