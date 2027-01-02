#!/bin/sh
# ./run.sh <what> [args]: the trials of docs/design/laws/laws-core.md. Once before: cd ../../mod && ./gradlew :effects:joltData; cd ../probe/destruction-law && ../../mod/gradlew -q classpath (for fastutil and the annotations; any folder with both jars does as JARS).
# The core is compiled first and alone, with nothing but the JDK on its path. BUILT=1: as it was built last.
set -e
cd "$(dirname "$0")"
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
E=../../mod/effects/src; C=../laws-solid-c/java; L=~/.gradle/caches/modules-2/files-2.1
J=${JARS:+$JARS/*}; J=${J:-$(ls $L/it.unimi.dsi/fastutil/8.5.12/*/fastutil-8.5.12.jar $L/org.jetbrains/annotations/24.1.0/*/annotations-24.1.0.jar | tr '\n' ':')}
if [ -z "$BUILT" ]; then
  rm -rf build; mkdir -p build/core build/laws build/trial build/src/ua/zentix/destruction/law
  javac -Xlint:all,-serial -d build/core $(find core -name '*.java')
  # the plates' law without its uneven strength, which hangs on the place in the world
  sed 's/return .85 + .3 \* hash(x, y, z);/return 1;/' $E/destruction/java/ua/zentix/destruction/law/Break.java > build/src/ua/zentix/destruction/law/Break.java
  javac -nowarn -proc:none -d build/laws -cp "build/core:$J" -sourcepath build/src:$E/destruction/java:$E/base/java:$C:../laws-one/house/java $(find solvers -name '*.java') $C/Stand.java $C/Blast.java
  javac -Xlint:all,-serial -d build/trial -cp "build/core:build/laws:$J" $(find trial -name '*.java')
fi
main=$1; shift
exec java -XX:+UseSerialGC -Xmx${HEAP:-6g} $OPT -cp "build/trial:build/laws:build/core:$J" ua.zentix.laws.trial.$main "$@"
