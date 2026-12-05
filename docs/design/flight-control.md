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
   Tracking", 2004).
2. **Airframe and autopilot**: the achieved acceleration follows the command with a first-order lag τ and saturates
   at the load limit n·g. A bank-to-turn airframe turns horizontally by banking: coordinated turn ψ̇ = g·tan φ / v
   (Beard & McLain; Stevens, Lewis and Johnson, *Aircraft Control and Simulation*), the bank moving no faster than
   the roll rate.
3. **Kinematics**: turn rate ω = a/v, radius R = v²/a. Terrain following uses the same limits: the clearance profile
   ahead is a reaction distance, then a climb line, laid over the terrain ahead.

## Mapping to our classes

| Block | Standard item | Ours |
|---|---|---|
| Properties | load n, dive load n_d, roll rate p, response τ, climb and descent angles, motor | `WeaponSpec.Handling(load, diveLoad, rollRate, response, climbAngle, descentAngle, accel, relax)`; `Envelope(accel, roll, lag)` per phase |
| Course loop | ψ̇_c = Δψ / T_ψ | `FlightController.steerYaw/trackYaw`, `Autopilot.Turn` with T_ψ = `COURSE`·τ = 3τ |
| Altitude | γ_c from the height error, limited by climb/descent and by a pull-out the load allows | `Craft.holdAltitude`: T = `HEIGHT`·`PATH`·τ, pull-out at `PULL_SHARE` of the load |
| Dive | PN in the vertical plane, N = 3 (N = 2 over an obstacle); where its own arc would pass vertical, the arc that turns vertical over the aim; gain capped within N lags of travel; inside one lag the command holds (blind range); dive load held until the nose is level | `FlightController.arcPitch`, `holdPitch` |
| Waypoints | fly-by at R·tan(Δψ/2) + roll-in distance | `Route.lead`: fillet of the turn from where the craft comes in (a corner over 90° as 90°) bounded by the adjacent legs plus `Envelope.onset` |
| Path length | Dubins CS (turn, then the tangent) per leg, fillets at the corners, the reapproach | `Route.flown`: time to impact, range |
| Lag and limit | first-order τ on each acceleration; ‖a‖ ≤ n·g | pitch plane first (terrain and dive), the turn gets √(a² − a_n²) |
| Bank | φ_c = atan(a_lat/g), φ̇ ≤ p; ψ̇ = g·tan φ / v_h | `FlightController.build/turn`; bank saved, synced as `DATA_ROLL`, lerped on the client |
| Terrain sensor | sample by distance | `Autopilot.ReliefSensor`: every `SENSE_STEP` 8 blocks, no sooner than 4 ticks; the answer is held, the setting column's climb allowance shrinks as it comes closer |
| Terrain reach | reaction plus a few seconds | `Airframe.reliefLookahead` = `reliefSeconds` at cruise |
| Attack | pop-up = pull-up to the climb angle + pushover + dive | `Airframe.popUpRange`; `Attack(reattackMin, terminalRange, popUpMinRange)` |
| Re-attack | target inside the turn circle: extend and come back | `Autopilot.Reapproach` (final leg only) |

## Decisions

- **Loop separation.** Beard & McLain separate nested loops by 5–10× in bandwidth; we use 3τ for the course and path
  loops (our choice: a snappier turn entry on screen, damping ≈ 0.87 with the bank lag) and 2× that for height
  (damping ≈ 0.7).
- **Pitch plane first.** Terrain clearance and the dive must not lose load to a turn: the vertical command takes what
  it needs and the turn gets the rest. So an attack that pulls the whole load in the pitch plane cannot also turn: the
  missile's pop-up and the Shahed's dive start only on course (`Autopilot.onCourse`: heading error within one course
  loop of turn).
- **Lateral lag on the acceleration, not the bank.** The lateral acceleration follows its command with τ; the bank is
  atan of it, limited by the roll rate. A lag on the bank alone lets a fast-rolling airframe (Lancet, 400°/s est.)
  overshoot its dive corrections.
- **Turn circle.** Its centre sits one roll-in distance ahead (`Envelope.onset` from the current bank) and R to the
  side; a target inside it on the final leg latches a fly-on (`Reapproach`) until it is `turnReach` = hypot(onset, R)
  + R away, then the craft turns back. A latch, not a per-tick test: at the circle's edge a per-tick test flips and
  the craft orbits at 2R. Waypoints are flown by, never re-approached.
- **Dive commit.** A short approach dives when PN with N = 3 would need the whole dive load (`withinTurn`); a blocked
  line waits until the N = 2 arc, counted one lag of travel on, needs it (`lastChance`), or, for a covered aim, until
  overflight. No loop over a covered target. That arc ends turned 2ε from the path; where it would pass the 89° pitch
  stop, the path can only turn down to vertical, which takes R·(1 − sin γ) of horizontal travel, and that is the
  deadline.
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
- **Dive envelope until level.** A dive keeps its dive load until the nose is level again, whatever phase follows
  (a retarget mid-dive): the cruise load would need twice the height to pull out of the same dive.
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
  Shahed or missile the reapproach by the autopilot's own test (`Route.Turning`: inside the circle by more than the
  reach pad, beyond the reattack range, or already extending; out to `turnReach`, then the turn back). A missile
  launched away from its target or routed through a hairpin flies up to several times its straight legs, and counting
  the legs would announce it at a fraction of its flight time and give it too little range. Within the reattack range
  the target counts straight, as the autopilot does not loop there, so the estimate does not jump near impact.
- **Route plan.** A turn sharper than 90° onto the final leg ends R·(tan(Δψ/2) − 1) further along it, so the entry
  point moves out by that much, at most to half the route length (`Route.plan` with a radius).

## Numbers

Units: block = metre, g = 9.81 m/s² = 0.0245 blocks/tick². Shahed, Lancet and B-2 take the loads their turns had at
their game cruise, so their turn radii stay; the missile takes a chosen game value (no published load factor for a
Tomahawk or Kh-101).

| Weapon | v cruise / dive, m/s | n / n_d | R cruise / dive, blocks | bank | p, °/s | τ, s |
|---|---|---|---|---|---|---|
| Cruise missile | 160 / 200 | 4.5 / 10 | 580 / 408 | 77° | 90 (est.) | 0.15 (est.) |
| Shahed | 50 / 70 | 6.36 / 11.9 | 40 / 42 | 81° | 190 | 0.15 |
| Lancet | 32 / 80 | 3.42 / 22.8 | 31 / 29 | 74° | 400 (est.) | 0.1 |
| B-2 | 240 | 8.55 | 687 | 83° | 160 | 0.25 |

Missile at game speed: the pop-up starts 813 blocks out (`terminalRange`), the final leg is 1486 blocks, the
re-attack bound 232. A 63° waypoint turn starts ~360 blocks before the point and banks up to 77°; a salvo's lanes
bulge at most ~11 blocks outward at the corner. The dive clears a house up to ~42° above the target seen from it after a climb, ~23° from a
short approach (`MissileSightlineTest`).

## Checks

`ManeuverLawTest` (load at or under the envelope, steady level nose, bank within the roll rate, no circling, radius
v²/a at two speeds), `AutopilotPropertiesTest` (10 000 random flights, all hit), `DroneDiveTest` (a Shahed reaches an open point
behind a house up to 70 blocks tall, 12–190 blocks before it), `MissileSightlineTest`,
`RouteTest` (fillets, sharp corners, the path as flown), `SalvoLanesTest`, `OrbitTest`, `ClimbOutTest`, `WeaponSpecTest`, `FlightScaleTest`.

## Limits

- The B-2's game turn (8.55 g) shows its honest bank, 83°; a real B-2 load (≈ 2.5 g) would turn on ≈ 2.3 km.
- Lift falling with speed below corner speed is not modelled; launch turns stay gentle by guidance.
