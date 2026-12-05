---
paths:
  - "mod/src/main/java/ua/zentix/incoming/entity/**"
  - "mod/src/main/java/ua/zentix/incoming/guidance/**"
  - "mod/src/main/java/ua/zentix/incoming/strike/VirtualFlights.java"
  - "mod/src/main/java/ua/zentix/incoming/strike/Waypoints.java"
  - "mod/src/main/java/ua/zentix/incoming/client/cam/**"
  - "mod/src/test/java/ua/zentix/incoming/guidance/**"
---

# Projectiles and guidance (`entity/`, `guidance/`)

- **Flight and air defense use our own game model** (Artem, 21.10): plausible and serious, not 1:1 real flight specs,
  guidance, radar or damage models. Shared class laws (inertia/bank, altitude-speed trade, gravity/drag/wind for
  unpowered, `guidance/`); game numbers in `WeaponSpec.Handling`, `Ballistic`, marked "not physical".
- Game projectile speeds in blocks/tick at flight scale 0 (`WeaponSpec.Airframe` game values, blended toward real by
  `strike/FlightScale`): Shahed 2.5/dive 3.5, loitering 1.6/dive 4, missile 8/dive 10, B-2 12, ICBM up to 25, SAM
  interceptor up to 14 (`defense/InterceptorSpec`); MLRS/bomb ballistic with drag, g = 0.0245 blocks/tick²
  (`Ballistics.GRAVITY`).
- Shahed and missile have no moving-target lead; `Dive.intercept` only for the Lancet dive (Artem, 21.10).

## Structure
- `StrikeProjectile`: shared flight, off-world `virtualTick`/`materialize`, retarget, range; is `guidance/Craft` to
  autopilots. `entity/flight/`: `ChunkHold` (own chunks; ahead chunk only at launch, while watched
  (`FlightTickets.watched`, by distance not `seenBy`) and once the target area ticks, else it drags ticking chunks
  across the map and shifts arrival by a tick), `TargetAreaHold`, `ProximityFuse`. Camera tracking: `strike.md`.
- `FlightPhase` (synced) drives effects/sound. Weapons: `DroneEntity`, `LoiterEntity`, `CruiseMissileEntity`,
  `RocketEntity`, `BomberEntity` (after release flies off-world until unwatched, `bomber_departure`),
  `BunkerBusterEntity`, `IcbmEntity`, `LauncherEntity` (`launcher.md`), `SpentBoosterEntity`, `DebrisEntity` (block
  piece or real-size `WreckPart` of the weapon model), `InterceptorEntity` (visual; flight `defense/Interceptor`).
- Bunker buster: Young penetration; on entry a block-path `plan` (medium from data map `incoming:penetration`, law
  `warhead/Penetration`), followed in time; void sensor after 4 m solid; unready chunk ahead detonates in place; path
  unsaved, replanned after load.
- ICBM: first stage only, Minuteman III thrust/mass (`WeaponSpec.Ascent`, sources in `WeaponSpec.NUKE` javadoc); axial 3
  s, kick to 85°, gravity turn `Ascent.pathAngles` to ~65°; full 61 s burn at game speed (shorter strikes:
  `IcbmArrival.boost`), ~22 km up, ~8 km downrange; virtual off ticking chunks; no target area; ahead chunk by ground
  heading. GameTests must remove it (`StrikeGameTests.removeIcbm`).
- Laws in `guidance/`: `FlightController` (turn limits; bank from turn rate with game g 0.08, not physical);
  `Handling`/`Airframe.airspeed` (motor toward desired speed, climb trades `Handling.TRADE`·g·sin γ, capped
  `diveSpeed`); `Route` (bypass, approach from behind, salvo lanes `inLane`, `WeaponSpec.Lanes`); operator route
  `strike/Waypoints` (≤ 5 points, within 30 km, Lancet 15, checked by `ServerActions.routeProblem`; pop-up after points
  only for `Route.byOperator`; scenario `WAYPOINTS`); `Homing` (interceptor); `Ballistics` (gravity, quadratic drag,
  density, wind, 4 steps/tick; MLRS `aim` by Newton; wind and rail spread disperse a salvo); `Orbit` (loiter);
  `ClimbOut`; `BombDrop` (release when the simulated drop hits; B-2 level up to 12 km); `Mission` (range in blocks spent
  by actual travel, so waiting costs nothing; `AREA_WAIT_LIMIT`); `Autopilot`, `DroneAutopilot`, `MissileAutopilot` (no
  Minecraft types).
- Terrain: `Autopilot.reliefAhead` (3-wide `Corridor` over the predicted turn path, `GridWalk`); `ReliefSensor` every 4
  ticks; `StrikeProjectile.relief` in and out of world (`Terrain.Allowed.RELIEF`/`VIRTUAL_RELIEF`: ready chunk, else
  `util/TerrainSurvey` heightmap, pending = world bottom); 1024-block survey once/s (`surveyAhead`).
- `ClimbOut` (Lancet before the orbit): if a straight climb at full `climbAngle` cannot clear a column by 1 block it
  circles at turn limit (orbit side unless only the other side is clear, `Corridor.both`; never judged by the part of
  the circle it leaves first) until it can; under a roof it neither circles nor climbs. `ClimbOutTest`,
  `loiter_rail.point.hill.11`.
- Attack: line `Autopilot.Sightline`; blocked (`Craft.clearAlong`) means no attack: missile stays in pop-up, Shahed
  cruises without climbing (a climb raises the nose and prevents a timely dive over the obstacle). Forced when slant
  range falls to `DIVE_MARGIN` turn paths, or, for a covered aim only (`Craft.covered`), on overflight within one turn
  time (`Autopilot.overflight`): from high above the first never fires and a covered line never opens. Forcing an
  uncovered aim drives the Shahed into the building beside it (`ShahedCityGameTests`). Guards: `DroneDiveTest`,
  `MissileBuildingGameTests`, `AutopilotPropertiesTest` (10 000 random flights).

## Pitfalls
- Round on a craft rail (`rideRail`): re-placed each tick on the rail's world point via `moveAlong` (no range spent), on
  the client on its own craft pose (`clientRail`; Sable ticks client sub-levels before `tickEntities`): server positions
  lag the pose 1-2 ticks and the round would slide. `leaveRail` moves fuze arming origin and launch gate to the release
  point; release keeps the craft's body velocity along the nose (`Launcher.velocity`; cross-nose part dropped, not
  physical, guide deviation list). Never derive it from pose steps: Sable moves the pose on its own physics steps
  (steady 0.5 blocks/tick reads 0 or 1.0).
- A lying wreck (`DebrisEntity.Rest`, server and client) skips gravity and `move` while still on the ground: each tick
  it compares the 2 × 2 columns, two layers deep (fence and wall posts reach 1.5 blocks), under its box with those it
  fell asleep on, and runs a full pass the tick one changes, it moves or gets velocity, a craft's bounds come within
  `REST_CRAFT_REACH`, and every `REST_RECHECK` ticks. The craft check runs every tick: Sable pushes an entity only inside
  that entity's own `move`, so a wreck asleep under an arriving hull would let it pass through (`wreck_rest_craft`).
  Never loads a chunk (`getChunkNow`). `wreck_rest` breaks the support off the recheck phase; scenario `wreck-rest`
  times it.
- `BunkerBusterEntity.plan`: axial remainder inside a block but outside its shape below `GRAZE` (1 µm) is float error,
  not void; else angled same-medium crossings restart the Young layer (+18-40 % depth). `bomb_oblique`.
- Straight approach only while the nose can finish turning: no bypass of a target-adjacent wall steeper than ~60°
  (missile, `MissileSightlineTest`), a tall building within ~45 blocks (Shahed) or a roof over the target (guide).
- `onRemovedFromLevel` also fires when a chunk stops being served; an invisible entity unloads with its chunk without
  it, and unload never calls `remove`. Release tickets in both; check the step at the ticking edge
  (`leavesTickingChunks`): a non-ticking chunk leaves the projectile stuck.
- Clients see an entity only within `min(clientTrackingRange, render distance)`; beyond it the projectile camera shows
  the telemetry map. Slow cloud generation can keep a projectile 90 blocks away off-world: not a bug.
- World movement only via `moveAlong` (ticket follows chunk): `setPos` into a non-ticking chunk makes flight endless
  with tickets held to shutdown (`virtual_risen_ground`). Take tickets before entry (`holdChunks`); a failed entry
  (`addFreshEntity` refused, join handler throws) releases only via `discard`; `VirtualFlights.tick` catches return
  failures or the world tick crashes.
- `TargetAreaHold` belongs to the mission UUID: `VirtualFlights.park` copies, `handOverTargetArea`, then removes the old
  entity (which releases only its `ChunkHold`). Tickets do not persist through restart. `AreaHandoverGameTests`.
- Off-world projectile is an entity object outside the world (`isVirtual()`): never add it (duplicate UUID); `park`
  makes a new entity, so find by UUID. Return samples every block over 5 flight ticks (4-block steps miss walls);
  `pathEnd` stops at the target (terrain beyond lifts a missile onto a cliff). Floor `groundCrossing`: ready heightmap,
  else sea level (`getBaseHeight` ~3 ms/point, never per tick; `Level.getSeaLevel` is always 63). May go down to 16
  blocks below the target (`BELOW_AIM`); ballistics below a risen floor hits the surface overhead, guided `climbs`;
  never below world bottom. Cave targets below the heightmap are unreachable.
- Client position via `ArrivalQueue`, one per client tick (uneven packets, Flashback too, would jerk the chase camera):
  predict on credit ≤ 2 ticks, length ≤ 2, jump > 64 blocks immediate (`ArrivalQueueTest`). Predict from the last
  received position and its step; predicting from own position drifts hundreds of blocks at < 20 TPS. First-frame
  rotation from the spawn packet (`recreateFromPacket`), or the model turns from south.
- Pitch capped ±89°: the residual drift follows the heading, so a vertical dive cannot catch a target behind it.
  `Dive.steerOverhead` turns heading even overhead for the Lancet dive and for a near-vertical Shahed/missile dive
  (`Autopilot.steer`, cos pitch ≤ 0.1), else misses up to 10 m (Lancet from its 700 m circle,
  `loiterLosingTargetAtRealHeightStillDives`) and up to 48 blocks (Shahed from 2 km,
  `DroneDiveTest.realScaleDiveOverTarget`). A shallower dive keeps the level-flight hold: turning back toward a point
  just passed is a full turn (`MissileSightlineTest`).
