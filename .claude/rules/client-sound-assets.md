---
paths:
  - "mod/src/main/resources/assets/incoming/sounds/**"
  - "mod/src/main/resources/assets/incoming/sounds.json"
  - "mod/effects/src/*/resources/assets/zentix_effects/sounds/**"
  - "tools/build_sounds.py"
  - "tools/synth_mod_sounds.py"
  - "tools/freesound.py"
  - "mod/src/test/java/ua/zentix/incoming/client/sound/SoundAssetsTest.java"
---

# Sound files

The recordings and how `tools/build_sounds.py` builds them: Incoming's own, and an explosion's, which lie in the blast library
(`EXPLOSION`: `blast.near` of the script is `explosion.near` there). The engine side (laws, mix, channels, OpenAL):
`client-sound.md`.

## Loudness lives in the files
- The game plays no louder than the file (volume ≤ 1), ours over it by `Loudness.LIFT` at most (`Loud`). A file quieter than computed clips the law below the ceiling:
  with all files at reference, missile ignition within ~45 m and booster roar within ~20 m sounded identical
  (`SoundAssetsTest.motorFilesAtTheirLoudness`, `LoudnessTest`).
- Explosion perspectives use EBU R128 with peak headroom like vanilla TNT (≈ 10 dB peak to loudness, `dense`), never crushed by a
  soft limiter (5–8 dB headroom sounds like an old game). The low hit is in the near one and limited with it: as two sounds their peaks met, 3–5 dB of loudness lost.
  Limiting lifts the roll beside the hit: a recording of many charges sinks once more after it (`roll`). Explosions, the sonic booms and the blow of
  a nuclear flash are `"preload": true` (else first use decodes at start), impact from the first sample; what a nuke sounds with after its flash is long
  (30 MB decoded) and is decoded when a strike is announced (`NukeSounds.COMING`).
- Motor loops and starts: EBU R128 1.5 dB under their ceiling (`MOTOR_LUFS`, build events `MOTOR`; MLRS rail exit 2 dB lower,
  separation pop and catapult at reference: never louder than `REF` where a player can stand). Crushed loops play
  louder than explosions.
- Only the files named far and `missile_whistle` carry air of their own; the game puts the path's air on all others (all of it for a launch: `ClientSounds.launch`), and air in both is counted twice: SAM launches
  through 600-1000 m of it sounded dull beside the launcher (`SoundAssetsTest.launchesCarryNoAirOfTheirOwn`).
- Loops are steady stationary-engine recordings, not flybys (Doppler jumps back every loop) nor stitched short
  segments (they wobble). `engine()` checks steadiness (momentary loudness std ≤ 1 dB); without a steady recording use noise
  with the recordings' mean spectrum (`noise_loop`), a near exhaust's with its tearing (`tear`): plain noise hisses.
- Native speed: the build rejects `speed()` shifts beyond `SHIFT_MAX` (±25 %) without a `why` (Sachs for explosions, or
  "not physical"); nuclear sections (`NATIVE`: `sirens`, `nuke`, `after`) allow none, and their client pitches stay
  within ±25 % (`NukeTonesTest`): nuclear scale comes from the laws (`BlastPulse`, echo, wind, destruction, storm).
  Another pitch needs another recording: body and exhaust resonances move with pitch (a Shahed sped up to blade pitch
  sounded like flies). The Shahed loop is a powered paraglider (single cylinder firing at the MD-550 shaft frequency);
  `SoundAssetsTest` pins its strongest tone to the spec's shaft rate.
- Perspectives of one explosion share a seed (vanilla picks a weighted `nextInt` variant), so `explosion.near`/`mid`/`far`
  have equal variant counts (`SoundAssetsTest`).
- A recording of one charge sinks after its hit in every band. One of many charges (`MANY`: a 70 t mine blast, row after row) rises again
  2-4 s later, and a 250 kg charge plays it 1.7 times slower: a hum of seven seconds. `sink()` takes such a roll down to a line of 4 dB a second;
  `--resink` does it to the built files without Freesound. `SoundAssetsTest.aBlastSinksAfterItsHit` measures mid, far and low, from two seconds after the hit.
- Mono only (Minecraft cannot position stereo; `SoundAssetsTest`). Conventional echoes come from terrain through our own
  sources (`BlastEchoes`), not stereo recordings: one or the other, else echo doubles. libsndfile crashes on one large
  Vorbis write: `build_sounds.py` writes chunks.
- World sounds through `Sources` are normalized to `Loudness.ENGINE_LUFS` by their loudness in `Spectra`, never above
  the ceiling (`*_LUFS`, measured by `build_sounds.py --measure` on built files). File-volume-only changes:
  `--relevel` (no Freesound).

## Fire loops
- Four `blast_fire_1..4` (section `fire`, `fire()`): each quarter loop is its own non-overlapping segment of one long
  large-fire recording (craigsmith 483323) at native speed, avoiding metallic ringing, spectrum matched to the accepted
  roar 483304 by linear correction without a limiter (its darker own spectrum would make `Sources.poolFlame` 3.5–5 dB
  quieter at the same power). Without Freesound login: `--previews fire`. Remeasure spectrum and LUFS after changes.
- Loop powers add at the ear only if the loops are incoherent at every start offset: one recording in two loops started
  on one tick adds by amplitude (+2 dB between them), offsets of one recording are coherent when the start difference
  equals the offset, and noise under the recording's envelope softened the crackle. 483304 and 483313 repeat their low
  layer (11.03 s, 13.62 s). Spectrum sets the limit: two independent noises of this spectrum over 12 s reach |ρ| ≈ 0.02.
  `SoundAssetsTest.craterFireLoopsAreIncoherent` checks the real files (full rate, all circular offsets).
- File loudness for the law is the mean loop loudness (`LOOPS_BY_MEAN`), not the loudest 400 ms: the flame law is mean
  power and a crackling 400 ms exceeds its mean by 3–7 dB. Loops sit at the ceiling (`FIRE_LUFS`) like motors: quieter
  files clip the sum of many fires (peak-normalized they lost 5.1 dB on 300 fires;
  `CraterFireTest.summedFiresPlayAsComputedUpToTheCeiling`). Clicks exceed RMS by 20–22 dB where the ceiling file allows
  12.5: a limiter with 10 ms release cuts them.
- Rumble loops (`rumble()`): noise with the mean spectrum of `blast_far` tails, no attacks, an independent variant per
  quarter, at `Ear.RUMBLE_LUFS`; `--alone rumble` uses built files without recordings.

## Builds
- Committed files are not bit-reproducible: a rebuild of unchanged code leaves a residual of −12 to −22 dB re the
  committed file (inputs outside the tree: Freesound downloads, library versions). `EXTERNAL` media are pinned by
  SHA-256; Freesound files are not. A section build rewrites every file of the section: commit the files your change
  targets and `git checkout` the rest with their `Spectra` lines.
- Synthesis draws from its section's generator in call order (`syn.rng`): adding or removing a call changes every later
  take in that section; a new take must pass `SoundAssetsTest` (`bomb.drill` measured −14.3 LUFS circular in a fresh
  take against −13.5 ± 0.5).
- Without Freesound (cloud): `uv run tools/build_sounds.py --alone <sections>` builds only those sections, keeping other
  `sounds.json` events and credits; a section may use recordings already in SOUND-CREDITS.md (previews need no login).

## Measuring takes
- Minecraft → OpenAL Soft → the WAV plays a mono file into stereo ~4 dB below file loudness, for every sound:
  subtract it when comparing probe recordings with the model. Measure a motor in its tone band (shaft 125 Hz × pitch):
  a scene's alert siren (436/877/1314 Hz) can sit over it.
- Compare a raid's window with an isolated hit only at equal hearing: hits within 2 real minutes are one deafness dose
  (`HearingModel.Ear`; 8 Shaheds 1–2 s apart at 30–50 m shift 50 dB, `RaidHearingTest`). Whole-window loudness is no mix
  measure: compare at equal hearing (`nuke_tinnitus = false` for both, or an isolated hit after the same dose).
