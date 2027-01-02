#!/bin/sh
# tools/laws_take.sh <commit of laws-lead> [commit of laws-two] : takes the laws as they stand there into mod/laws and shows what moved: in the twenty buildings with a written expectation and in the engine's own scenes, before and after.
# The laws are laws-lead's: nothing in mod/laws/src/law is mended by hand, a fault goes to the pull request of laws-lead with its smallest case. SHOW=1: only what would move, the files are put back.
# The second: the law of several charges (Village, Many), until laws-lead holds it itself; without it that law stays as it is.
# Afterwards: cd mod && ./gradlew :laws:test, and laws/trials.sh.
set -e
cd "$(dirname "$0")/.."; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
c=$(git rev-parse --short=9 "$1^{commit}"); D=mod/laws/src/law/java/ua/zentix; T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
of() { git show "$c:probe/$1"; }
moved() { # <file>: every scene of the trial with what was lost in it
  rm -rf "$T/out"; mkdir "$T/out"
  javac -nowarn -d "$T/out" $(find mod/laws/src/main mod/laws/src/law mod/laws/src/test -name '*.java' | grep -v 'Test\.java$')
  java -cp "$T/out" ua.zentix.destruction.law.Moved > "$1"
}
[ ! -d "$D" ] || { moved "$T/before"; cp -r "$D" "$T/was"; }
mkdir -p $D/destruction/law $D/laws/front
of laws-one/house/java/front/OneFront.java | sed 's/^package front;/package ua.zentix.laws.front;/; s/Stuff\.of(ua\.zentix\.base\.api\.Material\.GLASS, 1)/&.even()/' > $D/laws/front/OneFront.java
for f in Air Gas Blown; do of laws-lead/joined/$f.java | sed 's/^import front\.OneFront;/import ua.zentix.laws.front.OneFront;/; s/Blast\.bore(/Bore.bore(/' > $D/destruction/law/$f.java; done
# what else is read of it: the push each face has had, for the cracks; and blocks a charge has cut by touch, which are gone from the first instant
sed -i 's/private final double\[\] had, most, owed/final double[] had, most, owed/' $D/destruction/law/Blown.java
# one door more: how fast and which way a broken block leaves, which the law knows and does not tell
sed -i '$d' $D/destruction/law/Blown.java
cat >> $D/destruction/law/Blown.java <<'J'

    /** m/s of a block the push took, by what it has had on each of its faces. */
    double[] speed(int i) {
        double[] v = new double[3];
        for (int k = 0; k < 6; k++) v[k / 2] += (k & 1) == 0 ? -had[6 * i + k] : had[6 * i + k];
        double all = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        for (int k = 0; k < 3; k++) v[k] = all == 0 ? 0 : v[k] / all * pace[i];
        return v;
    }

    void cut(int i) { gives[i] = true; gap[i] = .25; }
}
J
of laws-solid-c/java/Stand.java | sed 's/private long\[\] bore;/long[] bore;/; s/private long\[\] loads()/long[] loads()/' > $D/destruction/law/Stand.java
grep -q '^    final double\[\] had, most, owed' $D/destruction/law/Blown.java && grep -q '^    long\[\] loads()' $D/destruction/law/Stand.java && grep -q '^    long\[\] bore;' $D/destruction/law/Stand.java || { echo "the law's text has changed where this script opens it" >&2; exit 1; }
# the doors by which several lands share one air (Together, Airs): no number of a law is changed by them, and a building alone is answered to the last bit as without
patch -s -d mod/laws/src/law/java -p1 < mod/laws/src/law/doors.patch
# of the trial's stand-in for front and gas the law uses one answer
{ printf 'package ua.zentix.destruction.law;\n\n/** Of a push that breaks a plate, the share it bore until it did. */\nfinal class Bore {\n    private Bore() {}\n\n'; of laws-solid-c/java/Blast.java | sed -n '/static double bore(/,/^    }/p'; echo '}'; } > $D/destruction/law/Bore.java
if [ -n "$2" ]; then
  c2=$(git rev-parse --short=9 "$2^{commit}")
  for f in Village Many QuickAir QuickBare SlowAir Sky Read; do git show "$c2:probe/laws-two/java/$f.java" | sed 's/^import front\.OneFront;/import ua.zentix.laws.front.OneFront;/; s/Blast\.bore(/Bore.bore(/g; s/\bTown\.key\b/Places.key/g; s/b\.over(step, node)/b.at(step)[node]/' > $D/destruction/law/$f.java; done
  # threads are the caller's to give; the air is the quick one
  sed -i 's/\.parallelStream()/.stream()/g; s/\.parallel()//g' $D/destruction/law/Village.java
  sed -i 's/static boolean QUICK = .*/static final boolean QUICK = true;/; s/private final double\[\] had, most, asked/final double[] had, most, asked/; s|^    boolean on(double until) {|    void cut(int i) { gives[i] = true; gap[i] = .25; }\n&|' $D/destruction/law/Many.java
  grep -q 'void cut' $D/destruction/law/Many.java && grep -q 'QUICK = true' $D/destruction/law/Many.java && grep -q ' final double\[\] had, most, asked' $D/destruction/law/Many.java && ! grep -q parallel $D/destruction/law/Village.java || { echo "the law of several charges has changed where this script opens it" >&2; exit 1; }
  echo "$c2" > mod/laws/src/law/several.txt
fi
# the twenty buildings, and the two small helps they call
V=mod/laws/src/law/test/ua/zentix/destruction/law; mkdir -p $V
of laws-lead/twenty/Twenty.java > $V/Twenty.java
{ printf 'package ua.zentix.destruction.law;\n\nimport java.util.*;\n\n/** What the twenty call of an older trial. */\nfinal class Trial {\n'; of laws-trial-force/java/ua/zentix/destruction/law/Trial.java | sed -n '/static List<int\[\]> blocks(/,/^    }/p; /static Town storeys(/,/^    }/p'; echo '}'; } > $V/Trial.java
echo "$c" > mod/laws/src/law/commit.txt
moved "$T/after"
if [ -f "$T/before" ]; then diff "$T/before" "$T/after" > "$T/diff" && echo "$c: nothing moved in $(wc -l < "$T/after") scenes" || { echo "$c: moved ('<' before, '>' after):"; cat "$T/diff"; }; else cat "$T/after"; fi
[ -z "$SHOW" ] || { rm -r "$D"; if [ -d "$T/was" ]; then cp -r "$T/was" "$D"; git checkout -q -- mod/laws/src/law/commit.txt; fi; }
