#!/bin/bash
# Makes show/game/ (seed 1). Needs a card, uv, and a venv at /root/v with warp-lang, cupy-cuda13x[ctk], scipy, pillow. Files of this folder in the current one.
set -e; P=/root/v/bin/python; s=${1:-1}
G="--dust .22 --small 1 --seed $s --n 160 --nz 192 --hn 192 --cells 12,18,24,32,40 --rec 0"
# 1. seconds 0 to 3: the blast itself, 12 m cells
uv run -q early.py --out src/g$s --cell 12 --till 3 --film 0 --cfl 0.45 --nz 144 --small 0.9 --seed $s --show 1
# 2. those seconds as recorded keys, and the frames of 1 to 3 s (a-0001 to a-0025)
mkdir -p src/Q$s; $P joint.py src/g$s src/Q$s; $P show2.py src/Q$s src/P$s --part a --w0 2 --w1 5
# 3. the recording: the full solve in still air, 3 to 150 s; the key at 3.0 s comes from step 2. recording-1/ is its motion in 8 bits for seed 1
$P finec.py src/g$s/air-003.00.npz src/R$s --dust .22 --seed $s; cp src/Q$s/r003.00.npz src/R$s/
# 4. what the game would do: recorded motion carried by a live wind, live smoke with small eddies (a-0026 on, b-*)
$P small2.py src/g$s/air-003.00.npz src/G$s $G --wind 2 --w5 5 --puppet src/R$s --show clip
# wind case: the same with  --wind 5 --w5 20 --show still ; cost: the same without --show, nothing else on the card
