#!/usr/bin/env bash
# What the matter costs a graphics card: tools/matter_lab/bench.sh <states folder> <out folder> [scene ...]
# Makes the states that are missing (a minute on a GPU), then plays two seconds of the game's frames from each at 2560x1440 and
# measures a step by pass. The lines PLAY and step of <out>/bench.txt are the result. Scenes: near-1 near-4 near-9 inside-4 far-4
# far-15 raid-9 raid-in-9 medium-1 medium-4 (the setting MEDIUM). PLAY=<seconds> STEPS=<n> for longer runs; WIDTH=<pixels>.
# HIGH and MEDIUM: bricks and angle of a cell of the two settings (OurSurroundings.settings); states made with other bricks need another folder.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); states=$(realpath -m "$1"); out=$(realpath -m "$2"); shift 2; mkdir -p "$states" "$out"
[ $# -gt 0 ] || set -- near-1 near-4 near-9 inside-4 far-4 far-15 raid-9 raid-in-9 medium-1 medium-4
if [ -z "${NOBUILD:-}" ]; then (cd "$here/../../mod" && ./gradlew --daemon -q matterLabClasspath devtestClasses strikeLabClasses >&2); fi
export NOBUILD=1; high=${HIGH:-slots=640 few=205 angle=.008}; medium=${MEDIUM:-slots=448 few=102 angle=.011}
one="kg=150 fuel=275"; raid="$one many=300 over=30 radius=250"
play() {  # name, run's state folder, second, end of the run, settings, eye
    local s="$states/$2/strike-$3.state"
    if [ ! -f "$s" ]; then "$here/run.sh" strike "$states/$2" $5 from="$6" end="$4" > "$states/$2.log"; fi
    "$here/run.sh" bench "$out" state="$s" view="$6" $5 play="${PLAY:-2}" width="${WIDTH:-2560}"
    "$here/run.sh" bench "$out" state="$s" view="$6" $5 frames=0 warm=9 steps="${STEPS:-20}"
}
for scene in "$@"; do
    echo "== $scene"
    case $scene in
        near-*) play "$scene" near "${scene#near-}.0" 9 "$high $one" near ;;
        inside-4) play "$scene" inside 4.0 4 "$high $one" inside ;;
        far-*) play "$scene" far "${scene#far-}.0" 15 "$high $one" far ;;
        raid-9) play "$scene" raid 9.0 9 "$high $raid" far ;;
        raid-in-9) play "$scene" raid-in 9.0 9 "$high $raid" inside ;;
        medium-*) play "$scene" medium "${scene#medium-}.0" 4 "$medium $one" near ;;
    esac
done | tee "$out/bench.txt" | grep -v '^bench\|^picture'
