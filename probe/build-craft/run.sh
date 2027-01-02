#!/bin/sh
# ./run.sh <main class> args: a craft as land of its own, made quick (docs/design/laws/build-craft.md). Once before: cd ../../mod && ./gradlew :effects:joltData, then in ../destruction-law ../../mod/gradlew -q classpath. NEW=1: compile anew.
set -e
cd "$(dirname "$0")"; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
R=$(cd ../.. && pwd); L=$R/probe/laws-lead; S=$R/probe/laws-solid-c; lib=$(cat $R/probe/destruction-law/build/classpath); B=${B:-build/run}
if [ ! -d $B/out ] || [ -n "$NEW" ]; then
  rm -rf $B; mkdir -p $B/src $B/out
  # the plates' law without its uneven strength, which hangs on the place in the world
  sed 's/return .85 + .3 \* hash(x, y, z);/return 1;/' $R/mod/effects/src/destruction/java/ua/zentix/destruction/law/Break.java > $B/src/Break.java
  # the front asks whoever owns the place whether a block of it breaks, and may be asked between blocks
  sed 's/^package front;/package ua.zentix.destruction.law;/;s/^import ua.zentix.destruction.law.*//;s/Break.ask(cells, /of.land.ask(/g;s/Break.ask(of.land, /of.land.ask(/g;s/        int high();/        int high();\n        default long ask(int x, int y, int z, double p, double i, double wx, double wy, double wz) { return Break.ask(this, x, y, z, p, i, wx, wy, wz); }/;s/float at(int dx, int dy, int dz, boolean impulse) {/float at(double dx, double dy, double dz, boolean impulse) {/;s/int m = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))), k = 0;/double m = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))); int k = 0;/;s/float mean(int dx, int dy, int dz, boolean impulse) {/float mean(double dx, double dy, double dz, boolean impulse) {/;s/dx \/ (double) s, fy = dy \/ (double) s, fz = dz \/ (double) s/dx \/ s, fy = dy \/ s, fz = dz \/ s/' $R/probe/laws-one/house/java/front/OneFront.java > $B/src/OneFront.java
  sed 's/^import front.OneFront;//' $L/joined/Blown.java > $B/src/Blown.java
  # the lead's quick air with its numbers open to the joint
  sed 's/private final float/final float/;s/private float\[\]/float[]/;s/private final int\[\] by;/final int[] by;/;s/private final int\[\]\[\] rim/final int[][] rim/;s/private double longest/double longest/;s/private boolean step(/boolean step(/;s/private void joins/void joins/;s/private void draws/void draws/;s/private void leads/void leads/;s/private void holds(int y)/void holds(int y)/;s/private double outEnergy/double outEnergy/;s/private int first/int first/;s/private int i(/int i(/;s/private boolean sky(/boolean sky(/;s/private float before/float before/;s/private void rims/void rims/;s/GRAV = 9.81f, //;s/static final int X = 0/static float GRAV = 9.81f;\n    final float[] there;\n    static final int X = 0/;s/        anew(l);/        there = f(); anew(l);/;s/? 0 : 1;$/? 0 : 1;\n        System.arraycopy(air, 0, there, 0, all);/;s/        air\[i(x, y, z)\] = 1;/        air[i(x, y, z)] = 1; there[i(x, y, z)] = 1;/;/private void draws/,/^    }/s/air\[i(/there[i(/g;s/private final int run;/final int run;/;s/private double gave/double gave/;s/outSmoke, gave;/outSmoke, gave;/' $L/joined/Air.java > $B/src/Air.java
  javac -nowarn -proc:none -d $B/out -cp "$lib" $B/src/*.java $L/joined/Gas.java $S/java/Stand.java $S/java/Run.java $S/java/Cases.java $S/java/Blast.java $R/mod/effects/src/base/java/ua/zentix/base/api/Shock.java java/*.java 2>&1 | grep -v ^Note || true
fi
main=$1; shift
exec java $OPT -Xmx3g -cp "$B/out:$lib" ua.zentix.destruction.law.$main "$@"
