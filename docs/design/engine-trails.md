# Engine smoke trails: ours beside the real ones

A reference for the volumetric engine trail: what each engine of the mod leaves in the air now, and what its real
prototype leaves as seen from outside. Code references are to `main` at `783843d`, paths under
`mod/src/main/java/ua/zentix/incoming/`; the line is where the named thing starts.

**How to read the numbers.** `(est.)` marks a number no source states; the way it was reached is beside it or in
[How the real widths were reached](#how-the-real-widths-were-reached). `[F…]` is footage we measured or looked at, `[P…]`
a publication ([Sources](#sources)). No source found gives the width of any of these trails at 5, 15 and 30 s, so **every
real width at those ages is an estimate, good to a factor of about two.**

## In short

| Engine (`WeaponSpec`) | Trail now | Real trail |
|---|---|---|
| Interceptor, 9M96 (`InterceptorSpec.SAM`) | 1.5 s of dense white, then up to 13.5 s of a thin one | one dense white trail for 10–12 s |
| Cruise missile, Tomahawk booster (`MISSILE`) | dense white, 2 s, ~70 blocks | white, 12 s, ~0.8 km (est.) |
| Grad, 9M22U (`ROCKET`) | thin, translucent, 650 blocks | white, dense at first, ~650 m (est.) |
| ICBM, Minuteman III first stage (`NUKE`) | dense white, 61 s, ~23 km of path | the same, twisted by the wind within minutes |
| Shahed-136 booster (`DRONE`) | white, 1.9 s, ~50 blocks | 2–3 s; no measurable footage found |
| B-2 (`BUNKER`) | none at the game height; ice contrail at 12 km | ice contrail in cold air only |

No trail, by the code and in reality alike: Shahed's piston engine and Tomahawk's turbofan in cruise
(`client/ClientWeaponSpec.java:334`, `:337`), the Lancet's electric motor (`:355`), the falling GBU-57 (`:343`). Not engine
trails and left out: the smouldering nozzle of a spent booster (`client/fx/Exhaust.java:543`), the interceptor's side-jet
puffs (`:354`), burning debris, the warhead's re-entry glow.

## How ours works

One law draws all of them, so most differences below are one cause seen on several weapons.

- **Source.** A trail is a ribbon through points laid at the nozzle (`client/far/FarFlightView.java:465`); the law is
  `client/fx/plume/TrailModel.java`, the engine's data `client/ClientWeaponSpec.java:268`–`316`. Smoke per metre is the engine's
  smoke flow over the flight speed (`TrailModel.java:158`, `:163`); only the Grad's is spread over the real burn path (`:133`).
- **Width.** Start width from the flame's end (`:118`), then the rise of the hot trail and air turbulence (`:295`, `:304`).
- **Density.** Opacity across the middle, falling to the sides as a Gaussian (`:236`); invisible below 2 % contrast (`:58`).
- **Life.** Until that threshold, at most 1200 s (`:68`, `:196`).
- **Smoke starts where the flame ends** (`:146`): 2.5 m behind the Shahed's booster, 6.4 m Tomahawk, 6.1 m Grad, 7.3 m
  interceptor (2.9 m sustaining), 18.4 m ICBM.
- **Colour** from the smoke's kind (`client/fx/plume/Smoke.java:20`, `:25`, `:34`): alumina white, salts grey-white, ice white.
- **Humidity** acts only on ice (`TrailModel.java:177`, `:184`); weather otherwise acts through air stability.
- **Wind** carries a point at the speed of its birth height, but in one direction at every height
  (`FarFlightView.java:827`–`833`).
- **Edge and relief.** `assets/incoming/shaders/core/fx.fsh`: the Gaussian profile with clumps (`ribbonAlpha`, line 275),
  billows on trails wider than 5 m (`ribbonBillow`, line 334).

`MatterGame.jet` (`client/matter/MatterGame.java:250`) gives the matter engine only what the jet does to the ground at launch; the part
in the air stays the ribbon's.

### Our widths, opacity and life

Computed by running `TrailModel.birth` and `look` for a point born at the given speed, default game scale. "Day" is stability class B,
wind 5 m/s at 1000 m, humidity 0.5. Width is what the law calls width: between the places where the opacity is half of the
middle's, metres (block = metre). In brackets, opacity of the middle. "0 s" is the law's start width, still inside the flame.

| Trail, flight speed | Smoke, g/m | 0 s | 5 s | 15 s | 30 s | Life by day | Life on a calm night |
|---|---|---|---|---|---|---|---|
| Interceptor, boost, 150 m/s | 30 | 3.0 (1.00) | 8.6 (0.93) | 15 (0.72) | 23 (0.53) | 640 s | 1200 s |
| Interceptor, sustain, 280 m/s | 3.2 | 1.2 (0.84) | 3.2 (0.44) | 6.7 (0.23) | 12 (0.13) | 141 s | 1135 s |
| Tomahawk booster, 70 m/s | 49 | 2.8 (1.00) | 11 (0.97) | 19 (0.83) | 28 (0.66) | 1091 s | 1200 s |
| Grad, any speed | 0.6 | 1.3 (0.65) | 3.8 (0.27) | 7.9 (0.14) | 14 (0.08) | 106 s | 1047 s |
| ICBM, 165 m/s, ~0.8 km up | 624 | 16 (1.00) | 38 (1.00) | 66 (1.00) | 94 (1.00) | 1200 s | 1200 s |
| ICBM, 500 m/s, 5 km up and higher | 206 | 14 (1.00) | 24 (1.00) | 39 (0.99) | 55 (0.94) | 1200 s | 1200 s |
| Shahed booster, 30 m/s | 13 | 1.2 (1.00) | 6.1 (0.73) | 12 (0.46) | 19 (0.31) | 354 s | 1200 s |
| B-2 at 12 km, 250 m/s, one engine, humidity 0.5 | ice | 1.6 (0.77) | 2.8 (0.54) | 5.5 (0.30) | 11 (0.17) | 53 s | 408 s |

Life is the law's 2 % threshold: a trail is hard to notice long before it. 1200 s is the cap, not a physical end.

## Engine by engine

### Interceptor missile (9M96)

| | Ours | Real |
|---|---|---|
| Source | `ClientWeaponSpec.java:313` boost, `:314` sustain, used at `:323`; data `defense/InterceptorSpec.java:186`, `:218` | single-stage solid motor [P1] |
| Burn | boost 1.5 s, then sustain to the end of a flight of up to 15 s (300 ticks), at a fifth of the flow; the sustain mode is marked not physical (`InterceptorSpec.java:183`) | 10–12 s for the 9M96E2, 5–8 s for the 9M96E [P1], a weak source: no maker's figure found |
| Speed | from 16 m/s at ignition to 280 m/s | up to 1000 m/s (`InterceptorSpec.java:173`, citing Wikipedia) |
| Width at the nozzle | 3.0 m boost, 1.2 m sustain | Patriot, the same class: ~1.9 m wide 2.7 m behind the nozzle, measured [F1, 10 s] |
| Width at 5 / 15 / 30 s | 8.6 / 15 / 23 m boost; 3.2 / 6.7 / 12 m sustain | ~6 / 11 / 19 m (est.) |
| Colour and density | white; opaque in boost; after 1.5 s it thins at once to 0.84 and is 0.44 after 5 s | white and opaque, sharp-edged, smooth right behind the missile and lumpy farther back [F1, 8 and 12 s] |
| Hangs | 141 s sustain, 640 s boost by day | at least ~19 s, still white and distinct when the shot ends [F2, 30–49 s; the film's speed is unknown]; minutes (est., same smoke as larger motors) |

Not every real missile burns evenly. In [F2] a ship-launched missile (type not named) lays a thick trail that breaks off, then,
after a short gap, a thin one: the shape ours has. The thin part there is still white, lumpy and clear-edged ~10 s later, not a
transparent haze. So the two-part shape is plausible as a game choice; its thinness is what differs. The 9M96 itself is described as
single-stage.

### Cruise missile booster (Tomahawk)

| | Ours | Real |
|---|---|---|
| Source | `ClientWeaponSpec.java:273`, used at `:337`; data `strike/WeaponSpec.java:1071`, launch `:1248` | Mk 106 solid booster [P2] |
| Burn | 6 ticks on the launcher, then 40 ticks (2 s) | 12 s at 26.7 kN [P2] |
| Speed and length | 0 to 69 m/s over 68 blocks | to ~130 m/s over ~0.8 km (est.: that thrust on 1.58 t falling to 1.44 t, 0.7 g of weight along the path, no drag) |
| Width at the nozzle | 2.8–3.1 m | ~2–3 m (est., between Patriot and Minuteman by motor size) |
| Width at 5 / 15 / 30 s | 11 / 19 / 28 m | ~8 / 17 / 31 m (est.) |
| Colour and density | white, opaque; 0.66 after 30 s | white and dense (est., as other solid boosters in [F1], [F3]); no trail footage of this booster could be opened |
| Hangs | 1091 s by day | minutes (est.) |

After separation neither leaves smoke.

### Grad rocket (9M22U)

| | Ours | Real |
|---|---|---|
| Source | `ClientWeaponSpec.java:299`, used at `:352`; data `strike/WeaponSpec.java:1084`, game timing `:1391` | solid motor [P3] |
| Burn | flame 2 s (40 ticks); smoke laid over 650 blocks (`strike/Article.java:152`), after the flame is out at game speed | sources differ: 2.0 s [P3], 1.88 s for the 9M22S [P4], 2.3–2.5 s for Serbian versions [P5] |
| Speed | 80 m/s from 600 blocks (`docs/design/speeds-and-hearing.md`) | up to ~690 m/s [P3] |
| Width at the nozzle | 1.3 m | 1.1–1.5 m, measured on a heat camera, so of the hot exhaust [F4, 50–52 s] |
| Width at 5 / 15 / 30 s | 3.8 / 7.9 / 14 m | ~4 / 9 / 17 m (est.) |
| Colour and density | near white when thin; **0.65 at birth, 0.27 after 5 s**, 0.14 after 15 s | "trailing white smoke", then a cloud "so dense it becomes hard to breathe" at the launcher [P6]; at night the trail near the launcher is a solid, lumpy, lit body [F4, 33–39 s] |
| Hangs | 106 s by day | tens of seconds (est.); a heat camera shows separate torn wisps [F4, 31 s], their age unknown |

Of all our trails this one has the least smoke, and its amount is our own estimate (2 % of the propellant,
`ClientWeaponSpec.java:296`). The dense look in [F4] is of a salvo, trails over trails, near the launcher; how thick one rocket's
trail is farther out no source found says. [P3] also gives the motor 20.45 kg of double-base propellant, close to our 20 kg, which
`WeaponSpec.java:1080` still calls unpublished.

### ICBM (Minuteman III, first stage)

| | Ours | Real |
|---|---|---|
| Source | `ClientWeaponSpec.java:305`, used at `:345`; data `strike/WeaponSpec.java:1094`, spec `:1469` | first stage, solid |
| Burn | 61 s, all of it drawn | 61 s (Fetter, cited at `WeaponSpec.java:1460`) |
| Speed | real acceleration up to a cap of 500 m/s, ~23 km of path | ~1680 m/s at burnout (est., `WeaponSpec.java:1197`) |
| Width at the nozzle | 14–16 m | ~4 m close behind the nozzle and ~7 m some 25 m behind it (est. ±30 %, measured by the stage's 1.68 m [P7]) [F3, 376 and 384 s] |
| Width at 5 / 15 / 30 s | 38 / 66 / 94 m low, 24 / 39 / 55 m high | ~21 / 42 / 75 m low, ~17 / 32 / 55 m high (est.) |
| Colour and density | white; low down opaque for over a minute, above 5 km 0.94 at 30 s and 0.82 at 60 s | white, opaque, sharp-edged; smooth-sided near the missile, lumpy farther back [F3, 392–430 s] |
| Hangs | 1200 s (cap), straight but for slow bends | up to half an hour in twilight [P8]; Shuttle and Titan IV trails were followed for up to 50 minutes [P9]; "twisting and drifting" [P10], a corkscrew in upper winds [P8] |

### Shahed-136 booster

| | Ours | Real |
|---|---|---|
| Source | `ClientWeaponSpec.java:268`, used at `:334`; data `strike/WeaponSpec.java:1057`, launch `:1246` | solid booster [P11] |
| Burn | 8 ticks on the launcher, then 38 ticks (1.9 s) | 2–3 s [P11] |
| Speed and length | 0 to 55 m/s over 51 blocks | ~35 m/s at the end, ~45 m (est., from `WeaponSpec.java:1053`) |
| Width at the nozzle | 1.2 m | ~1 m (est., by motor size) |
| Width at 5 / 15 / 30 s | 6.1 / 12 / 19 m | ~5 / 13 / 25 m (est.) |
| Colour and density | white, opaque; 0.73 after 5 s, 0.31 after 30 s | not established: no source describes it, no footage could be measured |
| Hangs | 354 s by day | under a minute or a few (est.: a small amount of smoke) |

### B-2

| | Ours | Real |
|---|---|---|
| Source | `ClientWeaponSpec.java:293`, used at `:341`, one ribbon per engine | four turbofans |
| When | none at the game's +170 blocks; ice when the air is cold enough (`client/fx/plume/Contrail.java:52`), that is at `flight_speed` 1, 12 km | usually above ~8 km, below −36.5 °C, sooner in damp air [P12] |
| Width at 5 / 15 / 30 s | 2.8 / 5.5 / 11 m, each of four | not found for the B-2; a Boeing 747's, in turbulent and probably damp air, was 90 m wide and 160 m deep at 50 s [P13] |
| Hangs | 53 s in dry air, 1200 s when saturated (rain) | seconds or minutes in dry air, hours in damp [P12] |

## What changes a real trail

- **Kind of propellant.** Metal in it gives solid white particles, "primary smoke", there in any weather; with little or no metal the
  there is little or no primary smoke [P14], so the trail is nearly clear in dry air (inferred). Ours follows this.
- **Damp and cold.** The exhaust of the common composite propellants also draws water out of the air, "secondary smoke"; "the visibility of secondary
  smoke is increased by decreasing temperature or by increasing relative humidity" [P14]. **Ours does not:** a booster's trail in
  rain has the same smoke per metre as on a dry day. It hangs 1.6–3.4 times longer there only because the air is calmer (class D).
- **Height.** On average large trails spread faster higher in the stratosphere: 4.3 m/s across at 18 km, 6.8 at 24 km, 8.7 at
  30 km. Launches differ (up to 1.6 times at 18 km, about 2.7 at 30 km), the one measured at Vandenberg slowed between 24 and
  30 km, and no tie to wind speed or shear was found [P9]. Ours is the same at every
  height for the same speed.
- **Speed.** The faster the missile, the less smoke per metre. Ours follows this, but at game speed (except the Grad).

## The five largest differences, by how much a player would see them

1. **The body and its edge.** Real fresh trails of solid motors are opaque white bodies with a sharp edge from right behind the flame,
   smooth at first, with a cauliflower outline farther back and lit and shaded lumps once wide [F1, F3]. Ours is a band whose density falls smoothly to the sides; its billows
   change brightness and depth inside and come in only above 5 m of width. Seen on every weapon, at once, at any distance.
2. **The interceptor's trail thins after 1.5 s.** Real: one dense trail through the 10–12 s burn. Ours: a fifth of the smoke flow for the
   rest of the flight, so most of its length is translucent within 5 s, on the weapon whose trail is longest in the player's sky.
3. **The Grad's trail is thin from birth.** Ours starts translucent and is at 0.27 after 5 s; footage of salvos shows solid white smoke
   by the launcher. The size of this gap for a single rocket is not proven (see the Grad's section).
4. **The cruise missile's trail is short.** 2 s and ~70 blocks against 12 s and ~0.8 km (est.): a stub by the launcher instead of an arc into the sky.
   This follows from the game's launch (`WeaponSpec.java:1248`, marked not physical), not from the trail.
5. **A tall trail is not twisted.** Real ICBM trails turn into zigzags and corkscrews within minutes, as wind differs with height.
   Our wind changes only its speed with height and is steady above 1000 blocks for trails, though the shared wind already
   has a turn with height (`mod/effects/src/base/java/ua/zentix/base/api/Wind.java:58`) that trails do not use.

Next in line: no thickening in damp, cold air. **Not a difference worth work: the width.** Ours and the estimates agree within a factor of
two at 5, 15 and 30 s for every solid motor; only right behind the ICBM's nozzle is ours about twice too wide.

## How the real widths were reached

- **Near the nozzle:** frames of the footage, with the missile's known length or diameter as the ruler: Patriot 5.3 m long, 0.41 m
  across [P15]; Minuteman's first stage 1.68 m [P7]; a Grad rocket 2.87 m. The film is low in resolution and the view is often from
  behind, so distances behind the nozzle are less certain than widths.
- **At 5, 15 and 30 s (est.):** start width D₀ plus steady growth, `D = D₀ + 4.3 m/s · (λ/λₛ)^⅓ · t`. 4.3 m/s is the measured growth of Shuttle and
  Titan IV trails at 18 km [P9]; λ is exhaust per metre of path; λₛ ≈ 16 kg/m is the Shuttle's (two boosters of 500 t over 123 s [P16] at
  ~500 m/s, est.). The cube root is how the size of a hot line of gas follows its heat per metre (the line thermal in
  `TrailModel.java:42`). 
  D₀ is taken where the flame has ended, farther back than the measured frames, so it is larger than the widths
  measured beside the nozzle.

  | | λ, kg/m | Growth, m/s | D₀, m |
  |---|---|---|---|
  | Interceptor (15 kg/s at ~500 m/s) | 0.03 | 0.53 | 3 |
  | Tomahawk booster (136 kg over ~0.8 km) | 0.17 | 0.94 | 3 |
  | Grad (20 kg over 650 m) | 0.03 | 0.53 | 1.5 |
  | ICBM low, 165 m/s | 2.1 | 2.2 | 10 |
  | ICBM high, 500 m/s | 0.68 | 1.5 | 10 |
  | Shahed booster (2 kg/s at ~20 m/s) | 0.10 | 0.8 | 1 |

- **Weak points.** The growth was averaged over minutes in the stratosphere; the first seconds go faster, and air near the ground
  is more turbulent. The scaling with size is not independent of our own law, which uses the same cube root, so the agreement in width is
  a check of size, not proof.

## Sources

Footage (times are of the file):

- [F1] U.S. Army AMCOM, "Patriot Air Defense Missile System Development and Deployment", films of the 1970s–80s:
  <https://archive.org/details/patriot-air-defense-missile-system-development-and-deploymen>
- [F2] "USAF and U.S. Navy missile footage", 1970s, PeriscopeFilm 43504:
  <https://archive.org/details/43504-us-air-force-missile-tests-usna-mos-vwr>
- [F3] "Titan II and Minuteman ballistic missile systems, ICBM test launches", PeriscopeFilm 17964, Minuteman from 5:01 (version not
  named): <https://archive.org/details/17964titaniiandminutemanmissilelaunchmosvwr>
- [F4] BM-21 Grad firing, night and heat camera: <https://archive.org/details/youtube-tf7H_1QX9mg>

Publications:

- [P1] 9M96: <https://legion.wplus.net/guide/army/bp/9m96.shtml> (enthusiast site)
- [P2] Tomahawk: <https://designation-systems.net/dusrm/m-109.html>
- [P3] EDePro, G-2000 data sheet, column 9M22U/M-21OF: <https://www.edepro.com/pdf/G_2000_datasheet-1.pdf>
- [P4] 9M22S: <https://en.missilery.info/node/13486>
- [P5] Serbian 122 mm rockets: <https://en.missilery.info/node/13221>
- [P6] Frontliner, report from a Grad crew: <https://frontliner.ua/en/bm-21-grad-40-rockets-20-seconds-and-zero-chance-for-ew/>
- [P7] Minuteman dimensions: <https://en.wikipedia.org/wiki/LGM-30_Minuteman>
- [P8] Twilight phenomenon: <https://en.wikipedia.org/wiki/Twilight_phenomenon>
- [P9] E. Beiting, stratospheric plume dispersion from nine Shuttle and Titan IV launches: <https://www.osti.gov/biblio/20005912>, J. Geophys. Res. 105 (2000)
  6891: <https://ui.adsabs.harvard.edu/abs/2000JGR...105.6891B/abstract> (abstracts read)
- [P10] NASA picture of the day, Minuteman III trail, 19 September 2002:
  <https://science.nasa.gov/image-article/apod-2002-september-26-rocket-trail-at-sunset>
- [P11] Militarnyi, Shahed launch video: <https://militarnyi.com/en/news/the-way-the-russians-launch-shahed-drones-was-revealed/>
- [P12] Contrails: <https://en.wikipedia.org/wiki/Contrail>
- [P13] U. Schumann et al., properties of individual contrails, Atmos. Chem. Phys. 17 (2017) 403, section on AEROCONTRAIL:
  <https://acp.copernicus.org/articles/17/403/2017/acp-17-403-2017.pdf>
- [P14] US patent 4462848, its description of primary and secondary smoke: <https://patents.google.com/patent/US4462848A/en>
- [P15] Patriot dimensions, from its table (its text says 5.8 m for the PAC-2): <https://en.wikipedia.org/wiki/MIM-104_Patriot>
- [P16] Shuttle boosters: <https://en.wikipedia.org/wiki/Space_Shuttle_Solid_Rocket_Booster>
