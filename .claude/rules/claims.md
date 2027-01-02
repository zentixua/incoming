---
paths:
  - "mod/src/main/java/ua/zentix/incoming/claim/**"
  - "mod/src/main/java/ua/zentix/incoming/api/ClaimQuery.java"
  - "mod/effects/src/base/java/ua/zentix/base/inside/{Claims,ClaimQuestion,Hush,Refusals}.java"
  - "mod/src/devtest/java/ua/zentix/incoming/gametest/{ClaimGameTests,ClaimModsGameTests,FtbChunksGameTests}.java"
---

# Claim protection (`claim/`)

## Design
- One mechanism for every Incoming block write outside a real charge's own vanilla explosion list: candidate
  `ExplosionEvent.Detonate` batches on `api/ClaimQuery` (never finalized, no packet). Open Parties and Claims and FTB
  Chunks (ignores sourceless explosions unless `protect_unknown_explosions`, default true) answer without compat code;
  any other `Detonate` filter is asked too. FTB Chunks decides by the claim's `allow_explosions` alone, never
  by who: its own players and fake players are refused like strangers. So only what an explosion does is asked: a player's hit on a wreck is not
  (a claim mod cancels a stranger's `AttackEntityEvent`). No custom event, no OPAC `onPosAffectedByAnotherPos`.
- Every question goes out by `ClaimAsk.ask` alone, says `KEEP` and has no radius. Of ten claim mods read none spares `KEEP`
  (Open Parties and Claims spares only `TRIGGER_BLOCK`); mods that throw or drop blocks leave it alone. For those that
  look at neither (Shrapnel Explosions) `Hush` keeps a listener's entities, sounds, explosions and block changes out of the world while it is asked.
  What the game does to a new chunk that becomes ready meanwhile (its animals, fences, water) is let through (`Hush.aside`): it is done once only.
  Out of its reach: particles and packets, direct harm, a mod's own data (ShieldGrid's shields wear by questions), work put off to a later tick. Do not move the centre of a strike's question away from the strike: a shield mod
  finds its shields round it.
- `Claims.offer` batches by `BATCH` (OPAC removes via the iterator, n² for a fully protected batch); positions in
  unready chunks are refused unasked.
- The real charge keeps its own `Start` veto (follow-ups run only if `happened()`) and posts its own `Detonate` list after our question
  (`Blasts.told`): a mod may answer only there. A position it takes out and leaves standing (a mod that throws blocks itself has removed them) closes the chunk to every writer of the event
  (`base/inside/Refusals`, by `Cause.event`): each wall, pane and fire has a writer of its own. A refused question stays with the writer that asked: an ordinary fire has one
  id for good, and closed by it a chunk would stay shut until the server stops. Known limits: a round whose rubble joins a running fall of another (`Wreck.takes`) writes in that one's name; rubble that an unload cut short goes on as an event of its own (`Aloft`). Incoming's writers beside the libraries (`StrikeClaims`)
  look there first and then ask as the strike's explosion. A clod or a wreck part looks there too, then asks where it lands in its own name (it outlives its strike). The libraries ask by
  `StrikeWiring.question` (`Consequences`): the same `ClaimQuery`, its source a stand-in of the projectile's type, for
  falls and fires outlive the projectile and a restart. One strike must never be asked about in two names: some claim
  mods let through what has no source.
- A refused question holds for the place asked about (`base/inside/Claims`), never for its chunk: some claims end in the middle of one. Of several charges that take a building together a block stays only if all
  that did a good part of it are refused (`laws/run/Buildings.refused`), and goes in the name of one that is not.
- `NuclearClaims` (saved): denied chunks per detonation, never lifted. Any refusal at any position a chunk's ruin write
  changes (`RuinPlan.writes`) denies the whole chunk (its ruins are one result). A chunk not in memory gets only its
  stored answer.
- `BlockGate` is a writer's view. The crater asks about all it changes in a chunk at once, as ruins do.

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
- Ask a portion at once (`BlockGate.filter`): each event runs every listener. A library's writer keeps what it was allowed for the same tick
  and no longer: a claim made in flight holds from the next tick on.
- Denied chunks are still planned in the background and dropped at `ScarQueue.claimed`: bounded waste.
- Our own `Detonate` listeners must skip `OwnExplosions.question` (`Blackouts.onExplosion`).
- A LOD copy of a disk-only chunk cannot be asked: it shows ruins unless already denied; the world write asks on load, and a refusal sends the chunk as it stands
  (`ScarQueue.claimed`).
- `ClaimGameTests` (`claim_*`) cover every weapon beside a claim edge, follow-ups, a charge refused only in its own list, query side effects, nuclear denial
  per detonation and across save/load, and the query centre.
- `FtbChunksGameTests` (`ftb_*`): the same against FTB Chunks itself, not in the everyday run, half a minute:
  `./gradlew runGameTestServer -PwithFtbChunks '-PgametestOnly=ftb_.*'`. `-PwithFtbChunks` puts it beside the mod in `runServer` too
  (real flights, restarts, far ruins: orders by `/incoming`, claims by `/ftbchunks admin claim_as <server team> 0 <x> <z> <dimension>`, then compare
  region files; player teams have no claims to give until a player was online).
- `ClaimModsGameTests` (`claimmods_*`): missile, fire, nuke and TNT beside a claim mod or a mod that answers explosions, and how often each was asked
  (`CLAIMMODS` in the log): `-PworldMods -PgametestBeside=opac` (or `flan`, `claim`, `shrapnel`, `explosionoverhaul`, `tntlogic`; `-PwithFtbChunks`), each run in a
  `-PgametestDir=run/<name>` of its own.
- A nuclear question names a stand-in of the ICBM, given by `ClaimQuery` itself so that whoever asks for the detonation asks alike: FTB Chunks with
  `protect_unknown_explosions` off lets through what has no source.
- "Explosion Overhaul: A new level of destruction" (0.x, the id `explosionoverhaul` it shares with another mod) empties the list of every explosion: all
  reads as protected, fires and the nuke change nothing beside it.
