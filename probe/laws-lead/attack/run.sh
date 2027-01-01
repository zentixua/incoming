#!/bin/sh
# ./run.sh <Class> [args]: an attack on Stand / Door / Joined. Once before: ../../laws-solid-c/run.sh Run. BUILT=1 skips compiling.  OPT: more for java.
set -e
A=$(cd "$(dirname "$0")" && pwd); R=$(cd "$A/../../.." && pwd); out=${TMPDIR:-/tmp}/laws-attack; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
cp="$R/probe/laws-solid-c/build/classes:$R/probe/laws-one/house/build:$(cat $R/probe/destruction-law/build/classpath):$R/probe/laws-one/solid/build:${YARD:-/home/user/wt-b/probe/laws-solid-b}/out/vs"
[ -n "$BUILT" ] || { rm -rf $out; mkdir -p $out; javac -nowarn -proc:none -d $out -cp "$cp" $A/*.java $A/../joined/Joined.java; }
m=$1; shift
exec java $OPT -XX:ActiveProcessorCount=1 -XX:+UseSerialGC -Xmx3g -ea:ua.zentix... -cp "$out:$cp" ua.zentix.destruction.law.$m "$@"
