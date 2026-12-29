---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/sound/**"
  - "mod/src/test/java/ua/zentix/incoming/client/sound/**"
  - "mod/effects/src/scene/java/ua/zentix/scene/sound/**"
  - "mod/effects/src/base/java/ua/zentix/base/api/sound/**"
---

# Sound engine

Sound laws and OpenAL. Explosions, the mix, its voices and channels: `client-sound-blast.md`. In the libraries: the way to the ear (`base/api/sound`: `Propagation`, `Outdoor`, `Air`, `Spectrum`; `BlastPulse`, the wave at the ear; `Exposure`, its dose) and what one client has once
(`scene/sound`: `Ear`, the only holder of `Mix`, `BlastVoices`, `Rumble`; `Loudness`, `Envelopes`, `SoundFilters`, terrain echo `BlastEchoes`, own sources `OwnSources`…), and how an explosion sounds (`blast/client`: `BlastSound`, `BlastMix`), the same for a strike and for TNT. Here: engines and other
sources (`sound/`, `client/sound/`). Every blast of any part or mod enters through `Ear` (parts: `Scene.sound`), or its share of the ceiling is wrong; `ClientSounds.init` says which channels it holds outside the mix, which recordings it mixes (one the mix does not know counts as full for 30 s), its rumble (Sound Physics' rates go by sound id) and its law of hearing
(times the scene's own, from `Scene.ear`). Files and `build_sounds.py`: `client-sound-assets.md`.

## Laws
- Motor volume follows source and path, no hand curves: part sound power (`sound/Noise`: propeller from
  RPM ∝ entity speed, turbofan by Lighthill, solid rocket as a share of jet power, flow by Curle dipole), recording
  octaves (`sound/Spectra`, written by `build_sounds.py`) and path (`Propagation`: ISO 9613-1/-2 per octave,
  daytime shadow, octave background; audible while any octave exceeds it). Convective amplification
  (`Noise.convective`, × C⁻², 0 square to the path where flyovers are certified) in both `Hearing` (server) and
  `Emission` (client), not for the ICBM.
- The scale stands on what the game itself plays, measured at its output (`Loudness.GAME_*`; vanilla TNT's files stand at −10 LUFS, a zombie at 3 m plays −23): before
  that was measured a near blast played 3 dB under vanilla TNT and a Shahed at 50 m under a cow. A new sound is compared with those numbers first.
- `Loudness.Law.FLIGHT` (engines, airflow): the background as below, `NEAR_LEVEL` 88 dBA at `NEAR_LUFS`, the rest of the way to `CEILING_LEVEL` in the last 1.5 dB
  (`LoudnessTest.nearEnginesStandOverTheGame`). Rocket motors and launches, SAM: `Law.ROCKET`, one slope
  (all of them lie above that knee: a booster 400 m off played as loud as one beside you). The other laws are for the world's sounds and the nuke.
- `Loudness.Law.QUARTER`: a quarter of the decibels (`SLOPE`) between the quiet-night background `BACKGROUND_LUFS`
  (between the day and night ambience measured in game) and `CEILING_LEVEL` 137 dBA at `CEILING_LUFS` (fires, sirens,
  the grid, landings); `ENGINE_LUFS` at `Loudness.REF` (~115 dBA). The nuke
  keeps `Loudness.Law.HALF` (half the decibels, ceiling at reference; chosen in `EngineSound.law`, `Sources.Source.law`;
  `LoudnessTest.nuclearLawKeepsItsNumbers`).
- Engine layers sum their real ear power and map once (`ClientSounds.mix`, `PowerMix`); recording share is power;
  masking and the projectile camera are post-mapping factors. Minecraft volume is `Loudness.motor`/`volume`;
  `VoiceBudget` picks layers by volume relative to reference (`AUDIBLE` is a −65 LUFS channel floor, not audibility).
  Launches at 25–45 m play quieter than a Shahed-136 blast at 50 m. Sirens fade over a second once
  coasted (`SirenSound.COASTED`).
- Distant sounds are near ones through `FAR_M` of air (`EngineSound.FAR_AIR`); the distant high cut applies only beyond.
  The server picks recipients by the same calculation (`Hearing.audible`): never raise volume "to make it audible", it
  desyncs server and client. Weapon sound numbers go in `WeaponSpec.*_NOISE` with sources, not in the layer.
- Shahed: a certified 44 kW two-stroke motor glider overflight (`WeaponSpec.REF_DBA`) plus a propeller aircraft's
  measured silencer difference (`OPEN_EXHAUST`); audible 4–9 km on a quiet night (`HearingTest`; official 7–8 km). A jet
  is throttled to the speed actually flown (`Noise.Jet.full`): never louder than a real one; missile level from a
  certified small-turbofan approach (`JET_REF_DBA`), airflow by Fink's clean wing (`Noise.Body` with span). Client RPM
  follows the asked RPM through rotor lag (`Noise.Engine.lag`, `EngineSound.spooled`); server hearing uses the asked
  RPM. Derive source power from a measurement only by inverting the mod's own path law (`Noise.fromMeasured`): a
  spreading formula plus a ground term made the Shahed 4.9 dB quiet (`shahedSourceReproducesItsReferenceMeasurement`).
- Emission time uses all roots of the delay equation (`Acoustics.emissions`: steps of |f| / (c + v_max) back from now
  cannot skip one); layers follow the latest; no root means not yet arrived, silent (track's first point too).
  Supersonic projectiles are silent outside the Mach cone; cone arrival brings an N-wave (`Booms`, Carlson,
  `sound/SonicBoom`, `Outdoor.pressureVolume`); the early root is not played. Doppler unlimited, pitch within 0.5…2.
  Path history `Hearing.MAX_DELAY`; nothing carried beyond `Hearing.RANGE`.
- Path air uses world surface humidity (`base/api/Air.surfaceHumidity`) via `Propagation.Weather.humidity` and
  `SoundFilters.air` (5 kHz). `base/api/sound/Air` (20 °C, 70 %) are the recordings' conditions, used for air already in a
  distant recording (`Emission.heardAt`, `Weather.recorded`) and for explosion perspective changes (`BlastMix.AIR_4K`).
  The weather is the same on server and client. `PropagationTest.airFollowsWorldHumidity`.
- World sounds other than motors and blasts (sirens, substation, districts, ruin collapse, ICBM launch, fire roar, crater
  falls) use `Sources`: spec source power (sourced or `(est.)`), ISO 9613 path, `Loudness`, arrival at sound speed. No
  manual ranges (`ClientSounds.at` with volume > 1). Vanilla `LINEAR` attenuation fixes the distance at `play()` from
  the volume (max(volume, 1) × 16): a sound ramping up from 0 uses `Attenuation.NONE` and its own law.
- Landing debris/boosters (`S2C.Clatter`; in older recordings also glass and collapse falls, `S2C.Collapse.fall`) go
  through the nuclear `Clatter` (`StrikeClatter`, conventional ceiling); cavity subsidence (`fall` 0) keeps the quake.
- `Clatter` and `FireRoar` use Minecraft-free source laws: power is a share of dislodged energy (`Clatter.watts`:
  m(v²/2 + g·h) × `IMPACT_EFFICIENCY` over √(2h/g)) or flame heat (`FLAME_EFFICIENCY`), path `Propagation`, nuclear
  ceiling. Sources sum arrived power into quarters around the ear (`Clatter`: first at once, then after
  `HOLD` ticks, including the last bin after the queue empties; short events spread over the window); `FireRoar` adds
  log distance rings (within 0.5 dB of the exact sum, `FireRoarTest`) and follows the modelled storm (`FireStorm.map`,
  the pall's flame) and real local fire, not the server's fire count.

## Crater fire
- `CraterFire`: a continuous fire recording at native speed; level from `Sources.poolFlame` (`POOL_FLAME_EFFICIENCY`,
  gas-flare (est.) proxy, source in its comment; the city storm keeps `FLAME_EFFICIENCY`) and ISO 9613; duration and
  decay from `FuelPool.share` at emission; starts from `S2C.FuelFire` (old recordings) at its cell centroid (aged from impact), not the
  explosion packet (no server: impact point, `BlastEffects.legacyPool`).
- No loop per fire (a 300-Shahed raid saturated the pool): all fires sum by power into 4 quarter loops (`Quarters`,
  `BlastSounds.fireLoops`; cos²/sin², highs power-averaged), each its own file (`client-sound-assets.md`). Real ear
  powers sum and map once (`PowerMix`; mapped one by one, 37 fires reached the ceiling instead of ~1 500); masking and
  barrier are post-mapping factors weighted by power; the ceiling holds for all quarters together (`Quarters.volume`), else a fire between two loops is 3 dB over.
- Audibility is at the ear in the shared calibrated measure (`CraterFire.ear` → `Loudness.fade` > 0: at least one octave above background), not file volume
  (`audibilityIsAtTheEarNotInTheFile`). A tracked fire fades at the modelled masking edge (`CraterFireTest`); one first
  reported beyond `FarBlasts.near` does not start; inaudible fires stay out of the sum. Loops play while the sum holds
  an audible fire (`Quarters.plays`).
- Obstruction rays (`FireRays`: at most 16 a tick, untraced first, one per sector, then oldest; a ray stops at the last
  loaded chunk, `SoundFilters.reach`). A ray per fire per tick cost ~1.4 M block reads a tick at 300 fires. The budget
  refines obstruction, not audibility: an untraced fire joins at once with its sector's known openness
  (`FireRays.known`). Order: `CraterFire.hear`, rays, mix (`FireRays.tick`); refresh every `FireRays.lag` ticks, volume
  approaching by 0.05 a tick (`FireRaysTest`). The fire core has no Minecraft (`SoundFilters.Path`).
- No 260-tick repeat: fading files and weapon-dependent speed leave gaps or overlaps.

## OpenAL and filters
- `SoundFilters` (air, obstruction, deafness) attach in `PlaySoundSourceEvent` (sound thread) and last to sound end;
  motors update each tick via `SoundEngine.instanceToChannel`, other loops (water, Nether, beacon, minecart) via
  `SoundFilters.loops` last on client tick while `SoundFilters.Hearing` (deafness, pall) differs from 1 (with Sound Physics every tick, else on a 0.005
  change) and once on return (`restoreLoops`): hearing returns over hours, so a loop started before the wave would
  stay clear. Reapply after engine restart. AT: the base library's
  `accesstransformer.cfg`.
- Pall muffle (`NukePall.muffle`: dust at ear and along the distance) combines with deafness while the pall is not OFF and
  `sound_muffling` is on.
- Sound Physics Remastered: our sounds play 3 blocks from the ear (or at the delayed position) with our own path model,
  so SPR's model would make distant hits near. Our direct filter (`Muffled`) replaces SPR's (`SoundFilters.direct`,
  `SoundFiltersTest`); `AL_AIR_ABSORPTION_FACTOR`, which SPR sets on every sound, resets to 0 (`ownPath`), else highs are
  cut twice; `update_moving_sounds` reapplies SPR every few ticks, and `SoundFilters.loops` in `ClientTickEvent.Post`
  restores ours (`SoundFilters.OWN`). Its reflections over our echo are off by its own rate 0, which `SoundPhysicsRates`
  puts into its table for every sound of our namespaces (a list kept in a pack fell behind by 25 of 75). Other sounds stay SPR's: our deafness/pall multiplies its filter
  (`SoundFilters.Spr`: a source has one direct filter and the pall muffles for minutes), read from `SoundPhysics.directFilter0` by reflection at `PlaySoundSourceEvent` (same task as
  `play()`); other loops keep its start filter (`SPR_AT_START`).
- Projectile openness (`Occlusion`, `SoundFilters.open` through `level.clip`, which Sable overrides, so no own traversal):
  at most `Occlusion.RAYS` rays a tick for all (`Occlusion.Budget`, in turn; openness eases to the last ray)
  (`OcclusionTest`). `ThroughLeaves` checks air and empty shape before the leaves tag.
- Louder than the file: a `Loud` sound (`SoundEngineMixin`, `AL_MAX_GAIN`) plays up to `Loudness.LIFT`, and near its file's loudness it is wide (`AL_SOURCE_RADIUS`): OpenAL
  gives a point source at the side whole to one ear, so its peak has no room, while the same sound in both ears has 3 dB. Without either a blast at the side stood at −1 dBTP already.
- A layer or loop lives while it has a channel in `instanceToChannel` (`ClientSounds.playing`, `AmbientLoop.playing`),
  never `isActive`/`isStopped`: zero category volume, F3+T, device changes and exhaustion drop channels without `stop`
  while `isActive` still says playing (also `SirenSound`); master 0 only blocks new sounds. Do not start while category
  volume is 0 (`canStartSilent` holds a silent channel). Owner-driven loops (`AmbientLoop`: fire roar, wind into fire)
  fade and remove themselves once the owner stops driving them (a replaced detonation after a seek).
- Own sources (`OwnSources`, echoes and the nuclear far shock) bypass the engine: SPR would add reflections to
  reflections. One OpenAL context per process: call from the client thread (frame, tick). At most 12 (OpenAL Soft 256,
  the engine takes up to 255). Engine restart (`SoundEngineLoadEvent`, device change, F3+T) destroys our objects: forget
  them without AL calls (`OwnSources.engineLoaded`). Gain over 1 via `AL_MAX_GAIN` (track at peak 0.98); master is
  listener gain; their category is "Master". `alGetError` is shared with the sound thread: check success through objects (`alIsSource`,
  `alIsBuffer`, sizes, types read back) and consume our own error (`OwnSources.spent`), else `Channel.create` loses a
  source. Own sources keep our obstruction with SPR (`SoundFilters.openToward`: three rays over 12 blocks when the voice
  starts, which may be ~24 s later, after the player entered a house; direct and reverb send), else indoor echo was louder than the hit.
- Echo time starts at the direct hit's real onset (`OwnSources.Anchor` from `PlaySoundSourceEvent`), not a tick (a
  decoding recording and a headless client put echo 0.27 s early). Create the anchor before `play`: a held buffer starts
  before `play` returns. Refused sounds (`isActive` false) use tick time. Wall-clock playing time converts at the client
  tick's length (`ClientTicks.nanos`: `/tick rate`, Flashback speed), never fixed 50 ms.

## Nuclear strike
- Nuclear volume follows peak pressure at the ear (`Outdoor.pressureVolume`, as conventional; edge by `Sightline`, shadow `Outdoor.shadowFrom`). Hills and
  shadow cut the front's highs (`Outdoor.pressureHighs`), ground and air do not: with `BlastSound.highs` the blow lost its edge over flat grass. A house round the
  ear (`WaveVoice`): `openToward` (12 blocks); farther terrain `Sightline`.
- The front is one blow: `FrontLaw` mixes near, far and dull recordings by pressure, volumes adding (they are one blow, sample by sample), all begun in the
  tick of arrival; the files' tails stand `LIFT_DB` high and the client takes that off by the positive phase. No swell, no steady tone, no second knock: a swelling
  wave with engine harmonics in it was heard as a drone flying by. Check by the judge of `docs/sound-trial/judge` (branch `claude/project-thread-wsajlf`).
- Voices are `WaveVoice` (place, volume, walls and ear led every tick). Nothing of the wave stands at one point beside the listener: OpenAL leaves the other ear
  30–60 dB lower, which is no wave of this size. Two halves of one sound are two takes (`Quarters.seed`). Waves within seconds share one ceiling (`WaveCrowd`).
  The thunder comes back only for a wave under 0.8 psi (`FrontLaw.back`): a nearer one has its own roll.
- The wave in the air comes to a place by `WaveInside`: front, its wind, thunder, echoes, the fire's wind. Walls (`openToward`) take 4 dB at most, so alone they leave a mine as loud as the open.
- The ground (`TremorSounds`, law `TremorLaw`) reads `GroundTremble.now` alone, never a distance. In the open quiet, then the hit: the rumble's body sinks 22 dB before the front (step into it
  38 dB or more at 100 kt 5.5 km, 21 at 15 kt 1.5 km); a swell into the front spoils it. No flutter of 3-9 Hz (heard as a heartbeat). Files: `tools/nuke_ground.py`, section `ground`.
- Deafness, its clock and ringing: `client-hearing.md`.
