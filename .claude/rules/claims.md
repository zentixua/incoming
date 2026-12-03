---
paths:
  - "mod/src/main/java/ua/zentix/incoming/claim/**"
  - "mod/src/main/java/ua/zentix/incoming/api/ClaimQuery.java"
  - "mod/src/devtest/java/ua/zentix/incoming/gametest/ClaimGameTests.java"
---

# Claim protection (`claim/`)

## Structure
- One mechanism for every Incoming block write outside a real charge's own vanilla explosion list: candidate
  `ExplosionEvent.Detonate` batches on `api/ClaimQuery` (zero radius, no entities, `DESTROY_WITH_DECAY`, silent, no
  particles; never finalized, no packet). Open Parties and Claims (`ChunkProtection.onExplosionDetonate`: per-position
  lookup cached per claim, `block == null`, no world read) and FTB Chunks (`FTBChunks.explosionDetonate`: per
  `ChunkDimPos`, ignores sourceless explosions unless `protect_unknown_explosions`, default true) answer without compat
  code; any other `Detonate` filter is asked at every position. No custom event, no OPAC `onPosAffectedByAnotherPos`.
- `Claims.offer`: batches of `BATCH` 1024 (OPAC removes via the iterator, n²/2 moves for a fully protected batch);
  positions in unready chunks (`Terrain.ready`) are refused unasked; `counters`/`drain` for logs and tests.
- `StrikeClaims` (`BlastArea.claims`, in memory): the real charge keeps its own `Start` veto (follow-ups, `Shatter.step`
  included, run only if `happened()`); its real `Detonate` list is diffed (`StagedExplosion.denied`; craft path via
  `Warheads.onDetonateFirst` HIGHEST + `onDetonate` LOWEST) and a chunk with any removed position is denied to every
  later writer of the strike; other writers ask at their own positions as the strike's explosion
  (`StagedExplosion.attributed`).
- `NuclearClaims` (SavedData `incoming_nuclear_claims`): denied chunks per detonation id, never lifted. A chunk is asked
  at every position its write changes (`RuinPlan.writes`: cells, fires, one per scorched biome cell, charred faces);
  any refusal denies the whole chunk for that detonation (its ruins are one result). A chunk not in memory gets only
  its stored answer; records of detonations `NuclearEvents` dropped are pruned at the next denial.
- `BlockGate`: a writer's view (`StrikeClaims`, `NuclearClaims.gate`, `ALL` in tests); `CraterJob.digColumn` asks a
  column at once and keeps a refused block with the column under it (no floor glazing, no partial-depth mark).

## Writers (covered unless excluded)
- Conventional: charge blocks and fire (native `Detonate`); `Craters.dig` → `CraterJob.digColumn` with `SurfaceDamage`;
  glass `Shatter.nextPortion`; fireball `Craters.light`; `FuelFires.pour` (relights only poured cells);
  `FragmentStrike.applyBlocks`; bomb bore `BunkerBusterEntity.carve` and `Warheads.BunkerBlast`; collapse
  (`StrikeCollapse.protectedBearing`, also honours the strike's denied chunks), `StrikeCollapse.land`, live rubble
  (`disableDrop` where its predicted rest is refused); `DebrisEntity.place`.
- Nuclear: `FlashScorch.place`, `FlashShadows.flush`, ruins `ScarQueue.claimed` (live, behind the wave, settlement,
  on-load; denied → `RuinPlan.EMPTY`, which also puts out layer fire), `ScarQueue.placeLog`, `CraterJob.dig`, LOD
  copies by stored denial (`NuclearPrep.arrivedPlan` EMPTY, `FarLods` scorch ring and `FrontLods.start` skip).
- Excluded: grid outages and lamp twins (no damage); `CraterFalls` falling sand on its own support (after an asked
  removal); vanilla explosions (craft and plot-grid blasts, nuclear front on craft) fire their own events; later
  vanilla fire spread.

## Pitfalls
- Never post a query for a chunk not in memory or off the server thread.
- Never centre a query where the world around it is not in memory: listeners read near `center()` (Create Diesel
  Generators 1.3.15 reads `getFluidState` within 2 blocks on every `Detonate`, no load check), a synchronous load on
  the tick. Nuclear queries centre in the asked chunk's middle, under the build limit, in air
  (`NuclearClaims.query`); `Claims.offer` moves others to the middle of their first ready chunk (`ClaimQuery.at`;
  GameTest `claim_review_centre`). Such a listener also treats each query as an explosion near its centre (CDG
  removes fuel there): choose centres with that in mind.
- Ask a portion at once (`Writes`, `BlockGate.filter`): each event runs every listener. Glass (32 panes a unit),
  fireball cells and direct rubble landings ask one position at a time, bounded by their unit.
- A strike area without a charge (`Warheads.testCollapse`) asks sourceless: FTB Chunks with
  `protect_unknown_explosions` off would not protect. Every play path has a charge or entity as source.
- Already denied chunks are still planned in the background and dropped at `ScarQueue.claimed`: bounded waste.
- Our own `Detonate` listeners must skip `ClaimQuery` (`Blackouts.onExplosion`); `CHARGES`/`RULES` never hold one.
- A LOD copy of a disk-only chunk cannot be asked: it shows ruins unless already denied; the world write asks on load
  and the far view follows.
- `ClaimGameTests` (batches `claim_*`): every weapon, bomb and wreck beside a claim edge; cancelled `Start`; follow-ups
  asking alone; query is no explosion and loads nothing; nuclear denial stored and per detonation; claim change between
  flash and wave, save/load; query centre.
