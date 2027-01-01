#!/bin/bash
# The trial of one common air without the game: plain Java, nothing to install. What each part shows: docs/design/laws/trial-air.md.
#   tools/air_trial/run.sh cave 200 rooms coarse8 coarse4 near fine-in euler1    a charge of 200 kg in the cave, each way beside the published formula
#   tools/air_trial/run.sh all        every table of the report but the judge's finest runs, about half an hour; nothing else may run beside it, it takes times
#   AIR_OPTS=-Dtwice=1 ...            options of Java
# The libraries' own laws in the same cave: today.sh.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd) out=${TMPDIR:-/tmp}/air-trial-$(id -u)
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
mkdir -p "$out"
javac -nowarn -Xlint:none -d "$out" "$here"/src/*.java 2>&1 | { grep -v '^Note:' || true; }
run() { java ${AIR_OPTS:-} -cp "$out" Trial "$@"; }
[ "${1:-all}" != all ] && { run "$@"; exit; }
while read -r part; do
    echo "== $part"
    run $part
done <<'PARTS'
cave 200 rooms/1/10 section16/1/10 coarse8/1/10 coarse8/1/1 coarse4/1/10 near near/1/4 fine-in fine-in/1/4 euler1
paces coarse8 coarse4
wave law euler1 1/.5 1/2 4/.5
jet law euler1 1/50 1/4 4/4
body 200 euler1 rooms coarse8 coarse4
body 20 euler1 rooms coarse8 coarse4
door 1 2 4 8 rooms
growth rooms 8 4 near 1
many rooms
many coarse8
many coarse4
many near
many 1
open law 8 4
unloaded whole wall sky store
chance 100
places cave 8
places two 8
places roof 8
places mouth5 8
places room 8
places tunnel 8
PARTS
