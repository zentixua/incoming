#!/usr/bin/env bash
# Effects sandbox check without a client (by hand): `shot` sets time before the effect, not after
# (23.10: 0,1 and 0,5 s "night" frames were daytime), separately for each shot (without --time, day);
# a frame take with sound records the sound in its own unslowed take (frames are paced on any renderer), `--at none` only
# that take; CPU client memory ceiling, admission, GL environment
# and socket naming (tools/soft_gl.sh).
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
export INCOMING_GPU_LEASE=$tmp/lease
source "$ROOT/tools/sandbox.sh"
fail=0
ok() { echo "ok: $1"; }
bad() { echo "FAIL: $1"; fail=1; }

# shot commands in sequence, without a client: fx logs them
FX=$tmp/fx
fx() { echo "$1" >> "$tmp/fx.log"; }
swap() { echo swap >> "$tmp/fx.log"; }
eval "$(declare -f cut_wav | sed '1s/^cut_wav/real_cut_wav/')"
cut_wav() { :; }
# (no sound: a frame take with sound runs a second take, checked below)
( shot n1 'blast drone' --time night --wav 0 --no-swap ) >/dev/null 2>&1
( shot n2 'flight missile' --at 0.5 --wav 0 ) >/dev/null 2>&1
want='clear
time night
overlay off
shots n1 0.1,0.5,1,2,4 0
blast drone
swap
clear
time day
overlay off
shots n2 0.5 0
flight missile'
[ "$(cat "$tmp/fx.log")" = "$want" ] && ok "shot: time before effect, default day without --time" || bad "shot command order:
$(cat "$tmp/fx.log")"

# options.txt always holds renderClouds (an edit of a missing line silently did nothing), and a later start keeps edits
client_options "$tmp/options.txt"; sed -i 's/^renderClouds:.*/renderClouds:"false"/' "$tmp/options.txt"; client_options "$tmp/options.txt"
[ "$(grep -c '^renderClouds:' "$tmp/options.txt")" = 1 ] && grep -q '^renderClouds:"false"$' "$tmp/options.txt" \
  && ok "options: renderClouds present, edits kept" || bad "options.txt renderClouds: $(grep renderClouds "$tmp/options.txt")"
printf 'guiScale:2\n' > "$tmp/old-options.txt"; client_options "$tmp/old-options.txt"
grep -q '^renderClouds:"true"$' "$tmp/old-options.txt" && ok "options: an old sandbox gets the line" || bad "old options.txt without renderClouds"

# CPU renderer (tools/soft_gl.sh): frames in a paced take without sound, sound in a second take of the same effect from
# the first frame's second, in a staging directory of its own (an existing shot named like it stays); the WAV is cut
# from that take and its timing goes into the frames' capture.json; a missing sound take fails the shot
cut_wav() { real_cut_wav "$@"; }
python3 - "$tmp/audio.wav" <<'PY'
import sys, wave
with wave.open(sys.argv[1], "wb") as w:
    w.setnchannels(2); w.setsampwidth(2); w.setframerate(48000); w.writeframes(b"\0" * 4 * 48000 * 3)
PY
AUDIO=$tmp/audio.wav
fx() {
  echo "$1" >> "$tmp/fx.log"
  echo "${FX_LIMIT:-} $1" >> "$tmp/limit.log"
  if [[ $1 == "shots "* ]]; then
    local a=($1); mkdir -p "$FX/out/${a[1]}"
    printf '{"name": "%s", "audio": {"file": "%s", "start": 44, "from": 0, "seconds": %s}, "frames": []}\n' "${a[1]}" "$AUDIO" "${a[3]:-0}" > "$FX/out/${a[1]}/capture.json"
  fi
}
: > "$tmp/fx.log"; mkdir -p "$FX/out/n3-wav"; echo soft > "$FX/renderer"; touch "$FX/out/n3-wav/keep.png"
( shot n3 'nuke 15 near' --at -0.5,1 --wav 2 --no-swap ) >/dev/null 2>&1; rc=$?
take=$(sed -n 's/^shots \(_wav-n3-[A-Za-z0-9]*\) none@-0.5 2$/\1/p' "$tmp/fx.log")
[ $rc = 0 ] && grep -qx 'shots n3 -0.5,1 0' "$tmp/fx.log" && [ -n "$take" ] && [ "$(grep -cx 'nuke 15 near' "$tmp/fx.log")" = 2 ] \
  && [ "$(grep -n -x 'clear' "$tmp/fx.log" | tail -1 | cut -d: -f1)" -lt "$(grep -n "shots $take" "$tmp/fx.log" | cut -d: -f1)" ] \
  && ok "CPU shot: frames take without sound, cleared, then a sound take from -0.5 s ($take)" || bad "CPU shot: rc $rc $(tr '\n' ';' < "$tmp/fx.log")"
python3 -c 'import wave,sys; w=wave.open(sys.argv[1]); sys.exit(0 if abs(w.getnframes()/w.getframerate()-2)<0.01 else 1)' "$FX/out/n3/n3.wav" 2>/dev/null \
  && ok "CPU shot: WAV cut from the sound take" || bad "CPU shot: no 2 s WAV"
python3 -c 'import json,sys; a=json.load(open(sys.argv[1]))["audio"]; sys.exit(0 if a["seconds"]==2 and a["take"].startswith("separate") else 1)' "$FX/out/n3/capture.json" 2>/dev/null \
  && ok "CPU shot: sound take timing in the frames' capture.json" || bad "CPU shot capture.json: $(cat "$FX/out/n3/capture.json")"
[ -f "$FX/out/n3-wav/keep.png" ] && [ ! -d "$FX/out/$take" ] && ok "CPU shot: another shot named n3-wav kept, staging removed" || bad "CPU shot staging: $(ls "$FX/out")"
AUDIO=$tmp/missing.wav
( shot n5 'blast drone' --at 0.5 --wav 2 --no-swap ) >/dev/null 2>&1; rc=$?
[ $rc != 0 ] && ok "CPU shot without a readable sound take fails" || bad "CPU shot with a broken sound take returned 0"
AUDIO=$tmp/audio.wav
# a client that recorded no sound (audio.start -1) fails the shot instead of a silent success
python3 -c 'import json,sys; json.dump({"audio": {"file": sys.argv[1], "start": -1, "from": 0, "seconds": 2}}, open(sys.argv[2], "w"))' "$AUDIO" "$tmp/nosound.json"
real_cut_wav "$tmp/nosound.json" "$tmp/nosound.wav" 2>/dev/null && bad "cut_wav without recorded sound returned 0" || ok "cut_wav fails when the client recorded no sound"
# the deadline reads the same last frame as Java ("600," is "600"): 20 wall s per game s on a CPU renderer
: > "$tmp/limit.log"
( shot n6 'blast drone' --at 1,600, --wav 0 --no-swap ) >/dev/null 2>&1
grep -qx '15600 blast drone' "$tmp/limit.log" && ok "CPU shot deadline from the last frame, trailing comma too" || bad "CPU deadline: $(tr '\n' ';' < "$tmp/limit.log")"
# sound only (--at none) on a CPU renderer: no frame take, one sound take (its quiet window is Sandbox.quiet, in the
# client), WAV and capture.json in the shot's directory on a fresh tree (no fx/out yet)
rm -rf "$FX/out"; : > "$tmp/fx.log"
( shot n7 'real missile' --at none --wav 2 --no-swap ) >/dev/null 2>&1; rc=$?
[ $rc = 0 ] && [ "$(grep -c '^shots' "$tmp/fx.log")" = 1 ] && grep -qE '^shots _wav-n7-[A-Za-z0-9]+ none@0 2$' "$tmp/fx.log" \
  && [ "$(grep -cx 'real missile' "$tmp/fx.log")" = 1 ] && ok "CPU sound-only shot: one sound take, no frame take" || bad "CPU sound-only shot: rc $rc $(tr '\n' ';' < "$tmp/fx.log")"
python3 -c 'import json,sys,wave; w=wave.open(sys.argv[1]); a=json.load(open(sys.argv[2])); sys.exit(0 if abs(w.getnframes()/w.getframerate()-2)<0.01 and a["frames"]==[] and a["audio"]["seconds"]==2 else 1)' \
  "$FX/out/n7/n7.wav" "$FX/out/n7/capture.json" 2>/dev/null && ok "CPU sound-only shot: WAV and capture.json" || bad "CPU sound-only shot output: $(ls "$FX/out" "$FX/out/n7" 2>&1 | tr '\n' ' ')"
: > "$tmp/fx.log"; echo gpu > "$FX/renderer"
# GPU frames are paced too (Sandbox.paceFrame): frames and sound in separate takes, as on a CPU renderer
( shot n4 'blast drone' --at 0.5 --wav 2 --no-swap ) >/dev/null 2>&1
grep -qx 'shots n4 0.5 0' "$tmp/fx.log" && [ "$(grep -cE '^shots _wav-n4-[A-Za-z0-9]+ none@0 2$' "$tmp/fx.log")" = 1 ] \
  && ok "GPU shot: frames take without sound, then a sound take" || bad "GPU shot: $(tr '\n' ';' < "$tmp/fx.log")"
# every take name sent to the client is one its `shots` accepts (ua.zentix.sandbox.Words: not starting with a dot), and a first
# frame with a time of day gives the sound take a plain second
: > "$tmp/fx.log"
( shot n9 'blast drone' --at -0.5@12500,1 --wav 2 --no-swap ) >/dev/null 2>&1
bad_names=$(sed -n 's/^shots \([^ ]*\) .*/\1/p' "$tmp/fx.log" | grep -vE '^[A-Za-z0-9_][A-Za-z0-9_.-]*$')
[ -z "$bad_names" ] && grep -qE '^shots _wav-n9-[A-Za-z0-9]+ none@-0.5 2$' "$tmp/fx.log" && ok "sound take: a name and second the client accepts" \
  || bad "sound take names: $(tr '\n' ';' < "$tmp/fx.log")"
# sound only on a GPU: nothing is paced, one take with sound
: > "$tmp/fx.log"
( shot n8 'blast drone' --at none --wav 2 --no-swap ) >/dev/null 2>&1
[ "$(grep -c '^shots' "$tmp/fx.log")" = 1 ] && grep -qx 'shots n8 none 2' "$tmp/fx.log" && ok "GPU sound-only shot: one take" || bad "GPU sound-only shot: $(tr '\n' ';' < "$tmp/fx.log")"

# a clip is a film and a take of sound; the picture is as long as asked though the sound is short, and the clip says so
: > "$tmp/fx.log"; fake=$(declare -f fx | sed '1s/^fx/fake_fx/'); eval "$fake"
FILMED=3
fx() {
  fake_fx "$1"
  if [[ $1 == "film "* ]]; then
    local a=($1); mkdir -p "$FX/out/${a[1]}"; echo '{"name": "x", "audio": {}, "frames": [{"t": 0.0, "age": 0.0}]}' > "$FX/out/${a[1]}/capture.json"
    ffmpeg -y -nostdin -loglevel error -f lavfi -i "testsrc=s=65x48:r=10:d=$FILMED" -c:v libx264 -crf 0 -pix_fmt yuv444p "$FX/out/${a[1]}/clip.mp4"
  fi
}
( clip c1 'launch missile' 3 --fps 10 --time 12300 --no-swap ) > "$tmp/clip.log" 2>&1; rc=$?
[ $rc = 0 ] && grep -qx 'film c1 10 0 2.9000 asis' "$tmp/fx.log" && grep -qx 'time 12300' "$tmp/fx.log" && [ "$(grep -cE '^shots _wav-c1-[A-Za-z0-9]+ none@0 3$' "$tmp/fx.log")" = 1 ] \
  && ok "clip: a film and a take of sound" || bad "clip: rc $rc $(tr '\n' ';' < "$tmp/fx.log") $(cat "$tmp/clip.log")"
FILMED=6
( clip c2 'launch missile' 6 --fps 10 --no-swap ) > "$tmp/clip.log" 2>&1; rc=$?
long=$(ffprobe -v error -select_streams v -show_entries stream=duration -of csv=p=0 "$FX/out/c2/c2.mp4" | cut -d. -f1)
[ $rc != 0 ] && [ "$long" = 6 ] && grep -q 'NOT WHOLE: 3.0 s of sound' "$tmp/clip.log" && ok "clip: a short sound is told and does not cut the picture" || bad "clip with a short sound: rc $rc, $long s, $(cat "$tmp/clip.log")"
FILMED=1
( clip c3 'launch missile' 3 --fps 10 --no-swap ) > "$tmp/clip.log" 2>&1; rc=$?
[ $rc != 0 ] && grep -q 'NOT WHOLE: 10 frames of 30: 1.0 s of the 3 s asked' "$tmp/clip.log" && ok "clip: missing frames are told" || bad "clip with missing frames: rc $rc $(cat "$tmp/clip.log")"
eval "$(declare -f fake_fx | sed '1s/^fake_fx/fx/')"

# review probe: an empty shot name never replaces fx/out, and any valid effect text keeps capture.json valid
out=$(bash "$ROOT/tools/probes/sound-only-output.sh" "$ROOT" 2>&1) && ok "probe sound-only-output" || bad "probe sound-only-output: $out"

source "$ROOT/tools/soft_gl.sh"
long=$(printf 'x%.0s' $(seq 80))
[ "$(tree_id /a/wt-main)" != "$(tree_id /b/wt-main)" ] && [[ $(tree_id /a/wt-main) == wt-main-* ]] && [ ${#long} = 80 ] && [ "$(tree_id "/a/$long" | wc -c)" -le 48 ] && ok "tree id: alike names in different places differ" || bad "tree_id"
[ "$(printf 'MemoryCurrent=1048576000\nMemoryMax=4831838208\n\nMemoryCurrent=5890895872\nMemoryMax=infinity\n\nMemoryMax=3221225472\nMemoryCurrent=[not set]\n' | soft_mem_headroom)" = 6680 ] \
  && ok "promised memory: unused ceilings of CPU clients only, in either property order" || bad "soft_mem_headroom"
[ "$(INCOMING_SOFT_HEAP=3g soft_mem_cap)" = 5120 ] && [ "$(INCOMING_SOFT_HEAP=1536m soft_mem_cap)" = 3584 ] && ok "vanilla client ceiling: heap + 2 GB" || bad "soft_mem_cap"
out=$(INCOMING_SOFT_RESERVE_MB=100000000 soft_mem_ok 2>&1); rc=$?
[ $rc = 75 ] && [[ $out == *"soft client refused"* ]] && ok "CPU client refused when memory is short" || bad "soft_mem_ok: $rc $out"
( soft_gl_env; [ "$__GLX_VENDOR_LIBRARY_NAME" = mesa ] && [ "$LIBGL_ALWAYS_SOFTWARE" = 1 ] && [ -n "$INCOMING_CLIENT_HEAP" ] && [ "$LP_NUM_THREADS" -ge 1 ] ) \
  && ok "CPU client env: Mesa vendor, software GL, fixed heap" || bad "soft_gl_env"
# no KWin, `on-gpu` in the place of xvfb-run (a rented machine): the card draws, by itself, with nothing of the CPU's way; without on-gpu the CPU
mkdir -p "$tmp/nokwin"; for t in bash env nice cat dirname basename nproc mktemp rm; do ln -s "$(command -v $t)" "$tmp/nokwin/$t"; done
printf '#!/bin/bash\necho "libgl=${LIBGL_ALWAYS_SOFTWARE:-} readback=${VGL_READBACK:-} heap=$INCOMING_CLIENT_HEAP nice=$(nice)"\n' > "$tmp/nokwin/xvfb-run"; chmod +x "$tmp/nokwin/xvfb-run"
drawn() { env -u LIBGL_ALWAYS_SOFTWARE -u VGL_READBACK -u INCOMING_SOFT_HEAP -u INCOMING_SOFT_NICE PATH="$tmp/nokwin" INCOMING_RENDERER_FILE="$tmp/renderer" "$@" \
  bash -c 'source "$1/tools/soft_gl.sh"; by_lease && echo leased; vanilla_display v 64 64 true' _ "$ROOT" 2>&1; }
base=$(nice)
out=$(drawn); [[ $out == "renderer: CPU (llvmpipe): no nested KWin"*"libgl=1 readback= heap=3g nice=$((base + 10))" ]] && [ "$(cat "$tmp/renderer")" = soft ] \
  && ok "no KWin, no card: the CPU by itself" || bad "display without KWin: $out"
ln -s xvfb-run "$tmp/nokwin/on-gpu"
out=$(drawn INCOMING_CPU_ONLY=1); [ "$out" = "renderer: GPU (on-gpu)
libgl= readback=none heap=5g nice=$base" ] && [ "$(cat "$tmp/renderer")" = gpu ] && ok "no KWin, on-gpu: the card, no CPU limits" || bad "display on a rented card: $out"
out=$(PATH="$tmp/nokwin" bash "$ROOT/tools/renderdoc.sh" wrap 2>&1); rc=$?
[ $rc = 1 ] && [[ $out == "the card is drawn through VirtualGL here"* ]] && ok "renderdoc: refused in one line on a rented card" || bad "renderdoc wrap on a rented card: $rc $out"
# gpu_lease.sh tells a CPU session by its socket: nested_kwin refuses any other name on the CPU path, before KWin
out=$(INCOMING_SOFT=1 "$ROOT/tools/nested_kwin.sh" wayland-incoming-sandbox 64 64 true 2>&1); rc=$?
[ $rc = 2 ] && [[ $out == *"wayland-incoming-soft-"* ]] && ok "CPU session needs a soft socket name" || bad "nested_kwin soft socket: $rc $out"
# Dev client (tools/dev_client.sh) without a client: a line goes to the inbox and its answer comes back; an "error"
# answer fails; the java a rigLaunch script runs is found even after quoted environment values
(
  source "$ROOT/tools/dev_client.sh"
  DEV=$tmp/dev; mkdir -p "$DEV"
  running() { true; }
  answer() { for _ in $(seq 100); do f=$(ls "$DEV"/inbox/*.cmd 2>/dev/null | head -n 1); [ -n "$f" ] && break; sleep 0.05; done
    printf '%s\n' "$1" > "${f%.cmd}.done"; mv "$f" "$f.seen"; }
  answer "ok" & a=$!
  out=$(hand "cmd time set 6000" 5); rc=$?; wait $a
  [ $rc = 0 ] && [[ $out == "cmd time set 6000 → ok" ]] && [ "$(cat "$DEV"/inbox/*.seen)" = "cmd time set 6000" ] \
    && echo "ok: dev client hand: line in, answer out" || { echo "FAIL: dev client hand: $rc $out"; exit 1; }
  rm -f "$DEV"/inbox/*
  answer "error not in a world" & a=$!
  out=$(hand "cmd tp @s 0 80 0" 5); rc=$?; wait $a
  [ $rc = 1 ] && [[ $out == *"error not in a world"* ]] && echo "ok: dev client hand: an error answer fails" \
    || { echo "FAIL: dev client hand error: $rc $out"; exit 1; }
  printf "#!/usr/bin/env bash\nexec env 'A=x y' '/opt/jbr/bin/java' '@/x/args.txt' '-cp' 'a:b' Main\n" > "$tmp/rig.sh"
  [ "$(rig_java "$tmp/rig.sh")" = /opt/jbr/bin/java ] && echo "ok: dev client java from the rig script" \
    || { echo "FAIL: rig_java: $(rig_java "$tmp/rig.sh")"; exit 1; }
  # where systemd is not init `stop` ends the job by its pid file, the game first, and asks systemd nothing
  no_user_manager() { true; }; systemctl() { echo "systemctl called" >&2; }; unset -f running; running() { job_pid_lead "$DEV/job.pid" >/dev/null; }
  mkdir -p "$tmp/jvm"; printf '#!/bin/bash\ntrap "echo saved > %s; kill \\$s; exit" TERM; sleep 60 & s=$!; wait\n' "$tmp/saved" > "$tmp/jvm/java"; chmod +x "$tmp/jvm/java"
  setsid bash -c 'set -m; "$1" & wait' _ "$tmp/jvm/java" & lead=$!; sleep 0.5; job_pid_write "$DEV/job.pid" $lead
  out=$(stop 2>&1)
  [ "$out" = "dev client stopped" ] && [ -f "$tmp/saved" ] && ! running && echo "ok: dev client stop without systemd: quiet, the game first" || { echo "FAIL: dev client stop: $out"; exit 1; }
) || fail=1
# `check` ends its client: the game first, so that it saves, then its display; without a game the display alone
(
  source "$ROOT/tools/sandbox.sh"
  mkdir -p "$tmp/check"; printf '#!/bin/bash\ntrap "echo saved > %s; kill \\$s; exit" TERM; sleep 60 & s=$!; wait\n' "$tmp/check/saved" > "$tmp/check/java"; chmod +x "$tmp/check/java"
  bash -c '"$1" & wait' _ "$tmp/check/java" & CHECK_PID=$!; sleep 0.5
  ( check_stop ); sleep 0.2
  [ -f "$tmp/check/saved" ] && ! kill -0 $CHECK_PID 2>/dev/null && echo "ok: check stops the game first, then its display" || { echo "FAIL: check_stop with a game"; exit 1; }
  sleep 60 & CHECK_PID=$!
  ( check_stop ); sleep 0.2
  ! kill -0 $CHECK_PID 2>/dev/null && echo "ok: check stops a display without a game" || { echo "FAIL: check_stop without a game"; kill $CHECK_PID; exit 1; }
) || fail=1

# Idle limit: a client whose job ended without `stop` (no command for INCOMING_SANDBOX_IDLE s) stops itself, its JVM
# first (the client JVM is a grandchild of the display wrapper), and says why; a command keeps it alive; 0 never stops
(
  source "$ROOT/tools/sandbox.sh"
  RUN=$tmp/idle-run FX=$tmp/idle-run/fx
  # fake JVM: a script named java (with a direct #!/bin/bash its process name is java); a copy of sleep fails where coreutils is one multicall
  # binary (GitHub runners: "coreutils: unknown program 'java'")
  mkdir -p "$RUN/logs" "$FX" "$tmp/bin"
  printf '#!/bin/bash\ntrap '"'"'kill $s 2>/dev/null; exit 0'"'"' TERM\nsleep "$1" & s=$!\nwait $s\n' > "$tmp/bin/java"; chmod +x "$tmp/bin/java"
  export INCOMING_SANDBOX_VANILLA=1 INCOMING_SANDBOX_POLL=0.2 INCOMING_SANDBOX_IDLE=60
  vanilla_display() { "$tmp/bin/java" 300 & wait; }
  jpid() { pgrep -f "$tmp/bin/java 300" | head -1; }
  ago() { touch -d "@$(( $(date +%s) - $1 ))" "${@:2}"; }
  # the fake JVM itself must run, or every case below passes or fails for nothing
  "$tmp/bin/java" 0 || echo "FAIL: fake JVM does not run: $(ls -l "$tmp/bin/java") $(findmnt -no OPTIONS -T "$tmp" 2>&1) $(command -v sleep)"
  # idle since the world became ready two hours ago: stops within a poll
  ago 7200 "$FX/ready"; rm -f "$FX/active" "$FX/stopped"
  run_client 1280 720 & r=$!
  for _ in $(seq 100); do kill -0 $r 2>/dev/null || break; sleep 0.1; done
  kill -0 $r 2>/dev/null && { kill $(jpid) $r; echo "FAIL: idle sandbox still running after 10 s"; }
  wait $r; rc=$?
  [ $rc = 0 ] && [ -z "$(jpid)" ] && grep -q 'no command for 120 min (INCOMING_SANDBOX_IDLE=60 s): sandbox stopped' "$FX/stopped" \
    && echo "ok: idle sandbox stops itself, JVM included, and says why" || echo "FAIL: idle stop: rc $rc java $(jpid) $(cat "$FX/stopped" 2>&1)"
  # a recent command keeps it; the command aging past the limit stops it
  rm -f "$FX/stopped"; touch "$FX/active"
  run_client 1280 720 & r=$!
  sleep 1.5
  if [ -n "$(jpid)" ] && kill -0 $r 2>/dev/null; then echo "ok: a recent command keeps the sandbox"
  else echo "FAIL: stopped despite a recent command: java '$(jpid)', run_client $(kill -0 $r 2>/dev/null && echo alive || echo gone), idle $(idle_seconds), stopped '$(cat "$FX/stopped" 2>/dev/null)', client.out '$(cat "$RUN/logs/client.out" 2>/dev/null)', $(ps -eo pid,ppid,stat,args | grep -F "$tmp" | grep -v grep)"; fi
  ago 120 "$FX/active"
  for _ in $(seq 50); do kill -0 $r 2>/dev/null || break; sleep 0.1; done
  kill -0 $r 2>/dev/null && { echo "FAIL: not stopped after its last command aged"; kill $(jpid) $r; } || echo "ok: stops once the last command ages past the limit"
  # 0: never stops
  rm -f "$FX/stopped"; INCOMING_SANDBOX_IDLE=0 run_client 1280 720 & r=$!
  sleep 1
  kill -0 $r 2>/dev/null && [ ! -f "$FX/stopped" ] && echo "ok: INCOMING_SANDBOX_IDLE=0 never stops" || echo "FAIL: IDLE=0 stopped"
  kill $(jpid) 2>/dev/null; wait $r 2>/dev/null
  # every command marks activity; a command finding the client gone tells why it stopped
  running() { true; }
  ago 7200 "$FX/active"
  ( for _ in $(seq 50); do for c in "$FX"/inbox/*.cmd; do [ -f "$c" ] && { echo ok > "${c%.cmd}.done"; rm -f "$c"; exit; }; done; sleep 0.1; done ) &
  fx 'blast drone' >/dev/null
  [ "$(idle_seconds)" -le 2 ] && echo "ok: a command marks the sandbox active" || echo "FAIL: fx did not mark activity: $(idle_seconds)"
  # a long command (a nuke shot runs for minutes) keeps marking while it waits: answered after 13 s, fx/active is
  # younger than the wait
  ( sleep 13; for c in "$FX"/inbox/*.cmd; do echo ok > "${c%.cmd}.done"; rm -f "$c"; done ) &
  fx 'nuke 15' >/dev/null &
  sleep 0.5; ago 7200 "$FX/active"; wait
  [ "$(idle_seconds)" -le 6 ] && echo "ok: a running command keeps marking the sandbox active" || echo "FAIL: long command not marked: $(idle_seconds)"
  running() { false; }
  echo "12:00:00 no command for 30 min (INCOMING_SANDBOX_IDLE=1800 s): sandbox stopped" > "$FX/stopped"
  out=$(fx 'blast drone' 2>&1)
  [[ $out == *"sandbox is not running"*"no command for 30 min"* ]] && echo "ok: a command after the idle stop says why" || echo "FAIL: not-running message: $out"
) > "$tmp/idle.log" 2>&1
cat "$tmp/idle.log"
grep -q '^FAIL' "$tmp/idle.log" && fail=1
[ "$(grep -c '^ok:' "$tmp/idle.log")" = 7 ] || { echo "FAIL: idle checks incomplete"; fail=1; }
# A host where systemd is not init (a cloud container): laptop_job runs the command as a plain child with its exit code
# and stops it on TERM; the sandbox and dev client find their job by its leader's pid and start time, a dead or reused pid
# is no job, and `stop` ends the whole session (soft_gl.sh job_pid_*)
(
  source "$ROOT/tools/soft_gl.sh"
  no_user_manager() { true; }
  export -f no_user_manager 2>/dev/null
  # laptop_job reads soft_gl.sh itself: run it where /run/systemd/system is absent, or skip that part
  if [ ! -d /run/systemd/system ]; then
    out=$("$ROOT/tools/laptop_job.sh" --soft nosd -- bash -c 'echo ran; exit 3' 2>&1); code=$?
    [ $code = 3 ] && [[ $out == *ran* ]] && echo "ok: laptop_job without systemd runs the job, exit kept" \
      || echo "FAIL: laptop_job without systemd: code $code, $out"
    "$ROOT/tools/laptop_job.sh" --soft nosd2 -- bash -c 'sleep 300 & sleep 300; wait' > /dev/null 2>&1 & lj=$!
    sleep 0.5; kill -TERM $lj; wait $lj; code=$?
    sleep 0.3
    pgrep -f 'sleep 300' -P "$(pgrep -d, -f 'bash -c sleep 300' || echo 1)" >/dev/null 2>&1 && echo "FAIL: TERM left the job" \
      || { [ $code = 143 ] && echo "ok: TERM on laptop_job stops its job" || echo "FAIL: TERM exit $code"; }
  else
    echo "ok: laptop_job without systemd runs the job, exit kept (systemd is init here: not run)"
    echo "ok: TERM on laptop_job stops its job (systemd is init here: not run)"
  fi
  pf=$tmp/job.pid
  setsid bash -c 'sleep 300 & wait' & lead=$!
  until [ "$(ps -o pgid= -p $lead 2>/dev/null | tr -d ' ')" = "$lead" ]; do sleep 0.05; done
  job_pid_write "$pf" $lead
  [ "$(job_pid_lead "$pf")" = "$lead" ] && echo "ok: a live job is found by its pid file" || echo "FAIL: live job not found"
  read -r p st < "$pf"; echo "$p 1" > "$pf.reused"
  job_pid_lead "$pf.reused" >/dev/null && echo "FAIL: a reused pid counted as the job" || echo "ok: a reused pid is no job"
  echo "999999 1" > "$pf.dead"
  job_pid_lead "$pf.dead" >/dev/null && echo "FAIL: a dead pid counted as the job" || echo "ok: a dead pid is no job"
  # a job that ended and whose parent does not reap it (a container's process 1) is no job
  python3 -c 'import subprocess, sys, time; p = subprocess.Popen(["sleep", "0.3"], start_new_session=True); print(p.pid, flush=True); time.sleep(8)' > "$pf.z" & z=$!
  sleep 0.2; job_pid_write "$pf.zombie" "$(cat "$pf.z")"; job_pid_lead "$pf.zombie" >/dev/null && was=1 || was=
  sleep 0.6; [ -n "$was" ] && [ "$(ps -o stat= -p "$(cat "$pf.z")" | cut -c1)" = Z ] && ! job_pid_lead "$pf.zombie" >/dev/null \
    && echo "ok: a zombie is no job" || echo "FAIL: a zombie counted as the job"
  kill $z
  job_pid_stop "$pf"
  job_procs "$lead" >/dev/null && { echo "FAIL: stop left the job's session"; pkill -KILL -s "$lead"; } || echo "ok: stop ends the job's session"
  [ -e "$pf" ] && echo "FAIL: pid file left after stop" || echo "ok: stop removes the pid file"
) > "$tmp/nosd.log" 2>&1
cat "$tmp/nosd.log"
grep -q '^FAIL' "$tmp/nosd.log" && fail=1
[ "$(grep -c '^ok:' "$tmp/nosd.log")" = 8 ] || { echo "FAIL: no-systemd checks incomplete"; fail=1; }
exit $fail
