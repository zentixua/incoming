---
paths:
  - "mod/src/main/java/ua/zentix/incoming/work/**"
  - "mod/src/main/java/ua/zentix/incoming/warhead/**"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/**"
  - "mod/src/test/java/ua/zentix/incoming/work/**"
  - "mod/effects/src/base/java/ua/zentix/base/inside/{Lanes,TickTiming,TickReserve}.java"
  - "mod/effects/src/base/java/ua/zentix/base/api/{WorkBudget,WorkClock,UnitQueue}.java"
  - "mod/src/main/java/ua/zentix/incoming/mixin/level/**"
---

# Server work budget (`work/`)

- Mass damage (≥ ~0.2 ms a mob with death, drops, other mods) runs as budgeted units (`BlastFront`, `PulseJob`).
- The common budget lives in the base library (`WorkBudget`, `Lanes`); `WorkScheduler` registers Incoming's lanes in it: one setting `performance.work_ms_per_tick` shared by (`IMPACT`, `NUCLEAR` with prep ≤
  `PREP_SHARE`, `GRID` ≤ `GRID_SHARE`); full cap while `ServerTickEvent.hasTime` or in `/tick sprint`, `Lanes.BUSY` per lane
  behind schedule (visible nuclear ruins get more: `nuclear-world.md`); counting clocks ignore wall time
  (`WorkSchedulerTest`). Per-lane `WorkClock`: one-unit progress guarantee, admission by estimated cost, no preemption.
  Ready impacts run before the first world tick, new hits may start in Post. Strike timelines enqueue into
  `StrikeWorld.impacts()`, never run directly; work posted from work goes to the end.
- `UnitQueue` cancels after `GIVE_UP_TICKS` without a unit, not by age; `ready`/`blocked` are cached per window and a
  future started in a continuation must invalidate them (`UnitQueueTest`).
- Early impact window = `min(2/3 cap, nextTickTime − now − reserve)` (`TickReserve`, unknown cost or overdue → late
  fallback). Both windows share one clock (`WorkClock.resume`): an overrun
  forbids Post's last unit; Post is always bounded by the next-tick deadline; freeze stops both. The lanes' window after the worlds is a LOW listener: it takes up what NORMAL ones queued this tick. `WorkClock.accountWindow` charges readiness checks, bookkeeping and releases (else Post refunds
  early overhead); readiness scans are indivisible (an all-waiting window may exceed its
  allowance).
  GameTests `work_impact_*`.
- `TickTiming` tees `ProfilerFiller` for a tick, till LOWEST Post; `chunk_unload` is reserved only when vanilla
  must work with `hasTime=false` (`toDrop` holders or > 2000 unload callbacks). `tickTimesNanos` is written before Post:
  subtracting both windows understates the reserve.
- Threads: a new pool is made by `Cores.pool`: together they leave the game its cores.
- Vanilla's saving and unloading of chunks fills ticks to their end, and the worlds' entities come behind it: on a server that has seen an order it ends where the strikes' part of the tick begins, strike or none (`AutosavePaceMixin`, `WorkScheduler.savingEnds`), with 2 ms a world for chunks that leave in any case: no other save has them, and a server that stops by a crash waits for them; a late server saves a chunk a tick too, each in turn, or the five-minute save writes all. Lanes are not
  cut at the tick's end: that doubled the ruins' lag and no tick got shorter.
- Shutdown (`finish`) drains all runnable work and never cuts started work (jobs are not saved, half-applied edits would
  be: `work_stop_front`). World time stops: `Job.drain` does now what waits for a later tick, else it loops forever (`blast_front_stop`).
- `ChunkLoadPace`: every background disk-chunk loader of ours goes through it. Vanilla decodes disk chunks on the server
  thread between ticks, up to 50 ms past tick end: the tick looks short but starts late. A load is charged its 3×3
  square's chunks not in memory; the gap is measured at the end of the last Post listener; decode cost is server-thread
  CPU, not wall time (disk waits); the minimum gap is too tight (`ChunkLoadPaceTest`).
- `ChunkDelivery` sends our in-place writes (`RuinWrite`, `ChunkLights.applyInPlace`) to players holding the
  chunk (AT): few positions as section deltas this tick, more (`WHOLE_FROM`; lamps per chunk) as one whole chunk after
  its light: each delta costs the client a `setBlock` (Voxy re-snapshot) plus light.
  Only the latest revision's light fence builds the packet (built at write time it shows new blocks in old light);
  vanilla's light broadcast for the chunk is held meanwhile (`HOLD_LIMIT`). Paced per viewer (`PER_TICK`, vanilla's
  client chunk budget; `LATE_PER_TICK` after `READY_LIMIT`; `FLASH_PER_TICK` for a flash layer); far chunks nobody looks at
  trickle after them. A slow line holds up all the game's packets, vanilla's keep-alive (15 s) too: `net/ChunkLine` counts what the client has not
  acknowledged, a player whose line is full gets the chunk later and alone (`sendOwed`), and far chunks wait for that. What is owed outlives the player's absence (`settleAway`):
  who comes back elsewhere, from another world or by a new login, gets it into the far picture, as far as that reaches. `tools/line.py`.
- `BlockLighting` shares the impact clock, alternating first service after a full world rotation (a last-served queue
  starves holding chunk leases; tick parity locks with even world counts: `light_late_busy`). Recovery checks go to
  vanilla's single, unbudgeted light queue in slices ≤ `LIGHT_SLICE` within one chunk, the next after the last is
  processed; a pending slice is `blocked`, not unready (a moving player's sync load waits on that queue:
  `light_repair_slices`, `light_repair_cursor`). Legacy light admission is a budgeted unit; pending positions hold no
  tickets; one repair holds its source ring at a time.
- `mixin/level/BlockEntityTickerRemovalMixin` drops replaced tickers in one pass (vanilla removes each from an
  `ArrayList`, MC-117075; chests in ruins: 200–300 ms ticks): `removedTickersLeaveInOnePass`.
- Budget lines: `debug.log`, `tools/logscan.py`; stalls > 2 s with stacks in runs from the sources (`rig/StallWatch`).
- Client stall sampling: `jstack -l`/`dumpAllThreads(true, true)` stop at a safepoint for 115–250 ms each; sample with
  `Thread.getStackTrace` and subtract `-Xlog:safepoint`. Map Mojang line numbers with `javap -l -c`
  on Prism's NeoForge client jar.
