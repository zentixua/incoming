cd "$(dirname "$0")"
v(){ CARDS=$1 X="$3" CASES="$4" JJ=$5 bash run8.sh $2 ${6:-$M} > $2.log 2>&1; }
f(){ CARDS=$1 CASES="$3" A="$4" JJ=j.py bash run8.sh $2 1.5 > $2.log 2>&1; echo "$2 $(ls $2/*-film | wc -l) $(date +%H:%M) again" >> films.log; }
U='/$y-$h-film'
f bb-1 s1g 1:0:3 "--film s1g$U --same 34" & f bb-1 s1a 1:240:4 "--film s1a$U --same 34" & v bb-1 er "" "15:0:1 15:592:2" j_best2.py 20,60,150 & wait; echo F5 >> films.log
