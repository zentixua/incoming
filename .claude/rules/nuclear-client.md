---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/**"
  - "mod/src/test/java/ua/zentix/incoming/client/nuclear/**"
---

# Nuclear strike: client (`client/nuclear/`, fireball, mushroom)

Models, clocks M/S, packets and flash marks on the server: `nuclear.md`. Everything that is smoke, dust, steam or haze is
drawn by the matter engine (`matter.md`); shader import rules: `client-glsl.md`. Design: `docs/design/nuke-mushroom.md`.

## Who draws what
- `MatterGame.nuclear` gives each detonation once to the engine: `matter/source/Mushroom` (the cloud and a water burst's
  column), `GroundWave.nuclear`, `NuclearHaze` (smoke of the fires, columns, whirls), `MatterGame.breach`; aged by
  `ClientNuclear.age`. A detonation still shown that the server's list no longer has (`/incoming clear`): `MatterGame.again` makes the air
  anew without it. Nothing else draws them; at OFF only the cloud is (`Matter.keep`, LOW detail). The engine turns itself off without OpenGL 4.3 or after a
  stalled frame (`OurSurroundings.off` tells the player): there is no other drawing to fall back to. The ball then gives way to nothing
  and goes out as it rolls up, with the light it casts (`NukeBall.left`).
- The cloud is given causes, never a shape: the lift that a cloud of the measured size needs, its soil, NO₂ and drops
  (`MushroomModel`, `CloudModel`). A wrong cap or stem is a wrong cause, or the engine's flow: look for it in the lab
  (`strikeLab` `LabMushroom`, `LabStorm`) at life size, prove the cure in the game.
- `fx/layer/NukePass` (before the engine and the layer's quads): `fx_nuke_ball` draws balls into a
  picture of their own, which the engine and the quads take too; `fx_nuke` puts it on the frame with the storm's
  surface flame, the balls' light on the world and the frame's exposure. `NukeBall` is their law, `nuke.glsl` its copy
  (`NukeGlslTest`, `NukeExposureTest`): edit both.

## Fireball light
- It stays in frame measure (real brightness, L·R²/d², beam through dust e^(−τ)); capping it to on-screen sphere
  brightness kills night haze glow and day orange ground light. `NukeExposure.capShown` is only for glare and veil; the mist round the ball is held under `NukeRings.shown`.
- Film curve (`NukeExposure`, presentation) for the ball's whole life, over its own exposure while it is hundreds of whites bright (`blinds`: blinding with a faint pattern; `NukeBall.FIRE`: no cooler than that in the picture before it rolls up; the mist before it does not grey it), no handover to the frame's own exposure. Blend finished images, never emission. After `NukeBall.stands` all fire is the engine's
  smoke shining by its own heat (`Mushroom.hot`): never draw fire over the smoke again, it reads as a sticker. The picture shows the ball hotter than its skin (`NukeBall.SKIN`), the light on the world does not.
  The ground hides the ball's lower half past the drawn land too (`ballSeen`, below the horizon only: a burst on a hill stands whole before the sky), or it shines below the foot of the dust.
- What stands where the cap is takes its place from `ClientNuclear.Active.cap`: a drift of its own set the fire beside its smoke.
- Light on the world: blending only attenuates, so while a ball shines the pass copies the frame and writes whole
  pixels. Block colour = pixel / Minecraft's light on that face (`faceLight`; without shadows the open sky's) / face shade (`PallFaceShade`, `NukeBall.relit`); scattered and
  ground-reflected parts are `nukeBallFace` (without them a turned-away face stayed at daylight beside a 250-noon side).
  Shines while ground light ≥ `NukeBall.BALL_SEEN`. Under a shader pack
  the block colour is approximate.
- Light on the world, bodies, the hand and into the eye is one function, `FlashLight.world` (held with the seen fire); `FlashLight.source` is
  the skin itself. The two differ only below 3000 K. By day the frame's exposure holds the lit side near white (`NukeLight.BLINDING`), else no shade shows.
- Shadows, the ceiling of a light and the hand: `nuclear-shadows.md`.
- Light is linear, the frame holds screen values: convert with a pure power γ 2.2 (`pallDisplay`, `pallLinear`), never the
  piecewise sRGB curve (the product of conversions must be the conversion of the product).
- Airlight before the ball is vanilla's sky without sun, moon and stars; never sample the frame for it (it carries the
  sun and nearby blocks). Far clip is `renderDistance × 4`.
- Sun by height above sea level (`WaterDecal.SEA_LEVEL` for every detonation), air path `Sight.sunThroughAir`; a cloud
  aloft keeps the sun after ground sunset (`SightTest.capAloftKeepsTheSunAfterGroundSunset`).

## What the camera meets: `PallField`
- `PallField` is not drawn. It holds the wave's laws (`DustModel`, `SmokeParcels`) for what the camera asks: `NukePall`
  (visibility, `muffle`), `NukeAsh`. A client detonation lives while its pall or its cloud is there
  (`PallField.visible`, `ClientNuclear.lifeTicks`).
- Dust age below the positive phase is head, older is pall; handoff over half a phase (`BlastWall.handoff`,
  `PallField.pallShare`), depths sum to the layer (`PallFieldTest.headAndPallAreOneLayer`).
- Wind carries matter from the moment it is lofted (`PallField.share`, `drift`), not whole-pall travel since burst (that
  puts the edge 100–200 blocks ahead of the server front). `PallField.extent` grows with drift; the terrain map stays at
  `sourceExtent` (else camera cells coarsen to 500 m).
- The camera's pall has no dust over water, the engine's wave is the shore's dust there, and spray after a burst over water (`GroundWave.AT_SEA`: a wave's kind of ground is all dust or all white, `Dust.white`): spray layer `PallField.spray` to `WaterModel.sprayHeight`; water bursts add base surge
  (`PallField.surge`) at the camera; the engine draws the spray and the column, not the surge.
- Matter follows its source (position − drift; `PallField.Water`): dust over water stays dust, spray ashore stays spray;
  haze, ash and paper use source water on the plume axis. Unknown water takes the nearest known (`PallGround.nearest`),
  never an average.

## Wave head at the camera and condensation rings
- `BlastWall` holds the head's laws for the camera (sound, `sigma`/`tau`).
  The front is invisible; ground wind (`groundWind`: Rankine–Hugoniot × √along-ground share) lofts soil or spray.
- Head = youngest pall dust, a wedge from the front to local phase end (`tail` solves arrival + phase = t), ring on the
  actual epicentre (drift 0 at front). No ground dust inside the fireball (`underBall`, `FireballModel.groundRadius`);
  wedge, handoff (`HANDOFF_TO`) and spray stop at its edge. A wedge back younger than its phase (`backAge`) uses that
  age's top. Airburst spheres never touch the ground in game; low airbursts above 15 kt would.
- Across the wedge (`BlastWallTest.headTopIsTheBoundaryLayer`): `lifted` by impulse, top u^(5/6), density their ratio
  (`shape`); intermediate density linear (est.). Thinner than `GONE`: no head.
- Mist behind the front (`CondensationRings`): rings in moist sheets of the air (`MoistLayers`), a dome between them. Set their causes (heights, thickness, humidity), never width,
  hollow or life. All comes from the detonation, nothing from the client's weather or clock (`everybodySeesTheSame`).
- `RingPass` runs after the engine, before the quads: each side of a sheet is laid at its own distance (`matterFrontSeen`). Before the open sky mist only adds light; light of all rings is summed linear and shown once, or a seam stands where two sides meet.
- Mist before a glowing ball takes only what it throws aside (`ringBefore`), or bars cross it. On a bright sky it stays under white (`ringHeld`).
- The fire's light on mist goes by `NukeBall.fire`, held under `NukeRings.shown`: a night's exposure clips it to cream beside a dark red cap.
- A ring is uneven by many patches round its circle: two or three broad ones are clouds beside the cap (`aRingToItsEnd`). Its outer rim is a clean circle, crisper than by the law of
  15 kt (`crisp`); at 3 Mt the law alone gives the rim of Dominic Yeso.
- No long frame at a ring's birth: workers make the law and the noise; the table has one size for good and holds all that changes, the program has no uniforms; a frame without balls or
  matter binds empty textures of the same kinds, or the driver makes the program anew at a burst (Mesa: .45 s).
- Quads and probes do not know the rings: smoke trails of the layer lie over them.
- Wind behind the front (`BlastPulse.friedlander`) is the Friedlander integral past the positive phase: negative-phase
  wind reverses (G&D §3.05), total impulse zero. Shock shimmer thickness: `ShockOptics.DECAY_SHARE` (presentation).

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
- `FireWatch` counts what the library of fires says burns (`Fires.seen`) near detonations, once a second; it resets on world change.

## Ground surveys
- `PallGround` and `FireStorm` read the client's ground once, then only where `far/GroundChanges` logs a change or first
  knowledge (chunk arrival, `ClientBlockChangeMixin`, a LOD source's changed chunk or first data —
  `TerrainSource.known`, Voxy has no change events — a map tile's new terrain), after a remap, or in a `RETRY_TICKS`
  trickle while unknown. One share a frame, not a tick, for a slow frame owes several (`ClientNuclear.surveys`; every tick of a
  replay's export): below 20 FPS their tick counts are frames. All reads share `TICK_BUDGET` (`SurveyQueue.share`); exempt first passes or full rereads cost
  ~3 ms a tick with 11 detonations (`SurveyCostProbeTest`). A new terrain source must report changes and first data.
- Nuclear work that can wait a tick (torn blocks taking off, ground surveys) takes what the tick leaves of `ClientNuclear.TICK_NANOS`; the
  pall's map over land is surveyed from the 3rd second and filled by a worker (readers keep the last whole map).

## Debris, water, flash marks
- Debris is cosmetic: `S2C.NukeDebris` to chunk viewers on the ruin tick; `WaveEvents` admits each sample and dispatches
  it in the drawn front's wind window. Pieces ride `BlastGust`. Masonry dust is matter of the engine (`Breach`). The
  game wave is slower than real wind: cap wind at in-game front speed (`BlastGustTest.piecesStayBehindTheFront`). Wind clock by detonation ID (`ClientNuclear.ticksOf`,
  `BlastGust.TickClock`): entry and seek replace records while pieces fly.
- Surface pieces only from turf, litter, leaves (`NukeDust.litter`); wood has no dust (masonry only); natural ground and
  rock dust is the wave's. `NukeDust` draws only litter and pieces (particle billows would duplicate the volume dust); no
  screen veil. Replay seeks spawn no debris (`Replay.event`).
- `MOTION_BLOCKING` top is a ceiling in the Nether; the End's void has no terrain.
- Water: the skirt over water whitens. The camera's spray starts `WaterModel.SPRAY_LAG` behind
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
  that within 60 s and stays (the reachable gap at +10 s is ≥ 31.733 ticks).
- Ruin packets take server age from the preceding anchor; detonation, epoch, server tick and batch ordinal identify a
  delivery. Stale samples or ones the drawn front reaches later than `DEBRIS_LATE` give no debris or clatter;
  reconstructed shows are silent. Seek and entry rebuild pending and consumed state. Flashback restores the last
  `S2C.NukeClock` on seek (`ClientNuclear.ANCHORS` outlives `rewound`); replay: `replay.md`.
- A packet may arrive before the client clock reaches its `gameTime`: time never goes below 0.
- Tests `PresentationClockTest`, `ClientNuclearTest`, `AgeClockLeadProbeTest`; `-Dincoming.nukeDiag=true` logs
  `nukeFrame`, `nukeAnchor`, `nukeEvent`.

## Sound and arrival
- The camera hears the burst, the body takes hearing, jolt and tilt: `FrontMeeting` meets the front twice: camera (`arrive`)
  and body (`hit`); a camera within one tick's front path meets with the body (else the ear hit muffles its own sounds).
  Only when crossed this tick (`passed`). Through another entity `LocalPlayer` stays
  put. Body effects belong in `hit`, on its one `ShockAtBody`: `WaveInside` cut it by skylight.
- `S2C.NukeApproach`: active paths + epoch, one-tick interpolation, no extrapolation; a stalled server pauses upstream.
  `NukeDetonation.strikeId` consumes its head; the wake (≤ `WAKE`) survives warning removal. Legacy packets keep
  location matching. Clear, dimension change and replay reset arrival state.
- Reentry glow head via `FarSprites.light`, world light via `HeatPass.Frame.light`. Softness must stay positive (zero
  skips the depth sample: a halo over Iris masonry).

## The flash's scene: one moment, one clock (`NukeMoment`, `moment/`)
- Every effect of a flash on the player (lids, arm, deafness, roar, haze) reads `NukeMoment`, never a time or a distance of its own. Mobs' answer (`nuclear.md`, "Mob panic") has a
  wave of its own at each mob: it reads what `NukeMoment` is made of, `Active.ticks` and `Detonation.arrivalTicks` (`FrightTest` holds the two together):
  - `weights()`: `Weights` now, 0..1 and without jumps: `eyesShut` (.7 a slit), `glare` (the eyes still overwhelmed: overexposed and golden), `armUp` (it hides the ball), `armHeld` (how far the arm may go), `letGo`, `gone` (s from the flash: it begins to come down, it is out of the picture), `cutOff`, `roar`, `hush`, `power` (how strongly the flash took the person: scales
    a one-shot); `reveal`: s from the flash to the first sight of the ball, hearing and the roar swell towards it from .9 s before, the arm and the lids free the view at it. No scene: `Weights.QUIET`.
  - `lead()`: `Moment` of the flash that leads (null: none), `all()` each: age, light at the eye, the ball's place in the world and on screen, `untilWave` (foretold), `met`.
- `SceneClock` is the law, pure: a new phase or number goes there and into `SceneClockTest`. A near wave drops hush, roar, deafness, arm, in that order; all is 0 at the wave,
  which `FrontMeeting` judges. A second flash is weaker for minutes; a salvo is one row.
- Taken once a frame from the light sampled for the camera (`NukeLight.camera`): no ray of its own; a tick reads the last frame's. Nothing is made while there is no nuke.
- The style's switches are plain settings: `IncomingConfig.CLIENT.flashDeafness.get()` and the like (`settings.md`). The task that brings an effect turns the last word of its
  `part(…, false)` in `IncomingConfig` to `true`: the screens show it from then on.
- Check a take by `fx 'moment cinema'`: the weights of every frame, `fx/out/moment.csv` (skill `sandbox`).

## Players shield their eyes (`EyeShield*`)
- Raising and holding are motion capture (`EyeShieldTakes`: recordings of real people baked by `tools/bake_flash_arm.py`, credit in `assets/incoming/motion/credits.txt`), played at
  their own speed. A new variant is another recording, never a number or a sine.
- The slow way down is ours, its rhythm measured on footage (`EyeShieldTakes.lower`, `SINKS`): the hand stays a visor, the ball is met under it at the first sight and never hidden
  again, then it sinks forward and down. No capture has it: people taken off a set drop the arm at once.
- When it goes up, lets go and is gone says the clock (`armHeld`, `letGo`, `gone`); `EyeShieldPlan` makes one movement of a salvo and serves the own hand and the bodies alike.
- `EyeShield` is who makes it, `EyeShields` the state per player, which arm and take, and what interrupts it; `EyeShieldHand` the own arm with the held item, turned after the ball's
  place on the screen; `EyeLids` the lids (over the hand) and the glare (under it, `AFTER_LEVEL`);
  `EyeShieldBody` and `EyeShieldPose` the body. Each client decides for every player it draws, no packet. It only looks: no input is held back.
- Under a shader pack `EyeShieldHand.draw` only remembers the arm; `late` draws it in `AFTER_LEVEL`, after the pack's picture and our glare, by the game's own light and shaders: the
  same arm under any pack. Inside the pack's hand pass it is lit by the pack's sun, black against the ball. The game's own hand stays the pack's.
- One take for every flash while you look at it: `fx 'moment take <n>'` (1, 7, 13, 19 the main arm; 0, 6 the other; -1 any).
- The body's numbers were found by search against the head's box, a change goes by `EyeShieldBodyTest`; the vanilla arm has no elbow, so it goes across the face from
  its shoulder, whose sleeve touches the torso all the time, and the head bows to it.
- One player model draws the body and the bare hand: the pose goes in only between `RenderPlayerEvent.Pre` and `Post`, and `Post` puts back what vanilla's `setupAnim` never resets.

## Shared flash light
- `NukeLight` is one exposure for all nuclear light (`NukeLight.adapt`; `daylight()`, `frameExposure()`, `flashVeil`).
  Not covered: quad daylight. Blindness never dims it.
  Sealed eye/world pixels get no new flash; block light is never an opening. Retina glare: `NukeFlash`.
- A distant ball is seen by the visible share of its disc (`NukeLight.share`, `Sightline`), not one centre ray (tree
  crowns would cut light 3.5× with most of the sky open; `NukeLightShareTest`). Glare and dazzle stay yes/no at half.
  Paused time cannot advance adaptation; reset/seek rebuilds exposure; transient flash skips rebuilt detonations.
- Vanilla sky flash (`setSkyFlashTime`; full-day light map too: only under ≥ 0.98 white fill) mixes by min(1, timer −
  partial tick): renewed to one tick each frame it is a 20 Hz sawtooth. `SKY_FLASH_TICKS`: fog colour reads the sky
  before the `ComputeFogColor` renewal (`NukeFlashSkyTest`).
