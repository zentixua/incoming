cd "$(dirname "$0")"
f(){ CARDS=$1 CASES="$3" A="$4" JJ=j.py bash run8.sh $2 1.5 > $2.log 2>&1; echo "$2 $(ls $2/*-film | wc -l) $(date +%H:%M)" >> films.log; }
U='/$y-$h-film'; S="$U --same 34"
( f bb-1 u1000a 1000:2400:8 "--film u1000a$U" & f bb-1 s1000a 1000:2400:8 "--film s1000a$S" & f bb-1 s1a 1:240:4 "--film s1a$S" & wait ) &
( f bb-2 u100a 100:1114:6 "--film u100a$U" & f bb-2 s100a 100:1114:6 "--film s100a$S" & f bb-2 u1a 1:240:4 "--film u1a$U" & wait ) &
( f bb-3 u15a 15:592:2 "--film u15a$U" & f bb-3 s15a 15:592:2 "--film s15a$S" & wait ) &
wait; echo ALL >> films.log
