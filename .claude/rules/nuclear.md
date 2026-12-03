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
- Units: model in m/s/kt; `Detonation.blocks/metres` convert by `effects_scale`. In-game front `FrontProfile`
  (`Detonation.arrivalTicks/frontRadius`): model speed to two sphere radii (≤ 200 blocks), blending by 600 blocks to
  sound-speed share `nuclear.wave_speed` (per detonation, `Detonation.wave`; 1.0 real: ruins in seconds); beyond 0.3 psi
  (dust-wall edge) only sound. Dust wall, haze, sound, damage, knockback, ruins (chunk centre) take arrival only here.
- `nuclear/model/`: pure physics, unit-tested. `HobBlast`: ground pressure by burst height (Brode to 2 psi, DNA
  standard beyond, table over ln R and angle); arrival and positive phase from Brode's PT subroutine, phase below 1 psi
  Kinney–Graham. Also sphere, mushroom, light, prompt radiation, fallout, black rain, crater, injuries (`BlastInjury`).
- `Detonation`: all server/client inputs of one burst; point pressures (`overpressureKpa`, along-ground
  `dynamicPressureKpa`, `blastWind`, `positivePhaseSeconds`, `ground*`): an elevated point is ground with burst height
  minus its height; above the burst, a surface burst (upper bound (est.), DESIGN-nuke §1.1). Hits down to 0.3 psi
  (`HIT_KPA`); front window by slant range `blastReach`, not ground `radiusMax`.
- `NuclearEvents` (SavedData), `NuclearWarhead` (per-entity light/radiation), `NuclearStrikes` (ICBM launch, timer, sync).
- `radiation/`: dose attachment; `RadiationTicker` (1/s: fallout × shielding + contamination); `Shielding` (path mass on
  rays to burst/sky, or to sky-exposed surfaces for fallout); `WornShielding` (data map, else Mekanism; sum ≤ 1; new
  exposure only); `FlashBurns` (by armor slot); `FlashEyes` (attachment `RETINA`, `S2C.RetinaScars` full state; client
  glare in `NukeFlash`); burns cap health while healing.
- `flash/` (DESIGN-nuke §3.7): `FlashChar` (tags `nuke_chars`/`nuke_soots`, tier 1–7 by light × angle, one-int mark with
  block hash), `FlashMarks` (chunk attachment; limits `MAX_CHARS`/`MAX_SHADOWS`/`MAX_LAYERS`, lowest IDs evicted; the
  packet decoder checks the same limit: a 17-layer chunk disconnects a client), `FlashShadows` (snapshot on burst tick),
  `FlashSync`. Client: `FlashMarksClient`, `FlashMarksMesh`, `FlashAftermath` (EMP at lamps in darkened districts, radius
  `Blackouts.nukeRadius` from the packet; pre-wave wisps; live only).
- `MobPanic`: flee goal per `PathfinderMob`, triggered by flash (`NuclearWarhead.expose`) and wave (`BlastBody.hit`).
- Aftermath client: `NukeEchoes` (`client/sound/BlastEchoes`), `NukeAfter` (city roar `FireRoar` from `FireStorm` and
  local `fx/FireWatch`; inward wind, secondaries from `FireField`), `NukeSounds.Schedule.clatter` (`S2C.NukeDebris`,
  law `Clatter`), `AnimalSilence`.

## Mushroom and fireball
- Mushroom is a volume in the pall pass (`fx_pall`). Laws: `MushroomModel`, `BlackBody`; rise `CloudModel`, one law for
  sphere and cloud, top S + (E − S)(1 − e^(−t/τ)), τ and height from Wasp 1 kt, Grable 15 kt, Glasstone–Dolan table
  2.12 for 1 Mt (Nevada heights AGL); ring top/centre never descend (`MushroomModelTest`). Table
  `client/nuclear/MushroomField` (68 texels); shader `include/mushroom.glsl` + `mush*` in `fx_pall.glsl`, law copies
  checked by `MushroomGlslTest`. Billows: noise channel B domes; stem: R-channel patches.
- Water burst adds a hollow column with spray crown to the same volume (`WaterModel.column`, smooth-minimum union,
  white drops g 0.85); dry bursts compute none.
- Fireball is the same shape from frame one: cap = sphere (`FireballModel.radius`, `centreHeight`), ring grows by
  `rollUp` (numbers move, no image swap). Temperature: Stefan–Boltzmann from luminosity until the second maximum (15 kt
  minimum ~10 ms, under white screen), then cooling (`FireballModel.temperature`). Edge mixing `MushroomModel.edgeShare`.
  The jet hollow (`MUSH_HOLLOW_*`) is subtracted by smooth maximum, only removing matter
  (`MushroomGlslTest.capRollKeepsRimAndBounds`).
- Surface pattern baked (`NukeBallSurface`, `textures/fx/nukeball.bin`, `tools/bake_fx`: Mantaflow hot-gas bubble; mean
  p⁴ = 1). Absent before the luminosity minimum (smooth shock, G&D 2.117–2.119); clumps at breakaway
  (`breakawaySeconds`, 15/11 of minimum; Brode 1963; spread ~4.5 %, correlation 0.15 R (est.) from Trinity 25 ms),
  then follows rise in fireball radii (`surfaceRise`, one pattern for all yields); gives way to billows `SKIN` during
  rollup. Bake uses a 1 m sphere: Mantaflow buoyancy is per cell, a 200 m one does not rise.
- Fireball light on surroundings: Lambertian sphere at black-body brightness (`MushroomModel.light`, L·R²/d²) on
  stem/skirt/column, particles (`FxLights`), world (`MushroomField.balls`), glare (`NukeRenderer.fireballs`), amber sky
  (`NukeSky.amber`; with `NukeFlash` glare uses weather at burst, `Detonation.visibility`,
  `ThermalModel.transmittance`, Glasstone fig. 7.104; sky-glare share 0.6 (est.)), dust, pall, Wilson cloud
  (`CloudPuffs.pallLight`). This light stays in frame measure (real brightness, beam through dust e^(−τ)); capping it
  to on-screen sphere brightness kills night haze glow and day orange ground light.
- Matter cannot exceed screen white: at pall ray end overbrightness becomes pixel coverage (cover·L) added over what is
  behind; transmittance stays real. Else a sphere in distant haze is a pale patch in the day sky.
- Emission (`mushAt` → `emitted`) gets fireball exposure and a film curve (presentation; `NukeExposure` ↔
  `mushBallGain`, `mushFilm*`): exposed for the visible surface (cap-edge temperature, not core), K·L^β in noon whites
  (K 0.233, β 0.15, day and night). Only while the sphere is a sphere: ring share (`filmShare`, 0.15 → 0.45, ~5 → 7 s at
  15 kt) hands to the `pallShown` path, but only once the surface through air is dimmer than 1–25 noon whites
  (`filmShare(roll, lit)`: above ~50 kt rollup ∝ Y^0.2 precedes cooling ∝ Y^0.44;
  `NukeExposureTest.bigCapsDoNotBlowTheFrameAgainAtRollup`). Blend finished images, never emission. Per-channel curves
  whiten the rolled cap at night: `rolledCapIsComposedAsBeforeThroughHaze` (Java copy `NukeExposure.pixel`),
  `shaderBlocksAreWhatTheJavaCopyModels` (compares whole `fx_pall` blocks, whitespace/comments ignored),
  `silentShaderEditsFailTheCheck`, `fireballKeepsItsPatternFromOneToFiveSeconds`. Edit shader and copy together.
- `mushBallCap` (≤ on-screen sphere, then L·R²/d²) only for the Wilson shell (else a white disk at 0.5–1 s) and
  glare/veil (`NukeExposure.capShown`). Droplet phase near the sphere averages its disc (`hgDisc`): a point peak (g 0.85:
  82 vs ~11 for a 30° disc) makes the shell outshine the sphere.
- Flash frame `NukeFlash.overexposed` (DESIGN-nuke §6); eye veil from pulse maximum. Volume noise prepares at world entry
  (`IncomingClient.login`): `/incoming nuke now` gives no warning. Day world shadow: map `fx_mush_shadow`.

## Pall and dust layer
- `PallField` (field), `NukePall` (camera), `NukeAsh`; `PallPass` renders. Haze = fire smoke parcels
  (`nuclear/model/SmokeParcels`, laws in javadoc): a point reads the newest parcel over it, travel from the zone's
  downwind edge (`DownwindFireZoneSmokeTest`), same in Java/`pall.glsl`/`startSeconds`; faded only below `GONE`
  (`theBandHasNoCut`). Row a = parcels (128 nodes); fire light = row b × zone fire share (a third read breaks the AMD
  budget). No time-of-day logic. Client detonation lives while its pall shows.
- Pace game-tick timers on a fixed game-time grid (`BurnsEffect`: every 20th tick), never on the timer's own remainder.
- Pall laws are copied in `shaders/include/pall.glsl` (`PallGlslTest`); `pallBallShare`/`pallBurn` copy
  `CloudPuffs.ball`/`burn`. Edit both sides.
- Dust and wall head are one layer (`DustModel`; "Blast-lofted dust" survey, DESIGN-nuke §6), not fitted curves: wave
  lofting during local positive phase (`HobBlast` pressure/phase/along-ground share; Gaj and Small 1991 rough-plate u*,
  suspension from 10× threshold, saltation below; `Surface.REFERENCE` dry loamy sand) plus collapse debris (0.6–6 psi).
- Wave-phase top: Kuhl's dusty layer h = 0.1·R^(1/6)·(U_s·τ)^(5/6), U_s·τ = front path along its normal over dust age
  (`waveTop`), never arrival speed × phase (2·10⁶ m, 18 km top). Airburst: ∫cos α along the ground trace (`normalPath`,
  cos α = √`alongGround`); regular reflection's trace outruns the front, so use slant-range increment, stem path in Mach
  region. Then heated ground lifts it (`RISE_S` 60 s, cap 400·∛(Y/15) m); five bins 3–400 µm settle, fines dilute over
  `FINE_S` 800 s; k = 3Q/(2ρD) (108 m²/kg).
- Age < positive phase is head, older pall; handoff over half a phase (`BlastWall.handoff`, `PallField.pallShare`),
  depths sum to the layer (`PallFieldTest.headAndPallAreOneLayer`, within 20 %). `DustModelTest` (15 kt/592 m): top
  6–30 m at 0.25 s, 50–150 m after 5 s (Rosenblatt 60–150); 1.42 km dark till minute 20 (Fujii in Hersey); pall visible
  ~1.6 h surface, ~1.7 h airburst; the pall slot is held that long. Every view draws one field (`dust-wave.md`).
- `(est.)` in `DustModel` (Hiroshima fit): debris 0.1 kg/m² with `FINE_S`, `STEM_*`, `RISE_S`, `TOP_MAX`, `TOP_C`, heating
  share 0.2, γ 5 K/km, entrainment wind over pressure phase (survey §8.1), `lifted` as dynamic-pressure impulse.
- Colour is the soil's: `PallGround` a = sand (`FarTerrain.sand`), `PallField.sandShare` mixes `DUST`/`SAND` (AERONET ω,
  Dubovik 2002) by mass. Soot = fire zone × `FireStorm.growth` (`PallField.smoke`) in head and pall (a constant makes a
  black disk).
- One blanket from above: patches mix over one eddy turnover (`PallField.mixed`) to `MIXED` 0.2 of mean (Willis and
  Deardorff 1976, (est.)); top × (1 ± `BUMPS` 0.3, Stull 1988, (est.)), bumps never holes; trough light = layer-top light.
  `PallFieldTest.oldPallIsOneBlanket`.
- Wind carries matter from the moment lofted (`PallField.share`, `drift`), not whole-pall travel since burst (puts the
  edge 100–200 blocks ahead of the server front). `PallField.extent` grows with drift; the terrain map stays at
  `sourceExtent` (else camera cells coarsen to 500 m).
- No dust over water: spray layer `PallField.spray` to crest-stripping height (`WaterModel.sprayHeight`), top falls to 0.6
  (est.); visible over 60 m, thins in 30 s, out in 3 min. Water bursts add base surge (`PallField.surge`). These feed the
  camera (`sigma`, `mist`, sound, ash) and dust pass; the pall volume draws only fire-zone haze (`PallPass.ROWS` 2).
- Matter follows its source (position − drift): dust over water stays dust, spray ashore spray (`PallGround` ch. 2,
  `PallField.Water`). No haze over open sea (`PallGround.hasLand`). Pall slot only for haze, Wilson shell, mushroom or
  storm (`NukePall.visible`). Unknown water takes the nearest known (`PallGround.nearest`), never an average.

## Dust wall head and Wilson cloud
- `BlastWall` holds camera laws (eye dust, sound, `sigma`/`tau`); the dust pass draws ground dust, the pall only the
  Wilson shell. The front is invisible; ground wind (`groundWind`: Rankine–Hugoniot × √along-ground share) lofts soil or
  spray. Fire light from below = `PallField.fireLight`.
- Head = youngest pall dust, a wedge from front to local phase end (`tail` solves arrival + phase = t; 15 kt/592 m phase
  0.45 s under burst, 1.29 s at 5 km), ring on actual epicentre (drift 0 at front).
- No ground dust inside the fireball (`underBall`, `FireballModel.groundRadius`); wedge, handoff (`HANDOFF_TO`) and spray
  stop at its edge. A wedge back younger than its phase (`backAge`) uses that age's top. Airburst spheres never touch.
- `BlastWallTest.headTopIsTheBoundaryLayer`: top from zero, ≤ ~7 m in the first 0.1 s, no spikes, sags ≤ 2 % and 5 cm.
  Out-of-game limit: low airbursts above 15 kt (1 Mt at 700 m) touch behind the front; game bursts never do.
- Across the wedge: `lifted` by impulse, top u^(5/6), density their ratio (`shape`); `DustModel.Column` 256 nodes to
  0.2 psi; intermediate density linear (est.). Pall takes over 1–1.5 wedge lengths. Thinner than `GONE`: no head.
- Wilson cloud: Gaussian shell (0.93 front radius, 0.15–3.5·∛(Y/15) s) when the negative phase condenses
  (`BlastWall.condenses`: `Condensation.water`, p/e² capped at 4 psi, G&D §3.05, `Air.surfaceHumidity` ≥ 51 % RH); not
  biome downfall.
- Wind path behind the front (`BlastWall.carriedShare`, `BlastPulse.friedlander`) is the Friedlander integral u·e^(1−u)
  past the positive phase: negative-phase wind reverses (G&D §3.05), total impulse zero.
- Shock shimmer: `HeatPass`/`NukeHeat`; thickness `ShockOptics.DECAY_SHARE` of in-game phase length; fades from 0.6 psi
  (presentation).

## Fire
- `FireStorm` (model), `FireStorms` (frame): 32-block grid, ignition `FireField`, flammability from detonation seed; flash
  ignition by `Detonation.flashTicks`; wave blows out up to half (`BLOW_TICKS`); t² growth, decay, out by `OUT_S` 12 h;
  all from detonation age, no per-cell packet.
- Only known fuel burns (`FireStorm.survey`, nearest first): cured soil, dry fuel, buildings; not turf, trees, rock,
  water/ice/snow; counted alike before/after the wave (`lateClientSeesTheSameFuel`) except loose rubble
  (`Kindling.rubble`); a cell freezes once all 3 × 3 points are read (`surveyWhileChunksLoadEndsAsTheFullView`). Known
  approximations: coarse-dirt roof rubble reads soil, natural gravel after its wave reads land; unknown cells use
  epicentre conditions (`NukeWater.under`). `NukeAfter` weighs by `fuelAt`.
- Pyrolysis smoke (`FlashAftermath.Smoke`, 12-block world grid, `FlashPyrolysis` bounds); shown age gates it at front
  arrival in 3D (`FlashAftermathClockTest`).
- Settings at burst ride the packet (absent = yes): `Detonation.fires` off = no zone, haze, storm or roar.
  `Detonation.blockFire` (`doFireTick` at burst, saved `block_fire`) is the one source for server and client: off, the
  counter does not ignite (`ScarQueue.budget`); LOD copies take `RuinContext.blockFires(d)` (stale front copies drop at
  `FrontLods.handOff`); `NukeAfter.realFire` still draws the model storm. Plans carry fire, writes decide. GameTests
  `nuke_flash_firetick_off`/`_on`, `NukeAfterBlockFireTest`.
- Black rain = parcels' rain-out (`BlackRainModel`, onset on M; `BlackRainDepositSeamTest`,
  `blackRainFallsOnlyUnderTheDrawnHaze`); needs fires and `Detonation.rain` (old saves read on, gated by the live rule).
- `FireStorm.trust` checks local fire only while young (vanilla fire burns out, storm lasts hours); no local chunks = 1.
- Client does not know server fire settings: far fire is the `FireField` model (half blown out from 2 psi; cap 20 000
  after the wave; 15 kt airburst ignites 40 000 to ~146 blocks). Known limit: no ruins in the model (far city fire past its
  last ring is missing). Local chunks use real fire (`FireWatch`), trust follows real vs model (`NukeAfter.trust`). Server
  spends the counter in player chunks first. After seek a new `Active` skips past secondaries.
- `FireWatch`: global-palette `maybeHas` always yes; full section counts cost 0.7–3.2 ms/tick, so sample every 8th block
  under 0.1 ms (0.07/0.13). Static level reference resets when nothing burns and on world change. Cost:
  `SCENARIO nuke-sound … watch` (`INCOMING_CITY`).

## Pitfalls: mushroom render
- Far clip is `renderDistance × 4`: sphere and sky beyond are compressed (`NukeRenderer`).
- Table epicentre is (x, z, ground y) like the pall slot: shaders read `t0.xzy`.
- The stem has no floor (a floor clears ground below the horizon): world depth ends rays; outdoor air only
  (`pallOpenHere`). Light/shadow paths end 5 % of height under ground zero, `mushTauOf` adds the stem below
  (`MushroomStemFloorTest`, `tools/mushroom_stem_floor_gl.py`).
- Sun depth from the mean field flattens the cap: nearest 0.75 tile uses real billows (`mushSunTau`). Eye depth for
  skylight is ray-traversed (`gTauEye`). Empty steps need frame jitter.
- Fire under the mushroom from `FireStorm.meanFlame`, not the haze table (no water: orange over sea).
- Distant mushroom: Koschmieder (`pallAir`), L = T·L_cap + (1 − T)·airlight, cap opacity whole. Airlight
  (`pallAirLight`) is vanilla's sky along the pixel without sun/moon/stars from `getSkyColor` and `FxLayer.fogColor`.
  Never sample the frame: it carries the sun and nearby blocks into the cap. Alpha is matter transmittance only, the sun
  never shows through (`hazeNeverShowsWhatLiesBehindTheCap`, `opaqueCapNeverShowsTheSunNorItsNeighbours`). Haze thins
  with altitude (aerosol 1.2 km, clean air 8 km), rain/storm do not (cap invisible in a thunderstorm).
- Cap matter: droplets and NO₂, no colour clock (`capDrops`/`capNo2`, DESIGN-nuke §1.3); soil adds gray `CAP_DUSTY` only
  if the sphere touched land; delta-Eddington. Outside ochre (35° at 15 kt), transmitted reddish brown (17°), reflected
  never reddish brown (`MushroomFieldTest`). Trough walls use hemispheric-mean closure (`mushWallR`, Toon et al. 1989):
  Eddington R∞ < 0 at ω' < 1/(4 − 3g'). Steam mixes by extinction-weighted ω' (`STEAM_SHARE`), never screen blending.
- Lifetime (`MushroomModel.lifeSeconds`, also `CloudPuffs`, `BlastWall`): (R²/(g·ε))^⅓ (Richardson–Obukhov, ε (est.)),
  grows with yield.
- Stem/skirt are local dust (`NukePall.DUST`), stem fed only by wave dust (`StemDust`: from `stemFrom`, ∛(Y/15) scaled
  for airbursts; airburst stems may never reach the cap, NRC 1985 p. 22; table built in background). Ground under them is
  the layer top (`MushroomField.groundUnder`, e^(−2kτ)), not bare ground. Gray stem by day is cap shadow.
- Stem foot inflow (`MushroomField.foot` ↔ `mushFoot*`, `MushroomGlslTest.footMatchesJava`): corner flow ψ = x·z;
  band top/√(1 + (h/top)²), layer + inflow = σ/(1 + (h/top)²) (no step at carpet top), tapering into the wall by merge
  height (`footMerge`). Never truncate the band by density: a flat-topped "cartridge case" ledge appears. Inflow light
  is shared with the carpet via prepass `fx_pall_foot` (64 × 16 × 32 RGBA32F raw HDR); constants via `mushLoad`, not a
  per-pixel copy. Separate stem lighting makes a bluish bell. `FootColumn` subtracts dust above the band edge so hills are
  not shadowed (`FootColumnTest`). Flow map `carpetFlow`: two half-cycle offset segments (Vlachos, Water Flow 2010),
  displacement ≤ ⅓ tile. `StemFootTest` (no steps/voids; unchanged above merge). Slope bound: width ≤ 0.385, taper ≤
  1.5/(merge − start). Planar corner and height decay (est.).
- `fx_pall.glsl` is imported via `#moj_import <incoming:fx_pall.glsl>`; Forgified Fabric API and Veil treat quoted
  imports differently (`client-fx.md`).
- Rays stop past 12 dust optical depths along the ray (`pallClip`, `PallEyeTau`), never closer than half a billow tile
  (the eye may sit in a gap); an eye-local 12/σ cutoff hides the mushroom under thin dust. Mushrooms ignore the cutoff;
  pall OFF never cuts.
- Texel 12: `frame` writes churn to w, `fire` writes rgb keeping w. Churn is a function of detonation age, never
  accumulated (seek and late entry match).

## Pitfalls: debris, water, flash marks
- Debris is client cosmetic: `S2C.NukeDebris` to chunk viewers on the ruin tick; `WaveEvents` admits each sample and
  dispatches it in the drawn front's wind window. Pieces ride `BlastGust` (Friedlander); masonry dust streaks
  (`BlastDust`, ≤ `MAX_STREAKS` 256) merge into the layer as it outgrows them (`apart`: σ²/(σ² + σ_layer²)), never expand
  (flat veil). Game wave 0.35 is slower than real wind: cap wind at in-game front speed
  (`BlastGustTest.piecesStayBehindTheFront`). Wind clock by detonation ID (`BlastGust.TickClock`).
- Litter only turf, litter, leaves; wood has no dust (masonry only); natural ground uses pall dust. Seeks spawn no debris.
- `NukeDust` draws only litter and pieces; volume dust is the pall/dust pass. Eye-near particle billows duplicate it.
  No screen veil.
- `MOTION_BLOCKING` top is a ceiling in the Nether; the End's void has no terrain.
- Water: skirt over water whitens; head over water is lower spray. Spray starts `WaterModel.SPRAY_LAG` (0.5 s) behind the
  front: on the front it hides the dark ring, the main water cue. Water under the epicentre is re-evaluated until client
  age 30 own ticks (100 on entry/seek; `NukeWater.settles`) from `Active.age` (packet arrival, else late joiners freeze
  before the chunk), then fixed; `BurstWater` survives seek. Surface block is `NukeWater.surfaceBlock` (`ceil − 1`,
  62.889 at sea), not `floor − 1`. `Level.getSeaLevel` is deprecated: use `WaterDecal.SEA_LEVEL`.
- Flash traces render in `AddSectionGeometryEvent`: snapshot everything read in the event (`FlashMarksMesh.Section`;
  builders run off-thread). `QuadLighter.process` multiplies vertex colour: darken via copied quad colours. Scorch at
  model vertices with `LEQUAL`, no offset (flicker, seams); silhouette strips 1/256 block ahead (strips at model vertices
  z-fight). Edge marks rebuild neighbour sections (`FlashMarksClient.dirty`).
- Marks carry a 6-bit block hash. Server removes marks on `NeighborNotifyEvent` only where the block no longer holds them
  (`FlashChar.holds`), one packet at tick end (`FLASH_PENDING`); `setBlock` without flag 1 is pruned at save/send
  (`FlashMarks.pruned`).

## Clocks
- `ClientNuclear.AgeClock`: client ticks plus frame fraction; birth packet confirms 0, each `NukeTick` confirms server
  age; steering toward it within a two-tick buffer; speed 0.85–1.2×, lead brake 140–200 ticks, slew 0.2×/s; catch-up ≤ 3×
  for 2 s; once shown monotone. Tick callers use `ticks(0)`.
- Two viewers agree within 10 ticks after 10 s of normal service; a cold join after 60 s at 10 TPS reaches that within
  60 s ([join calculation](https://github.com/zentixua/incoming/pull/742#clock-contract-and-cold-joins)).
- Ruin samples must be fresh at receipt (≤ 20 server ticks) and reached by the drawn front within 20 ticks
  (`DEBRIS_LATE`), else no debris or clatter; reconstructed shows are silent. Replay: `replay.md`.
- **Server timing limit:** ruins and damage can lag the drawn wave by its lead: 4.7 s with the 5.15 s stall in Artem's
  recorded stream, 8.3 s after 60 s at 10 TPS (`AgeClockLeadProbeTest`).
- Tests: `PresentationClockTest` (1,445 recorded deliveries), `ReplayExportFramesProbeTest`, `ClientNuclearTest` (J3/J6
  streams, ±25 ms jitter). `-Dincoming.nukeDiag=true` logs `nukeFrame`, `nukeAnchor`, `nukeEvent`.
- A packet may arrive before the client clock reaches its `gameTime`: time never goes below 0.
- Two ages (`util/StrikeClock`, time.md §8.3): M (real + counted jumps) for the air; S (M through the show, then
  `StrikeClock.blend` dS/dt = 1 + (k − 1)·smoothstep(r/60 s), never above k) for what stays. Past values from
  `util/StrikeHistory`. Show ends at `NukeClock.SHOW_S` or the first counted jump; blend end is an anchor (`rampRate`).
- World clocks (`util/WorldClock`): `now`, `pace`, per-dimension `counted` (nobody awake; held during a front, then
  counted only if still nobody awake, `AirAwakeJumpProbeGameTests`) and `unseen`. Awake noted at `ServerTickEvent.Pre`.
  `/time set` vs `add` from `CommandEvent`; datapack forward sets count as additions (limit).
- `S2C.NukeClock` each second, at show end, on entry and when the count rises (`countedRose`); Flashback restores the
  last copy on seek (`ClientNuclear.ANCHORS`); none = 20-minute show, no jumps.
- On M: `Active.airTicks`, `PallField.motion` (`AirWiringTest`); front, flash, Wilson, sounds, ruins keep real age; fire S.
- Shared states (`util/RecoveryClock`): real while a cause is in its show (conventional: `warhead/StrikeShow`), then the
  blend. Bodies (`radiation/BodyClock`): a step after `PRESENT_GAP` is an absence (no fatal-stage login); late mobs date
  exposure by the cause's S (`MobFallout` limit: frozen if already sick when unloaded); ids are per dimension
  (`CrossDimensionCauseTest`); `falloutHoldsThePlayersClock`. Ear kept on the server (`radiation/Ears`, `S2C.Ear`).
- `Detonation.dayTime` is unread, kept for formats. A save without anchors = 20-minute show. Backdated test bursts use
  `NuclearEvents.add(d, level)`. `Detonation.STREAM_CODEC` (3.1.0) is frozen: new fields go in `CODEC`
  (`optionalFieldOf`) and at each detonation packet's end (`NukeDetonation`, `NukeSync`).
- Client scenarios seed wind from detonation ID (`NuclearWarhead.SCENARIO`), not `level.random`.

## Pitfalls: sound, mobs
- Camera hears the burst; the player's body takes hearing/tilt. `FrontMeeting` meets the front twice: camera
  (`arrive`) and body (`hit`); a camera within one tick's front path meets with the body (else the ear hit muffles its
  own sounds). Meet only when crossed this tick (`passed`): teleporting behind the front must not replay. Through
  another entity `LocalPlayer` stays put. Body effects belong in `hit`.
- Villager panic sets `WALK_TARGET`, not `PANIC` (summons golems).
- Flee goal (priority −1) overrides sitting: owned mobs (tamed, leashed, named) stay. Enclosed mobs report `isDone()`
  forever: repath ≤ every `MIN_REPATH`, doubling (GameTest `nuke_panic`: 3–6 searches, 33 without). Sheltered waves
  do not scare.
- Flee position is `MobPanic.place`, not `DefaultRandomPos` (its picks read as enclosure). Airborne mobs wait for
  ground; flyers take a path-blocked solid cell; fallback `LandRandomPos`.

## ICBM arrival
- `IcbmArrival` uses the NUKE airframe's FlightScale speed (not physical). Ready ground geometry persists in
  `ScheduledStrike.arrival`. Window ≤ 30 s (`WINDOW`; real speed: ≤ `ONSET` 80 km), never in first-stage burn (`BOOST`
  61 s); shorter flights split climb/fall proportionally. Unready targets get no speculative head.
- `NukeApproach`: active paths + epoch, one-tick interpolation, no extrapolation; a stalled server pauses upstream.
  `NukeDetonation.strikeId` consumes its head; the wake survives warning removal.
- `ReentryGlow`: Allen–Eggers speed, drag power × luminous efficacy (−11…−14 mag from 5–10 km, `ReentryGlowTest`). Wake
  fades by real quench time ∝ 1/ρ until `FAINT` (fixed e-folds cut hard at night). Softness must stay positive (zero
  skips the depth sample: halo over Iris masonry).

## Shared nuclear flash light
- `FlashLight` (pulse source, opening transfer) and `NukeLight` (one exposure for all nuclear light): E0·r^(f·day),
  f ½ flash, 0.85 lasting (`NukeLight.adapt`). Blindness never dims it.
- `FlashLight.temperature` is escaping brightness temperature: never for energy or injury. DESIGN-nuke §6.
- A distant ball is seen by the visible share of its disc (`NukeLight.share`, `Sightline`), not one centre ray (tree
  crowns cut light 3.5× with 94–98 % open; `NukeLightShareTest`). Transient flash skips rebuilt detonations.
- Vanilla sky flash renewed each frame is a 20 Hz sawtooth: `SKY_FLASH_TICKS` 3 (`NukeFlashSkyTest`).

## Dust source material
- Cells: 64 blocks to optical depth 1 at 1 s, 256 to 0.05; a cell closes 200 ticks before the front.
- Class by plurality (ties water, sand, soil, hard); unread: 1/d² vote of 8 nearest (`MaterialMap.Nearest`).
- `NuclearEvents` keeps sources across detonation; a malformed entry is isolated; a worker failure uses the seed.
- 64 KB per packet: a 330,870-cell airburst needs 82,718 B; 12,500 bytes per part, 20 parts/s per viewer.
- `Active.sourceMaterial()`; an unwarned viewer uses `frozenFallback()` until its cell arrives.
