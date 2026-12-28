---
paths:
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/RuinSettle.java"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/SettleWindow.java"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/RuinProgress.java"
  - "mod/src/test/java/ua/zentix/incoming/nuclear/world/RuinSettle*.java"
---

# Settlement of the saved ruin zone (`RuinSettle`)

Ruins in general: `nuclear-world.md`. Without `NuclearStrikes.resetForTest` a reused detonation number in tests shares a
`Cleared` entry.

- Settles the whole saved ruin zone after its wave (also `NuclearEvents.past`) without players or LODs; no settings.
  An operator's clear keeps each burst detonation as `NuclearEvents.Cleared` (read only by ruin code, never late
  exposure, fallout or the air) and settles it to the wave's reach at the clear (`ScarQueue.reached`), lighting fires as
  without the clear (`Cleared.fires`); fronts stop (`BlastFront.stopFronts`) but already queued hits are still worked
  (`nuke_clear_settle`, `_restart`, `nuke_clear_hits`). A pass starts only after its wave crossed the whole zone.
- Only final-block disk chunks; load via `AreaLoader` with non-ticking level-33 tickets, reuse `ScarQueue`, let vanilla
  save; every plan, even empty, saves `CHUNK_SCAR`; never edit region files directly.
- Layout off-thread in circular order, consumed by a durable index; never row by row (seam, near chunks late). `radial`
  names the cursor format; an older cursor restarts at zero keeping pending positions; never overwrite a pending entry
  or ticket on revisit. Ready entries load in `SETTLE_ORDER` tiles so held loads share light neighbours
  (`RuinSettleOrderTest`); keeping settled chunks loaded longer cost `processUnloads` and halved progress: not kept.
- Admission window (`SettleWindow`) grows with spare lane time and external MSPT, shrinks under pressure, no fixed ticket
  ceiling; every non-memory admission also waits `ChunkLoadPace`. Entries are filed by what they wait for and only
  movable ones visited (visiting all costs the server: `nuke_settle_visits`).
- Runs on the nuclear clock after player ruins, preparation and fallout; blocked while any dimension works out a coming strike's ruins
  (`NuclearPrep.preparing`), never by one whose ruins are ready (an ICBM waits on its pad for up to an hour) nor by a detonation's own zone behind the wave (`settlementRunsBesideZoneBehindTheWave`).
  Durable marks (`RuinContext.durableBytes`) and kept old blocks (`KEPT_CAP`) are excluded from `PLANS_CAP` checks
  (`NuclearWorld.workingRuinBytes`), else a whole-map pass stops for good (`durableMarksLeaveSettlementRoom`,
  `nuke_settle_kept`). Heap pressure and retained ruin data plus live-worker buffers at half `PLANS_CAP` limit admission
  (the rest is for player windows); plan memory limits roots (held work drains when it falls). Count live pool threads,
  not cores (idle threads expire after 30 s; a per-core estimate stops a 48-core server forever).
- Under low headroom evict cold re-readable snapshots LRU (active and awaiting windows protected), keeping changed-block
  deltas and pre-wave shadow heights (`nuke_settle_cache`). Editor maps prime missing-heightmap snapshots per request
  in whole batches (partial ones livelock: `nuke_settle_window`). Preparation gating is separate from headroom: a launch
  must not evict a healthy cache. An idle context is evicted normally; a long pass resumes. Held and reading entries
  advance before the trim, which visits ≤ `TRIM_VISITS` snapshots a tick across contexts in rotation (visiting all
  takes the lane and held chunks outstay the hold limit).
- An applied chunk keeps only its old blocks (`RuinPlan.oldBlocks`) for neighbours until every chunk of its 5×5 square
  stands or will never be visited (`RuinContext.finished`, `never`, `settledBefore`). Header-skipped chunks call
  `neverPlanned` (neighbours only, not recorded in `stood`, none while the chunk has a window or plan in progress: the
  zone behind the wave may be planning it). Holes in `stood` (empty plans, absent chunks, restart ring, zone edge) would
  otherwise pin neighbours' blocks forever. Kept blocks are not working memory (counted against admission they stop the pass);
  `NuclearWorld.trimKept` holds them ≤ `KEPT_CAP` per level, oldest and finished first; a later neighbour then reads the
  ruined chunk as its original world, as after a restart (`nuke_settle_empty`, `nuke_settle_resume`).
- Overlapping zones load each chunk once per pass (holding until every detonation's ruins stand halved throughput).
  A held chunk waiting for neighbours takes `ScarQueue.holdForTile` within `tileHoldsLeft`; a job born under another
  scar's ticket has `mayHold=false` (`nuke_settle_neighbours`).
- `RuinProgress` saves cursor and unconfirmed positions; confirm a chunk only after an async storage read sees its scar;
  a restart retries them even behind the cursor. Shutdown releases settlement tickets before `StopDrain`; storage reads
  return only detached headers.
- A pass always ends: a chunk that cannot be read, does not finish under its ticket, whose ruins throw (`ScarQueue.queued`: no job left) or were lost by the storage (`Entry.written`: a read begun
  after the game's save shows no scar) starts over after a growing pause and is given up after `TRIES`, out of `pending` for good; loaded or made anew
  later it gets its ruins on load. A failed write does not stop the layout; a failed layout starts the pass again after `LAYOUT_RETRY`
  (`nuke_settle_unwritable`, `_unreadable`, `_lost_write`, `_lost_writes`, `_throws`).
- The report line names each stall's limit (`NuclearWorld.workingReport`). Progress (`NuclearWorld.settling`) feeds
  `/incoming status` and the clear report; completion posts `NuclearRuinsSettledEvent`.
- A finished plan of a chunk that dropped below full loading is parked (`ScarQueue.work`), never left a task: `RuinContext.takesTask` counts it,
  and a view's edge of such chunks stopped the pass for as long as the player stood still (`nuke_memory_view_edge`).
- What a burst held is let go: after the settling (its context `RUINS_IDLE` later), after a clear, with the server's stop (`nuke_memory_*`). A
  wait at the world's edge is no use of a context (`ScarQueue.waitNeighbours`), else one chunk keeps the zone's data for hours.
- Tests: `nuke_settle_*`, `RuinSettleTest`. Benches log `SETTLESCALE`/`SETTLESERIES`, run alone on the dedicated-server
  tick loop `gametest/RealTicks` (`nuke_settle_scale`, `_dense`, `_scale4`, `_resume_dense`, `_series`); measure dense
  city, where plans are largest.
