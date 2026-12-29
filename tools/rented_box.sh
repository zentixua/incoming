#!/usr/bin/env bash
# The sandbox on a rented machine with a card (skill rented-gpu): prepares the machine, changes builds, films. Runs on that machine.
#   gpubox up NAME --for "WHAT" --apt "openjdk-21-jdk-headless python3-numpy" --setup tools/rented_box.sh     a ready `main`
#   gpubox log NAME setup --follow                                                               until it is ready
#   gpubox run NAME 'box go <commit> [sodium|shaders|…]'       another build (words of `tools/sandbox.sh start`)
#   gpubox run NAME "box film <name> <fps> <from s> <to s> 'cam …' 'time day' … '<effect>'"      /root/out/<name>.mp4 and .log
#   gpubox run NAME "cd /root/incoming && tools/sandbox.sh fx …"                                 anything else of skill sandbox
# INCOMING_MATTER=exact before `box go`: the film waits for the smoke, as in a comparison of looks. `film`, never `clip`: a clip's smoke
# runs ahead of its frames here. Compare builds, their FPS too (`tools/dev_client.sh probe`), on one machine.
# Photon turned the whole picture green on a node with driver 595.84 (RTX 4060 Ti), 580.178 and 615.71 (RTX 5070) draw it right: look at
# the first frame. That driver spoils blocks of zeros in textures (`NoZeros`); 595.112.07 does not. The sandbox runs the nuclear wave at real speed; players' 0.6 is `fx 'moment world'`, once after each `box go`.
set -u
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
# the card draws through on-gpu, which takes the place of xvfb-run: the sandbox's way for a machine without a screen
export INCOMING_CPU_ONLY=1 INCOMING_SOFT_HEAP=${INCOMING_SOFT_HEAP:-5g} INCOMING_SOFT_NICE=0 INCOMING_SANDBOX_START=900
# Minecraft as it comes, not decompiled: a minute less at the first build
export ORG_GRADLE_PROJECT_noRecompile=1
R=/root/incoming/mod/run/sandbox OUT=/root/out

# Minecraft's sounds and languages (790 MB) beside everything else, where the build looks for them
assets() {
  python3 - <<'P'
import concurrent.futures, hashlib, json, pathlib, urllib.request
to = pathlib.Path("/root/.gradle/caches/neoformruntime/assets")
def load(url, tries=4):
    for i in range(tries):
        try: return urllib.request.urlopen(url, timeout=30).read()
        except OSError:
            if i == tries - 1: raise
versions = json.loads(load("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"))["versions"]
index = json.loads(load(next(v["url"] for v in versions if v["id"] == "1.21.1")))["assetIndex"]
data = load(index["url"]); (to / "indexes").mkdir(parents=True, exist_ok=True); (to / "indexes" / f"{index['id']}.json").write_bytes(data)
def one(h):
    f = to / "objects" / h[:2] / h
    if f.exists(): return
    body = load(f"https://resources.download.minecraft.net/{h[:2]}/{h}")
    if hashlib.sha1(body).hexdigest() != h: return  # the build loads it itself
    f.parent.mkdir(parents=True, exist_ok=True); p = f.with_name(h + ".part"); p.write_bytes(body); p.rename(f)
with concurrent.futures.ThreadPoolExecutor(48) as pool: list(pool.map(one, {o["hash"] for o in json.loads(data)["objects"].values()}))
print("assets are in")
P
}

options() { # the game as fast as the card goes, the sky without the game's clouds
  local o; for o in maxFps:260 enableVsync:false 'renderClouds:"false"'; do sed -i "/^${o%%:*}:/d" "$R/options.txt"; echo "$o" >> "$R/options.txt"; done
}

go() {
  local commit=$1 since=$SECONDS; shift
  cd /root/incoming || exit 1
  tools/sandbox.sh stop > /dev/null 2>&1
  { git fetch -q --depth 1 origin "$commit" && git checkout -q -f FETCH_HEAD; } || { echo "no commit $commit (its full hash or a branch)" >&2; exit 1; }
  rm -rf "$R/saves" "$R/config" # each build in a new world with its own settings: one stopped amid a burst spoils the next takes
  mkdir -p "$R"; eval "$(sed -n '/^client_options() {/,/^}/p' tools/sandbox.sh)"; client_options "$R/options.txt"
  options
  tools/sandbox.sh start "$@" --size "${SIZE:-1920x1080}" > /root/start.log 2>&1 || { tail -n 30 /root/start.log; exit 1; }
  grep -o 'OpenGL Renderer: .*' "$R/logs/latest.log" | head -1
  echo "$(git log -1 --format=%h) ${*:-vanilla} is ready in $((SECONDS - since)) s"
}

film() {
  local name=$1 fps=$2 from=$3 to=$4 since=$SECONDS; shift 4
  cd /root/incoming && mkdir -p "$OUT" || exit 1
  tools/sandbox.sh fx clear "${@:1:$#-1}" "film $name $fps $from $to" "${@: -1}" > /root/film.log 2>&1 || { tail -n 5 /root/film.log; exit 1; }
  local raw=$R/fx/out/$name/clip.mp4
  [ -s "$raw" ] || { tail -n 5 /root/film.log; exit 1; }
  ffmpeg -y -nostdin -loglevel error -i "$raw" -c:v libx264 -crf 17 -preset fast -pix_fmt yuv420p -movflags +faststart "$OUT/$name.mp4" && rm "$raw" || exit 1
  cp "$R/logs/latest.log" "$OUT/$name.log"
  echo "$OUT/$name.mp4 in $((SECONDS - since)) s"
}

case "${1:-setup}" in
  setup)
    install -m 755 "$0" /usr/local/bin/box
    assets & loading=$!
    git clone -q --filter=blob:none --no-checkout https://github.com/zentixua/incoming /root/incoming || exit 1
    packages-ready || exit 1
    wait $loading
    go main ;;
  go) shift; go "$@" ;;
  film) shift; film "$@" ;;
  *) sed -n '2,12s/^# \{0,1\}//p' "$0"; exit 2 ;;
esac
