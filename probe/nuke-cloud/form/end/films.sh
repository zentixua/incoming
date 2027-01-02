cd "$(dirname "$0")"
f(){ CARDS=$1 CASES="$3" A="$4" bash run8.sh $2 ${5:-1.5} > $2.log 2>&1; echo "$2 $(ls $2/*-film 2>/dev/null | wc -l) $(date +%H:%M)" >> films.log; }
U='/$y-$h-film'; S="$U --same 34"; SM=3,6,10,14,22,60,150
( f en-1 u15g 15:0:1 "--film u15g$U" & f en-1 u1a 1:240:4 "--film u1a$U" & f en-1 s1000g 1000:0:7 "--film s1000g$S" & wait
  f en-1 s15g 15:0:1 "--film s15g$S" & f en-1 s1a 1:240:4 "--film s1a$S" & f en-1 show 15:0:1 '--show show/$y-$h-film' $SM & wait ) &
( f en-2 u1g 1:0:3 "--film u1g$U" & f en-2 u100a 100:1114:6 "--film u100a$U" & f en-2 u1000a 1000:2400:8 "--film u1000a$U" & wait
  f en-2 s1g 1:0:3 "--film s1g$S" & f en-2 s100a 100:1114:6 "--film s100a$S" & f en-2 s1000a 1000:2400:8 "--film s1000a$S" & wait ) &
( f en-3 u15a 15:592:2 "--film u15a$U" & f en-3 u100g 100:0:5 "--film u100g$U" & f en-3 u1000g 1000:0:7 "--film u1000g$U" & wait
  f en-3 s15a 15:592:2 "--film s15a$S" & f en-3 s100g 100:0:5 "--film s100g$S" & f en-3 seeds "15:0:11 15:0:12" "" $SM & wait
  f en-3 windy 15:0:1 "--wind 5,20" 60,150 ) &
wait; echo ALL >> films.log
