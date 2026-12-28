#!/usr/bin/env bash
# What holds the card back in each pass of the running dev client: NVIDIA Nsight Graphics' GPU Trace, without its window (skill deep-debug).
#
#   export INCOMING_JAVA_WRAP="$(tools/nsight.sh wrap)" INCOMING_CLIENT_JVM=-Dmatter.names=true   then start dev_client.sh
#   tools/nsight.sh take <new folder>        a trace of the running client's next two frames and its tables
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
  client) shift; rm -rf "$HOME_DIR/new"; mkdir -p "$HOME_DIR/new"; echo $$ > "$HOME_DIR/client.pid"
    { echo '#!/bin/sh'; printf 'env | grep -E "^(DISPLAY|XAUTHORITY)=" > "%s"; exec' "$HOME_DIR/env"; printf " '%s'" "${@//\'/\'\\\'\'}"; echo " >'$HOME_DIR/java.log' 2>&1"; } > "$HOME_DIR/java.sh"; chmod +x "$HOME_DIR/java.sh"
    # started by itself (--launch-detached) the client waits for Nsight before it opens a window
    exec "$NGFX" --activity="GPU Trace Profiler" --exe="$HOME_DIR/java.sh" --dir="$PWD" --start-after-hotkey --keep-going --limit-to-frames="${INCOMING_NSIGHT_FRAMES:-2}" \
      --max-duration-ms=1000 --no-timeout --architecture=Ada --metric-set-name="Top-Level Triage" --auto-export --output-dir="$HOME_DIR/new" ;;
  take) [ $# = 2 ] || { echo "take <new folder>" >&2; exit 2; }
    pid=$(cat "$HOME_DIR/client.pid" 2>/dev/null) && [ -d "/proc/$pid" ] || { echo "no client under Nsight: export INCOMING_JAVA_WRAP before its start" >&2; exit 1; }
    [ ! -e "$2" ] || { echo "$2 is there already" >&2; exit 2; }
    env $(grep -E '^(DISPLAY|XAUTHORITY)=' "$HOME_DIR/env") nsenter -t "$pid" --user --net --preserve-credentials python3 -c '
import ctypes as C, time
class Key(C.Structure):  # XKeyEvent; padded to an XEvent
    _fields_ = [("type", C.c_int), ("serial", C.c_ulong), ("sent", C.c_int), ("display", C.c_void_p), ("window", C.c_ulong), ("root", C.c_ulong), ("sub", C.c_ulong),
        ("time", C.c_ulong), ("x", C.c_int), ("y", C.c_int), ("xr", C.c_int), ("yr", C.c_int), ("state", C.c_uint), ("code", C.c_uint), ("same", C.c_int), ("pad", C.c_long * 24)]
x = C.CDLL("libX11.so.6"); x.XOpenDisplay.restype = C.c_void_p; x.XDefaultRootWindow.restype = C.c_ulong
d = C.c_void_p(x.XOpenDisplay(None)); w = C.c_ulong(); x.XGetInputFocus(d, C.byref(w), C.byref(C.c_int()))
code = x.XKeysymToKeycode(d, 0xffc8)  # F11, the key Nsight waits for in the events of the window; XTest would hand it to KWin, which has no keyboard here
for down in 1, 0:
    e = Key(type=3 - down, display=d, window=w.value, root=x.XDefaultRootWindow(d), code=code, same=1)
    x.XSendEvent(d, w, 1, down or 2, C.byref(e)); x.XSync(d, 0); time.sleep(.1)'
    for _ in $(seq 240); do sleep 0.5; [ -s "$HOME_DIR/new/BASE/GPUTRACE_REGIMES.xls" ] && break; done
    [ -s "$HOME_DIR/new/BASE/GPUTRACE_REGIMES.xls" ] || { echo "no trace in 120 s" >&2; exit 1; }
    sleep 2; mkdir -p "$2"; mv "$HOME_DIR"/new/* "$2"/; find "$2" -type f ;;
  *) sed -n '2,11s/^# \{0,1\}//p' "$0"; exit 2 ;;
esac
