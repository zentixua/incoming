---
paths:
  - "mod/src/main/java/ua/zentix/incoming/strike/**"
  - "mod/src/main/java/ua/zentix/incoming/target/**"
  - "mod/src/main/java/ua/zentix/incoming/net/**"
  - "mod/src/main/java/ua/zentix/incoming/progress/**"
  - "mod/src/test/java/ua/zentix/incoming/strike/**"
---

# Orders, launch, targets (`strike/`, `target/`)

## Structure
- `ServerActions`: remote packets, permissions, cancel; `rules` = order under player rules (every remote, operators'
  too, non-operator commands). Every refusal speaks through `ServerActions.refuse` (red action bar,
  `RefusalChannelTest`); every key named in code exists in both lang files (`LangTest`).
- `Munitions`: non-creative `rules` orders are paid in full when issued, one `WeaponSpec.munition` per projectile (Grad:
  one round from a pack, opened-pack component `incoming:rounds`; a nuclear warhead on a carrier costs an extra
  `nuclear_warhead`). Short stock refuses, never truncates. Failed (also throwing) launches refund; a cancelled salvo
  refunds unfired rounds to the online owner (full inventory: at feet; dead: at death place); offline: log line only.
- `NuclearKeys`: nuclear `rules` order from a non-trusted player (`ops_only = false`) waits for a second key
  (`C2S.NuclearKey` from another player within `second_key_distance`, during `second_key_window`; expiry refunds; alone
  online needs none). ICBM flies at least `MIN_WARNING` (90 s); a carrier launches 90 s after the target alarm. Launch
  tells everyone "Launch … detected from area X, Z" (256-block cell) plus siren. Nuclear cancel/retarget only `trusted`.
  Orders live in `StrikeWorld`, unsaved, and count toward `max_active_per_player`; nuclear cancel, server stop or the
  launcher player's exit before the key removes/refunds them.
- `SalvoData` (SavedData): removed only by `cancel(world, owner, online players)`, completion or tick error, all
  refunding through one `refund`; online players are a parameter (GameTest `FakePlayer` is not in the list); saved
  `seed` gives each round a lane (`WeaponSpec.Lanes.offset`), so a salvo flies as a wave. `StrikeWorld`: explosion
  timelines and salvos at world-tick end.
- `WeaponSpec`: `Airframe` (game flight values, not physical), `noise` (`sound/Noise`), `Signature` (`defense.md`),
  `article` (`strike/Article`: real masses, CdA/f(M), motors, envelope, warhead; sourced in spec javadoc).
  `cruiseSpeed()/diveSpeed()/cruiseHeight()` blend by `FlightScale` (exact game values at 0, the value before settings
  load); speed-derived lengths scale by `Airframe.stretch`; raw `game*` only where game scale is meant
  (`BomberEntity.releaseLine`). `*_PISTON/_TURBOFAN/_BOOSTER/_MOTOR` constants feed server, `*_NOISE` and
  `client/ClientWeaponSpec`. No weapon `switch` outside command-name parsing. `WeaponSpecTest`.
- `ChunkTickets`/`FlightTickets` (own `TicketType`s): projectile own/ahead chunks (ready only); target area loads early
  in background and ticks only for the last `AREA_TICK_LEAD` ticks (Lancet: whole circle); a missile also holds its last
  512 route blocks entity-ticking (`approach`; back from the aim along the final straight as flown,
  `Route.lineStart`: a round still turning off its scattered heading or leading a corner over 90° arrives up to 20°
  off the line from its last route point or from where it is) when a player is at the target, so it is visible even under short
  simulation distance; salvos share strip areas (`holdApproach`); all strips together load ≤ `approachCap` chunks
  per world: one salvo's whole fan (its ±35° heading scatter `SalvoData.HEADING_SCATTER` plus lanes), so every round
  of a watched salvo at one point gets its strip (`ApproachCapTest`, `missileSalvoEntersWorldAtApproachEdge`); spread
  salvos, moving targets and waypoints near the aim can exceed it.
- `AreaLoader`, `ArrivalTickets`: `server-chunks.md`. `VirtualFlights`: `entity.md`.
- `ImpactCost` logs impact time: tick > 50 ms "Impacts (…)", queue > 20 ticks "N jobs queued", per `BlastArea` "Strike
  summary (…)", after 100 quiet ticks "Impact series summary (…)" (`tools/logscan.py`).
- `FarFlights`: tracks of projectiles absent as entities. Audible every 2 ticks (`Hearing.audible`: spec noise at real
  speed against octave background after open-air path, `sound/Propagation`; same number gives client volume; obstruction
  client-only; cut at `Hearing.RANGE`); visible-only every 4 ticks to `visibility.far_range` (8000 blocks, covering B-2
  at real 12 km), ≤ 64 nearest; `FarFlight.ground` under a burning booster for the launch cloud.
- Cloud events (`S2C.Blast`, bomb entry, vent, collapse, SAM burst) all go through `StrikeClouds.send`
  (`docs/design/time.md` rule 10): kept with time, counted jumps, world air and pre-crater ground in a non-persistent
  attachment, ≤ 256, pruned at `LIFE_S` = `CloudModel.LIFE_MAX` (a counted jump clears them, restart drops them).
  `S2C.StrikeClouds` resyncs clouds and `FuelFires.burning` craters on login, dimension change, respawn and at most
  every `SYNC_TICKS`, to `far_range` or quiet-night audibility (`HearingModel.audibleRangeM`, capped `FAR_RANGE_MAX`),
  whichever is farther.

## Launch site (`LaunchSite`)
- Launcher near the player or at a firing post (`LaunchSite.Post`): ordered place `/incoming salvo … from x z`
  (operator) or remote map (`C2S.Fire.from`: `NuclearKeys.trusted`, within `map_range`, `launchSiteProblem`; absent with
  linked launchers). Ground must be level, solid, open to sky, in ready chunks.
- Shahed/missile sector must be clear from every rack slot until fuze arming under `LaunchProfile.boost` (shared with
  the projectile, `clearAhead`), else it crashes unarmed ("crashed before fuze arming"); after arming, terrain along the
  heading must stay below the climb law (`Autopilot.climbOver`). Else other side or rack turn. One choice checks ≤
  `LaunchSite.Budget` cells (≈8-16 ms), else distant approach. `ABOVE_GRID` lifts sites over GameTest grid platforms.
- Map points may be water/forest/slope: exact position, then nearest valid within `PLACE_AREA` (96 blocks, step-2,
  nearest first, `LaunchSite.nearest`); a blocked-sector site blocks neighbours within 9 blocks. A coarse ring search
  misses valid sites a few blocks away and launches off-world.
- An `ordered` launcher (NBT) faces the target, is reused by `LauncherEntity.mark` (moved > 9 blocks: new launcher; no
  mark: within `PLACE_REUSE`), is outside `MAX_PER_OWNER`, stays until Cancel (owner; operator for ownerless).
- Unready site (`PLACE_REACH`): even one projectile goes through a salvo that loads the site (`LaunchPlaces`,
  `AreaLoader` while the salvo runs, ≤ `LaunchPlaces.WAIT`) so the launch is seen from afar; without it the projectile
  starts off-world already cruising and nobody sees the launch. Timeout/no site: launch off-world from the ordered
  place. B-2 takes only the approach heading (`LaunchPlaces.fromPad`); the ICBM boosts at the chosen ground site with
  the same wait. `via x z …` uses the map's `Waypoints`; origin `LaunchOrigin` (place or fixed launcher, `launcher.md`).

## Targets (`target/`)
- `Target.Ground` (map point, `at x z`): height from a ready chunk (canopy included), else the client hint
  `C2S.AimHint.mapSurface`, else `Terrain.estimate` (generator, ≥ sea level; under roofs in saved cities, world bottom
  in upgraded 1.17 worlds). MLRS fixes to surface when the chunk is ready, B-2 at release. `at x y z` is exact
  (`ServerActions.groundAim`). Salvo `around` a ground center: the first round decides `aloft` (unready = ground) for
  the whole salvo, else it splits when the area loads or early impacts open air under the center.
- `Target.Sighted`: `quarry`/`subject()` and last seen place (`seen`; `resolve` returns only it, so salvos do not
  follow); `TargetTracker` moves it only while `inSight`, never losing the target.
- `Sight`: line of sight without loading (`ClipContext.Block.VISUAL`: glass transparent; unready chunk = unseen;
  entities only within vanilla send range).
- `Sightings` (per side, non-persistent): every 5 ticks each player marks hostile players and Sable craft in a 60° cone
  through own eyes and own projectile camera; sensors use `Sightings.spot`; memory `sight_memory` (30 s). Map
  `mapPlayers`: friendlies always, hostiles at last seen place with age; without `sight_rules` all players.
- Rules apply to remote, binoculars, map, projectile camera, and commands without operator permission
  (`IncomingCommand.rules`); console, command blocks, `dispatch`, bench bypass. Under rules: within `map_range`;
  `ServerActions.sighted` allows a hostile player/ridden entity/craft only if the shooter sees it now
  (`Sightings.sees`/`seesCraft`, camera `CameraLink.holds`) or the side saw it just now (`Sightings.CURRENT`); seen
  earlier: last seen place (`Target.Point`); else `incoming.target.unseen`. Without rules: `OfEntity`/`OfSubLevel`.
- `WeaponSpec.Tracking`: `CAMERA` (Shahed/Lancet) follows the target only while held in this projectile's camera frame
  (`CameraLink`: `C2S.CameraView` each tick, fresh 10 ticks, 25° cone, `REACH` 1024, `Sight.clear`, craft via
  `SubLevels.visibleFrom`; one view, one guided projectile per player), else last seen place; `POINT` flies to the order
  place.

## Order lifecycle (`ua.zentix.incoming.api`, `strike/Orders`)
- Every entry is admitted by `Orders.admit` after our checks, before payment: `Request` → one `Rejected`/`Accepted`,
  posted at once (the next order must see the last `Accepted`). Each entry starts with `Orders.elsewhere` (off thread or
  inside a `Request` listener: rerun later with all checks and a live player).
- Round, detonation and grid events go to one server-wide queue (`Orders.queue`, overworld `StrikeWorld`), delivered at
  world/server-tick end and last in `onServerStopping`. Synchronous posts let listeners clear inside our loops (double
  endings, `ConcurrentModificationException`) and reorder Released/Ended; per-world queues misorder rounds changing
  dimension.
- Each admitted round ends exactly once. `RoundRef` (order id + index) is saved on its carrier (projectile NBT `round`,
  `ScheduledStrike.round`, `SalvoData` `order`/`failed_rounds`). Form changes hand it on (`park`, B-2 → bomb); terminal
  paths call `endRound` before `discard`; any other destroying removal ends it failed in `StrikeProjectile.remove`;
  unreleased rounds end where their carrier settles (`SalvoData.settle`, `NuclearKeys.end`, `ServerActions.launch`).
  `OrderEventGameTests`.
- `OrderStatus`/`status`: a strike command returns `Order.admitted` (deferred: 0, names the order when admitted). Status
  reads rounds where they live, never a parallel registry (carriers above, `Orders.carrierPending`,
  `VirtualFlights.inFlight`), plus impact work: conventional `ImpactWork` (a new impact job must retain the round's
  `BlastArea`, a throwing setup releases its holder), nuclear `NuclearEvents.Impact` (kept while `frontBusy` or
  `craterDigging`, dropped the first tick neither holds). Unfinished = Accepted until Ended, plus impact work. Tags are
  world-wide on `RoundRef`; `clear tag` follows `clear`'s owner rules, leaves launchers (`LauncherEntity.serves`),
  removes the ICBM of a cancelled strike and sends clients only what is gone (`S2C.Cleared`, `S2C.NukeCancelled`: a full
  `NukeSync` restarts live detonations). `OrderStatus*Test(s)`, `ImpactRegistrationTest`, `Tagged*Test`,
  `CraterImpactTest`, `FlashAftermathClockTest`.

## Advancements and statistics (`progress/`)
- `Progress` credits only from delivered api events (`Released`, `Ended`, `Progress.Relit` from `Blackouts.restored`),
  never from our loops; credit follows the owner UUID across off-world flight and restarts. Nuclear: `Progress.witness`
  in `NuclearWarhead.detonate` (survives a same-tick clear) and `Progress.blasted` in `BlastFront.work` (burial alone or
  a ring below `HIT_KPA` is no hit). Credited = in the player list and not `isFakePlayer()`; nothing queued offline.
  Level players from the player list, not `level.players()`. Interceptions skip rounds friendly to the interceptor.
- Camera credit `StrikeProjectile.cameraGuided` (saved; `retarget` or a pursuit HELD tick) → `Ended.isCameraGuided`;
  `handCameraMark` carries it B-2 → bomb.
- Nuclear survival: watched from the hit (0.3 psi) unless creative/spectator, due at hit + positive phase +
  `LANDING_TICKS`, granted alive, vulnerable, same dimension; unsaved attachment `SURVIVAL`, cleared on death/dimension
  change; due watches leave the list before the trigger (a reward may kill). 5 psi lives in the JSON
  (`Blackouts.DEAD_PSI`). Witnessed = within `Detonation.radiusMax`. Restore credit tests the district as the grid does
  (`Outage.covers`, `darkAt < lightAt`, `PowerGrid.dark`), never a circle.
- `ModStats` created at common setup (the stats screen lists only created stats); a new weapon's `rounds_launched.<id>`
  fails `ProgressTest` until translated. GameTest players earning stats are real `ServerPlayer`s
  (`ProgressGameTests.Credited`; `FakePlayer` drops them; connect before `moveTo`). `Progress*GameTests`.

## Owner identity (`strike/StrikeOwner`)
- Attribution is the owner UUID on every carrier (orders, `RoundRef`, projectile NBT, `ScheduledStrike`,
  `NuclearEvents.Impact`, `DebrisEntity` `owner`, `BURN_SHOCK_OWNER`) and api events, online or not. The attacker is
  resolved at each hit with `StrikeOwner.online` (any level; offline/fake: null; dead before respawn: credited). Never
  `level.getPlayerByUUID`. Only `StagedExplosion.source` holds a resolved attacker for its few ticks.
- Every strike `hurt` goes through `StrikeOwner.hurt`: an attacker in another level is not set as revenge target
  (vanilla goals compare raw coordinates across levels); kill credit stays. Vanilla-explosion paths skip it.
- Attacker: blast, shockwave, kinetic, fragments, debris (wreck pieces carry the downed round's owner), nuclear wave,
  light, prompt radiation, burn shock (`FlashBurns`). None: radiation sickness, fallout, rain, `LateExposure`, the
  wave's craft blasts, spreading fire, crash before arming. Burn shock drops an attacker the damage rules now refuse.
- `ClaimQuery` direct source is the projectile, never the owner; nuclear queries have none. `OwnerGameTests`.

## Sides (`target/Sides`, `api/SideResolveEvent`)
- One key per player; friendly = same UUID or equal keys (symmetric); null owner friendly to nobody. Every friend-or-foe
  rule asks `Sides`, never `isAlliedTo` or pairwise team tests. Exception: damage keeps vanilla PvP and `/team` friendly
  fire (`Player.canHarmPlayer` in burn/flash paths).
- Key per cache miss via `SideResolveEvent` (first answer wins): `Sides.answerTeam` `HIGH` (`minecraft:team/<name>`),
  `compat/ftbteams` `NORMAL` (personal team abstains), `compat/opac` `LOW`; default `incoming:player/<uuid>`.
- Cache: unsaved overworld attachment `SIDES`; invalidated by static `Sides.EPOCH` (scoreboard dirty listener, FTB
  `TeamEvent`s, `invalidate()`), login/logout, and `RECHECK` (20 ticks, the bound for OPAC, which has no event). Name
  from player list, else `GameProfileCache.get(UUID)`, else the live player; a nameless entry is re-asked once named.
- A radar sweep asks at most once per owner per cache lifetime (`SideGameTests.radarAsksOncePerOwner`); contacts keep
  the key that recorded them. `SideGameTests`, `SideResolveEventTest`, `FtbTeamsSidesTest`, `OpacSidesTest` (mods absent
  from GameTest; `TestParties` mimics them), `OptionalModsTest`.

## Authorization (`strike/Authority`)
- One policy for every entry, key turn, linking and second key: `check(Action, Actor)` → null or `Denial`. Rights are
  `PermissionNode`s (`incoming.launch`, `incoming.launch.<weapon>`, `incoming.nuclear`, `incoming.launcher.link`);
  default resolvers are the config switches (`designator_for_everyone`, `nuclear.ops_only`, operator level 2 or cached
  profile offline); default refusal lines are the switches' own, a foreign handler's say only what is refused
  (`Denial.byDefault`). Trust (second key, warning, nuclear abort/retarget, map launch site) is never a node:
  `NuclearKeys.trusted`.
- Actor = who gave the order (`CommandSourceStack` player, also via `/execute as`; a non-player executor asks that
  player). Console, command blocks, ownerless launchers ask nothing, except a flying nuclear order always asks its
  player (`nuclearRefusal`); `nuke now` asks only a typing player, re-read by UUID after deferral and still operator. A
  key wait re-asks rights at key turn; an armed order rechecks the nuclear flag before release (a paid order of an
  offline owner waits: refunds reach only online inventories). Offline owners: never
  `PermissionAPI.getOfflinePermission`, nothing cached from their visit; the resolver answers. `AuthorityTest`,
  `Permission*GameTests` (one batch per probe: handlers are server-wide).
- Nuclear permission (Artem): `nuclear.ops_only` = operators and the world host (`NuclearKeys.trusted`: single-player or
  LAN host, cheats on or off). Review and launch share `ServerActions.nuclearRefusal` (designator, weapon, enabled,
  `incoming.nuclear`, then carrier, yield cap; `NuclearRefusalTest`).
- `NuclearReview` (unpaid) is player state, not a `NuclearKeys` order: global abort invalidates it server-side before
  sending cancel; `LivingDeathEvent` invalidates it (respawn attachment loss is not that). Disclosure is stricter than
  launch permission: map exclusions apply to teammates and without `sight_rules`; unseen hostiles show the remembered
  position, also during `Sightings.CURRENT` grace. `NuclearReviewSafetyGameTests`, `nuclear_review_disclosure`,
  `nuclear_review_last_seen`.

## World rules (`command/RuleCommand`)
- `/incoming rule` sets and saves `ModConfigSpec` values. Exposed only where a change reaches just later orders: six
  world-changing `StrikeRules` are captured on `Order` and carried on `RoundRef.rules` (saved; `SalvoData` too), then
  `BlastArea.rules()`, `DebrisEntity.under`, collapse rubble's drop, `StagedExplosion.rulesOf`, `NuclearWarhead`
  blackout. Block-changing code never reads those six from `IncomingConfig` (orderless work: `StrikeRules.live()` when
  its area opens). `StrikeProjectile.orderRules` is separate from the round (a B-2 hands the round to the bomb and can
  still be shot down). Other keys are read at admission only, except re-asks before a nuclear release
  (`nuclear.enabled`, `ops_only`, `designator_for_everyone`). A new key needs the same proof. Limit: FML reloads the
  file 500 ms after a write and swaps values without a lock we can take; a set inside that swap reverts until its own
  write reloads. `RuleGameTests`, `RuleReviewGameTests`, `StrikeRulesTest`.
- `world.early_warning` (default true) gates automatic sirens and nuclear launch/target notices; off, warning records
  are owner-only with alarm false (resync too); `NukeApproach` and sensor tracks remain. `ServerConfigMigration` copies
  legacy `world.siren` before spec correction drops it (explicit new key wins). `IncomingConfigScreen` passes the
  underlying `ModConfigSpec` to NeoForge widgets.
