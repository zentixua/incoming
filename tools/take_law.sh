#!/usr/bin/env bash
# The law of bursts as it stands on the branches that work it out, taken into the game unchanged but for names. Until mod/laws holds it this is its one copy here.
#   tools/take_law.sh <commit of laws-lead: one charge, solid, front> <commit of laws-two: any number of charges>
# The law is measured with the plates' law `Break` in which every block of a material is equally strong (probe/laws-solid-c/run.sh); the game's own makes each a little weaker or stronger by
# its place in the world, and today's way must keep that. So the law brings that `Break` along as `EvenBreak`; it goes with today's way.
set -euo pipefail
cd "$(dirname "$0")/.."
one=${1:?commit of claude/laws-lead} many=${2:?commit of laws-two}
law=mod/effects/src/destruction/java/ua/zentix/destruction/law
take() {   # commit, path without .java
    git show "$1:$2.java" | sed -e 's/\bBreak\b/EvenBreak/g' -e '/^import front\.OneFront;/d' -e 's/^package front;/package ua.zentix.destruction.law;/' -e '/^import ua\.zentix\.destruction\.law\./d' \
        -e 's/\bTown\.key\b/Ruin.key/g' > "$law/$(basename "$2").java"
}
for f in probe/laws-lead/joined/{Blown,Gas,Air} probe/laws-solid-c/java/{Stand,Blast} probe/laws-one/house/java/front/OneFront; do take "$one" "$f"; done
for f in Village Many QuickAir QuickBare SlowAir Sky Read; do take "$many" "probe/laws-two/java/$f"; done
# the quick air is the law's air; threads are the game's to give (Ruin), so the law asks for none of its own; what each face has had is read for the cracks
sed -i -e 's/static boolean QUICK = .*/static final boolean QUICK = true;/' -e 's/b\.over(step, node)/b.at(step)[node]/' -e 's/private final double\[\] had, most, asked/final double[] had, most, asked/' "$law/Many.java"
sed -i -e 's/\.parallelStream()/.stream()/g' -e 's/\.parallel()//g' "$law/Village.java"
git show "$one:$law/Break.java" | sed 's/return .85 + .3 \* hash(x, y, z);/return 1;/; s/\bBreak\b/EvenBreak/g' > "$law/EvenBreak.java"
grep -q 'return 1;' "$law/EvenBreak.java" || { echo "the place of uneven() has changed in Break" >&2; exit 1; }
# the seams asked of the law's authors: blocks a charge has cut by touch are gone from the first instant; loads and speeds are read
sed -i -e 's|^    boolean on(double until) {|    void cut(int i) { gives[i] = true; gap[i] = .25; }\n&|' "$law/Many.java" "$law/Blown.java"
sed -i -e 's/private final double\[\] had, most, owed, asked/final double[] had, most, owed, asked/' "$law/Blown.java"
sed -i -e 's/private long\[\] bore;/long[] bore;/' -e 's/private long\[\] loads()/long[] loads()/' "$law/Stand.java"
grep -q 'void cut(int i)' "$law/Many.java" && grep -q 'void cut(int i)' "$law/Blown.java" && grep -q ' final double\[\] had, most, owed' "$law/Blown.java" && grep -q '^    long\[\] loads()' "$law/Stand.java" && ! grep -q 'parallel' "$law/Village.java" && grep -q 'QUICK = true' "$law/Many.java" && grep -q ' final double\[\] had, most, asked' "$law/Many.java" || { echo "the law's text has changed where this script opens it" >&2; exit 1; }
