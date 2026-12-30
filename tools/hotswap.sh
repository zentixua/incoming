# A running game from the terminal, sourced by tools/dev_client.sh and tools/sandbox.sh (both source soft_gl.sh first): its job, a line to it
# and its answer, and hot swap, what an IDE's "reload changed classes" does. The game runs on JetBrains Runtime with a debug port (-PhotSwap,
# mod/build.gradle); jdb gives it the new classes.

# Seconds since timestamp $1 (date +%s.%N)
since() { awk -v a="$1" -v b="$(date +%s.%N)" 'BEGIN { printf "%.1f", b - a }'; }

# the job of unit $1 is there; without a user manager (a cloud container) it is a plain session, its leader in $2 (soft_gl.sh)
job_running() {
  if no_user_manager; then job_pid_lead "$2" >/dev/null 2>&1
  else [ -n "$(systemctl --user list-units "$1-*" --state=active --no-legend --plain)" ]; fi
}

# One line $2 to the game that reads folder $1 (inbox/<id>.cmd, answer <id>.done; `active` tells its job that someone works with it): prints
# "$4$2 → answer", code 1 on an error, after $3 seconds or when the game is gone (`running` of the caller; 2: gone)
ask_game() {
  local dir=$1 id done t=0 res
  id=$(date +%s%N); mkdir -p "$dir/inbox"; touch "$dir/active"
  printf '%s\n' "$2" > "$dir/inbox/$id.tmp" && mv "$dir/inbox/$id.tmp" "$dir/inbox/$id.cmd"
  done="$dir/inbox/$id.done"
  while [ ! -f "$done" ]; do
    running || return 2
    sleep 0.1; t=$((t + 1))
    [ $((t % 100)) = 0 ] && touch "$dir/active"
    [ $t -gt $(($3 * 10)) ] && { echo "no answer within $3 s: $2" >&2; return 1; }
  done
  res=$(cat "$done"); rm -f "$done"
  echo "${4:-}$2 → $res"
  [[ $res == ok* ]]
}

# TERM the given JVMs alone first: their shutdown saves the world and writes the JFR ring (run.jfr); up to $1 s, a zombie counts as gone
stop_jvms() {
  local limit=$1 p alive; shift
  [ $# -gt 0 ] || return 0
  kill -TERM "$@" 2>/dev/null
  for _ in $(seq $((limit * 10))); do
    alive=0; for p in "$@"; do [ -d /proc/"$p" ] && [ "$(awk '{print $3}' /proc/"$p"/stat 2>/dev/null)" != Z ] && alive=1; done
    [ $alive = 0 ] && break; sleep 0.1
  done
}

# End the job of unit $1 (leader file $2). The client JVM first, alone, up to $3 s: stopping the unit at once also takes KWin and Xwayland, and the
# client dies with its display before it has saved. JVMs of the unit's own cgroup subtree only; a vanished unit (empty ControlGroup) signals nothing
stop_job() {
  local u cg p own java=()
  if no_user_manager; then
    java=($(job_procs "$(job_pid_lead "$2")" -x java))
    stop_jvms "$3" "${java[@]}"
    job_pid_stop "$2"
    return 0
  fi
  for u in $(systemctl --user list-units "$1-*" --state=active --no-legend --plain | awk '{print $1}'); do
    cg=$(systemctl --user show "$u" -p ControlGroup --value)
    [[ $cg == */"$u" ]] && [ -d "/sys/fs/cgroup$cg" ] || continue
    for p in $(find "/sys/fs/cgroup$cg" -name cgroup.procs -exec cat {} + 2>/dev/null); do
      # literal membership: the unit's cgroup itself or below it, not a sibling sharing its name as a prefix
      own=$(sed -n 's/^0:://p' "/proc/$p/cgroup" 2>/dev/null)
      [ "$(cat /proc/"$p"/comm 2>/dev/null)" = java ] && { [ "$own" = "$cg" ] || [[ $own == "$cg"/* ]]; } && java+=("$p")
    done
  done
  stop_jvms "$3" "${java[@]}"
  systemctl --user stop "$1-*"
}

# The java a rigLaunch script runs, jdb lies beside it: the last quoted .../bin/java on its exec line
rig_java() { sed -n "s/^exec env .* '\([^']*\/bin\/java\)' .*/\1/p" "$1"; }

# Every compiled class with its checksum. By content, not by file time: Gradle at times compiles hundreds of unchanged classes anew
class_sums() { find "$ROOT"/mod/{.,*}/build/classes/java -name '*.class' -exec md5sum {} + 2>/dev/null | LC_ALL=C sort -u; }

# the game now runs what is compiled: $1, the time of the last swap (or of the start), and the classes of that moment beside it
mark_swapped() { touch "$1" && class_sums > "$1.classes"; }

# what changed after $1 (mark_swapped): classes | resources | data (recipes, loot, tags: the game's own /reload).
# Resources by their sources: Gradle copies a whole folder anew for one file
changed_since() {
  case "$2" in
    classes) class_sums | LC_ALL=C comm -13 <(cat "$1.classes") - | cut -c35- ;;  # no list: all, so a restart
    resources) find "$ROOT"/mod/{.,*}/src/*/resources -type f -not -path '*/data/*' -newer "$1" ;;
    data) find "$ROOT"/mod/{.,*}/src/*/resources -type f -path '*/data/*' -newer "$1" ;;
  esac 2>/dev/null | sort -u
}

# redefine <java> <port> <class file> …: a class the game has not loaded yet is read from its new file when first used. Code 3: refused
redefine() {
  local jdb port=$2 out f name mixins code; jdb="$(dirname "$1")/jdb"; shift 2
  [ -x "$jdb" ] || { echo "no jdb beside the game's java ($jdb): stop, then start" >&2; return 3; }
  # the game has mixins woven into its classes already: a new version of one changes nothing
  mixins=$(printf '%s\n' "$@" | grep '/mixin/' | head -n 3)
  [ -z "$mixins" ] || { echo "a changed mixin needs a restart: $mixins" >&2; return 3; }
  out=$(set -o pipefail; for f in "$@"; do
    name=${f#*/build/classes/java/}; name=${name#*/}; name=${name%.class}
    echo "redefine ${name//\//.} $f"
  done | { cat; echo exit; } | timeout 120 "$jdb" -attach "127.0.0.1:$port" 2>&1)
  code=$?
  [ $code != 124 ] || { echo "hot swap did not finish in 120 s ($# classes): stop, then start" >&2; return 3; }
  # jdb prints "Initializing jdb" once attached
  grep -q 'Initializing jdb' <<< "$out" || { echo "jdb could not attach to 127.0.0.1:$port: $(head -n 2 <<< "$out")" >&2; return 3; }
  if grep -qi 'failed\|unsupported\|exception\|error' <<< "$out"; then
    grep -i 'failed\|unsupported\|exception\|error' <<< "$out" | head -n 5 >&2
    echo "hot swap refused: stop, then start" >&2
    return 3
  fi
}
