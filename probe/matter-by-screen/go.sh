#!/bin/bash
# go.sh <tree> <out> args...
t=$1; o=$2; shift 2; mkdir -p $o; cd /home/user/lab
NOBUILD=1 INCOMING_MATTER_BRICKS=448 $t/tools/matter_lab/run.sh "$@" > $o.log 2>&1; echo "exit $?" >> $o.log
