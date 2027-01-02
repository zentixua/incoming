#!/bin/sh
# tools/laws_without.sh [rounds]: a world played without the engine of consequences and given back to it (mod/effects/src/lab, world/Without). Three starts a round: houses are struck and the power goes in the middle; without the
# engine a player empties the chests and builds; the engine comes back. Ends with 1 if what he built is gone or anything is there twice. Some minute and a half a round.
set -u
cd "$(dirname "$0")/../mod"
D=effects/run/without; rm -rf "$D"; mkdir -p "$D"
printf 'level-type=minecraft\\:flat\ngenerate-structures=false\nspawn-monsters=false\nspawn-animals=false\nmax-tick-time=-1\nserver-port=0\nonline-mode=false\n' > "$D/server.properties"
echo eula=true > "$D/eula.txt"
OUT="$D/all.log"; : > "$OUT"
n=0
while [ $n -lt "${1:-5}" ]; do
    for engine in on off on; do LAB_WITHOUT=$engine ./gradlew --daemon -q :effects:runPartsCut >> "$OUT" 2>&1; done
    n=$((n + 1))
done
grep -hE "WITHOUT |law failed|engine failed|stays as it is|error:" "$OUT" | sed 's/.*\]: //' | cut -c1-300
echo "$(grep -c ': right' "$OUT") houses right, $(grep -c 'WRONG' "$OUT") wrong"
[ "$(grep -c ': right' "$OUT")" -gt 0 ] && ! grep -q "WRONG" "$OUT"
