cd "$(dirname "$0")"
( CARDS=en-2 CASES="15:0:1 50:400:9" bash run8.sh s1 2,3,5,7,9,12,16,24,60,120 > s1.log 2>&1 ) &
( CARDS=en-3 CASES="15:592:2 1:0:3 1000:0:7" bash run8.sh s2 2,3,5,7,9,12,16,24,60,120 > s2.log 2>&1 ) &
wait
