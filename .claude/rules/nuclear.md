---
paths:
  - "mod/src/main/java/ua/zentix/incoming/nuclear/**"
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/**"
  - "docs/DESIGN-nuke.md"
  - "mod/src/test/java/ua/zentix/incoming/nuclear/**"
---

# Nuclear strike (`nuclear/`, `client/nuclear/`)

Ruins and `nuclear/world/`: `nuclear-world.md`. Ground fallout and ground fields: `fallout.md`.

## Structure
- Units: model in m/s/kt; `Detonation.blocks/metres` convert by `effects_scale` (distances and model front time ×
  scale). In-game front `FrontProfile` (`Detonation.arrivalTicks/frontRadius`): model speed to two sphere radii (≤ 200
  blocks), smoothly to 600 blocks toward far-zone speed = sound-speed share `nuclear.wave_speed`, stored per detonation
  (`Detonation.wave`; 1.0 real: city ruins in seconds; lower gives the server time and shows the rolling wall); beyond
  the dust-wall edge (0.3 psi) only sound at sound speed. Dust wall, haze, sound, damage, knockback and ruins (chunk
  centre) take arrival time only from here.
- `nuclear/model/`: pure physics, no Minecraft, unit-tested. `HobBlast` ground pressure by burst height (Brode down to
  2 psi, DNA standard beyond, table over ln R and angle); front arrival and positive phase from Brode's PT subroutine,
  phase below 1 psi Kinney–Graham at the listener. Also sphere, mushroom, light, prompt radiation, fallout, black rain,
  crater, sickness, burns, eyes, `BlastInjury`.
- `Detonation`: one detonation, all server/client inputs. Point pressure `overpressureKpa`, `dynamicPressureKpa`
  (along-ground), `blastWind`, `positivePhaseSeconds`, `ground*` variants: an elevated point = ground with burst height
  reduced by its height; above the burst, a surface burst (upper bound (est.): no Mach stem high up, DESIGN-nuke §1.1).
  Wave hits down to 0.3 psi (`HIT_KPA`); front window by slant range `blastReach`, not ground range `radiusMax`.
- `NuclearEvents` (SavedData: detonations, scheduled strikes), `NuclearWarhead` (detonation, light, radiation per
  entity), `NuclearStrikes` (ICBM launch, timer, world events, client sync).
- `radiation/`: player dose attachment; `RadiationTicker` (1/s: fallout field × shielding + contamination);
  `GroundFallout` (`fallout.md`); `Shielding` (path mass: rays to burst and sky for detonation, to sky-exposed surfaces
  for fallout); `WornShielding` (data map, else Mekanism; sum ≤ 1; new exposure only); `FlashBurns` (by armor slot:
  skin, clothes, metal; shock); `FlashEyes` (retinal spots, attachment `RETINA`, `S2C.RetinaScars` full state; client
  field glare in `NukeFlash`); sickness and burn effects (burns cap health while healing).
- `flash/` (DESIGN-nuke §3.7): `FlashChar` (material by `nuke_chars`/`nuke_soots` tags, scorch tier 1–7 by light ×
  angle, mark in one int: position, side, tier, block hash); `FlashMarks` (chunk attachment `FLASH_MARKS`: layers per
  detonation, scorch, shadows with 16×16 2-bit masks; limits `MAX_CHARS`/`MAX_SHADOWS`/`MAX_LAYERS`, lowest IDs evicted;
  packet decoding checks the same limit: a 17-layer chunk would disconnect a client); `FlashShadows` (body shadows:
  snapshot on detonation tick, rays under nuclear budget); `FlashSync` (attachment, `S2C.NukeFlashMarks` to viewers and
  on chunk send). Ruin plans compute scorch (`nuclear-world.md`). Client: `FlashMarksClient` (by section, clock gate),
  `FlashMarksMesh` (quads into section mesh), `FlashAftermath` (EMP at grid lamps in strike-darkened districts, radius
  from `S2C.NukeDetonation`, `Blackouts.nukeRadius`; pre-wave wisps; live only).
- `MobPanic`: own flee goal per `PathfinderMob` on world entry, triggered by flash (`NuclearWarhead.expose`) and wave
  (`BlastBody.hit`).
- `client/nuclear/` aftermath: `NukeEchoes` (terrain echo via `client/sound/BlastEchoes`, `TerrainEcho`, `EchoMix`,
  `OwnSources`); `NukeAfter` (burning city: roar from distant `FireStorm` heat and local `fx/FireWatch` fire, law
  `client/sound/FireRoar`; inward wind, secondaries from `FireField`; collapses); `NukeSounds.Schedule.clatter`
  (glass/debris removed near the listener, `S2C.NukeDebris` sample + total, law `client/sound/Clatter`);
  `AnimalSilence`.

## Mushroom and fireball
- Mushroom is a volume in the pall pass (`fx_pall`), not billows. Shape, cap matter, cooling: `MushroomModel`,
  `BlackBody`. Rise: `CloudModel`, one law for sphere and cloud, top S + (E − S)(1 − e^(−t/τ)), sphere centre follows
  top; τ and height from Wasp 1 kt, Grable 15 kt, Glasstone–Dolan table 2.12 for 1 Mt (Nevada heights are AGL); ring
  top and centre never descend (`MushroomModelTest`). Frame table `client/nuclear/MushroomField` (68 texels/mushroom,
  black-body light row); shader `include/mushroom.glsl` (law copies, `MushroomGlslTest`) and `mush*` in
  `include/fx_pall.glsl`. Billows: domes from noise channel B (`VolumeNoise`); stem: R-channel patches.
- Water burst: a fourth component in the same volume, hollow column with spray crown (`WaterModel.column`: wall up to
  crown middle, crown ellipse above, one surface by smooth minimum; white drops, g 0.85 like pall spray; wall jets
  R-channel patches stretched vertically, moving up with water, down while falling; crown uses domes). Dry bursts
  compute no column (extinction 0, no samples).
- Fireball is the same shape from the first frame: before rollup the cap is the sphere (`FireballModel.radius`,
  `centreHeight`); the ring grows from it by `rollUp` share (each shape number moves sphere → cap, no image swap).
  Apparent temperature: Stefan–Boltzmann from luminosity and radius until the second maximum (double flash; 15 kt
  minimum ~10 ms, under white screen), then cooling toward air (`FireballModel.temperature`). Rolling edge mixes with
  air (`MushroomModel.edgeShare`: sphere 1, ring `EDGE_HEAT`); billows grow (`billows`: sphere almost smooth). The jet's
  hollow grows under the ring with the churn clock, leaving a rim lip: `mushRingDist` subtracts the `MUSH_HOLLOW_*`
  ellipse by smooth maximum, only removing matter, so `mushGap`'s bound holds (`MushroomGlslTest.capRollKeepsRimAndBounds`).
- Fireball surface pattern is baked (`client/nuclear/NukeBallSurface`, `textures/fx/nukeball.bin`, `tools/bake_fx`:
  Blender Mantaflow hot-gas bubble with charge-vapour clumps; brightness temperature along radius, octahedral map from
  cap centre, mean p⁴ = 1, power from model). Absent before the luminosity minimum (smooth shock front, G&D
  2.117–2.119); clumps emerge at breakaway (`FireballModel.breakawaySeconds`, 15/11 of minimum time; Brode 1963; spread
  ~4.5 %, correlation 0.15 R (est.) from Trinity 25 ms image); then follows rise in fireball radii
  (`FireballModel.surfaceRise`, self-similar, one pattern for all yields); cool air darkens the underside; during rollup
  it gives way to billow tongues `SKIN` (share 1 − `rollUp`; texel 16.zw, `MushroomField.ballSurface`). Bake uses a 1 m
  sphere: Mantaflow buoyancy is per cell, a 200 m sphere does not rise.
- Fireball light on surroundings: Lambertian sphere of cap radius at black-body brightness (`MushroomModel.light`,
  L·R²/d²): stem, skirt, water column (`mushAt`), particles (`FxLights`), world (`fx_pall_composite`,
  `MushroomField.balls`, at night to ~12 s), glare/veil (`NukeRenderer.fireballs`), amber sky (`NukeSky.amber`; it and
  `NukeFlash` sky glare use weather at detonation, `Detonation.visibility`: direct+diffuse transmittance
  `ThermalModel.transmittance`, Glasstone fig. 7.104; glare is a beam, `Sight.Air`; sky-glare share 0.6 (est.),
  `FlashLight`), dust wall, pall, Wilson cloud, camera-local dust (`CloudPuffs.pallLight` → `pallBallLight`,
  `client-fx.md`). This light stays in frame measure (real, not screen brightness: beam through dust e^(−τ)); a "no
  brighter than the on-screen sphere" cap killed night haze glow and orange ground light by day.
- Matter cannot be brighter than screen white: at pall ray end (`fx_pall`) overbrightness becomes pixel coverage
  (cover·L, own light colour) added to what is behind; frame transmittance stays real; layer quads behind receive its
  light (`fx.fsh`). Otherwise a sphere in distant haze (10 km clear, share 0.14) is a pale patch in the day sky.
- Emission (sphere, glowing cap/stem) has its own ray sum (`mushAt` → `emitted`) with fireball exposure and a film
  curve over pall (presentation; `client/nuclear/NukeExposure`, copies `mushBallGain`, `mushFilm*`): exposed for the
  visible surface (cap-edge temperature), L in noon whites on K·L^β (K 0.233, β 0.15, day and night); the reference is
  the surface, not the core (core dimmed the cap at 7–10 s). Curve only while the sphere is a sphere: ring share
  (`mushFilmShare` ↔ `NukeExposure.filmShare`, 0.15 → 0.45, ~5 → 7 s at 15 kt) hands to the `pallShown` path (emission
  with pall light, overbrightness to coverage in one hue), but only once the surface through air is dimmer than 1–25
  noon whites (`mushFilmShareLit` ↔ `filmShare(roll, lit)`: above ~50 kt rollup ∝ Y^0.2 precedes cooling ∝ Y^0.44;
  `NukeExposureTest.bigCapsDoNotBlowTheFrameAgainAtRollup`). Blend finished images, not emission (a small share through
  `pallShown` already overexposes). Per-channel curves whiten the rolled cap's orange interior at night and dim it
  through haze: `NukeExposureTest.rolledCapIsComposedAsBeforeThroughHaze` checks cap pixels at 7 and 10 s against the
  Java copy `NukeExposure.pixel`; `shaderBlocksAreWhatTheJavaCopyModels` compares whole copied `fx_pall` blocks
  (`pallShown`, `mushAt` emission, `mushStep`, `heat`/`emitted`/`filmed` sums, composition), ignoring whitespace and
  comments; `silentShaderEditsFailTheCheck` mutates. Edit shader and copy together. Coverage overexposure must not make
  the sphere one flat disk (`NukeExposureTest.fireballKeepsItsPatternFromOneToFiveSeconds`).
- `mushBallCap` (no brighter than on screen, then L·R²/d²) applies only to the Wilson shell (else it merges with the
  sphere into a white disk at 0.5–1 s) and glare/veil (`NukeExposure.capShown`); glare size follows brightness with
  exposure and frame overexposure. Droplet phase near the sphere averages its disc (`hgDisc`): point-source peak (g 0.85:
  82 vs ~11 for a 30° disc) made the shell brighter than the sphere.
- Flash frame `NukeFlash.overexposed` (DESIGN-nuke §6). Eye veil starts at pulse maximum. Volume noise prepares from
  world entry (`IncomingClient.login`): `/incoming nuke now` has no warning, otherwise the sphere lacks a body for 1 s.
  Daytime mushroom world shadow: shadow map `fx_mush_shadow` → `fx_pall_composite` (texels 17, 18; `client-fx.md`).

## Pall, dust, haze
- Post-wave pall: `client/nuclear/PallField` (field), `NukePall` (camera, frame), `NukeAsh`; `client/fx/layer/PallPass`
  renders. Haze is the fires' smoke parcels (`nuclear/model/SmokeParcels`: server rain and client haze from clock
  anchors; laws in its javadoc): a point reads the newest parcel over it, travel counted from the zone's downwind edge
  (`DownwindFireZoneSmokeTest`), alike in Java, `pall.glsl`, `startSeconds`; drawn faded only below `GONE`
  (`theBandHasNoCut`). Row channel a = parcels by travel (128 nodes, `SmokeParcels.drawn`); fire light = row b × zone
  fire share (a third read breaks the AMD budget). Terrain map: band to `MAP_DOWNWIND` fire radii; slot box: parcels
  within `NukePall.AIR_DEPTH` of the eye. No time-of-day logic here. Client detonation lives while its pall is visible.
- Pace game-tick timers on a fixed game-time grid (`BurnsEffect`: every 20th game tick), never on the timer's own
  remainder, which a correction keeps hitting.
- Field laws in Java, copied in `shaders/include/pall.glsl` (`PallGlslTest`; edit both; includes column drift, width,
  map levels). Fireball/fire light on pall (`pallBallShare`, `pallBurn`) copies `CloudPuffs.ball`/`burn`: change both.
- Dust and wall head are one layer (`nuclear/model/DustModel`; "Blast-lofted dust" survey, "cinema-level nuke" design
  §8, DESIGN-nuke §6), not two fitted curves. Sources: wave-lofted ground carried behind the front during local positive
  phase (pressure, phase, along-ground dynamic share by burst height from `HobBlast`; Gaj and Small 1991 rough-plate u*,
  suspension from 10× entrainment threshold, saltation below; `Surface.REFERENCE` dry loamy sand) plus debris dust where
  houses collapse (`destroyed`, 0.6–6 psi).
- Wave-phase top is Kuhl's dusty boundary layer h = 0.1·R^(1/6)·(U_s·τ)^(5/6) (zero at front, tens of m). U_s·τ is the
  decelerating front's path along its normal over dust age (`DustModel.run`/`waveTop`), not arrival speed × phase (that
  gave 2·10⁶ m and an 18 km top at a surface 15 kt epicentre). Under an airburst integrate ∫cos α along the ground trace
  (`normalPath`, cos α = √`HobBlast.alongGround`): regular reflection's trace outruns the front (infinitely at epicentre),
  so path is slant-range increment, Mach region uses stem path (ground-trace path gave 15 kt/592 m a 52 m top instead of
  23 and a sagging head). Then flash-heated ground lifts it (h_b over `RISE_S` 60 s, cap 400·∛(Y/15) m); five size bins
  (3–400 µm) settle from the mixed layer, fines dilute over `FINE_S` (800 s), near epicentre into the stem (`STEM_*`);
  optical depth by geometric optics k = 3Q/(2ρD) (mix 108 m²/kg).
- Dust age = model seconds since in-game front arrival: younger than positive phase is head, older is pall; handoff
  over half a phase (`BlastWall.handoff`, `PallField.pallShare`); combined depth equals layer depth
  (`PallFieldTest.headAndPallAreOneLayer`: within 20 %, 6 % at 2.5 km seam). Survey numbers in `DustModelTest` (15 kt
  at 592 m): top 6–30 m at 0.25 s, 30–70 m at phase end, 50–150 m after 5 s (Rosenblatt 60–150; 58 m at 1.4 km); at
  1.42 km night under the layer until minute 20, brighter by 30 (Fujii in Hersey); twilight at 3.2 km; clears in
  minutes at 300 m. Fine dust hangs for hours: pall visible ~1.6 h surface, ~1.7 h airburst (at 3 km ~0.9/1.1 h); the
  detonation holds its pall slot that long. Every view, inside or outside, draws this as one field (`dust-wave.md`).
- `(est.)` in `DustModel` (fitted to Hiroshima or estimated): debris dust 0.1 kg/m² with `FINE_S` (paired with
  `HobBlast` pressure), `STEM_*`, `RISE_S`, `TOP_MAX`, `TOP_C`, heating light share 0.2, γ 5 K/km, entrainment wind
  over pressure phase (not dynamic-pressure phase, survey §8.1), `lifted` shaped as dynamic-pressure impulse.
- Lofted mass uses `REFERENCE` everywhere (hard ground: `PAVED` share); colour is the soil's: `PallGround` channel a =
  sand share (`FarTerrain.sand`), `PallField.sandShare` mixes `DUST` with desert `SAND` (AERONET ω, Dubovik 2002,
  `NukePall.SAND_OMEGA`) by mass; debris over hard ground stays `DUST`. Soot share = fire zone × `FireStorm.growth`
  (`PallField.smoke`), head and pall alike (a constant in the head draws a black disk to the ignition range).
- From above the pall is one blanket: young patches (`pallShape`) mix over one eddy turnover (`PallField.mixed`, e-fold
  over `RISE_S`) to fluctuations `MIXED` 0.2 of mean (`clumps`; haze takes `pallMixed`; Willis and Deardorff 1976,
  (est.)); thermals bump the top, never hole it: top × (1 ± `BUMPS` 0.3, Stull 1988, (est.)). Light in troughs equals
  layer-top light (rays through gaps lit by mean depth give dark/orange patches from altitude).
  `PallFieldTest.oldPallIsOneBlanket`: after 6–7 min where mean depth ≥ 5, thinnest column ≥ 3.
- Wind carries dust and spray from the moment lofted (`PallField.share`, age-based `drift`; `source`), not the whole
  pall by wind travel since burst (that put the downwind edge 100–200 blocks ahead of the server front). Pall bounds
  grow with drift (`PallField.extent`, tens of km per hour); the terrain map does not: it covers pall at source, wall
  head and camera (`PallField.sourceExtent`, `client-fx.md`), else camera cells coarsen to 500 m; dust carried past it
  rests on edge terrain.
- No dust over water (DESIGN-nuke §6): wind-stripped spray has its own layer (`PallField.spray`): rises to crest
  stripping height (`WaterModel.sprayHeight`), large drops fall, top to 0.6 of it (`PallField.sprayTop`, (est.));
  `WaterModel.spray`: visible over 60 m, thins in 30 s, falls out in 3 min; head part the same lower rearward wedge,
  same `handoff`. Water bursts add a base surge (`PallField.surge`, `WaterModel.surge*`, fed by the column wall falling on
  the same clock). These laws feed the camera (`PallField.sigma`, `mist`, sound, ash) and the dust pass; the pall
  volume draws only fire-zone haze (one row per slot, `PallField.ROWS`; `PallPass.ROWS` 2), never ground dust, spray or
  surge.
- Water under pall is `PallGround` channel 2; matter follows its source (position − drift): dust over water stays
  dust, spray ashore stays spray; haze/glow/ash/paper use source water on the plume axis (`PallField.Water`,
  `NukePall.water`). Absent under pall (`PallGround.hasLand`) = absent in the table: no haze over open sea; over land
  (`S[3].w` 0) shaders skip the water map. A pall slot only for haze, Wilson shell, mushroom or firestorm
  (`NukePall.visible`). Unknown water takes the nearest known (`PallGround.nearest`; epicentre known via
  `NukeWater.under`), not an average (that spreads a pond's spray over land, half-dust over sea at a shore).

## Dust wall head and Wilson cloud
- `client/nuclear/BlastWall`: laws for the camera (eye dust, sound, `NukePall.dustLight`, `BlastWall.sigma`/`tau`);
  on screen the dust pass draws ground dust (`dust-wave.md`), the pall only the Wilson shell (`pallWilson`,
  `PallWilson0/1`). The front itself is invisible; ground wind behind it (`Detonation.groundWind`: Rankine–Hugoniot ×
  √along-ground share) lofts soil dust (colour from `PallGround`, soot as fires grow) or spray. Fire light from below is
  the fires' flame (`PallField.fireLight`), no incandescence clock.
- Head = the youngest, lowest, densest pall dust, a wedge from front to where local phase ended (`length` = front −
  `tail`; `tail` solves arrival + local phase = t by table nodes; 15 kt/592 m phase 0.45 s under burst, 0.74 s at 1 km,
  1.29 s at 5 km). Leading edge = in-game front (`head`), ring on actual epicentre (drift zero at front).
- No ground dust inside the fireball (`underBall`, `FireballModel.groundRadius`): no head while the front is inside;
  then wedge + handoff ≤ (front − sphere edge)/`HANDOFF_TO`; spray band (`SPRAY_LAG`) and pall also stop at the sphere
  edge. A wedge back younger than its phase (`backAge`) uses the layer top at that age (`DustModel.waveTop`) and
  `lifted` at the same phase share. Surface 15 kt: head grows from zero by ~0.13 s, wedge reaches phase end ~0.6 s,
  sphere lifts off ~4.4 s; an airburst sphere never touches ground.
- `BlastWallTest.headTopIsTheBoundaryLayer` (0.1 ms grid, 1 kt/240 m, 15 kt/592 m, high airbursts): top starts at zero,
  ≤ ~7 m in the first 0.1 s for 1 kt–1 Mt, no spikes, never sags > 2 % and 5 cm while the sphere is off ground. Known
  out-of-game limit: low airbursts above 15 kt (1 Mt at 700 m) touch ground behind the front (wedge × 1/1.5 that tick,
  top 10–25 % lower); game bursts (≤ 15 kt, airbursts above 2.9 sphere radii) never do.
- Across the wedge (fraction u behind edge): lofted amount by dynamic-pressure impulse (`DustModel.lifted`), top u^(5/6)
  (`top`), density their ratio (`shape`: 0 at edge, 2.6× the back at u ≈ 0.1). Back top and densities from
  `DustModel.Column` (`first`, `lifted`: 256 nodes to 0.2 psi); intermediate density linear (est.). Pall takes over from
  1 to 1.5 wedge lengths (`handoff`). Where lofted dust is thinner than `GONE` (visible over 4 km) there is no head.
- Wilson cloud: Gaussian shell behind the front (0.93 front radius, 0.15–3.5·∛(Y/15) s) when the negative phase
  condenses world air (`BlastWall.condenses`: conventional `Condensation.water`, negative phase p/e² capped at 4 psi,
  G&D §3.05, `Air.surfaceHumidity`: from 51 % RH, so clear weather (70 %) and rain; not biome downfall); ray traversal is
  an event like tornado (`pallWilson`, `wilsonLight`). Camera pall (`NukePall.tick`) also uses mean head.
- Head-dust wind path (`BlastWall.carriedShare`) is the Friedlander integral u·e^(1−u), also after the positive phase:
  negative-phase wind reverses (G&D §3.05), dust returns (total impulse zero). Same for post-front wind sound
  (`BlastPulse.friedlander`).
- Visible shock and shimmer: distortion pass `HeatPass` (`client/nuclear/NukeHeat`, `client-fx.md`): `frontRadius` while
  beyond the fireball; thickness `ShockOptics.DECAY_SHARE` of in-game phase length (`frontRadius − phaseEndRadius`);
  none beyond the dust-wall edge, fades from 0.6 psi (presentation, no consequences).

## Fire
- Firestorm (`client/nuclear/FireStorm` model, `FireStorms` frame, rendered by `PallPass`): sources on a 32-block grid,
  ignition law `FireField` (as server/sound), district flammability from detonation seed (grid in background); flash
  ignition like the server flash layer (`Detonation.flashTicks` by cell light, spread to `IGNITE_SPREAD_S`); wave blows
  out up to half the cell fire over `BLOW_TICKS` (`Grid.before` → `strength`, `Blowout.keep`); flame/smoke by cell age
  (t² growth over `GROW_S`, peak, decay, out by `OUT_S` 12 h); all from detonation age (seek, late entry), no per-cell
  packet.
- Only known fuel burns (`FireStorm.survey`, 128 cells/tick nearest first, `FireStorms.surface`): cured-biome soil, dry
  fuel, buildings (non-natural tops); not green turf, trees, rock, water/ice/snow. Blocks count alike before and after
  the wave (stripped turf = soil, collapsed buildings = piles of their blocks: `lateClientSeesTheSameFuel`) except loose
  rubble (`Kindling.rubble`: gravel, rooted dirt, andesite, tuff; `Surface.LOOSE`). Each of a cell's 3 × 3 points keeps
  its first reading; the cell freezes when all are read (`surveyWhileChunksLoadEndsAsTheFullView`); map-tile land and
  post-wave rubble take the read fuelled share (`landFuel`). Known approximations: coarse-dirt roof rubble reads as soil,
  natural gravel read after its wave as land; unknown cells use epicentre conditions (`NukeWater.under`: a sea burst does
  not burn sea); seen cells stay seen. `NukeAfter` weighs model fire and secondaries by `fuelAt`.
- Flash pyrolysis smoke (`FlashAftermath.Smoke`): world-anchored 12-block grid round the eye, nearest first; volatiles
  bounded by bed load and moisture (`FlashPyrolysis`; no opaque billow at the crosshair). Shown age gates emission and
  puff expiry at front arrival, measured burst → sampled face in 3D (`FlashAftermathClockTest`).
- Settings at detonation, in the packet (absent field = yes): `Detonation.fires` (`nuclear.fires`,
  `fires_per_detonation` > 0; off: no fire zone, haze, glow, storm or roar). `Detonation.blockFire` (`doFireTick` at
  burst, saved `block_fire`, packet tail) is the one source for server and client whatever the rule later: off, the fire
  counter does not ignite (`ScarQueue.budget`), ruins and flash layer write no fire; LOD copies take
  `RuinContext.blockFires(d)` (front copies built under another rule drop at `FrontLods.handOff`, follow `FarLods`);
  `NukeAfter.realFire` draws and sounds the model storm in local chunks too, trust untouched. Plans always carry fire,
  writes decide. GameTests `nuke_flash_firetick_off`/`_on` (rule flipped after the burst), `NukeAfterBlockFireTest`.
- Black rain = parcels' rain-out (`BlackRainModel`: onset on M, deposit `fallout.md`, `BlackRainDepositSeamTest`; only
  under drawn haze, `PallFieldTest.blackRainFallsOnlyUnderTheDrawnHaze`). Needs fires and `Detonation.rain`
  (`nuclear.black_rain`, same packet rule): off, no rain picture/sound, washout or skin contamination anywhere
  (detonations saved without the field read as on, gated by the live rule).
- Storm fades where fire was put out: `FireStorm.trust` checks local-chunk fire only while young (later vanilla fire
  burns out on its own, storm lasts hours); survives replay seek; no local zone chunks = trust 1.
- Client does not know server fire settings: distant fire is the `FireField` model (flash ignition,
  `Detonation.flashTicks`; wave at ground by slant range blows out half from 2 psi; cap 20 000 fires after the wave:
  airburst 15 kt ignites 40 000 to ~146 blocks). Known limit: the model lacks ruins (ruins put out counted layer fire and
  place their own beyond the capped ring: far city fire beyond the model's last ring is missing; local chunks correct it
  near the player). Local chunks use real fire blocks (`FireWatch`); trust in the distant model follows real vs modelled
  local fire (`NukeAfter.trust`, window from last ignition); too few modelled local chunks = unchanged. The server
  spends the fire counter in player chunks first, so the distant model excludes local fires (`nuke` scenario: 8–11
  thousand fire blocks near the viewer at 2 km). Secondaries scheduled from seed after wave arrival; after seek a new
  `Active` skips past events.
- `FireWatch`: global-palette `maybeHas` always says yes (detailed city), small palette remembers burned-out fire; a full
  section count over 16 chunks/tick cost 0.7 ms (burning land) to 3.2 ms (city), so sample every 8th block under a 0.1 ms
  budget (0.07/0.13 ms, 20-tick median). Static world reference resets when nothing burns and on world change (else it
  holds an old `ClientLevel`). Cost: `SCENARIO nuke-sound … watch` (`INCOMING_CITY` detailed city; `SCENARIO city
  old-scan` full count over the same chunks).

## Pitfalls: mushroom render
- Far clip is `renderDistance × 4` blocks: sphere and sky beyond render compressed (`NukeRenderer`).
- Mushroom table stores the epicentre like the pall slot, (x, z, ground y): shaders read `t0.xzy`.
- The stem has no floor (`mushStemSigma`, `mushGap`, `mushLine`; a floor clears ground below the horizon): world depth
  ends rays; it is outdoor air (`mushStep` × `pallOpenHere`: none in caves/rock). Near-volume cells take it to their far
  boundary. Light paths and shadow lines end 5 % of the height under ground zero; `mushTauOf` adds the stem below.
  `MushroomStemFloorTest`, `tools/mushroom_stem_floor_gl.py`.
- Sun depth from the mean field makes the cap a flat sphere: the nearest 0.75 billow tile uses real billows
  (`mushSunTau`), mean beyond. Eye depth for side skylight is ray-traversed (`gTauEye`), else edges vanish and the centre
  blackens. Empty steps use frame jitter, else billow grain never averages.
- Fire under the mushroom comes from the storm fire map (`FireStorm.meanFlame`, trust `gate`), not the haze table (it
  knows no water: orange underside over sea). `MushroomField.fire` writes after frame light.
- Distant mushroom fades into air haze by Koschmieder (`pallAir` in `pall.glsl`, like `Sight.Air`): L = T·L_cap +
  (1 − T)·airlight, cap opacity whole. Airlight (`pallAirLight`) is vanilla's drawn sky along the pixel without sun,
  moon, stars, from `ClientLevel.getSkyColor` and `FxLayer.fogColor` (sky disc 16 above the eye fogged by FOG_SKY,
  0 → render distance, cylinder, smoothstep; fog colour at/below horizon). Never sample the frame: it carries the sun and
  nearby blocks into the cap. `haze` is added after `pallShown`; alpha is matter transmittance only, so the sun never
  shows through a cap (`NukeExposureTest.hazeNeverShowsWhatLiesBehindTheCap`,
  `opaqueCapNeverShowsTheSunNorItsNeighbours`). Under Iris distant hazed matter takes vanilla's sky tone. Haze thins
  with altitude (aerosol scale 1.2 km, clean air 8 km; visibility at sea level): uniform haze leaves a high cap a pale
  ghost. Rain/thunderstorm do not thin with altitude: cap barely visible in rain, invisible in a thunderstorm.
- Cap matter is droplets and NO₂, no colour clock (`MushroomModel.capDrops`/`capNo2`, `MushroomField.capMatter`;
  DESIGN-nuke §1.3): droplets scatter (water content, droplet asymmetry), NO₂ absorbs per channel (`NO2_CROSS` ×
  molecules per cap volume), soil adds gray `CAP_DUSTY` (only if the sphere touched ground not over water,
  `MushroomModel.soil`); delta-Eddington like pall (texel 4 σ' green, texel 5 per-channel ω', g'). Outside whitens as NO₂
  dilutes; interior is brown by multiple-scattering absorption. Fresh ring outside ochre (35° at 15 kt), transmitted
  reddish brown (17°), reflected never reddish brown (`MushroomFieldTest`). Trough walls (R∞ in `mushAt`) use
  hemispheric-mean closure (`mushWallR`, `MushroomField.wallReflectance`, Toon et al. 1989): Eddington gives R∞ < 0 at
  ω' < 1/(4 − 3g').
- Water-burst steam mixes with cap matter: ω' averaged by extinction shares (`STEAM_SHARE` × water under burst × ring
  share, ω' from `STEAM`), never screen-colour blending (inverting zero-clamped Eddington lifts ω' < 0.38 to 0.38).
- Mushroom lifetime (`MushroomModel.lifeSeconds`, also `CloudPuffs.lifeSeconds`, client detonation, `BlastWall` table):
  stabilization plus turbulent dispersion (R²/(g·ε))^⅓ by cap radius (Richardson–Obukhov, ε (est.)): grows with yield.
- Stem/skirt matter is local dust, colour `NukePall.DUST` (`MushroomField.DUST`), stem fed only by wave dust
  (`StemDust`). Ground under stem/skirt/cap is the layer top (`MushroomField.groundUnder`, texel 18.yzw: τ from
  `PallField.tau` at 2 stem radii, ground → dust R∞ as e^(−2kτ)), not bare ground 0.2; sun on pall under the cap passes
  its shadow map (`pallSunAt`). Gray stem by day is cap shadow; the side-lit face is brown like the carpet.
- Stem dust `nuclear/model/StemDust`: from the wave layer (`DustModel.Column.stem` from `stemFrom`: at once for a
  grounded sphere, after `STEM_FROM_S`·∛(Y/15) s for an airburst), rising with stem air (`MushroomModel.stemRise`);
  an airburst dusty stem may never reach the cap (NRC 1985, p. 22); background table (`StemDust.ready`: first frames
  without dust). Stem jets (texel 11.x) rise and appear with `stemRise`; storm smoke top under the mushroom (11.y) is
  `PallField.hazeTop`, storm columns rise to it in pall too (`FireStorms.slot`).
- Stem foot inflow (texel 19, `MushroomField.foot`, `mushFoot*` ↔ `footWidth/footShare/footDensity`,
  `MushroomGlslTest.footMatchesJava`): ground wind carries wave dust into the stem, corner flow ψ = x·z. Band outside
  the wall at height h is top/√(1 + (h/top)²), top = layer top at wall (`PallField.footLayer`, mean of 4 sides); dust is
  layer dust (inflow share `DustModel.stemShare` is band width, not density); layer + inflow = σ/(1 + (h/top)²), no step
  at carpet top (`pallProfile`); above it the band tapers into the wall by merge height (`MushroomField.footMerge`,
  texel 11.w, where that equals stem density); no carpet dust above the inflow front (`stemRise` from arrival at wall +
  `DustModel.stemFrom`). Never truncate the band by density: thick dust shows a sharp flat-topped "cartridge case"
  ledge. Stem and inflow are one dust (`mushMean`, `mushDense`: inflow where denser).
- Inflow light source is shared with the carpet (`pallSource`, material/billow shadows via `slot`), computed once per
  frame in prepass `fx_pall_foot`: cylindrical table 64 azimuths × 16 radii × 32 heights, RGBA32F raw HDR light; two
  bilinear samples interpolate height, azimuth wraps by a repeated first column, radius from 0.6 wall radius to outer
  billow edge. Constants read the shared texture (`mushLoad`), not a per-pixel `gMush` copy; the main pass neither calls
  `pallSource` nor keeps its registers. Separate stem lighting makes a bluish bell on the carpet: below taper carpet
  light, smoothly to stem light at merge (`mushFootLightShare`).
- Pall body `include/fx_pall.glsl` is imported by `core/fx_pall.fsh` and prepass `core/fx_pall_foot.fsh`
  (`#define PALL_FOOT_CACHE`) via `#moj_import <incoming:fx_pall.glsl>`; Forgified Fabric API and Veil handle quoted
  imports differently (`client-fx.md`).
- `FootColumn` integrates positive `footDensity` in closed form (interval bounds by bisection when the front is inside
  the carpet): 64 heights in texels 20–35, 128 radii in 36–67; CPU finds the band edge height per wall offset and
  subtracts the column above it, so hills are not shadowed by nonexistent dust (`FootColumnTest`); GPU applies radial
  wall share. Without it the dome gets full sky and whitens.
- Stem pattern stays `mushLobes`; inflow uses carpet billow scale (`mushInflowLobes`). Carpet and lifted dust share one
  flow map (`carpetFlow`, `carpetUv`: inward, then up; path, swirl, bend are presentation): two path segments offset
  half a cycle (Vlachos, Water Flow 2010), displacement ≤ ⅓ billow tile, phase shifted by spatial noise.
  `mushFootInfluence` from 0.6 stem radius, ≤ two carpet heights beyond the wall, ≤ merge height; inflow only at wall
  and outward (`mushFootWall`). `StemFootTest.stemAwayFromTheFootIsAsBefore` (unchanged above merge and inside);
  `StemFootTest` catches steps/voids along the streamline (density ≥ half carpet or stem). Bounds include full band width
  (`MushroomField.reach`); empty steps use the tapered band (`mushFootBandAt`); slope bound below merge: width ≤ 0.385,
  taper ≤ 1.5/(merge − start). Inflow cylinder checked once per pixel; inside, one flow map per slot. ⚠ Planar corner
  and height decay are approximations (est.); near the axis carpet top remains (stem opaque across).
- Pall/mushroom rays stop beyond 12 dust optical depths along the ray itself (`pallClip`): eye-local dust (`PallFrame.w`)
  thins with altitude like the layer; vertical depths above/below the eye `PallEyeTau` (pall and mean head,
  `NukePall.tick`) combined with ray slope; not closer than half a pall billow tile (the eye may sit in a gap; noise cell
  is a quarter tile; at 1.4 km in 15 kt dust the mean cutoff is 20 blocks). A cutoff at eye-local 12/σ hides the
  mushroom from dusty viewers under thin dust. Mushrooms on the ray ignore the cutoff; pall OFF never cuts rays.
- Mushroom texel 12 has two writers: `frame` writes the churn clock to w, `fire` writes rgb after frame light keeping
  w. Churn is a detonation-age function (`MushroomModel.churn`), never frame-accumulated: seek and late entry match.

## Pitfalls: debris, water, flash marks
- Removed debris is client cosmetic: `S2C.NukeDebris` (removed positions) only to chunk viewers on the ruin tick.
  `WaveEvents` admits each sample against the server tick at receipt, dispatches to `NukeDust.debris` in the drawn
  front's wind window. Pieces ride local wave wind at origin (`BlastGust`: Friedlander with `blastWind` and local phase,
  `BlastWall.carriedShare`); masonry-breach dust (mass for all represented positions, `S2C.NukeDebris.weight`) forms
  downwind billow streaks (`BlastDust`: 4-block cells within 48 blocks, one per chunk beyond, to `NukeDust.NEAR`; fades
  into the Kuhl layer). With game wave 0.35 the near front is slower than real wind: cap wind at in-game front speed,
  air path at front position, no wind ahead (`BlastGustTest.piecesStayBehindTheFront`). Wind clock by detonation ID
  (`ClientNuclear.ticksOf`, `BlastGust.TickClock`): entry and seek replace records while pieces fly.
- Surface litter only turf, litter, leaves (`NukeDust.litter`); no pieces from stone, sand, snow. ≤ 256 streaks per
  detonation (`BlastDust.MAX_STREAKS`, nearer evicts farther). Toppled trunks are removed positions but wood has no dust
  (masonry only); natural ground and rock (`NukeDust.ground`) use pall dust. A streak merges as the layer outgrows it
  (`BlastDust.apart`: σ²/(σ² + σ_layer²)), never expands to layer size (unshadowed billows inside the head make a flat
  veil). Replay seeks spawn no debris (`Replay.event`).
- Camera dust is the pall volume and dust pass; `NukeDust` draws only litter, removed pieces and surface litter (over
  water too: crest drops `NukeWater.front`), lit by the world. Particle billows near the eye would duplicate volume dust
  (stair-steps, dark spheres). No screen veil.
- Dust/surface pieces use the `MOTION_BLOCKING` top: a ceiling in the Nether (dust at epicentre altitude, no surface
  pieces); over the End's void, no terrain.
- Water (`NukeWater`, `BurstWater`, `fx/layer/WaterDecal`, `WaterModel`): skirt over water whitens (`BurstWater.under`);
  head over water (`PallGround` share) is spray, lower, own density (`WaterModel.spray`), drawn by the dust pass, not the
  pall volume; `NukeWater.front` particles are crest drops. Spray starts behind the dust edge by head travel over
  `WaterModel.SPRAY_LAG` (0.5 s; not past the grounded fireball edge; `BlastWall.slot`): spray on the front hides the
  dark ring, the main water-wave cue. Water under the epicentre (client chunk, map tile, else sea level 63) is
  re-evaluated until client age 30 own ticks (100 on entry/seek; `NukeWater.settles`), then fixed. Deadline from
  `Active.age` (packet arrival), not detonation age (late joiners would freeze before the chunk arrives); `BurstWater`
  survives seek (`Active(Active, …)`). Land `groundY` is first air above ground; sight, binoculars, missile and B-2
  (fluid ray) use the surface itself, 62.889 at sea: surface block is `NukeWater.surfaceBlock` (`ceil − 1`), not
  `floor − 1` (shallow water reads as land). `Level.getSeaLevel` is deprecated (always 63): use `WaterDecal.SEA_LEVEL`.
- Flash traces render via `AddSectionGeometryEvent` (game thread; renderer on section-build threads after blocks):
  snapshot everything it reads (marks, neighbour tiers) in the event (`FlashMarksMesh.Section`). `QuadLighter.process`
  multiplies vertex colour (`readExistingColor`): darken via copied model-quad colours. Scorch uses model vertices,
  same layer after blocks (`LEQUAL`), no offset (offset flickers far, opens seams). Silhouette uses cell strips 1/256
  block ahead of the face (strips at model vertices z-fight: bright lines in `flash` frames); beyond ~50 blocks it merges
  with scorch. Neighbour tiers smooth corners, so edge marks rebuild neighbour sections (`FlashMarksClient.dirty`).
- Marks carry block hashes (6 bits; all 32 mark bits used): block changed, mark gone. Server removes marks on
  `BlockEvent.NeighborNotifyEvent` (`setBlock` flag 1, `/setblock`, `/fill`, pistons, explosions, hands; fires for
  unchanged neighbours too: remove only marks the local block no longer holds, `FlashChar.holds`); one chunk packet at
  world-tick end (`FlashSync.onLevelTick`, non-persistent `FLASH_PENDING`). Else a same-type replacement restores the
  mark. `setBlock` without flag 1 is pruned on next chunk save/send (`FlashMarks.pruned`). Client mesh checks the hash.

## Clocks
- Live detonation age (`ClientNuclear.AgeClock`) advances on processed client ticks plus frame fraction. Birth packet
  confirms age 0; each ordered `NukeTick` confirms server game time − detonation time. Steering targets that age plus
  own elapsed time (≤ 40 ticks), buffered two ticks; small errors get proportionally less correction. Speed 0.85–1.2×
  before the 140–200 tick linear lead brake; final speed slews 0.2×/s; lead stops at 200 ticks; show end releases to
  uncapped own time. A late client's first estimate may be replaced before the first draw; once shown it stays
  monotone. Frozen, half-rate or behind-at-admission clients catch up at ≤ 3× for 2 s. A displayed estimate above its
  first anchor advances at half speed until the target reaches it. Tick callers use `ticks(0)`.
- Two viewers agree within 10 ticks after 10 s of normal service after a steady server or short stall. After 20 s
  steady, 60 s at 10 TPS and recovery to 20 TPS, a cold join has 60 s to reach that band and stay. At +10 s the reachable
  gap is ≥ 31.733 ticks (server 1200, resident ≥ 1271.733, joiner ≤ 1240). Trajectory and checkpoints:
  [join calculation](https://github.com/zentixua/incoming/pull/742#clock-contract-and-cold-joins).
- Ruin packets take server age from the preceding anchor; detonation, epoch, server tick and batch ordinal identify a
  delivery. A sample must be fresh at receipt (≤ 20 server ticks after crossing) and at dispatch the drawn front must
  have reached it within the last 20 displayed ticks (`DEBRIS_LATE`); else no debris and no clatter. Accepted live
  clatter travels from the original site arrival; a reconstructed show is silent for clatter. Seek/entry rebuild pending
  and consumed state. Replay clocks: `replay.md`.
- **Server timing limit:** ruins and damage follow the server and can lag the drawn wave by its lead: up to 4.7 s with a
  5.15 s stall in Artem's recorded stream, 8.3 s after 60 s at 10 TPS (`AgeClockLeadProbeTest`). The client applies
  authoritative changes at receipt.
- `PresentationClockTest`: all 1,445 recorded deliveries through drain, overload, restart, joins, frame pacing.
  `ReplayExportFramesProbeTest`: editor vs export ages and wall extinction. `ClientNuclearTest`: freeze, half-rate,
  J3/J6 frame streams with ±25 ms jitter. `-Dincoming.nukeDiag=true` logs `nukeFrame` (epoch, detonation, receive
  nanos, shown/confirmed age, lead, steering, held), `nukeAnchor` (receipt, server age), `nukeEvent` (server tick,
  ordinal, due/shown age, signed skew shown − due, decision, reason).
- A detonation packet may arrive a tick before the client clock reaches its `gameTime`: time never goes below 0.
- Two ages per detonation (`util/StrikeClock`, `docs/design/time.md` §8.3): motion age M (real time plus counted jumps
  in its dimension) for the air; strike clock S (M through the show, then the world rate via `StrikeClock.blend`,
  dS/dt = 1 + (k − 1)·smoothstep(r/60 s): never above k, never catching up the show) for what stays. Server
  `NuclearEvents.motion`/`seconds` now, `motionAt`/`secondsAt` in the past from `util/StrikeHistory` (a sample per real
  minute until M passes 12 h, plus show end, blend end and both sides of each counted jump); client
  `ClientNuclear.Active.motionTicksAt`/`clockTicksAt`. Show ends at `NukeClock.SHOW_S` or the first counted jump
  (`NuclearEvents.endShows`); blend end is an anchor (`rampRate`): a later k never moves the past.
- World clocks (`util/WorldClock` javadoc): `now` (every jump: doses, grid), `rateClock`, `pace` (k ≥ 1), per dimension
  `counted` (nobody awake; held during a front, `NuclearStrikes.frontCrossing`, then counted only if still nobody awake,
  else unseen, `AirAwakeJumpProbeGameTests`; strikes born then take it, dropped if seen, `heldSeen`) and `unseen`. Awake
  is noted at `ServerTickEvent.Pre` (vanilla wakes sleepers in the skip). Fixed-time dimensions count no jumps. `/time
  set` vs `add` from `CommandEvent`'s last child context (`/execute … run` too); datapack functions fire none: their
  forward sets count as additions (limit).
- `S2C.NukeClock` (clocks, receiver dimension's jumps, every anchor) to every player each second, at show end, on entry
  and the tick the count rises (`WorldClock.countedRose`, before detonations on join); a Flashback snapshot's last copy
  restores them on seek (`ClientNuclear.ANCHORS` outlives `rewound`); none recorded = 20-minute show, no jumps
  (`Clocks.NONE`).
- On M: `Active.airTicks`/`airSeconds`, pall `PallField.motion` (`AirWiringTest`); front, flash, Wilson cloud, sounds,
  ruin events keep real age; fire uses S.
- Shared states (time.md rule 8, `util/RecoveryClock`): real while a cause is in its show (the youngest detonation that
  acted; ids grow; a conventional strike's show end `warhead/StrikeShow`: max(π/N apex, crater fuel burn-out)), then
  the blend from the last show's end; every jump counts; event time (real + counted) for exposure windows.
- Bodies (`radiation/BodyClock`, attachment `BODY_CLOCK`, not copied on death): sickness (`RadiationDose.exposedAt` in
  body-clock ticks) and burn pacing (`BurnsEffect.pace` by `BodyClock.lastSecond`). Players stepped once a second
  (`BodyClock.tick`), mobs by their effects; a step after more than `PRESENT_GAP` ticks is an absence (nothing elapses,
  no fatal-stage login). A body without a clock starts at `WorldClock.now`. Causes: `RadiationTicker.addDose(…, d, ago)`
  (a late mob dates exposure by the cause's S; `MobFallout` by `secondsAt` at the crossing: limit, a mob first dosed
  while unloaded returns sick by then, one already sick when unloaded is frozen), fallout/rain on a player
  (`BodyClockGameTests.falloutHoldsThePlayersClock`), `FlashBurns`. Detonation ids are per dimension: a step in another
  dimension drops the cause (`CrossDimensionCauseTest`).
- The ear is the client's (`client-sound.md`), kept on the server across relogs (`radiation/Ears`, attachment `EAR`,
  opaque tag ≤ `C2S.Ear.EAR_BYTES`, `S2C.Ear` on login).
- `Detonation.dayTime` is unread, kept for formats. Per-detonation anchors (`NuclearEvents.Anchor`: world clock at burst
  and show end, dating bodies' exposure, plus `StrikeClock` anchors) and history persist; a save without them = 20-minute
  show, no jumps. A backdated test detonation uses `NuclearEvents.add(d, level)` (a vanilla day).
- `Detonation.STREAM_CODEC` (3.1.0 fields) is frozen: new fields go in `CODEC` (`optionalFieldOf`) and at the end of
  each detonation packet (`NukeDetonation`, `NukeSync`; `replay.md`).
- Client scenarios (`incoming.scenario`, same-JVM server) derive wind/seed from detonation ID
  (`NuclearWarhead.SCENARIO`), not `level.random`, so frames compare across runs.

## Pitfalls: sound, mobs
- Camera (engine listener) hears the detonation; the player holds ears/body (a projectile camera can circle 32–42
  blocks from the burst with the player km away). `NukeSounds.Schedule` meets the front twice (`FrontMeeting`): camera
  gets wave sounds, echo/wind (`arrive`), eye dust; the player's body gets hearing/tilt (`hit`) by its own
  pressure/path/phase. Camera within one tick's front path of the player meets by body on the same tick (else a
  one-tick-early ear hit muffles its own sounds). Meet only when the front crossed this tick (`FrontMeeting.passed`:
  front was before it, or position moved toward the burst by ≤ `JUMP`): "front beyond position" replays the hit when the
  camera teleports behind the front. Spectator body is the camera: through another entity the client `LocalPlayer` stays
  put. Body effects belong in `hit`.
- Villager panic sets `WALK_TARGET` (brain runs), not `PANIC` activity (summons golems); flee goals clear the memory
  only while it is still theirs.
- Flee goal (priority −1, `MOVE`) overrides `SitWhenOrderedToGoal`: owned mobs (tamed, `OwnableEntity`, leashed, named)
  stay. Enclosed mobs always report `isDone()`: search at most every `MIN_REPATH`, a path to nowhere doubles the delay
  (GameTest `nuke_panic`: cow in 1×1 pen, 3–6 searches, 33 without backoff). Sheltered waves do not scare.
- Flee position is custom (`MobPanic.place`), not `DefaultRandomPos` (random height, sideways and underfoot picks read
  as enclosure: mobs stood 4–8 s). An empty search is not always a pen: airborne mobs wait for ground; flyers without
  their own check (parrot, allay) take a solid path-blocked cell as stable; fallback `LandRandomPos` lifts out of solid.

## ICBM arrival
- `IcbmArrival`, `IcbmApproaches`, `IcbmArrivalRenderer` use the NUKE airframe's FlightScale speed (not physical). Once
  ready ground is known in the final window its exact geometry persists in `ScheduledStrike.arrival` for detonation.
  Window ≤ 30 s (`IcbmArrival.WINDOW`; at real speed no higher than luminous onset `ONSET`, 80 km), never during first
  stage burn (`IcbmArrival.BOOST` = `Ascent.burnTicks`, 61 s); shorter flights split climb/fall in the same proportion
  (`IcbmArrival.boost` → `IcbmEntity.prepare`; default 90 s: 60.3 climb, 29.7 fall); no flight setting. An unready target
  has no speculative head.
- `NukeApproach` snapshots carry only active terminal paths and the server epoch; one tick interpolation, no countdown
  extrapolation; a stalled server pauses upstream like an entity, never at the burst. `NukeDetonation.strikeId`
  consumes exactly its own head; the wake (≤ `IcbmArrival.WAKE`) survives warning removal. Legacy detonation packets
  keep location matching. Clear/dimension/replay reset arrival state.
- Look: `nuclear/model/ReentryGlow` (Allen–Eggers speed at the head's real height, drag power × luminous efficacy:
  magnitude −11…−14 from 5–10 km, `ReentryGlowTest`); head via `FarSprites.light` (core, glare, veil, adaptation), world
  light via `HeatPass.Frame.light` (`IcbmArrivalRenderer.heat`); wake glows for the real quench time ∝ 1/ρ along the game
  path, drawn until below `FAINT` on screen (fixed e-folds end in a hard white cut at night). A 1.5 m spot is one pixel
  at 2 km. Glows/ribbons need positive source-sized softness: zero skips the scene-depth sample and haloes over nearby
  Iris masonry (`arrival 1`, house 50, camera 11/2/0/800).

## Shared nuclear flash light
- `FlashLight`: visible pulse/area source, opening-transfer law; `NukeLight`: one frame sample/exposure before fog for
  all nuclear illumination (firebody film cancels it once against its own ambient reference). By day exposure
  E0·r^(f·day) (design fireball-light; f ½ for a flash, 0.85 for lasting light, `NukeLight.adapt`): daylight ×
  `daylight()`, ball light (amber dome too) × `frameExposure()`; eye veil `flashVeil`. Not covered: quad daylight,
  vanilla hand; no ball shadows (screen-space ones move with view). Blindness never dims it.
- `FlashLight.temperature` is escaping brightness temperature, never core gas temperature: not for server energy or
  injury. Derivation, opening approximation, outside-OpenAir limit: DESIGN-nuke §6. Sealed eye/world pixels get no new
  flash; block light is never an opening.
- A distant ball is seen by the visible share of its disc above the terrain line (`NukeLight.share`: `Sightline` from
  ground under the centre, `FarBlasts.visible`), not one ray to its centre (a ground ball's centre sits at ground level;
  tree crowns 2 km out cut light 3.5× with 94–98 % of the disc open; `NukeLightShareTest`); glare and dazzle stay
  yes/no at half. Paused time cannot advance adaptation; reset/seek reconstructs exposure. Transient frame flash skips
  non-live detonations rebuilt by sync/seek; their steady light still adapts.
- Vanilla sky flash (`ClientLevel.setSkyFlashTime`; also full-day light map: only under ≥ 0.98 white fill) mixes toward
  white by min(1, timer − partial tick): a timer renewed to one tick each frame is a 20 Hz sawtooth (±0.055 luminance);
  `SKY_FLASH_TICKS` is 3: fog colour reads the sky before the `ComputeFogColor` renewal (`NukeFlashSkyTest`).

## Dust source material
- Server cells: 64 blocks out to optical depth 1 at one second, 256 blocks out to 0.05 (presentation keeps its own
  thresholds). A cell closes 200 ticks before the front reaches its nearest ground point; surveys continue after
  detonation; instant sources start from observations at birth.
- Class by column plurality, ties water, sand, soil, hard; unread cells: 1/d²-weighted vote of the 8 nearest closed
  centres (`MaterialMap.Nearest`); cells due together share samples. Ground-zero wetness: origin block, surveyed
  ground, soil.
- `NuclearEvents` keeps the UUID across detonation: open sources save birth samples, timestamped observations and
  frontier tick; finished ones packed cells. A malformed entry is isolated; a worker failure publishes the uniform seed.
- Checkpoints stand alone (partial maps carry fractional origin and sealed extent); four cells per byte, byte runs when
  smaller. 64 KB per framed packet: a typical 1 Mt source fits whole, an incompressible 330,870-cell airburst needs
  82,718 B, 17 sources fit in 1.5 MB. Cold delivery nearest first, 12,500 material bytes per part, 20 parts per rolling
  second per viewer.
- `ClientNuclear.Active.sourceMaterial()`: class, commit status, origin wetness; the detonation packet carries the
  frozen seed for an unwarned viewer (`frozenFallback()` until its cell arrives); empty outside the footprint; a source
  without a revision freezes the first local terrain answer per cell.
