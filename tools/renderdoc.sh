#!/usr/bin/env bash
# A frame of the running dev client, captured by RenderDoc and read as numbers, without its window (skill deep-debug).
# RenderDoc's own Linux build, downloaded once and checked by hash; its Python answers (tools/renderdoc_ask.py).
#
#   export INCOMING_JAVA_WRAP="$(tools/renderdoc.sh wrap)"   then start sandbox.sh, dev_client.sh or prod_client.py
#   tools/renderdoc.sh take <out.rdc> [frames]        the next frame of the running client, or so many in a row (out-1.rdc, out-2.rdc, …)
#   tools/renderdoc.sh ask <in.rdc> layers <x> <y> [texture]   what changed this pixel (from the left, from the top) of the frame, or of a texture
#   tools/renderdoc.sh ask <in.rdc> at <event> <x> <y>  the draw's or dispatch's shader, uniforms, textures and their values there
#   tools/renderdoc.sh ask <in.rdc> save <event> <texture> <out.png|out.npy>   a texture after this event, rows from the top; a volume only as .npy
#   tools/renderdoc.sh run <script.py> [arguments]    a script of one's own: `import renderdoc`, arguments in RD_ARGS (JSON)
#
# RenderDoc in the game listens on every interface and has no setting for that, so the client gets a network of its own with nothing but
# loopback in it: no servers, no hot swap (restart instead). A container may refuse that: then it stays in the machine's. `take` asks the client started last.
# Its process in dev_client.sh is RenderDoc's, not java: no `probe` under it.
# INCOMING_RENDERDOC_HOME: where it lives (~/.cache/incoming-renderdoc).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
VERSION=1.47 SHA=200361c2761da1ca77a2acfe0c37e8db5839ba7cb9f204e8394d66dad7e6336a
HOME_DIR="${INCOMING_RENDERDOC_HOME:-$HOME/.cache/incoming-renderdoc}"
RD="$HOME_DIR/renderdoc_$VERSION"

install() {
  [ -x "$RD/bin/qrenderdoc" ] && return
  local tmp; mkdir -p "$HOME_DIR"; tmp=$(mktemp -d "$HOME_DIR/.new-XXXXXX")
  echo "RenderDoc $VERSION → $RD" >&2
  curl -fsSL "https://renderdoc.org/stable/$VERSION/renderdoc_$VERSION.tar.gz" -o "$tmp/r.tar.gz" \
    && echo "$SHA  $tmp/r.tar.gz" | sha256sum -c --quiet >&2 && tar xzf "$tmp/r.tar.gz" -C "$tmp" \
    && mv -T "$tmp/renderdoc_$VERSION" "$RD" || { rm -rf "$tmp"; echo "RenderDoc not installed" >&2; exit 1; }
  rm -rf "$tmp"
}

# the script in RenderDoc's Python, on a display nobody sees; RD_INTO: the process whose network it enters (a nested display does not start in there)
run() {
  install
  local missing; missing=$(ldd "$RD/bin/qrenderdoc" | awk '/not found/ { print $1 }')
  [ -z "$missing" ] || { echo "RenderDoc needs $missing (Debian and Ubuntu: apt-get install libproxy1v5)" >&2; exit 1; }
  local script dir out rc into=; script=$(realpath "$1"); shift
  dir=$(mktemp -d "$HOME_DIR/.run-XXXXXX"); trap "rm -rf '$dir' '$ROOT/mod/run/kwin/'*'-renderdoc-$$'" EXIT
  # its settings: no questions at the first start, nothing sent, no look for updates
  mkdir -p "$dir/qrenderdoc"
  echo '{"rdocConfigData":1,"Analytics_TotalOptOut":true,"CheckUpdate_AllowChecks":false}' > "$dir/qrenderdoc/UI.config"
  [ -z "${RD_INTO:-}" ] || into=$("$0" into "$RD_INTO")
  RD_ARGS=$(python3 -c 'import json, sys; print(json.dumps(sys.argv[1:]))' "$@") RD_SCRIPT=$script RD_OUT="$dir/out" RD_RC="$dir/rc" RD_SHELL=$$
  export RD_ARGS RD_SCRIPT RD_OUT RD_RC RD_SHELL
  : > "$RD_OUT"; tail --pid=$$ -n +1 -f "$RD_OUT" & out=$!
  source "$ROOT/tools/soft_gl.sh"
  vanilla_display "renderdoc-$$" 640 480 "$into env XDG_DATA_HOME='$dir' XDG_CONFIG_HOME='$dir' '$RD/bin/qrenderdoc' --python '$ROOT/tools/renderdoc_run.py'" > "$dir/log" 2>&1 || true
  sleep 0.3; kill $out 2>/dev/null; wait $out 2>/dev/null || true
  rc=$(cat "$dir/rc" 2>/dev/null) || { cat "$dir/log" >&2; echo "RenderDoc ended without an answer" >&2; rc=1; }
  return "$rc"
}

own_net=(unshare --user --map-current-user --keep-caps --net)
has_own_net() { "${own_net[@]}" true 2>/dev/null || { echo "no network of its own here: the client stays in the machine's, the tool's port open there" >&2; return 1; }; }

case "${1:-}" in
  alone) shift; echo $$ > "$HOME_DIR/client.pid"
    has_own_net || exec "$@"
    exec "${own_net[@]}" python3 -c '
import fcntl, os, socket, struct, sys
s = socket.socket()
fcntl.ioctl(s, 0x8914, struct.pack("16sh14x", b"lo", 1))  # SIOCSIFFLAGS, IFF_UP
s.close()
os.execvp(sys.argv[1], sys.argv[1:])' "$@" ;;
  # how to enter the network of a client started by `alone`; nothing when it has none of its own
  into) [ "$(readlink "/proc/$2/ns/net")" = "$(readlink /proc/self/ns/net)" ] || echo "nsenter -t $2 --user --net --preserve-credentials" ;;
  wrap) install; has_own_net || true; mkdir -p "$HOME_DIR/captures"; # -d: it starts a program in its own folder otherwise; the launch script expands $PWD
    echo "'$ROOT/tools/renderdoc.sh' alone $RD/bin/renderdoccmd capture -w -d \"\$PWD\" -c $HOME_DIR/captures/frame" ;;
  take) [ $# = 2 ] || [ $# = 3 ] || { echo "take <out.rdc> [frames]" >&2; exit 2; }
    RD_INTO=$(cat "$HOME_DIR/client.pid" 2>/dev/null) && [ -d "/proc/$RD_INTO" ] || { echo "no client under RenderDoc: export INCOMING_JAVA_WRAP before its start" >&2; exit 1; }
    run "$ROOT/tools/renderdoc_ask.py" take "$(realpath -m "$2")" "${@:3}" ;;
  ask) [ $# -ge 3 ] || { echo "ask <in.rdc> layers|at|save …" >&2; exit 2; }
    file=$(realpath "$2"); what=$3; shift 3
    [ "$what" = save ] && [ $# = 3 ] && set -- "$1" "$2" "$(realpath -m "$3")"
    run "$ROOT/tools/renderdoc_ask.py" "$what" "$file" "$@" ;;
  run) [ $# -ge 2 ] || { echo "run <script.py>" >&2; exit 2; }; shift; run "$@" ;;
  *) sed -n '2,18s/^# \{0,1\}//p' "$0"; exit 2 ;;
esac
