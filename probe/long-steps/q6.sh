cd /home/user/lab; { cat <<L
./raid2.sh q1 r0-2800 "-Dmatter.calm=0" near=2800 film=5
./raid2.sh q1 r8-2800 "" near=2800 film=5
./raid2.sh q1 rf0-2800 "-Dmatter.calm=0" near=2800 fly=150 film=5
./raid2.sh q1 rf8-2800 "" near=2800 fly=150 film=5
./raid2.sh q1 rj0-2800 "-Dmatter.calm=0" near=2800 cut=4:240 film=5
./raid2.sh q1 rj8-2800 "" near=2800 cut=4:240 film=5
./raid2.sh q1 r0-6000 "-Dmatter.calm=0" near=6000 film=5
./raid2.sh q1 r8-6000 "" near=6000 film=5
LAB_OPTS=-Dmatter.calm=0 ./go.sh /home/user/q1 /home/user/lab/b0-6000 mushroom /home/user/lab/b0-6000 kt=15 hob=0 stand=30 dist=6000 end=22.1 light=morning haze=.00004 shots=99 take=5 states=5:22
./go.sh /home/user/q1 /home/user/lab/b8-6000 mushroom /home/user/lab/b8-6000 kt=15 hob=0 stand=30 dist=6000 end=22.1 light=morning haze=.00004 shots=99 take=5 states=5:22
LAB_OPTS=-Dmatter.calm=0 ./go.sh /home/user/q1 /home/user/lab/b0-2800 mushroom /home/user/lab/b0-2800 kt=15 hob=0 stand=30 dist=2800 end=5.1 light=morning haze=.00004 shots=99 states=5
./go.sh /home/user/q1 /home/user/lab/b8-2800 mushroom /home/user/lab/b8-2800 kt=15 hob=0 stand=30 dist=2800 end=22.1 light=morning haze=.00004 shots=99 states=5:22
L
} | awk '{print "sleep " NR%4 "; " $0}' | xargs -d '\n' -P 4 -n 1 bash -c
echo done > steps.done
