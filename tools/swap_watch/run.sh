#!/usr/bin/env bash
# The game's window stands still and every frame waits seconds in glfwSwapBuffers with the card idle: who does not answer, the driver, the X server or the desktop? Linux.
#   tools/swap_watch/run.sh watch <out> [name=Minecraft]     beside a game that runs, before it is minimised, until its window closes: what the X server answers about its pictures, a line a second, and at the
#                                                            first stall the stacks of its threads with the driver's own functions. Nothing is put into the game.
#   tools/swap_watch/run.sh cycle <out> [times=150] [away s=3] [there s=2] [vsync 0|1|2=off while away] [windowed]   no game at all: a plain fullscreen window minimised and brought back, each swap timed, watched the same way.
#                                                            A plain window that freezes too clears every mod. One return in fifty froze in the game, so 150 without one say "rarer" with 95 %. It takes the screen for 13 min
# How to read a freeze (the last lines of <out>/watch.txt):
#   shown, none given back          the X server or the desktop keeps the pictures: the driver has nowhere to draw
#   nothing shown, none given back  they do not even reach the screen: the X server waits for the desktop, if it answers itself (its line says)
#   shown and given back            the driver sleeps though it was answered: its stack (stacks.txt) is the report
#   no picture came by Present      it was frozen before the watch began, the driver takes a way of its own, or the game talks to Wayland itself (facts.txt: the libraries)
set -euo pipefail
here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd); bin=$here/../../mod/build
[ $# -ge 2 ] || { sed -n 2,11p "$0"; exit 64; }
what=$1 out=$2; shift 2; mkdir -p "$bin" "$out"; : > "$out/watch.txt"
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
  if command -v eu-stack >/dev/null; then timeout 20 eu-stack -p "$1" 2>&1; elif command -v gdb >/dev/null; then timeout 30 gdb -p "$1" -batch -ex 'thread apply all bt 25' 2>&1; else echo "neither eu-stack (elfutils) nor gdb: no native stacks"; fi | grep -v '^warning' || true
}
# the process that draws: the game's java may sit in Flatpak's own process numbers, so the window's own word of its pid is no use
drawer() { local m p; for m in /proc/[0-9]*/maps; do p=${m#/proc/}; p=${p%/maps}; [ "$(cat "/proc/$p/comm" 2>/dev/null)" = "$1" ] && grep -q 'libGLX\|libEGL' "$m" 2>/dev/null && { echo "$p"; return; }; done; return 0; }
watching() {
  # $1: the process, $2: the window's name; stacks at the first stall and once more 2 s later, to tell a wait from a slow walk
  local seen=0; while IFS= read -r line; do echo "$line" | tee -a "$out/watch.txt"; case $line in *"SILENT"*|*"NONE GIVEN BACK"*)
    if [ $seen -lt 3 ] && [ -n "$1" ]; then seen=$((seen + 1)); { echo "== $line"; stacks "$1"; sleep 2; stacks "$1"; } >> "$out/stacks.txt"; fi ;; esac; done < <("$bin/swap_watch" "$2" 2>&1)
}
case $what in
  watch) p=$(drawer java); facts "$p" > "$out/facts.txt"; echo "process ${p:-not found: no stacks}, results in $out"; watching "$p" "${1:-Minecraft}" ;;
  cycle)
    gcc -O1 -o "$bin/swap_cycle" "$here/cycle.c" -lglfw -lGL; CYCLE_X11=1 "$bin/swap_cycle" "$@" > "$out/cycle.txt" 2>&1 & c=$!; trap 'kill $c 2>/dev/null || true' EXIT; sleep 1
    facts $c > "$out/facts.txt"; watching $c "swap cycle" > /dev/null; code=0; wait $c || code=$?; trap - EXIT; cat "$out/cycle.txt"; exit $code ;;
  *) sed -n 2,11p "$0"; exit 64 ;;
esac
