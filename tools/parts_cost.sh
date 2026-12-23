#!/usr/bin/env bash
# Frame time and server ticks of the libraries' lab scenes in the game by the real clock (lab/client/Cost.java, the bench's observer from tools/stand):
#   tools/parts_cost.sh <name> [scene,scene…]      result: mod/effects/run/cost-<name>/report.md, pictures in cost/, recording.jfr
# The flames tell what they cost the card in log.txt, lines "[flames] card ms".
# LAB_MODS: folder of extra mods (Sodium, Iris…); LAB_PACK: a shader pack's file (needs Iris); LAB_CONFIG: a folder laid over config/;
# LAB_SIZE (2560x1600); LAB_JVM_MORE: JVM options, as -Dmatter.passes=true; LAB_JFC: a JFR settings file, its full path (profile).
# On the laptop the client takes the card through laptop_job.sh --gpu --wait; without systemd it runs on Xvfb and the CPU: only a check that it works,
# its times say nothing about a card.
set -euo pipefail
cd "$(dirname "$0")/.."; root=$PWD
[ $# -ge 1 ] || { sed -n '2,8p' "$0"; exit 2; }
name=$1 size=${LAB_SIZE:-2560x1600}
export LAB_COST=${2:-blast,blast,house,flats,fires,raid} LAB_SIZE=$size LAB_DIR=run/cost-$1
run=$root/mod/effects/run/cost-$name
rm -rf "$run"; mkdir -p "$run/mods" "$run/config"
export LAB_JVM="-Xmx6g ${LAB_JVM_MORE:-} -Dzentix.flames.cost=true -XX:StartFlightRecording=filename=$run/recording.jfr,settings=${LAB_JFC:-profile}"
cat > "$run/options.txt" <<'O'
onboardAccessibility:false
pauseOnLostFocus:false
renderDistance:12
simulationDistance:8
enableVsync:false
maxFps:260
particles:0
graphicsMode:1
fullscreen:false
soundCategory_master:0.0
tutorialStep:none
joinedFirstServer:true
O
if [ -n "${LAB_MODS:-}" ]; then cp "$LAB_MODS"/*.jar "$run/mods/"; fi
if [ -n "${LAB_CONFIG:-}" ]; then cp -r "$LAB_CONFIG"/. "$run/config/"; fi
printf 'enableShaders=false\ndisableUpdateMessage=true\n' > "$run/config/iris.properties"
if [ -n "${LAB_PACK:-}" ]; then
  mkdir -p "$run/shaderpacks"; cp "$LAB_PACK" "$run/shaderpacks/"
  printf 'enableShaders=true\nshaderPack=%s\ndisableUpdateMessage=true\n' "$(basename "$LAB_PACK")" > "$run/config/iris.properties"
fi
mod/gradlew -p tools/stand jar --console=plain -q
cp tools/stand/build/libs/stand*.jar "$run/mods/"
soft=; systemctl --user show-environment >/dev/null 2>&1 || soft=1
if [ -n "$soft" ]; then export LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe INCOMING_MATTER_BRICKS=${INCOMING_MATTER_BRICKS:-192}; fi
(cd mod && ./gradlew rigLaunch -PrigRun=:effects:runPartsClient "-PrigOut=cost-$name" --console=plain -q)
client=$root/mod/build/rig/cost-$name.sh
if [ -n "$soft" ]; then
  xvfb-run -a -s "-screen 0 ${size}x24" "$client" > "$run/log.txt" 2>&1 || true
else
  trap 'tools/gpu_lease.sh release >/dev/null 2>&1 || true' EXIT
  code=0
  tools/laptop_job.sh --gpu --wait "cost-$name" -- tools/nested_kwin.sh "wayland-incoming-cost" "${size%x*}" "$((${size#*x} + 40))" "$client" > "$run/log.txt" 2>&1 || code=$?
  [ "$code" = 0 ] || { tail -n 20 "$run/log.txt" >&2; exit "$code"; }
fi
grep -q 'LAB cost done' "$run/log.txt" || { grep -E 'ERROR|Exception|FAILURE' "$run/log.txt" | head -n 20 >&2; echo "did not finish: $run/log.txt" >&2; exit 1; }
python3 tools/parts_cost.py "$run" | tee "$run/report.md"
