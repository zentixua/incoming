#!/usr/bin/env bash
# Whether the lab and the game still make the same cloud: one burst in the sandbox's game on the CPU, the same by the words its log says of it in the lab, and the two states cell by cell.
#   tools/matter_lab/same.sh [seconds=.4] ['nuke 15 ground'] [camera='1900 80 180 950']      about five minutes; code 1: they part; seconds on the steps of .05
# Run it after a change of how the game gives a detonation to the engine, of Matter, or of the lab's side of them. The game must not be running in this tree's sandbox.
# With GAME=<latest.log> STATE=<game-*.state> it only holds the lab against a game that was played before.
set -euo pipefail
[ -z "${GAME:-}" ] || { GAME=$(realpath "$GAME"); STATE=$(realpath "$STATE"); }
cd "$(dirname "$0")/../.."
at=${1:-.4}; what=${2:-nuke 15 ground}; cam=${3:-1900 80 180 950}; out=$(mktemp -d); log=${GAME:-mod/run/sandbox/logs/latest.log}
if [ -z "${GAME:-}" ]; then
  export INCOMING_MATTER=exact INCOMING_MATTER_BRICKS=448 INCOMING_CPU_ONLY=1 INCOMING_SOFT_UNIT=1 INCOMING_MATTER_STATES=$at INCOMING_MATTER_STATES_TO=$out
  tools/sandbox.sh start --size 320x180 >"$out/game.txt" 2>&1 || { tail -20 "$out/game.txt"; exit 1; }
  tools/sandbox.sh shot same "$what" --no-swap --cam "$cam" --at "$at" --wav 0 >>"$out/game.txt" 2>&1 || true
  for _ in $(seq 60); do ls "$out"/game-*.state >/dev/null 2>&1 && break; sleep 5; done
  tools/sandbox.sh stop >/dev/null
  STATE=$(ls "$out"/game-*.state) || { tail -20 "$out/game.txt"; echo "the game kept no state"; exit 1; }
fi
words=$(sed -n 's/.*in the lab: .*<out> //p' "$log" | tail -1); [ -n "$words" ] || { echo "$log says no words of a burst"; exit 1; }
# the words are the script's own arguments: numbers and names without blanks
# shellcheck disable=SC2086
tools/matter_lab/run.sh mushroom "$out" $words end="$at" shots=999 states="$at" >"$out/lab.txt" 2>&1 || { tail -20 "$out/lab.txt"; exit 1; }
echo "$words"; NOBUILD=1 tools/matter_lab/run.sh same "$out" one="$STATE" two="$out/mushroom-$at.state" | grep SAME
