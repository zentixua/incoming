#!/usr/bin/env bash
# What a change of the window's size makes anew, whoever asks for it (the game, Sodium, a shader pack, we), and which GL call holds the thread. On any card or none.
#   source tools/gl_calls/run.sh <log>       sets the shell up; then tools/sandbox.sh start, tools/dev_client.sh start … as ever, and change the size (sandbox: `fx 'size 1200x675'`)
#   python3 tools/gl_calls/table.py <log> [--all]    per size: pictures made, MB, programs linked, slow calls and the longest of each kind
# GL_CALLS_MS=20: a call that took this long is written down; GL_CALLS_KB=256: pictures from this size on. The window's swap goes past LWJGL and is not seen: a long frame without a slow call here was held there.
[ -n "${1:-}" ] || { sed -n 2,5p "${BASH_SOURCE[0]}"; return 64 2>/dev/null || exit 64; }
calls_root=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd); calls_so="$calls_root/mod/build/libglcalls.so"
mkdir -p "$calls_root/mod/build"; gcc -shared -fPIC -O1 -o "$calls_so" "$calls_root/tools/gl_calls/calls.c" -ldl || { echo "no compiler" >&2; return 1 2>/dev/null || exit 1; }
export GL_CALLS=$(realpath -m "$1") JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dorg.lwjgl.opengl.libname=$calls_so"
