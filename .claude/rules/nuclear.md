---
paths:
  - "mod/src/main/java/ua/zentix/incoming/nuclear/*.java"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/{flash,model,radiation}/**"
  - "docs/DESIGN-nuke.md"
  - "mod/src/test/java/ua/zentix/incoming/nuclear/*.java"
  - "mod/src/test/java/ua/zentix/incoming/nuclear/{flash,model}/**"
---

# Nuclear strike: server and models (`nuclear/`)

Client render, pall, mushroom, fire, client clock: `nuclear-client.md`. Ruins and `nuclear/world/`: `nuclear-world.md`.
Ground fallout and fields: `fallout.md`. Design and deviations: `docs/DESIGN-nuke.md`.

## Model and detonation
- Model in m/s/kt; `Detonation.blocks/metres` convert by `effects_scale`. The in-game front is `FrontProfile`
  (`Detonation.arrivalTicks/frontRadius`): model speed out to two sphere radii, blending to the sound-speed share
  `nuclear.wave_speed` (per detonation, `Detonation.wave`; 1.0 = real, ruins in seconds); beyond 0.3 psi (dust-wall
  edge) only sound. Dust wall, haze, sound, damage, knockback and ruins (chunk centre) take arrival only from here.
- `nuclear/model/` is pure, unit-tested physics; laws and sources sit in each class's javadoc. `HobBlast`: ground
  pressure by burst height (Brode to 2 psi, DNA standard beyond); arrival and positive phase from Brode's PT subroutine,
  below 1 psi Kinney–Graham. Damage to mobs and players: `BlastInjury`.
- `Detonation` holds every server/client input of one burst. Point pressures: an elevated point is ground with burst
  height minus its height; above the burst, a surface burst (upper bound (est.), DESIGN-nuke §1.1). Hits down to 0.3 psi
  (`HIT_KPA`); the front window goes by slant range `blastReach`, not ground `radiusMax`.
- `Detonation.STREAM_CODEC` is frozen (3.1.0): new fields go in `CODEC` (`optionalFieldOf`) and at the end of each
  detonation packet (`NukeDetonation`, `NukeSync`). `Detonation.dayTime` is unread, kept for formats.
- Settings at burst ride the packet (absent = yes): `Detonation.fires` (`nuclear.fires`, `fires_per_detonation` > 0) off
  = no fire zone, haze, storm or roar. `Detonation.blockFire` (`doFireTick` at burst, saved `block_fire`; the rule switched off later puts live fires out and the smoke near the player ends) is the one
  source for server and client: off, the counter ignites nothing (`ScarQueue.budget`);
  `NukeAfter.realFire` still draws the model storm. Plans carry what catches, writes decide; LOD copies show no fire. GameTests
  `nuke_flash_firetick_off`/`_on`, `DetonationBlockFireTest`, `NukeAfterBlockFireTest`.
- Black rain is the smoke parcels' rain-out (`BlackRainModel`, onset on clock M; `BlackRainDepositSeamTest`; falls only
  under the drawn haze, `blackRainFallsOnlyUnderTheHaze`); needs fires and `Detonation.rain` (old saves read on,
  gated by the live rule).
- Client scenarios seed wind from the detonation ID (devtest `NuclearSeedMixin`), not `level.random`. Backdated test
  bursts use `NuclearEvents.add(d, level)`.
- Pace game-tick timers on a fixed game-time grid (`BurnsEffect`: every 20th tick), never on the timer's own remainder.

## Mushroom, fireball and dust laws (shared with the client render)
- Rise `CloudModel`: one law for sphere and cloud, top S + (E − S)(1 − e^(−t/τ)), fitted to Wasp 1 kt, Grable 15 kt and
  Glasstone–Dolan table 2.12 for 1 Mt (Nevada heights AGL); ring top and centre never descend (`MushroomModelTest`).
- The fireball is the cloud's shape from frame one: cap = sphere (`FireballModel.radius`, `centreHeight`), the ring grows
  by `rollUp`; the drawn ball fades as it rolls up and cools (`NukeBall.bright`), the engine's cloud is there under it. Temperature: Stefan–Boltzmann from luminosity until the second
  maximum, then cooling (`FireballModel.temperature`). Surface clumps appear at breakaway (`breakawaySeconds`, Brode
  1963), absent before the luminosity minimum (smooth shock, G&D 2.117–2.119).
- Lifetime `MushroomModel.lifeSeconds` (also `BlastWall`): (R²/(g·ε))^⅓ (Richardson–Obukhov, ε (est.)),
  grows with yield; a fixed count of stabilization times makes 1 kt outlast 15 kt.
- A water burst throws a column as high and wide as `WaterModel` says (`columnHeight`, `columnRadius`, `wetBurst`).
- Dust and the wall head are one layer (`DustModel`, DESIGN-nuke §6), not fitted curves: wave lofting during the local
  positive phase (`HobBlast` pressure, phase, along-ground share; Gaj and Small 1991 rough-plate u*) plus collapse
  debris (0.6–6 psi).
- Wave-phase top is Kuhl's dusty layer h = 0.1·R^(1/6)·(U_s·τ)^(5/6), U_s·τ = the front path along its normal over dust
  age (`waveTop`), never arrival speed × phase (that gives an 18 km top). Airburst: ∫cos α along the ground trace
  (`normalPath`, cos α = √`alongGround`); regular reflection's trace outruns the front, so use the slant-range
  increment, stem path in the Mach region. Then heated ground lifts it (`RISE_S`, `TOP_MAX`), bins settle, fines dilute
  over `FINE_S`.
- `DustModelTest` (15 kt/592 m) holds the observed tops and darkness times (Rosenblatt; Fujii in Hersey); `(est.)` in `DustModel` is the Hiroshima fit (debris load with `FINE_S`,
  `STEM_*`, `RISE_S`, `TOP_MAX`, `TOP_C`, heating share, lapse rate, entrainment, `lifted` as dynamic-pressure impulse).
- Stem dust is only the wave's dust, drawn in by the rising cloud; airburst stems may never reach the cap (NRC 1985 p. 22).
- Haze is fire smoke parcels (`SmokeParcels`, laws in javadoc), for the camera and the engine (`NuclearHaze`).
- `FlashLight.temperature` is the escaping brightness temperature: never use it for energy or injury (DESIGN-nuke §6).
- `FlashPyrolysis` bounds pyrolysis volatiles by bed load and moisture and by the shade of the smoke itself (`veiled`: a veil, no opaque
  billow). A probe answers for its whole cell: large cells turn one tree's crown into a cloud.
- `ReentryGlow`: Allen–Eggers speed, drag power × luminous efficacy (`ReentryGlowTest`); the wake fades by real quench
  time ∝ 1/ρ until `FAINT` (fixed e-folds cut hard at night).

## Radiation and flash marks
- `radiation/`: dose attachment; `RadiationTicker` (1/s: fallout × shielding + contamination); `Shielding` (path mass on
  rays to burst or sky, or to sky-exposed surfaces for fallout); `WornShielding` (data map, else Mekanism; sum ≤ 1; new
  exposure only); `FlashBurns` by armor slot; `FlashEyes` (attachment `RETINA`, `S2C.RetinaScars` sends full state).
  Burns cap health while healing.
- Bodies of mobs and players (`radiation/BodyClock`, attachment `BODY_CLOCK`, not copied on death) pace sickness
  (`RadiationDose.exposedAt` in body ticks) and burns (`BurnsEffect.pace`). Players step 1/s, mobs by their effects; a
  step after `PRESENT_GAP` is an absence (nothing elapses, no fatal-stage login); a body without a clock starts at
  `WorldClock.now`. Causes: `RadiationTicker.addDose(…, d, ago)` (late mobs date exposure by the cause's S; `MobFallout`
  by `secondsAt` at the crossing: limit, a mob first dosed while unloaded returns sick, one already sick is frozen),
  fallout and rain on a player (`BodyClockGameTests.falloutHoldsThePlayersClock`), `FlashBurns`. Cause ids are per
  dimension (`CrossDimensionCauseTest`).
- The ear is the client's (`client-hearing.md`), kept on the server (`radiation/Ears`, opaque tag ≤ `C2S.Ear.EAR_BYTES`,
  `S2C.Ear` on login).
- `flash/` (DESIGN-nuke §3.7): `FlashChar` (tags `nuke_chars`/`nuke_soots`, tier by light × angle, one-int mark with a
  6-bit block hash; all 32 bits used), `FlashMarks` (chunk attachment; `MAX_CHARS`/`MAX_SHADOWS`/`MAX_LAYERS`, lowest
  IDs evicted; the packet decoder checks the same limit: one layer more disconnects a client), `FlashShadows` (snapshot
  on the burst tick, 16×16 2-bit masks), `FlashSync` (to viewers and on chunk send).
- The server removes marks on `NeighborNotifyEvent` only where the block no longer holds them (`FlashChar.holds`; the
  event also fires for unchanged neighbours), one packet at tick end (`FlashSync.onLevelTick`, `FLASH_PENDING`); else a
  same-type replacement restores the mark. `setBlock` without flag 1 is pruned at save/send (`FlashMarks.pruned`).

## Mob panic
- `MobPanic`: flee goal per `PathfinderMob`, triggered by flash (`NuclearWarhead.expose`) and wave (`BlastBody.hit`).
  Sheltered waves do not scare.
- Mobs whose brain walks (piglins, goats) get a `WALK_TARGET`, not `PANIC`; the goal clears the memory only while it is its own. Villagers and all
  who walk by goals are led along a way of ours (`Ways`).
- `Ways` is vanilla's search without steps a body cannot make: vanilla counts free cells, two for a villager of 1.95, so a jump from a dirt path under a ceiling
  two blocks over the counter, a carpet under one and a step aslant past an open door pass for ways. Who makes no headway for a second all the same
  (`Headway`) tries another way or shelter, then cowers in the open till the wave (`FrightGoal.cower`, `Pose.SITTING`); animals stand (GameTest `nuke_fright_corner`).
  A second alone and on land: a jam in a doorway and a swim are not counted against who comes free of them, and a cell others push for too is given up only the second time
  (`nuke_fright_wedged`, `nuke_fright_bobbing`).
- Before fleeing (`nuclear/fright/`): `Frights` takes the pulse's answer who sees the ball (those near a player at once, `first`), `Fright` is the
  pure timing server and client share, `FrightGoal` (−2) stands, runs to a room (`Shelters`: vanilla `HIDE` draws random beds and asks the
  storage every tick) and hides. The brain is in `ModActivities.TAKE_COVER`, renewed every tick: it falls back to the schedule by itself.
  One villager rings the bell till the wave (`Tocsin`: who would be there first; vanilla's own ringing; who hears it and saw no ball is
  `called` to the nearest room; `quiet` keeps vanilla's answer, a random bed, from them). `AcquirePoi` leaves its target in the villager's navigation
  and a door that opens recomputes the way to it: whoever steers a villager checks `Path.getTarget` (`astray`). Sitting low is `Pose.CROUCHING` (synced, not saved). Client: `FrightPose`, `FrightVoices`. A room is what one walks to from a bed or a
  workplace without a door, under a roof. Batches `nuke_fright.*`; scene: sandbox `fright`.
- The flee goal (priority −1) overrides sitting, so owned mobs (tamed, leashed, named) are left alone. Enclosed mobs
  report `isDone()` forever: repath at most every `MIN_REPATH`, doubling (GameTest `nuke_panic`).
- Flee position is `MobPanic.place`, not `DefaultRandomPos` (its picks read as enclosure). Airborne mobs wait for
  ground; flyers without their own check (parrot, allay) take a path-blocked solid cell; fallback `LandRandomPos`.

## Clocks (`docs/design/time.md`)
- Two ages (`util/StrikeClock`, time.md §8.3): M (real + counted jumps) for the air; S (M through the show, then
  `StrikeClock.blend`, dS/dt = 1 + (k − 1)·smoothstep(r/60 s), never above k, never catching up) for what stays. Server
  `NuclearEvents.motion`/`seconds`, past values `secondsAt` from `util/StrikeHistory`; client
  `Active.motionTicksAt`/`clockTicksAt`. The show ends at `NukeClock.SHOW_S` or the first counted jump
  (`NuclearEvents.endShows`); blend end is an anchor (`rampRate`): a later k never moves the past.
- World clocks (`base/api/WorldClock` javadoc): `now` (every jump: doses, grid), `rateClock`, `pace` (k ≥ 1), per dimension
  `counted` (nobody awake; held during a front, `NuclearStrikes.frontCrossing`, then counted only if still nobody awake,
  else unseen, `AirAwakeJumpProbeGameTests`; strikes born then take it, dropped if seen, `heldSeen`) and `unseen`. Awake
  is noted at `ServerTickEvent.Pre` (vanilla wakes sleepers in the skip). Fixed-time dimensions count no jumps. `/time
  set` vs `add` comes from `CommandEvent`'s last child context (`/execute … run` too); datapack forward sets count as
  additions (limit).
- `S2C.NukeClock` (clocks, the receiver dimension's jumps, every anchor) goes each second, at show end, on entry and
  when the count rises (`countedRose`, before detonations on join). None received = 20-minute show, no jumps
  (`Clocks.NONE`). Anchors (`NuclearEvents.Anchor`: world clock at burst and show end, plus `StrikeClock` anchors) and
  history persist; a save without them = 20-minute show.
- On M: `Active.airTicks`, `PallField.motion` (`AirWiringTest`); front, flash, condensation rings, sounds and ruins keep real
  age; fire runs on S.
- Shared states (time.md rule 8, `util/RecoveryClock`): real while a cause is in its show (youngest acting detonation;
  conventional `warhead/StrikeShow`), then the blend; every jump counts; event time (real + counted) for exposure.
- **Server timing limit:** ruins and damage can lag the drawn wave by the client clock's lead (`AgeClockLeadProbeTest`).

## ICBM arrival
- `IcbmArrival` uses the NUKE airframe's FlightScale speed (not physical); ready ground geometry persists in
  `ScheduledStrike.arrival`. The visible window (`WINDOW`, `ONSET`) never falls in first-stage burn (`BOOST`); shorter
  flights split climb and fall proportionally (`IcbmArrival.boost`); no flight setting. Unready targets get no
  speculative head.
- The site (`NuclearStrikes.GROUND`, 9×9 chunks held from launch) stays held after the burst until the detonation's
  ruins there are written (`ScarQueue.ruinsPendingAround`), at most `GIVE_UP_TICKS`: front LOD copies skip its loaded
  chunks, and a chunk released at the burst could unload first and get ruins and its LOD after the wave (GameTests
  `dh_front`, `nuke_ground_ruins`).
