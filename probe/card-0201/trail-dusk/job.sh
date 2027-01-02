cd /root/incoming; mkdir -p /root/out; export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64; R=mod/run/sandbox
clip(){ n=$1; shift; echo "== clip $n"; timeout 400 tools/sandbox.sh clip $n "$@" 2>&1 | tail -2; f=$(ls $R/fx/out/$n/clip.mp4 $R/fx/out/$n/*.mp4 2>/dev/null | head -1); [ -s "$f" ] && ffmpeg -y -nostdin -loglevel error -i $f -c:v libx264 -crf 18 -pix_fmt yuv420p -c:a copy -movflags +faststart /root/out/$n.mp4; }
fx(){ tools/sandbox.sh fx "$@" 2>&1 | tail -1; }
clip warm 'launch rocket' 8 --cam '30 6 0 5' --time day
set_(){ clip $1launch-missile 'launch missile' 12 --cam '45 6 90 12' --time $2
clip $1launch-rocket 'launch rocket' 8 --cam '35 5 90 8' --time $2
clip $1launch-sh238 'launch shahed_238' 10 --cam '30 5 90 6' --time $2
clip $1sam 'sam' 14 --cam '45 5 90 15' --time $2
fx 'track beside 9 2 9'; clip $1beside-missile 'inbound missile 1500' 18 --cam '60 10 0 5' --time $2; clip $1beside-rocket 'launch rocket' 8 --cam '35 5 90 8' --time $2; fx 'track off'
clip $1end-missile 'inbound missile 1500' 22 --cam '110 12 60 12' --time $2
clip $1icbm 'icbm' 16 --cam '220 20 90 40' --time $2; }
set_ eve- 12300
grep -aE 'ERROR|Exception|error:' $R/logs/latest.log | head -20; grep -rhoE '"id" *: *"[a-z0-9_]+"' $R/x 2>/dev/null; ls -la /root/out; echo JOBDONE
