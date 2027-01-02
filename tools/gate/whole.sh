#!/bin/bash
# whole.sh <n>: the whole client round on /home/user/sim, then the server half
N=/tmp/g/$1; export SHORT=1; /tmp/g/play2.sh $N $1; grep -q 'build 0' $N/sum.b || exit 1
echo "######## far $(date +%T)"; /tmp/g/gatef.sh /home/user/sim $N/far
echo "######## a world of before the data"; /tmp/g/gatef.sh /home/user/sim $N/faropen /tmp/g/m40/farold/world
echo "######## a world of 0c9aa99a"; /tmp/g/gatef.sh /home/user/sim $N/faropen2 /tmp/g/m40/far2/world
echo "######## build $(date +%T)"; /tmp/g/gateb.sh $N/b
echo "######## line $(date +%T)"; cd /home/user/sim; for k in "" "--flight"; do timeout 2400 uv run tools/line.py "15/near,die@6" "15/near,out@6-26" --far-picture $k --label $1${k#--} > $N/line$k.log 2>&1; echo "$k exit $?"; grep -v '^Picked' $N/line$k.log | tail -40 | cut -c1-600; done
echo "######## fire $(date +%T)"; export INCOMING_MATTER_BRICKS=96 INCOMING_SOFT_HEAP=2g INCOMING_SOFT_UNIT=1 INCOMING_SOFT_RESERVE_MB=1500 INCOMING_SANDBOX_START=600
mkdir -p $N/fire; tools/sandbox.sh start --size 640x360 > $N/fire/start.log 2>&1
sh() { timeout $1 tools/sandbox.sh shot "${@:3}" --wav 0 --no-swap > $N/fire/$2.log 2>&1; echo "$2 exit $?"; for f in mod/run/sandbox/fx/out/$2/*.png; do cp $f $N/fire/; done; }
sh 900 f1house f1house 'lab house' --at 8,15,30
sh 900 f2tower f2tower 'lab tower-fire' --at 5,15,30
grep -hE "RUNAWAY|/ERROR\]|at ua\.zentix" mod/run/sandbox/logs/latest.log | cut -c28-220 | sort | uniq -c | head; tools/sandbox.sh stop | tail -1
echo "CLIENT ROUND DONE $(date +%T)"
