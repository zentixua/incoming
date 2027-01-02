#!/usr/bin/env bash
# Multiplayer without windows: dedicated server with mod (Create, Sable, Aeronautics) and two clients, each in a nested
# KWin (tools/nested_kwin.sh). Alpha (operator) hits the player Bravo and at the point and in the middle of the approach he leaves and enters
# again; Bravo leaves while the shells are flying towards him and returns (scenario - src/devtest/.../MultiplayerScenario).
#   tools/mp_scenario.sh house: a cruise missile brings down a section of a block of flats, Bravo leaves in mid-fall and returns; at the end all
#   "SCENARIO mp house" lines after the fall must be the same, with the upper storeys come down and no block hanging (exit 1 if not). Without KWin (the cloud) clients
#   run under Xvfb. tools/mp_scenario.sh judge <log of Alpha> <log of Bravo>: that verdict alone, of runs that are over (test_mp_house.sh)
#   tools/mp_scenario.sh burst <s>: Alpha alone sets off 15 kt, leaves and comes back <s> seconds after the flash; the lines "SCENARIO mp burst" say what is in
#   the sky from then on: the screen, the shares of ball and cloud (exit 1: a moment of the world with neither; 3: that, drawn on a processor too slow to tell). tools/mp_scenario.sh sky <log>: that verdict alone.
#   tools/mp_scenario.sh depot: with the explosions mod a hundred TNT go off beside Alpha, three times, Bravo 1000, 2000 and 5000 blocks away: what each was told, saw and heard, from their
#   Java recordings (exit 1: Bravo heard nothing, too early, or was told of each TNT)
#   tools/mp_scenario.sh → mod/run/mp-server/logs/latest.log, mod/run/mp-a|mp-b/logs/latest.log, summary at the end
# Gradle only collects and prepares launches (rigLaunch → mod/build/rig/mp-*.sh) and goes out before the start: live Gradle
# UDP is a blocking socket on 0.0.0.0, but in the check it does not look into the network - the server and clients go directly from the MDG files.
set -euo pipefail

# Two clients' logs of `house`. A section fell if this many blocks are gone from the storeys over the third, where the blast itself takes none (of 4698; 8 falls: 2176 to
# 3747; with `world.collapse` off: 0 in 8). Blocks fewer in all say nothing: the blast alone takes some 400 to 600, and rubble is there either way
FELL=400
judge() {
  local seen fell hang
  # four times the same: both after the fall, both entered anew
  seen=$(grep -hE "SCENARIO mp house (after|entered)" "$@" | sed 's/.*: //' || true)
  fell=$(head -1 <<< "$seen" | grep -oE 'fell [0-9]+' | grep -oE '[0-9]+' || true)
  hang=$(head -1 <<< "$seen" | grep -oE 'hang [0-9]+' | grep -oE '[0-9]+' || true)
  grep -qE "SCENARIO mp house built: .* stand 7047 fell 0 hang 0$" "$1" || { echo "the house was not whole before the strike" >&2; return 1; }
  [ "${fell:-0}" -ge "$FELL" ] || { echo "no section fell: ${fell:-?} blocks gone from the upper storeys" >&2; return 1; }
  grep -qE "SCENARIO mp left with [1-9]" "$2" || { echo "the second client did not leave in the middle of the fall" >&2; return 1; }
  [ "$(wc -l <<< "$seen")" = 4 ] && [ "$(sort -u <<< "$seen" | wc -l)" = 1 ] || { echo "the clients and the server do not have the same house" >&2; return 1; }
  [ "$hang" = 0 ] || { echo "blocks hang in the air: ${hang:-?}" >&2; return 1; }
  echo "the same house everywhere: $(head -1 <<< "$seen")"
}
# The client's log of `burst`. Drawing on the processor the engine is 7 to 25 times slower than the clock with a cloud's past, and says so when it lets it go: then an empty sky
# is the machine's, and nothing is proven either way. On a card the same words are a fault
sky() {
  local seen; seen=$(grep -E "SCENARIO mp burst .* screen none" "$1" || true)
  [ -n "$seen" ] || { echo "the client did not come back to the burst" >&2; return 1; }
  grep -q "SCENARIO mp done" "$1" || { echo "the client did not stay to the end" >&2; return 1; }
  if grep "no burst" <<< "$seen"; then echo "the client does not know of the burst" >&2; return 1; fi
  if grep "ball 0.0 cloud 0.0" <<< "$seen"; then
    if grep -q "GL info: \(llvmpipe\|softpipe\)" "$1" && grep -q "the past of a cloud is let go" "$1"; then echo "not judged: drawn on the processor, too slow for the smoke; run it on a card" >&2; return 3; fi
    echo "an empty sky where the burst is" >&2; return 1
  fi
  echo "ball or cloud at every moment"
}
[ "${1:-}" != sky ] || { [ $# = 2 ] || { echo "sky <log>" >&2; exit 2; }; sky "$2"; exit; }
[ "${1:-}" != judge ] || { [ $# = 3 ] || { echo "judge <log of Alpha> <log of Bravo>" >&2; exit 2; }; judge "$2" "$3"; exit; }

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MOD="$ROOT/mod"
RUN="$MOD/run"
# the server listens only on the loopback and a free port (the LoopbackGuard guard drops the server if the socket is not on a loopback)
PORT="${INCOMING_MP_PORT:-$(python3 "$ROOT/tools/free_port.py")}"
export INCOMING_MP_PORT=$PORT
export JAVA_HOME="${JAVA_HOME:-$(python3 "$ROOT/tools/paths.py" JAVA)}"

case "${1:-}" in "") A=mp-a B=mp-b ;; house) A=mp-house-a B=mp-house-b ;; depot) A=mp-depot-a B=mp-depot-b; WORLD=-PworldMods ;; burst) A=mp-burst-a B=; export INCOMING_MP_BURST=${2:?seconds after the flash} ;; *) echo "usage: $0 [house | depot | burst <s> | judge <log> <log> | sky <log>]" >&2; exit 2 ;; esac

SERVER="$RUN/mp-server"
rm -rf "$SERVER/world" "$SERVER/logs"
mkdir -p "$SERVER"
echo 'eula=true' > "$SERVER/eula.txt"
cat > "$SERVER/server.properties" <<PROPS
server-ip=127.0.0.1
server-port=$PORT
online-mode=false
enable-rcon=false
enable-query=false
spawn-protection=0
level-seed=20260927
difficulty=peaceful
allow-flight=true
view-distance=8
simulation-distance=8
motd=incoming-mp
PROPS
[ "$A" = mp-a ] || echo 'level-type=minecraft\:flat' >> "$SERVER/server.properties"
# NeoForge announces a dedicated server in LAN (UDP socket on 0.0.0.0, broadcasting MOTD and port) - checks are disabled
python3 "$ROOT/tools/rig_config.py" "$SERVER"
# ops.json: Alpha - operator (offline-UUID, as the server considers it without authorization)
python3 - "$SERVER/ops.json" <<'PY'
import hashlib, json, sys, uuid
def offline(name):
    h = bytearray(hashlib.md5(("OfflinePlayer:" + name).encode()).digest())
    h[6] = h[6] & 0x0f | 0x30
    h[8] = h[8] & 0x3f | 0x80
    return str(uuid.UUID(bytes=bytes(h)))
json.dump([{"uuid": offline("Alpha"), "name": "Alpha", "level": 4, "bypassesPlayerLimit": False}], open(sys.argv[1], "w"))
PY

cd "$MOD"
# the directory, nickname and script of the client Gradle are read during preparation (-P and environment), each client has its own script;
# --no-daemon: no live Gradle after preparation, even if ~/.gradle/gradle.properties or GRADLE_OPTS include daemon
./gradlew --no-daemon --console=plain -q rigLaunch ${WORLD:-} -PrigRun=runServer -PserverDir=run/mp-server -PrigOut=mp-server
# clients drawn on the processor (no KWin) take less smoke; Gradle writes it into their launch scripts, later it changes nothing
command -v kwin_wayland >/dev/null || export INCOMING_MATTER_BRICKS="${INCOMING_MATTER_BRICKS:-96}"
for c in "Alpha $A" ${B:+"Bravo $B"}; do
  read -r name dir <<< "$c"
  INCOMING_SCENARIO=$dir ./gradlew --no-daemon --console=plain -q rigLaunch ${WORLD:-} -PrigRun=runClientScenario \
    -PscenarioDir="run/$dir" -PscenarioUser="$name" -PrigOut="$dir"
done
RIG="$MOD/build/rig"
# server and clients - each in their own session; the script output (and Ctrl+C) extinguishes them entirely, with JVM under the wrappers
# on the desktop, clients go to the video card (nested_kwin.sh): rent and lock the client - once for the entire work, its
# clients inherit the lock (tools/gpu_lease.sh); up to rig_procs.sh - the extender does not receive his fd messages
if command -v kwin_wayland >/dev/null; then
  source "$ROOT/tools/gpu_lease.sh"
  who=$(gpu_client_busy) && { echo "$who" >&2; exit 75; }
  lease_take "${INCOMING_GPU_OWNER:-$(lease_owner "$ROOT")}" "$ROOT" || exit 75
  gpu_client_hold "${INCOMING_GPU_OWNER:-$(lease_owner "$ROOT")}" "$ROOT" "$(basename "$0")" || exit $?
fi
source "$ROOT/tools/rig_procs.sh"

rig_trap
rig_spawn "$RIG/mp-server.sh" > "$RUN/mp-server.out" 2>&1
SERVER_PID=$RIG_LAST
for _ in $(seq 600); do
  grep -q 'Done (' "$SERVER/logs/latest.log" 2>/dev/null && break
  kill -0 $SERVER_PID 2>/dev/null || { echo "the server did not start: $RUN/mp-server.out" >&2; exit 1; }
  sleep 1
done
grep -q 'Done (' "$SERVER/logs/latest.log" || { echo "the server did not come up in 10 minutes" >&2; exit 1; }

client() { # directory (aka script)
  local dir="$RUN/$1"
  rm -rf "$dir/logs" "$dir/screenshots"
  mkdir -p "$dir/logs"
  [ -f "$dir/options.txt" ] || printf 'onboardAccessibility:false\npauseOnLostFocus:false\nrenderDistance:8\nsimulationDistance:8\nsoundCategory_master:0.0\ntutorialStep:none\njoinedFirstServer:true\n' > "$dir/options.txt"
  local JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-}"; export JAVA_TOOL_OPTIONS
  [ "$A" != mp-depot-a ] || JAVA_TOOL_OPTIONS+=" -XX:StartFlightRecording:dumponexit=true,filename=$dir/depot.jfr"
  if command -v kwin_wayland >/dev/null; then
    rig_spawn "$ROOT/tools/nested_kwin.sh" "wayland-incoming-$1" 960 540 "$RIG/$1.sh" > "$RUN/$1.out" 2>&1
  else
    PIPEWIRE_REMOTE=none PULSE_SERVER=none LIBGL_ALWAYS_SOFTWARE=1 \
      rig_spawn xvfb-run -a -s "-screen 0 480x270x24" "$RIG/$1.sh" > "$RUN/$1.out" 2>&1
  fi
}
B_PID=
if [ -n "$B" ]; then
client "$B"
B_PID=$RIG_LAST
# Alpha comes when Bravo is already in the world: script Alpha hits him
for _ in $(seq 600); do
  grep -q 'SCENARIO mp joined' "$RUN/$B/logs/latest.log" 2>/dev/null && break
  kill -0 $B_PID 2>/dev/null || break
  sleep 1
done
grep -q 'SCENARIO mp joined' "$RUN/$B/logs/latest.log" 2>/dev/null || { echo "the first client did not join in 10 minutes: $RUN/$B.out" >&2; exit 1; }
fi
client "$A"
A_PID=$RIG_LAST
wait $A_PID $B_PID || true
rig_stop $SERVER_PID

echo "== server"
grep -E "joined the game|left the game|Strike|Projectile|ERROR|Exception|at ua\.zentix" "$SERVER/logs/latest.log" | cut -c1-200 || true
for c in "$A" $B; do
  echo "== $c"
  grep -E "SCENARIO mp|ERROR\] \[ua\.zentix|at ua\.zentix|Exception" "$RUN/$c/logs/latest.log" | cut -c1-200 || true
done
[ "$A" = mp-a ] && exit 0
if [ "$A" = mp-depot-a ]; then
  for c in "$A" "$B"; do "$JAVA_HOME/bin/jfr" print --json --events zentix.Event "$RUN/$c/depot.jfr" > "$RUN/$c/depot.json" 2>/dev/null; done
  python3 "$ROOT/tools/mp_depot.py" "$RUN/$A/depot.json" "$RUN/$B/depot.json"; exit
fi
[ -n "$B" ] || { sky "$RUN/$A/logs/latest.log"; exit; }
judge "$RUN/$A/logs/latest.log" "$RUN/$B/logs/latest.log"
