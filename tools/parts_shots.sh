#!/usr/bin/env bash
# Plays a lab scene of the libraries in the game without Incoming (mod/effects/src/lab, LabScene) and photographs it:
#   tools/parts_shots.sh <scene> [seconds,seconds…]      pictures: mod/effects/run/client/shots/<scene>-<s>.png
# A scene that checks itself (lamps) prints "LAB … PASS" or fails the script.
# LAB_DAY: time of day, ticks (default 10200). Clips: tools/lab_film.sh. Without a display: Xvfb and the CPU (Mesa), slow (a second a
# tick with much smoke) but the same scene: the game waits for its pictures. INCOMING_MATTER_BRICKS (default 192 there): finer smoke for more time.
set -euo pipefail
cd "$(dirname "$0")/../mod"
export LAB_SCENE=$1 LAB_SHOTS=${2:-1,4}
run=effects/run/client; mkdir -p "$run"
[ -f "$run/options.txt" ] || printf 'onboardAccessibility:false\ntutorialStep:none\nrenderDistance:6\nsimulationDistance:5\nmaxFps:60\npauseOnLostFocus:false\nsoundCategory_master:0.0\n' > "$run/options.txt"
log=$run/lab.log; start=(./gradlew --daemon runPartsClient --console=plain)
if [ -z "${DISPLAY:-}" ]; then
  export LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe INCOMING_MATTER_BRICKS=${INCOMING_MATTER_BRICKS:-192}
  start=(xvfb-run -a -s "-screen 0 1280x720x24" "${start[@]}")
fi
"${start[@]}" > "$log" 2>&1 || true
grep '^.*LAB shot' "$log"
grep -q 'LAB done' "$log" || { grep -E 'ERROR|Exception|FAILURE' "$log" | head -n 10 >&2; echo "did not finish: mod/$log" >&2; exit 1; }
! grep 'LAB .*FAIL' "$log" >&2
