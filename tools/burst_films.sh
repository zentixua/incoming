#!/usr/bin/env bash
# Films of the trial of the new law of bursts (lab/Burst): one house, one TNT, the same view; today's way, the new law with its wait, the new law said ahead.
#   tools/burst_films.sh <inside|wall|post> <1|4|8|19> [--fps 60] [--seconds 20] [--time night] [brick] [first|cold] [twice]
# The sandbox must run: tools/sandbox.sh start gpu --exact --size 1920x1080. Seconds are from the lit fuse, which burns four; the wait of the new law is in its film, uncut:
# that of a game's later bursts of the same weight, with `first` the longer one of the first, for which the law also works out the charge on bare ground.
# cold: right after the start of the game, the wait of the very first burst (only the film of `law`, for one burst is the first).
# twice: when all lies still another charge is lit in the same place; give it --seconds 45. Under a shader pack: tools/sandbox.sh start shaders --exact --size 1920x1080.
# Out, in mod/run/sandbox/fx/out, with sound: burst-<place>-<kg>-<today|law|ahead>.mp4, and the three beside each other with the sound of the first: burst-<place>-<kg>.mp4.
set -euo pipefail
cd "$(dirname "$0")/.."
# sandbox.sh finds its tree by $0
[ "$0" = "$PWD/tools/burst_films.sh" ] || exec "$PWD/tools/burst_films.sh" "$@"
place=${1:?place} kg=${2:?kilograms}; shift 2
fps=60 seconds=20 more= time=day
while [ $# -gt 0 ]; do
  case "$1" in
    --fps) fps=$2; shift 2 ;;
    --seconds) seconds=$2; shift 2 ;;
    --time) time=$2; shift 2 ;;
    brick|first|cold|twice) more+=" $1"; shift ;;
    *) echo "unknown: $1" >&2; exit 2 ;;
  esac
done
source "$PWD/tools/sandbox.sh"
set +u
running || { echo "the sandbox is not running: tools/sandbox.sh start gpu --exact --size 1920x1080" >&2; exit 1; }
out=$FX/out name=burst-$place-$kg${more// /-}; [ "$time" = day ] || name+=-$time
fx() { ask_game "$FX" "$1" "${FX_LIMIT:-7200}" "fx "; }
# the second of the take's burst after the lit fuse, from the log
burst() { grep -o 'BURST .*: goes off [0-9.]* s' "$RUN/logs/latest.log" | grep -v ' again' | tail -n 1 | grep -o '[0-9.]* s$' | cut -d' ' -f1; }
for way in today law ahead; do
  take=$name-$way
  for c in clear "time $time" 'overlay off' "film $take $fps 0 $seconds" "burst $place $kg $way$more"; do fx "$c"; done
  seen=$(burst)
  # a film goes slower than the clock, so its sound is a take of its own, of the same burst at the world's pace (as tools/sandbox.sh clip has it)
  lines=$(wc -l < "$RUN/logs/latest.log")
  for c in clear "shots $take-sound none@0 $seconds" "burst $place $kg $way$more heard"; do fx "$c"; done
  heard=$(burst)
  # ticks are the server's only here: while a film is taken it waits for the frames
  tail -n +"$((lines + 1))" "$RUN/logs/latest.log" | grep 'BURST .*have left their places' | sed 's/.*BURST/in real time:/' || echo "in real time: not all had come to rest before the take was over"
  cut_wav "$out/$take-sound/capture.json" "$out/$take/sound.wav"
  # by the bang itself: the answer may have come a tick later by the clock, and a weak machine's world goes a little slower than it; much slower, and all that is heard after it is wrong too
  late=$(python3 - "$out/$take/sound.wav" "$seen" "$heard" <<'PY'
import array, sys, wave
w = wave.open(sys.argv[1]); rate = w.getframerate(); d = array.array("h", w.readframes(w.getnframes())); seen, heard = map(float, sys.argv[2:])
# two ticks till the players are told, 23 m to the eye
way = .1 + 23 / 343
loud = next((i / 2 / rate for i, v in enumerate(d) if abs(v) > 1500), None)
if loud is None or not -.2 < loud - heard - way < 1.2: sys.exit(f"the sound is not at its second: the burst at {heard} s, the first loud sound at {loud}")
print(f"{seen + way - loud:.3f}")
PY
)
  ffmpeg -y -nostdin -loglevel error -i "$out/$take/clip.mp4" -itsoffset "$late" -i "$out/$take/sound.wav" -map 0:v -map 1:a -c:v copy -c:a aac -b:a 192k -t "$seconds" -movflags +faststart "$out/$take.mp4"
  echo "$out/$take.mp4: the burst at $seen s, in its sound at $heard s, moved by $late s"
done
# today | the new law | the new law said ahead; the sound of the first
ffmpeg -y -nostdin -loglevel error -i "$out/$name-today.mp4" -i "$out/$name-law.mp4" -i "$out/$name-ahead.mp4" \
  -filter_complex "[0:v][1:v][2:v]hstack=3,scale=3840:-2[v]" -map "[v]" -map 0:a -c:v libx264 -crf 18 -preset veryfast -pix_fmt yuv420p -c:a copy -movflags +faststart "$out/$name.mp4"
echo "beside each other: $out/$name.mp4"
