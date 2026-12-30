---
paths:
  - "mod/src/main/java/ua/zentix/incoming/defense/**"
  - "mod/src/main/java/ua/zentix/incoming/entity/InterceptorEntity.java"
  - "mod/src/main/java/ua/zentix/incoming/guidance/Homing.java"
  - "mod/src/main/java/ua/zentix/incoming/client/hud/RadarScope.java"
  - "mod/src/main/java/ua/zentix/incoming/client/render/SamRenderer.java"
  - "mod/src/test/java/ua/zentix/incoming/defense/**"
  - "mod/src/devtest/java/ua/zentix/incoming/gametest/SamGameTests.java"
---

# Air defense (`defense/`)

## Model and decisions
- Game model (Artem, 21.10; `entity.md`): ranges, flight and fuze are game numbers in `InterceptorSpec` (not physical);
  guidance, radar equation and kill probability are not modeled. Real 9M96E2 data lives in `InterceptorSpec.passport`
  (its mass flow feeds the client flame); flight scale brings `maxSpeed()`, `boostAccel()`, `boostTicks()` to real.
- Targets are only mod projectiles (Artem): never players, mobs, ridden projectiles or Sable craft; found by UUID
  (`DefenseWorld.find`). A nuke on a cruise missile or B-2 is intercepted like a conventional one (the carrier's
  `WeaponSpec.Signature`); an ICBM is not.
- Hostile = not `Sides.friendly` by owner UUID; ownerless is hostile to all. Engage range is checked where the target
  will be at ignition (`Radar.atIgnition`). `FireControl` picks the nearest target no missile in the world pursues.
- Fuze at closest approach of both tick segments (still closing: wait a tick) within `fuse` + target half-length =
  target down, no dice roll. Kill shares: `InterceptShareTest`, `docs/guide/defense.md`.
- Decoys (`WeaponSpec.Decoys`, Kh-101; not physical): while the target drops flares, an interceptor within `lure` goes for one (`StrikeProjectile.lures`, once per
  `fooled`, saved), the target is free for the next shot at once; end `DECOYED`. The client draws the flares from the track alone (`client/far/FarFlares`).
  `SamCruiseGameTests.kh101FoolsTheFirstInterceptor`.
- `Radar`, `FireControl`, `AirAlert`, `Interceptor` are kept reusable by a future portable SAM.
- `DefenseWorld` (non-persistent) ticks in `LevelTickEvent.Post` after `StrikeWorld`, so targets have already moved.
  Interceptor flight is unsaved: after a restart mid-intercept the missile is gone and the target flies on.
- Hostile radar tracks go on the side's map (`Sightings.spot`, `Source.RADAR`); friendlies never (the map draws every
  mark as hostile).

## Block and automation
- No firing or alarm under a roof (ready-chunk heightmap above the block). External handlers only insert into the
  `util/Magazine` stock; `onRemove` drops stock and rail missiles.
- Redstone alarm `SamBlock.ALARM` is set without neighbour updates and notified via `util/SignalEdge`
  (`server-chunks.md`), rechecked on removal while on (ruin writes suppress updates); frozen with its chunk
  (`RedstoneGameTests`, `RedstoneReviewGameTests`). A hopper or Create funnel (block tag `loaders`) touching the SAM gets neither it nor its echo from the dust it lit
  (`SamBlock.through`), else the alarm locks what feeds the SAM (`redstone_sam_hopper`).
- Unsaved copy-on-write `Watcher`s run on every sweep with a hostile track
  (`AutomationGameTests.alertOnlyWhileItsSamTracks`); `SamPeripheral` queues `incoming_alert` to attached computers
  only (`PeripheralsTest`).
- A CC:Tweaked computer shutting down detaches from its own thread mid-alert and throws `NotAttachedException`: catch
  per computer or the SAM tick crashes the server (`SamPeripheralDetachTest`); never hold the peripheral's lock while
  calling a computer (its detach locks itself, then ours).

## Flight pitfalls
- Load no chunks: the radar block ray stops at the first unready chunk (`Terrain.readyUntil`); beyond it only ready
  heightmaps count as ground, sea level is a guess (`loadsNoChunks`). Radar LOS uses `MOTION_BLOCKING_NO_LEAVES`.
- Turn limit is lateral acceleration (ω = a/v, `lateralG`), never one angular speed at every speed; below a speed the
  body rate `bodyRate` caps the nose. A lower limit fails a Shahed passing overhead: the missile turns behind it into
  the ground (`catchesTargetPassingOverhead`, `catchesDivingTargetOverhead`, second missile in `shootsDownHostileDrones`).
- The nose eases: its angular velocity changes by at most `bodyAccel` under power, braking capped by the error (no
  overshoot). Clear of the canister (`clearance`) the coasting nose turns only under the side jets (`Passport.tipJets`):
  start pulse, free turn at `tipRate` planned so the nose arrives as the motor lights, stop pulse; `Interceptor.jet`
  reports the jet from the change of angular velocity (`tipOverFollowsTheJets`). The tip-over aims at the meeting point
  seen from where the motor lights (`ignitionPoint`), never at the target itself or with the lead at coast speed (a
  crossing Shahed then gets a hook in the first burn), and is not planned from the canister exit (head-on Shaheds then
  get a sharp turn at ignition).
- The path follows the nose only under power, within `pathTurnLimit` (capping it by `bodyRate` loses a diving Shahed);
  path and nose part only around ignition. With the nose as the path it turns ~70° in one tick at ignition, the
  "straight up, then a sharp turn" look. Guard: `InterceptorFlightTest.launchEasesOntoCourse`. Model and far samples
  show the nose (`viewAngles()`).
- Cold ejection: gas throws the missile to coast unpowered to `EJECT_HEIGHT` (phase READY, no flame or motor sound);
  every motor clock (rail, boost, fuel, arming, plume, sound, flash) counts `litAge` from ignition, the tick the client
  lights the flame. Minimum range lives in `SamPopUpProbeTest` and the guide.
- The motor scales with flight scale like speed. At real speeds pure pursuit misses crossing targets by 10–40 blocks;
  lead (`Interceptor.aimPoint`) hits. `InterceptShareTest` runs scales 0, 0.5, 1; `SamCruiseGameTests` the world case.
- Cruise missiles fly low over treetops and the radar sees them among trees and hills only close (ranges in the
  `SamCruiseGameTests` javadoc): by design, the guide advises open high ground. Late-sight cases are no regression
  tests: timing depends on sweep phase.
- Shot down: `StrikeProjectile.intercepted` (warhead does not fire), `DebrisSpawner.wreck` throws the weapon's own
  `WreckPart`s with its velocity, only in ticking chunks; `S2C.Intercept` to nearby clients, `S2C.RadarScope` to
  friendlies near the SAM; `AirAlert`: one line per new hostile target to friendly
  players in that world, the sound at most once per `SOUND_GAP` per side; a target unseen for `FORGET` alerts again.

## Look and sound
- `InterceptorEntity` exists only over ready ticking chunks, unsaved; the client track `FlightTracks.interceptors`
  comes from the entity or `S2C.FarFlights` (`FarFlight.INTERCEPTOR`); `FarFlight.ended` closes the track so a late
  sample cannot revive it. The burst's packet goes after it, and is shown when interceptor and target, where they are far flights, are drawn there (`FlightTracks.intercepted`).
- The motor sound (`client/sound/InterceptorSound`) starts from the track, not the entity, so server-only missiles sound
  the same; no server launch sound. Tip-over puffs play on the `ArrivalQueue` clock so they leave the drawn nose. Look scene: the
  sandbox's `sam`.

## GameTests
- No profile cache, so `Sides` finds a team only for an online owner: `SamGameTests.listener` puts a `FakePlayer` into
  `PlayerList.playersByUUID` via reflection. Each SAM test has its own batch and removes its SAM (`SamGameTests.sam`),
  else it shoots other tests' projectiles.
- The GameTest barrier wall hides low targets from a platform radar (16 blocks toward ±X); put far targets above it or
  toward +Z; −Z/−X hold earlier batches. Low-target tests use `SamCruiseGameTests` sites millions of blocks out, one per
  test; a real-scale case gets its own batch (`StrikeGameTests.flightScale` restores the value it found).
