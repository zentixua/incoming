# Common brief: ways to make the in-game nuclear cloud of the Minecraft mod Incoming (a game's visual effect)

**Goal:** /home/user/incoming/docs/design/nuke-cloud-goal.md, agreed with the owner. Read it first; where it conflicts, form, growth, colour and smoothness win.
Main case 15 kt, burst at 160 m. Card to aim at: RTX 3060/4060 with Minecraft running; the cloud may cost some 5 ms a frame. No patches over something broken.
Our engine: sparse-brick live GPU smoke with ray marching, light and fire (mod/matter in /home/user/incoming, .claude/rules/matter*.md). It may be used, it need not be.

**Your family of ways** is in your prompt. Think through up to 17 truly different ones in it (renamings do not count), strike out the weak with one line each, then
**prove the best two or three by small experiments.** No experiment, no claim. A failed trial is a result: report it.

**The same test for everybody, so that the results can be compared**
- 15 kt, seconds 14, 22, 60, 150; side view; drawn with `look.py draw()` (sun and shade of the cloud, nothing added; /root/solve/look.py on the card), 3D arrays of gas and dust in kg/m3.
- Marks, stem over cap width: .25 at 14 s, .20 at 22 s, each +-.05; later the stem does not get thinner in metres. Top in cap widths 1.9 at 14 s, 2.1 at 22 s, +-.2. Cap's height over width .8 at 22 s.
  Measured tops and cap widths of 22 to 29 kt clouds, km: 1 min 3.8 to 4.2 and 1.6 to 2.2; 2 min 6.1 to 6.6 and 2.6 to 3.2; 5 min 9.4 to 10.4 and 4.4 to 5.3.
- Film to compare by eye: ways/film.png (18, 22, 14 s in some order: cap low = earlier). Round cap of many small lumps.
- Motion: a short clip of 14 to 40 s (some 60 frames), look at several frames: do lumps roll and change, or crawl like a pattern?
- Wind: the same with 10 m/s at the ground to 30 m/s at 5 km, one picture at 150 s.
- Cost: milliseconds a frame on your card for the moving part, and memory, measured after warm-up.
- State every number you chose by yourself. Do not tune by eye until it fits; numbers taken from film or a source are fine, say which.

**Your rented card:** `python3 /home/user/claude-plugins/plugins/rented-gpu/skills/rented-gpu/scripts/gpubox run|put|get|log <NAME> …`, your name only. /root/solve has uv, NVIDIA Warp, numpy, scipy, pillow
(`uv run --with … python x.py`). It is a stranger's machine: nothing private goes there. Stop no machine, not yours either: I stop them. Use the container's own CPU lightly: others work on it.
Keep each command under two minutes, longer ones with --bg. Read only in /home/user/incoming; your files go to your own folder in /tmp/claude-0/s/171588590666/scratchpad/ways/. No push, no PR, no comments.
Aim at about an hour of work, no polishing.

**Report, under 600 words:** table of your ways (one line: idea, verdict, why); for each tried one: how it works in three steps, marks table with passes and failures, look and motion as you saw them, wind, cost, chosen numbers, biggest fault;
which single one of your family you would take, how sure, and what it would need to enter the mod. Paths: one sheet picture per trial (the four seconds, then wind) and the clip. Fact apart from judgement.
