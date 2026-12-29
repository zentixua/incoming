#!/usr/bin/env bash
# Is anything read from the card's memory that nobody wrote? Another driver hands out other memory, so a clean picture here says nothing about there: rubbish.c gives every new texture and buffer rubbish instead.
#   tools/gl_rubbish/run.sh lab [out]                  the smoke engine: a strike without and with rubbish (NaN, 1000), new bricks too, is the same to the byte; a minute
#   source tools/gl_rubbish/run.sh game 1000           the game: sets the shell up, then tools/sandbox.sh start, shot … as ever, and look at the frames beside those without
# To find which memory it is: GL_RUBBISH_SAYS=1 numbers them all in the log, GL_RUBBISH_ONLY=from:to dirties only those.
rubbish_root=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd); rubbish_so="$rubbish_root/mod/build/librubbish.so"
mkdir -p "$rubbish_root/mod/build"; gcc -shared -fPIC -O1 -o "$rubbish_so" "$rubbish_root/tools/gl_rubbish/rubbish.c" -ldl || { echo "no compiler" >&2; return 1 2>/dev/null || exit 1; }
case "${1:-lab}" in
  game) export GL_RUBBISH=${2-1000} JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dorg.lwjgl.opengl.libname=$rubbish_so" ;;
  lab)
    set -euo pipefail; out=$(realpath -m "${2:-$(mktemp -d)}"); mkdir -p "$out"; rm -rf "$out"/{clean,nan,big}; cd "$rubbish_root"
    [ -n "${NOBUILD:-}" ] || (cd mod && ./gradlew --daemon -q matterLabClasspath devtestClasses strikeLabClasses)
    take() { GL_RUBBISH=$2 LAB_OPTS="-Dorg.lwjgl.opengl.libname=$rubbish_so ${3:-}" NOBUILD=1 tools/matter_lab/run.sh strike "$out/$1" weapon=shahed ground=turf end=.3 shots=.3 slots=128 states=.3 > "$out/$1.log" 2>&1 || { tail -n 5 "$out/$1.log"; exit 1; }; }
    jobs_=(); take clean "" & jobs_+=($!); take nan nan -Dlab.unwritten=NaN & jobs_+=($!); take big 1000 -Dlab.unwritten=1000 & jobs_+=($!)
    for j in "${jobs_[@]}"; do wait "$j" || { echo "FAILED: a run did not end ($out)"; exit 1; }; done
    bad=0; for f in "$out"/clean/*; do for r in nan big; do cmp "$f" "$out/$r/$(basename "$f")" || bad=1; done; done
    grep -h "unwritten:\|^\[rubbish\].*began" "$out"/{nan,big}.log | sort | uniq -c
    for r in nan big; do grep -q "unwritten: [1-9][0-9]* bricks" "$out/$r.log" && grep -q "rubbish\] [1-9][0-9]* textures" "$out/$r.log" || { echo "FAILED: nothing began as rubbish ($out/$r.log)"; exit 1; }; done
    [ $bad = 0 ] && echo "nothing unwritten is read" || { echo "FAILED: something is read that nobody wrote ($out)"; exit 1; } ;;
  *) sed -n 2,6p "${BASH_SOURCE[0]}"; exit 64 ;;
esac
