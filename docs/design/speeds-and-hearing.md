# Game flight speeds and audibility

GAME-preset (`scale_preset` default) speeds per weapon and the audible ranges that follow from their sound sources.
Ranges come from the code (`HearingTableTest` prints the table: flat meadow, listener on the ground, quiet-rural octave
background 34/40 dBA, night/noon). Sound always follows the speed actually flown; nothing substitutes the real speed.

## Summary

Speeds in m/s (block = metre, 20 ticks/s). Heard = range on a quiet night / at noon. Warning = how long before arrival
the sound of a weapon flying straight at the listener is first heard, R·(1/v − 1/c).

| Weapon | Game speed | Real | Heard night / noon | Real reference |
|---|---|---|---|---|
| Shahed-136 | 50, dive 70 | 51, dive ~105 | 5.8 / 3.2 km (warning 100 / 55 s) | heard up to 7–8 km (Operational Command "South"); acoustic sensors 3–5 km (Zvook); "more than 20 km in quiet weather" (Ukrainian C-UAS handbook, upper bound) |
| Shahed-238 | 150, dive 170 | 153 (claims 300–600 km/h), dive ~235 | 4.1 / 3.3 km (warning 15 / 12 s) | no data; a small turbojet by the jet reference below |
| Cruise missile | 160, dive 200 | 250 | 5.3 / 3.0 km (warning 18 / 10 s); at real speed 9.6 / 3.9 km, an upper bound | sensors detect jets at 5–7 km (Zvook); eyewitnesses: a continuous hum like a fast low plane, heard briefly, when close |
| Kh-101 | 160, dive 200 | 200, at most 269 | 4.7 / 3.1 km (warning 16 / 10 s) | as the cruise missile |
| Lancet | 32, dive 80 | 31, dive 83 | 0.3 / 0.2 km, dive 0.8 / 0.5 km | electric motor; no published range |
| B-2 | 240 | 250 | ≥ 20.6 / 11.5 km | no data; turbofans at altitude |
| GBU-57 falling | ballistic from 240 | ~510 at impact | 6.4 / 5.0 km | no data |
| Grad 9M22U | fire solution: 80 from 600 blocks, 154 from 2 km | 683 | in flight 0.5 / 0.3 km from 600 blocks, 1.7 / 1.2 km from 2 km; launch ≥ 20.6 km | whistle with a rustle a few seconds before; a salvo heard far in good weather (ArmyInform); real rounds are supersonic, heard after they arrive |
| ICBM | 500 (25 blocks/tick cap) | thousands | launch ≥ 20.6 km (cap) | — |
| SAM interceptor | 280 | ~1000 | own motor law | — |

"≥ 20.6 km" is `Hearing.RANGE`, the farthest a track is sent. For the cruise missile the client plays every part the
server hears (engine and airflow layers).

## Speeds: what and why

Flight times are world settings (`drone_flight_time` 50 s, `missile_flight_time` 30 s, `bomber_flight_time` 40 s), so a
speed sets how far away a weapon starts and how fast it crosses the screen, never how long the player waits. A player
sees ~200 blocks (12 chunks) of real blocks, more with Voxy LODs; a missile is in-world for its last `gameVisibleLeg`.

- **Shahed-136: 50 m/s, dive 70.** The real cruise is 185 km/h = 51 m/s, already slow on screen: it crosses a 12-chunk
  view in about 4 s and is heard for a minute and a half before it arrives, as reported. The dive keeps a 1.4 ratio to
  cruise (not physical; the real terminal dive is ~105 m/s).
- **Cruise missile: 160 m/s, dive 200.** Three times the Shahed (real five): it crosses the view in about 1.3 s and its
  512-block in-world leg in about 3 s, fast like real footage and still visible; real 250 m/s would leave one second on
  screen (game, not physical). Lengths that stand for flight time scale with it (salvo lanes ±96, so neighbours fly as
  many seconds apart; in-world leg 512; range 700 × 8). Manoeuvre geometry follows from the flight law at this
  speed (`docs/design/flight-control.md`): the 4.5 g turn has a 580-block radius, the pop-up starts 813 blocks out
  and the final leg is 1486; the 10 g dive turns on 408 blocks and lies inside the 512-block in-world leg, while the
  pull-up before it is flown off-world, beyond any view.
- **Shahed-238: 150 m/s, dive 170.** Three times the Shahed-136 and near the real figure. At 4 g it turns on 574 blocks against
  128, so its route and final leg (1300 blocks) are the missile's size, and it cruises 135 blocks up, three times the
  Shahed-136's height: the wide dive arc (164 blocks at 14 g) keeps the same seconds to find a clear line.
  Its thrust is kept low (0.08 blocks/tick²): the dive's arc is planned at cruise speed.
- **Kh-101: the Tomahawk's speeds and turns.** What sets it apart is not speed: no launcher (released 150 blocks above its
  cruise height at three quarters of its speed, 1500 blocks before its attack at the nearest), twice the route reach, 250 kg of TNT
  against 150, flares (`WeaponSpec.Decoys`).
- **Lancet, B-2, ICBM, SAM.** Lancet and B-2 fly at real speed; the ICBM boost is capped by what the client can draw
  (25 blocks/tick); the SAM at 280 m/s out-runs a 200 m/s missile dive.
- **Grad.** Its speed follows from the fire solution for the range (`ROCKET_FLIGHT`): a battery placed farther away
  (`gameStandoff` 600 blocks) gives faster rockets. Real speed would need a battery ~19 km away and a 40 s flight,
  beyond any view. The 80 m/s arrival from 600 blocks gives the whistle a few seconds before impact that people
  describe.

### Flight model at these speeds

- **One manoeuvre law** (`WeaponSpec.Handling`, `docs/design/flight-control.md`): each weapon has a load limit in g,
  a dive load, a roll rate and a response time; turn rate a/v, radius v²/a and bank atan(a/g) follow, so a speed
  change re-derives every turn, pull-up, waypoint lead and attack distance. Shahed 6.4 g (40-block turn), Lancet
  3.4 g (31), B-2 8.55 g (687) keep their turns; the missile takes 4.5 g sustained and 10 g in the dive (game values,
  no published load factor). The Shahed keeps its speed recovery for the altitude-speed trade look (~13 % loss in a
  15° climb). Terrain is read ahead for `reliefSeconds` of cruise (Shahed 5.1 s = 256 blocks, missile 3.2 s = 512)
  every 8 blocks of flight and at most every 4 ticks: ~2400 ground columns per flight tick for a missile, ~1500 for a
  Shahed (unit model over hilly ground). A cancelled Shahed dive levels out with its dive load.
- **Air defence** (`InterceptShareTest`, 400 raids per class, flight scale 0 / 0.5 / 1): Shahed, missile and Lancet
  shot down in 100 % of raids at every scale, every interceptor hits; B-2 72.5 % at game scale. Missile ×2.5 also gives
  100 %; ×3.125 (real 250 m/s) gives 98.3 %.
- **SAM minimum range:** a Shahed diving at 70 m/s covers ~68 blocks while a cold-launched interceptor lights its motor;
  the closest diving Shahed a SAM catches is ~50 blocks out at launch, one passing overhead ~36 (`SamPopUpProbeTest`,
  guide).
- **Approach strip:** a missile holds its last 512 route blocks entity-ticking when a player is at the target (16 strip
  areas loading 259–310 chunks). The world cap counts loaded chunks, the cost, not areas: as many as one salvo can load
  at one point (`FlightTickets.approachCap`, worked out from the fan below). Each round flies its final leg on its own heading
  (the salvo's ±35° scatter) and lane, so a salvo's strips fan out from the aim, and the cap is every bearing of that
  fan: 1217 chunks for the cruise missile at game scale (a four-missile salvo often loads more than two strips' 620 chunks, `ApproachCapTest`; a watched 30-missile salvo held at most 1110 in `missileSalvoEntersWorldAtApproachEdge` run with 30 rounds, server tick mean 3.3–3.7 ms on the GameTest's flat ground). A salvo spread around its point,
  a moving target or waypoints within the leg can load more than the fan; a missile whose strip does not fit enters at
  its target area.

## Sound sources

1. **Shahed source from a certified measurement.** DG-500M motor glider, Rotax 535 C two-stroke, 44 kW, ICAO Annex 16
   Chapter 6 overflight at 300 m: 61.5 dB(A) (TCDSN EASA.A.233, record C2986), the loudest of the certified 30–45 kW
   two-stroke motor gliders (51.8–61.5 dB(A), EASA.A.067, A.233, A.239). Inverted through the mod's own propagation
   law (`Noise.fromMeasured`); the 37 kW MD-550 scales by power.
2. **Open exhaust: 4.6 dB.** Same aircraft, same certificate, with and without silencer: Fournier RF4D, Limbach L1700,
   61.8 dB(A) without silencer (C4575), 57.2 dB(A) with (C4573), TCDSN EASA.A.348. On a propeller aircraft the
   propeller sets the floor, so the whole aircraft gains far less than the bare exhaust.
3. **Jet engines throttle to the speed flown.** In level flight thrust equals drag: RPM = V / V_full, no lower than idle
   0.55, full at the article's real cruise (`Noise.Jet.full`), so a game-speed jet is never louder than a real one.
   Climb-out spool-up and pop-up run at full power. The rotor follows the asked RPM with a quarter-spool time constant
   (`Noise.Engine.lag`, est.): on the client a phase change swells over seconds, never steps from one tick to the next.
   Applies to the missile and the B-2.
4. **Cruise missile engine level from a certified small turbofan.** Cessna CitationJet (525), two Williams FJ44-1A of
   8.45 kN: 81.7 dB(A) on approach, 120 m overhead (FAA AC 36-3H Change 1, Appendix 1; 14 CFR 36 Appendix C position),
   engines at 30 % thrust (ICAO Annex 16 Vol. II approach mode, est. for this aircraft); gear and flaps out, so an
   upper bound. Inverted through the mod's propagation law, scaled by thrust (3.1 / 16.9 kN) and by RPM³ (sound a fixed
   share of mechanical power: fan and turbomachinery, which forward flight does not quiet). The B-2 uses Lighthill's
   jet law.
5. **Streamlined airflow from Fink's clean-wing law.** A winged streamlined body uses Fink's wing trailing-edge noise
   (FAA-RD-77-29, 1977; K = 7.075·10⁻⁶ clean, as in NASA ANOPP / MIT pyNA), about 19 dB below the missile engine at
   160 m/s; the Curle bluff-body dipole stays for bodies without wings. The missile plays it on the airflow layers
   (`BOMB_NEAR`/`BOMB_FAR`, the body part). Wing chord 0.23 m (est.).

Primary and secondary sources: Ukrainian Armed Forces C-UAS handbook on Shahed-136/Lancet (Estonian Defence Forces
translation, 2023: "more than 20 km" in quiet weather, cruise 700–2000 m, 140–150 km/h); Operational Command "South" via
i-ua.tv, 23.10.2022 (7–8 km); Zvook CEO, Espreso 31.07.2024 (Shahed 3–5 km, jets 5–7 km); Militarnyi 23.01.2026
(drone 5 km, cruise missile 7 km); Luo, Soboliak et al., IntechOpen 2024, doi:10.5772/intechopen.1007598 (Shahed
spectrum 200–2000 Hz, peak ~1070 Hz, no absolute level); 14 CFR 36 Appendices F and G (test conditions); Neptun
safety guide (cruise missile: continuous hum like a fast low plane). No measured level for a cruise missile or a
Grad rocket in flight is published.

## Open questions

- **The Shahed sound does not depend on its flight height** (5.8 km at 45 m, 200 m and 2 km): the path model gives the
  same night range up to 2 km height.
