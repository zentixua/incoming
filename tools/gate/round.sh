#!/bin/bash
# round.sh <dir for logs> [steps]: the state checked out in /home/user/sim through all checks; one line a step in <dir>/sum
D=$1; shift; S=${*:-build gt wide raid house burst sweep}; mkdir -p $D; cd /home/user/sim; echo "$(git log -1 --format='%h %s')" > $D/sum
export INCOMING_SOFT_HEAP=2g INCOMING_SOFT_UNIT=1 INCOMING_SOFT_RESERVE_MB=1500
G="./gradlew --daemon --console=plain"
say() { echo "$(date +%H:%M) $*" >> $D/sum; }
errs() { # logs of a game run: errors that are the mod's or a crash (no sound device and the missing mods beside are this machine's)
  grep -hE "/ERROR\]|/FATAL\]|Exception|Caused by|at ua\.zentix|crash" "$@" 2>/dev/null | grep -vE "\[mixin/\]|OpenAL|SoundEngine|DedicatedServerProperties|GlDebug" | cut -c1-240 | sort | uniq -c | sort -rn | head -15; }
gt() { grep -hE "required tests|GAME TESTS COMPLETE|failed at|failed!|^BUILD" $1 | sed 's/.*GameTestServer\]: //' | cut -c1-260 | sort -u | tr '\n' ';'; }
for s in $S; do case $s in
 build) (cd mod; $G build --continue > $D/build.log 2>&1); r=$?; say "build $r $(grep -hE '^BUILD|error:|FAILED|tests completed' $D/build.log | sort -u | head -8 | tr '\n' ';')"; [ $r = 0 ] || exit 1;;
 gt) (cd mod; $G runGameTestServer > $D/gt.log 2>&1); say "gt $? $(gt $D/gt.log)";;
 wide) (cd mod; $G runGameTestServer '-PgametestOnly=.*' > $D/wide.log 2>&1); say "wide $? $(gt $D/wide.log)";;
 sweep) (cd mod; $G runScenarioSweep -PscenarioSeeds=1 > $D/sweep.log 2>&1); say "sweep $? $(gt $D/sweep.log)";;
 raid) timeout 1500 tools/mp_scenario.sh > $D/raid.log 2>&1; r=$?; mkdir -p $D/raid; for x in mp-server mp-a mp-b; do cp mod/run/$x/logs/latest.log $D/raid/$x.log; done; say "raid $r strikes $(grep -c 'Strike:' $D/raid/mp-server.log), joined $(grep -c 'mp joined' $D/raid/mp-a.log)+$(grep -c 'mp joined' $D/raid/mp-b.log), done $(grep -c 'SCENARIO mp done' $D/raid/mp-a.log)"; errs $D/raid/*.log >> $D/sum;;
 house) timeout 1800 tools/mp_scenario.sh house > $D/house.log 2>&1; r=$?; mkdir -p $D/house; for x in mp-server mp-house-a mp-house-b; do cp mod/run/$x/logs/latest.log $D/house/$x.log; done; say "house $r $(tail -1 $D/house.log)"; errs $D/house/*.log >> $D/sum;;
 burst) timeout 1200 tools/mp_scenario.sh burst 8 > $D/burst.log 2>&1; r=$?; mkdir -p $D/burst; for x in mp-server mp-burst-a; do cp mod/run/$x/logs/latest.log $D/burst/$x.log; done; say "burst $r $(tail -1 $D/burst.log) | $(grep -h 'SCENARIO mp burst' $D/burst/mp-burst-a.log | sed 's/.*mp burst //' | cut -c1-90 | tr '\n' ';')"; errs $D/burst/*.log >> $D/sum;;
esac; done; say end
