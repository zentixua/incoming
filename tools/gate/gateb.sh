#!/bin/bash
# gateb.sh <dir> [mods beside]: the game with two clients that build in a fallen tower's place
D=$1; mkdir -p $D; cd /home/user/sim; git log -1 --format='%h %s' > $D/what; date +%T >> $D/what; [ -n "$2" ] && export INCOMING_BESIDE=$2
rm -rf mod/run/mp-gate-a mod/run/mp-gate-b; for x in a b; do mkdir -p mod/run/mp-gate-$x/config; cp /tmp/g/client-off.toml mod/run/mp-gate-$x/config/incoming-client.toml; done
export INCOMING_MATTER_BRICKS=96 INCOMING_GATE=build
timeout 1200 tools/mp_gate.sh gate > $D/out.log 2>&1; echo "exit $?" >> $D/what
for x in mp-server mp-gate-a mp-gate-b; do mkdir -p $D/$x; cp mod/run/$x/logs/latest.log $D/$x.log; cp mod/run/$x/screenshots/*.png $D/$x/ 2>/dev/null; cp -r mod/run/$x/crash-reports $D/$x/ 2>/dev/null; done; date +%T >> $D/what; cat $D/what
for x in a b; do echo "== $x"; grep -hoE "SCENARIO gate (state|not placed|done).*|Disconnect.*|SCENARIO mp joined.*" $D/mp-gate-$x.log; done
grep -hE "/ERROR\]|/FATAL\]|Exception|^\s+at ua|lost connection|Disconnecting" $D/mp-*.log | grep -v "\[mixin/\]\|GlDebug\|DedicatedServerProp" | cut -c28-240 | sort | uniq -c | sort -rn | head -12
