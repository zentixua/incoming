---
paths:
  - "mod/effects/src/world/**"
  - "mod/effects/src/lab/java/ua/zentix/world/**"
---

# The engine in a world of the game (`mod/effects/src/world`)

The one place that names both Minecraft and the engine (`laws.md`). Off without `-Dzentix.laws=true` (`WorldLaws.ON`): then nothing is registered. Design: `foundation.md`, sections 4.2, 5 and 9, on `claude/laws-lead`.

- `WorldLaws` is the events, the lane and `goes`; the way in is `LawsOf`; `LevelLaws` the runtime of one world; `Hand` the engine's writer over `BlockWriter`; `Away` and `Made` land read from its save; `Things` what lies about; `Names`, `Deeds` numbers that outlive a start.
- A mod comes in by `LawsOf.level(level)` and the language alone; `LawsOf` holds what a version of the game adds (places, our causes both ways, `pierced`). What a burst does that the engine has no law for hangs on `WorldLaws.onBurst`, whoever gave it. `/why` is there when a mod asks for it (`WorldLaws.command`).
- **Who flies what comes loose (`Flyer`) also shows the rest:** `breaks` for what is in bits where it stood, `bends` for what holds and has cracked. What a player is told of a burst by both ways, block by block: `ToldGameTests` (`runPartsTest -PpartsOnly='theEngineTellsAPlayer.*'`), the numbers in the log under `TOLD`.
- Substances are data of any mod, `data/<mod>/zentix_laws/substance/<name>.json`, said as `mod:name`; read when a world is opened, and those a world has named stay in its save (`Substances`).
- Mods' guards are asked once for a block and a deed, after claims: as the engine asks, and at the write only if it never did (`LevelLaws.kept`).
- **Each change of the world is told once, at the end of its tick,** by `Became`. The hand's own write is told by the writer (`Hand.own`); what follows from it beside that place is the game's.
- **A state the game works out by itself is no change** (`Names.same`): a leaf counts its way to the next log anew with every log that goes, and told as a change the leaf would be somebody's and stay.
- **Nothing is loaded and nothing waits for the disk in a tick.** Land comes from memory (`getChunkNow`) or from its save by a worker; `Names`, `Deeds` and the log are forced by the disk's or the log's thread only. To look in between two ticks: `tell(new TickTask(…))`; `execute` runs at once when it is called in a tick.
- **Which save is on the disk is known by its mark** (`Stamp`): ours on chunks that concern the engine, the game's own time on all others. The game saves blocks and what lies about apart, each has its marks. `ChunkEvent.Unload` comes before the game's save.
- A save nobody knows was made without us: that land counts as it is found (`Line.Found`), what had been taken out of it is given up, what was on its way to it before this start is over. So nothing is had twice; what flew is the loss.
- **What a save has to know stays until that save is sure, and no longer:** a chunk that left memory keeps its mark until the next saving (`LevelLaws.last`), one where nothing lies keeps it on, for the game does not read it again. What grows with every place ever seen is a leak: `LevelLaws.holds()` counts them.
- A record of an older version goes aside (`record.of-<version>`) and the world begins anew; raise `Journal.VERSION` with the format.
- The engine rests only once its land is let go (`LevelLaws.rests`): at rest nobody tells what changes, and land still held would be another one by the next event. A test that fails now and then, a hole that is not there, a charge that digs nothing: look at this first, with `-PpartsRepeat` and something else busy on the machine.
- With only debts left for land that is not in memory the engine rests (`LevelLaws.owed`) and pays when that land is there with all eight round it.
- Claims are asked about a tick's writes at once (`Hand.next`): each question wakes every claim mod.
- `BlockWriter.put` lifts a block with all it keeps and says so to the loader (`restoringBlockSnapshots`), or a machine that has lost its hold drops itself as well. Create's vaults and tanks share out their store by themselves when a part goes.
- **Things of several blocks** go out of the world by `BlockWriter.lift`: what is one with the block goes at once by the game's and its author's rule. Mods clear the rest of a machine in `onRemove`, by what the block's entity knows, so the block goes
  once more with an entity that has no things in it; what falls out at that one place then is a second copy and is kept out (`Hush.empty`). Half a door or bed laid down alone breaks there by the game's rule.
- **What a block of any mod is made of** (`base/inside/Facts`): data map, then the block's traits. Never by a mod's name in code: what no trait tells is in the tags `zentix_effects:made_of/*` (entries `required: false`). What its author lets no explosion break (resistance from 1200) is firm, as obsidian is.

**Checks.** `runPartsTest -PpartsOnly='oneCharge.*|whatTheWorld.*|whatAPlayerDoes.*|theWorldsRules.*|whatIsLifted.*|whatBreaksIn.*|landIsThe.*|tntDigs.*|fiftyKilograms.*|sandLies.*|aNearTree.*|aDeepCharge.*|waterTakes.*|aBurstOverWater.*|aBlockKeeps.*|anOldSave.*|theSameBlocks.*|whatIsDoneIsTold.*|whatHungOn.*|aBodyCarries.*|aModsOwn.*|whatIsSaid.*|annas.*|claras.*'`; ticks go by there as fast as they can, so a test waits by the clock (`LineGameTests.over`). The pad is fenced with barriers at x = 8 and z = 8: a house that touches them hangs on them.
After a change of saves, the log or the writer: `tools/laws_cut.sh` (the power goes in the middle, twenty seconds a life: all there once and the sums closed; where pieces lie differs from run to run, for they fly as bodies) and `tools/laws_without.sh` (played without the engine and given back); before a part goes to players `tools/laws_lived.py run <name> --hours 8`. Claims with the real mods: `runGameTestServer -Pengine -PgametestBeside=opac '-PgametestOnly=claimmods_engine.*'`, and `-PwithFtbChunks`;
Create's machines: `-PgametestOnly='lifted_.*'`. Cost on the world's thread: `LAB_COST=<changes a tick> ./gradlew :effects:runPartsCut` after removing `effects/run/cost/world`; in January 2027 0.02 to 0.05 ms a tick at rest with 2000 changes; with something under way on 625 chunks 0.45 ms at 20 changes a tick and 1.0 at 100, 0.17 of it copies, saves and the record. A queue without a lock for the log made it no better; what is left is a few lookups and objects for each change, and only telling a tick's changes as one packed line, put into the pages by a worker, would take it away.
Other mods' blocks: `runGameTestServer -PgametestBeside=guests '-PgametestOnly=guests_(facts|hold|several|beside)'`, with a real burst `-Pengine … guests_burst_.*`: some fifty mods pinned in `mod/guests.txt`, the measure is the same block broken by the game; the table of all their blocks is written to
`logs/guests-facts.tsv`. Such a run takes 4 GB: one at a time in the cloud.
