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
# what else is read of it: the push each face has had, for the cracks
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

    /** The worked air, to be looked at and not touched; null: there is none, or the answer has been given. */
    Air air() { return air; }
}
J
# and another: what goes through a face of the air just now, for who shows it
sed -i '$d' $D/destruction/law/Air.java
cat >> $D/destruction/law/Air.java <<'J'

    /** What goes out of a block of it by a face just now (0 +x, 1 -x, 2 +y, 3 -y, 4 +z, 5 -z): kg a second, and W over the open air's; below 0: in. */
    double[] through(int i, int face) {
        int k = face / 2, f = (face & 1) == 0 ? i : i - by[k];
        float v = u[k][f] * wide[k][f];
        int from = v >= 0 ? f : f + by[k];
        double kg = mass[from] * v * ((face & 1) == 0 ? 1 : -1), kelvin = (P0 + G1 * e[from]) / (287 * mass[from]);
        return new double[]{kg, kg * 1005 * (kelvin - 288.15)};
    }
    double kg(int i) { return mass[i]; }
}
J
of laws-solid-c/java/Stand.java | sed 's/private long\[\] bore;/long[] bore;/; s/private long\[\] loads()/long[] loads()/' > $D/destruction/law/Stand.java
grep -q '^    final double\[\] had, most, owed' $D/destruction/law/Blown.java && grep -q '^    long\[\] loads()' $D/destruction/law/Stand.java && grep -q '^    long\[\] bore;' $D/destruction/law/Stand.java || { echo "the law's text has changed where this script opens it" >&2; exit 1; }
# how a plate bears, for the laws and for today's way alike: that one has strength vary by place, the laws' own stuffs are even; and what a wind presses, which has its trial's name here for Airs is ours
of laws-solid-c/java/Break.java | sed '/static double uneven(/,/}/s/return 1;/return .85 + .3 * hash(x, y, z);/; s/\(double weak = \|m\.weak = \)uneven(x, y, z)/\1s.uneven() ? uneven(x, y, z) : 1/; s/^    static double onFace(/    public static double onFace(/' > $D/destruction/law/Break.java
of laws-solid-c/java/Gusts.java > $D/destruction/law/Gusts.java
grep -q 's.uneven() ? uneven' $D/destruction/law/Break.java && grep -q 'return .85 + .3 \* hash' $D/destruction/law/Break.java && grep -q 'public static double onFace' $D/destruction/law/Break.java || { echo "Break has changed where this script opens it" >&2; exit 1; }
# of the trial's stand-in for front and gas the law uses one answer
{ printf 'package ua.zentix.destruction.law;\n\n/** Of a push that breaks a plate, the share it bore until it did. */\nfinal class Bore {\n    private Bore() {}\n\n'; of laws-solid-c/java/Blast.java | sed -n '/static double bore(/,/^    }/p'; echo '}'; } > $D/destruction/law/Bore.java
if [ -n "$2" ]; then
  c2=$(git rev-parse --short=9 "$2^{commit}")
  # its air is the law's with what several charges ask beside; it has a name of its own here, for the doors above are laid on the other
  for f in Village Many Lie Air Read; do git show "$c2:probe/laws-two/java/$f.java" | sed 's/^import front\.OneFront;/import ua.zentix.laws.front.OneFront;/; s/Blast\.bore(/Bore.bore(/g; s/\bTown\.key\b/Places.key/g; s/\bAir\b/QuickAir/g; s/Blown\.REACH/5/g' > $D/destruction/law/$(echo $f | sed 's/^Air$/QuickAir/').java; done
  # threads are the caller's to give
  sed -i 's/\.parallelStream()/.stream()/g; s/\.parallel()//g' $D/destruction/law/Village.java
  grep -q '^    final double\[\] had, most, pace' $D/destruction/law/Many.java && ! grep -q parallel $D/destruction/law/Village.java || { echo "the law of several charges has changed where this script opens it" >&2; exit 1; }
  echo "$c2" > mod/laws/src/law/several.txt
fi
# the twenty buildings, and the two small helps they call
V=mod/laws/src/law/test/ua/zentix/destruction/law; mkdir -p $V
of laws-lead/twenty/Twenty.java > $V/Twenty.java
{ printf 'package ua.zentix.destruction.law;\n\nimport java.util.*;\n\n/** What the twenty call of an older trial. */\nfinal class Trial {\n'; of laws-trial-force/java/ua/zentix/destruction/law/Trial.java | sed -n '/static List<int\[\]> blocks(/,/^    }/p; /static Town storeys(/,/^    }/p'; echo '}'; } > $V/Trial.java
# the real cases with the bands that were written before any law was run on them (#1699), and the houses they borrow
git show 751b38ce:probe/laws-cases/java/Real.java > $V/Real.java
{ printf 'package ua.zentix.destruction.law;\n\n/** The house of the trials that the real cases borrow. */\nfinal class Cases {\n'; of laws-solid-c/java/Cases.java | sed -n '/static Town home(/,/^    }/p; /static Town wood()/p'; echo '}'; } > $V/Cases.java
echo "$c" > mod/laws/src/law/commit.txt
moved "$T/after"
if [ -f "$T/before" ]; then diff "$T/before" "$T/after" > "$T/diff" && echo "$c: nothing moved in $(wc -l < "$T/after") scenes" || { echo "$c: moved ('<' before, '>' after):"; cat "$T/diff"; }; else cat "$T/after"; fi
[ -z "$SHOW" ] || { rm -r "$D"; if [ -d "$T/was" ]; then cp -r "$T/was" "$D"; git checkout -q -- mod/laws/src/law/commit.txt; fi; }
