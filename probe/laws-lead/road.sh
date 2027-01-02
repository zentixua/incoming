#!/bin/sh
# ./road.sh "<class path of a road>" <its door> twenty | blast fine rough | mined | shake | turns : the lead's buildings and T2 on a road that was built by its own run.sh. SEED: of the draw.
set -e
L=$(cd "$(dirname "$0")" && pwd); R=$(cd "$L/../.." && pwd)
base="$(cat $R/probe/destruction-law/build/classpath)"; other="$R/probe/laws-one/house/build:$R/probe/laws-one/solid/build"
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
out=${TMPDIR:-/tmp}/laws-lead-$(echo "$2$1" | cksum | cut -d' ' -f1)
if [ -z "$BUILT" ]; then rm -rf $out; mkdir -p $out; javac -nowarn -d $out -cp "$1:$base:$other" $L/twenty/*.java $L/laws/Through.java; fi
road=$1; door=$2; shift 2
exec java $OPT -Ddoor=$door -Xmx6g -cp "$out:$road:$base:$other" ua.zentix.destruction.law.${MAIN:-Mark Through ${SEED:-a2de302}} "$@"
