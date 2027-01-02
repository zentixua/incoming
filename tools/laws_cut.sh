#!/bin/sh
# tools/laws_cut.sh [lives]: the power goes in the middle of an event, in a real server, again and again (mod/effects/src/lab, world/Cut). Each life of the process is halted at a moment drawn by chance, the next one goes
# on with the same world and says whether every house ended as the one nobody disturbed, its chest had once. Some twenty seconds a life. Ends with 1 if one did not.
set -u
cd "$(dirname "$0")/../mod"
export LAB_CUT="${1:-10}"
D=effects/run/cut; rm -rf "$D"; mkdir -p "$D"
printf 'level-type=minecraft\\:flat\ngenerate-structures=false\nspawn-monsters=false\nspawn-animals=false\nmax-tick-time=-1\nserver-port=0\nonline-mode=false\n' > "$D/server.properties"
echo eula=true > "$D/eula.txt"
OUT="$D/all.log"
n=0
while [ $n -le $((LAB_CUT + 2)) ]; do
    [ -d "$D/world/data/zentix_laws" ] && cp -r "$D/world/data/zentix_laws" "$D/laws-$n" && cp -r "$D/world/region" "$D/region-$n"
    ./gradlew --daemon -q :effects:runPartsCut > "$D/life.log" 2>&1
    cat "$D/life.log" >> "$OUT"
    grep -hE "CUT |law failed|engine failed|stays as it is|/ERROR\]" "$D/life.log" | sed 's/.*\]: //' | cut -c1-700
    n=$((n + 1))
    grep -q "life $LAB_CUT house 3" "$D/life.log" && break
done
echo "$(grep -c ': the same' "$OUT") houses the same, $(grep -c 'nothing was given' "$OUT") never begun, $(grep -c 'NOT THE SAME' "$OUT") not the same"
! grep -q "NOT THE SAME" "$OUT"
