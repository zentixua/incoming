---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/**"
  - "mod/src/test/java/ua/zentix/incoming/client/nuclear/**"
---

# Nuclear strike: client (`client/nuclear/`, mushroom render)

Models, clocks M/S, packets and flash marks on the server: `nuclear.md`. Pall volume pass: `client-pall.md`; dust pass:
`dust-wave.md`; shader import rules: `client-blast-fx.md`.

## Mushroom and fireball (design and the full list: `docs/design/nuke-mushroom.md`)
- The mushroom is a volume in the pall pass (`fx_pall`); table `MushroomField`, shader `include/mushroom.glsl` + `mush*`
  in `fx_pall.glsl`. Every shader law has a Java copy checked by `MushroomGlslTest` and `NukeExposureTest`
  (`shaderBlocksAreWhatTheJavaCopyModels`, `silentShaderEditsFailTheCheck`): edit shader and copy together.
- Fireball light stays in frame measure (real brightness, L·R²/d², beam through dust e^(−τ)); capping it to on-screen
  sphere brightness kills night haze glow and day orange ground light. `mushBallCap` is only for the Wilson shell and
  glare/veil. Matter cannot exceed screen white: overbrightness becomes pixel coverage; transmittance stays real.
- Film curve (`NukeExposure`, presentation) only while the sphere is a sphere; hand over to `pallShown` by
  `filmShare(roll, lit)`. Blend finished images, never emission.
- Never sample the frame for the distant cap (it carries the sun and nearby blocks into it); airlight is vanilla's sky
  without sun, moon and stars. Alpha is matter transmittance only.
- Slots (`MUSHROOMS`) rank by the screen union of the parts' silhouettes (`MushroomField.screen`, `MushroomSlotsTest`),
  never summed part areas, square boxes or a whole-shape box by angle.
- The stem has no floor (world depth ends rays); never truncate the foot inflow band by density (a flat "cartridge case"
  ledge appears); stem and inflow are one dust lit through `fx_pall_foot` (separate lighting makes a bluish bell).
- Rays stop past 12 dust optical depths along the ray, never closer than half a billow tile; mushrooms ignore the
  cutoff.
- Churn (texel 12 w) is a function of detonation age, never accumulated. Far clip is `renderDistance × 4`. Volume noise
  is prepared at world entry (`IncomingClient.login`): `/incoming nuke now` gives no warning.

## Pall and dust layer
- `PallField` (field), `NukePall` (camera), `NukeAsh`; `PallPass` renders. A haze point reads the newest smoke parcel
  over it, travel from the zone's downwind edge (`DownwindFireZoneSmokeTest`); faded only below `GONE`
  (`theBandHasNoCut`). Row a = parcels; fire light = row b × zone fire share (a third read breaks the AMD budget).
  Terrain map band `MAP_DOWNWIND`; slot box `NukePall.AIR_DEPTH`. No time-of-day logic. A client detonation lives while
  its pall shows.
- Pall laws are copied in `shaders/include/pall.glsl` (`PallGlslTest`); `pallBallShare`/`pallBurn` copy
  `CloudPuffs.ball`/`burn`. Edit both sides.
- Dust age below the positive phase is head, older is pall; handoff over half a phase (`BlastWall.handoff`,
  `PallField.pallShare`), depths sum to the layer (`PallFieldTest.headAndPallAreOneLayer`).
- Colour is the soil's: `PallGround` a = sand (`FarTerrain.sand`), `PallField.sandShare` mixes `DUST`/`SAND` by mass.
  Soot = fire zone × `FireStorm.growth` (`PallField.smoke`) in head and pall (a constant makes a black disk).
- One blanket from above: patches mix over one eddy turnover (`PallField.mixed`) to `MIXED`; top × (1 ± `BUMPS`), bumps
  never holes; trough light = layer-top light (`PallFieldTest.oldPallIsOneBlanket`).
- Wind carries matter from the moment it is lofted (`PallField.share`, `drift`), not whole-pall travel since burst (that
  puts the edge 100–200 blocks ahead of the server front). `PallField.extent` grows with drift; the terrain map stays at
  `sourceExtent` (else camera cells coarsen to 500 m).
- No dust over water: spray layer `PallField.spray` to `WaterModel.sprayHeight`; water bursts add base surge
  (`PallField.surge`). These feed the camera (`sigma`, `mist`, sound, ash) and the dust pass; the pall volume draws only
  fire-zone haze (`PallPass.ROWS`).
- Matter follows its source (position − drift; `PallField.Water`): dust over water stays dust, spray ashore stays spray;
  haze, glow, ash and paper use source water on the plume axis. No haze over open sea (`PallGround.hasLand`); over land
  shaders skip the water map. Unknown water takes the nearest known (`PallGround.nearest`), never an average. The pall
  slot is only for haze, Wilson shell, mushroom or storm (`NukePall.visible`).

## Dust wall head and Wilson cloud
- `BlastWall` holds camera laws (eye dust, sound, `sigma`/`tau`); the dust pass draws ground dust, the pall only the
  Wilson shell. The front is invisible; ground wind (`groundWind`: Rankine–Hugoniot × √along-ground share) lofts soil or
  spray. Fire light from below = `PallField.fireLight`.
- Head = youngest pall dust, a wedge from the front to local phase end (`tail` solves arrival + phase = t), ring on the
  actual epicentre (drift 0 at front). No ground dust inside the fireball (`underBall`, `FireballModel.groundRadius`);
  wedge, handoff (`HANDOFF_TO`) and spray stop at its edge. A wedge back younger than its phase (`backAge`) uses that
  age's top. Airburst spheres never touch the ground in game; low airbursts above 15 kt would.
- Across the wedge (`BlastWallTest.headTopIsTheBoundaryLayer`): `lifted` by impulse, top u^(5/6), density their ratio
  (`shape`); intermediate density linear (est.). Thinner than `GONE`: no head.
- Wilson cloud: Gaussian shell when the negative phase condenses (`BlastWall.condenses`, `Air.surfaceHumidity`), not
  biome downfall; ray traversal is an event like tornado (`pallWilson`), the camera pall uses the mean head.
- Wind behind the front (`BlastWall.carriedShare`, `BlastPulse.friedlander`) is the Friedlander integral past the
  positive phase: negative-phase wind reverses (G&D §3.05), total impulse zero. Shock shimmer thickness:
  `ShockOptics.DECAY_SHARE` (presentation).

## Fire
- `FireStorm` (model, seeded by the detonation) and `FireStorms` (frame) derive ignition, blowout (`Blowout.keep`),
  growth and decay from detonation age (seek, late entry match), no per-cell packet.
- Only known fuel burns (`FireStorm.survey`, nearest first): cured soil, dry fuel, buildings; not turf, trees, rock,
  water, ice or snow; counted alike before and after the wave (`lateClientSeesTheSameFuel`) except loose rubble
  (`Kindling.rubble`); map-tile land and post-wave rubble take the read fuelled share (`landFuel`); seen cells stay
  seen; a cell freezes once all 3 × 3 points are read (`surveyWhileChunksLoadEndsAsTheFullView`). Known approximations:
  coarse-dirt roof rubble reads soil, natural gravel after its wave reads land; unknown cells use `NukeWater.under`.
- `FlashAftermath`: pyrolysis smoke gated at front arrival in 3D by shown age (`FlashAftermathClockTest`), EMP at lamps
  in darkened districts (`Blackouts.nukeRadius` from the packet), pre-wave wisps; live only.
- The client does not know server fire settings: far fire is the `FireField` model. Known limit: no ruins in the model
  (far city fire past its last ring is missing; local chunks correct it near the player). Local chunks use real fire
  (`fx/FireWatch`); trust follows real vs model (`NukeAfter.trust`, window from last ignition; too few local chunks =
  unchanged; `FireStorm.trust` checks local fire only while young). The server spends the fire counter in player chunks
  first, so the model excludes local fires. Secondaries are scheduled from the seed at wave arrival; after seek a new
  `Active` skips past ones.
- `FireWatch` samples every 8th block (the global palette's `maybeHas` always says yes; full counts cost ms a tick); its
  static level reference resets when nothing burns and on world change.

## Ground surveys
- `PallGround` and `FireStorm` read the client's ground once, then only where `far/GroundChanges` logs a change or first
  knowledge (chunk arrival, `ClientBlockChangeMixin`, a LOD source's changed chunk or first data —
  `TerrainSource.known`, Voxy has no change events — a map tile's new terrain), after a remap, or in a `RETRY_TICKS`
  trickle while unknown. All reads share `TICK_BUDGET` (`SurveyQueue.share`); exempt first passes or full rereads cost
  ~3 ms a tick with 11 detonations (`SurveyCostProbeTest`). A new terrain source must report changes and first data.

## Debris, water, flash marks
- Debris is cosmetic: `S2C.NukeDebris` to chunk viewers on the ruin tick; `WaveEvents` admits each sample and dispatches
  it in the drawn front's wind window. Pieces ride `BlastGust`. Masonry dust streaks (`BlastDust`) merge into the layer
  as it outgrows them (`apart`), never expand (flat veil). The game wave is slower than real wind: cap wind at in-game
  front speed (`BlastGustTest.piecesStayBehindTheFront`). Wind clock by detonation ID (`ClientNuclear.ticksOf`,
  `BlastGust.TickClock`): entry and seek replace records while pieces fly.
- Surface pieces only from turf, litter, leaves (`NukeDust.litter`); wood has no dust (masonry only); natural ground and
  rock use pall dust. `NukeDust` draws only litter and pieces (particle billows would duplicate the volume dust); no
  screen veil. Replay seeks spawn no debris (`Replay.event`).
- `MOTION_BLOCKING` top is a ceiling in the Nether; the End's void has no terrain.
- Water: the skirt over water whitens; the head over water is lower spray. Spray starts `WaterModel.SPRAY_LAG` behind
  the front: on the front it hides the dark ring, the main water cue. Water under the epicentre is re-evaluated for a
  while from `Active.age` (`NukeWater.settles`; packet arrival, else late joiners freeze before the chunk), then fixed;
  `BurstWater` survives seek. Surface block is `NukeWater.surfaceBlock` (`ceil − 1`), not `floor − 1` (shallow water
  reads as land: no column or surge). Land `groundY` is the first air above ground; sight, binoculars, missile and B-2
  (fluid ray) use the surface itself. `Level.getSeaLevel` is deprecated: use `WaterDecal.SEA_LEVEL`.
- Flash traces render in `AddSectionGeometryEvent`: snapshot everything read in the event (`FlashMarksMesh.Section`;
  builders run off-thread). `QuadLighter.process` multiplies vertex colour: darken via copied quad colours. Scorch at
  model vertices with `LEQUAL`, no offset (flicker, seams); silhouette strips 1/256 block ahead (strips at model
  vertices z-fight). Edge marks rebuild neighbour sections (`FlashMarksClient.dirty`). The mesh checks the block hash
  while the removal packet is pending.

## Client clock
- `ClientNuclear.AgeClock` steers toward confirmed server age (birth packet 0, each `NukeTick`) plus own elapsed time,
  limits in `AgeClock`; show end releases to uncapped own time. Once shown it is monotone (a late first estimate may be
  replaced before the first draw); an estimate above its first anchor runs at half speed until the target reaches it.
  Tick callers use `ticks(0)`.
- Contract: two viewers agree within 10 ticks after 10 s of normal service; a cold join after 60 s at 10 TPS reaches
  that within 60 s and stays (the reachable gap at +10 s is ≥ 31.733 ticks; calculation in PR 742).
- Ruin packets take server age from the preceding anchor; detonation, epoch, server tick and batch ordinal identify a
  delivery. Stale samples or ones the drawn front reaches later than `DEBRIS_LATE` give no debris or clatter;
  reconstructed shows are silent. Seek and entry rebuild pending and consumed state. Flashback restores the last
  `S2C.NukeClock` on seek (`ClientNuclear.ANCHORS` outlives `rewound`); replay: `replay.md`.
- A packet may arrive before the client clock reaches its `gameTime`: time never goes below 0.
- Tests `PresentationClockTest`, `ClientNuclearTest`, `AgeClockLeadProbeTest`; `-Dincoming.nukeDiag=true` logs
  `nukeFrame`, `nukeAnchor`, `nukeEvent`.

## Sound and arrival
- The camera hears the burst, the body takes hearing and tilt: `FrontMeeting` meets the front twice: camera (`arrive`)
  and body (`hit`); a camera within one tick's front path meets with the body (else the ear hit muffles its own sounds).
  Meet only when crossed this tick (`passed`): teleporting behind the front must not replay. Through another entity
  `LocalPlayer` stays put. Body effects belong in `hit`.
- `S2C.NukeApproach`: active paths + epoch, one-tick interpolation, no extrapolation; a stalled server pauses upstream.
  `NukeDetonation.strikeId` consumes its head; the wake (≤ `WAKE`) survives warning removal. Legacy packets keep
  location matching. Clear, dimension change and replay reset arrival state.
- Reentry glow head via `FarSprites.light`, world light via `HeatPass.Frame.light`. Softness must stay positive (zero
  skips the depth sample: a halo over Iris masonry).

## Shared flash light
- `NukeLight` is one exposure for all nuclear light (`NukeLight.adapt`; `daylight()`, `frameExposure()`, `flashVeil`).
  Not covered: quad daylight, vanilla hand; no ball shadows (screen-space ones move with view). Blindness never dims it.
  Sealed eye/world pixels get no new flash; block light is never an opening. Retina glare: `NukeFlash`.
- A distant ball is seen by the visible share of its disc (`NukeLight.share`, `Sightline`), not one centre ray (tree
  crowns would cut light 3.5× with most of the sky open; `NukeLightShareTest`). Glare and dazzle stay yes/no at half.
  Paused time cannot advance adaptation; reset/seek rebuilds exposure; transient flash skips rebuilt detonations.
- Vanilla sky flash (`setSkyFlashTime`; full-day light map too: only under ≥ 0.98 white fill) mixes by min(1, timer −
  partial tick): renewed to one tick each frame it is a 20 Hz sawtooth. `SKY_FLASH_TICKS`: fog colour reads the sky
  before the `ComputeFogColor` renewal (`NukeFlashSkyTest`).

## Dust source material
- `Active.sourceMaterial()`: class, commit status, origin wetness; an unwarned viewer uses the packet's frozen seed
  (`frozenFallback()`) until its cell arrives; a source without a revision freezes the first local answer per cell.
