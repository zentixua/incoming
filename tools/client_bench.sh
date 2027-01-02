#!/usr/bin/env bash
# What the mod costs a client, by system: the same scenes every time, in a town made here, one table. Needs no prepared map, runs with a card and without one.
#
#   tools/client_bench.sh [--only idle,salvo,…] [--rounds 1] [--out <dir>] [--sodium | --photon | --vanilla] [--size 1920x1080] [--quality OFF|LOW|MEDIUM|HIGH] [--weak] [--no-card-passes] [--undrawn]
#   tools/client_bench.sh table <dir> [<dir> …]       the tables again; several folders: side by side, as before and after
#
# Scenes: idle; map (the strike map open); salvo (30 cruise missiles at the town); raid (3 minutes of all kinds); tower (one falls); fire (a burning street); near, two, far (15 kt at 1.2 km, two such 900 m apart, both sites loaded first so that they go off together, not in the round unless named; one at 6 km);
# city (1 Mt beside the town, 4.5 km); first (near again, in a game started anew). Each begins in the untouched world; one burst that is not counted goes before all. One round: about 40 minutes without a card, by the length of the scenes some 20 with one.
# Of each: frames; the render thread's and the tick's processor time by system, garbage and who makes it, all threads (async-profiler); the frame cut into pieces, each with its time on the card and
# on the processor, its calls of the driver and the bytes given to the card (devtest DevBench, tools/gl_count); the smoke's passes on the card (-Dmatter.passes); collections; memory of the card.
# Without a card the processor draws: the pieces' card column and every "driver" number mean nothing, the smoke is coarser (-Dmatter.bricks=192), frames are few: read our own code's time, garbage and calls there.
# --quality: the mod's Effects quality for the run (else MEDIUM, what a player begins with). OFF without a card is how the rest of the mod is measured there: with the smoke computed by the processor
# a frame takes a second and holds twenty ticks' work.
# --weak: a weak computer as far as one can be had here: 6 GB heap, four threads, OpenGL 4.1 without compute shaders (Mesa alone can be told so). --no-card-passes: without the stamps between the smoke's passes.
# --undrawn: without a card, to read our own code's time a frame: draws and computes are counted and dropped, the picture is black and frames come by the dozen a second, as a player has them, so work done
# a frame and work done a tick have their true shares. With --quality OFF: the smoke waits for answers of the card that never come.
# Files: mod/run/bench/<name>/<scene>.<round>.{tsv,prof,passes,png}, the picture from the scene's end; the recordings stay beside them (.jfr).
set -euo pipefail
cd "$(dirname "$0")/.."
D=tools/dev_client.sh RUN=mod/run/client world=mod/run/sandbox/saves/incoming_sandbox
AP=4.2 AP_SHA=1d8faf6cfcbf63efdbdbc1d324f1822515987c455ac377fcfcd53b5ce6243d2b
if [ "${1:-}" = table ]; then shift; exec python3 tools/client_bench.py "$@"; fi
only=idle,map,salvo,raid,tower,fire,near,far,city,first rounds=1 out= view=--sodium size= weak= quality=MEDIUM passes=-Dmatter.passes=true
while [ $# -gt 0 ]; do
  case "$1" in
    --only) only=$2; shift ;; --rounds) rounds=$2; shift ;; --out) out=$2; shift ;; --sodium|--photon) view=$1 ;; --vanilla) view= ;; --size) size=$2; shift ;; --quality) quality=${2^^}; shift ;; --weak) weak=1 ;; --no-card-passes) passes= ;; --undrawn) export INCOMING_GL_UNDRAWN=1 ;;
    *) awk 'NR > 1 && /^#/ { sub(/^# ?/, ""); print; next } NR > 1 { exit }' "$0"; exit 2 ;;
  esac; shift
done
source tools/soft_gl.sh
card=1; by_lease || xvfb_on_card || card=
kind=${view#--}
out=${out:-mod/run/bench/$(git rev-parse --short HEAD)$(git diff --quiet HEAD || echo +edits)-${kind:-vanilla}-${quality,,}${size:+-$size}${weak:+-weak}${passes:+-passes}${INCOMING_GL_UNDRAWN:+-undrawn}}; mkdir -p "$out"; out=$(realpath "$out")

profiler() {
  local home=${INCOMING_PROFILER_HOME:-$HOME/.cache/incoming-async-profiler}
  ASPROF="$home/async-profiler-$AP-linux-x64/bin/asprof"
  [ -x "$ASPROF" ] && return
  mkdir -p "$home"
  curl -fsSL "https://github.com/async-profiler/async-profiler/releases/download/v$AP/async-profiler-$AP-linux-x64.tar.gz" -o "$home/new.tgz" && echo "$AP_SHA  $home/new.tgz" | sha256sum -c --quiet && tar xzf "$home/new.tgz" -C "$home" && rm "$home/new.tgz"
}
profiler

stops=$PWD/mod/build/bench-stops.log; rm -f "$stops"*
flags="$passes -Xlog:safepoint,gc*:file=$stops:utctime:filecount=0 -XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints"
if command -v gcc > /dev/null; then
  mkdir -p mod/build; gcc -shared -fPIC -O1 -o mod/build/libglcount.so tools/gl_count/count.c -ldl; flags="$flags -Dorg.lwjgl.opengl.libname=$PWD/mod/build/libglcount.so"
else [ -z "${INCOMING_GL_UNDRAWN:-}" ] || { echo "--undrawn needs gcc" >&2; exit 1; }; echo "no gcc: the calls of the driver are not counted" >&2; fi
if [ -z "$card" ]; then size=${size:-320x200}; flags="$flags -Dmatter.bricks=192"; export INCOMING_SOFT_HEAP=${INCOMING_SOFT_HEAP:-5g} INCOMING_SOFT_RESERVE_MB=${INCOMING_SOFT_RESERVE_MB:-1000}; fi
if [ -n "$weak" ]; then
  export MESA_GL_VERSION_OVERRIDE=4.1FC MESA_GLSL_VERSION_OVERRIDE=410 INCOMING_SOFT_HEAP=6g
  flags="$flags -Xmx6g -XX:ActiveProcessorCount=4"; INCOMING_JAVA_WRAP="taskset -c 0-3"; export INCOMING_JAVA_WRAP
fi
export INCOMING_CLIENT_JVM="$flags ${INCOMING_CLIENT_JVM:-}"

# its settings and its world are changed here, and it is stopped at the end: never somebody else's client
[ "$($D status)" = "not running" ] || { echo "a dev client of this checkout is open or waits for the card: tools/dev_client.sh stop" >&2; exit 1; }
config=$RUN/config/incoming-client.toml
# the client's own settings come back as they were
if [ -f "$config" ]; then cp "$config" "$out/.config"; fi
trap '$D stop > /dev/null 2>&1 || true; if [ -f "$out/.config" ]; then mv "$out/.config" "$config"; else rm -f "$config"; fi' EXIT
[ -d "$world" ] || { INCOMING_SANDBOX_START=900 tools/sandbox.sh start --size 640x360; tools/sandbox.sh stop; }
say() { $D cmd "$1" > /dev/null 2>&1 || true; }
# always from the kept town: without a view dev_client.sh goes on in the ruins of the last scene
begin() { rm -rf "$RUN/saves/client-bench"; $D start client-bench "$@" $view ${size:+--size "$size"}; }
# the mod rehearses its programs and a strike's code in a session's first seconds, minutes where a processor draws: nothing is measured meanwhile
rehearsed() {
  local i log=$RUN/logs/latest.log
  for i in $(seq 150); do
    grep -aq "landing rehearsed" "$log" && { [ "$quality" = OFF ] || [ -n "$weak" ] || grep -aq "rehearsal over\|rehearsal given up" "$log"; } && return
    sleep 2
  done
  echo "the rehearsals did not end within 5 min: the first scene holds a part of them" >&2
}

kept="$(git rev-parse --path-format=absolute --git-common-dir)/../mod/run/dev-worlds/client-bench"
if [ ! -d "${INCOMING_WORLDS:-}/client-bench" ] && [ ! -d "$kept" ]; then
  begin --from "$world"
  for c in 'gamerule doDaylightCycle false' 'gamerule doWeatherCycle false' 'gamerule doMobSpawning false' 'gamerule commandModificationBlockLimit 200000' 'time set noon' 'weather clear' 'kill @e[type=!player]' 'gamemode spectator' \
      'tp @s 0.5 78 20.5 180 12'; do say "$c"; done
  sleep 5
  # a town: streets of houses of wood and of stone with floors and windows, eight by six, and a tower of sixteen floors in the middle of it
  for i in $(seq 0 7); do for k in $(seq 0 5); do
    x=$((-62 + i * 16)) z=$((-34 - k * 18)); [ "$i$k" = 32 ] || [ "$i$k" = 42 ] && continue
    m=$([ $(((i + k) % 2)) = 0 ] && echo oak_planks || echo stone_bricks) top=$((70 + (i * 3 + k * 5) % 9))
    say "fill $x 64 $z $((x + 10)) $top $((z + 11)) minecraft:$m hollow"
    say "fill $((x + 1)) 69 $((z + 1)) $((x + 9)) 69 $((z + 10)) minecraft:oak_planks"
    say "fill $((x + 3)) 66 $((z + 11)) $((x + 7)) 67 $((z + 11)) minecraft:glass_pane"
  done; done
  say "fill -8 64 -76 7 113 -61 minecraft:stone_bricks hollow"
  for y in $(seq 67 3 110); do say "fill -7 $y -75 6 $y -62 minecraft:smooth_stone"; say "fill -5 $((y + 1)) -61 4 $((y + 1)) -61 minecraft:glass_pane"; done
  for y in 65; do say "fill -1 $y -75 0 112 -62 minecraft:stone_bricks"; done
  for x in -46 -14 18 50; do for z in -36 -72 -108; do say "place feature minecraft:oak $((x - 3)) 64 $z"; say "summon cow $((x - 3)) 65 $((z + 4))"; say "summon villager $((x - 2)) 65 $((z + 5))"; done; done
  $D keep; $D stop
fi

# name, second zero, from, seconds, commands
scene() {
  case "$1" in
    idle) echo "now 5 30 " ;;
    map) echo "now 5 30 ui drone at:0,-90 scale:1" ;;
    salvo) echo "now 30 75 incoming salvo missile 30 45 at 0 65 -90 from 0 -1500" ;;
    raid) echo "now 0 180 incoming salvo drone 12 50 at 0 65 -90 from 300 -900;; @15 incoming salvo rocket 30 40 at -30 65 -80 from -500 -2500;; @35 incoming salvo missile 8 40 at 20 65 -100 from 200 -1500;; @55 incoming salvo loiter 6 30 at 0 65 -70 from 300 -800;; @75 incoming salvo shahed_238 8 50 at 0 65 -90 from 0 -1500;; @95 incoming salvo rocket 30 40 at 30 65 -90 from 500 -2500;; @115 incoming salvo missile 8 40 at -20 65 -100 from -200 -1500;; @135 incoming salvo drone 12 50 at 0 65 -90 from -300 -900" ;;
    tower) echo "now 50 50 incoming salvo missile 12 5 at 0 68 -61 from 0 1500" ;;
    fire) echo "now 75 45 incoming salvo drone 24 45 at 0 65 -80 from 0 -900;; @20 incoming salvo rocket 40 45 at 0 65 -80 from 0 -2500" ;;
    near|first) echo "flash 0 15 incoming nuke now at 0.5 65 -1200.5 15" ;;
    far) echo "flash 0 25 incoming nuke now at 0.5 65 -6000.5 15" ;;
    two) echo "flash 0 15 incoming nuke now at -449.5 65 -1115.5 15;; incoming nuke now at 450.5 65 -1115.5 15" ;;
    city) echo "flash 0 25 incoming nuke now at 0.5 65 -4500.5 1000" ;;
    *) echo "no scene $1" >&2; exit 2 ;;
  esac
}
# a scene that fails leaves nothing of an earlier run in its place
for s in ${only//,/ }; do scene "$s" > /dev/null; rm -f "$out/$s".[0-9]*.*; done
rm -f "$RUN"/bench/*.tsv
mkdir -p "$RUN/config"; printf 'effects_quality = "%s"\n' "$quality" > "$config"
begin
{ git log -1 --format='code %h of %cd' --date=short; git diff --quiet HEAD || echo 'and local edits'; cat "$RUN/dev/view"; echo "effects quality $quality"; echo "options: $INCOMING_CLIENT_JVM"; grep -m1 '^model name' /proc/cpuinfo; nproc
  grep -m1 -h 'OpenGL Renderer\|Backend library\|^renderer:' "$RUN/dev/client.out" || true; [ -z "$card" ] || nvidia-smi --query-gpu=name,driver_version,memory.total --format=csv,noheader 2>/dev/null || true; } | tee "$out/about"
take() {
  local s=$1 name=$1.$2 pid at from to; read -r zero from seconds commands <<< "$(scene "$s")"
  pid=$(cat "$RUN/dev/pid"); at=$(stat -c %s "$RUN/logs/latest.log")
  "$ASPROF" start -e ctimer -i 1ms --alloc 256k -o jfr -f "$out/$name.jfr" "$pid" > /dev/null
  $D bench "$name $zero $from $seconds $commands" || { "$ASPROF" stop "$pid" > /dev/null; tail -n 3 "$RUN/logs/latest.log" >&2; return 1; }
  "$ASPROF" stop -o jfr -f "$out/$name.jfr" "$pid" > /dev/null
  cp "$RUN/bench/$name.tsv" "$out/$name.tsv"
  # how it looked as it ended: whether the scene was the scene
  $D shot "bench-$name" --settle 0 > /dev/null && mv "$RUN/shots/bench-$name.png" "$out/$name.png" || true
  # the log tells the time of this machine's clock, the table may be made on another
  date "+zone %z" > "$out/$name.passes"
  tail -c +$((at + 1)) "$RUN/logs/latest.log" | grep -a 'PASSES\|Nuclear detonation\|bricks of\|Can.t keep up\|failed\|ERROR' >> "$out/$name.passes" || true
  "$(dirname "$(cat "$RUN/dev/java")")/java" tools/BenchProfile.java "$out/$name.jfr" "$(awk -F'\t' '$1 == "from_ms" { print $2 }' "$out/$name.tsv")" "$(awk -F'\t' '$1 == "to_ms" { print $2 }' "$out/$name.tsv")" 1 "$out/$name.tsv" "$stops" 2> /dev/null > "$out/$name.prof"
}
rehearsed
$D bench "warm flash 0 6 incoming nuke now at 0.5 65 -1500.5 15" > /dev/null || true
for r in $(seq "$rounds"); do for s in ${only//,/ }; do
  # the first burst of a session, before Java has compiled its code: what a player meets
  if [ "$s" = first ]; then $D stop > /dev/null; begin > /dev/null; rehearsed; else $D again > /dev/null; fi
  [ "$s" != two ] || { say 'forceload add -450 -1116'; say 'forceload add 450 -1116'; }
  sleep 5
  take "$s" "$r" || echo "scene $s failed" | tee -a "$out/about"
done; done
$D stop > /dev/null
python3 tools/client_bench.py "$out" | tee "$out/table.md"
