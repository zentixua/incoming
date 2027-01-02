#!/bin/bash
# gate.sh <dir>: the game with two clients on the state checked out
D=$1; mkdir -p $D; cd /home/user/sim; git log -1 --format='%h %s' > $D/what; date +%T >> $D/what
rm -rf mod/run/mp-gate-a mod/run/mp-gate-b
for x in a b; do mkdir -p mod/run/mp-gate-$x/config; [ -n "$SMOKE" ] || cp /tmp/g/client-off.toml mod/run/mp-gate-$x/config/incoming-client.toml; done
export INCOMING_MATTER_BRICKS=96
timeout 1500 tools/mp_gate.sh gate > $D/out.log 2>&1; echo "exit $?" >> $D/what
for x in mp-server mp-gate-a mp-gate-b; do mkdir -p $D/$x; cp mod/run/$x/logs/latest.log $D/$x.log; cp mod/run/$x/screenshots/*.png $D/$x/ 2>/dev/null; cp -r mod/run/$x/crash-reports $D/$x/ 2>/dev/null; done; date +%T >> $D/what
