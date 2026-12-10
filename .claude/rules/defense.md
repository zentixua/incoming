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

## Structure
- `SamBlock`/`SamBlockEntity`: radar cabin block; `SamRenderer` draws the real-scale tube rack (`SAM_PACK`,
  `tools/gen_models.py`; visual only). Missile leaves its tube (`rail`) vertically (`InterceptorSpec.SAM.elevation` 90,
  like the 9M96). Owner = placer, side `target/Sides`; stock `util/Magazine` (2 × 16), external handlers insert only;
  rails refill one per `reload_seconds`; sweep every `SWEEP` ticks staggered by position; no firing or alarm under a
  roof (ready-chunk heightmap above the block); `onRemove` drops stock and rail missiles.
- Redstone alarm: block state `SamBlock.ALARM`, weak 15 every face while the latest sweep saw any hostile track; set
  without neighbour updates, notified via `util/SignalEdge` (`server-chunks.md`), rechecked on removal while on (ruin
  writes suppress updates); frozen with its chunk (`RedstoneGameTests`, `RedstoneReviewGameTests`).
- Unsaved copy-on-write `Watcher`s run on every sweep with a hostile track
  (`AutomationGameTests.alertOnlyWhileItsSamTracks`); CC:Tweaked `SamPeripheral` queues `incoming_alert` to attached
  computers only (`PeripheralsTest`).
- Game model (Artem, 21.10; `entity.md`): ranges, flight, fuze are game numbers in `InterceptorSpec`; guidance, radar
  equation and kill probability are not modeled.
- Parts reusable by a portable SAM:
  - `Radar`: only `StrikeWorld.projectiles`, one snapshot per tick in `DefenseWorld`; range `InterceptorSpec.radarRange`
    × `WeaponSpec.Signature.visibility`, line of sight via `util/LineOfSight` over ready-chunk
    `MOTION_BLOCKING_NO_LEAVES` (unready chunks do not occlude). Hostile = not `Sides.friendly` by owner UUID; ownerless
    is hostile to all. Engage if hostile, `Signature.intercept`, unridden, and within `engageRange` where the target
    will be at ignition (`Radar.atIgnition`).
  - `FireControl`: nearest target not pursued by any missile in the world; a miss releases it.
  - `AirAlert`: new hostile target → direction/distance line to all friendlies, at most once per 5 s; forgotten after 10
    s unseen by the side's radars.
  - `Interceptor` (worldless flight): leaves the rail at the spec angle; speed by the powered-flight law
    (`WeaponSpec.Handling.speed` via `InterceptorSpec.speed`: boost `boostAccel`, cruise lower by thrust ratio,
    altitude-speed trade); the nose (`nose()`; model and far samples take `viewAngles()`) steers to `aimPoint`, where
    the target flying straight on at last tick's travel meets the distance the motor carries the missile (coasting,
    boost, full speed; at full speed `guidance/Homing.lead`; out of reach: the target itself), as an angular velocity
    vector changing by at most `bodyAccel` a tick, within `InterceptorSpec.turnLimit`; under power the path
    (`direction()`) follows the nose within `pathTurnLimit`. Fuze at closest approach of both tick
    segments (still closing: wait a tick) within `fuse` + target half-length = target down, no dice roll; a miss turns
    after it while fueled. Target gone/ridden/now friendly (`End.FRIENDLY`) or fuel out → self-destruct; ground →
    detonation. Kill shares: `InterceptShareTest`, `docs/guide/defense.md`.
  - `InterceptorSpec`: flight numbers not physical; flight scale brings `maxSpeed()`, `boostAccel()`, `boostTicks()`
    (mean Tsiolkovsky acceleration over the 9M96's 11 s burn) to real values; `ceiling()` = 9M96 zone ceiling. Real
    9M96E2 data in `passport` (its mass flow feeds the client exhaust flame).
  - `DefenseWorld`: non-persistent attachment (missiles, pursuits, alerts); ticks in `LevelTickEvent.Post` after
    `StrikeWorld`, so targets have already moved.
- Shot down: `StrikeProjectile.intercepted` (warhead does not fire); `DebrisSpawner.wreck` throws the projectile's own
  `WreckPart`s with its velocity, only in ticking chunks; log `FlightLog.Event.INTERCEPTED`. `S2C.Intercept` to nearby
  clients (cloud `FarBlasts.airburst`, sparks/pop `BlastEffects.Airburst`, track ends); friendlies within 48 blocks get
  `S2C.RadarScope`; hostile tracks go on the side's map (`Sightings.spot`, `Source.RADAR`; friendlies never: the map
  draws marks as hostile).
- Look and sound: `InterceptorEntity` only over ready ticking chunks, placed at the flight position, unsaved; flame
  `Exhaust.interceptor`. Client track `FlightTracks.interceptors` (no weapon) from the entity or `S2C.FarFlights`
  (`FarFlight.INTERCEPTOR`, constant UUID); far samples every 4 ticks carry the cruise trail past entity range (boost
  already leaves it); `FarFlight.ended` closes the track and a late sample cannot revive it. Motor
  `EngineSound.Layer.SAM` (`client/sound/InterceptorSound`, `Noise.Rocket`), started by the track, not the entity, so
  server-only missiles sound the same; voices share `VoiceBudget` and restart like projectile motors; ignition from
  `InterceptorSound.heard`; no server launch sound. Look scenes: `sam-*` in `ProbeScenario` (SAM on a platform above the
  forest).

## Pitfalls
- Targets are only mod projectiles (Artem's decision): never players, mobs, ridden projectiles or Sable craft; found by
  UUID (`DefenseWorld.find`).
- Load no chunks: block ray stops at the first unready chunk (`Terrain.readyUntil`); beyond it only ready heightmaps
  count as ground, sea level is a guess (`loadsNoChunks`).
- A computer shutting down detaches from its own thread mid-alert and throws `NotAttachedException`: catch per computer
  or the SAM tick crashes the server (`SamPeripheralDetachTest`); never hold the peripheral's lock while calling a
  computer (its detach locks itself, then ours).
- Turn limit is lateral acceleration (ω = a/v), never one angular speed at every speed: `lateralG` 40 g (sources: "over
  20 g" for the 9M96 up to 35 km), 4°/tick at full speed; below 3 blocks/tick the body rate `bodyRate` 18°/tick caps
  the nose. Lower fails a Shahed passing overhead: the missile turns behind it into the ground
  (`catchesTargetPassingOverhead`, `catchesDivingTargetOverhead`; 30 g misses 18 blocks short or overhead, the second
  missile in `shootsDownHostileDrones`). The nose eases: its angular velocity changes by at most `bodyAccel`
  4°/tick² under power, braking capped by the error (no overshoot); clear of the canister (`clearance`: tail out of the
  mouth) the coasting nose turns only under the gas-dynamic side jets (`Passport.tipJets`, α = F·l/I = 1.24°/tick²):
  a start pulse, a free turn at `tipRate` (planned once so the nose arrives as the motor lights: θ = α·τ·(T − τ)), a
  stop pulse; `Interceptor.jet` reports each tick's jet from the change of angular velocity
  (`tipOverFollowsTheJets`), aimed at the meeting point as seen from where the motor lights (`ignitionPoint`: a close target drops below
  the rising missile). The path
  follows the nose only under power, within `pathTurnLimit` (capping it by `bodyRate` loses a diving Shahed at 36–37
  blocks), so path and nose part only around ignition, about a block. Guards (`InterceptorFlightTest.launchEasesOntoCourse`,
  static and moving targets): with the nose as the path it turns 70° in one tick at ignition, the "straight up, then a
  sharp turn" look; with the tip-over aimed at the target itself or the lead taken at the coast speed, a crossing
  Shahed gets a ~55° hook in the first 0.3 s of burn, and planning from the canister exit leaves head-on Shaheds within
  ~140 blocks a 15–23° turn at ignition; now ≤ 5° in the first second (static, crossing, passing and head-on Shaheds
  80–300 blocks out). Model and far samples show the
  nose (`loadsNoChunks`).
- Cold ejection: gas throws the missile at `ejectSpeed` to coast unpowered to `EJECT_HEIGHT` 30 m (phase READY,
  `ejectTicks` ~27, synced via age); powered from `litAge` 0, the tick the client lights the flame. Every motor clock (rail, boost, fuel, arming, plume, sound, flash) counts `litAge`
  from ignition; READY has no flame or motor sound. Presentation: gas pop `InterceptorSound.POP`,
  `Exhaust.canisterPuff`, tip-over jet puffs `Exhaust.jetPuff` (`InterceptorEntity` syncs the jet, played on the
  `ArrivalQueue` clock so the puff leaves the drawn nose), ignition burst `Exhaust.igniting` (`FireFramesTest`). Minimum range ~35 blocks (34 diving, 19.5 level;
  `SamPopUpProbeTest`, in the guide).
- The motor scales with flight scale like speed. Real top speed in the game's 1.5 s would be ~70 g: lit at 9
  blocks/tick, it climbs ~800 blocks before levelling, above any cruise missile. At real speeds pure pursuit misses
  crossing targets by 10–40 blocks; lead hits. `InterceptShareTest` runs scales 0, 0.5, 1; `SamCruiseGameTests` the
  world case.
- Cruise missiles fly 12 blocks over treetops; radar LOS (antenna 1.5 blocks above ground) ignores leaves, not trunks:
  among trees/hills it sees them only close (forest 95–320, hills ~100 or never; `SamCruiseGameTests` javadoc) and may
  be late. By design; the guide advises open high ground. Late-sight cases are no regression tests: timing depends on
  sweep phase (`SWEEP` 10 ticks = 40 blocks of flight).
- Interceptor flight is unsaved: after a restart mid-intercept the missile is gone, the target flies on.
- A nuke on a cruise missile or B-2 is intercepted like a conventional one (signature is the carrier's); an ICBM is not.
- GameTests: no profile cache, so `Sides` finds a team only for an online owner: `SamGameTests.listener` puts a
  `FakePlayer` into `PlayerList.playersByUUID` via reflection. Each SAM test has its own batch and removes its SAM
  (`SamGameTests.sam`), else it shoots other tests' projectiles.
- The GameTest barrier wall (template height) hides low targets from a platform radar ("runway": wall top 3.5 blocks
  above the antenna, 16 blocks toward ±X); put far targets above it or toward +Z (wall 156 blocks); −Z/−X hold earlier
  batches. Low-target tests use `SamCruiseGameTests` sites millions of blocks out, 16 384 apart, one per test; a
  real-scale case gets its own batch (`StrikeGameTests.flightScale` restores the value it found).
