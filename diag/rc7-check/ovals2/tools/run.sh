#!/bin/bash
# run.sh <worktree> <commands file> <out dir> [shaders]
set -u
W=$1 C=$2 O=$3 M=${4:-}
export JAVA_HOME=~/.var/app/org.prismlauncher.PrismLauncher/data/PrismLauncher/java/java-runtime-delta
export INCOMING_COMMANDS="$(cat $C)"
export INCOMING_SOFT_HEAP=${INCOMING_SOFT_HEAP:-5g} INCOMING_JOB_MEM=${INCOMING_JOB_MEM:-10G}
cd $W
if [ "$M" = shaders ]; then tools/laptop_job.sh --gpu --wait ovals2 -- tools/client_scenario.sh commands shaders > $O.log 2>&1
else tools/client_scenario.sh commands > $O.log 2>&1; fi
rc=$?
rm -rf $O; mkdir -p $O; cp -r mod/run/scenario/screenshots/. $O/ 2>/dev/null; cp mod/run/scenario/logs/latest.log $O/client.log
echo "$O exit $rc, $(ls $O/*.png 2>/dev/null | wc -l) png"
