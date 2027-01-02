---
name: smoke-lab
description: "Smoke, dust, haze or the nuclear mushroom tried without the game (tools/matter_lab/run.sh): the engine's own code on the CPU or a card, a strike or burst repeated from a game's log line, pictures, films and states at exact seconds, the engine's laws by numbers, shader registers without a card. Use for many quick trials of smoke's shape, motion or light, for smoke that is missing, jumps or runs away, and after changing mod/matter."
---

# Smoke lab

The engine of `mod/matter` with the game's own sources, without the game: a trial of a change in shape, motion or light costs a run, not a start of the
game. What a take shows here is a hint; the game proves it (skill `look`). Every scene and word: `tools/matter_lab/README.md`. How the engine works:
`.claude/rules/matter.md`, read before changing it.

| You want | Run |
|---|---|
| a strike or a burst seen in a game | the line its log says: `[matter] in the lab: tools/matter_lab/run.sh …`, with `end= shots= states=` |
| a strike or a burst by hand | `run.sh strike <out> weapon=missile ground=turf end=8`, `run.sh mushroom <out> kt=15 hob=0 dist=1900 stand=80` |
| other light, eye or drawing of one moment | `run.sh view <out> state=<saved .state> view=near,far light=day,night` |
| frame by frame, whether the pattern changes all at once | `run.sh film <out> state=… live=1` or `run.sh fire <out> weapon=missile view=near from=.4`, then `uv run tools/matter_lab/jumps.py <out>` |
| whether smoke flows or is renewed (a beat, however slow or smooth) | `run.sh fire <out> scene=vent heat=.1 from=8 seconds=6 fps=20`, then `uv run tools/matter_lab/beat.py hold=6 <out>`; by numbers `flows=.35` |
| the leap where two solutions hand over to the next | `run.sh seam <out> weapon=missile view=near from=.5 seconds=.3` |
| whether the fault is the engine's or ours | `run.sh examples <out>`: campfire, chimney, fog and storm of general types alone, each fails by numbers |
| the engine's laws after a change of its steps or shaders | `tools/matter_lab/check.sh` (15 minutes) |
| whether lab and game still make one cloud | `tools/matter_lab/same.sh`: after a change of `Struck`, `Detonated`, `Matter` or the lab's side |
| registers of a program: how many rays a card works on at once | `python3 tools/matter_lab/registers.py march` (`--who march`: what is live); after every edit of `march.csh` or what it includes |
| whether old smoke leaves the air and the store after an hour of play | `run.sh hour`, short: `run.sh hour <out> minutes=0 haze=20 dt=8 finest=5`; CI has the laws alone (`HourTest`) |
| how fast one cloud spreads in the wind and when it is out of sight | `run.sh puff <out>` |
| what the march and the step cost on a card | `tools/matter_lab/bench.sh`, `run.sh bench` |
| which part of a battle's smoke a weak card pays for, by screen, bricks and share of the view | `tools/matter_lab/weak.sh` (five minutes on such a card) |

`run.sh` is `tools/matter_lab/run.sh`; `NOBUILD=1` skips Gradle. `lab.py`, `strike.py`, `house.py` there are a separate prototype of the solver, not the engine:
nothing is judged by them.

## What holds a result
- **The lab runs the game's code, never a copy of it:** a copy falls behind with every change, and what it shows is taken for the game's. What a strike gives the
  engine is said once, in `Struck`, a detonation in `Detonated`, and stepped once, by `Matter`, for both (`LabPlay`; `LabStrikes`, `LabMushroom`); the lab gives
  only the world: the strike, the land, the eye, a clock. A new input of the engine goes into one of these three, its word into `words` there; a new land into
  the lab's `WorldBlocks`.
- Only scenes that try the engine itself (`surge`, `rooms`, `bodies`, `bench` and such) step it by themselves: they judge its laws, never a take.
- A look is judged on a run from the burst, not from a loaded state (`state=`): the same second drew differently from one, with fire in a mushroom's cap already
  out and shreds beside it. The cause is not known.
- The CPU gives the same bytes on every run: a change that must not change the matter is held to equal `.state` files (`strike … states=1:2`) of before and
  after. It says nothing about frame cost: that needs a real card.

## The `[matter]` lines of a game's log
The game on the CPU that waits for every step: `INCOMING_MATTER=exact tools/sandbox.sh start`; 8-10 s of computing a tick at 500 bricks, so ask for few moments.
There the lines come each second; in any game one a second while an event is younger than 15 s, then one in 10 s.
- **Smoke that is missing:** `matter` (soot/fine/coarse the card holds) far under `given` (soot the sources gave since the air was last clear, what has thinned away
  since included, so judge by the first strike's first seconds) means lost, unless `settled` or `dispersed` has it. Else `sight`, percent of the view covered by all the solver holds / by what stands
  before the world / by the picture: the second far under the first is a wrong depth, the third under the second is not drawn, and `missing` counts such rays.
- `born` (and `raised`) = `matter` + `settled` + `dispersed`, soot/fine dust; `missing`: what that leaves out, a fault from 1 % on. `dispersed` is what could no longer be seen, and what went over a border no brick was beside.
- `refused`: no slot was left; `read`: how old the allocator's reading is; `RUNAWAY`: matter was made, or the air stays faster than a source drives it (a line later: the fastest cell and those beside it, air, pressure, heat, gas, open faces of 255); `SPOILT`: the card's memory was not as the engine left it (its words and whether the smoke was lost stand there), a fault of the driver or of another mod.
- Do not add `-Dincoming.nukeDiag=true` to look for a fault of timing: it reads whole textures back each second and so waits for the card.
