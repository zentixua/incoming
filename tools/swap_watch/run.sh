#!/usr/bin/env bash
# The game's window stands still and every frame waits seconds in glfwSwapBuffers with the card idle: who does not answer, the driver, the X server or the desktop? Linux.
#   tools/swap_watch/run.sh watch <out> [name=Minecraft]     beside a game that runs, before it is minimised, until its window closes: what the X server answers about its pictures, a line a second, and at the
#                                                            first stall the stacks of its threads with the driver's own functions. Nothing is put into the game.
#   tools/swap_watch/run.sh cycle <out> [times=150] [away s=3] [there s=2] [vsync 0|1|2=off while away] [windowed]   no game at all: a plain fullscreen window minimised and brought back, each swap timed, watched the same way.
#                                                            A plain window that freezes too clears every mod. One return in fifty froze in the game, so 150 without one say "rarer" with 95 %. It takes the screen for 13 min
# How to read a freeze: the SILENT lines of <out>/watch.txt, always together with the render thread in <out>/stacks.txt (what the driver waits for stands there):
#   STILL HELD, two or more              the X server or the desktop keeps the pictures: the driver has nowhere to draw
#   one held or none                     the driver sleeps though all it was told of came back, or the server owes it an answer for a picture it has not shown: the stack says which
#   NOT KNOWN                            explicit sync gives pictures back without an event: only the stack tells
#   no answer about a picture            it froze before the watch began, or the game does not go by Present (facts.txt: the libraries)
#   the server answers late or never     the X server itself stands
set -euo pipefail
here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd); bin=$here/../../mod/build
[ $# -ge 2 ] || { sed -n 2,13p "$0"; exit 64; }
what=$1 out=$2; shift 2; mkdir -p "$bin" "$out"; : > "$out/watch.txt"; rm -f "$out/stacks.txt"
gcc -O1 -o "$bin/swap_watch" "$here/watch.c" -lX11-xcb -lX11 -lxcb-present -lxcb
facts() {
  local p
  echo "session ${XDG_SESSION_TYPE:-?} ${XDG_CURRENT_DESKTOP:-?}, DISPLAY ${DISPLAY:-none}, WAYLAND_DISPLAY ${WAYLAND_DISPLAY:-none}"; uname -r
  cat /proc/driver/nvidia/version 2>/dev/null || echo "no NVIDIA module"; for p in "kwin_wayland --version" "Xwayland -version"; do timeout 5 $p 2>&1 | head -n 2 || true; done
  [ -z "${1:-}" ] || { echo "the way to the window, by the libraries the game holds:"; grep -oE '[^/]*(libGLX_|libEGL_|egl-wayland|egl-x11|egl-gbm|libwayland-egl|libwayland-client|libX11-xcb|libglfw)[^ ]*' "/proc/$1/maps" | sort -u || true; }
}
stacks() {
  local t
  date -u +%T.%3N; for t in "/proc/$1/task"/*; do [ -r "$t/comm" ] && echo "$(basename "$t") $(cat "$t/comm"): $(cat "$t/wchan" 2>/dev/null), call $(cut -d' ' -f1 "$t/syscall" 2>/dev/null)"; done | grep -E 'Render|nvidia|\[vk|glx|swap|main|java:' || true
  # gdb first: it finds the driver inside Flatpak's own file system, eu-stack gives bare addresses there
  if command -v gdb >/dev/null; then timeout 30 gdb -p "$1" -batch -ex 'thread apply all bt 25' 2>&1; elif command -v eu-stack >/dev/null; then timeout 20 eu-stack -p "$1" 2>&1; else echo "neither gdb nor eu-stack (elfutils): no native stacks"; fi | grep -v '^warning' || true
  cp "/proc/$1/maps" "$out/maps.txt" 2>/dev/null || true
}
# said before the wait, not after the one freeze in fifty: whether the stacks can be taken at all
allowed() {
  command -v gdb >/dev/null || command -v eu-stack >/dev/null || echo "WARNING: no gdb: a freeze would leave no stacks (install gdb)"
  cat "/proc/$1/syscall" >/dev/null 2>&1 || echo "WARNING: the system does not let one program look into another: a freeze would leave no stacks. Until the next boot: sudo sysctl kernel.yama.ptrace_scope=0"
}
# the process that draws: the game's java may sit in Flatpak's own process numbers, so the window's own word of its pid is no use
drawer() { local m p; for m in /proc/[0-9]*/maps; do p=${m#/proc/}; p=${p%/maps}; [ "$(cat "/proc/$p/comm" 2>/dev/null)" = "$1" ] && grep -q 'libGLX\|libEGL' "$m" 2>/dev/null && { echo "$p"; return; }; done; return 0; }
watching() {
  # $1: the process, $2: the window's name; stacks at the first stalls after each return, each once more 2 s later, to tell a wait from a slow walk
  local seen=0 line; while IFS= read -r line; do echo "$line" | tee -a "$out/watch.txt"
    [[ $line != *"(mapped)"* ]] || seen=0
    if [[ $line == *SILENT* ]] && [ $seen -lt 3 ] && [ -n "$1" ]; then seen=$((seen + 1)); { echo "== $line"; stacks "$1"; sleep 2; stacks "$1"; } >> "$out/stacks.txt"; fi
  done < <("$bin/swap_watch" "$2" 2>&1)
}
case $what in
  watch) p=$(drawer java); facts "$p" > "$out/facts.txt"; echo "process ${p:-not found: no stacks}, results in $out"; [ -z "$p" ] || allowed "$p"; watching "$p" "${1:-Minecraft}" ;;
  cycle)
    gcc -O1 -o "$bin/swap_cycle" "$here/cycle.c" -lglfw -lGL; CYCLE_X11=1 "$bin/swap_cycle" "$@" > "$out/cycle.txt" 2>&1 & c=$!; trap 'kill $c 2>/dev/null || true' EXIT; sleep 1
    facts $c > "$out/facts.txt"; allowed $c; watching $c "swap cycle" > /dev/null; code=0; wait $c || code=$?; trap - EXIT; cat "$out/cycle.txt"; exit $code ;;
  *) sed -n 2,13p "$0"; exit 64 ;;
esac
