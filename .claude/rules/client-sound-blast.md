---
paths:
  - "mod/effects/src/blast/java/ua/zentix/blast/client/Blast*.java"
  - "mod/effects/src/scene/java/ua/zentix/scene/sound/**"
  - "mod/src/main/java/ua/zentix/incoming/client/sound/BlastSounds.java"
  - "mod/src/test/java/ua/zentix/incoming/client/sound/**"
---

# Sound of explosions: mix, voices, rumble, echo

Laws of other sounds, OpenAL and filters: `client-sound.md`; the recordings: `client-sound-assets.md`.

- One sound of a charge, whoever brings it: `BlastMix.Charge` (kilograms, what works in the air, how sharp the first jump is: under water it is a dull roll) goes to
  `BlastSound`. Ordinary explosions call it from `BlastClient` (`BlastSound.Coming`), strikes from `BlastEffects` and `FarBlasts` through `BlastSounds.charge`; only a bomb's
  own events (entry, vent, collapse) have recordings of Incoming. Deafness and the ducking of motors are Incoming's: it gives the scene its hearing (`Ear.loud`, `SoundFilters.Hearing`).
- Walls the wave breaks muffle nothing (`BlastSound.past`), though the world still shows them as it comes by: else a house loses 15 dB of its crack.
- One front at every range: near (`BlastEffects.Timeline`), far (`FarBlasts`) and echo (`BlastSound.echoes`) wait for
  `FarBlasts.arrivalTicks` (`ChemicalFront`) from the explosion point, not d/343 from 1.5 m up (the 640 m edge lagged
  18–130 ms). A roll evicted past `FarBlasts.CAP` waits in `FarBlasts.SOUNDS`. Bomb events use one voice per range:
  within 640 m the near model (`Timeline` waits `SOUND_WAIT` regardless of visual life, so ground entry and collapse
  are not cut and a listener leaving the edge still hears one voice); beyond, the event cloud's roll
  (`FarBlasts.Event.voice`: entry/collapse as an underground thud from a share of impact energy, `BlastEffects.thud`;
  gas vent by its charge). `BombSoundWaitTest`.
- Mix (`Mix`): game volume is half the decibels of total ear level; the ceiling applies to the sum. Mix weight grows
  above 1 psi up to eardrum-rupture onset, 5 psi (`BlastMix.loudness`, `TOP_PA`; layer and bomb-sound volumes may exceed 1 before the factor): capped at 1 psi a Grad hit at 13 m
  sounded like one at 50 m (`MixTest.nearerArrivalStandsOutOfABarrage`); uncapped, a point-blank B-2 pushes all else
  ~40 dB down. Blasts keep this half-pressure-decibel law (`BlastMix`, `Outdoor`): at 1 psi 3 dB over vanilla TNT at
  5 m at the speakers. Perspectives of one recording add by amplitude; separate recordings (`Mix.Kind.APART`/`OWN`) by power.
- The mix as a whole (voices, rumble, own echoes and blows) plays `Loudness.LIFT` over its ceiling `BLAST_LUFS`; numbers inside it are before the lift. Ordinary sounds of the game
  and other mods dip by `Ducking.WORLD` under a loud blast (`Ear.under`; not music, records, voices, nor ours), engines by `Ducking.ENGINES`.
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
  reload), an upper estimate. The nuke has no mix. `MixTest.gradSalvoStaysUnderTheCeiling`: the ceiling is of power, two hits
  in phase pass it by up to 2 dB; a salvo's peak may pass full scale by about 1 dB, OpenAL Soft's limiter (on by itself with integer output) takes it.
- Channels (`BlastVoices`, like motor `VoiceBudget`): without a ceiling the engine silently refuses (`SoundEngine.play`
  logs "Failed to create new sound handle" only in dev), losing near sounds in a raid. OpenAL Soft: 255 mono, 247 static
  (`Library.init`); our `OwnSources.MAX` use the same 256, leaving 236 (`BlastVoices.reach`, `Ear.deviceSources`
  on engine load: the engine-constructor event has no context). `BlastVoices.cap` = 236 minus motors, rumble, fire, nuke, world (est.), yield reserve. Crater ejecta
  falls are one-shot blasts in this budget (`BlastSounds.bomb`), not world sounds.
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
  `stressSceneOf300KeepsTheNearVoice`. The sandbox's log line `SANDBOX sound` describes the voices.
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
