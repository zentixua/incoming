# box.sh up|put|run
G="python3 /home/user/claude-plugins/plugins/rented-gpu/skills/rented-gpu/scripts/gpubox"
W=/tmp/claude-0/s/171588590666/scratchpad/ways
cat > $W/form/move2/setup.sh <<'S'
mkdir -p /root/solve; cd /root/solve
[ -x /root/.local/bin/uv ] || curl -LsSf https://astral.sh/uv/install.sh | sh
/root/.local/bin/uv venv -q --python 3.12 /root/v && /root/.local/bin/uv pip install -q --python /root/v/bin/python warp-lang==1.20.1 numpy scipy pillow imageio-ffmpeg && echo ready
S
up(){ $G up $1 --for "Incoming nuclear cloud: form with carried smoke, card $1" --node $2 --minutes 75 --budget 0.3 --setup $W/form/move2/setup.sh; }
PY=/root/v/bin/python
send(){ for b in "$@"; do for f in look.py measure.py; do $G put $b $W/$f /root/solve/$f >/dev/null; done; $G put $b $W/form/form.py /root/solve/form.py >/dev/null; done; }
# go N OUT "args" : runs j.py on card joined-N, gets OUT-sheet.png
go(){ $G put $1 $W/form/move2/${J:-j.py} /root/solve/$2.py >/dev/null; $G run $1 "cd /root/solve; RES=${RES:-192} ${E:-} timeout 400 $PY $2.py $2 $3 2>&1 | grep -v -E '^ |Warp|Kernel|Module' | tail -${T:-12}" | sed "s/^/$2: /"; $G get $1 /root/solve/$2-sheet.png $W/form/eight/$2.png >/dev/null; }
