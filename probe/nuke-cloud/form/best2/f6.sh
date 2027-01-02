cd "$(dirname "$0")"
f(){ CARDS=bb-1 CASES="$2" A="$3" JJ=jl.py bash run8.sh $1 1.5 > $1.log 2>&1; echo "$1 $(ls $1/*-film | wc -l) $(date +%H:%M) full" >> films.log; }
U='/$y-$h-film'
f s1a 1:240:4 "--film s1a$U --same 34" & f s1g 1:0:3 "--film s1g$U --same 34" & f u1a 1:240:4 "--film u1a$U" & wait; f u1g 1:0:3 "--film u1g$U"; echo F6 >> films.log
