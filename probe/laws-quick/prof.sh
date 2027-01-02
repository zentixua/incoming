#!/bin/sh
# ./prof.sh <kg or 0>: where twenty houses spend their time, by method alone and by what of ours called it.
OPT="$OPT -XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints -XX:StartFlightRecording=filename=/tmp/h.jfr,settings=profile" BUILT=1 ./run.sh Houses 20 3 $1 new 2 10 | tail -1
jfr print --events jdk.ExecutionSample --stack-depth 20 /tmp/h.jfr 2>/dev/null | python3 -c '
import sys,re,collections
a=collections.Counter();b=collections.Counter();n=0
for s in sys.stdin.read().split("jdk.ExecutionSample")[1:]:
    f=[re.sub(r"\(.*","",x).strip().split(".law.")[-1] for x in s.split("stackTrace = [")[1].split("]")[0].split("\n") if "line:" in x]
    if not f: continue
    n+=1; a[f[0]]+=1
    for x in set(f): b[x]+=1
print(n,"samples"); print("alone: "+", ".join(f"{k} {100*v/n:.1f}" for k,v in a.most_common(26))); print("with callees: "+", ".join(f"{k} {100*v/n:.1f}" for k,v in b.most_common(40)))'
