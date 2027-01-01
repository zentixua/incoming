cd /root/solve; rm -f src/all.done
for s in 1 2 3; do rm -f src/S$s/r00[3-9].[0-9]*.npz; rm -f src/S$s/r0[1-9]*.npz src/S$s/r1*.npz; /root/v/bin/python joint.py src/e$s src/S$s > /dev/null
 /root/v/bin/python fine.py src/e$s/air-003.00.npz src/S$s --dust .22 --seed $s > src/S$s.log 2>&1; done
rm -rf src/show; /root/v/bin/python show.py src/S1 src/show --part a; /root/v/bin/python show.py src/S1 src/show --part b
for s in 1 2 3; do echo seed $s; /root/v/bin/python show.py src/S$s src/V$s --times 1,3,6,10,14,22,60,120,150 2>&1 | grep -E "top|Error"; done > src/marks.txt
/root/v/bin/python show.py src/S1 src/VW --w0 5 --w1 20 --times 60,150; echo done > src/all.done
