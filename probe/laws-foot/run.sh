#!/bin/sh
# ./run.sh get : once; the trials of other branches that ask the foot (build-city's published houses, the 49 real cases, laws-wind-2's Row), laid in build/from, and what the laws are built on. Needs the network.
# ./run.sh build [name] : this tree's law with all of them, into build/<name>; the name lets two laws stand side by side. STAND, BREAK: other sources for these two.
# AS=name ./run.sh <main class> [arguments] : a trial on it. OPT: for the JVM. What each does stands at its head.
set -e
H=$(cd "$(dirname "$0")" && pwd); R=$(cd "$H/../.." && pwd); P=$R/probe; F=$H/build/from; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
if [ "$1" = get ]; then
  (cd $R/mod && ./gradlew --daemon -q :effects:joltData); (cd $P/destruction-law && ../../mod/gradlew -q classpath)
  J=$P/laws-solid-c/build/jars; mkdir -p $J $F; find ~/.gradle/caches \( -name 'fastutil-8.5.12.jar' -o -name 'annotations-24.1.0.jar' \) -exec cp {} $J/ \;
  git -C $R fetch -q origin +claude/stihiya:refs/remotes/origin/claude/stihiya; git -C $R fetch -q origin +claude/laws-cases:refs/remotes/origin/claude/laws-cases
  for f in Blow City Damage Nuke Pushes; do git -C $R show origin/claude/stihiya:probe/build-city/java/$f.java > $F/$f.java; done
  # a wall that has given hands nothing more on: what it bore until then it has passed on, never more (foundation.md, section 6); build-city's trial went on pushing the house with it until it was out of the way. OPT=-Dmore=true: as it was
  python3 - $F/Blow.java <<'P'
import sys
p = sys.argv[1]; s = open(p).read()
for a in ('if (way == 0 && from[k] == i - sx && now < round)', 'if (way == 4 && from[k] == i - 1 && now < round)'):
    assert s.count(a) == 1
    s = s.replace(a, 'if ((MORE || gone[i] == 0) && ' + a[4:])
s = s.replace('    static double FINE =', '    static final boolean MORE = Boolean.getBoolean("more");\n    static double FINE =', 1)
open(p, 'w').write(s)
P
  for f in Real Exam Small; do git -C $R show origin/claude/laws-cases:probe/laws-cases/java/$f.java > $F/$f.java; done
  (cd $P/laws-one/solid && ./run.sh Table .3 > /dev/null); (cd $P/laws-one/house && ./run.sh Home .4 4 1 5 1 > /dev/null)
  $P/laws-fast/run.sh Today 5000 110 0 3 > /dev/null
  exit 0
fi
cp="$P/laws-fast/build:$P/laws-one/house/build:$(cat $P/destruction-law/build/classpath):$P/laws-one/solid/build"
if [ "$1" = build ]; then
  o=$H/build/${2:-now}; rm -rf $o; mkdir -p $o/c $o/t; e=$R/mod/effects/src; C=$P/laws-solid-c; M=$R/mod/src/main/java/ua/zentix/incoming/nuclear/model
  cp $C/java/*.java $o/c; [ -z "$STAND" ] || cp "$STAND" $o/c/Stand.java; [ -z "$BREAK" ] || cp "$BREAK" $o/c/Break.java
  L=$e/destruction/java/ua/zentix/destruction/law; T=$e/test/java/ua/zentix/destruction/law
  javac -nowarn -proc:none -d $o/t -cp "$cp:$C/build/jars/*" $(ls $L/*.java | grep -v '/Break.java') $e/base/java/ua/zentix/base/api/Material.java $e/base/java/ua/zentix/base/api/Shock.java $(grep -v '^#' $C/needs.txt | sed "s|^|$e/|") \
    $T/Town.java $T/Stuffs.java $T/Buildings.java $o/c/*.java
  mkdir -p $o/u; javac -nowarn -proc:none -d $o/u -cp "$o/t:$cp:$C/build/jars/*" $P/laws-lead/twenty/*.java $P/laws-lead/joined/*.java $P/laws-lead/laws/Through.java $F/*.java $M/HobBlast.java $M/BlastModel.java $M/Solve.java $H/java/*.java
  exit 0
fi
main=$1; shift
exec java -Xmx${HEAP:-4g} $OPT -Ddoor=ua.zentix.destruction.law.Joined -cp "$H/build/${AS:-now}/u:$H/build/${AS:-now}/t:$cp:$P/laws-solid-c/build/jars/*" ua.zentix.destruction.law.$main "$@"
