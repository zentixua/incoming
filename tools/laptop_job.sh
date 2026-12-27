#!/usr/bin/env bash
# Heavy job on the host laptop (scenario clients and sandbox, Blender, trailer editing, bench):
#
#   tools/laptop_job.sh [--gpu [--wait] | --light | --soft] [--full --acceptance] <name> -- <command …>
#   tools/laptop_job.sh --status            ← running jobs, GPU holder, jobs waiting for Artem's game
#   tools/laptop_job.sh --ceiling <mode>    ← memory ceiling of a mode (heavy, light, gpu, soft, full): "MemoryMax MemorySwapMax"
#
# Job runs in its own transient systemd --user service (systemd-run --wait --collect), outside its caller's
# group (e.g. Claude app): on exit everything left in the group stops (no stranded nested-session D-Bus
# helpers), and if the system still runs out of memory, this job goes first (OOMScoreAdjust), not Artem's
# programs. Laptop stays awake while job runs (systemd-inhibit).
# The unit lives in agents.slice (laptop-agents installs it with one MemoryMax/MemorySwapMax for all agent work: missions,
# delegate runs, laptop jobs): the sum of all jobs stays inside it, so swap never fills and systemd-oomd never kills the
# Claude app; a job that does not fit is killed inside the slice ("agent work memory … is full"). Without the installed
# unit (a server) the slice has no limit. TMPDIR is the job's own directory on disk (~/.cache/agents-tmp), not the /tmp
# RAM tmpfs, removed when the unit stops.
# Every job has a memory ceiling (MemoryMax, MemorySwapMax): a job past it is stopped inside its own unit and its output
# ends with "laptop_job <name>: memory ceiling … reached", instead of the kernel picking a victim on the whole laptop.
# Ceilings from measured unit peaks (journal, 14 days to 20.11, RAM + swap): GameTest, sweeps, builds and GPU jobs at most
# 9.5 + 1.5 GB (a 7 h GameTest run) and 8.8 + 4.2 GB (a GPU sandbox with a shader pack), so 10 GB + 4 GB swap;
# --full (a copy of a whole pack: prod_client.py; ≈12 GB, runs alone) 20 GB + 4 GB; --soft its client's own
# (soft_gl.sh soft_mem_cap) without swap. INCOMING_JOB_MEM=<size> (INCOMING_JOB_SWAP) sets MemoryMax (MemorySwapMax) for one job.
#
# No job queue: one session works on visuals and GPU at a time, enforced by the GPU lease
# (tools/gpu_lease.sh), not a queue for each job.
#   --gpu    client or Blender: acquires session GPU lease (owner by worktree) before starting service; held by
#            another session: refusal 75 with "GPU held by …, since …" (--wait joins lease queue in arrival
#            order); renews lease while running. Also waits until Artem's game closes (Java in Prism instance
#            directory): shared machine. If caller exits (timeout, lost session) while job waits for game, job never starts (code 75).
#            His game started while the job runs (polled every second) stops the job: "Artem's game started at T: job
#            stopped", code 75. A lost GPU (gpu_lost: nvidia-smi does not answer) refuses with code 69
#            A fault of the card in the kernel log (NVIDIA Xid) while the job runs stops it the same way, code 69: work after
#            a fault can turn a recovered card into one that only a reboot brings back
#            The laptop runs in the balanced power mode for the job and gets the owner's mode back at stop (power_mode.sh);
#            a mode that changed on the way is said in the output: its numbers do not count
#   --light  same as no flag: immediate, no lease (GameTest, build, server need no GPU)
#   --soft   vanilla client (tools/soft_gl.sh: shared GPU slot or CPU): immediate, no lease, idle CPU priority (CPUWeight=idle:
#            Artem's game and every normal process go first), memory capped (soft_gl.sh soft_mem_cap) without swap; a CPU client keeps running while Artem plays
#   --full   a copy of a whole pack (prod_client.py; with any mode but --soft): the larger memory ceiling; only with
#            --acceptance (said on purpose: a fault reported from a pack, or filming with one), refused (2) without
#            it; every such take is a `take <epoch> <task> <name>` row in the load log, and the job prints the task's count
set -euo pipefail

# Artem's game: artem_playing (gpu_lease.sh), java in his Prism instance directory
source "$(dirname "$(readlink -f "$0")")/gpu_lease.sh"

if [ "${1:-}" = --status ]; then
  lease_status || true
  systemctl --user list-units 'incoming-job-*' --state=active --no-legend --plain | awk '{print "  " $1}'
  artem_playing && echo "Artem's game is running: --gpu jobs wait"
  exit 0
fi

# ExecStopPost of every job unit: one row for the delegated task's laptop load (laptop-agents mission-load reads it):
#   cpu <epoch> <task> <unit> <wall s> <cpu s>   — CPU from the unit's own cgroup (cpu.stat), still there at stop-post
# It also removes the job's own TMPDIR (only one under agents-tmp: never a caller's)
if [ "${1:-}" = --account ]; then
  set +e
  # the owner's power mode comes back however the job ended (a killed job too)
  [ -n "${TMPDIR:-}" ] && "$(dirname "$(readlink -f "$0")")/power_mode.sh" end "$TMPDIR/power-was" 2>/dev/null
  case "${TMPDIR:-}" in */agents-tmp/incoming-job-*) rm -rf -- "$TMPDIR" ;; esac
  cg=$(cut -d: -f3 /proc/self/cgroup 2>/dev/null | head -n 1)
  us=$(awk '$1 == "usage_usec" { print $2 }' "/sys/fs/cgroup$cg/cpu.stat" 2>/dev/null)
  [ -n "$us" ] || exit 0
  log=${DELEGATE_LOAD_LOG:-${XDG_STATE_HOME:-$HOME/.local/state}/delegate/load.tsv}
  mkdir -p "$(dirname "$log")" 2>/dev/null
  printf 'cpu\t%s\t%s\t%s\t%s\t%s\n' "$(date +%s)" "${DELEGATE_TASK:--}" "${cg##*/}" \
    "$(( $(date +%s) - ${INCOMING_JOB_START:-$(date +%s)} ))" "$(awk -v u="$us" 'BEGIN { printf "%.1f", u / 1e6 }')" >> "$log" 2>/dev/null
  # the unit hit its memory ceiling (the kernel killed inside it; systemd then stops the rest): the caller prints it
  # memory.events: oom = this cgroup reached its own limit, oom_kill = processes killed in it (also by a global OOM);
  # the slice's own oom count (memory.events.local: its limit, not a job's) grown since the job started
  # (INCOMING_SLICE_OOM) = agents.slice reached its limit
  oom=$(awk '$1 == "oom_kill" { print $2 }' "/sys/fs/cgroup$cg/memory.events" 2>/dev/null)
  own=$(awk '$1 == "oom" { print $2 }' "/sys/fs/cgroup$cg/memory.events" 2>/dev/null)
  slice=$(awk '$1 == "oom" { print $2 }' "/sys/fs/cgroup${cg%/*}/memory.events.local" 2>/dev/null)
  if [ "${SERVICE_RESULT:-}" = oom-kill ] || [ "${oom:-0}" -gt 0 ]; then
    peak=$(awk '{ printf "%.1f", $1 / 1073741824 }' "/sys/fs/cgroup$cg/memory.peak" 2>/dev/null)
    where=host
    [ "${slice:-0}" -gt "${INCOMING_SLICE_OOM:-0}" ] && where=slice
    [ "${own:-0}" -gt 0 ] && where=own
    [ -n "${INCOMING_JOB_OOM:-}" ] && echo "${oom:-1} ${peak:-?} $where" > "$INCOMING_JOB_OOM"
  fi
  exit 0
fi

# memory ceiling of a mode: "MemoryMax MemorySwapMax" (systemd sizes); INCOMING_JOB_MEM, INCOMING_JOB_SWAP override them
_ceiling() {
  local max swap=4G
  case "$1" in
    soft) source "$(dirname "$(readlink -f "$0")")/soft_gl.sh"; max="$(soft_mem_cap)M"; swap=0 ;;
    full) max=20G ;;
    *) max=10G ;;
  esac
  echo "${INCOMING_JOB_MEM:-$max} ${INCOMING_JOB_SWAP:-$swap}"
}
[ "${1:-}" = --ceiling ] && { _ceiling "${2:-heavy}"; exit 0; }
# systemd size (4608M, 6.5G, 1T, bytes) → whole MB (rounded up); nothing (code 1) when it is not one
_mb() {
  LC_ALL=C awk -v v="$1" 'BEGIN {
    if (v !~ /^[0-9]+(\.[0-9]+)?[KkMmGgTt]?$/) exit 1
    u = substr(v, length(v)); n = v + 0
    f = u ~ /[Kk]/ ? 1 / 1024 : u ~ /[Mm]/ ? 1 : u ~ /[Gg]/ ? 1024 : u ~ /[Tt]/ ? 1048576 : 1 / 1048576
    m = n * f; printf "%d\n", (m == int(m)) ? m : int(m) + 1 }'
}

# inside service: --gpu job waits for Artem's game to close. Output without set -e: caller may have exited, and writing to its
# closed pipe must not fail the job
if [ "${1:-}" = --in-unit ]; then
  set +e
  mode=$2; name=$3; caller=$4; shift 5
  said=
  while [ "$mode" = gpu ] && artem_playing; do
    [ -z "$said" ] && { echo "$(date +%T) $name: Artem's game is running — waiting"; said=1; }
    kill -0 "$caller" 2>/dev/null || { echo "$name: caller exited before startup — not starting"; exit 75; }
    lease_renew "$INCOMING_GPU_OWNER" "$(cd "$(dirname "$(readlink -f "$0")")/.." && pwd)" || true
    sleep 30
  done
  [ "$mode" = gpu ] || exec "$@"
  # --gpu job is one GPU client for its whole lifetime (Blender itself, clients inside as components), and
  # session lease renews while it holds the lock
  tree=$(cd "$(dirname "$(readlink -f "$0")")/.." && pwd)
  gpu_client_hold "$INCOMING_GPU_OWNER" "$tree" "job $name" || exit $?
  power="$tree/tools/power_mode.sh"; power_was="${TMPDIR:-/tmp}/power-was"
  "$power" begin "$power_was" && power_ok=1 || power_ok=
  # Artem's game started during the job (19.11: a GPU run measured frame times while he watched a replay): poll every
  # second, stop the whole job (its own process group: TERM, KILL after 10 s) and say so; the job ends with 75.
  # The service stops whatever else is left in its group when this script exits
  set -m
  "$@" &
  job=$!
  set +m
  # faults of the card since the job started: one follower of the kernel log, stopped with this script's unit
  faults="${TMPDIR:-/tmp}/card-faults-$$"
  journalctl --dmesg --follow --lines=0 --output=short-iso --grep='NVRM: Xid' > "$faults" 2>/dev/null &
  follower=$!
  code= unwatched=
  while kill -0 "$job" 2>/dev/null; do
    why=
    if grep -qs Xid "$faults"; then why="the card failed: $(grep -m 1 Xid "$faults")"; code=69
    elif artem_playing; then why="Artem's game started at $(date +%T)"; code=75; fi
    if [ -n "$why" ]; then
      echo "$name: $why: job stopped"
      kill -TERM -- "-$job" 2>/dev/null
      for _ in $(seq 100); do kill -0 -- "-$job" 2>/dev/null || break; sleep 0.1; done
      kill -KILL -- "-$job" 2>/dev/null
      break
    fi
    if [ -n "$power_ok" ] && ! "$power" check "$power_was"; then power_ok=; fi
    if [ -z "$unwatched" ] && ! kill -0 "$follower" 2>/dev/null; then unwatched=1; echo "$name: the kernel log cannot be followed: card faults will not stop this job"; fi
    sleep "${INCOMING_GAME_POLL:-1}"
  done
  # the fault may have ended the job itself before the next look
  if [ -z "$code" ] && grep -qs Xid "$faults"; then echo "$name: the card failed: $(grep -m 1 Xid "$faults"): job ended with it"; code=69; fi
  kill "$follower" 2>/dev/null; rm -f "$faults"
  wait "$job"; rc=$?
  "$power" end "$power_was"
  [ -n "$code" ] || code=$rc
  # the session goes on with the card, unless the job was all it needed it for (a renewal here would take back a lease given up inside)
  if [ -n "${INCOMING_GPU_DROP:-}" ]; then lease_release "$INCOMING_GPU_OWNER"; else lease_renew "$INCOMING_GPU_OWNER" "$tree"; fi || true
  exit $code
fi

# a path as one systemd command-line word: double-quoted, \ and " escaped (a transient property expands no $ or %)
_sd_quote() { local p=${1//\\/\\\\}; p=${p//\"/\\\"}; printf '"%s"' "$p"; }

mode=heavy wait= full=
case "${1:-}" in --gpu) mode=gpu; shift ;; --light) mode=light; shift ;; --soft) mode=soft; shift ;; esac
[ "$mode" = gpu ] && [ "${1:-}" = --wait ] && { wait=--wait; shift; }
[ "${1:-}" = --full ] && [ "$mode" != soft ] && { full=1; shift; }
acceptance=; [ -n "$full" ] && [ "${1:-}" = --acceptance ] && { acceptance=1; shift; }
[ $# -ge 3 ] && [ "$2" = "--" ] || { echo "usage: $0 [--gpu [--wait]|--light|--soft] [--full --acceptance] <name> -- <command …> | --status | --ceiling <mode>" >&2; exit 2; }
name=$1; shift 2
# A whole pack is no test of the mod (AGENTS.md) and never the look loop: the job says it is meant with
# --acceptance, and each one that starts is counted for its task in the load log (`take` rows)
if [ -n "$full" ]; then
  if [ -z "$acceptance" ]; then
    echo "laptop_job $name: a whole pack is for a fault reported from it or for filming; speed and looks are judged without it (AGENTS.md, The mod is tested by itself). For those add --acceptance. A look change iterates in the dev client in seconds (tools/dev_client.sh, client-scenario.md)" >&2
    exit 2
  fi
fi
read -r mem_max mem_swap <<< "$(_ceiling "$([ -n "$full" ] && echo full || echo "$mode")")"

# GPU lease belongs to session: foreign holder refuses (or waits with --wait); before service for immediate refusal
if [ "$mode" = gpu ]; then
  if why=$(gpu_lost); then echo "$why" >&2; echo "laptop_job $name: exit 69"; exit 69; fi
  export INCOMING_GPU_OWNER="${INCOMING_GPU_OWNER:-$(lease_owner)}"
  # without --wait, immediate refusal; with --wait, lease queue waits for running client (lease_take)
  if [ -z "$wait" ] && who=$(gpu_client_busy); then echo "$who" >&2; echo "laptop_job $name: exit 75"; exit 75; fi
  lease_take "$INCOMING_GPU_OWNER" "$(cd "$(dirname "$(readlink -f "$0")")/.." && pwd)" $wait || { echo "laptop_job $name: exit 75"; exit 75; }
  # own lease but own session client still running (another worktree sandbox): --wait waits before service
  said=
  while [ -n "$wait" ] && who=$(gpu_client_busy); do
    [ -z "$said" ] && { echo "$(date +%T) $who — waiting" >&2; said=1; }
    sleep 10
    # that client may have given the lease back at its end: ours again, or our place in the queue
    lease_take "$INCOMING_GPU_OWNER" "$(cd "$(dirname "$(readlink -f "$0")")/.." && pwd)" --wait || { echo "laptop_job $name: exit 75"; exit 75; }
  done
fi

# systemd not init (a cloud container): no unit, ceiling, slice, admission or private TMPDIR exists, so a job that needs no
# GPU lease runs as a plain child in its own process group, the container's own memory limit its ceiling; TERM, Ctrl+C or
# HUP on this script stops that group as they stop the unit elsewhere (soft_gl.sh no_user_manager)
source "$(dirname "$(readlink -f "$0")")/soft_gl.sh"
if [ "$mode" != gpu ] && no_user_manager; then
  echo "laptop_job $name: systemd is not init here: running without a unit" >&2
  set -m; "$@" & child=$!; set +m
  trap 'kill -TERM -- "-$child" 2>/dev/null; wait $child; echo "laptop_job $name: stopped" 2>/dev/null; exit 143' TERM INT HUP
  code=0; wait $child || code=$?
  echo "laptop_job $name: exit $code"
  exit "$code"
fi
# service environment contains only what the job needs (service does not inherit shell environment)
envs=()
while IFS= read -r line; do envs+=(-E "$line"); done < <(env | grep -E '^(JAVA_HOME|MC_DIR|INCOMING_[A-Z_]+|DELEGATE_[A-Z_]+|PYTHON_CPU_COUNT|XDG_RUNTIME_DIR|XDG_STATE_HOME)=' || true)

# memory ceiling (_ceiling); OOMPolicy=stop: a kill inside the unit stops the whole job, --account reports it
oomfile="${XDG_RUNTIME_DIR:-/run/user/$(id -u)}/incoming-job-$name-$$.oom"
rm -f "$oomfile"
props=(-p OOMScoreAdjust=500 -p MemoryMax="$mem_max" -p MemorySwapMax="$mem_swap" -p OOMPolicy=stop -E INCOMING_JOB_OOM="$oomfile")
# agents.slice: one ceiling for all agent work (header); its oom count now, so --account tells a full slice from the unit's own
slice_cg=$(systemctl --user show agents.slice -p ControlGroup --value 2>/dev/null || true)
slice_mem=$(systemctl --user show agents.slice -p MemoryMax --value 2>/dev/null || true)
slice_props=(--slice=agents.slice -E INCOMING_SLICE_OOM="$(awk '$1 == "oom" { print $2 }' "/sys/fs/cgroup$slice_cg/memory.events.local" 2>/dev/null || echo 0)")
# the job's temporary files on disk (header), removed at stop (--account); the name only in a safe form, one path part
tmp_dir="${XDG_CACHE_HOME:-$HOME/.cache}/agents-tmp/incoming-job-${name//[^A-Za-z0-9_.-]/_}-$$"
slice_props+=(-E TMPDIR="$tmp_dir")
if [ "$mode" = soft ]; then
  # idle CPU class and the client's memory ceiling (soft_mem_cap, above): a CPU client never pushes the host into swap;
  # INCOMING_SOFT_UNIT tells scripts inside that the ceiling is already theirs
  source "$(dirname "$(readlink -f "$0")")/soft_gl.sh"
  props+=(-p CPUWeight=idle -p Nice=10 -E INCOMING_SOFT_UNIT=1)
  # admission and unit start under one lock: a second start counts this unit's ceiling as promised
  # fd 198 (199 is the GPU client lock): closed for the job itself, so the lock ends with this script's hold
  exec 198>"${XDG_RUNTIME_DIR:-/run/user/$(id -u)}/incoming-soft-admit.lock"
  flock 198
  # admission for the ceiling this unit actually gets (INCOMING_JOB_MEM included), not the default estimate
  cap_mb=$(_mb "$mem_max") || { echo "laptop_job $name: memory ceiling '$mem_max' is not a size (INCOMING_JOB_MEM)" >&2; exit 2; }
  soft_mem_ok "$cap_mb" || { echo "laptop_job $name: exit 75"; exit 75; }
fi
# keep the laptop awake; a server without a session seat (netcup: "Access denied") has no sleep to inhibit
inhibit=(systemd-inhibit --what=sleep:idle --who="Incoming: $name" --why="mod check (tools/laptop_job.sh)")
"${inhibit[@]}" true 2>/dev/null || inhibit=()
# the delegated task's load: the unit's CPU goes to the load log at stop (--account); only names, never the command's
# arguments, reach the description and the log
code=0
mkdir -p "$tmp_dir"
# the whole-pack take is counted once it starts (past the lease and admission), as a `take` row of its task
if [ -n "$full" ]; then
  takes_log=${DELEGATE_LOAD_LOG:-${XDG_STATE_HOME:-$HOME/.local/state}/delegate/load.tsv}
  mkdir -p "$(dirname "$takes_log")" 2>/dev/null
  printf 'take\t%s\t%s\t%s\n' "$(date +%s)" "${DELEGATE_TASK:--}" "$name" >> "$takes_log" 2>/dev/null
  echo "laptop_job $name: whole-pack take $(awk -F'\t' -v t="${DELEGATE_TASK:--}" '$1 == "take" && $3 == t' "$takes_log" 2>/dev/null | wc -l) of task ${DELEGATE_TASK:--}" >&2
fi
# stopping this script (Ctrl+C, TERM from a caller's timeout, HUP when its terminal or `ssh -t` link closes) stops its
# service: the client does not outlive the command. Set before the unit starts, so no signal falls between the two. A
# caller started under nohup (sandbox.sh start) ignores HUP, so its long-lived job stays. A plain `ssh host cmd` link
# that drops sends no signal and the service holds the output pipe itself (--pipe): such a job ends on its own (a
# scenario's deadline, the sandbox's idle limit); tools/stray_clients.sh lists any that does not
run=
trap 'systemctl --user stop "incoming-job-$name-$$" 2>/dev/null; [ -n "$run" ] && wait $run; echo "laptop_job $name: stopped" 2>/dev/null; exit 143' TERM INT HUP
"${inhibit[@]}" \
  systemd-run --user --wait --pipe --collect --quiet --same-dir --unit="incoming-job-$name-$$" \
    --description="incoming job $name (task ${DELEGATE_TASK:--})" -E INCOMING_JOB_START="$(date +%s)" \
    -p ExecStopPost="$(_sd_quote "$(readlink -f "$0")") --account" \
    "${props[@]}" "${envs[@]}" "${slice_props[@]}" -- "$(readlink -f "$0")" --in-unit "$mode" "$name" $$ -- "$@" 0<&0 198>&- &
run=$!
if [ "$mode" = soft ]; then
  # hold the admission lock until the unit (and its MemoryMax) exists or the start failed: never while it is pending
  until systemctl --user is-active -q "incoming-job-$name-$$" || ! kill -0 $run 2>/dev/null; do sleep 0.1; done
  exec 198>&-
fi
wait $run || code=$?
# systemd-run --wait returns only when the unit has ended; a unit still active means systemd-run itself was killed: the
# job is over for its caller, so its client goes too
if systemctl --user is-active -q "incoming-job-$name-$$" 2>/dev/null; then
  systemctl --user stop "incoming-job-$name-$$" 2>/dev/null || true
  echo "laptop_job $name: systemd-run ended before its unit (caller gone): unit stopped" 2>/dev/null || true
fi
rm -rf -- "$tmp_dir"   # also when the unit never started (its ExecStopPost removes it otherwise)
if [ -s "$oomfile" ]; then
  read -r killed peak where < "$oomfile"
  if [ "$where" = slice ]; then
    echo "laptop_job $name: agent work memory (agents.slice: missions, delegate runs and laptop jobs together, MemoryMax $(awk -v b="$slice_mem" 'BEGIN { printf "%.0f GB", b / 1073741824 }')) is full: $killed process(es) killed inside its unit, peak $peak GB; job stopped (other agent work holds the memory: run it when that ends)"
  elif [ "$where" = host ]; then
    echo "laptop_job $name: out of memory on the laptop (below its ceiling $mem_max): $killed process(es) killed inside its unit, peak $peak GB; job stopped"
  else
    echo "laptop_job $name: memory ceiling $mem_max (+ $mem_swap swap) reached: $killed process(es) killed inside its unit, peak $peak GB; job stopped (laptop_job.sh --full --acceptance or INCOMING_JOB_MEM for a larger job)"
  fi
  rm -f "$oomfile"
fi
# completion line for background waiter: exit code immediately visible, startup failure not lost
echo "laptop_job $name: exit $code"
exit $code
