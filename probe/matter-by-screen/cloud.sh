# cloud.sh tree name "opts" end args: the 15 kt cloud from its state of 32 s
cd /home/user/lab; t=$1; n=$2; o=$3; e=$4; shift 4; LAB_OPTS="$o" ./go.sh /home/user/$t /home/user/lab/$n mushroom /home/user/lab/$n kt=15 hob=0 stand=80 end=$e state=/home/user/lab/Z0/mushroom-32.state light=morning haze=.00004 "$@"
echo "$n: $(grep -v INFO $n.log | grep -o 'tight [0-9.]*.*bricks=[0-9]* \[[^]]*\]' | tail -1) $(grep READS $n.log | tail -1) $(grep -E 'Exception|RUNAWAY' $n.log | head -2)" >> cloud.txt
