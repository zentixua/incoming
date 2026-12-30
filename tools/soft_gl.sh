# The display of a windowless client and what draws it: nested KWin where it is installed, xvfb-run elsewhere, there by the card
# if the machine has `on-gpu` in the place of xvfb-run (a rented one), else by the CPU (Mesa llvmpipe: no lease, many at once).
# Sourced by the client scripts. The CPU's frames match the GPU's for vanilla rendering (same GL 4.6 core pipeline, Mesa conformance);
# frame and GPU times do not: frame-cost questions go to the GPU (tools/dev_client.sh probe).
#
#   by_lease             this machine gives a client the card alone, under the lease: nested KWin, and not INCOMING_CPU_ONLY=1
#   xvfb_on_card         without KWin, the card draws: nothing of the CPU's (its GL selection, low priority, memory reserve) applies
#   soft_gl_env          exports the GL selection, thread and heap limits for the client; the heap
#                        (INCOMING_CLIENT_HEAP, read by build.gradle) must be exported before `gradlew rigLaunch`
#   soft_mem_ok          refuses (75, with numbers) when the machine cannot spare one more client: available memory
#                        minus the unused part of every running CPU client's ceiling must still hold this client's
#                        ceiling and the reserve (tools/laptop_job.sh --soft checks it again under a lock until its unit
#                        exists, so simultaneous starts cannot both spend the same memory)
#   tree_id [root]       unit and socket name of a worktree: its directory name plus a hash of its full path (two trees
#                        named alike in different places do not share a sandbox unit or a CPU display)
#   soft_display <name> <w> <h> <command>   runs the command on a display outside the lease: nested KWin on the CPU, on socket
#                        wayland-incoming-soft-<name> where KWin exists (tools/nested_kwin.sh with INCOMING_SOFT=1; the
#                        prefix is how tools/gpu_lease.sh tells it from a GPU client), otherwise xvfb-run; no host audio
#   vanilla_display <name> <w> <h> <command>   with KWin a vanilla client (no shader pack, DH or Voxy) on the GPU when a shared slot
#                        is free (tools/gpu_lease.sh gpu_slot_take: nested KWin on wayland-incoming-shared-<name>), else
#                        at once on the CPU (soft_display); never waits. Writes `gpu` or `soft` to INCOMING_RENDERER_FILE if
#                        set; Artem's game starting stops a GPU client (75, "Artem's game started"), as every GPU client.
#                        INCOMING_CPU_ONLY=1 keeps it on the CPU. Without KWin: any client, by soft_display
#
# INCOMING_SOFT_HEAP: client heap (default 3g, drawn by a card without KWin 5g; 1536m fits netcup beside its servers: a flat sandbox used < 0.9 GB);
# INCOMING_SOFT_THREADS: llvmpipe raster threads (default half the CPUs, at most 8: two clients fit a 16-thread laptop
# beside Artem's game); INCOMING_SOFT_RESERVE_MB: memory left for everyone else after the client starts (default 4096,
# netcup's floor; the laptop keeps the same so Artem's game never swaps).

by_lease() { [ -z "${INCOMING_CPU_ONLY:-}" ] && command -v kwin_wayland >/dev/null; }
xvfb_on_card() { ! command -v kwin_wayland >/dev/null && command -v on-gpu >/dev/null; }

soft_gl_env() {
  # the game JVM only (build.gradle clientScenario): JAVA_TOOL_OPTIONS would also size Gradle's JVMs inside the unit
  local heap=3g; xvfb_on_card && heap=5g
  export INCOMING_CLIENT_HEAP="${INCOMING_SOFT_HEAP:-$heap}"
  xvfb_on_card && return
  local n; n=$(nproc 2>/dev/null || echo 4)
  export INCOMING_SOFT=1
  # GLVND: Mesa's GLX/EGL even where the X server names the NVIDIA vendor (Xwayland on the laptop)
  export __GLX_VENDOR_LIBRARY_NAME=mesa
  [ -e /usr/share/glvnd/egl_vendor.d/50_mesa.json ] && export __EGL_VENDOR_LIBRARY_FILENAMES=/usr/share/glvnd/egl_vendor.d/50_mesa.json
  export LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe
  # one compiled-shader cache for all trees and sockets: a cold llvmpipe compiles the nuclear volume shaders for 140 s
  export MESA_SHADER_CACHE_DIR="${MESA_SHADER_CACHE_DIR:-$HOME/.cache/incoming-mesa-shaders}"
  export LP_NUM_THREADS="${INCOMING_SOFT_THREADS:-$(( n / 2 > 8 ? 8 : (n / 2 < 1 ? 1 : n / 2) ))}"
}

# Memory ceiling of one vanilla client, MB: heap + 2 GB native (llvmpipe keeps textures and framebuffers in process memory;
# a flat-world sandbox with -Xmx3g peaked at 3.0 GB of unit memory on the CPU and 4.25 GB on a shared GPU slot, the NVIDIA
# driver's memory beside a grown heap, 20.11). tools/laptop_job.sh --soft sets it as the unit's MemoryMax without swap,
# so the worst case is known before start
soft_mem_cap() {
  local heap=${INCOMING_SOFT_HEAP:-3g}
  case "$heap" in *g|*G) heap=$(( ${heap%?} * 1024 )) ;; *m|*M) heap=${heap%?} ;; esac
  echo $(( heap + 2048 ))
}

# Unused part of the running laptop jobs' ceilings, MB (every laptop_job.sh unit has a MemoryMax)
soft_mem_promised() {
  local u
  for u in $(systemctl --user list-units 'incoming-job-*' --state=active --no-legend --plain 2>/dev/null | awk '{print $1}'); do
    # key=value lines: `show --value` prints properties in systemd's order, not the order asked
    systemctl --user show "$u" -p MemoryMax -p MemoryCurrent 2>/dev/null; echo
  done | soft_mem_headroom
}

# MemoryMax=/MemoryCurrent= blocks (blank line between units) → MB still promised: units without a finite MemoryMax
# promise nothing
soft_mem_headroom() {
  awk -F= '/^MemoryMax=/ { max = $2 } /^MemoryCurrent=/ { cur = $2 }
    /^$/ { if (max ~ /^[0-9]+$/) { if (cur !~ /^[0-9]+$/) cur = 0; if (cur < max) sum += (max - cur) / 1048576 } max = ""; cur = "" }
    END { if (max ~ /^[0-9]+$/) { if (cur !~ /^[0-9]+$/) cur = 0; if (cur < max) sum += (max - cur) / 1048576 } printf "%d\n", sum }'
}

# Memory admission: the client's ceiling ($1 MB, default soft_mem_cap) must leave the reserve free, after what running
# capped jobs may still take
soft_mem_ok() {
  xvfb_on_card && return
  local avail cap promised; cap=${1:-$(soft_mem_cap)}; promised=$(soft_mem_promised)
  avail=$(awk '/^MemAvailable:/ { print int($2 / 1024) }' /proc/meminfo)
  if [ $(( avail - promised )) -lt $(( cap + ${INCOMING_SOFT_RESERVE_MB:-4096} )) ]; then
    echo "soft client refused: ${avail} MB available, ${promised} MB promised to running laptop jobs; needs its ceiling ${cap} MB + reserve ${INCOMING_SOFT_RESERVE_MB:-4096} MB (INCOMING_SOFT_HEAP lowers the ceiling)" >&2
    return 75
  fi
}

# A host where systemd is not init (a cloud container) has no user manager to put jobs in: laptop_job.sh runs a non-GPU
# job as a plain child there, and the sandbox and dev client track it by its session's leader in a pid file. A host
# with systemd as init whose user bus is unreachable is not this case: its jobs fail at systemd-run, as before.
no_user_manager() { [ ! -d /run/systemd/system ]; }
# the pid file holds the leader's pid and start time (/proc stat field 22), so a reused pid never counts as the job
job_pid_write() { echo "$2 $(awk '{print $22}' "/proc/$2/stat" 2>/dev/null)" > "$1"; }
# the live processes of a job (pgrep's further tests after the leader), by session: laptop_job.sh gives the command a group of its own.
# A zombie has ended: a container's process 1 may never reap it
job_procs() { pgrep -r D,I,R,S,T,t -s "$@"; }
# the job's leader, if its session is still alive and the pid is still that process (or its session outlived a dead leader)
job_pid_lead() {
  local pid start now
  read -r pid start < "$1" 2>/dev/null || return 1
  [ -n "$pid" ] || return 1
  now=$(awk '{print $22}' "/proc/$pid/stat" 2>/dev/null)
  if [ -n "$now" ]; then [ "$now" = "$start" ] || return 1; fi
  job_procs "$pid" >/dev/null 2>&1 || return 1
  echo "$pid"
}
# stop the job's whole session: TERM, then KILL after 20 s; the pid file goes with it
job_pid_stop() {
  local lead; lead=$(job_pid_lead "$1") || { rm -f "$1"; return 0; }
  pkill -TERM -s "$lead"
  for _ in $(seq 200); do job_procs "$lead" >/dev/null || break; sleep 0.1; done
  pkill -KILL -s "$lead"
  rm -f "$1"
}

tree_id() {
  local root; root=$(readlink -m "${1:-$(dirname "${BASH_SOURCE[0]}")/..}")
  # name cut to 40 bytes: wayland-incoming-soft-sandbox-<id> stays inside the 107-byte socket path limit
  local base; base=$(basename "$root"); base=${base:0:40}
  echo "$base-$(printf %s "$root" | md5sum | cut -c1-6)"
}

soft_display() {
  local socket=wayland-incoming-soft-$1 w=$2 h=$3 cmd=$4 root; root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
  if command -v kwin_wayland >/dev/null; then
    INCOMING_SOFT=1 "$root/tools/nested_kwin.sh" "$socket" "$w" "$h" "$cmd"
  elif command -v xvfb-run >/dev/null; then
    local nice=(nice -n "${INCOMING_SOFT_NICE:-10}")
    # VirtualGL's copy of each frame to the X screen, which nobody sees, holds the game at a few FPS: frames are read in the game
    xvfb_on_card && { nice=(); export VGL_READBACK="${VGL_READBACK:-none}"; }
    soft_gl_env
    "${nice[@]}" env PIPEWIRE_REMOTE="$root/mod/run/no-audio-server" PULSE_SERVER="unix:$root/mod/run/no-audio-server" \
      xvfb-run -a -s "-screen 0 ${w}x${h}x24" bash -c "$cmd"
  else
    echo "no CPU display: neither kwin_wayland nor xvfb-run" >&2; return 2
  fi
}

vanilla_display() {
  local name=$1 w=$2 h=$3 cmd=$4 root pc why err rc
  root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
  if xvfb_on_card; then
    echo "renderer: GPU (on-gpu)"
    [ -z "${INCOMING_RENDERER_FILE:-}" ] || echo gpu > "$INCOMING_RENDERER_FILE"
    soft_display "$@"
    return
  fi
  # shellcheck source=gpu_lease.sh
  declare -F gpu_slot_take >/dev/null || source "$root/tools/gpu_lease.sh"
  if [ -n "${INCOMING_CPU_ONLY:-}" ]; then why="INCOMING_CPU_ONLY"
  elif ! command -v kwin_wayland >/dev/null; then why="no nested KWin"
  else
    # in this shell, not $(…): the slot locks (fds 196, 197) must stay open for the client started below
    err=$(mktemp)
    if gpu_slot_take "$name" 2>"$err"; then why=; else why=$(cat "$err"); fi
    rm -f "$err"
  fi
  if [ -n "$why" ]; then
    echo "renderer: CPU (llvmpipe): $why"
    [ -n "${INCOMING_RENDERER_FILE:-}" ] && echo soft > "$INCOMING_RENDERER_FILE"
    soft_display "$@"
    return
  fi
  echo "renderer: GPU, shared slot $GPU_SLOT of $GPU_SLOTS"
  [ -n "${INCOMING_RENDERER_FILE:-}" ] && echo gpu > "$INCOMING_RENDERER_FILE"
  # its own process group (set -m): Artem's game stops the whole session (dbus-run-session, KWin, Xwayland, client),
  # not only its first process. The CPU selection of soft_gl_env (exported before Gradle by callers that may still land
  # here) must not reach this client
  set -m
  env -u INCOMING_SOFT -u LIBGL_ALWAYS_SOFTWARE -u GALLIUM_DRIVER -u __GLX_VENDOR_LIBRARY_NAME -u __EGL_VENDOR_LIBRARY_FILENAMES \
    -u LP_NUM_THREADS -u KWIN_COMPOSE -u XWAYLAND_NO_GLAMOR INCOMING_GPU_SHARED=1 \
    "$root/tools/nested_kwin.sh" "wayland-incoming-shared-$name" "$w" "$h" "$cmd" &
  pc=$!
  set +m
  # the slot stays with the client's session (fds inherited); this shell lets it go
  exec 196>&- 197>&-
  while kill -0 "$pc" 2>/dev/null; do
    if artem_playing; then
      kill -TERM -- "-$pc" 2>/dev/null || true
      # the session gone and the slot free (KWin may outlive its D-Bus wrapper): up to 10 s, then KILL
      for _ in $(seq 100); do kill -0 -- "-$pc" 2>/dev/null || break; sleep 0.1; done
      kill -KILL -- "-$pc" 2>/dev/null || true
      wait "$pc" 2>/dev/null || true
      for _ in $(seq 50); do flock -n "$LEASE.slot$GPU_SLOT" true 2>/dev/null && break; sleep 0.1; done
      echo "Artem's game started at $(date +%T): shared GPU client stopped"
      return 75
    fi
    sleep "${INCOMING_GAME_POLL:-5}"
  done
  rc=0; wait "$pc" || rc=$?
  return $rc
}
