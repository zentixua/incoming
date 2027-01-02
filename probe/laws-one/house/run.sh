#!/bin/sh
# Front, air and solid together in one house: ./run.sh House bear .3 0 1 5 19     (quick|bear, strength, scene 0 to 2, kg ...). First ../solid/run.sh Table .3, which builds the solid.
set -e
cd "$(dirname "$0")"
cp=$(cat ../../destruction-law/build/classpath):../solid/build
unset JAVA_TOOL_OPTIONS
if [ -z "$BUILT" ]; then
  rm -rf build; mkdir -p build/src/air
  for f in Flow Mesh World; do { echo "package air;"; cat ../air/$f.java; } > build/src/air/$f.java; done
  cp java/air/*.java build/src/air/
  sed 's/return .85 + .3 \* hash(x, y, z);/return Boolean.getBoolean("even") ? 1 : .85 + .3 * hash(x, y, z);/' ../../../mod/effects/src/destruction/java/ua/zentix/destruction/law/Break.java > build/src/Break.java
  javac -nowarn -d build -cp "$cp" build/src/Break.java build/src/air/*.java java/front/*.java java/house/*.java ../solid/*.java ../../../mod/effects/src/base/java/ua/zentix/base/api/Shock.java
fi
main=$1; shift
exec java $OPT -Xmx6g -cp "build:$cp" ua.zentix.destruction.law.$main "$@"
