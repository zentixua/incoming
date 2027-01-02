#!/bin/sh
# The front between walls (docs/design/laws/front-between-walls.md) beside the gas equations in three dimensions. ./run.sh [judge|ours|far|time|same|faults|shells]; without a word: ours and far, some 20 s. OPT: for the JVM, as -Dways=false
# judge: works the equations again, some ten minutes on four processors; results/judge-*.txt are what it gave: scene, cells to a block, place, peak kPa, push Pa s, arrival ms.
# time: what it costs. same: every answer in 44 places as one number each, to hold two builds to the last bit. faults [which|all] [scenes] [seed] [say]: the five faults of #1780. shells <kg> <m> ...: shells by true distance in a strip.
# First: cd ../../mod && ./gradlew :effects:joltData; cd ../probe/destruction-law && ../../mod/gradlew -q classpath
set -e
cd "$(dirname "$0")"; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
narrow="free go57 go55 57 55 46 free8 in1" wide="ground free19 street7 street5 in3 in5 turn3 side3 cave"
if [ "$1" = judge ]; then
  mkdir -p build/judge results; javac -nowarn -d build/judge *.java ../laws-one/air/*.java
  : > results/judge-narrow.txt; : > results/judge-wide.txt
  for s in $narrow; do java -cp build/judge Judge $s 6 >> results/judge-narrow.txt; done
  for s in $wide; do java -cp build/judge Judge $s 4 >> results/judge-wide.txt; done
  exit
fi
cp=$(cat ../destruction-law/build/classpath)
mkdir -p build/src build/out; { echo "package front;"; cat Scenes.java; } > build/src/Scenes.java
javac -nowarn -d build/out -cp "$cp" build/src/Scenes.java ours/*.java ../laws-one/house/java/front/*.java ../../mod/effects/src/base/java/ua/zentix/base/api/Shock.java
run() { java -Xmx6g -Dways=true $OPT -cp "build/out:$cp" front."$@"; }
case "${1:-ours}" in
  time) run Time;;
  same) run Same;;
  shells) shift; javac -nowarn -d build/out -cp "build/out:$cp" shells/*.java; exec java -Xmx5g -Dways=true $OPT -cp "build/out:$cp" ua.zentix.destruction.law.Cone "$@";;
  faults) shift; run Faults "$@";;
  far) run Far 900;;
  ours) run Ours results/judge-narrow.txt go57 go55 57 55 46 in1; run Ours results/judge-wide.txt street7 street5 in3 in5 turn3 side3 cave; run Town theirs/street-tnt.txt; [ -n "$1" ] || run Far 900;;
esac
