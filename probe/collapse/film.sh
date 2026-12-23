#!/bin/sh
# film.sh <scene>: films a scene in the game on a virtual screen into $PROBE_DIR/out/<scene>.mp4
cd "$(dirname "$0")"; export PROBE_SCENE=$1 PROBE_DIR=run/film-$1 LIBGL_ALWAYS_SOFTWARE=1
mkdir -p $PROBE_DIR; cp options.txt $PROBE_DIR/
exec xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew --daemon runClient > /tmp/film-$1.log 2>&1
