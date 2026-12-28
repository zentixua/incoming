#!/usr/bin/env bash
# What holds the card back in each pass of the running dev client: NVIDIA Nsight Graphics' GPU Trace, without its window (skill deep-debug).
#
#   export INCOMING_JAVA_WRAP="$(tools/nsight.sh wrap)" INCOMING_CLIENT_JVM=-Dmatter.names=true   then start dev_client.sh
#   tools/nsight.sh take <new folder> [frames]        a trace of the running client's next frames (default 2) and its tables
#
# Needs the laptop's card, Nsight's package unpacked once its owner has agreed to NVIDIA's licence, and the driver's counters open to the user.
# The client has a network of its own, as under renderdoc.sh: no servers, no hot swap.
# INCOMING_NSIGHT_HOME: where it lives (~/.cache/incoming-nsight).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
HOME_DIR="${INCOMING_NSIGHT_HOME:-$HOME/.cache/incoming-nsight}"
NGFX="$HOME_DIR/2026.4.1/pkg/host/linux-desktop-nomad-x64/ngfx"
export LC_ALL=C.UTF-8
[ -x "$NGFX" ] || { echo "no Nsight Graphics in $HOME_DIR/2026.4.1" >&2; exit 1; }

case "${1:-}" in
  wrap) echo "env INCOMING_RENDERDOC_HOME='$HOME_DIR' '$ROOT/tools/renderdoc.sh' alone '$ROOT/tools/nsight.sh' client" ;;
  client) shift; { echo '#!/bin/sh'; printf 'exec'; printf " '%s'" "${@//\'/\'\\\'\'}"; echo; } > "$HOME_DIR/java.sh"; chmod +x "$HOME_DIR/java.sh"
    "$NGFX" --activity="GPU Trace Profiler" --launch-detached --exe="$HOME_DIR/java.sh" --dir="$PWD" | tee "$HOME_DIR/launch.log" || true
    pid=$(sed -n 's/.*(pid: \([0-9]*\)).*/\1/p' "$HOME_DIR/launch.log" | head -n 1); [ -n "$pid" ] || exit 1
    echo "$pid" > "$HOME_DIR/java.pid"; exec tail --pid="$pid" -f /dev/null ;;
  take) [ $# -ge 2 ] || { echo "take <new folder> [frames]" >&2; exit 2; }
    pid=$(cat "$HOME_DIR/java.pid" 2>/dev/null) && [ -d "/proc/$pid" ] || { echo "no client under Nsight: export INCOMING_JAVA_WRAP before its start" >&2; exit 1; }
    out=$(realpath -m "$2"); mkdir -p "$out"
    nsenter -t "$pid" --user --net --preserve-credentials "$NGFX" --activity="GPU Trace Profiler" --attach-pid="$pid" --start-after-ms=0 \
      --limit-to-frames="${3:-2}" --max-duration-ms=1000 --architecture=Ada --metric-set-name="Top-Level Triage" --auto-export --output-dir="$out" || true
    [ -n "$(find "$out" -name '*.ngfx-gputrace' -print -quit)" ] || { echo "no trace" >&2; exit 1; }
    find "$out" -type f ;;
  *) sed -n '2,11s/^# \{0,1\}//p' "$0"; exit 2 ;;
esac
