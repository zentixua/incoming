---
paths:
  - "mod/src/main/java/ua/zentix/incoming/strike/**"
  - "mod/src/main/java/ua/zentix/incoming/target/**"
  - "mod/src/main/java/ua/zentix/incoming/net/{C2S,S2C}.java"
  - "mod/src/test/java/ua/zentix/incoming/strike/**"
---

# Orders, launch, targets (`strike/`, `target/`)

Advancements and statistics: `progress.md`. Every friend-or-foe test asks `Sides` (`sides.md`).

## Orders and payment
- A client packet's sender comes from `ServerActions.sender` (still in the game) or `living` (alive too): a packet read before a disconnect runs after the player was
  saved. What the same packet asks again must cost nothing (`PickHints`). A limit per player is kept by player, not in state the client can make anew (`ClientPacketGameTests`).
- `ServerActions.rules` = an order under player rules (every remote, operators' too). Every refusal speaks through
  `ServerActions.refuse` (`RefusalChannelTest`); every key named in code exists in both lang files (`LangTest`).
- `Munitions`: non-creative `rules` orders are paid in full when issued (a nuclear warhead on a carrier costs an extra
  `nuclear_warhead`). Short stock refuses, never truncates. Failed (also throwing) launches refund; a cancelled salvo
  refunds unfired rounds to the online owner (full inventory: at feet; dead: at death place); offline: log line only.
- `NuclearKeys`: a nuclear `rules` order from a non-trusted player (`ops_only = false`) waits for a second key from
  another player (alone online needs none; expiry refunds). The ICBM flies at least `MIN_WARNING`. Nuclear
  cancel/retarget only `trusted`. Orders live unsaved in `StrikeWorld` and count toward `max_active_per_player`; nuclear
  cancel, server stop or the player's exit before the key removes and refunds them.
- `SalvoData` (SavedData) is removed only by `cancel(world, owner, online players)`, completion or tick error, all
  refunding through one `refund`; online players are a parameter (GameTest `FakePlayer` is not in the list); the saved
  `seed` gives each round a lane (`WeaponSpec.Lanes.offset`), so a salvo flies as a wave.
- `WeaponSpec`: `Airframe` holds game flight values (not physical), `article` (`strike/Article`) real data sourced in
  the spec javadoc. `cruiseSpeed()/diveSpeed()/cruiseHeight()` blend by
  `FlightScale` (exact game values at 0 and before settings load); speed-derived lengths scale by `Airframe.stretch`;
  raw `game*` only where game scale is meant (`BomberEntity.releaseLine`). No weapon `switch` outside command-name
  parsing. `WeaponSpecTest`.
- `ImpactCost` logs slow impacts and strike summaries for `tools/logscan.py`.
- What is in flight is asked of `StrikeWorld.projectiles` (kept as they join), never looked for among a world's entities: tens of thousands of items
  may lie there. Orders come in through `ServerActions` (`nuke now`, which has no flight, straight to `Orders`), a round leaves by `StrikeService.launch(Shot)`
  or `launchIcbm`, strikes are stopped by `StandDown`.
- `/incoming`: branches that repeat under many targets are built once (`IncomingCommand.Tails`) and find their order in the parsed context; the tree goes to
  every joining player. One argument type object for many separate nodes is no way out: their hashes collide and copying the tree takes 60 ms.

## Chunks and far flights
- `ChunkTickets`/`FlightTickets` (own `TicketType`s): projectile chunks only when ready; the target area loads early in
  background and ticks only for the last `AREA_TICK_LEAD` ticks (Lancet: whole circle). A missile also holds its last
  route blocks entity-ticking (`approach`) when a player is at the target, so it is visible even under short simulation
  distance; salvos share strip areas (`holdApproach`); all strips together are capped per world (`approachCap`: one salvo's whole fan, heading scatter
  `SalvoData.HEADING_SCATTER` plus lanes, `ApproachCapTest`). Once the route is flown a strip moves onto the final
  straight (`Route.lineStart`): a salvo round turning onto the aim arrives off the line it was given.
  `AreaLoader`, `ArrivalTickets`: `server-chunks.md`. `VirtualFlights`: `entity.md`.
- `FarFlights`: tracks of projectiles absent as entities, audible to `Hearing.audible` (`base/api/sound/Propagation`; the same number gives
  client volume; obstruction is client-only) and visible to `visibility.far_range` nearest first;
  `FarFlight.ground` under a burning booster feeds the launch cloud.
- Cloud events (`S2C.Blast`, bomb entry, vent, collapse, SAM burst) all go through `StrikeClouds.send`
  (`docs/design/time.md` rule 10): kept with time, counted jumps, world air and pre-crater ground in a non-persistent
  attachment, pruned at `CloudModel.LIFE_MAX` (a counted jump clears them, restart drops them). `S2C.StrikeClouds`
  resyncs clouds and burning craters on login, dimension change, respawn and periodically, to `far_range` or
  quiet-night audibility (`HearingModel.audibleRangeM`, capped), whichever is farther.

## Launch site (`LaunchSite`)
- A guided weapon without a rack (Kh-101) is air-launched: always from afar, no site search; an ordered place only gives its side and entry line.
- A launcher near the player or at a firing post (`LaunchSite.Post`): `/incoming salvo … from x z` (operator) or the
  remote map (`C2S.Fire.from`: `NuclearKeys.trusted`, `launchSiteProblem`; absent with linked launchers).
- The Shahed/missile sector must be clear from every rack slot until fuze arming under `LaunchProfile.boost` (shared
  with the projectile, `clearAhead`), else it crashes unarmed; after arming, terrain along the heading must stay below
  the climb law (`Autopilot.climbOver`). Else the other side or a rack turn. One choice checks at most
  `LaunchSite.Budget` cells, else distant approach.
- Map points may be water/forest/slope: exact position, then the nearest valid site within `PLACE_AREA`, step 2,
  nearest first (`LaunchSite.nearest`); a blocked-sector site blocks its neighbours. A coarse ring search misses valid
  sites a few blocks away.
- An `ordered` launcher (NBT) faces the target, is reused by `LauncherEntity.mark` (moved too far: new launcher; no
  mark: within `PLACE_REUSE`), is outside `MAX_PER_OWNER`, stays until Cancel (owner; operator for ownerless).
- Unready site (`PLACE_REACH`): even one projectile goes through a salvo that loads the site (`LaunchPlaces`,
  `AreaLoader`, up to `LaunchPlaces.WAIT`) so the launch is seen from afar; without it the projectile starts off-world
  already cruising. Timeout/no site: off-world from the ordered place. B-2 takes only the approach heading
  (`LaunchPlaces.fromPad`); the ICBM boosts at the chosen ground site with the same wait. Origin `LaunchOrigin`
  (place or fixed launcher, `launcher.md`).

## Targets (`target/`)
- `Target.Ground` (`at x z`): height from a ready chunk (canopy included), else the client hint `C2S.AimHint.mapSurface`,
  else `Terrain.estimate` (generator: under roofs in saved cities, world bottom in upgraded 1.17 worlds). MLRS fixes to
  surface when the chunk is ready, B-2 at release. `at x y z` is exact (`ServerActions.groundAim`). A salvo `around` a
  ground center: the first round decides `aloft` (unready = ground) for the whole salvo, else it splits when the area
  loads or early impacts open air under the center.
- `Target.Sighted`: `resolve` returns only the last seen place, so salvos do not follow; `TargetTracker` moves it only
  while `inSight`, never losing the target.
- `Sight` never loads: `ClipContext.Block.VISUAL` (glass transparent), unready chunk = unseen, entities only within
  vanilla send range.
- `Sightings` (per side, non-persistent): each player marks hostile players and Sable craft in a cone through own eyes
  and own projectile camera (one a mate has seen in the same scan is not looked for again); sensors use `Sightings.spot`; memory `sight_memory`. Map `mapPlayers`: friendlies always,
  hostiles at last seen place with age; without `sight_rules` all players.
- Rules apply to remote, binoculars, map, projectile camera, and commands without operator permission
  (`IncomingCommand.rules`); console, command blocks, `dispatch`, bench bypass. Under rules: within `map_range`;
  `ServerActions.sighted` allows a hostile player/ridden entity/craft only if the shooter sees it now
  (`Sightings.sees`/`seesCraft`, camera `CameraLink.aims`) or the side saw it just now (`Sightings.CURRENT`); seen
  earlier: last seen place (`Target.Point`); else `incoming.target.unseen`. Without rules: `OfEntity`/`OfSubLevel`.
- `WeaponSpec.Tracking`: `CAMERA` (Shahed/Lancet) follows the target only while held in this projectile's camera frame
  (`CameraLink`: fresh `C2S.CameraView`, cone, `REACH`, `Sight.clear`, craft via `SubLevels.visibleFrom`; one view, one
  guided projectile per player), else last seen place; `POINT` flies to the order place.

## Order lifecycle (`ua.zentix.incoming.api`, `strike/Orders`)
- Every entry is admitted by `Orders.admit` after our checks, before payment: `Request` → one `Rejected`/`Accepted`,
  posted at once (the next order must see the last `Accepted`). Each entry starts with `Orders.elsewhere` (off thread or
  inside a `Request` listener: rerun later with all checks and a live player, `ServerActions.live`).
- Round, detonation and grid events go to one server-wide queue (`Orders.queue`, overworld `StrikeWorld`), delivered at
  world/server-tick end and last in `onServerStopping`. Synchronous posts let listeners clear inside our loops (double
  endings, `ConcurrentModificationException`) and reorder Released/Ended; per-world queues misorder rounds changing
  dimension.
- Each admitted round ends exactly once. `RoundRef` is saved on its carrier (projectile NBT `round`,
  `ScheduledStrike.round`, `SalvoData`). Form changes hand it on (`park`, B-2 → bomb); terminal paths call `endRound`
  before `discard`; any other destroying removal ends it failed in `StrikeProjectile.remove`; unreleased rounds end
  where their carrier settles (`SalvoData.settle`, `NuclearKeys.end`, `ServerActions.launch`). `OrderEventGameTests`.
- Status reads rounds where they live, never a parallel registry (carriers, `Orders.carrierPending`,
  `VirtualFlights.inFlight`), plus impact work: conventional `ImpactWork` (a new impact job must retain the round's
  `BlastArea`, a throwing setup releases its holder), nuclear `NuclearEvents.Impact` (kept while `frontBusy` or
  `craterDigging`). Unfinished = Accepted until Ended, plus impact work. Tags are world-wide on `RoundRef`; `clear tag`
  follows `clear`'s owner rules, leaves launchers (`LauncherEntity.serves`), removes the ICBM of a cancelled strike and
  sends clients only what is gone (`S2C.Cleared`, `S2C.NukeCancelled`: a full `NukeSync` restarts live detonations).
  `OrderStatus*Test(s)`, `Tagged*Test`.

## Owner identity (`strike/StrikeOwner`)
- Attribution is the owner UUID on every carrier (orders, `RoundRef`, projectile NBT, `ScheduledStrike`,
  `NuclearEvents.Impact`, `DebrisEntity`, `BURN_SHOCK_OWNER`) and api events, online or not. The attacker is resolved at
  each hit with `StrikeOwner.online` (any level; offline/fake: null; dead before respawn: credited). Never
  `level.getPlayerByUUID`.
- Every strike `hurt` goes through `StrikeOwner.hurt`: an attacker in another level is not set as revenge target
  (vanilla goals compare raw coordinates across levels); kill credit stays. Vanilla-explosion paths skip it.
- Attacker: blast, shockwave, kinetic, fragments, debris (wreck pieces carry the downed round's owner), nuclear wave,
  light, prompt radiation, burn shock. None: radiation sickness, fallout, rain, `LateExposure`, the wave's craft blasts,
  spreading fire, crash before arming. Burn shock drops an attacker the damage rules now refuse.
- `ClaimQuery` direct source is the projectile, never the owner; a nuclear one's is a stand-in of the ICBM (`claims.md`). `OwnerGameTests`.

## Authorization (`strike/Authority`)
- One policy for every entry, key turn, linking and second key: `check(Action, Actor)` → null or `Denial`. Rights are
  `PermissionNode`s; default resolvers are the config switches; default refusal lines are the switches' own, a foreign
  handler's say only what is refused (`Denial.byDefault`). Trust (second key, warning, nuclear abort/retarget, map
  launch site) is never a node: `NuclearKeys.trusted`.
- Actor = who gave the order (also via `/execute as`). Console, command blocks, ownerless launchers ask nothing, except
  a flying nuclear order always asks its player (`nuclearRefusal`); `nuke now` asks only a typing player, re-read by UUID
  after deferral and still operator. A key wait re-asks rights at key turn; an armed order rechecks the nuclear flag
  before release (a paid order of an offline owner waits: refunds reach only online inventories). Offline owners: never
  `PermissionAPI.getOfflinePermission`, nothing cached from their visit. `AuthorityTest`, `Permission*GameTests` (one
  batch per probe: handlers are server-wide).
- Nuclear permission (Artem): `nuclear.ops_only` = operators and the world host (`NuclearKeys.trusted`: single-player or
  LAN host, cheats on or off). Review and launch share `ServerActions.nuclearRefusal` (`NuclearRefusalTest`).
- ICBM preparation (`LaunchPreparation`, not physical): the order puts the strike into `NuclearEvents.scheduled` at once
  with `launchTime = now + prep`, so `NuclearPrep` plans ruins from the order (`MAX_LEAD` before the burst at most); `ScheduledStrike.preparation` is present
  until `NuclearStrikes.liftOff` (missile, `Orders.released`, notices to others). Until then only the owner is warned, the
  owner's recall cancels it with a refund (`standDown`), and it counts as an active strike. The payer moves to the strike
  after the launch call (`NuclearStrikes.preparing`). `IncomingConfig` flight time never includes it. `LaunchPreparationGameTests`.
- `NuclearReview` (unpaid) is player state, not a `NuclearKeys` order: global abort invalidates it server-side before
  sending cancel; `LivingDeathEvent` invalidates it (respawn attachment loss is not that). Disclosure is stricter than
  launch permission: map exclusions apply to teammates and without `sight_rules`; unseen hostiles show the remembered
  position, also during the `Sightings.CURRENT` grace. `NuclearReviewSafetyGameTests`.

## World rules (`command/RuleCommand`)
- `/incoming rule` exposes only keys whose change reaches just later orders: the world-changing `StrikeRules` are
  captured on `Order` and carried on `RoundRef.rules` (saved; `SalvoData` too) into `BlastArea.rules()`,
  `DebrisEntity.under`, `Warheads.rulesOf`, `NuclearWarhead` blackout. Block-changing code never
  reads those from `IncomingConfig` (orderless work: `StrikeRules.live()` when its area opens).
  `StrikeProjectile.orderRules` is separate from the round (a B-2 hands the round to the bomb and can still be shot
  down). Other keys are read at admission only, except re-asks before a nuclear release. A new key needs the same proof.
  Limit: FML reloads the file 500 ms after a write and swaps values without a lock we can take; a set inside that swap
  reverts until its own write reloads. `RuleGameTests`, `StrikeRulesTest`.
- `world.early_warning` gates automatic sirens and nuclear launch/target notices; off, warning records are owner-only
  with alarm false (resync too); `NukeApproach` and sensor tracks remain. `ServerConfigMigration` copies legacy
  `world.siren` before spec correction drops it (an explicit new key wins).
