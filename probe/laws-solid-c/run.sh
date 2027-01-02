#!/bin/sh
# The law of support, push and braces: ./run.sh Run [v [case]] | Same | Charges | Mined | Against. Needs JARS: a folder with fastutil and the jetbrains annotations.
set -e
cd "$(dirname "$0")"
unset JAVA_TOOL_OPTIONS
JARS=${JARS:-build/jars}
if [ -z "$BUILT" ]; then
  rm -rf build/classes; mkdir -p build/classes
  e=../../mod/effects/src
  javac -nowarn -proc:none -d build/classes -cp "$JARS/*" $(ls $e/destruction/java/ua/zentix/destruction/law/*.java | grep -v '/Break.java') $e/base/java/ua/zentix/base/api/Material.java $e/base/java/ua/zentix/base/api/Shock.java $(grep -v '^#' needs.txt | sed "s|^|$e/|") \
    ../../mod/effects/src/test/java/ua/zentix/destruction/law/Town.java ../../mod/effects/src/test/java/ua/zentix/destruction/law/Stuffs.java ../../mod/effects/src/test/java/ua/zentix/destruction/law/Buildings.java java/*.java
fi
main=$1; shift
exec java -Xmx${HEAP:-3g} $OPT -cp "build/classes:$JARS/*" ua.zentix.destruction.law.$main "$@"
