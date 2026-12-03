---
paths:
  - "mod/src/main/java/ua/zentix/incoming/work/**"
  - "mod/src/main/java/ua/zentix/incoming/warhead/**"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/**"
  - "mod/src/test/java/ua/zentix/incoming/work/**"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/FireWatch.java"
  - "mod/src/main/java/ua/zentix/incoming/mixin/level/**"
---

# Server work budget (`work/`)

## Structure
- `WorkScheduler`: one setting `performance.work_ms_per_tick` shared by lanes. Ready impacts run before the first world
  tick; new hits may start in Post. Full cap while `ServerTickEvent.hasTime` or in `/tick sprint`; behind schedule
  `BUSY_MS` = 2 ms per lane (visible nuclear ruins +6 ms, `nuclear-world.md`); counting clocks ignore wall time.
  `IMPACT` takes all, or 2/3 while others wait; `NUCLEAR` the rest (prep ≤ `PREP_SHARE`); `GRID` ≤ `GRID_SHARE`,
  reserved while grid waits; at 30 ms: 4 ms grid, 8 ms prep
  (`WorkSchedulerTest.sharesKeepTheOldLimitsAtTheDefaultBudget`). Per-lane `WorkClock`, one-unit progress guarantee,
  admission by estimated cost, no preemption.
- Every 600 working ticks `Mod work over 30 s`: server/lane time, early-window %, early/late impact means,
  unload-debt %, then tick starts as spark sees them and paced loads with decode cost (`ChunkLoadPace.report`). `tools/logscan.py`
  shows it whole under `Work budget`.
- `ChunkLoadPace`: every background disk-chunk loader of ours goes through it (`RuinSettle`, zone-behind-wave
  tickets, `NuclearPrep.Tile.holdMore`). Vanilla decodes disk chunks on the server thread between ticks, up to 50 ms
  past tick end (`delayedTasksMaxNextTickTimeNanos`): the tick looks short but starts late (1 Mt over Zearth: tick p50
  20 ms, 20 % of start intervals 68–82 ms, ~2.6 ms per `ChunkSerializer.read`). A load is charged its 3×3 square's
  chunks not in memory (`LOADING_PYRAMID`, light needs ring 1). Gap measured at the end of the last Post listener, not
  at the request; budget = p20 gap of 10 ticks × factor − 5 ms (factor ×0.7 on a late start, +0.05 after an on-time
  tick with denials); the minimum gap is too tight (slowed 1 Mt settlement fourfold). Decode cost = server-thread CPU
  (`ThreadMXBean`) over the gap's `ChunkDataEvent.Load` events; wall time counts disk waits (1.1 vs 0.34 ms). No gap:
  one load per 4 ticks. `ChunkLoadPaceTest`.
- `UnitQueue`: heads in enqueue order, then round-robin continuations; unready/blocked skipped; cancelled after
  `GIVE_UP_TICKS` without a unit, not by age (`UnitQueueTest.giveUpCountsTicksWithoutProgressNotAge`). `ready`/`blocked`
  cached per window after heads, refreshed in Post. Work posted from work goes to the end. Strike timelines enqueue into
  `StrikeWorld.impacts()`, never run directly.
- Shutdown: `finish` drains all runnable work, releases only what cannot run. Started work is never cut (jobs are not
  saved; half-applied edits would be, `work_stop_front`); > `SLOW_DRAIN_NANOS` (30 s) only logs. World time stops:
  `Job.drain` makes jobs do now what waits for a later tick (blast front arrival), else a no-progress step loops forever
  (`blast_front_stop`).
- `ChunkDelivery` sends our in-place writes (`RuinPlan.write`, `ChunkLights.applyInPlace`) to players holding the chunk
  (AT). < `WHOLE_FROM` (35) positions → section deltas this tick; more (lamps: per chunk, not per pass) → one whole
  chunk after its light. Each delta costs the client render thread `setBlock` (55–63 % Voxy section re-snapshot,
  `VoxelIngestService.rawIngest`) plus client light propagation: a 15 kt wave is ~247k positions in 10 s at 1.5 km, a
  1 Mt Silo blackout ~92k lamps at 3.9 km. Whole chunk ~0.55 ms (`CHUNK_NANOS`); wire ~11 KB vs ~0.2 KB for 35 deltas.
- Light fence: later writes join the pending delivery; only the latest revision's fence builds the packet (built at
  write time it shows new blocks in old light). Meanwhile vanilla's light broadcast for the chunk is held
  (`onLevelTickPre`, AT, ≤ `HOLD_LIMIT` per hold); vanilla's own deltas still go.
- Pacing: ≤ `PER_TICK` (12, vanilla's 7 ms client chunk budget, `ChunkBatchSizeCalculator`) per viewer per tick in fence
  order; after `READY_LIMIT` (20 ticks) `LATE_PER_TICK` (2×). Unpaced, a 1 Mt wave over Silo sent ~100 chunks in a tick.
  `readyChunksGoPacedToEachViewer`, `readyChunkGoesAtItsWaitLimit`, `lateFencesStillSpread`.
- Delivery GameTests: `heavyRuinsGoWholeAfterTheirLight` (client light rebuilt from pre-write light plus every payload's
  masks, unmentioned sections kept; skipping absent sections lets a lightless packet pass),
  `heavyRuinsAsDeltasGiveTheSameChunk`, `lightWaitsForTheWholeChunk`, `blackoutLampsGoWholeAfterTheirLight`,
  `firstFenceCannotSendSecondWritesWithUnprocessedLight`, `lightHoldExpiresBeforeALaterWriteRestartsIt`.
- `mixin/level/BlockEntityTickerRemovalMixin`: vanilla removes each replaced ticker by single `ArrayList` removal
  (MC-117075); 20k ticking chests plus 30–134 reloaded ruin chunks made a 200–300 ms tick. Drops the found tickers in
  one pass after the loop; ticking unchanged (`removedTickersLeaveInOnePass`, `reboundWrapperKeepsTicking`).
- `StallWatch`: a stall > 2 s logs `Server thread stalled for N s` with common frames (0.5 s samples); single-player
  pause is no stall; vanilla `Can't keep up` is accumulated lateness.

## Pitfalls
- Damage includes death, drops and other mods' handlers (≥ ~0.2 ms per mob): mass damage runs as budgeted units
  (`BlastFront`, `PulseJob`), never one entity loop.
- Early impact window = `min(2/3 cap, nextTickTime − now − reserve)`; `TickReserve` = max of 20 recent mandatory
  samples; unknown cost or overdue → late fallback. Cannot foresee new vanilla/GC stalls.
- `ImpactTiming` tees `ProfilerFiller` for one tick, restores at LOWEST Post. `chunk_unload` is optional unless vanilla
  must work with `hasTime=false`: removable `toDrop` holders (`getGenerationRefCount()==0`, stale IDs) or > 2000 unload
  callbacks; then the whole section is reserved. Don't evaluate section-name suppliers. `tickTimesNanos` is written
  before Post: subtracting both windows understates the reserve.
- Both windows share one clock (`WorkClock.resume`). Early work within allowance → Post may start one last unit; an
  overrun forbids it; Post is always bounded by the next-tick deadline. Freeze stops both. State is an unsaved
  overworld attachment.
- `WorkClock.accountWindow` charges readiness checks, bookkeeping and releases, else Post refunds early overhead.
  Readiness scans are indivisible: an all-waiting window may exceed its allowance; no deadline-plus-one-unit bound.
- Regressions: `ImpactTimingTest`, `WorkSchedulerTest`, `UnitQueueTest`; GameTests `work_impact_schedule`,
  `work_impact_debt`, `work_impact_modes` (freeze, sprint, two worlds), `work_impact_profiler`.
- `BlockLighting` shares the impact clock, alternating first service after a full world rotation (a last-served queue
  starves holding chunk leases; tick parity locks with even world counts): `light_late_busy`,
  `WorkSchedulerTest.everyWorldGetsBothQueuesFirstEvenWithEvenWorldCounts`. A future started in a continuation must
  invalidate cached readiness (`UnitQueueTest.asynchronousContinuationResamplesReadiness`).
- Legacy light admission is a budgeted unit; pending positions hold no tickets; one repair holds its source ring at a
  time. Recovery checks go to vanilla's single light queue in slices ≤ `LIGHT_SLICE` (256) within one chunk (fences
  are per chunk), next slice after the last is processed; a pending slice is `blocked`, not unready. That queue is
  unbudgeted and a moving player's sync load waits on it: whole sections queued 195k checks after a 1 Mt blackout and
  held loads 0.3–0.8 s (`light_repair_slices`, `light_repair_cursor`).
- A chunk walk charges skipped chunks to its budget and stays bounded (`FireWatch.box`).
- Client stall measurement: `jstack`/`dumpAllThreads` stop at a safepoint 115–250 ms each (0.5 s probes turned 4 s into
  13 s); sample with `Thread.getStackTrace` (`incoming.hitch`) and subtract `-Xlog:safepoint`. Map Mojang line numbers
  with `javap -l -c` on Prism's `libraries/net/neoforged/neoforge/<version>/neoforge-<version>-client.jar`.
