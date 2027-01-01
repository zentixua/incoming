# the whole show: seed 1 with frames on card 1, seeds 2 and 3 on cards 2 and 3
. ./box.sh; export RES=288 T=10 E="TIGHT=.95 APART=.95 SLOPE=.45 SOFT=.4 FURROW=2 CRISP=0"; L="--n 20 --r0 .35 --r1 .55 --lumps 20 --cap .95"; M=3,6,10,14,22,60,120,150; rm -f h?.png
( go 1 h1 "--marks $M --show show $L"; $G run jthr-1 "cd /root/solve; tar cf show.tar show"; $G get jthr-1 /root/solve/show.tar $PWD/show.tar >/dev/null ) &
go 2 h2 "--marks $M --seed 2 $L" & go 3 h3 "--marks $M --seed 3 $L" & wait
tar xf show.tar -C ../../show/joined3 --strip-components=1 && rm show.tar; ls ../../show/joined3 | wc -l; date
