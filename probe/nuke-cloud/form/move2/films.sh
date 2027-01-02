f(){ CARDS=bb-$1 X="MODE=2 RES=384 SUB=.5 $5" CASES=$4 A="--show $2/f --till ${7:-150}" JJ=$3 bash run8.sh $2 $6 > $2.log 2>&1; }
f 2 N j3.py 15:0:1 "" 18,30,45,60,100,150 & f 1 CC jC.py 15:0:1 "CONF=1" 18,30,45,60,100,150 & f 2 B j3.py 1000:0:7 "" 3.5,6,9,13,18,25.9 25.91 & wait; echo done > films.done
