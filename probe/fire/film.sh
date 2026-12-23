#!/bin/sh
# film.sh [scene]: films the scene in the game on a virtual screen into run/film/out/<scene>.mp4 and its events into <scene>.csv.
# PROBE_SHOTS=2,3.5 saves only frames at those seconds; PROBE_W, PROBE_H: size.
cd "$(dirname "$0")"; export PROBE_SCENE=${1:-house} PROBE_DIR=run/film LIBGL_ALWAYS_SOFTWARE=1
[ -d ext ] || ./fetch.sh; mkdir -p $PROBE_DIR; cp options.txt $PROBE_DIR/
exec nice -n ${PROBE_NICE:-0} xvfb-run -a -s "-screen 0 1920x1080x24" ./gradlew --daemon runClient > run/film.log 2>&1
