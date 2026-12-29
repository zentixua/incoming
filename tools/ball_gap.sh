#!/usr/bin/env bash
# What a nuclear ball's light on the world really costs while the burst goes on, and where. Whole bursts of 15 kt, each in the same small village on flat ground put
# back before it, with the light's shadows off and as shipped in turn; every frame cut into pieces without a gap (client/fx/layer/FrameChain), the card and the processor.
#
#   tools/ball_gap.sh [--sodium | --photon] [--rounds 2] [--far '3000 1000'] [--seconds 9] [--size 2560x1600]
#
# Needs no prepared map: the world is made here (the sandbox's flat one) and kept as `ball-gap`. About 8 minutes on a card. Prints a table for each distance: every piece off,
# shipped and the difference, then the longest frame of each second. The files: mod/run/client/gap/.
set -euo pipefail
cd "$(dirname "$0")/.."
view=() rounds=2 far='3000 1000' seconds=9
while [ $# -gt 0 ]; do
  case "$1" in
    --sodium|--photon) view+=("$1") ;; --rounds) rounds=$2; shift ;; --far) far=$2; shift ;; --seconds) seconds=$2; shift ;; --size) view+=(--size "$2"); shift ;;
    *) awk 'NR > 1 && /^#/ { sub(/^# ?/, ""); print; next } NR > 1 { exit }' "$0"; exit 2 ;;
  esac; shift
done
D=tools/dev_client.sh world=mod/run/sandbox/saves/incoming_sandbox
trap '$D stop > /dev/null 2>&1 || true' EXIT
if [ ! -d "$world" ]; then tools/sandbox.sh start --size 640x360; tools/sandbox.sh stop; fi
rm -rf mod/run/client/saves/ball-gap mod/run/client/gap
$D start ball-gap --from "$world" ${view[@]+"${view[@]}"}
say() { $D cmd "$1" > /dev/null 2>&1 || true; }
for c in 'gamerule doDaylightCycle false' 'gamerule doWeatherCycle false' 'gamerule doMobSpawning false' 'time set noon' 'weather clear' 'kill @e[type=!player]' 'tp @s 0.5 66 0.5 180 4'; do say "$c"; done
sleep 5
# hollow houses with windows in rows toward the burst, the nearest 14 blocks off
for x in -44 -28 -12 6 22 38; do for z in -26 -44 -62 -80; do
  say "fill $x 65 $z $((x + 8)) $((70 + (x + z) % 3)) $((z + 8)) minecraft:oak_planks hollow"
  say "fill $((x + 3)) 66 $((z + 8)) $((x + 5)) 67 $((z + 8)) minecraft:glass_pane"
done; done
for z in -20 -38 -56; do say "summon cow 2 65 $z"; say "summon villager -2 65 $z"; say "place feature minecraft:oak 16 65 $z"; done
$D keep
# one that is not counted: the first burst of a game makes programs and starts its smoke late
$D gap "shipped $seconds 00_first_shipped incoming nuke now at 0.5 65 -3000.5 15"
rm -f mod/run/client/gap/00_first_shipped.tsv
k=0
for r in $(seq "$rounds"); do for d in $far; do for way in off shipped; do
  $D again > /dev/null
  sleep 5
  k=$((k + 1))
  $D gap "$way $seconds $(printf '%02d' $k)_${d}_$way incoming nuke now at 0.5 65 -$d.5 15"
done; done; done
python3 - "$far" <<'P'
import collections, glob, sys
runs = collections.defaultdict(list)
for f in sorted(glob.glob("mod/run/client/gap/*.tsv")):
    _, far, way = f.split("/")[-1][:-4].split("_", 2)
    r = dict(piece={}, second=[])
    for line in open(f):
        a = line.rstrip("\n").split("\t")
        if a[0] == "piece": r["piece"][a[1]] = (float(a[2]), float(a[3]))
        elif a[0] == "second": r["second"].append(a[1:])
        else: r[a[0]] = a[1]
    runs[far, way].append(r)
for far in sys.argv[1].split():
    off, on = runs[far, "off"], runs[far, "shipped"]
    print(f"\n{far} m, ms a frame, a number for each burst; card and processor")
    names = list(dict.fromkeys(n for r in on + off for n in r["piece"]))
    order = {n: i for r in on for i, n in enumerate(r["piece"])}
    names.sort(key=lambda n: order.get(n, 99))
    mean = lambda rs, n, i: sum(r["piece"].get(n, (0, 0))[i] for r in rs) / len(rs)
    show = lambda rs, n, i: " ".join(f"{r['piece'].get(n, (0, 0))[i]:6.2f}" for r in rs)
    w = 7 * len(on)
    print(f" {'piece':24} {'card off':>{w}} {'shipped':>{w}} {'more':>6} | {'processor off':>{w}} {'shipped':>{w}} {'more':>6}")
    for n in names:
        print(f" {n:24} {show(off, n, 0):>{w}} {show(on, n, 0):>{w}} {mean(on, n, 0) - mean(off, n, 0):6.2f} | {show(off, n, 1):>{w}} {show(on, n, 1):>{w}} {mean(on, n, 1) - mean(off, n, 1):6.2f}")
    t = lambda rs, i: [sum(v[i] for v in r["piece"].values()) for r in rs]
    line = lambda v: " ".join(f"{x:6.2f}" for x in v)
    d = lambda i: sum(t(on, i)) / len(on) - sum(t(off, i)) / len(off)
    print(f" {'whole frame':24} {line(t(off, 0)):>{w}} {line(t(on, 0)):>{w}} {d(0):6.2f} | {line(t(off, 1)):>{w}} {line(t(on, 1)):>{w}} {d(1):6.2f}")
    for key, what in (("swap", "between frames"), ("behind", "card behind at the end"), ("mhz", "clock, MHz"), ("watts", "power, W"), ("frames", "frames")):
        print(f" {what:24} {' '.join(r[key].rjust(6) for r in off):>{w}} {' '.join(r[key].rjust(6) for r in on):>{w}}")
    for way, rs in (("off", off), ("shipped", on)):
        for r in rs:
            print(f" {way}: second, frames, longest frame, its dearest pieces")
            for s in r["second"]: print(f"   {s[0]:>2} {s[1]:>4} {s[2]:>7}  {s[3]}")
print("\nA piece lasts until the card has done all asked before its mark. `card behind` far above 0: the card sets the pace; near 0: it waits for the processor, and a piece's time on the card is then the processor's.")
P
