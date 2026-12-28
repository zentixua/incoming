---
paths:
  - "mod/src/main/java/ua/zentix/incoming/claim/**"
  - "mod/src/main/java/ua/zentix/incoming/api/ClaimQuery.java"
  - "mod/src/devtest/java/ua/zentix/incoming/gametest/{ClaimGameTests,FtbChunksGameTests}.java"
---

# Claim protection (`claim/`)

## Design
- One mechanism for every Incoming block write outside a real charge's own vanilla explosion list: candidate
  `ExplosionEvent.Detonate` batches on `api/ClaimQuery` (never finalized, no packet). Open Parties and Claims and FTB
  Chunks (ignores sourceless explosions unless `protect_unknown_explosions`, default true) answer without compat code;
  any other `Detonate` filter is asked too. FTB Chunks decides by the claim's `allow_explosions` alone, never
  by who: its own players and fake players are refused like strangers. So only what an explosion does is asked: a player's hit on a wreck is not
  (a claim mod cancels a stranger's `AttackEntityEvent`). No custom event, no OPAC `onPosAffectedByAnotherPos`.
- `Claims.offer` batches by `BATCH` (OPAC removes via the iterator, n² for a fully protected batch); positions in
  unready chunks are refused unasked.
- `StrikeClaims`: the real charge keeps its own `Start` veto (follow-ups run only if `happened()`); its real `Detonate` list is diffed and a chunk with any removed position is denied to every later
  writer of the strike; other writers ask as the strike's explosion. The libraries ask by
  `StrikeWiring.question` (`Consequences`): the same `ClaimQuery`, its source a stand-in of the projectile's type, for
  falls and fires outlive the projectile and a restart. One strike must never be asked about in two names: some claim
  mods let through what has no source.
- `NuclearClaims` (saved): denied chunks per detonation, never lifted. Any refusal at any position a chunk's ruin write
  changes (`RuinPlan.writes`) denies the whole chunk (its ruins are one result). A chunk not in memory gets only its
  stored answer.
- `BlockGate` is a writer's view; `CraterJob.digColumn` keeps a refused block with the column under it (no floor
  glazing, no partial-depth mark).

## Writers (covered unless excluded)
- Conventional: all the libraries write (`BlockWriter`: wave, crater, glass, falls and landings), `Craters.light`,
  fires (`Fires`), `FragmentStrike.applyBlocks`, `BunkerBusterEntity.carve`, `DebrisEntity.place`.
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
- Ask a portion at once (`Writes`, `BlockGate.filter`): each event runs every listener. Fireball cells ask one position
  at a time, bounded by their unit.
- Denied chunks are still planned in the background and dropped at `ScarQueue.claimed`: bounded waste.
- Our own `Detonate` listeners must skip `OwnExplosions.question` (`Blackouts.onExplosion`).
- A LOD copy of a disk-only chunk cannot be asked: it shows ruins unless already denied; the world write asks on load.
- `ClaimGameTests` (`claim_*`) cover every weapon beside a claim edge, follow-ups, query side effects, nuclear denial
  per detonation and across save/load, and the query centre.
- `FtbChunksGameTests` (`ftb_*`): the same against FTB Chunks itself, not in the everyday run, half a minute:
  `./gradlew runGameTestServer -PwithFtbChunks '-PgametestOnly=ftb_.*'`. `-PwithFtbChunks` puts it beside the mod in `runServer` too
  (real flights, restarts, far ruins: orders by `/incoming`, claims by `/ftbchunks admin claim_as <server team> 0 <x> <z> <dimension>`, then compare
  region files; player teams have no claims to give until a player was online).
- A nuclear question has no source: with `protect_unknown_explosions` off FTB Chunks lets the nuke into claims, conventional strikes not.
