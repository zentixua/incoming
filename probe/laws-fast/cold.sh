#!/bin/sh
# Fields on 3 and 1 threads, three fresh machines at once on a busy processor: how many different marks. ./cold.sh <starts>
cd "$(dirname "$0")"; export BUILT=1
for t in 1 3; do for k in $(seq 1 3 $1); do for j in 1 2 3; do ./run.sh Cold 95000 $t & done; wait; done | sort | uniq -c | sed "s/^/$t threads: /"; done
