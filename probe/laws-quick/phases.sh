#!/bin/sh
# ./phases.sh <kg>: twenty houses by their phases and by method within each, per cent of the samples.
BUILT=1 OPT="$OPT -XX:+UnlockDiagnosticVMOptions -XX:+DebugNonSafepoints -XX:StartFlightRecording=filename=/tmp/h.jfr,settings=/tmp/fast.jfc" ./run.sh Houses 20 3 $1 new 2 40 | tail -c 110
jfr print --events jdk.ExecutionSample --stack-depth 40 /tmp/h.jfr 2>/dev/null > /tmp/h.txt; python3 - <<'P'
import re,collections
own=collections.defaultdict(collections.Counter);n=0
for s in open('/tmp/h.txt').read().split("jdk.ExecutionSample")[1:]:
    f=[re.sub(r"\(.*","",x).strip().split(".law.")[-1] for x in s.split("stackTrace = [")[1].split("]")[0].split("\n") if "line:" in x]
    if not f: continue
    n+=1
    ph='answer' if 'Blown.answer' in f else 'bare' if any('Bare.<init>' in x for x in f) else 'rooms' if any(x.startswith('Rooms') for x in f) else 'air' if 'Air.on' in f else 'on' if 'Blown.on' in f else 'stand' if 'Blown.stand' in f else 'begin' if any(x.startswith('Blown') or x.startswith('Houses') for x in f) else 'other'
    own[ph][f[0]]+=1
for p,c in sorted(own.items(),key=lambda x:-sum(x[1].values())): print(p,round(100*sum(c.values())/n,1),'|',', '.join(f"{k} {100*v/n:.1f}" for k,v in c.most_common(9)))
P
