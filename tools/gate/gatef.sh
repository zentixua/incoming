#!/bin/bash
# gatef.sh <tree> <dir> [world to open]: the far scenario in that tree
T=$1; D=$2; mkdir -p $D; cd $T; git log -1 --format='%h %s' > $D/what; date +%T >> $D/what; [ -n "$3" ] && export INCOMING_GATE_WORLD=$3
cp /tmp/g/GateFar.java mod/src/devtest/java/ua/zentix/incoming/scenario/GateScenario.java
grep -q INCOMING_GATE_WORLD tools/mp_gate.sh || sed -i 's#^rm -rf "$SERVER/world" "$SERVER/logs"#&\n[ -z "${INCOMING_GATE_WORLD:-}" ] || { mkdir -p "$SERVER"; cp -r "$INCOMING_GATE_WORLD" "$SERVER/world"; }#' tools/mp_gate.sh
rm -rf mod/run/mp-gate-a mod/run/mp-gate-b; for x in a b; do mkdir -p mod/run/mp-gate-$x/config; cp /tmp/g/client-off.toml mod/run/mp-gate-$x/config/incoming-client.toml; done
export INCOMING_MATTER_BRICKS=96 INCOMING_GATE=far
timeout 1500 tools/mp_gate.sh gate > $D/out.log 2>&1; echo "exit $?" >> $D/what
for x in mp-server mp-gate-a mp-gate-b; do mkdir -p $D/$x; cp mod/run/$x/logs/latest.log $D/$x.log; cp mod/run/$x/screenshots/*.png $D/$x/ 2>/dev/null; cp -r mod/run/$x/crash-reports $D/$x/ 2>/dev/null; done; date +%T >> $D/what; rm -rf $D/world; cp -r mod/run/mp-server/world $D/world; cat $D/what
for x in a b; do echo "== $x"; grep -hoE "SCENARIO gate (state|far|dead|done).*|SCENARIO mp joined.*" $D/mp-gate-$x.log; done
grep -hoE "Nuclear detonation #.*" $D/mp-server.log | cut -c1-160
grep -hE "/ERROR\]|/FATAL\]|Exception|^\s+at ua|lost connection: [^D]|Can.t keep up" $D/mp-*.log | grep -v "\[mixin/\]\|GlDebug\|DedicatedServerProp" | cut -c28-240 | sort | uniq -c | sort -rn | head -12
