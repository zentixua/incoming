#!/bin/sh
# Trial T15: pressure in a tunnel with a corner, rooms and a cave with two mouths against published tables, a town's streets against the gas equations. ./run.sh   (ONLY='open|cave': some; OUT=folder; OPT=-Dways=false: the front as it was before front/Ways.java)
# First: cd ../../mod && ./gradlew :effects:joltData; cd ../probe/destruction-law && ../../mod/gradlew -q classpath
# The laws are compiled as they stand; of Room a copy gets one method more, that reads what it has worked out.
set -e
cd "$(dirname "$0")"
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
cp=$(cat ../destruction-law/build/classpath)
src=../../mod/effects/src
rm -rf build; mkdir -p build/src/air build/src/blast build/out
for f in Flow Mesh World; do { echo "package air;"; cat ../laws-one/air/$f.java; } > build/src/air/$f.java; done
cp ../laws-one/house/java/air/Room.java build/src/air/
for f in Wave Room Charge Blast Worn Water Harm Numbers; do cp $src/blast/java/ua/zentix/blast/law/$f.java build/src/blast/; done
sed -i "/^        Fireball.burns(1);/d" build/src/blast/Blast.java  # a warming-up of the picture, no part of the law
echo 'package org.jetbrains.annotations; import java.lang.annotation.*; @Target(ElementType.TYPE_USE) public @interface Nullable {}' > build/src/Nullable.java
sed -i -e 's/^            spaces = null;/            seen = spaces; spaces = null;/' -e 's/^    void clear() {/    private Spaces seen;\n    \/** Peak, Pa, and push, Pa s, of the gases in a cell, by the law'"'"'s own sum over time. *\/\n    public double[] gasAt(int x, int y, int z) { int c = in.get(key(x, y, z)); if (c < 0 || seen == null) return new double[2]; Load l = seen.load(seen.of[c], -1); return new double[]{l.peak, l.impulse}; }\n\n    void clear() {/' build/src/blast/Room.java
grep -q "seen = spaces" build/src/blast/Room.java && grep -q gasAt build/src/blast/Room.java
javac -nowarn -d build/out -cp "$cp" build/src/*.java $src/base/java/ua/zentix/base/api/Shock.java $src/base/java/ua/zentix/base/api/Indoors.java $src/base/java/ua/zentix/base/api/Roofs.java build/src/air/*.java build/src/blast/*.java ../laws-one/house/java/front/*.java ../laws-ways/ours/Town.java $(find java -name '*.java') 2>&1 | grep -v ^Note || true
mkdir -p "${OUT:-results}"
printf '%s\n' "55 1" "57 1" "46 1" "55 3" "57 3" "46 3" closed open cave town | grep -E "${ONLY:-.}" | xargs -P "${JOBS:-4}" -I{} sh -c 'OPT="-Dways=true $OPT"; main="ua.zentix.destruction.law.T15 $2"; [ "$2" = town ] && main="front.Town ../laws-ways/theirs/street-tnt.txt"; java $OPT -Xmx1500m -cp "$1" $main > "${OUT:-results}/$(echo "$2" | tr " " -).txt" 2>&1' - "build/out:$cp" {}
