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
| Dive | PN in the vertical plane, N = 3; inside one lag of travel the command holds (blind range) | `FlightController.arcPitch` |
| Waypoints | fly-by at R·tan(Δψ/2) + roll-in distance | `Route.lead`: fillet bounded by the adjacent legs plus `Envelope.onset` |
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
  overflight. No loop over a covered target.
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
v²/a at two speeds), `AutopilotPropertiesTest` (10 000 random flights), `DroneDiveTest`, `MissileSightlineTest`,
`RouteTest`, `SalvoLanesTest`, `OrbitTest`, `ClimbOutTest`, `WeaponSpecTest`, `FlightScaleTest`.

## Limits

- The B-2's game turn (8.55 g) shows its honest bank, 83°; a real B-2 load (≈ 2.5 g) would turn on ≈ 2.3 km.
- 5 of the 10 000 random flights miss (`AutopilotPropertiesTest.LIMITS`), all from the missile's 580-block turn: a
  routed turn that ends 150–200 blocks before an aim down a pit (the dive meets the rim), and close airborne starts
  whose fly-out and a retarget exhaust the range.
- Lift falling with speed below corner speed is not modelled; launch turns stay gentle by guidance.
