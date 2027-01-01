cd /tmp/claude-0/s/171588590666/scratchpad/ways/form/joined4; . ./box.sh; sed -i 's/timeout 400/timeout 1500/' box.sh; . ./box.sh
export RES=288 T=10 E="TIGHT=.95 APART=.95 SLOPE=.45 SOFT=.4 FURROW=2 CRISP=0"; L="--n 20 --r0 .35 --r1 .55 --lumps 20 --cap .95"; M=3,6,10,14,22,60,120,150; rm -f h?.png
one(){ $G run jfou-$1 "rm -rf /root/solve/show$2" >/dev/null; go $1 h$2 "--marks $M --seed $2 --show show$2 --close show$2 $L"; $G run jfou-$1 "cd /root/solve; tar cf show$2.tar show$2"; $G get jfou-$1 /root/solve/show$2.tar $PWD/show$2.tar >/dev/null; tar xf show$2.tar; rm show$2.tar; }
one 1 1 & (one 2 2; one 2 3) & wait; echo ALLDONE; date
