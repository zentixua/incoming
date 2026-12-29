# Flight control of guided weapons

How the Shahed, the Lancet, the cruise missile and the B-2 turn, climb and dive (`guidance/`, `WeaponSpec.Handling`).
One law for every guided airframe: each weapon declares a few properties, and the law derives every turn, pull-up,
lead and margin from them, so a speed change alone re-derives the flight. The flight model is our own game model
(not physical, guide `not-physical.md`). Unguided flight (Grad, bomb) is `Ballistics`; the SAM interceptor keeps its
own guidance (`defense/Homing`) with the same turn law ω = a/v (`InterceptorSpec.pathTurnLimit`) and a body-rate cap
while slow (its tip-over after a cold ejection is not an aerodynamic turn).

## Published structure

Guided-missile and small-UAV control is a cascade (Zarchan, *Tactical and Strategic Missile Guidance*: guidance law →
commanded acceleration → flight-control system with lag and acceleration limit → kinematics; Beard & McLain, *Small
Unmanned Aircraft: Theory and Practice*: successive loop closure and the reduced guidance model):

1. **Guidance** turns geometry into a commanded acceleration normal to the velocity: a course loop on the heading
   error, fly-by waypoint switching with turn anticipation (Beard & McLain "fillets": the turn starts R·tan(Δψ/2)
   before the point), a flight-path-angle command from the height error for altitude, and proportional navigation
   for the dive, a = N·v²·sin ε / D (Zarchan; N = 3–5). Its N = 2 form is the arc tangent to the velocity through the
   target, the quantity Park, Deyst and How use for path following ("A New Nonlinear Guidance Logic for Trajectory
   Tracking", 2004). A dive that must arrive at a set angle uses impact-angle-constrained guidance (Ryoo, Cho and
   Tahk, "Optimal Guidance Laws with Terminal Impact Angle Constraint", J. Guidance, Control, and Dynamics 28(4),
   2005): the path is turned onto the line through the target at that angle and held on it; the turn onto a line is
   Beard & McLain's straight-line following with a fillet of the turn radius.
2. **Airframe and autopilot**: the achieved acceleration follows the command with a first-order lag τ, builds no
   faster than the airframe's load onset rate j (the g-onset rate of aviation, a rate-limited first-order response)
   and saturates at the load limit n·g, pushing nose-down far less than pulling. A bank-to-turn airframe turns by rolling its lift
   onto the commanded acceleration, tan φ = a_lat / (g·cos γ − a_n) in the flight-path frame (a level coordinated
   turn: ψ̇ = g·tan φ / v, Beard & McLain; Stevens, Lewis and Johnson, *Aircraft Control and Simulation*), at the roll
   rate, and turns with what that roll gives; a skid-to-turn airframe (cruciform missile) takes the lateral acceleration without rolling (Arrow, "An
   Analysis of Aerodynamic Requirements for Coordinated Bank-to-Turn Autopilots", NASA CR-3644, 1982; Arrow, J.
   Guidance, Control, and Dynamics 8(2), 1985: STT, BTT-45, BTT-90, BTT-180).
3. **Kinematics**: turn rate ω = a/v, radius R = v²/a. Terrain following uses the same limits: the clearance profile
   ahead is a reaction distance, then a climb line, laid over the terrain ahead.

## Mapping to our classes

| Block | Standard item | Ours |
|---|---|---|
| Properties | load n, dive load n_d, steering (bank- or skid-to-turn), cruise lift floor, roll rate p, response τ, load onset rate j, climb and descent angles, motor | `WeaponSpec.Handling(load, diveLoad, steering, liftFloor, rollRate, rollOnset, response, loadRate, climbAngle, descentAngle, accel, relax)`; `Envelope(accel, roll, lag, jerk, steering, floor, rollOnset)` per phase (push limit `Envelope.push`) |
| Course loop | ψ̇_c = Δψ / T_ψ | `FlightController.steerYaw/trackYaw`, `Autopilot.Turn` with T_ψ = `COURSE`·τ = 3τ; with a roll onset Δψ less what the roll-out still turns (`rollOut`) |
| Altitude | γ_c from the height error, limited by climb/descent and by a pull-out the load allows | `Craft.holdAltitude`: T = `HEIGHT`·`PATH`·τ, pull-out at `PULL_SHARE` of the load |
| Dive | PN in the vertical plane, N = 3 (N = 2 over an obstacle); where its own arc would pass vertical, the arc that turns vertical over the aim; gain capped within N lags of travel; inside one lag the command holds (blind range); dive envelope held in both planes until the nose is level and the acceleration fits the next one | `FlightController.arcPitch`, `flown` |
| Impact-angle dive (missile) | arrival angle ι declared; the fillet a = v²/r, r = (h·sin ι − y·cos ι)/(1 − cos(ι − θ)), onto the line through the aim at ι, then PN on the line | `Airframe.impactAngle`, `FlightController.lineDive`, `arrivalLine` |
| Waypoints | fly-by at R·tan(Δψ/2) + roll-in distance | `Route.lead`: fillet of the turn from where the craft comes in (a corner over 90° as 90°) bounded by the adjacent legs plus `Envelope.onset` |
| Path length | Dubins CS (turn, then the tangent) per leg, fillets at the corners, the reapproach; the missile: its own autopilot flown ahead | `Route.flown`, `MissileForecast`: time to impact, range |
| Lag and limit | first-order τ on each acceleration, changing by at most j a tick (`Envelope.respond`); ‖a‖ ≤ n·g; distances counted one response on take its mean delay `Envelope.delay` | pitch plane first (terrain and dive), the turn gets √(a² − a_n²) |
| Push limit | bank-to-turn cruise: lift ≥ 0.5·g·cos γ (est.), so a_n ≤ 0.5·g·cos γ nose-down; the dive's commanded pushover takes the whole load (skid-to-turn) | `Envelope.push`, `FlightController.steerPitch` (terrain hold, pop-up) |
| Roll and turn | bank-to-turn: φ → atan(a_lat / (g·cos γ − a_n)) within ±90° (BTT-90), φ̇ ≤ p; the path turns with (g·cos γ − a_n)·tan φ, within the load left; skid-to-turn (Lancet, every dive): φ → 0 at p, a_lat directly | `FlightController.rollFor`, `build/turn`; `turnBank` (the turn flown as a level bank, for `Envelope.onset`); bank saved, synced as `DATA_ROLL`, lerped on the client |
| Terrain sensor | sample by distance | `Autopilot.ReliefSensor`: every `SENSE_STEP` 8 blocks, no sooner than 4 ticks; the answer is held, the setting column's climb allowance shrinks as it comes closer |
| Terrain reach | reaction plus a few seconds | `Airframe.reliefLookahead` = `reliefSeconds` at cruise (missile 3.2 s, 512 blocks: the reaction before its climb line, `Autopilot.reaction`, is ~320 blocks, longer than a 256-block reach; the rest sees ~25 blocks of rise on the 7.5° line) |
| Attack | pop-up = pull-up to the climb angle + climb + dive committed at the climb top onto the arrival line | `Airframe.popUpRange`; `Attack(reattackMin, terminalRange)`; commit `MissileAutopilot.commit` |
| Re-attack | target inside the turn circle: extend and come back | `Autopilot.Reapproach` (final leg only) |
| Roll onset | φ̈ ≤ ṗ, and a rate from which it still stops at the bank asked for | `Envelope.rollToward` (`Handling.rollOnset`; NaN: at once) |
| B-2 | level changes by the altitude law, heading by the course loop; departure: a turn at its own load and a climb at the climb angle | `BomberAutopilot`: `Craft.holdAltitude`, `steerYaw` with `Autopilot.Turn.cruise`; `Handling.departure`, `Bombing.egressPull` |
| Exceptions | a rocket stage's programmed pitch-over and a falling bomb's fins (no wing load limit) | `slewToPitch`, `finPitch` (`LaunchProfile`, `IcbmEntity`, `BombDrop`) |

## Decisions

- **Loop separation.** Beard & McLain separate nested loops by 5–10× in bandwidth; we use 3τ for the course and path
  loops (our choice: a snappier turn entry on screen, damping ≈ 0.87 with the bank lag) and 2× that for height
  (damping ≈ 0.7).
- **Pitch plane first.** Terrain clearance and the dive must not lose load to a turn: the vertical command takes what
  it needs and the turn gets the rest. So an attack that pulls the whole load in the pitch plane cannot also turn: the
  missile's pop-up and the Shahed's dive start only on course (`Autopilot.onCourse`: heading error within one course
  loop of turn).
- **Load onset rate.** The first-order lag alone steps the pitch rate by f·a_c/v in the first tick of a new command
  (f = 1 − e^(−1/τ)): a Shahed-136 committing its 11.9 g dive would take 0.283 of it in one tick, ~760 °/s² of pitch acceleration at cruise speed. Two lags in series
  (critically damped second order) cut that step by only ~15 % at τ = 3 ticks, so the airframe declares a load onset
  rate (`Handling.loadRate`, g/s; NaN: the lag alone): the acceleration changes by at most j a tick, the pitch rate by
  at most j/v (`DiveOnsetTest`). A large command then builds over a ramp, and every distance counted one response on
  (turn onset and waypoint lead `Envelope.onset`, dive deadline `lastChance`, `turnTicks`, pop-up delay, `reaction`,
  `lineDive`'s turn anticipation `Envelope.coast`) takes the response's mean delay: τ within the rate's reach (Δa ≤ jτ),
  Δa/(2j) + jτ²/(2Δa) above it, for the load actually asked: the dive deadline's arc at dive speed asks a·(v/v_d)² at
  the present speed v, and a dive from cruise not yet committed takes a point only if its arc, one `Attack.diveLead`
  on, reaches it (`Autopilot.diveReaches`; else it flies past and comes back). The PN gain floor N·v·τ and the blind range keep τ: terminal corrections are small,
  within that reach. Only the Shahed-136 declares a rate (25 g/s est.); the other airframes fly the lag alone.
- **Roll onset.** A small airframe takes up its roll within a tick or two; a large one has inertia about its long axis. `Handling.rollOnset` (°/s²)
  bounds how fast the roll rate changes, and the rate never exceeds what can still be stopped at the bank asked for, so the bank grows from
  nothing and settles without passing its mark. `Envelope.onset` counts the later turn (p/2ṗ), and the heading loop ends a turn earlier by
  what the wings still turn on their way level (`FlightController.rollOut`, turn anticipation): a loop slowed down instead chased the target to the
  last and dropped at 40° of bank. For the same reason the run is held, wings level, once it passes within the 20 blocks the bomb steers aside
  (`BomberAutopilot`), and a route's last leg has room for two leads of a turn. Only the B-2 declares one (`BomberFlightTest`).
- **The B-2's two loads.** On the way in its load sets how near a target it can still turn onto, so it stays the game's 8.55 g (687 blocks). Nothing
  presses it on the way out: 1.2 g sideways (1.6 g in all, bank 50° at most, est.), 10 s of turn, 4900 blocks of radius, some 27° off its course.
  The pull into the climb comes out of the same load, so it takes 0.3 g: harder, the wings wait half over until the climb is reached. A
  departure begun in a harder turn (a recall) rolls out of that one first (`FlightController.within`).
- **Lateral lag on the acceleration, not the bank.** The lateral acceleration follows its command with τ; the roll
  follows it, limited by the roll rate, and the turn follows the roll. A lag on the bank alone lets a fast-rolling airframe (Lancet, 400°/s est.)
  overshoot its dive corrections.
- **Push limit (cruise lift floor).** Winged airframes and cruise missiles push far less than they pull. A
  bank-to-turn airframe's cruise envelope keeps its lift at or above 0.5·g·cos γ (`Handling.liftFloor`, est.), so the
  terrain hold and the pop-up push nose-down by at most 0.5·g·cos γ. Without it the missile's terrain hold pushed with
  its full 4.5 g over crests, the lift went to about −3.5 g, and the roll that carries a turn, atan(a_lat / lift), met
  its singularity: the missile rolled past 90° in 6 of 12 routed hilly flights (peak 114°). With the floor the lift
  stays positive in cruise and the roll within ±84° (missile; Shahed ±76°): no singularity, no branch.
- **Roll law (BTT-90) and the turn from the roll.** The roll puts the lift on the commanded acceleration in the
  flight-path frame: tan φ = a_lat / (g·cos γ − a_n), within ±90° (Arrow's BTT-90). A level turn banks atan(a/g); a pull
  or a push alone rolls nothing; a dive that is not turning has no bank. The path turns with what the roll gives,
  (g·cos γ − a_n)·tan φ, within the load the pitch plane leaves: path and roll are one model, and a craft rolls in
  before it turns and keeps turning until it rolls out.
- **The dive steers skid-to-turn (bank-to-turn cruise, skid-to-turn homing; measured).** The dive pushes with its
  whole load (the commanded pushover), and its line flies near zero g, so its lift passes through zero: there no roll
  law serves. BTT-90 swings the roll toward ±90° for a hair of turn (a 0.0001 blocks/tick² correction at 0.0005 of lift
  rolled the missile 4.8°) and, rolling before it pulls, holds the turn while the roll comes round: a missile banked
  65° in a turn when its pushover began flew 15 ticks without turning and missed by 21 blocks
  (`missile_rail.point.hill.0`); holding the push until the roll had come round delayed the pushover and crashed
  close dives (`MissileSightlineTest`). Rolling inverted and pulling (roll from atan2 of the commanded vector) rolled
  every dive 100–350° and 792 of 5081 random Shahed flights hit (missile 4851 of 4919). So the dive's small terminal
  corrections take lateral acceleration directly, the wings rolling level at the roll rate: every dive hits, its roll
  only eases toward level.
- **Steering is the airframe's.** The Lancet's tandem X-wings are a cruciform skid-to-turn airframe: lateral
  acceleration without roll, so neither its orbit nor its dive banks. The Shahed (delta wing), the cruise missile
  (folding wings) and the B-2 bank to turn.
- **Loiter circle.** A loitering munition circles at a comfortable load, not its limit: the circle is the one a
  declared loiter load of 0.58 g gives (`Loiter.loiterLoad`, what a 30° level bank carries; est.: a loiter well inside
  the load limit; a skid-to-turn airframe has no bank to declare) at cruise over the target's present speed,
  R = (v + u)²/(g·n_l), capped so the circle stays inside the target's ticking area (`FlightTickets`
  reach less `Orbit.TOLERANCE`) and so the dive from it starts at least at the dive pitch (h / tan 40°), and never
  below what the turn needs to hold the circle over a moving target (`Handling.orbitHold`, margin over (v + u)²/a).
  At the Lancet's game speed the 30° circle (181 blocks) never fits, so the dive-pitch cap sets it: 54 blocks over a
  still target, ~1.96 g of skid (a lateral load a level bank would need 63° for). u is the tracked target speed eased
  with the time constant of one radian of the circle (`Orbit.easeTargetSpeed`): a sprint widens the circle and a stop
  brings it back within seconds; a teleport-filtered hop barely moves it. Salvo Lancets divide the radius by
  1..1 + spread to stack.
- **Turn circle.** Its centre sits one roll-in distance ahead (`Envelope.onset` from the current bank) and R to the
  side; a target inside it on the final leg latches a fly-on (`Reapproach`) until it is `turnReach` = hypot(onset, R)
  + R away, then the craft turns back. A latch, not a per-tick test: at the circle's edge a per-tick test flips and
  the craft orbits at 2R. Waypoints are flown by, never re-approached. Within the reattack range (the dive radius at
  cruise speed) a dive from cruise (the Shahed)
  takes the target only where it reaches it (`Autopilot.diveReaches`): turning the path to
  vertical takes R·(1 − sin γ) of horizontal range at the dive load, and a nearer target below that arc is overflown
  (a Shahed routed through its own aim starts its final leg with the aim nearly below and would come down 25–28 blocks
  past it), so before the dive commits the craft flies on and comes back as for a target inside the circle.
  A pop-up (the missile) asks the same at any range before it begins, on the arc at dive speed (`Attack.diveRadius`), and
  its turn circle counts at any range until then (`Attack.swing`): leaving its launcher at the climb angle and pushing by
  half a g, it rises some 300 blocks before it comes down to cruise height, so it rolls out over a near target too high
  for its dive, and a dive begun there passes 40-60 blocks over it. It descends as it flies past and comes back at cruise
  height. The pop-up's pull leaves the last degrees of the turn the load they ask for, down to `Autopilot.PULL_SHARE`: a
  pull from a steep descent lasts until the dive, which takes the whole load again.
- **Dive commit.** A clear line dives as soon as the approach allows it; a blocked line waits until the N = 2 arc,
  counted one lag of travel on, needs the whole dive load (`lastChance`), or, for a covered aim, until overflight. No loop over a covered target. That arc ends turned 2ε from the path; where it would pass the 89° pitch
  stop, the path can only turn down to vertical, which takes R·(1 − sin γ) of horizontal travel, and that is the
  deadline.
- **Declared arrival angle.** The missile's dive arrives at its airframe's arrival angle ι (60°), not at whatever
  angle PN from a low climb gives (PN from the climb top arrives at about the line-of-sight angle, ~45° from a 10 g
  arc). The pop-up range follows from it: pull-up, climb at the climb angle, and at the commit point an arc at the
  dive load and dive speed (radius R_d) that turns the path from the climb angle γ onto the line, R_d·(sin ι + sin γ)
  forward and R_d·(cos γ − cos ι) down, leaving N response lags of travel on the line for PN to finish. The commit is
  tested at the climb top, counted one response lag of travel on: the circle tangent to the path at the dive radius
  and the tangent from the aim to it give the line the arc reaches (`arrivalLine`). The dive commits once that line
  is as steep as ι, or once climbing on would leave less than N lags on the line (a short approach, a retarget inside
  the pop-up range: it climbs at once and commits at the steepest line it still reaches), or once the aim lies inside
  the circle. A blocked line keeps the missile climbing (`Sightline`): the arc and the line are convex above the
  straight line to the aim, so a line clear at the commit stays clear.
- **Steep dive.** Where the flown arc would pass the pitch stop, the dive flies the arc that turns vertical right
  over the aim, a = v²·(1 − sin θ)/h. PN with gain N ends its path turned to (Nλ − θ)/(N − 1), so the stop test uses
  the N being flown: N = 3 in the open, N = 2 for a dive committed over an obstacle (a blocked line or a forced
  steep dive), where PN would aim beyond vertical, the nose stops at the limit, the aim drifts behind it, and the
  early pull drops the path onto the roof of the house. The widest arc that still ends over the aim is the highest
  path over it. Testing N = 2's end while flying N = 3 switches late and slams the nose into the stop (Lancet
  5.9°/tick in one tick).
- **Gain near the aim.** PN's command grows as 1/D; within N response lags of travel it outruns the airframe and
  flips the nose back and forth in the last ticks. The distance in the gain stops shrinking at N·v·τ; within one
  lag of travel the command holds (blind range). `ManeuverLawTest.diveHoldsOneSenseOfPitch`.
- **One envelope at a time.** A dive keeps its whole envelope (load, push, lag, skid-to-turn) in both planes, whatever
  ends it (a cancelled dive, a retarget, a pop-up), until the nose is level and the acceleration it flies already fits
  the next envelope; that one then takes over in both planes (`FlightController.flown`). The cruise load would need
  twice the height to pull out of the same dive, and a pitch plane handed over before the acceleration fits is cut to
  the cruise limit in one tick (Shahed −5.3 g to −2.0 g) while the turn already banks by the cruise law.
  `ManeuverLawTest.cancelledDiveHandsOverWhole`.
- **Reach margin.** A target counts as inside the turn circle only by more than the craft's reach pad: the turn passes
  within reach of a point closer to the circle. A point dead ahead at the roll-in distance lies on the circle, and a
  hair of sideways offset would cancel a dive for a tick.
- **Sharp waypoint.** A corner sharper than 90° starts as a right-angle one, one radius before the point: its
  fillet would start ever farther out (tan(Δψ/2) grows without bound) and pass the point at R·(1/cos(Δψ/2) − 1),
  never near it.
- **Lead from the inbound direction.** The craft flies at each point, not along the planned leg (no cross-track
  loop), so the fillet's Δψ is measured from where it comes in. Out of a detour hairpin on the missile's 580-block
  radius it meets the entry point tens of degrees off the leg; the leg's own corner of a few degrees would give no
  lead, and the craft would fly over the point with the target inside its turn circle and loop.
- **Path as flown.** Time to impact and range count the path the law flies (`Route.flown`): a turn circle then the
  tangent to each point, the fillet at each corner, a turn point inside the turn circle passed on the turn, and for a
  Shahed the reapproach by the autopilot's own test (`Route.Turning`: inside the circle by more than the
  reach pad, beyond the reattack range, or already extending; out to `turnReach`, then the turn back). A craft
  launched away from its target or routed through a hairpin flies up to several times its straight legs, and counting
  the legs would announce it at a fraction of its flight time and give it too little range. Within the reattack range
  the target counts straight once the dive is committed or where it reaches it (path angle and height above the
  target, `Route.Turning`), as the autopilot does not loop there, so the estimate does not jump near impact; otherwise
  it counts the fly-out and the turn back.
- **The missile's forecast.** Whether a missile near its target dives or flies past hangs on its height, speed and turn on
  arrival, and a loop doubles a short flight; geometry with a height profile called it wrong on 3 % of random routes from a
  launcher. So its time to impact and range come from its own launch law and autopilot flown ahead on copies, over level
  ground at the aim (`MissileForecast`: within 20 ticks on random routes; an airburst ends it on the first pass), again after each twentieth of the flight,
  about twenty simulated ticks per tick at any range. `Route.lineStart` keeps the geometry with the
  latched extension for the approach strip.
- **Route plan.** A turn sharper than 90° onto the final leg ends R·(tan(Δψ/2) − 1) further along it, so the entry
  point moves out by that much, at most to half the route length (`Route.plan` with a radius).

## Numbers

Units: block = metre, g = 9.81 m/s² = 0.0245 blocks/tick². The B-2 takes the load its turn had at its game cruise, so
its radius stays; Shahed and Lancet take plausible airframe loads (estimates, `WeaponSpec.DRONE_HANDLING`,
`LOITER_HANDLING`), so the Shahed's level-turn bank is the real atan(n) and the Lancet, skidding, does not bank; the
missile takes a chosen game value (no published load factor for a Tomahawk or Kh-101). The Shahed's 2 g gives
128-block turns at its game cruise, where a 40-block radius needed about 6 g: the trajectory follows the airframe.

| Weapon | v cruise / dive, m/s | n / n_d | R cruise / dive, blocks | bank | p, °/s | τ, s |
|---|---|---|---|---|---|---|
| Cruise missile | 160 / 200 | 4.5 / 10 | 580 / 408 | 77° | 90 (est.) | 0.15 (est.) |
| Kh-101 | 160 / 200 | the cruise missile's airframe numbers | 580 / 408 | 77° | 90 (est.) | 0.15 (est.) |
| Shahed-238 | 150 / 170 | 4 (est.) / 14 | 574 / 211 | 76° | 190 | 0.15 |
| Shahed | 50 / 70 | 2 (est.) / 11.9 | 128 / 42 | 63° | 190 | 0.15 |
| Lancet | 32 / 80 | 3 (est.) / 22.8 | 35 / 29 | 0 (skid) | 400 (est.) | 0.1 |
| B-2, way in / away | 240 | 8.55 / 1.2 (est.) | 687 / 4900 | 83° / 50° | 40, onset 40 °/s² (est.) | 0.25 |

Missile at game speed: the pop-up starts 1411 blocks out (`terminalRange`), the final leg is 1486 blocks, the
re-attack bound 261 (the dive radius at cruise speed). A 63° waypoint turn starts ~360 blocks before the point and
banks up to 77°; a salvo's lanes bulge at most ~11 blocks outward at the corner. After a pop-up the dive arrives at
60° and clears a house up to 60° above the target seen from it; a retarget closer than the pop-up range arrives at the
steepest line it still reaches: 41° from 870 blocks, 28° from 600, 6° from 170 (`MissileSightlineTest`).

Terrain sensor cost (missile scenarios, seed 0, ready chunks; one corridor measurement every 4 ticks per missile):
281 µs mean, p99 < 640 µs at the 512-block reach, against 161 µs and < 520 µs at 256 blocks. A full default salvo of
30 missiles in flight averages ≈ 2.1 ms per server tick on its sensors (≈ 1.2 ms at 256 blocks).

## Checks

`ManeuverLawTest` (load at or under the envelope, steady level nose, bank within the roll rate, no circling, radius
v²/a at two speeds), `AutopilotPropertiesTest` (1 500 random flights, all hit), `DroneDiveTest` (a Shahed reaches an open point
behind a house up to 70 blocks tall, 12–190 blocks before it), `MissileSightlineTest`,
`RouteTest` (fillets, sharp corners, the path as flown), `BomberFlightTest`, `SalvoLanesTest`, `OrbitTest`, `ClimbOutTest`, `WeaponSpecTest`, `FlightScaleTest`.

## Limits

- The B-2's game turn on the way in (8.55 g: a routed corner, a target given late) shows its honest bank, 83°; a real B-2 load (≈ 2.5 g) would turn
  on ≈ 2.3 km.
- No roll rate, load limit or bank limit of the B-2 is published. The roll is set by the nearest published measure: NASA TN D-5957 (Holleman, 1970, *Flight
  Investigation of the Roll Requirements for Transport Airplanes in Cruising Flight*): about 20 °/s is satisfactory to pilots with a time constant of at
  most 1.8 s, about 40 °/s with 0.3-0.4 s the best.
- Lift falling with speed below corner speed is not modelled; launch turns stay gentle by guidance.
