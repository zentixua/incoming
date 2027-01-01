#!/usr/bin/env bash
# Plays a lab scene of the libraries in the game without Incoming (mod/effects/src/lab, LabScene) and photographs it:
#   tools/parts_shots.sh <scene> [seconds,seconds…]      pictures: mod/effects/run/client/shots/<scene>-<s>.png
# A scene that checks itself (lamps) prints "LAB … PASS" or fails the script.
# LAB_DAY: time of day, ticks (default 10200). Clips: tools/lab_film.sh. Without a display: Xvfb and the CPU (Mesa), slow (a second a
# tick with much smoke) but the same scene: the game waits for its pictures. INCOMING_MATTER_BRICKS (default 192 there): finer smoke for more time.
# LAB_SOUND=1: no pictures but what is heard, up to the last second: run/client/audio.wav, at the real pace also on a CPU.
# LAB_LIVE=true (last: until nothing falls, then the player's world is compared with the server's): by the clock, not a tick a frame; prints how long the sections a fall changes take to be drawn anew (smoke off in run/client/config, or a CPU draws a frame in seconds)
#   and the longest frames with what the falls took of them. Scene `great` (LAB_STOREYS, 44: 167,000 blocks): one frame for a whole tower. LAB_JVM: arguments of its JVM, a JFR recording.
set -euo pipefail
cd "$(dirname "$0")/../mod"
export LAB_SCENE=$1 LAB_SHOTS=${2:-1,4}
run=effects/run/client; mkdir -p "$run"
[ -f "$run/options.txt" ] || printf 'onboardAccessibility:false\ntutorialStep:none\nrenderDistance:6\nsimulationDistance:5\nmaxFps:60\npauseOnLostFocus:false\nsoundCategory_master:0.0\n' > "$run/options.txt"
sed -i "s/^soundCategory_master:.*/soundCategory_master:${LAB_SOUND:-0}.0/" "$run/options.txt"
size=${LAB_SIZE:-1280x720}
if [ -n "${LAB_SOUND:-}" ]; then
  printf '[general]\ndrivers = wave\nfrequency = 48000\n[wave]\nfile = %s/audio.wav\n' "$PWD/$run" > "$run/alsoft.conf"
  export ALSOFT_CONF=$PWD/$run/alsoft.conf
fi
log=$run/lab.log; start=(./gradlew --daemon runPartsClient --console=plain)
if [ -z "${DISPLAY:-}" ]; then
  export LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe INCOMING_MATTER_BRICKS=${INCOMING_MATTER_BRICKS:-192}
  start=(xvfb-run -a -s "-screen 0 ${size}x24" "${start[@]}")
fi
"${start[@]}" > "$log" 2>&1 || true
grep -aE 'LAB (shot|waits|world|frame|[0-9.]+ frames)' "$log" || true
grep -aq 'LAB done' "$log" || { grep -aE 'ERROR|Exception|FAILURE' "$log" | head -n 10 >&2; echo "did not finish: mod/$log" >&2; exit 1; }
! grep -a 'LAB .*FAIL' "$log" >&2
