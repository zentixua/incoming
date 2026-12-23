#!/bin/sh
# Films a scene of the libraries' lab (mod/effects/src/lab, lab/Film.java) in the game on a virtual screen:
#   tools/lab_film.sh <scene>   ->  mod/effects/run/film-<scene>/film/<scene>.mp4; log beside it
set -e
cd "$(dirname "$0")/../mod"
dir=effects/run/film-$1
mkdir -p "$dir"
cat > "$dir/options.txt" <<'O'
onboardAccessibility:false
pauseOnLostFocus:false
renderDistance:10
simulationDistance:6
soundCategory_master:0.0
tutorialStep:none
joinedFirstServer:true
fov:-0.7
fullscreen:false
maxFps:260
enableVsync:false
bobView:false
O
LAB_FILM=$1 LAB_DIR=run/film-$1 LIBGL_ALWAYS_SOFTWARE=1 xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runPartsClient > "$dir/log.txt" 2>&1 || true
grep -E 'FILM|Exception|ERROR' "$dir/log.txt" | tail -20
