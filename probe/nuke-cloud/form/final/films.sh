cd /tmp/claude-0/s/171588590666/scratchpad/ways/form/final; export RES=264 X=""
M=2,3,4,6,9,14,22,30,60,120
A='--show F/$y-$h-film' CASES="15:0:1 15:592:2" bash run8.sh F $M,149 > F15.log 2>&1
A='--show G/$y-$h-film --skip 2 --till 110' CASES="1000:0:7 1000:2400:8 100:0:5 100:1114:6 1:0:3 1:240:4" bash run8.sh G 2,3,4,6,9,14,22,30,60,109 > G.log 2>&1
A="" CASES="15:0:11 15:0:12" bash run8.sh S1 3,6,10,14,22,60,120 > S1.log 2>&1
A="" CASES="1000:0:11 1000:0:12" bash run8.sh S2 3,6,10,14,22,60,120 > S2.log 2>&1
A="" CASES="15:592:11 15:592:12" bash run8.sh S3 3,6,10,14,22,60,120 > S3.log 2>&1
A="" CASES="1000:2400:11 1000:2400:12" bash run8.sh S4 3,6,10,14,22,60,120 > S4.log 2>&1
echo ALL
