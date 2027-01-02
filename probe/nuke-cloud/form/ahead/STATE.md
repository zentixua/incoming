# ahead: can the air be prepared beforehand (2 January 2027, 09:11 to 09:52 UTC)
Done, nothing left running, card down.
- j.py = ahead_part.py over base.py (move3/q6.py). REC=file records the air to 151 s (marks must reach 152); PLAY=file AIRM=B|C plays it; CAM=5.6 fixed camera, SIDE=1 also from 90 degrees; TIMES=1 ms by part.
- Table: air.npz (RES=288 run, 60 keys), air192.npz (RES=192).
- Films ab.mp4, abcb.mp4, side.mp4; sheet.png (A, B, C, B other seed, B side); near15/22/40.png. Logs T*.out. 192 stills: s1 (live, B, C), s2 (B, B seed 2, B at 100 kt, live 100 kt), s3 (C, C seed 2, live seed 2, C at 100 kt).
- Again: `. ./box.sh; up ahead-1 NODE; send ahead-1`, then `CARDS=ahead-1 X="MODE=2 SUB=.5 SKIP=1 RES=288 REC=/root/solve/air.npz CAM=5.6" CASES=15:0:1 A="" bash run8.sh A 60,152`, then the same with PLAY=... AIRM=B and marks 60 as tag B; `python3 film.py film`.
- Not tried: C turned round its axis for another burst, a second recorded table, bursts in the air.
