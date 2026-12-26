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

- Mass damage includes death, drops and other mods' handlers (≥ ~0.2 ms a mob): it runs as budgeted units
  (`BlastFront`, `PulseJob`), never one entity loop.
- The common budget lives in the base library (`WorkBudget`, `Lanes`); `WorkScheduler` registers Incoming's lanes in it: one setting `performance.work_ms_per_tick` shared by (`IMPACT`, `NUCLEAR` with prep ≤
  `PREP_SHARE`, `GRID` ≤ `GRID_SHARE`); full cap while `ServerTickEvent.hasTime` or in `/tick sprint`, `Lanes.BUSY` per lane
  behind schedule (visible nuclear ruins get more: `nuclear-world.md`); counting clocks ignore wall time
  (`WorkSchedulerTest`). Per-lane `WorkClock`: one-unit progress guarantee, admission by estimated cost, no preemption.
  Ready impacts run before the first world tick, new hits may start in Post. Strike timelines enqueue into
  `StrikeWorld.impacts()`, never run directly; work posted from work goes to the end.
- `UnitQueue` cancels after `GIVE_UP_TICKS` without a unit, not by age; `ready`/`blocked` are cached per window and a
  future started in a continuation must invalidate them (`UnitQueueTest`).
- Early impact window = `min(2/3 cap, nextTickTime − now − reserve)` (`TickReserve`, unknown cost or overdue → late
  fallback); it cannot foresee new vanilla or GC stalls. Both windows share one clock (`WorkClock.resume`): an overrun
  forbids Post's last unit; Post is always bounded by the next-tick deadline; freeze stops both. State is an unsaved
  overworld attachment. The lanes' window after the worlds is a LOW listener: it takes up what NORMAL ones queued this tick. `WorkClock.accountWindow` charges readiness checks, bookkeeping and releases (else Post refunds
  early overhead); readiness scans are indivisible (an all-waiting window may exceed its
  allowance).
  GameTests `work_impact_*`.
- `TickTiming` tees `ProfilerFiller` for one tick, restored at LOWEST Post; `chunk_unload` is reserved only when vanilla
  must work with `hasTime=false` (removable `toDrop` holders or > 2000 unload callbacks). Don't evaluate section-name
  suppliers. Vanilla's `tickTimesNanos` is written before Post, where the lanes work: the whole
  tick is `WorkBudget.tickNanos`, the only one `ownNanos` may be taken from.
- A lane after the worlds knows the tick's end less what runs behind the lanes (`WorkClock.start` with `tickNanos`): the
  last unit starts only if it is over by then; the busy minimum and the visible extension stay.
- Vanilla's autosave takes all time left in a tick, before the entities and our lanes: while strikes work it saves one
  chunk a world a tick (`AutosavePaceMixin`)
- Shutdown (`finish`) drains all runnable work and never cuts started work (jobs are not saved; half-applied edits would
  be: `work_stop_front`). World time stops, so `Job.drain` makes jobs do now what waits for a later tick, else a
  no-progress step loops forever (`blast_front_stop`).
- `ChunkLoadPace`: every background disk-chunk loader of ours goes through it. Vanilla decodes disk chunks on the server
  thread between ticks, up to 50 ms past tick end: the tick looks short but starts late. A load is charged its 3×3
  square's chunks not in memory; the gap is measured at the end of the last Post listener; decode cost is server-thread
  CPU, not wall time (disk waits); the minimum gap is too tight (`ChunkLoadPaceTest`).
- `ChunkDelivery` sends our in-place writes (`RuinPlan.write`, `ChunkLights.applyInPlace`) to players holding the
  chunk (AT): few positions as section deltas this tick, more (`WHOLE_FROM`; lamps per chunk) as one whole chunk after
  its light. Each delta costs the client render thread a `setBlock` (Voxy section re-snapshot) plus light propagation.
  Only the latest revision's light fence builds the packet (built at write time it shows new blocks in old light);
  vanilla's light broadcast for the chunk is held meanwhile (`HOLD_LIMIT`). Paced per viewer (`PER_TICK`, vanilla's
  client chunk budget; `LATE_PER_TICK` after `READY_LIMIT`). Tests:
  `ChunkDeliveryGameTests`.
- `BlockLighting` shares the impact clock, alternating first service after a full world rotation (a last-served queue
  starves holding chunk leases; tick parity locks with even world counts: `light_late_busy`). Recovery checks go to
  vanilla's single, unbudgeted light queue in slices ≤ `LIGHT_SLICE` within one chunk, the next after the last is
  processed; a pending slice is `blocked`, not unready (a moving player's sync load waits on that queue:
  `light_repair_slices`, `light_repair_cursor`). Legacy light admission is a budgeted unit; pending positions hold no
  tickets; one repair holds its source ring at a time.
- `mixin/level/BlockEntityTickerRemovalMixin` drops replaced tickers in one pass (vanilla removes each from an
  `ArrayList`, MC-117075; ruins with many chests made 200–300 ms ticks): `removedTickersLeaveInOnePass`.
- `Mod work over 30 s` log line: `tools/logscan.py` shows it under `Work budget`.
  `StallWatch` logs stalls > 2 s with common frames (single-player pause is no stall; vanilla `Can't keep up` is
  accumulated lateness).
- Client stall sampling: `jstack -l`/`dumpAllThreads(true, true)` stop at a safepoint for 115–250 ms each; sample with
  `Thread.getStackTrace` (`incoming.hitch`) and subtract `-Xlog:safepoint`. Map Mojang line numbers with `javap -l -c`
  on Prism's NeoForge client jar.
