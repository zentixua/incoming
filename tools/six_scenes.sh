#!/usr/bin/env bash
# Six whole events by which what players are shown is compared before and after a change: frames at the same seconds, the sound, and what the server told the player, by packet.
#   tools/six_scenes.sh <label> [house|drone|grad|fall|fire|hall|flats|tower|cave|cave-today|weapons …] [--film <fps> | --told]     none named: the six; cave: a great burst in a cave, from before its mouth. The sandbox must run (tools/sandbox.sh start, with a card: start gpu --exact)
#   tools/six_scenes.sh table <label> …                                                what was told, scene by scene, the labels beside each other
# weapons: every weapon into the same flats, a full Grad salvo and thirty Shahed-136 on a street. A pair of two ways of breaking: ORG_GRADLE_PROJECT_law=old tools/sandbox.sh start …, tools/six_scenes.sh old weapons, stop; the same with new. In one game, started with law=new: tools/sandbox.sh fx 'law old', 'law new'.
# --film: a clip of each in place of frames (a card). --told: no frames, the sound and what was told, as fast as the scene lasts. Out: mod/run/sandbox/fx/out/six-<label>-<scene>/; sound: .wav beside the frames.
set -euo pipefail
cd "$(dirname "$0")/.."
out=mod/run/sandbox/fx/out
declare -A effect=([house]='lab blast-cottage' [drone]='six drone' [grad]='six grad' [fall]='lab cut' [fire]='lab fire' [hall]='six hall' [flats]='six flats' [tower]='six tower' [cave]='lab cave' [cave-today]='lab cave-today')
weapons=(drone shahed-238 lancet rocket tomahawk kh-101 bunker grad-full raid)
for w in "${weapons[@]}"; do effect[$w]="six $w"; done
declare -A at=([house]=0.1,0.4,1,3,8 [drone]=0.1,0.4,1,3,8 [grad]=1,3,6,9,14 [fall]=0.3,1,2,4,10 [fire]=5,20,40 [hall]=0.1,0.4,1,3,8 [flats]=0.1,0.4,1,3,8 [tower]=0.1,0.4,1,3,8 [cave]=0.3,0.8,1.5,3,8 [cave-today]=0.3,0.8,1.5,3,8)
for w in "${weapons[@]}"; do at[$w]=0.1,0.4,1,3,8; done
at[grad-full]=1,5,10,20,30 at[raid]=1,3,7,12,25
order=(house drone grad fall fire hall)
if [ "${1:?a label or table}" = table ]; then
  shift
  exec python3 - "$out" "$@" <<'P'
import json, pathlib, sys
out, labels = pathlib.Path(sys.argv[1]), sys.argv[2:]
print("| scene | told, KB | worst tick, KB | worst second, KB | by what, KB (packets) |\n|---|---|---|---|---|")
for s in "house drone flats tower grad fall fire hall cave-today cave shahed-238 lancet rocket tomahawk kh-101 bunker grad-full raid".split():
    for l in labels:
        f = out / f"six-{l}-{s}" / "capture.json"
        if not f.exists():
            continue
        t = json.loads(f.read_text())["sent"]
        top = sorted(t["kinds"].items(), key=lambda k: -k[1][1])[:6]
        print(f"| {s} {l} | {t['bytes'] / 1024:.1f} | {t['worstTick'] / 1024:.1f} | {t['worstSecond'] / 1024:.1f} | " + ", ".join(f"{k} {b / 1024:.1f} ({n})" for k, (n, b) in top) + " |")
P
fi
label=$1 fps= told= scenes=(); shift
while [ $# -gt 0 ]; do
  case "$1" in
    --film) fps=$2; shift 2 ;;
    --told) told=1; shift ;;
    weapons) scenes+=("${weapons[@]}"); shift ;;
    *) [ -n "${effect[$1]:-}" ] || { echo "no scene $1" >&2; exit 2; }; scenes+=("$1"); shift ;;
  esac
done
[ ${#scenes[@]} -gt 0 ] || scenes=("${order[@]}")
for s in "${scenes[@]}"; do
  name=six-$label-$s last=${at[$s]##*,}
  if [ -n "$fps" ]; then tools/sandbox.sh clip "$name" "${effect[$s]}" "$last" --fps "$fps"
  elif [ -n "$told" ]; then tools/sandbox.sh shot "$name" "${effect[$s]}" --at none --wav "$last" --no-swap
  else tools/sandbox.sh shot "$name" "${effect[$s]}" --at "${at[$s]}" --wav "$last" --no-swap; fi
done
"$0" table "$label"
