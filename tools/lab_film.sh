#!/bin/sh
# Films a scene of the libraries' lab (mod/effects/src/lab, lab/Film.java) in the game on a virtual screen:
#   tools/lab_film.sh <scene>   ->  mod/effects/run/film-<scene>/film/<scene>.mp4; log beside it
# LAB_DAY: time of day, ticks (default 2600). LAB_SIZE: of the picture (default 1280x720); without a graphics card a second of a big fall takes a minute or two.
# LAB_FOV: the game's option, 0 is 70 degrees and 1 is 110 (default -0.4).
# LAB_CRF: of the coder (default 18; 0 loses nothing, for measuring). LAB_STOP: ends after so many frames, 30 a second.
set -e
cd "$(dirname "$0")/../mod"
dir=effects/run/film-$1
mkdir -p "$dir"
cat > "$dir/options.txt" <<O
onboardAccessibility:false
pauseOnLostFocus:false
renderDistance:10
simulationDistance:6
soundCategory_master:0.0
tutorialStep:none
joinedFirstServer:true
fov:${LAB_FOV:--0.4}
fullscreen:false
maxFps:260
enableVsync:false
bobView:false
O
LAB_FILM=$1 LAB_DIR=run/film-$1 LIBGL_ALWAYS_SOFTWARE=1 INCOMING_MATTER_BRICKS=${INCOMING_MATTER_BRICKS:-192} xvfb-run -a -s "-screen 0 ${LAB_SIZE:-1280x720}x24" ./gradlew runPartsClient > "$dir/log.txt" 2>&1 || true
grep -E 'FILM|Exception|ERROR' "$dir/log.txt" | tail -20
