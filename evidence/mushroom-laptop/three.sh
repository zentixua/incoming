#!/usr/bin/env bash
here=$(cd "$(dirname "$0")" && pwd)
"$here/lab.sh" e e > "$here/e.log" 2>&1 &
"$here/lab.sh" e-near e-near dist=1900 stand=80 end=91 shape=10:15:25:40:60:90 shots=5,10,15,25,40,60,90 cams=600/60,750/70,900/80,1200/90,1500/95,2000/100,2600/105 > "$here/e-near.log" 2>&1 &
"$here/lab.sh" e-air e-air hob=300 end=91 shape=10:15:25:40:60:90 shots=5,10,15,25,40,60,90 > "$here/e-air.log" 2>&1 &
wait
