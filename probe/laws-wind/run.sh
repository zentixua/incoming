#!/bin/sh
# ./run.sh build : once; the law as it is and the cases of #1699 (branch claude/laws-cases, or CASES: a folder with its java). Before it: `cd mod && ./gradlew :effects:joltData`, `cd probe/destruction-law && ../../mod/gradlew -q classpath`.
# ./run.sh Exam [again | v id] | TwentyAll | Winds ... : a trial on this folder's Stand and Break. OFF=1,3 leaves those changes out (all: 1,2,3,4,5,6,7 is the law as it is). BUILT=1: do not compile again. CLASSES: a copy of build/classes to run instead.
set -e
H=$(cd "$(dirname "$0")" && pwd); R=$(cd "$H/../.." && pwd); b=$H/build; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=$R/probe/laws-solid-c; A=$R/probe/laws-one
cp="$S/build/classes:$A/house/build:$(cat $R/probe/destruction-law/build/classpath):$A/solid/build"
if [ "$1" = build ]; then
  mkdir -p $S/build/jars $b/cases; find ~/.gradle/caches -name 'fastutil-8.5.12.jar' -o -name 'annotations-24.1.0.jar' | while read j; do cp "$j" $S/build/jars/; done
  [ -d $S/build/classes ] || (cd $S && ./run.sh Same > /dev/null)
  [ -d $A/solid/build ] || (cd $A/solid && ./run.sh Table .3 > /dev/null)
  [ -d $A/house/build ] || (cd $A/house && ./run.sh Home .4 4 1 5 1 > /dev/null)
  cp $S/java/Turned.java $b/cases/; for f in Real Exam Small; do if [ -n "$CASES" ]; then cp $CASES/$f.java $b/cases/; else git -C $R show origin/claude/laws-cases:probe/laws-cases/java/$f.java > $b/cases/$f.java; fi; done
fi
if [ -z "$BUILT" ]; then rm -rf $b/classes; mkdir -p $b/classes; javac -nowarn -proc:none -d $b/classes -cp "$cp" $b/cases/*.java $R/probe/laws-lead/twenty/*.java $R/probe/laws-lead/joined/*.java $R/probe/laws-lead/laws/Through.java $H/java/*.java; fi
[ "$1" != build ] || exit 0
main=$1; shift
exec java $OPT -Doff=$OFF -Xmx6g -cp "${CLASSES:-$b/classes}:$cp" ua.zentix.destruction.law.$main "$@"
