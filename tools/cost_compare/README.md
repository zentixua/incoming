# Comparing builds on the laptop's card

Runs of `tools/parts_cost.sh` kept side by side, their tables. The mod is measured without a modpack (AGENTS.md, "The mod
is tested by itself"); the `pack_*` scripts only repeat a fault reported from a pack. Results: `$COST_OUT`, by default
`mod/run/partscost-out/<run>` (ignored by git).

| Script | What it gives | State |
|---|---|---|
| `run.sh <name> [scenes]` | one lab run from 55 C, with CPU, card and kernel logs | tried |
| `all.sh run…` | all tables below at once | tried on kept runs |
| `window.py <scene> <from> <to> run…` | FPS, card ms by part, long frames, smoke divergence | tried |
| `raid_2s.py`, `table.py`, `smoke_raid.py`, `smoke_clock.py`, `flames.py` | raid by 2 s; long frames; the smoke's line by second; whether its time kept running; the flames' own line | tried |
| `LongFrames.java`, `FlowFree.java` | what the render thread did in frames over 50 ms (sparse JFR samples); `Flow.free` | tried |
| `pack_plan.py`, `pack_run.sh <name> <jar>` | the pack with Voxy and a shader pack: a cruise missile and a Shahed at a house, 40 Shaheds on nine houses; the missile starts 3000 blocks out, because 3.15.2 misses from closer | tried on 3.15.2 and 4.0.0 |
| `pack_report.py run…` | FPS, 1 % low, long frames, worst tick, card memory and hits by scene of `pack_run.sh` takes | tried |

`tools/stand`'s director also logs ticks over 50 ms (`tick`) and the worst tick of each second (`worst_ms` in `srv`).

Smoke counts as diverged when, later than 6 s into the scene, `speed` is over 150 or matter over given is over 3.
