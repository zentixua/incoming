---
paths:
  - "mod/effects/src/world/**"
  - "mod/effects/src/lab/java/ua/zentix/world/**"
---

# The engine in a world of the game (`mod/effects/src/world`)

The one place that names both Minecraft and the engine (`laws.md`). Off without `-Dzentix.laws=true` (`WorldLaws.ON`): then nothing is registered. Design: `foundation.md`, sections 4.2, 5 and 9, on `claude/laws-lead`.

- `WorldLaws` is the way in (`burst`, `goes`) and the events; `LevelLaws` the runtime of one world; `Hand` the engine's writer over `BlockWriter`; `Away` and `Made` land read from its save; `Things` what lies about; `Names`, `Deeds` numbers that outlive a start.
- **Each change of the world is told once, at the end of its tick,** by `Became`. The hand's own write is told by the writer (`Hand.own`); what follows from it beside that place is the game's.
- **Nothing is loaded and nothing waits for the disk in a tick.** Land comes from memory (`getChunkNow`) or from its save by a worker; `Names`, `Deeds` and the log are forced by the disk's or the log's thread only. To look in between two ticks: `tell(new TickTask(…))`; `execute` runs at once when it is called in a tick.
- **Which save is on the disk is known by its mark** (`Stamp`): ours on chunks that concern the engine, the game's own time on all others. The game saves blocks and what lies about apart, each has its marks. `ChunkEvent.Unload` comes before the game's save.
- A save nobody knows was made without us: that land counts as it is found (`Line.Found`), what had been taken out of it is given up, what was on its way to it before this start is over. So nothing is had twice; what flew is the loss.
- With only debts left for land that is not in memory the engine rests (`LevelLaws.owed`) and pays when that land is there with all eight round it.
- Claims are asked about a tick's writes at once (`Hand.next`): each question wakes every claim mod.
- `BlockWriter.put` lifts a block with all it keeps and says so to the loader (`restoringBlockSnapshots`), or a machine that has lost its hold drops itself as well. Create's vaults and tanks share out their store by themselves when a part goes.
- **Things of several blocks** go out of the world by `BlockWriter.lift`: what is one with the block goes at once by the game's and its author's rule. Mods clear the rest of a machine in `onRemove`, by what the block's entity knows, so the block goes
  once more with an entity that has no things in it; what falls out at that one place then is a second copy and is kept out (`Hush.empty`). Half a door or bed laid down alone breaks there by the game's rule.
- **What a block of any mod is made of** (`base/inside/Facts`): data map, then the block's traits. Never by a mod's name in code: what no trait tells is in the tags `zentix_effects:made_of/*` (entries `required: false`). What its author lets no explosion break (resistance from 1200) is firm, as obsidian is.

**Checks.** `runPartsTest -PpartsOnly='oneCharge.*|whatTheWorld.*|whatAPlayerDoes.*|theWorldsRules.*|whatIsLifted.*|whatBreaksIn.*|landIsThe.*|aBlockKeeps.*|anOldSave.*'`; ticks go by there as fast as they can, so a test waits by the clock (`LineGameTests.over`).
After a change of saves, the log or the writer: `tools/laws_cut.sh` (the power goes in the middle, twenty seconds a life) and `tools/laws_without.sh` (played without the engine and given back). Claims with the real mods: `runGameTestServer -Pengine -PgametestBeside=opac '-PgametestOnly=claimmods_engine.*'`, and `-PwithFtbChunks`;
Create's machines: `-PgametestOnly='lifted_.*'`. Cost on the world's thread: `LAB_COST=<changes a tick> ./gradlew :effects:runPartsCut` after removing `effects/run/cost/world`; in January 2027 0.02 ms a tick at rest with 2000 changes, 0.44 ms with something under way, 625 chunks and 20 changes.
Other mods' blocks: `runGameTestServer -PgametestBeside=guests '-PgametestOnly=guests_(facts|hold|several|beside)'`, with a real burst `-Pengine … guests_burst_.*`: some fifty mods pinned in `mod/guests.txt`, the measure is the same block broken by the game; the table of all their blocks is written to
`logs/guests-facts.tsv`. Such a run takes 4 GB: one at a time in the cloud.
