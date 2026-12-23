---
paths:
  - "mod/src/main/java/ua/zentix/incoming/claim/**"
  - "mod/src/main/java/ua/zentix/incoming/api/ClaimQuery.java"
  - "mod/src/devtest/java/ua/zentix/incoming/gametest/ClaimGameTests.java"
---

# Claim protection (`claim/`)

## Design
- One mechanism for every Incoming block write outside a real charge's own vanilla explosion list: candidate
  `ExplosionEvent.Detonate` batches on `api/ClaimQuery` (never finalized, no packet). Open Parties and Claims and FTB
  Chunks (ignores sourceless explosions unless `protect_unknown_explosions`, default true) answer without compat code;
  any other `Detonate` filter is asked too. No custom event, no OPAC `onPosAffectedByAnotherPos`.
- `Claims.offer` batches by `BATCH` (OPAC removes via the iterator, n² for a fully protected batch); positions in
  unready chunks are refused unasked.
- `StrikeClaims`: the real charge keeps its own `Start` veto (follow-ups, `Shatter.step` included, run only if
  `happened()`); its real `Detonate` list is diffed and a chunk with any removed position is denied to every later
  writer of the strike; other writers ask as the strike's explosion (`StagedExplosion.attributed`).
- `NuclearClaims` (saved): denied chunks per detonation, never lifted. Any refusal at any position a chunk's ruin write
  changes (`RuinPlan.writes`) denies the whole chunk (its ruins are one result). A chunk not in memory gets only its
  stored answer.
- `BlockGate` is a writer's view; `CraterJob.digColumn` keeps a refused block with the column under it (no floor
  glazing, no partial-depth mark).

## Writers (covered unless excluded)
- Conventional: charge blocks and fire, `CraterJob.digColumn`, `Shatter.nextPortion`, `Craters.light`,
  fires (`Fires`, asked for the owner), `FragmentStrike.applyBlocks`, `BunkerBusterEntity.carve`, `Warheads.BunkerBlast`, `StrikeCollapse`
  (bearing and landing; live rubble `disableDrop` where its rest is refused), `DebrisEntity.place`.
- Nuclear: `FlashScorch.place`, `FlashShadows.flush`, ruins `ScarQueue.claimed` (denied → `RuinPlan.EMPTY`, which also
  puts out layer fire), `ScarQueue.placeLog`, `CraterJob.dig`, LOD copies by stored denial (`NuclearPrep.arrivedPlan`,
  `FarLods`, `FrontLods.start`).
- Excluded: grid outages and lamp twins (no damage); `CraterFalls` on its own support (after an asked removal); vanilla
  explosions fire their own events; later vanilla fire spread.

## Pitfalls
- Never post a query for a chunk not in memory or off the server thread.
- Never centre a query where the world around it is not in memory: listeners read near `center()` (Create Diesel
  Generators reads fluid within 2 blocks, no load check, and removes fuel there as if exploded). Nuclear queries centre
  in the asked chunk's middle, in air (`NuclearClaims.query`); `ClaimQuery.at` moves others into their first ready
  chunk (GameTest `claim_review_centre`).
- Ask a portion at once (`Writes`, `BlockGate.filter`): each event runs every listener. Glass, fireball cells and direct
  rubble landings ask one position at a time, bounded by their unit.
- A strike area without a charge (`Warheads.testCollapse`) asks sourceless; every play path has a charge or entity.
- Denied chunks are still planned in the background and dropped at `ScarQueue.claimed`: bounded waste.
- Our own `Detonate` listeners must skip `ClaimQuery` (`Blackouts.onExplosion`); `StagedExplosion.CHARGES`/`RULES` never
  hold one.
- A LOD copy of a disk-only chunk cannot be asked: it shows ruins unless already denied; the world write asks on load.
- `ClaimGameTests` (`claim_*`) cover every weapon beside a claim edge, follow-ups, query side effects, nuclear denial
  per detonation and across save/load, and the query centre.
