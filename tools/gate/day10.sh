#!/bin/bash
# day10.sh <dir> <label>: raid with 4 GB, all GameTests, the sweep
cd /home/user/sim; mkdir -p $1; uv run tools/server_bench.py run raid100 --label $2 --after 300 > $1/bench.log 2>&1; f=$(find mod/run/bench/$2* -name gc.log); echo "raid100 full $(grep -c 'Pause Full.*ms' $f) max $(grep Pause $f | grep -oE '[0-9]+M->[0-9]+M' | sed 's/.*->//;s/M//' | sort -n | tail -1) $(grep -E '^\*\*raid100' $1/bench.log | grep -oE '(during|after)\*\*|[0-9.]+ ms a tick|worst [0-9]+|longest [0-9]+' | tr '\n' ' ')"
/tmp/g/round.sh $1 wide sweep; cat $1/sum
