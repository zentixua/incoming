cd "$(dirname "$0")"
f(){ CARDS=$1 CASES="$3" A="$4" JJ=j.py bash run8.sh $2 ${5:-1.5} > $2.log 2>&1; echo "$2 $(ls $2/*-film 2>/dev/null | wc -l) $(date +%H:%M)" >> films.log; }
U='/$y-$h-film'; S="$U --same 34"; SM=3,6,10,14,22,60,150
w(){ for i in $(seq 90); do [ -f ok$1 ] && break; sleep 4; done; }
( f bb-1 u1000g 1000:0:7 "--film u1000g$U" & f bb-1 s1000g 1000:0:7 "--film s1000g$S" & f bb-1 u1a 1:240:4 "--film u1a$U" & wait ) &
( f bb-2 u1000a 1000:2400:8 "--film u1000a$U" & f bb-2 s1000a 1000:2400:8 "--film s1000a$S" & f bb-2 u1g 1:0:3 "--film u1g$U" & wait ) &
( f bb-3 u100a 100:1114:6 "--film u100a$U" & f bb-3 s100a 100:1114:6 "--film s100a$S" & wait ) &
( w 4; f bb-4 u100g 100:0:5 "--film u100g$U" & w 4; f bb-4 s100g 100:0:5 "--film s100g$S" & wait ) &
( w 5; f bb-5 u15g 15:0:1 "--film u15g$U" & w 5; f bb-5 s15g 15:0:1 "--film s15g$S" & wait; f bb-5 show 15:0:1 '--show show/$y-$h-film' $SM & f bb-5 seeds "15:0:11 15:0:12" "" $SM & wait ) &
( w 6; f bb-6 u15a 15:592:2 "--film u15a$U" & w 6; f bb-6 s15a 15:592:2 "--film s15a$S" & wait; f bb-6 s1a 1:240:4 "--film s1a$S" & f bb-6 s1g 1:0:3 "--film s1g$S" & f bb-6 windy 15:0:1 "--wind 5,20" 60,150 & wait ) &
wait; echo ALL >> films.log
