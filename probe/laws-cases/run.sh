#!/bin/sh
# ./run.sh Real [id] : the plans, no law asked. ./run.sh Exam [v id] : the law on them. ./run.sh Cure : which number of the table, if any, brings a miss into its band.
# LEAD: a checkout of claude/laws-lead whose law is to be run (this one if not said). Needs once: `cd mod && ./gradlew :effects:joltData`, `cd probe/destruction-law && ../../mod/gradlew -q classpath`, then ./run.sh build.
set -e
H=$(cd "$(dirname "$0")" && pwd); R=${LEAD:-$(cd "$H/../.." && pwd)}; out=$H/build/$(echo "$R" | cksum | cut -d' ' -f1); unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
base=$(cat "$(cd "$H/../.." && pwd)/probe/destruction-law/build/classpath")
S=$R/probe/laws-solid-c; A=$R/probe/laws-one; cp="$out/classes:$S/build/classes:$A/house/build:$base:$A/solid/build"
if [ "$1" = build ]; then
  cp "$(cd "$H/../.." && pwd)/probe/destruction-law/build/classpath" $R/probe/destruction-law/build/classpath 2>/dev/null || { mkdir -p $R/probe/destruction-law/build; echo "$base" > $R/probe/destruction-law/build/classpath; }
  mkdir -p $S/build/jars; find ~/.gradle/caches -name 'fastutil-8.5.12.jar' -o -name 'annotations-24.1.0.jar' | while read j; do cp "$j" $S/build/jars/; done
  (cd $S && ./run.sh Same > /dev/null); (cd $A/solid && ./run.sh Table .3 > /dev/null); (cd $A/house && ./run.sh Home .4 4 1 5 1 > /dev/null); exit
fi
if [ -z "$BUILT" ]; then rm -rf $out/classes; mkdir -p $out/classes; javac -nowarn -proc:none -d $out/classes -cp "$cp" $R/probe/laws-lead/twenty/*.java $R/probe/laws-lead/joined/*.java $H/java/*.java; fi
if [ -n "$KNOBS" ]; then
  # the solid's own numbers as variables
  mkdir -p $out/knobs; python3 - $S/java/Stand.java $out/knobs/Stand.java <<'P'
import re, sys
s = open(sys.argv[1]).read()
def sub(a, b, n):
    global s
    s, k = re.subn(a, b, s)
    if k != n: sys.exit("the solid has other numbers now, look at run.sh: " + a)
sub(r'private static final double REACH = 3.45, BORNE = 1;', 'static double REACH = 3.45, SHEAR = .1; private static final double BORNE = 1;', 1)
sub(r'(?:private )?static final double (MARGIN|USUAL|BOTH|BRITTLE|NAILS) =', r'static double \1 =', 5 if 'BRITTLE' in s else 3)
if 'NAILS' not in s: sub(r'\? 1 : \.1\)', '? 1 : BRITTLE)', 1); sub(r'(?m)^    final int n;', '    static double BRITTLE = .1, NAILS = .1;\n    final int n;', 1)
sub(r'100 \* face', '1000 * SHEAR * face', 2)
sub(r'\.1 \* presses', 'SHEAR * presses', 1)
open(sys.argv[2], 'w').write(s)
P
  javac -nowarn -proc:none -d $out/classes -cp "$cp" $out/knobs/Stand.java
fi
main=$1; shift
exec java $OPT -Xmx6g -cp "$cp" ua.zentix.destruction.law.$main "$@"
