#!/usr/bin/env bash
# What holds the card back in each pass of the running dev client: NVIDIA Nsight Graphics' GPU Trace, without its window (skill deep-debug).
#
#   export INCOMING_JAVA_WRAP="$(tools/nsight.sh wrap)" INCOMING_CLIENT_JVM=-Dmatter.names=true   then start dev_client.sh
#   tools/nsight.sh take <new folder>        a trace of the running client's next two frames, and its table as `show` prints it
#   tools/nsight.sh show <folder>            each pass: its time and how busy each part of the card was, in % of the most it can do
#
# Needs an NVIDIA card, Nsight's package unpacked in its home once its user has agreed to NVIDIA's licence, and the driver's counters open to the user
# (https://developer.nvidia.com/ERR_NVGPUCTRPERM; closed in a rented container).
# The client has a network of its own, as under renderdoc.sh: no servers, no hot swap.
# INCOMING_NSIGHT_HOME: where it lives (~/.cache/incoming-nsight).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
HOME_DIR="${INCOMING_NSIGHT_HOME:-$HOME/.cache/incoming-nsight}"
NGFX="$HOME_DIR/2026.4.1/pkg/host/linux-desktop-nomad-x64/ngfx"
export LC_ALL=C.UTF-8
if [ "${1:-}" = wrap ] && grep -qs '^RmProfilingAdminOnly: 1' /proc/driver/nvidia/params && ! (( 0x$(awk '/^CapEff:/ { print $2 }' /proc/self/status) >> 21 & 1 )); then  # 21: CAP_SYS_ADMIN
  echo "the driver keeps the card's counters for the administrator (RmProfilingAdminOnly 1): no trace here. Open: that setting at 0, or CAP_SYS_ADMIN" >&2; exit 1
fi
[ -x "$NGFX" ] || { echo "no Nsight Graphics in $HOME_DIR/2026.4.1" >&2; exit 1; }

case "${1:-}" in
  wrap) echo "env INCOMING_RENDERDOC_HOME='$HOME_DIR' '$ROOT/tools/renderdoc.sh' alone '$ROOT/tools/nsight.sh' client" ;;
  client) shift; rm -rf "$HOME_DIR/new"; mkdir -p "$HOME_DIR/new"; echo $$ > "$HOME_DIR/client.pid"
    { echo '#!/bin/sh'; printf 'env | grep -E "^(DISPLAY|XAUTHORITY)=" > "%s"; exec' "$HOME_DIR/env"; printf " '%s'" "${@//\'/\'\\\'\'}"; echo " >'$HOME_DIR/java.log' 2>&1"; } > "$HOME_DIR/java.sh"; chmod +x "$HOME_DIR/java.sh"
    # started by itself (--launch-detached) the client waits for Nsight before it opens a window
    # F11 is the game's full-screen key too: a take would change the window. A file without a version would lose its keys
    [ ! -f options.txt ] || { sed -i '/^key_key\.fullscreen:/d' options.txt; grep -q '^version:' options.txt || sed -i '1i version:3955' options.txt; echo 'key_key.fullscreen:key.keyboard.unknown' >> options.txt; }
    # the card's architecture by the name Nsight has for it (Ada, Ampere GA10x)
    card=$(nvidia-smi -q | awk -F': *' '/Product Architecture/ && !n++ { split($2, w, " "); print w[1] }')
    arch=$("$NGFX" --help-all 2>/dev/null | grep -oE "\b$card\b( [A-Z]{2}[0-9]+x)?" || true); arch=${arch%%$'\n'*}
    # clocks unaltered: Nsight's own lock on the base clock outlived the client once and halved every later measurement; a short trace with this flag and a clean exit took it off
    exec "$NGFX" --activity="GPU Trace Profiler" --exe="$HOME_DIR/java.sh" --dir="$PWD" --start-after-hotkey --keep-going --limit-to-frames="${INCOMING_NSIGHT_FRAMES:-2}" \
      --max-duration-ms=1000 --no-timeout --architecture="${arch:-$card}" --metric-set-name="Top-Level Triage" --set-gpu-clocks=unaltered --auto-export --output-dir="$HOME_DIR/new" ;;
  take) [ $# = 2 ] || { echo "take <new folder>" >&2; exit 2; }
    pid=$(cat "$HOME_DIR/client.pid" 2>/dev/null) && [ -d "/proc/$pid" ] || { echo "no client under Nsight: export INCOMING_JAVA_WRAP before its start" >&2; exit 1; }
    [ ! -e "$2" ] || { echo "$2 is there already" >&2; exit 2; }
    rm -rf "$HOME_DIR/new/"*  # of a take that came too late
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
    for _ in $(seq 240); do sleep 0.5; [ -s "$HOME_DIR/new/BASE_UNLOCKED/GPUTRACE_REGIMES.xls" ] && break; done
    [ -s "$HOME_DIR/new/BASE_UNLOCKED/GPUTRACE_REGIMES.xls" ] || { echo "no trace in 120 s" >&2; exit 1; }
    sleep 2; mkdir -p "$2"; mv "$HOME_DIR"/new/* "$2"/; exec "$0" show "$2" ;;
  show) [ $# = 2 ] || { echo "show <folder>" >&2; exit 2; }
    python3 -I - "$2/BASE_UNLOCKED" <<'PY'
import csv, sys
def table(name):
    with open(f"{sys.argv[1]}/{name}.xls", encoding="utf-8", newline="") as f: return [r for r in csv.reader(f, delimiter="\t") if r]
times, (head, *rows) = table("D3DPERF_EVENTS"), table("GPUTRACE_REGIMES")
# each measure stands once a frame; only the first is read: in the later ones a pass that did not run keeps a time all the same
shown = {"shader": "GPUTrace.sm__throughput", "alu": "sm__inst_executed_pipe_alu_realtime", "tex": "l1tex__throughput", "L2": "lts__throughput", "vram": "dramc__throughput", "pcie": "pcie__throughput",
    "threads": "tpc__warps_active_shader_cs_realtime", "empty": "tpc__warps_inactive_sm_active_realtime", "regs": "tpc__sm_rf_registers_allocated_shader_cs_realtime"}
where = {k: next(i for i, h in enumerate(head) if v + ".avg.pct_of_peak" in h) for k, v in shown.items()}
left = {}
for r in rows: left.setdefault(r[0], []).append(r)
total = {}  # by pass: its runs, its time, and the measures weighed by time
for name, ms, *_ in times[1:]:
    row, now = left[name].pop(0), float(ms or 0)
    if now <= 0: continue  # it did not run in this frame
    t = total.setdefault(name, [0, 0.0, dict.fromkeys(shown, 0.0)]); t[0] += 1; t[1] += now
    for k, at in where.items(): t[2][k] += now * float(row[at] or 0)
print(f"{'pass':<20}{'runs':>5}{'ms':>8}" + "".join(f"{k:>9}" for k in shown))
for name, (runs, ms, sums) in sorted(total.items(), key=lambda t: -t[1][1]): print(f"{name:<20}{runs:>5}{ms:>8.2f}" + "".join(f"{v / ms:>9.0f}" for v in sums.values()))
print("whole frame, ms (idle time too):", *(r[1] for r in table("FRAME") if r[0] == "GPU frame time"))
PY
    ;;
  *) sed -n '2,13s/^# \{0,1\}//p' "$0"; exit 2 ;;
esac
