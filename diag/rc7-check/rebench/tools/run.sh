#!/bin/bash
# run.sh <worktree> <out dir> [shaders]
set -u
W=$1 O=$2 M=${3:-}
export JAVA_HOME=~/.var/app/org.prismlauncher.PrismLauncher/data/PrismLauncher/java/java-runtime-delta
export INCOMING_COMMANDS="$(cat /home/artem/Incoming-3.15.0/check-rc7/rebench/ab/icbm.txt)"
export INCOMING_SOFT_HEAP=${INCOMING_SOFT_HEAP:-5g} INCOMING_JOB_MEM=${INCOMING_JOB_MEM:-10G}
cd $W
if [ "$M" = shaders ]; then tools/laptop_job.sh --gpu --wait ovals-ab -- tools/client_scenario.sh commands shaders > $O.log 2>&1
else tools/client_scenario.sh commands > $O.log 2>&1; fi
rc=$?
rm -rf $O; mkdir -p $O; cp -r mod/run/scenario/screenshots/. $O/ 2>/dev/null; cp mod/run/scenario/logs/latest.log $O/client.log
echo "$O exit $rc, $(ls $O/*.png 2>/dev/null | wc -l) png"
