# Hot swap in a running game from the terminal, sourced by tools/dev_client.sh and tools/sandbox.sh: what an IDE's "reload changed
# classes" does. The game runs on JetBrains Runtime with a debug port (-PhotSwap, mod/build.gradle); jdb gives it the new classes.

# The java a rigLaunch script runs, jdb lies beside it: the last quoted .../bin/java on its exec line
rig_java() { sed -n "s/^exec env .* '\([^']*\/bin\/java\)' .*/\1/p" "$1"; }

# what changed after file $1, the time of the last swap (or of the start): classes | resources | data (recipes, loot, tags: the
# game's own /reload). Resources by their sources: Gradle copies a whole folder anew for one file
changed_since() {
  case "$2" in
    classes) find "$ROOT"/mod/{.,*}/build/classes/java -name '*.class' -newer "$1" ;;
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
