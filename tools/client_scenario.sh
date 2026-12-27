#!/usr/bin/env bash
# Client checks that need a whole start of their own, without a window: a first launch, leaving and entering, a recording. How
# something looks, moves or sounds is tried in the running game (tools/dev_client.sh, tools/sandbox.sh).
#   tools/client_scenario.sh <scenario> [shaders] [dh] [voxy] [lss] [vista] [gpu]   → mod/run/scenario/screenshots, audio.wav, logs/latest.log
#   guide                 pictures of the player's guide (tools/guide_images.sh); INCOMING_GUIDE=recipes,map: only these sections
#   firstuse, firstuse-ru a new player's first screens in a fresh survival world, English or Russian
#   leak                  worlds entered and left, memory after each (LeakCheck)
#   replay                launches recorded by Flashback, then the recording played and rewound (ReplayCheck)
#   commands              INCOMING_COMMANDS='…;wait:nuke;shot:x' (CommandPlan), as tools/prod_client.py plays them on a player's pack
#   viewfx, matter-blocks camera feeds beside the main view; gas cells of blocks for the matter engine: cost and changes
# Vanilla: on a shared GPU slot when one is free, else on the CPU (tools/soft_gl.sh). shaders (Photon), dh, voxy, lss, vista and
# gpu: on the GPU alone, under the lease.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
RUN="$ROOT/mod/run/scenario"
mkdir -p "$RUN"
cat > "$RUN/alsoft.conf" <<CONF
[general]
drivers = wave
frequency = 22050
channels = stereo
sample-type = int16
[wave]
file = $RUN/audio.wav
CONF
# first launch: no welcome screen and no pause when the window does not have focus; without music - it is in audio.wav on top of the sound mod
[ -f "$RUN/options.txt" ] || cat > "$RUN/options.txt" <<OPT
onboardAccessibility:false
pauseOnLostFocus:false
renderDistance:12
simulationDistance:10
guiScale:2
soundCategory_master:1.0
soundCategory_ambient:1.0
soundCategory_music:0.0
tutorialStep:none
joinedFirstServer:true
OPT
# the player's manual is in English, as is the manual itself (docs/guide and docs/guide/ru take the same frames)
# firstuse runs in one language per launch (firstuse English, firstuse-ru Russian): a language reload after a world
# outgrows the CPU client's memory ceiling
case "${1:?scenario}" in
  guide|firstuse) LANG_CODE=en_us ;;
  firstuse-ru) LANG_CODE=ru_ru ;;
  *) LANG_CODE= ;;
esac
if [ -n "$LANG_CODE" ]; then
  if grep -q '^lang:' "$RUN/options.txt"; then sed -i "s/^lang:.*/lang:$LANG_CODE/" "$RUN/options.txt"; else echo "lang:$LANG_CODE" >> "$RUN/options.txt"; fi
fi
export INCOMING_SCENARIO="$1"
# viewfx uses the disposable sandbox's flat world. Add "vista" to test actual TV feeds;
# without it the same scenario checks the ordinary renderer. INCOMING_VIEWFX_FEEDS=4 exercises the cache bound.
if [ "$INCOMING_SCENARIO" = viewfx ] || [ "$INCOMING_SCENARIO" = matter-blocks ]; then export INCOMING_SANDBOX=1; fi
GPU= BESIDE=()
for opt in "${@:2}"; do
  case "$opt" in
    shaders)
      BESIDE+=(sodium iris)
      mkdir -p "$RUN/config"
      printf 'enableShaders=true\nshaderPack=Photon.zip\ndisableUpdateMessage=true\n' > "$RUN/config/iris.properties" ;;
    vista) BESIDE+=(vista moonlight) ;;
    dh) BESIDE+=(distanthorizons) ;;
    voxy) BESIDE+=(sodium voxy roxy forgified-fabric-api) ;;
    lss) BESIDE+=(lss) ;;
    gpu) GPU=1 ;;
    *) echo "unknown parameter: $opt (there are shaders, dh, voxy, lss, vista, gpu)" >&2; exit 2 ;;
  esac
done
INCOMING_BESIDE=$(IFS=,; echo "${BESIDE[*]}"); export INCOMING_BESIDE
# (INCOMING_CPU_ONLY=1, a machine without a GPU: on the CPU all the same, seconds a frame)
[ -z "${INCOMING_CPU_ONLY:-}" ] && [ -n "$INCOMING_BESIDE" ] && GPU=1
# an exclusive client never starts beside Artem's game (nested_kwin.sh checks again at admission); a refused run keeps the
# previous run's frames
if [ -n "$GPU" ]; then
  source "$ROOT/tools/gpu_lease.sh"
  artem_playing && { echo "Artem's game is running — leaving the GPU free" >&2; exit 75; }
fi
rm -rf "$RUN/screenshots"
export JAVA_HOME="${JAVA_HOME:-$HOME/.var/app/org.prismlauncher.PrismLauncher/data/PrismLauncher/java/java-runtime-delta}"
cd "$ROOT/mod"
if [ -z "$GPU" ]; then
  # Gradle only writes the launch script and exits, outside the client's memory ceiling; then the client alone runs in a
  # laptop_job --soft unit (idle CPU, ceiling, everything stopped with it), on a shared GPU slot if one is free, else on
  # the CPU (vanilla_display). Inside such a unit already (someone wrapped this script), the preparation shares its ceiling.
  source "$ROOT/tools/soft_gl.sh"
  # inside a --soft unit its admission already counted this client
  [ -n "${INCOMING_SOFT_UNIT:-}" ] || soft_mem_ok || exit 75
  soft_gl_env
  mkdir -p "$RUN/logs"
  "$ROOT/mod/gradlew" --no-daemon rigLaunch -PrigRun=runClientScenario -PrigOut=scenario -PscenarioDir=run/scenario -q --console=plain || exit 1
  name="scenario-$(tree_id "$ROOT")"
  [ -n "${INCOMING_SOFT_UNIT:-}" ] && { vanilla_display "$name" 1280 720 "bash $ROOT/mod/build/rig/scenario.sh"; exit $?; }
  exec "$ROOT/tools/laptop_job.sh" --soft "$name" -- bash -c 'source "$1/tools/soft_gl.sh"; vanilla_display "$2" 1280 720 "bash $1/mod/build/rig/scenario.sh"' _ "$ROOT" "$name"
fi
exec "$ROOT/tools/nested_kwin.sh" wayland-incoming-scenario 1280 720 "$ROOT/mod/gradlew runClientScenario -PscenarioDir=run/scenario --console=plain"
