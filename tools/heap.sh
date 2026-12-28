#!/usr/bin/env bash
# What holds the memory of a Java process: Eclipse Memory Analyzer (EPL-2.0) without its window, on heap dumps.
#   tools/heap.sh dump <pid> <file.hprof>             the live objects of a running game; it stands still for seconds. Of the same user only
#   tools/heap.sh ask <file.hprof>                    who holds most
#   tools/heap.sh grew <before.hprof> <after.hprof>   who holds what came in between; both of one kind of moment, all work settled
# The report is a folder beside the dump. A dump is as large as the heap; it, its report and its indexes hold all the game knows, logins and environment too: never into
# a repository, a log or a shared folder, all deleted after the answer. What is printed here has the holders, without the text of strings.
# INCOMING_MAT_HOME: where it lives (~/.cache/incoming-mat). INCOMING_MAT_HEAP: its own memory (4g).
set -euo pipefail
umask 077
VERSION=1.16.1 BUILD=1.16.1.20250109 SHA=7c7bc3457e08bdcd187fdafb28573b00e8e9f56b46a872fb63dbbaf7f508f01e
HOME_DIR="${INCOMING_MAT_HOME:-$HOME/.cache/incoming-mat}"; MAT="$HOME_DIR/mat-$BUILD"

install() {
  [ -x "$MAT/MemoryAnalyzer" ] && return
  local tmp; mkdir -p "$HOME_DIR"; tmp=$(mktemp -d "$HOME_DIR/.new-XXXXXX"); echo "Memory Analyzer $VERSION → $MAT" >&2
  curl -fsSL "https://www.eclipse.org/downloads/download.php?r=1&file=/mat/$VERSION/rcp/MemoryAnalyzer-$BUILD-linux.gtk.x86_64.zip" -o "$tmp/m.zip" \
    && echo "$SHA  $tmp/m.zip" | sha256sum -c --quiet >&2 && unzip -q "$tmp/m.zip" -d "$tmp" \
    && mv -T "$tmp/mat" "$MAT" || { rm -rf "$tmp"; echo "Memory Analyzer not installed" >&2; exit 1; }
  rm -rf "$tmp"
}

# its settings and indexes go to a folder of its own, the indexes beside the dump
mat() {
  local data log code=0; data=$(mktemp -d "$HOME_DIR/.run-XXXXXX"); log="$data/log"
  "$MAT/MemoryAnalyzer" -consolelog -nosplash -data "$data/w" -application org.eclipse.mat.api.parse "$@" -vmargs --add-exports=java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED "-Xmx${INCOMING_MAT_HEAP:-4g}" > "$log" 2>&1 || code=$?
  [ $code = 0 ] || { tail -n 20 "$log" >&2; }
  rm -rf "$data"; return $code
}

# strings and raw bytes keep their size and lose their text
report() { [ -d "$1/pages" ] || { echo "no report at $1" >&2; exit 1; }; cat "$1"/pages/{Compared_Dominator,Description,Shortest_Paths,Accumulated_Objects}*.txt 2>/dev/null | perl -pe 's/((?:java\.lang\.String(?:Builder|Buffer)?|java\.net\.UR[LI]|(?:byte|char)\[\]))( @ 0x\w+)? .*?((?:\|[ +\-0-9.,%]*)+)$/$1$2 $3/' | sed -E 's:<.?ul>::g; s/ {3,}/  /g; s/-{9,}/---/' | cut -c1-200 | head -n 120 || true; echo "all of it: $1"; }

dump() { local f; f=$(realpath -e "$1"); [[ $f == *.hprof ]] || { echo "$1 is not a .hprof" >&2; exit 2; }; echo "$f"; }

case "${1:-}" in
  dump) [ $# = 3 ] || { sed -n 2,5p "$0"; exit 2; }; out=$(realpath -m "$3"); [[ $out == *.hprof ]] || { echo "a dump is named .hprof" >&2; exit 2; }
    [ ! -e "$out" ] || { echo "$out is there already" >&2; exit 1; }; jcmd "$2" GC.heap_dump "$out"; [ -s "$out" ] ;;
  ask) [ $# = 2 ] || { sed -n 2,5p "$0"; exit 2; }; d=$(dump "$2"); install; mat "$d" -format=txt -unzip org.eclipse.mat.api:suspects; report "${d%.hprof}_Leak_Suspects" ;;
  grew) [ $# = 3 ] || { sed -n 2,5p "$0"; exit 2; }; a=$(dump "$2"); b=$(dump "$3"); install; mat "$a"; mat "$b" -format=txt -unzip "-baseline=$a" org.eclipse.mat.api:suspects2; report "${b%.hprof}_Leak_Suspects_Delta" ;;
  *) sed -n 2,5p "$0"; exit 2 ;;
esac
