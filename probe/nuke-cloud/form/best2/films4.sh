cd "$(dirname "$0")"
f(){ CARDS=$1 CASES="$3" A="$4" JJ=j.py bash run8.sh $2 ${5:-1.5} > $2.log 2>&1; echo "$2 $(ls $2/*-film 2>/dev/null | wc -l) $(date +%H:%M) $1" >> films.log; }
U='/$y-$h-film'; S="$U --same 34"
for i in $(seq 200); do [ -d u100g ] && [ -d s100g ] && grep -q s100g films.log && grep -q windy films.log && break; sleep 4; done
f bb-4 u15a 15:592:2 "--film u15a$U" & f bb-4 s15a 15:592:2 "--film s15a$S" & wait
f bb-4 s1a 1:240:4 "--film s1a$S" & f bb-4 s1g 1:0:3 "--film s1g$S" & f bb-4 windy 15:0:1 "--wind 5,20" 60,150 & wait
echo ALL4 >> films.log
