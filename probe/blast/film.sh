#!/usr/bin/env bash
# film.sh <field|house|creeper> <now|new> <film|sound> [seconds]: one take into run/<scene>-<kind>-<take>/: out/film.mkv or audio.wav
cd "$(dirname "$0")" || exit 1
export PROBE_SCENE=$1 PROBE_KIND=$2 PROBE_TAKE=$3 PROBE_SECONDS=${4:-8} PROBE_DIR=run/$1-$2-$3 LIBGL_ALWAYS_SOFTWARE=1
mkdir -p "$PROBE_DIR"; cp options.txt "$PROBE_DIR/"
if [ "$3" = sound ]; then
  export PROBE_SIZE=160x90; sed -i 's/^soundCategory_master:.*/soundCategory_master:1.0/;s/^maxFps:.*/maxFps:30/' "$PROBE_DIR/options.txt"; echo soundCategory_music:0.0 >> "$PROBE_DIR/options.txt"
  printf '[general]\ndrivers = wave\nfrequency = 48000\nchannels = stereo\nsample-type = int16\n[wave]\nfile = %s\n' "$PWD/$PROBE_DIR/audio.wav" > "$PROBE_DIR/alsoft.conf"
else printf '[general]\ndrivers = null\n' > "$PROBE_DIR/alsoft.conf"; fi
export ALSOFT_CONF=$PWD/$PROBE_DIR/alsoft.conf
# one Gradle at a time until its game starts: they share build/
exec 9> build/.film.lock; flock 9; : > "$PROBE_DIR/film.log"
xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew --no-daemon runClient --console=plain > "$PROBE_DIR/film.log" 2>&1 9>&- &
until grep -q "ModLauncher\|BUILD\|FAILURE" "$PROBE_DIR/film.log"; do sleep 1; done; sleep 3; flock -u 9; wait
grep -q "FILM done" "$PROBE_DIR/film.log"
