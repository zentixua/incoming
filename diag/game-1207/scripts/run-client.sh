# Client JFR prints in the laptop zone, CET (UTC+1).
J=~/jdk-21.0.12.1+1/bin/jfr; cd ~/game-1207/raw/jfr
nice -n 19 $J print --events jdk.ExecutionSample --stack-depth 200 client.jfr | nice -n 19 python3 -I ~/game-1207/scripts/jfrclient.py calm=20:45:00-20:55:00 bots_npc=20:20:00-20:30:00 nuke2_view=20:30:00-20:40:00 nuke_series=21:00:00-21:15:00 kt10=21:17:00-21:19:33 flashback_save=21:19:34-21:20:16 > ../../analysis/jfr-client.txt 2>&1
echo done
