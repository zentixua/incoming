#!/usr/bin/env bash
# The matter engine outside the game (StrikeLab in mod/src/strikeLab; the scene examples is the engine's own, MatterLab): tools/matter_lab/run.sh <scene> <out folder> [key=value ...]
# Builds first unless NOBUILD=1. Without a display it runs on Xvfb and the CPU (Mesa).
set -euo pipefail
root=$(cd "$(dirname "$0")/../.." && pwd); cd "$root/mod"
out=$(realpath -m "$2"); scene=$1; shift 2
cp=build/matter-lab.classpath
if [ -z "${NOBUILD:-}" ]; then ./gradlew --daemon -q matterLabClasspath devtestClasses strikeLabClasses >&2; fi
# as the game's checks: every step is taken and waited for, and each says so in the log
run=(java -Xmx2g -Dmatter.exact=true -Dorg.apache.logging.log4j.level=INFO ${LAB_OPTS:-} -cp "${LAB_FIRST:+$LAB_FIRST:}$(cat $cp)" ua.zentix.matter.StrikeLab "$scene" "$out" "$@")
if [ -n "${DISPLAY:-}" ]; then exec "${run[@]}"; fi
export LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe
exec xvfb-run -a "${run[@]}"
