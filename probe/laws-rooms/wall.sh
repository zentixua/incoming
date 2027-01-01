#!/bin/sh
# The lead's fourteen walls against the full gas equations (../laws-lead/seam/Wall.java), by the new air. ./wall.sh [swing, .05]: what wears a swing away, in parts of the law's step.
set -e
H=$(cd "$(dirname "$0")" && pwd); L=$H/../laws-lead; o=$H/build/wall; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS; rm -rf $o; mkdir -p $o/src
sed -e 's/\bnew Gas(/new ua.zentix.destruction.law.Air(/g; s/\bGas air\b/ua.zentix.destruction.law.Air air/; s/for (Gas g : new Gas\[\]/for (ua.zentix.destruction.law.Air g : new ua.zentix.destruction.law.Air[]/; s/air.on(dt); free.on(dt);/air.tau = free.tau = SWING * Math.clamp(t * .01, 1e-4, 2e-3); air.on(dt); free.on(dt);/; s/static final int WAY/static final double SWING = Double.parseDouble(System.getProperty("swing", ".05")); static final int WAY/' $L/seam/Wall.java > $o/src/Wall.java
javac -nowarn -d $o $L/joined/Gas.java $H/java/Air.java $L/seam/Near.java $L/../laws-one/air/*.java $o/src/Wall.java 2>&1 | grep -v ^Note || true
java -Dswing=${1:-.05} -cp $o Wall $L/results/near-walls-a.txt $L/results/near-walls-b.txt
