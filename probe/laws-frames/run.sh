#!/bin/sh
# ./run.sh <main class> args: things that move (docs/design/laws/laws-frames.md). all.sh runs everything. Once before: cd ../../mod && ./gradlew :effects:joltData, then in ../destruction-law ../../mod/gradlew -q classpath.
set -e; B=${B:-build}
cd "$(dirname "$0")"; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
R=$(cd ../.. && pwd); L=$R/probe/laws-lead; S=$R/probe/laws-solid-c; H=$R/probe/laws-one/house; lib=$(cat $R/probe/destruction-law/build/classpath)
if [ -z "$BUILT" ]; then
  rm -rf $B; mkdir -p $B/src $B/out
  # the plates' law without its uneven strength, which hangs on the place in the world
  sed 's/return .85 + .3 \* hash(x, y, z);/return 1;/' $R/mod/effects/src/destruction/java/ua/zentix/destruction/law/Break.java > $B/src/Break.java
  # the front asks whoever owns the place whether a block of it breaks
  sed 's/^package front;/package ua.zentix.destruction.law;/;s/^import ua.zentix.destruction.law.*//;s/Break.ask(cells, /of.land.ask(/g;s/Break.ask(of.land, /of.land.ask(/g;s/        int high();/        int high();\n        default long ask(int x, int y, int z, double p, double i, double wx, double wy, double wz) { return Break.ask(this, x, y, z, p, i, wx, wy, wz); }/' $H/java/front/OneFront.java > $B/src/OneFront.java
  # a place between blocks can be asked about
  sed -i 's/float at(int dx, int dy, int dz, boolean impulse) {/float at(double dx, double dy, double dz, boolean impulse) {/;s/int m = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))), k = 0;/double m = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))); int k = 0;/;s/float mean(int dx, int dy, int dz, boolean impulse) {/float mean(double dx, double dy, double dz, boolean impulse) {/;s/dx \/ (double) s, fy = dy \/ (double) s, fz = dz \/ (double) s/dx \/ s, fy = dy \/ s, fz = dz \/ s/' $B/src/OneFront.java
  sed 's/^import front.OneFront;//' $L/joined/Blown.java > $B/src/Blown.java
  javac -nowarn -proc:none -d $B/out -cp "$lib" $B/src/*.java $L/joined/Gas.java $S/java/Stand.java $S/java/Run.java $S/java/Cases.java $S/java/Blast.java $R/mod/effects/src/base/java/ua/zentix/base/api/Shock.java java/*.java 2>&1 | grep -v ^Note || true
fi
main=$1; shift
exec java $OPT -Xmx3g -cp "$B/out:$lib" ua.zentix.destruction.law.$main "$@"
