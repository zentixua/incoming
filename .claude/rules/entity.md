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

## Decisions
- **Flight and air defense use our own game model** (Artem, 21.10): plausible and serious, not 1:1 real flight specs,
  guidance, radar or damage models. Shared class laws in `guidance/`; game numbers in `WeaponSpec.Handling`,
  `Ballistic`, marked "not physical".
- **The trajectory follows from the airframe's properties** (Artem, 05.12, permanent): a weapon declares speeds, load
  limits (cruise and dive), roll rate, response lag, climb and descent angles; one shared law derives turn rate,
  radius, bank and every manoeuvre distance (waypoint lead, pop-up, dive commit, reapproach, lanes), so a speed change
  alone re-derives the flight. No per-tick angle or rate constants, no per-weapon steering numbers: a path that looks
  wrong changes a property or the shared law. Exception: a rocket stage's programmed pitch-over (`WeaponSpec.LaunchProfile`,
  the ICBM gravity turn in `IcbmEntity`) and the falling bomb's fins (`BombDrop`) slew the nose by gain and rate
  (`FlightController.slewToPitch`/`finPitch`): a thrust-vector or fin program, no wing load limit.
- Speeds: game values in `WeaponSpec.Airframe` (blocks/tick at flight scale 0, blended toward real by
  `strike/FlightScale`), interceptor in `defense/InterceptorSpec`; MLRS and bombs are ballistic with drag
  (`Ballistics.GRAVITY`).
- `DroneEntity` and `CruiseMissileEntity` each carry two weapons (Shahed-136/-238, Tomahawk/Kh-101): the weapon comes from the entity type, every number from its
  spec. A faster airframe on the Shahed's law needs height and slow thrust in proportion (`WeaponSpec.SHAHED_238`): its dive arc is planned at cruise speed.
- Shahed and missile have no moving-target lead; `Dive.intercept` only for the Lancet dive (Artem, 21.10).

## Flight law (`guidance/FlightController`, `docs/design/flight-control.md`)
- The doc maps the law (PN dive, BTT-90 roll, cruise lift floor, skid-to-turn dive, lag, Dubins path length). Pitfalls
  it guards: never let cruise push past `Handling.liftFloor` or derive the turn apart from the roll (the missile rolled
  past 90° over crests); the dive gain's distance floors at N·v·lag (1/D outruns the airframe and reverses the nose); a
  dive ended by anything (cancel, retarget, pop-up) keeps its whole envelope in both planes until the nose is level and
  the acceleration fits the next one (`FlightController.flown`, `cancelledDiveHandsOverWhole`). The N = 2 flag over an
  obstacle (`Sightline.overObstacle`) is captured before TERMINAL forgets the sightline. `ManeuverLawTest`.
  Accelerations change at most by the load onset rate (`Envelope.respond`, `Handling.loadRate`, `DiveOnsetTest`); a
  distance counted "one response on" takes `Envelope.delay` of the load actually asked, never the bare lag: the
  dive deadline counts the load its arc asks at the present speed (the whole dive load committed a Shahed early into a
  wide arc onto a roof edge, `DroneDiveTest`), the reapproach asks a dive from cruise to reach its point one
  `Attack.diveLead` on (a Shahed coming on course 29 blocks out overshot).
- `Route`: a corner over 90° leads as a right angle; the lead's turn is measured from where the craft comes in, not along
  the leg; `flown` (the path as flown) gives time to impact and range, since counting straight legs announces a hairpin
  route at a fraction of its flight and cuts its range; a turn point inside the turn circle is passed on the turn; the
  reapproach follows the autopilot's own test and latch (`Route.Turning`, `RouteTest`, scenario `missile_rail.point.beside`).
  The missile's time to impact and range are its own autopilot flown ahead (`MissileForecast`): geometry misjudges
  whether it dives or loops near its launcher. A decision added to `MissileAutopilot` must be in its `save`, or the
  forecast flies without it.
- Operator route `strike/Waypoints` (limits checked by `ServerActions.routeProblem`); pop-up after points only for
  `Route.byOperator`. `Orbit`: circle from the loiter bank, capped by the ticking area and dive pitch, over the target's
  eased present speed (`Orbit.easeTargetSpeed`), never a latched maximum. `Mission` spends range by actual travel, so
  waiting costs nothing. `Autopilot`, `DroneAutopilot`, `MissileAutopilot` hold no Minecraft types.
- Terrain: `Autopilot.reliefAhead` (3-wide `Corridor` over the predicted turn path); `ReliefSensor` samples every
  `SENSE_STEP` and holds the answer between (a per-tick ramp toward each new answer shakes the nose at 5 Hz); out of
  world the relief reads `util/TerrainSurvey` (pending = world bottom). It is the dearest part of a swarm: a chunk whose highest column
  (`Relief.top`) cannot change the answer is passed unread, yet always asked for, since asking orders it (`CorridorTest`).
- `ClimbOut` (Lancet before the orbit): if a straight climb cannot clear a column by 1 block it circles at the turn
  limit (orbit side unless only the other side is clear, `Corridor.both`; never judged by the part of the circle it
  leaves first); under a roof it neither circles nor climbs. `ClimbOutTest`, `loiter_rail.point.hill.11`.
- Attack: a blocked sightline (`Craft.clearAlong`) means no attack: the missile stays in pop-up, the Shahed cruises
  without climbing (a climb raises the nose and prevents a timely dive). Forced at `Autopilot.lastChance` or, for a
  covered aim only (`Craft.covered`), on overflight within one turn time (`Autopilot.overflight`): from high above the
  first never fires and a covered line never opens. Forcing an uncovered aim drives the Shahed into the building beside
  it (`ShahedCityGameTests`). The missile's attack and the Shahed's dive start only on course (`Autopilot.onCourse`):
  pulling the whole load in the pitch plane leaves the turn none.
- Target inside the turn circle on the final leg: `Autopilot.Reapproach` latches fly-on, then turns back;
  also where an uncommitted dive from cruise cannot reach an aim ahead (`Autopilot.diveReaches`, via = aim,
  `DiveOverOwnAimTest`), and a missile whose pop-up has not begun and whose dive cannot reach the aim from its height
  (off the launch climb, ~300 blocks up; scenario `missile_rail.point.waypoints`); waypoints are
  flown by. Inside means by more than `reachPad`: an aim dead ahead at roll-in distance lies on the circle, and a hair
  of offset would cancel a dive for a tick (`DroneDiveTest`). A retarget ends the dive
  and decides the attack anew (`retarget` of both autopilots): flown on, the old dive met the ground on its way; a dive off a cancelled
  one starts faster and with the nose still rising (`Attack.at`, `FlightController.pitchRate`, `droneRetargetedInItsDiveHits`). Guards: `MissileBuildingGameTests`,
  `AutopilotPropertiesTest` (random flights, every one hits).
- Straight approach only while the nose can finish turning: no bypass of a target-adjacent wall steeper than the
  missile's arrival line (`MissileSightlineTest`), a tall building close to the target (Shahed) or a roof over the target
  (guide).
- An aim that hangs in open air though the order did not (a round's own miss or scatter shifted it off a wall) is not where an impact fuze fires: the
  round flies on to what stands within 64 blocks behind it (`StrikeProjectile.beyond`, `AirAimGameTests`). An order at a place in the air
  (`at x y z`) bursts there: the place of the order goes along with the round (`StrikeService.Ordered`).
- Pitch is capped at ±89°: the residual drift follows the heading, so a vertical dive cannot catch a target behind it.
  `Dive.steerOverhead` turns heading even overhead for the Lancet dive and a near-vertical Shahed/missile dive
  (`Autopilot.steer`), else misses of metres to tens of blocks (`loiterLosingTargetAtRealHeightStillDives`,
  `DroneDiveTest.realScaleDiveOverTarget`). A shallower dive keeps the level-flight hold: turning back toward a point
  just passed is a full turn.

## Weapons
- Bunker buster: Young penetration; on entry a block-path `plan` (medium from data map `incoming:penetration`, law
  `warhead/Penetration`) followed in time; void sensor after some solid; unready chunk ahead detonates in place; path
  unsaved, replanned after load. An axial remainder inside a block but outside its shape below `GRAZE` is float error,
  not void, else angled same-medium crossings restart the Young layer (`bomb_oblique`).
- ICBM: first stage only (sources in `WeaponSpec.NUKE` javadoc, `WeaponSpec.Ascent`); shorter strikes shorten the boost
  (`IcbmArrival.boost`); virtual off ticking chunks, no target area, ahead chunk by ground heading. GameTests must remove
  it (`StrikeGameTests.removeIcbm`).
- `BomberEntity` (steered by `guidance/BomberAutopilot`) flies off-world after release until unwatched; it leaves the ticking chunks in mid-roll, so what
  the roll goes by is saved with the flight (`BomberFlightTest`).  `DebrisEntity`: block piece or real-size `WreckPart`.

## Pitfalls
- `ChunkHold` takes the ahead chunk only at launch, while watched (`FlightTickets.watched`, by distance, not `seenBy`)
  and once the target area ticks; otherwise it drags ticking chunks across the map and shifts arrival by a tick.
- World movement only via `moveAlong` (ticket follows chunk): `setPos` into a non-ticking chunk makes flight endless with
  tickets held to shutdown (`virtual_risen_ground`). Take tickets before entry (`holdChunks`); a failed entry releases
  only via `discard`; `VirtualFlights.tick` catches return failures or the world tick crashes.
- `onRemovedFromLevel` also fires when a chunk stops being served; an invisible entity unloads with its chunk without it,
  and unload never calls `remove`. Release tickets in both; check the step at the ticking edge (`leavesTickingChunks`):
  a non-ticking chunk leaves the projectile stuck.
- `TargetAreaHold` belongs to the mission UUID: `VirtualFlights.park` copies, `handOverTargetArea`, then removes the old
  entity (which releases only its `ChunkHold`). Tickets do not persist through restart. `AreaHandoverGameTests`.
- An off-world projectile is an entity object outside the world (`isVirtual()`): never add it (duplicate UUID); `park`
  makes a new entity from the saved tag at every ticking edge, so find by UUID. Everything a flight decides by
  (controller dive envelope, `Reapproach`, `Sightline`, obstacle, missile arrival) is saved; sensor readings are measured
  again. A copy without the reapproach latch circles its aim until its range runs out (`ParkedFlightTest`).
- Return samples every block over 5 flight ticks (4-block steps miss walls); `pathEnd` stops at the target (terrain
  beyond lifts a missile onto a cliff). Floor `groundCrossing`: ready heightmap, else sea level (`getBaseHeight` costs
  ~3 ms/point, never per tick; `Level.getSeaLevel` is always 63); down to `BELOW_AIM` under the target; ballistics below a
  risen floor hits the surface overhead, guided `climbs`; never below world bottom. Cave targets below the heightmap are
  unreachable.
- Round on a craft rail (`rideRail`): re-placed each tick on the rail's world point via `moveAlong` (no range spent), on
  the client on its own craft pose (`clientRail`; Sable ticks client sub-levels before `tickEntities`): server positions
  lag the pose 1-2 ticks and the round would slide. `leaveRail` moves fuze arming origin and launch gate to the release
  point; release keeps the craft's body velocity along the nose (`Launcher.velocity`; cross-nose part dropped, not
  physical, guide deviation list). Never derive it from pose steps: Sable moves the pose on its own physics steps.
- A lying wreck (`DebrisEntity.Rest`, server and client) skips gravity and `move` while still on the ground; it compares
  the columns under its box (two layers deep: fence and wall posts reach 1.5 blocks) with those it fell asleep on and
  runs a full pass when one changes, it moves or gets velocity, a craft comes within `REST_CRAFT_REACH`, and every
  `REST_RECHECK`. The craft check runs every tick: Sable pushes an entity only inside its own `move`, so a sleeping wreck
  would let an arriving hull pass through (`wreck_rest_craft`). Never loads a chunk. `wreck_rest`.
- **One clock for all that flies** (`Playout`; Valve's and Gaffer's snapshot interpolation): the client shows a flight some ticks behind the server and evenly, however the
  packets come: a fixed lag, pulled to by 5 % of the speed, bounded prediction past the last word (longer through a stall), never backward; on the last dive no lag (`diving`),
  or the body flies into its own fireball. An entity feeds it by positions (`ArrivalQueue`: the n-th received is server tick n; predict from the last received one and its step,
  never from the own position: it drifts hundreds of blocks below 20 TPS), a far flight by packets with the server's tick (`client/flight/FarPath`: a cubic between them), one tick
  more behind them, since a packet is a tick fresher: so both are shown at one moment, two ticks behind. After a long quiet spell the rate restarts, a round that stood shows
  the newest position; big jumps are immediate. Never draw a far flight where its packet has it: it stands and jumps by up to 4 ticks. `UnevenLineTest`, `ArrivalQueueTest`; in
  the game `diag line=3`, `diag flown=1` with `film`, and `tools/flown.py --frames`. First-frame rotation comes from the spawn packet (`recreateFromPacket`), or the
  model turns from south.
- **It passes both ways on that clock.** From far into view the entity takes over the far flight's own way and clock (`ArrivalQueue.Way`, interceptors too), so it may stand over a chunk the client does not hold and is
  always ticked there (`isAlwaysTicking`); in its last dive it hurries (`Playout.HURRY`), since a near blast does not wait: the server's first
  position is the place it came at once more, so without it the entity stands two ticks. Out of view `FarPath` takes over the entity's own clock; the first packet goes in the
  tick the client loses the entity (`FarFlights.onStopTracking`), not at the next period: nothing was drawn till then. A new far flight takes the clock of the one nearest to it
  (a bomb: its carrier's). `ComeInFlightTest`, `LeaveFlightTest`, `FarPathTest`.
- **A far flight's end is on its clock:** it flies on to the blast or the hit, and what is shown of that waits for it, a tick to four (`FlightTracks.landed`, `intercepted`). An entity's
  blast is shown as it comes. The server tells of no other end: every fourth tick's packet holds all far flights of the player (`whole`, the last one empty), and who is not
  in it is gone.
- What a carrier releases in flight (B-2's bomb, spent booster) is shown on the carrier's clock and passes to its own (`Release`): a client learns of a new
  entity at once but shows the carrier `LAG` ticks behind, so without it the bomb stands tens of blocks ahead of the nose. A new release from a moving
  carrier sends its `Release` as entity data (defined last: recordings name entity data by order). What is released off-world comes in together with
  its carrier (`Release.TOGETHER`), and both have one tracking range. A Flashback recording holds
  places as the recording client drew them, seat and clock included: `ArrivalQueue.recorded` adds neither again. `ReleaseTest`, batch `release`.
- Clients see an entity only within `min(clientTrackingRange, render distance)`; beyond it the projectile camera shows
  the telemetry map. Slow cloud generation can keep a projectile 90 blocks away off-world: not a bug.
