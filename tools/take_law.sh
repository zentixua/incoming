#!/usr/bin/env bash
# The trial of the new law of bursts (lab/Burst): takes the law's five files from a commit of claude/laws-lead into the effects lab, unchanged but for one name.
#   tools/take_law.sh 5e77e72b1
# The law is measured with the plates' law `Break` in which every block of a material is equally strong (probe/laws-solid-c/run.sh replaces `uneven` by 1); the game's own makes each a
# little weaker or stronger by its place in the world, and today's way must keep that. So the law brings that `Break` along as `EvenBreak`.
set -euo pipefail
cd "$(dirname "$0")/.."
from=${1:?commit of claude/laws-lead}
law=mod/effects/src/lab/java/ua/zentix/destruction/law front=mod/effects/src/lab/java/front
mkdir -p "$law" "$front"
named() { sed 's/\bBreak\b/EvenBreak/g'; }
rm -f "$law"/Gas.java "$law"/Air.java
air=; for a in Gas Air; do ! git cat-file -e "$from:probe/laws-lead/joined/$a.java" 2>/dev/null || air+=" probe/laws-lead/joined/$a"; done   # the quick air came with 13623e62a
for f in probe/laws-lead/joined/Blown $air probe/laws-solid-c/java/Stand probe/laws-solid-c/java/Blast; do git show "$from:$f.java" | named > "$law/$(basename $f).java"; done
git show "$from:probe/laws-one/house/java/front/OneFront.java" | named > "$front/OneFront.java"
git show "$from:mod/effects/src/destruction/java/ua/zentix/destruction/law/Break.java" | sed 's/return .85 + .3 \* hash(x, y, z);/return 1;/' | named > "$law/EvenBreak.java"
grep -q 'return 1;' "$law/EvenBreak.java" || { echo "the place of uneven() has changed in Break" >&2; exit 1; }
