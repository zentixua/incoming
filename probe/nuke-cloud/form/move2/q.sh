q(){ CARDS=bb-$1 X="MODE=2 RES=${RES:-384} SUB=.5 DUMP=30,45,60,100,150 TIMES=1 $3" CASES=${4:-15:0:1} JJ=${JJ:-j.py} bash run8.sh $2 ${MK:-18,30,45,60,100,150} > $2.log 2>&1; }
