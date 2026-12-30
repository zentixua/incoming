#!/usr/bin/env bash
# The standard modder loop without a screen: ModDevGradle's runClient (the plain dev client: the mod with Create, Sable and
# Aeronautics) in a saved world, kept running; code by hot swap (JetBrains Runtime, jdb `redefine` over JDWP, what an IDE's
# "reload changed classes" does), resources and shaders by the F3+T reload, the scene by vanilla commands (/tp, /time,
# /tick freeze, /tick step), frames by the F2 screenshot. Only the hands are ours: the headless display (tools/soft_gl.sh
# vanilla_display: a shared GPU slot or the CPU, no host window or audio) passes no keyboard input to the game, so the keys
# go in as files the dev client reads (devtest DevHands, incoming.dev.inbox).
#
# A try takes a couple of minutes and the game stays open: `start city --sodium`, then `again`, `probe`, the cure, `stop`, `start` (half a minute), `probe` …
#
#   tools/dev_client.sh start <save> [--from <world dir>] [--sodium | --photon | --voxy | --beside <mods>] [--debug] [--size 1280x720] [--sound]
#                         copy <world dir> into mod/run/client/saves/<save> once (reflink on btrfs: no extra disk),
#                         build, launch straight into it (-PquickPlay, -PhotSwap; JDWP on a free loopback port), confirm
#                         vanilla's one-time warning for a world with experimental settings; returns when the player is in
#                         the world, HUD hidden (F1). --sound: OpenAL Soft's wave driver writes mod/run/client/audio.wav
#                         (about 0.7 GB an hour), else no sound. --sodium, --photon, --voxy: the mod with Sodium alone, or with
#                         Sodium, Iris and Photon, or with Voxy, without Create and Sable, 2560x1600: for speed and the look
#                         beside them; the card alone (on Artem's laptop through its queue, ending by itself after 30 min without a command), at rest 30 FPS. Without a debugger, so the numbers are a
#                         player's; --debug: with one, for hot swap there too
#                         --beside distanthorizons,sodium: those mods (mod/build.gradle, otherMods, or Modrinth project:version), without Create
#                         and Sable; `none`: no other mod but spark. INCOMING_SHADERPACK=<file>: with iris, that pack
#   tools/dev_client.sh tell '<words>'…   any word of the hands (DevHands): leave, open <save>, join <address>, replay <…> (Flashback), land <x> <z> <r>, falls, lod
#   tools/dev_client.sh keep  save the world as it stands now (scene built, chunks made, the eye in place) as its kept copy
#   tools/dev_client.sh again leave, put the kept copy back, open it: an untouched world in the same running game
#   tools/dev_client.sh probe '<command>' [--from flash|now] [--seconds 12] [--warm 5] [--profile [--until <ms>]]
#                         run the command and count: FPS, longest frame and tick by second from the flash (a nuke) or the
#                         command, uncapped; for a nuke also what its light on the world costs by pass, on the card and on the
#                         processor. --profile: then what the render and server threads did, long frames apart;
#                         --until 900: the render thread from the zero to that ms alone, inclusive by our methods, sampled finer
#                         (several bursts in one table: tools/FrameProfile.java)
#   tools/dev_client.sh variants '<command>' [--age 5] [--each 4] [--live]
#                         a nuclear burst held at that age, its light on the world drawn in several ways in turn (without rays, without the
#                         filter, off …): FPS, card, processor and the card's clock of each in one table, about a minute,
#                         and a picture of each: mod/run/client/shots/way_*.png
#                         --live: the burst goes on, the ways in turns of .3 s for --each s from that age (--age 0 --each 9)
#   tools/dev_client.sh way <name>              a nuclear ball's light in one of those ways until the next word: open (no roof counts), no_meter, off, … shipped
#   tools/dev_client.sh film <name> '<command>' <seconds> [--from flash|now] [--fps 30] [--rate 4]
#                         a clip mod/run/client/shots/<name>.mp4, a frame at each exact second of the effect: the world runs at
#                         <rate> ticks/s meanwhile, so it shows the look, never the speed
#   tools/dev_client.sh cmd '<command>' …      chat commands in order (without the slash): tp @s 3514 73 -2298 55 -2
#   tools/dev_client.sh hud on|off              F1
#   tools/dev_client.sh ui '<words>' …          the map's console: the sandbox's `ui` words (devtest UiScene), places from the player
#   tools/dev_client.sh smoke on|off            log every smoke source twice a second ("DEV smoke": kind, age, bounds,
#                                               selected, sample age, clumps and their masses; the puff fill): a cloud's pop by source
#   tools/dev_client.sh watch on|off            log every frame whose upper screen jumps in luminance ("DEV pop": a
#                                               one-frame dropout of an effect), with the nuclear light's state
#   tools/dev_client.sh age                     the newest detonation's shown age (s), front radius and eye distance (blocks)
#   tools/dev_client.sh skip <seconds>          the newest detonation that old (single player): the server's game time moves
#                                               there and the client rebuilds it, as a replay seek; across the show's end the
#                                               span reads at vanilla pace, after it at the real rate (a 24-hour day: skip to
#                                               1150, wait for the end, then skip on); answers with the burst and its wind
#   tools/dev_client.sh diag <key>=<value> …    diagnostics, as the client scenario's diag: steps (devtest
#                                               DiagSteps: log, ground, f3, key, flashback)
#   tools/dev_client.sh swap                    Gradle compiles; changed loaded classes are redefined (jdb); changed
#                                               resources: the F3+T reload, answered when it has finished; changed data
#                                               (recipes, loot, tags): /reload
#   tools/dev_client.sh reload                  the F3+T reload alone (resources, the mod's shaders)
#   tools/dev_client.sh shot <name> [--settle s] F2 after s seconds (default 1: temporal history after a change), the
#                                               frame to mod/run/client/shots/<name>.png
#   tools/dev_client.sh stop | status
# A world not yet in this tree comes from its kept copy (WORLDS below, one place for all worktrees), else from --from.
# INCOMING_SOFT_HEAP sets the heap (default 3g); the unit's ceiling is the heap plus 6 GB (INCOMING_JOB_MEM overrides).
# INCOMING_CLIENT_JVM: more JVM flags, as -Dmatter.passes=true.
# The work loop: skill client-runs; pitfalls: client-scenario.md.
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
RUN="$ROOT/mod/run/client"
DEV="$RUN/dev"
source "$ROOT/tools/soft_gl.sh"
source "$ROOT/tools/hotswap.sh"
# kept worlds live in the main tree: a fresh worktree has them at once
WORLDS="${INCOMING_WORLDS:-$(cd "$(git -C "$ROOT" rev-parse --path-format=absolute --git-common-dir)/.." && pwd)/mod/run/dev-worlds}"
TREE_ID=$(tree_id "$ROOT")
UNIT="incoming-job-devclient-$TREE_ID"
export JAVA_HOME="${JAVA_HOME:-$HOME/.var/app/org.prismlauncher.PrismLauncher/data/PrismLauncher/java/java-runtime-delta}"

# where systemd is not init (a cloud container) the job is a plain session, its leader in dev/job.pid (soft_gl.sh)
running() {
  if no_user_manager; then job_pid_lead "$DEV/job.pid" >/dev/null 2>&1
  else [ -n "$(systemctl --user list-units "$UNIT-*" --state=active --no-legend --plain)" ]; fi
}
since() { awk -v a="$1" -v b="$(date +%s.%N)" 'BEGIN { printf "%.1f", b - a }'; }
need_running() { running || { echo "dev client is not running (tools/dev_client.sh start)" >&2; exit 1; }; }

# One line to the dev client (DevHands: cmd, ui, reload, shot, hud, press, diag, age, skip, watch, smoke), waits for its answer; prints it, code 1 on "error"
hand() {
  local id done t=0 res limit=${2:-300}
  id=$(date +%s%N); mkdir -p "$DEV/inbox"; touch "$DEV/active"
  printf '%s\n' "$1" > "$DEV/inbox/$id.tmp" && mv "$DEV/inbox/$id.tmp" "$DEV/inbox/$id.cmd"
  done="$DEV/inbox/$id.done"
  while [ ! -f "$done" ]; do
    running || { echo "dev client stopped" >&2; return 1; }
    sleep 0.1; t=$((t + 1)); [ $((t % 100)) = 0 ] && touch "$DEV/active"; [ $t -gt $((limit * 10)) ] && { echo "no answer to '$1' within $limit s" >&2; return 1; }
  done
  res=$(cat "$done"); rm -f "$done"
  echo "$1 → $res"
  [[ $res == ok* ]]
}

reload() {
  local t0 failed; t0=$(date +%s.%N)
  # the mod logs a shader that fails to compile and draws without it: say so instead of a silent "ok"
  failed=$(grep -c 'failed to load' "$RUN/logs/latest.log" 2>/dev/null); failed=${failed:-0}
  hand reload || return 1
  if [ "$(grep -c 'failed to load' "$RUN/logs/latest.log" 2>/dev/null || true)" -gt "$failed" ]; then
    grep 'failed to load' "$RUN/logs/latest.log" | tail -n 3 >&2; echo "reload: a shader failed to load (above)" >&2; return 1
  fi
  # the loading overlay fades out for a second after the reload ends
  sleep 1.2
  echo "reload: $(since "$t0") s"
}

swap() {
  [ -n "$(cat "$DEV/port")" ] || { echo "a measured client runs without a debugger: stop, start (or start … --debug for hot swap)" >&2; return 3; }
  local t0 stamp classes res data
  t0=$(date +%s.%N); stamp="$DEV/swapping"; touch "$stamp"
  (cd "$ROOT/mod" && ./gradlew --daemon :compileJava :compileStrikeLabJava :compileDevtestJava :processResources :processDevtestResources -q --console=plain) || return 2
  mapfile -t classes < <(changed_since "$DEV/swapped" classes)
  res=$(changed_since "$DEV/swapped" resources | wc -l); data=$(changed_since "$DEV/swapped" data | wc -l)
  [ ${#classes[@]} = 0 ] || redefine "$(cat "$DEV/java")" "$(cat "$DEV/port")" "${classes[@]}" || return 3
  [ "$res" -gt 0 ] && { reload || return 1; }
  # recipes, loot, tags: the game's own /reload
  [ "$data" -gt 0 ] && { hand "cmd reload" || return 1; }
  mark_swapped "$DEV/swapped"; mv "$stamp" "$DEV/swapped"
  echo "swap: classes ${#classes[@]}, resources $res, data $data, $(since "$t0") s"
}

shot() {
  local name=$1 settle=1 t0; shift
  if [ "${1:-}" = --settle ]; then [ -n "${2:-}" ] || { echo "--settle <seconds>" >&2; exit 2; }; settle=$2; fi
  [[ $name =~ ^[A-Za-z0-9_][A-Za-z0-9_.-]*$ ]] || { echo "shot name: letters, digits, _ . -" >&2; exit 2; }
  t0=$(date +%s.%N); mkdir -p "$RUN/shots"
  sleep "$settle"
  # (vanilla writes the PNG on its I/O pool, then answers)
  hand "shot dev-$name" || return 1
  mv "$RUN/screenshots/dev-$name.png" "$RUN/shots/$name.png" && echo "frame: $RUN/shots/$name.png ($(since "$t0") s)"
}

# (the kept worlds are shared by every checkout: a copy of its own name until it is whole)
copy_world() { local new="${2:?}.new$$"; mkdir -p "$(dirname "$2")" && cp -a --reflink=auto "$1" "$new" && rm -f "$new/session.lock" && rm -rf "$2" && mv -T "$new" "$2"; }

# Voxy holds its database in the world's folder open for as long as the game runs: a copy taken or put back meanwhile is corrupt
world_free() { [[ "$(cat "$DEV/asked" 2>/dev/null)" != *voxy* ]] || { echo "with Voxy the world is copied only while the game is off: $1" >&2; return 1; }; }

keep() {
  world_free "stop, start <save> without --voxy, keep" || return 1
  local save t0; save=$(cat "$DEV/save"); t0=$(date +%s.%N)
  hand leave && copy_world "$RUN/saves/$save" "$WORLDS/$save" && hand "open $save" 900 || return 1
  echo "kept: $WORLDS/$save ($(since "$t0") s)"
}

again() {
  world_free "stop, start (it opens the kept copy)" || return 1
  local save t0; save=$(cat "$DEV/save"); t0=$(date +%s.%N)
  [ -d "$WORLDS/$save" ] || { echo "no kept copy of $save: tools/dev_client.sh keep" >&2; return 1; }
  hand leave && copy_world "$WORLDS/$save" "$RUN/saves/$save" && hand "open $save" 900 || return 1
  echo "again: $(since "$t0") s"
}

# second zero of a command unless said: the flash of what brings a nuclear burst, else the command
zero_of() { [[ $1 == *nuke* || $1 == *icbm* ]] && echo flash || echo now; }

probe() {
  local cmd=$1 zero seconds=12 warm=5 profile= until= csv t0; shift; zero=$(zero_of "$cmd"); t0=$(date +%s.%N)
  while [ $# -gt 0 ]; do
    case "$1" in
      --from) zero=$2; shift ;; --seconds) seconds=$2; shift ;; --warm) warm=$2; shift ;; --profile) profile=1 ;; --until) until=$2 profile=1; shift ;;
      *) echo "unknown parameter: $1" >&2; exit 2 ;;
    esac; shift
  done
  touch "$DEV/probe"
  local jfr bin; bin=$(dirname "$(cat "$DEV/java")")
  if [ -n "$profile" ]; then
    "$bin/jcmd" "$(cat "$DEV/pid")" JFR.start name=probe settings=default disk=true maxage=5m \
      ${until:+jdk.ExecutionSample#period=2ms jdk.NativeMethodSample#period=4ms} > "$DEV/jcmd.log" 2>&1 || { tail -n 5 "$DEV/jcmd.log" >&2; return 1; }
  fi
  hand "fps $zero $seconds $warm $cmd" $((600 + ${seconds%.*})) || { [ -z "$profile" ] || "$bin/jcmd" "$(cat "$DEV/pid")" JFR.stop name=probe >/dev/null 2>&1; return 1; }
  csv=$(find "$RUN/fps" -name '*.csv' -newer "$DEV/probe" 2>/dev/null | tail -n 1)
  [ -n "$csv" ] || { echo "the frame times were not written: $RUN/logs/latest.log" >&2; return 1; }
  echo "code $(git -C "$ROOT" rev-parse --short HEAD)$(git -C "$ROOT" diff --quiet HEAD || echo ' and local edits'), $(cat "$DEV/view"), frames: $csv, $(since "$t0") s"
  [ -n "$profile" ] || return 0
  jfr="${csv%.csv}.jfr"
  "$bin/jcmd" "$(cat "$DEV/pid")" JFR.stop name=probe "filename=$jfr" > "$DEV/jcmd.log" 2>&1 && [ -s "$jfr" ] || { tail -n 5 "$DEV/jcmd.log" >&2; return 1; }
  "$bin/java" "$ROOT/tools/FrameProfile.java" "$jfr" "$csv" ${until:+--until "$until"} 2>/dev/null
}

variants() {
  local cmd=$1 age=5 each=4 verb=variants; shift
  while [ $# -gt 0 ]; do
    case "$1" in --age) age=$2; shift ;; --each) each=$2; shift ;; --live) verb=live ;; *) echo "unknown parameter: $1" >&2; exit 2 ;; esac; shift
  done
  hand "$verb $age $each $cmd" 900 || return 1
  echo "code $(git -C "$ROOT" rev-parse --short HEAD)$(git -C "$ROOT" diff --quiet HEAD || echo ' and local edits'), $(cat "$DEV/view")"
}

film() {
  local name=$1 cmd=$2 seconds=$3 zero fps=30 rate=4; shift 3; zero=$(zero_of "$cmd")
  while [ $# -gt 0 ]; do
    case "$1" in
      --from) zero=$2; shift ;; --fps) fps=$2; shift ;; --rate) rate=$2; shift ;;
      *) echo "unknown parameter: $1" >&2; exit 2 ;;
    esac; shift
  done
  [[ $name =~ ^[A-Za-z0-9_][A-Za-z0-9_.-]*$ ]] || { echo "film name: letters, digits, _ . -" >&2; exit 2; }
  rm -rf "$RUN/film"; mkdir -p "$RUN/shots"
  hand "film $zero $seconds $fps $rate $cmd" 7200 || return 1
  # the last frames are still being written
  local n=-1; until [ "$n" = "$(ls "$RUN/film" | wc -l)" ]; do n=$(ls "$RUN/film" | wc -l); sleep 2; done
  ffmpeg -y -nostdin -loglevel error -framerate "$fps" -i "$RUN/film/f%05d.png" -vf 'crop=trunc(iw/2)*2:trunc(ih/2)*2' -c:v libx264 -crf 17 -preset fast \
    -pix_fmt yuv420p -movflags +faststart "$RUN/shots/$name.mp4" && rm -rf "$RUN/film" && echo "clip: $RUN/shots/$name.mp4 ($n frames)"
}

# option lines of options.txt that a measured client always starts with; the rest stays the client's own
set_option() { grep -v "^$1:" "$RUN/options.txt" > "$RUN/options.new"; echo "$1:$2" >> "$RUN/options.new"; mv "$RUN/options.new" "$RUN/options.txt"; }

start() {
  local save=$1 from= size= sound= view= mods= debug= port= t0 gpu= card=; shift
  while [ $# -gt 0 ]; do
    case "$1" in
      --from) from=$2; shift ;;
      --size) size=$2; shift ;;
      --sound) sound=1 ;;
      --sodium|--photon|--voxy) view=${1#--} ;;
      --beside) mods=$2; view="beside $2"; shift ;;
      --debug) debug=1 ;;
      *) echo "unknown parameter: $1" >&2; exit 2 ;;
    esac
    shift
  done
  if running; then
    echo "dev client already running ($UNIT) in $(cat "$DEV/save" 2>/dev/null), $(cat "$DEV/view" 2>/dev/null): stop it first for another save or other mods"
    [ "$(cat "$DEV/save" 2>/dev/null) $(cat "$DEV/asked" 2>/dev/null)" = "$save $view" ] && exit 0 || exit 1
  fi
  if queued >/dev/null; then echo "a dev client of this checkout already waits for the card: tools/dev_client.sh stop cancels it" >&2; exit 1; fi
  t0=$(date +%s.%N)
  [ -n "$size" ] || { [ -n "$view" ] && size=2560x1600 || size=1280x720; }
  # what is tested is said at once: an old checkout has old code and old rules
  timeout 30 git -C "$ROOT" fetch -q origin main 2>/dev/null || echo "code: origin/main not fetched" >&2
  echo "code: $(git -C "$ROOT" log -1 --format='%h of %cd' --date=short), $(git -C "$ROOT" rev-list --count HEAD..origin/main) commits behind origin/main"
  mkdir -p "$RUN/saves" "$RUN/logs" "$DEV"
  rm -f "$DEV/lease"
  # a measurement opens the kept copy, never the ruins of the last strike
  if [ -n "$view" ] && [ -z "$from" ] && [ -d "$WORLDS/$save" ]; then
    copy_world "$WORLDS/$save" "$RUN/saves/$save" || exit 1
    echo "world: the kept copy $WORLDS/$save"
  elif [ ! -d "$RUN/saves/$save" ]; then
    [ -n "$from" ] || { [ -d "$WORLDS/$save" ] && from="$WORLDS/$save"; }
    [ -n "$from" ] || { echo "no saved world $RUN/saves/$save: give --from <world dir>" >&2; exit 2; }
    cp -a --reflink=auto "$from" "$RUN/saves/$save" || exit 1
    rm -f "$RUN/saves/$save/session.lock"
    echo "world: $from -> $RUN/saves/$save ($(since "$t0") s)"
  fi
  # first launch only (later ones keep the client's own edits): no onboarding, no pause on lost focus
  [ -f "$RUN/options.txt" ] || printf '%s\n' onboardAccessibility:false pauseOnLostFocus:false renderDistance:12 \
    simulationDistance:8 guiScale:2 soundCategory_music:0.0 tutorialStep:none joinedFirstServer:true > "$RUN/options.txt"
  if [ -n "$sound" ]; then
    printf '[general]\ndrivers = wave\nfrequency = 48000\n[wave]\nfile = %s/audio.wav\n' "$RUN" > "$DEV/alsoft.conf"
  else
    printf '[general]\ndrivers = null\n' > "$DEV/alsoft.conf"
  fi
  case "$view" in
    sodium) export INCOMING_BESIDE=sodium ;;
    photon) export INCOMING_BESIDE=sodium,iris ;;
    voxy) export INCOMING_BESIDE=sodium,voxy,roxy,forgified-fabric-api ;;
    beside*) export INCOMING_BESIDE=$mods; [ "$mods" != none ] || export INCOMING_BESIDE=spark ;;
    *) unset INCOMING_BESIDE ;;
  esac
  echo "$view" > "$DEV/asked"
  echo "${view:-Create, Sable and Aeronautics} beside the mod, $size" > "$DEV/view"
  if [ -n "$view" ]; then
    # the game's clouds drift by the time since the start and hide much of a strike's smoke below the eye: they would set the FPS (Photon has its own)
    local o clouds='"false"'; [ "$view" = photon ] && clouds='"true"'
    for o in renderDistance:12 maxFps:30 enableVsync:false particles:0 fullscreen:false "renderClouds:$clouds"; do set_option "${o%%:*}" "${o#*:}"; done
    mkdir -p "$RUN/config"
    # (Photon.zip comes from Gradle with the mods)
    local pack=; [ "$view" = photon ] && pack=Photon.zip
    [ -z "${INCOMING_SHADERPACK:-}" ] || { mkdir -p "$RUN/shaderpacks" && cp -r "$INCOMING_SHADERPACK" "$RUN/shaderpacks/" && pack=$(basename "$INCOMING_SHADERPACK"); } || exit 2
    printf 'enableShaders=%s\nshaderPack=%s\ndisableUpdateMessage=true\n' "$([ -n "$pack" ] && echo true || echo false)" "$pack" > "$RUN/config/iris.properties"
    [ -e /dev/nvidia0 ] && by_lease && gpu=1
    if [ -n "$gpu" ] || xvfb_on_card; then card=1; fi
  fi
  # the unit's ceiling: a real map with Create's renderers peaked above heap + 2 GB (the sandbox's soft ceiling) at load
  local heap_mb; heap_mb=$(( $(soft_mem_cap) - 2048 ))
  export INCOMING_JOB_MEM=${INCOMING_JOB_MEM:-$(( heap_mb + 6144 ))M}
  local cap_mb=$INCOMING_JOB_MEM
  case "$cap_mb" in *[gG]) cap_mb=$(( ${cap_mb%?} * 1024 )) ;; *[mM]) cap_mb=${cap_mb%?} ;; esac
  if [ -n "$card" ]; then
    # the client alone on the card; the collector is the JVM's own, as most players have it (another: INCOMING_CLIENT_JVM)
    export INCOMING_CLIENT_HEAP=12288m INCOMING_CLIENT_JVM="-Xms6144m ${INCOMING_CLIENT_JVM:-}" INCOMING_JOB_MEM=20G
  else
    soft_mem_ok "$cap_mb" || exit 75
    soft_gl_env
  fi
  # speed is measured without a debugger, as every modder does; --debug: that client with hot swap
  local debugger=()
  [ -n "$view" ] && [ -z "$debug" ] || { port=$(python3 "$ROOT/tools/free_port.py"); debugger=("-PhotSwap=$port"); }
  (cd "$ROOT/mod" && ./gradlew --daemon rigLaunch -PrigRun=runClient -PrigOut=dev-client "-PquickPlay=$save" -PdevInbox "${debugger[@]}" \
      "-PclientSize=$size" -q --console=plain) || exit 1
  # what this build compiled is what the game starts with: the first swap takes only what changes after it
  mark_swapped "$DEV/swapped"
  echo "built: $(since "$t0") s"
  echo "$port" > "$DEV/port"; echo "$save" > "$DEV/save"
  rig_java "$ROOT/mod/build/rig/dev-client.sh" > "$DEV/java"
  rm -rf "$DEV/inbox"; mkdir -p "$DEV/inbox"
  cat > "$DEV/launch.sh" <<EOF
export ALSOFT_CONF='$DEV/alsoft.conf'
echo \$\$ > '$DEV/pid'
exec bash '$ROOT/mod/build/rig/dev-client.sh'
EOF
  local w=${size%x*} h=${size#*x}
  local own=() mode=(--soft) run=_run; no_user_manager && own=(setsid)
  # a window with its title bar does not fit a screen of its own size
  [ -n "$gpu" ] && mode=(--gpu --wait) run=_run_gpu w=$((w + 64)) h=$((h + 160))
  touch "$DEV/active"
  # a game that ended by itself, by a crash too, leaves the card to the next one at once
  [ -z "$gpu" ] || export INCOMING_GPU_DROP=1
  nohup "${own[@]}" "$ROOT/tools/laptop_job.sh" "${mode[@]}" "devclient-$TREE_ID" -- "$ROOT/tools/dev_client.sh" $run "$w" "$h" > "$DEV/job.log" 2>&1 &
  local job=$!; echo $job > "$DEV/queued"
  no_user_manager && job_pid_write "$DEV/job.pid" $job
  # the unit exists once laptop_job.sh passed its admission lock; a refusal ends the job first
  local waited=0
  until running; do
    kill -0 $job 2>/dev/null || { cat "$DEV/job.log" >&2; exit 1; }
    waited=$((waited + 1)); [ $waited = 25 ] && [ -n "$gpu" ] && echo "waiting for the card: $("$ROOT/tools/gpu_lease.sh" status 2>&1 | head -n 2 | tr '\n' ' ')"
    sleep 0.2
  done
  # in the world with all in view built, vanilla's warning for a world with experimental settings pressed, HUD hidden
  hand ready 900 || { tail -n 30 "$DEV/job.log" "$RUN/logs/latest.log" >&2; stop >&2; exit 1; }
  if [ -n "$view" ]; then hand cap >/dev/null; fi
  echo "dev client in $save: $(since "$t0") s from the command; $(grep -m1 '^renderer:' "$DEV/client.out" 2>/dev/null || echo "renderer: GPU (exclusive lease)")"
}

# the job of a start that still waits for the card has no unit yet
queued() { local p; p=$(cat "$DEV/queued" 2>/dev/null) && [ -n "$p" ] && grep -qsz laptop_job.sh "/proc/$p/cmdline" && echo "$p"; }

stop() {
  local waits
  running || { waits=$(queued) && kill -TERM "$waits" && echo "the start waiting for the card is cancelled" || echo "dev client is not running"; return 0; }
  # the client JVM first, alone (its shutdown saves the world and writes the JFR ring), then the unit with KWin and
  # Xwayland; JVMs of the unit's own cgroup subtree only (tools/sandbox.sh stop)
  local u cg p own java=() alive
  if no_user_manager; then java=($(job_procs "$(job_pid_lead "$DEV/job.pid")" -x java))
  else for u in $(systemctl --user list-units "$UNIT-*" --state=active --no-legend --plain | awk '{print $1}'); do
    cg=$(systemctl --user show "$u" -p ControlGroup --value)
    [[ $cg == */"$u" ]] && [ -d "/sys/fs/cgroup$cg" ] || continue
    for p in $(find "/sys/fs/cgroup$cg" -name cgroup.procs -exec cat {} + 2>/dev/null); do
      own=$(sed -n 's/^0:://p' "/proc/$p/cgroup" 2>/dev/null)
      [ "$(cat /proc/"$p"/comm 2>/dev/null)" = java ] && { [ "$own" = "$cg" ] || [[ $own == "$cg"/* ]]; } && java+=("$p")
    done
  done; fi
  if [ ${#java[@]} -gt 0 ]; then
    kill -TERM "${java[@]}" 2>/dev/null
    for _ in $(seq 600); do
      alive=0; for p in "${java[@]}"; do [ -d /proc/"$p" ] && [ "$(awk '{print $3}' /proc/"$p"/stat 2>/dev/null)" != Z ] && alive=1; done
      [ $alive = 0 ] && break; sleep 0.1
    done
  fi
  if no_user_manager; then job_pid_stop "$DEV/job.pid"
  else systemctl --user stop "$UNIT-*"; fi
  [ -z "$(cat "$DEV/lease" 2>/dev/null)" ] || { "$ROOT/tools/gpu_lease.sh" release >/dev/null 2>&1; rm -f "$DEV/lease"; }
  echo "dev client stopped"
}

# inside laptop_job.sh --gpu (it holds the lease, the power mode, and yields to Artem's game)
run_gpu() {
  echo 1 > "$DEV/lease"
  "$ROOT/tools/nested_kwin.sh" wayland-incoming-dev "$1" "$2" "bash $DEV/launch.sh" > "$DEV/client.out" 2>&1 &
  local pc=$! limit=${INCOMING_DEV_IDLE:-1800}
  while kill -0 $pc 2>/dev/null; do
    if [ $(( $(date +%s) - $(stat -c %Y "$DEV/active") )) -ge "$limit" ]; then
      echo "no command for $((limit / 60)) min: dev client stopped"; kill -TERM "$(cat "$DEV/pid")" 2>/dev/null
      for _ in $(seq 60); do kill -0 $pc 2>/dev/null || break; sleep 1; done
      kill -TERM $pc 2>/dev/null
    fi
    sleep 5
  done
  wait $pc
}

[ "${BASH_SOURCE[0]}" = "$0" ] || return 0
c=${1:-}; shift || true
case "$c" in
  start) [ $# -ge 1 ] || { echo "start <save> [--from <world dir>]" >&2; exit 2; }; start "$@" ;;
  cmd) need_running; for a in "$@"; do hand "cmd $a" || exit 1; done ;;
  keep) need_running; keep ;;
  again) need_running; again ;;
  probe) need_running; [ $# -ge 1 ] || { echo "probe '<command>'" >&2; exit 2; }; probe "$@" ;;
  variants) need_running; [ $# -ge 1 ] || { echo "variants '<command>'" >&2; exit 2; }; variants "$@" ;;
  way) need_running; hand "way ${1:-shipped}" ;;
  gap) need_running; [ $# -eq 1 ] || { echo "gap '<way> <seconds> <name> <command>' (tools/ball_gap.sh does it whole)" >&2; exit 2; }; hand "gap $1" 900 ;;
  film) need_running; [ $# -ge 3 ] || { echo "film <name> '<command>' <seconds>" >&2; exit 2; }; film "$@" ;;
  ui) need_running; for a in "$@"; do hand "ui $a" || exit 1; done ;;
  hud) need_running; hand "hud ${1:-off}" ;;
  swap) need_running; swap ;;
  reload) need_running; reload ;;
  age) need_running; hand age ;;
  skip) need_running; [ $# -ge 1 ] || { echo "skip <seconds>" >&2; exit 2; }; hand "skip $1" ;;
  watch) need_running; hand "watch ${1:-on}" ;;
  smoke) need_running; hand "smoke ${1:-on}" ;;
  describe) need_running; hand describe ;;
  tell) need_running; for a in "$@"; do hand "$a" 600 || exit 1; done ;;
  diag) need_running; for a in "$@"; do hand "diag $a" || exit 1; done ;;
  shot) need_running; [ $# -ge 1 ] || { echo "shot <name> [--settle s]" >&2; exit 2; }; shot "$@" ;;
  stop) stop ;;
  status) if running; then echo "running ($UNIT)"; elif queued >/dev/null; then echo "waiting for the card"; else echo "not running"; fi ;;
  _run) vanilla_display "devclient-$TREE_ID" "$1" "$2" "bash $DEV/launch.sh" > "$DEV/client.out" 2>&1 ;;
  _run_gpu) run_gpu "$@" ;;
  *) awk 'NR > 1 && /^#/ { sub(/^# ?/, ""); print; next } NR > 1 { exit }' "$0"; exit 2 ;;
esac
