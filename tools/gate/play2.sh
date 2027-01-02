#!/bin/bash
# play.sh <dir> <label>: what would spoil a game first. Build, the two-client game, house, frames of a fall, a drone, 15 kt, default GameTests, raid with 4 GB, all GameTests
cd /home/user/sim; git log -1 --format=%h; mkdir -p $1 $1w
/tmp/g/round.sh $1 build; cat $1/sum; grep -q 'build 0' $1/sum || exit 1
/tmp/g/gate.sh $1/gate; cat $1/gate/what; cp $1/sum $1/sum.b; /tmp/g/round.sh $1/h house; cat $1/h/sum
export INCOMING_MATTER_BRICKS=96 INCOMING_SOFT_HEAP=2g INCOMING_SOFT_UNIT=1 INCOMING_SOFT_RESERVE_MB=1500 INCOMING_SANDBOX_START=600
tools/sandbox.sh start --size 640x360 > $1w/start.log 2>&1 || tail -3 $1w/start.log
sh() { timeout $1 tools/sandbox.sh shot "${@:3}" --wav 0 --no-swap > $2w/$3.log 2>&1; echo "$3 exit $?"; cp mod/run/sandbox/fx/out/$3/*.png $2w/; }
sh 600 $1 s0fall 'lab house' --at 1,2,3,5
sh 900 $1 s3nuke 'nuke 15 ground' --at 2,8,25 --cam '3400 5 0 8'
echo "FIRST HALF DONE $(date +%T)"
sh 500 $1 s1drone 'blast drone' --at 1,3,4.5,6 --cam '60 5 0 5'
grep -hE "/ERROR\]|at ua\.zentix" mod/run/sandbox/logs/latest.log | cut -c28-200 | sort | uniq -c | head -5; tools/sandbox.sh stop | tail -1
echo "STILLS DONE $(date +%T)"; /tmp/g/round.sh $1/t gt; cat $1/t/sum; [ -n "$SHORT" ] || /tmp/g/day10.sh $1r $2
