#!/bin/sh
# ./passes.sh <folder> : all a change of the law has to pass, one after another (some 40 minutes on four cores), each answer in a file of its own there. The seed is the commit that is checked out. PARTS: of "small quick t2 turns rest".
cd "$(dirname "$0")"; J=$PWD; L=$J/..; M=$L/../laws-rooms; mkdir -p "$1"; to=$(cd "$1" && pwd); export SEED=${SEED:-$(git rev-parse --short=9 HEAD)}; PARTS=${PARTS:-quick t2 turns rest}
has() { case " $PARTS " in *" $1 "*) ;; *) false;; esac; }
echo "$SEED" > "$to/commit.txt"
if has quick; then ./run.sh twenty > "$to/twenty.txt" 2>&1; MAIN='Theirs Through' ./run.sh $L/theirs/cases/A.txt $L/theirs/cases/C.txt > "$to/theirs.txt" 2>&1; $M/run.sh Houses 20 3 1,4,19,0 new 3 5 > "$to/houses.txt" 2>&1; $L/seam/run.sh Wall $L/results/near-walls-a.txt $L/results/near-walls-b.txt > "$to/wall.txt" 2>&1; fi
if has t2; then ./run.sh blast fine rough > "$to/mark.txt" 2>&1; ./run.sh mined shake > "$to/mark-other.txt" 2>&1; fi
if has turns; then ./run.sh turns > "$to/turns.txt" 2>&1; $M/run.sh Around 300 7 law > "$to/around.txt" 2>&1; fi
if has rest; then $L/ahead/run.sh 8 8 > "$to/ahead.txt" 2>&1; for c in Shield Off "Workers $SEED"; do $M/run.sh $c > "$to/$(echo ${c% *} | tr A-Z a-z).txt" 2>&1; done; fi
