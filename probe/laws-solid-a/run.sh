#!/bin/sh
# The solid in time, road A: ./run.sh Look   (any main class of java/). Java options in OPT, e.g. OPT="-Dtail=.2".
# Once: cd ../../mod && ./gradlew :effects:joltData
set -e
cd "$(dirname "$0")"
[ -f ../destruction-law/build/classpath ] || (cd ../destruction-law && ../../mod/gradlew -q classpath)
cp=$(cat ../destruction-law/build/classpath)
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
if [ -z "$BUILT" ]; then
  rm -rf build; mkdir -p build/src/air
  for f in Flow Mesh World; do { echo "package air;"; cat ../laws-one/air/$f.java; } > build/src/air/$f.java; done
  cp ../laws-one/house/java/air/*.java build/src/air/
  sed "s/return .85 + .3 \* hash(x, y, z);/return 1;/" ../../mod/effects/src/destruction/java/ua/zentix/destruction/law/Break.java > build/src/Break.java
  javac -nowarn -d build -cp "$cp" build/src/Break.java build/src/air/*.java ../laws-one/house/java/front/*.java ../../mod/effects/src/base/java/ua/zentix/base/api/Shock.java java/*.java ../destruction-law/gallery/java/ua/zentix/destruction/law/Names.java
fi
main=$1; shift
exec java $OPT -Xmx4g -cp "build:$cp" ua.zentix.destruction.law.$main "$@"
