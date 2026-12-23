---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/sound/**"
  - "mod/src/test/java/ua/zentix/incoming/client/sound/**"
  - "mod/effects/src/scene/java/ua/zentix/scene/sound/**"
  - "mod/effects/src/base/java/ua/zentix/base/api/sound/**"
---

# Sound engine

Sound laws, mix, channels and OpenAL. In the libraries: the way to the ear (`base/api/sound`: `Propagation`, `Air`, `Spectrum`) and what one client has once
(`scene/sound`: `Ear`, the only holder of `Mix`, `BlastVoices`, `Rumble`; `Loudness`, `Envelopes`, `SoundFilters`…). Here: engines and other
sources (`sound/`, `client/sound/`). Every blast of any part or mod enters through `Ear` (parts: `Scene.sound`), or its share of the ceiling is wrong; `ClientSounds.init` says which channels it holds outside the mix, which recordings it mixes (one the mix does not know counts as full for 30 s), its rumble (Sound Physics' rates go by sound id) and its law of hearing
(times the scene's own, from `Scene.ear`). Files and `build_sounds.py`: `client-sound-assets.md`.

## Laws
- Motor volume follows source and path, no hand curves: part sound power (`sound/Noise`: propeller from
  RPM ∝ entity speed, turbofan by Lighthill, solid rocket as a share of jet power, flow by Curle dipole), recording
  octaves (`sound/Spectra`, written by `build_sounds.py`) and path (`Propagation`: ISO 9613-1/-2 per octave,
  daytime shadow, octave background; audible while any octave exceeds it). Convective amplification
  (`Noise.convective`, × C⁻², 0 square to the path where flyovers are certified) in both `Hearing` (server) and
  `Emission` (client), not for the ICBM.
- `Loudness.Law.QUARTER`: a quarter of the decibels (`SLOPE`) between the quiet-night background `BACKGROUND_LUFS`
  (between the day and night ambience measured in game) and `CEILING_LEVEL` 137 dBA at `CEILING_LUFS` (near explosion
  from 1 psi); `ENGINE_LUFS` at `Loudness.REF` (~115 dBA). A steeper law left a Shahed-136 or cruise missile at 80 m at
  the ambience, under a creeper's fuse at 3 m (`LoudnessTest.passingEnginesPlayOverTheAmbience`). The nuke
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
- Conventional glass (`Shatter`), collapse falls (`S2C.Collapse.fall`) and landing debris/boosters (`S2C.Clatter`) go
  through the nuclear `Clatter` (`StrikeClatter`, conventional ceiling); cavity subsidence (`fall` 0) keeps the quake.
- `Clatter` and `FireRoar` use Minecraft-free source laws: power is a share of dislodged energy (`Clatter.watts`:
  m(v²/2 + g·h) × `IMPACT_EFFICIENCY` over √(2h/g)) or flame heat (`FLAME_EFFICIENCY`), path `Propagation`, nuclear
  ceiling. Sources sum arrived power into quarters around the ear (`Clatter`: first at once, then after
  `HOLD` ticks, including the last bin after the queue empties; short events spread over the window); `FireRoar` adds
  log distance rings (within 0.5 dB of the exact sum, `FireRoarTest`) and follows the modelled storm (`FireStorm.map`,
  the pall's flame) and real local fire, not the server's fire count.

## Explosions
- One front at every range: near (`BlastEffects.Timeline`), far (`FarBlasts`) and echo (`BlastSounds.echoes`) wait for
  `FarBlasts.arrivalTicks` (`ChemicalFront`) from the explosion point, not d/343 from 1.5 m up (the 640 m edge lagged
  18–130 ms). A roll evicted past `FarBlasts.CAP` waits in `FarBlasts.SOUNDS`. Bomb events use one voice per range:
  within 640 m the near model (`Timeline` waits `SOUND_WAIT` regardless of visual life, so ground entry and collapse
  are not cut and a listener leaving the edge still hears one voice); beyond, the event cloud's roll
  (`FarBlasts.Event.voice`: entry/collapse as an underground thud from a share of impact energy, `BlastEffects.thud`;
  gas vent by its charge). `BombSoundWaitTest`.
- Mix (`Mix`): game volume is half the decibels of total ear level; the ceiling applies to the sum. Mix weight grows
  above 1 psi up to eardrum-rupture onset, 5 psi (`BlastMix.loudness`, `TOP_PA`; layer and bomb-sound volumes may exceed 1 before the factor): capped at 1 psi a Grad hit at 13 m
  sounded like one at 50 m (`MixTest.nearerArrivalStandsOutOfABarrage`); uncapped, a point-blank B-2 pushes all else
  ~40 dB down. Blasts keep this half-pressure-decibel law (`BlastMix`, `Outdoor`): at 1 psi as loud as vanilla TNT at
  10–30 m. Perspectives of one recording add by amplitude; separate recordings (`Mix.Kind.APART`/`OWN`) by power.
- One shared window gain L = min(1, 1/H), H = (Σ h_b²)^½, h_b a blast's peak held until its recordings fall under
  `Mix.FLOOR` (the strike law's background; not the loudest variant's length: `theChosenVariantEndsTheHold`); share
  Q_b = L·p_b²/(Σp²)^½, factor k_b² = L·p_b/(Σp²)^½ (`Mix.Blast.factor`). A hold to the recording's end keeps later
  blasts down behind a quiet tail (`aQuietTailHoldsNothing`); a fixed hold pumps a rumble back
  (`aLoneTailIsNeverLifted`); a per-blast gain cannot keep both lone decay and no-raise. Tests: `aBlastAloneFollowsItsDecay`,
  `aLaterBlastNeverRaisesAnEarlierOne`, `nearStaysOverAHundredFar`. L rises at `Mix.RELEASE` (= `Ducking.RELEASE`)
  from where it is (`staggeredEndsKeepTheReleaseGoing`); with nothing playing it returns at once. Presentation (HDR
  audio, Wwise, Frostbite), masking by loudness only.
- Perspectives and bomb sounds are ticking `MixedShot` (volume each tick, self-removing); ear hit and own
  echoes use `OwnSources.play(…, blast::factor)`. Echoes are delayed layers of their blast (`BlastEchoes.bus`); EFX reverb
  is outside the mix. The mix starts at actual sound start (`Mix.Blast.late`, `OwnSources.Anchor`). Current level follows
  the envelope (`Envelope.of`: loudest 400 ms window containing the tick; `Envelopes` max over variants, read on
  reload), an upper estimate. The nuke has no mix. `MixTest.gradSalvoStaysUnderTheCeiling`: peaks pass full scale only
  on the hit tick (near and chest hits start at the first sample); OpenAL Soft's limiter, enabled automatically on integer output,
  catches them.
- Channels (`BlastVoices`, like motor `VoiceBudget`): without a ceiling the engine silently refuses (`SoundEngine.play`
  logs "Failed to create new sound handle" only in dev), losing near sounds in a raid. OpenAL Soft: 255 mono, 247 static
  (`Library.init`); our `OwnSources.MAX` use the same 256, leaving 236 (`BlastVoices.reach`, `Ear.deviceSources`
  on engine load: the engine-constructor event has no context). `BlastVoices.cap` = 236 minus motors, rumble, fire, nuke, world (est.), yield reserve. Crater ejecta
  falls are one-shot blasts in this budget (`BlastSounds.oneShot`), not world sounds.
- A channel is held while `ChannelAccess.ChannelHandle.isStopped` is false (`Sound.held`): `stop()` sets a flag, the
  engine frees the channel next tick in a later sound-thread task, and `instanceToChannel` keeps entries up to 20 ticks:
  count free channels by `isStopped`, not map size. Eviction frees nothing at once.
- Admission (`admit`): enough engine channels free now; with yielding voices not yet returned, within `cap + HEADROOM`;
  yielding quieter voices restores both our ceiling and the world reserve `SPARE`; a newcomer quieter than all keeps
  `GROUP` free for the loudest. Otherwise it joins rumble at the same power. `BlastVoices.reserve` (once a tick): when
  free channels plus returning ones fall under `SPARE + GROUP`, the quietest yield early, only those a blast as loud as
  the loudest would evict (attacks, the first 400 ms, yield only to twice the loudness; ended recordings first), never
  the loudest (it yielded to its own reserve mid-attack). Channel virtualization, not masking. Tests:
  `BlastVoicesTest.reserveNeverYieldsTheLoudestNorAProtectedAttack`, `theReserveBelongsToTheLoudest`,
  `stressSceneOf300KeepsTheNearVoice`. `SCENARIO blast-sound` reports `voices`.
- Rumble (`Rumble`): voiceless blasts sum by power into 4 `blast.rumble` loops (cos²/sin² between neighbours); a member is
  k_b² × the blast's engine-voice energy (`Mix.Blast.voiced`, without own sources) by the playing variant's profile (`Envelope.energy`, last
  400 ms; the ceiling envelope rose before impact), × obstruction, minus f² × still-fading voices (`Member.power`);
  engine-refused sounds join in full at once. Voices and loops share the sound engine's tick (`SoundEngine.tickCount`):
  loops compute in `Ear.RumbleLoop`, before `ClientTickEvent.Post` (on client tick, a handover lagged a tick).
  A yielding voice stays full one tick (`Rumble.voice`); a new loop starts at power after fading (`Rumble.potential`)
  with its volume primed (`AmbientLoop.prime`); a voiceless member sets channel volume at once (`RumbleLoop.now`).
  `MixedShotTest.minecraftTickOrderKeepsTheHandoverPower`, `BlastVoicesTest.raidStaysUnderTheCeilingAndTheNearKeepsItsVoice`.
- Rumble never reenters the mix. Pitch is members' power-weighted mean; highs from actual contributions, not `potential`
  (no members yet: incoming members' timbre). Quarters play while they have audible members (`Rumble.plays`), no
  loop-file or per-loop threshold (a sound between two loops splits in half); a loop idle `Rumble.HOLD` is released.
- Quarter variants come from the sound seed (`Quarters.seed`; Minecraft picks a variant by the first weighted
  `nextInt`). Scatter seeds over `long`: `LegacyRandomSource`'s first values for small seeds are nearly equal; seeds
  0–4095 give neither 0 nor 1 from `nextInt(4)`, so a small-seed search silently returns the fallback and loops share a
  file.
- Terrain echo is never copies of one seed on a delay grid (10 ms = a 100 Hz comb): a face returns smooth noise
  over its arrival spread (`TerrainEcho.Reflection.spread`), sample-accurate delays, FFT convolution (`EchoMix`); comb
  measure `EchoMixTest.comb` (autocorrelation at 2–50 ms, threshold 0.1).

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
  restores ours (`SoundFilters.OWN`). Rate 0 for every `incoming:` sound in its `sound_rates.properties` (README; no `*`)
  removes its reflections over our echo. Other sounds stay SPR's: our deafness/pall multiplies its filter
  (`SoundFilters.Spr`: a source has one direct filter and the pall muffles for minutes), read from `SoundPhysics.directFilter0` by reflection at `PlaySoundSourceEvent` (same task as
  `play()`); other loops keep its start filter (`SPR_AT_START`).
- Projectile openness (`Occlusion`, `SoundFilters.open` through `level.clip`, which Sable overrides, so no own traversal):
  at most `Occlusion.RAYS` rays a tick for all (`Occlusion.Budget`, in turn; openness eases to the last ray)
  (`OcclusionTest`). `ThroughLeaves` checks air and empty shape before the leaves tag.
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
- Nuclear volume follows peak pressure at the ear (`Outdoor.pressureVolume`, as conventional; edge by `Sightline`,
  shadow `Outdoor.shadowFrom`). A distant front (< 1 psi) is a modelled track (`BlastPulse`: one shock, rise
  0.17 Pa·s / P, the listener's KG85 NE phase, 20 Hz cut) on an own source anchored before `play` of `nuke.boom_far`:
  a file has one rise for all ranges. Hills and shadow cut its highs (own filters are ear-local); air does
  not soften the shock (`farAir` only on the recording). Hit voice is `whole`: late starts play from the beginning (a
  mid-track start has no shock). No free own source: `nuke.crack_far`. Direct hit (`ClientSounds.loudShot`) uses
  `openToward` (12 blocks); farther terrain `Sightline`. Post-front wind is an `AmbientLoop` rising by 1 a tick, ∝ air
  speed through the Friedlander phase, removed by `NukeSounds.Schedule.stop`.
- Deafness, its clock and ringing: `client-hearing.md`.
