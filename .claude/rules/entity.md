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
- **The trajectory follows from the airframe's properties** (Artem, 05.12, permanent): a weapon declares speeds, load
  limits (cruise and dive), roll rate, response lag, climb and descent angles; one shared law derives turn rate a/v,
  radius v²/a, bank atan(a/g) and every manoeuvre distance (waypoint lead, pop-up, dive commit, reapproach, lanes), so
  a speed change alone re-derives the flight. No per-tick angle or rate constants, no per-weapon steering numbers: a
  path that looks wrong changes a property or the shared law. Exception: a rocket stage's programmed pitch-over (the
  launch booster, `WeaponSpec.LaunchProfile`; the ICBM gravity turn, `IcbmEntity`) and the falling bomb's fins
  (`BombDrop`) slew the nose by gain and rate (`FlightController.slewToPitch`/`finPitch`): no wing load limit applies,
  the nose follows a thrust-vector or fin program.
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
- Laws in `guidance/`: `FlightController`, one manoeuvre law for every guided airframe (`docs/design/flight-control.md`):
  `Handling` gives load, dive load, steering, roll rate, response lag (game values, not physical); the pitch plane
  takes its acceleration first, the turn gets the rest (√(a² − a_n²)); lateral acceleration follows its command with
  the lag. `Steering.BANK`: roll toward atan(a_lat/(g·cos γ − a_n)) within ±90° (BTT-90, `rollFor`) at the roll rate,
  the path turning with (g·cos γ − a_n)·tan φ (path and roll one model); the cruise envelope keeps the lift at
  `Handling.liftFloor` of g·cos γ (`Envelope.push`), so cruise never meets the roll's singularity; the dive pushes
  with its whole load and steers skid-to-turn (`Handling.dive`): its lift passes zero, where any roll law swings or
  holds the turn. Never let cruise push past the floor or derive the turn apart from the roll: the missile rolled past
  90° over crests.
  `Steering.SKID` (Lancet, every dive): the roll eases level, lateral directly. Distances from `Envelope` (`radius`, `onset` from `turnBank`).
  Dive `arcPitch`: PN N = 3 (N = 2 for a dive committed over an obstacle, `Sightline.overObstacle`, captured before
  TERMINAL forgets the sightline), or where that N's own arc would pass the 89° stop (`MAX_PITCH`) the arc turning
  vertical over the aim; the gain's distance floors at N·v·lag (1/D outruns the airframe and reverses the nose). A dive
  ended by anything (cancel, retarget, pop-up) keeps its whole envelope in both planes until the nose is level and the
  acceleration fits the next one (`FlightController.flown`, `cancelledDiveHandsOverWhole`).
  Bank is the synced `DATA_ROLL`, lerped on the client (`StrikeProjectile.roll(partial)`). `ManeuverLawTest` holds
  the load cap, steady level nose, roll-rate bound and v² radius;
  `Handling`/`Airframe.airspeed` (motor toward desired speed, climb trades `Handling.TRADE`·g·sin γ, capped
  `diveSpeed`); `Route` (bypass, approach from behind, salvo lanes `inLane`, `WeaponSpec.Lanes`; a corner over 90°
  leads as a right angle; the lead's turn is measured from where the craft comes in, as it flies at the point, not
  along the leg; `flown`, the path as flown, gives time to impact and range: counting the straight legs
  announces a missile routed through a hairpin at a fraction of its flight and cuts its range; a turn point inside the
  turn circle is passed on the turn; the reapproach follows the autopilot's own test and latch (`Route.Turning`,
  `RouteTest`, scenario `missile_rail.point.beside`)); operator route
  `strike/Waypoints` (≤ 5 points, within 30 km, Lancet 15, checked by `ServerActions.routeProblem`; pop-up after points
  only for `Route.byOperator`; scenario `WAYPOINTS`); `Homing` (interceptor); `Ballistics` (gravity, quadratic drag,
  density, wind, 4 steps/tick; MLRS `aim` by Newton; wind and rail spread disperse a salvo); `Orbit` (loiter; circle
  `Airframe.orbitRadius` from the loiter bank, capped by the ticking area and the dive pitch, over the target's eased
  present speed `Orbit.easeTargetSpeed`, never a latched maximum);
  `ClimbOut`; `BombDrop` (release when the simulated drop hits; B-2 level up to 12 km); `Mission` (range in blocks spent
  by actual travel, so waiting costs nothing; `AREA_WAIT_LIMIT`); `Autopilot`, `DroneAutopilot`, `MissileAutopilot` (no
  Minecraft types).
- Terrain: `Autopilot.reliefAhead` (3-wide `Corridor` over the predicted turn path, `GridWalk`); `ReliefSensor` every
  `SENSE_STEP` 8 blocks, no sooner than 4 ticks, holding the answer between (a per-tick ramp toward each new answer
  shakes the nose at 5 Hz); `StrikeProjectile.relief` in and out of world (`Terrain.Allowed.RELIEF`/`VIRTUAL_RELIEF`: ready chunk, else
  `util/TerrainSurvey` heightmap, pending = world bottom); 1024-block survey once/s (`surveyAhead`).
- `ClimbOut` (Lancet before the orbit): if a straight climb at full `climbAngle` cannot clear a column by 1 block it
  circles at turn limit (orbit side unless only the other side is clear, `Corridor.both`; never judged by the part of
  the circle it leaves first) until it can; under a roof it neither circles nor climbs. `ClimbOutTest`,
  `loiter_rail.point.hill.11`.
- Attack: line `Autopilot.Sightline`; blocked (`Craft.clearAlong`) means no attack: missile stays in pop-up, Shahed
  cruises without climbing (a climb raises the nose and prevents a timely dive over the obstacle). Forced at
  `Autopilot.lastChance` (the arc to the aim, 2v²sin ε/D one response lag on, needs the whole dive load; where that arc
  passes vertical, the turn to vertical, R·(1 − sin γ), needs the remaining horizontal range), or, for a
  covered aim only (`Craft.covered`), on overflight within one turn time (`Autopilot.overflight`): from high above the first never fires and a covered line never opens. Forcing an
  uncovered aim drives the Shahed into the building beside it (`ShahedCityGameTests`). A short approach's dive starts at
  `Autopilot.withinTurn` (PN N = 3), the missile's at the climb top onto its arrival line (`Airframe.impactAngle`,
  `FlightController.lineDive`, `docs/design/flight-control.md`); the missile's attack and the Shahed's dive start only on course
  (`Autopilot.onCourse`): pulling the whole load in the pitch plane leaves the turn none. Target inside the turn circle on the final leg:
  `Autopilot.Reapproach` latches fly-on until the aim is a turn beyond (`turnReach`), then turns back; within the
  reattack range too where an uncommitted dive from cruise (the Shahed, `Autopilot.divesFromCruise`; the missile's
  pop-up plans its own reach) cannot reach an aim ahead (`Autopilot.diveReaches`: R·(1 − sin γ) of horizontal range to
  turn vertical, the aim below that arc; via = aim, `DiveOverOwnAimTest`); an aim behind is turned toward (an
  overshot dive's second pass, `drone_rail.player.teleport_near`); waypoints are
  flown by, never re-approached. Inside means inside by more than `reachPad`: an aim dead ahead at the roll-in
  distance lies on the circle, and a hair of offset would cancel a dive for a tick (`DroneDiveTest` 70/54). Guards:
  `DroneDiveTest`, `MissileBuildingGameTests`, `AutopilotPropertiesTest` (10 000 random flights, every one hits).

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
- Straight approach only while the nose can finish turning: no bypass of a target-adjacent wall steeper than the missile's
  arrival line (60° after a pop-up; a short approach commits to the steepest line its 408-block dive radius still
  reaches, 41° from 870 blocks, 6° from 170; `MissileSightlineTest`), a tall building within
  ~45 blocks (Shahed) or a roof over the target (guide).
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
  makes a new entity from the saved tag at every ticking edge, so find by UUID, and everything a flight decides by
  (controller dive envelope, autopilot latches: `Reapproach`, `Sightline`, obstacle, missile arrival) is saved; sensor
  readings (relief, sightline recheck wait) are measured again. A copy without the reapproach latch circles its aim at
  2R until its range runs out (`ParkedFlightTest`). Return samples
  every block over 5 flight ticks (4-block steps miss walls); `pathEnd` stops at the target (terrain beyond lifts a missile onto a cliff). Floor `groundCrossing`: ready heightmap,
  else sea level (`getBaseHeight` ~3 ms/point, never per tick; `Level.getSeaLevel` is always 63). May go down to 16
  blocks below the target (`BELOW_AIM`); ballistics below a risen floor hits the surface overhead, guided `climbs`;
  never below world bottom. Cave targets below the heightmap are unreachable.
- Client position via `ArrivalQueue`, played out on the server's clock (the n-th position received is server tick n):
  even steps at the counted server rate, `LAG` 2 ticks behind, predicting ≤ `MAX_DEBT` 4 past the last position, ≤ 20
  through a stall (none for two ticks) so its trail stays even, never backward (a hitch without a burst holds); after a
  longer quiet spell the rate restarts, and a round that stood (launcher wait) shows the newest position; jump > 64
  blocks immediate (`ArrivalQueueTest`). Predict from the last
  received position and its step; predicting from own position drifts hundreds of blocks at < 20 TPS. First-frame
  rotation from the spawn packet (`recreateFromPacket`), or the model turns from south.
- Pitch capped ±89°: the residual drift follows the heading, so a vertical dive cannot catch a target behind it.
  `Dive.steerOverhead` turns heading even overhead for the Lancet dive and for a near-vertical Shahed/missile dive
  (`Autopilot.steer`, cos pitch ≤ 0.1), else misses up to 10 m (Lancet from its 700 m circle,
  `loiterLosingTargetAtRealHeightStillDives`) and up to 48 blocks (Shahed from 2 km,
  `DroneDiveTest.realScaleDiveOverTarget`). A shallower dive keeps the level-flight hold: turning back toward a point
  just passed is a full turn (`MissileSightlineTest`).
