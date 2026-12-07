# Observations 6 and 7: sound indoors, hearing-damage ringing

Diagnosis only (read-only). Code at `main` 85f50b2 (3.15.0-rc.6, the build played). Times CET. Everything is in-game.

## Facts that hold for both points

- **Hearing damage was off all day.** `nuke_tinnitus = false` in the instance's `config/incoming-client.toml`, file last
  written **06.12 21:56** (identical in the 07.12 22:00 osdiag copy and in `raw/client/config`). The config screen
  rewrites the whole file, so the switch was off from at least 06.12 21:56. The 07.12 logs cannot show the moment.
  With it off, `Deafness.tick` resets the ear every tick and `BlastHit` never calls `hurtEars`. So no muffling and no
  ringing on 07.12, and deafness cannot explain a silent arrival.
- **Audio device was stable during the strikes.** 5 default-device switches (Bose QC ↔ Ryzen HD Audio) at 13:24,
  13:39, 13:41, 14:04 and 14:18:52. Each restarted the sound engine. None happened in 14:59–15:25, when all strikes
  happened, so they are excluded.
- **No sound errors in the client logs.** Every `Blast voices` line reads `device 255 mono + 1 stereo, 236 engine
  channels reachable, 96 for blast sounds`. There is no OpenAL error and no missing `incoming:` sound. Vanilla prints
  "Maximum sound pool size" only in a dev environment, so a missing line does not prove channels were free.
- **Sound Physics Remastered 1.5.2 is set up correctly.** All 60 `incoming:` events have rate 0 in
  `sound_rates.properties`, so it is excluded.
- **Dynamic FPS 3.11.4 runs with its defaults** (`dynamic_fps.json` = `{}`). An unfocused window gets master ×0.25 at
  1 fps, a hidden window master 0. During the best candidate (below) the client drew 40–90 fps, so the window was
  focused and this is excluded. The two steady 15 fps stretches (15:05:51–15:06:20, 15:14:20–15:16:00, p50 66 ms) are
  not a Dynamic FPS default state. Their cause is unknown, and they fall outside the candidate's loud phase.
- His volumes (`options.txt`): master, ambient and all other categories 1.0, music 0. Our blast one-shots play in
  `AMBIENT` and the ringing in `MASTER`.

## 6. "Inside my house a missile arrived and I did not hear it at all"

### When he was indoors near arrivals (measured)

Method:
- Strike positions and times come from the server `debug-4.log.gz`: `Strike summary at x y z`, and `Bunker buster
  entered the ground` for B-2 bombs.
- His position comes from osdiag `frames.csv`, 1 s resolution.
- "Roof above" comes from the chunk heightmaps (`MOTION_BLOCKING`) in his own Flashback replay
  `2026-12-07T15_25_44.zip` (`level_chunk_caches/0`, 5,330 chunk packets, covering 15:00:37–15:25:44). Where the
  surface is above his eye, something solid is overhead.

All of the day's conventional strikes fell in 14:59–15:25. The evening's 12 conventional impacts were all at least
678 m from him, and he was not indoors.

| Candidate | Time | Where he stood | Overhead | Arrivals near him |
|---|---|---|---|---|
| **A (best match)** | 15:04:40–15:05:50 | 3649 102 601 → 3638 103 604. He told the GM at 15:04:28: "under the airfield there is a military base, bomb it" | Roof at y 112–113, 10–11 blocks above him, over a ~30×40-block building (grid of heights 111–115 inside, 109–110 around it). He was inside | **47 blasts within 70 m in 50 s**: 20 in 8 s at 15:05:00–15:05:08 (Grad salvo, 13–50 m, on the roof level y 109–128); cruise missile and drone hits at 15:05:18 (13 m), 15:05:20 (24 m), 15:05:23 (14 m), 15:05:37–15:05:50 (16–55 m); B-2 bombs entering at 15:05:21–15:05:39, four of them ending "(void)" (inside his building) and going off 10–23 m from him |
| B | 15:08:12–15:08:16 | 3673 87 465 | Surface at y 108, 21 blocks of ground above him | 10 hits 34–77 m away, on the surface |
| C | 15:13:19, 15:15:56, 15:18:27 | 3716 87 381, 3657 89 314, 3603 90 295 | Surface at y 109, about 20 blocks above him (the GM's underground bunker test) | B-2 waves at 22–77 m |
| — | 15:22:09, 15:23:22–37 | 891 103 -40, 858 104 -161 | Open sky (surface at or below him) | B-2 bombs at his marked point at 70–115 m |

Candidate A fits his words: inside a roofed building, "a missile" (cruise missiles were among the 47 blasts), and one
or a few arrivals stood out to him.

### What the sound model does in that case (code)

1. **Roof.** For each blast `SoundFilters.open` casts one ray from the ear to 1.5 m above the blast. If blocked, the
   sound is −4 dB (`blockedGain` 0.63) with highs ×0.2 (−14 dB). This is the same for one plank or 20 blocks of
   earth. A blast on the roof 13 m away stays loud but dull. Not silence.
2. **Mix ceiling.** The mix maps the *sum* of blasts to the speakers, with the ceiling at 1 psi (`Mix`, `BlastMix`).
   Every one of the 20 Grad blasts at 13–50 m reaches the ceiling (a 6.4 kg Grad at 30 m = 1.01 psi; a 150 kg cruise
   missile at 13 m = 30 psi). So the total stays pinned at the ceiling from the first blast. Each later arrival gets
   only its power share: k² = 1/N for N overlapping equals, so −7 dB each with 5 overlapping. **A new arrival makes
   the scene no louder, and a blast at 13 m sounds as loud as one at 50 m.** This is the designed HDR-style mix. It is
   also a measured reason why "audibility/distance feel implausible" in a dense near barrage: distance stops changing
   loudness.
3. **Channels.** Blast one-shots are capped at 96 channels (`BlastVoices.CAP`).
   - A near blast holds up to 4 voices: near, mid, far and sub.
   - The files last 2.4–4.2 s (near), 9.4 s (mid, far) and 5.9 s (sub).
   - 20 blasts in 8 s therefore want about 60–80 channels at once, plus crater falls, world sounds and AmbientSounds.
   - A blast that does not fit is played in `Rumble`: four steady directional loops, with no attack of its own.
   - Such an arrival is heard as a swell in the roar, not as a bang. Possible here; not measurable from normal-play
     logs, which have no per-blast voice lines.
4. **Missile approach.** While loud blasts reach the ear, engines duck by up to 8 dB (`Ducking`). Engine occlusion
   gets 8 rays per tick shared by all projectiles in flight (`Occlusion`), and behind the roof the path is −4 dB with
   highs ×0.2. A cruise missile's turbine is easily lost indoors in this barrage.
5. **B-2 bombs that went off inside his building (a defect, measured).**
   - Example: the bomb that entered at 15:05:27.89 at 3650 113 600, path 13.2 m "(void)", went off at 3650 99 600.
     He was 10 m away, in the same building.
   - The client builds a `BUNKER` blast from depth below the heightmap top (`BlastSource.buried`, `BunkerCover`):
     roof 113 − 99 = 14 m. For 2,423 kg that is λ = 14/13.4 = 1.04, just past the breakout limit of 1.0, so it counts
     as contained.
   - The client then plays only `buried()`: a "bomb_cave" thud from the bore-gas share, 0.35 % of the charge
     (8.5 kg TNT). There is no blast wave, no jolt (`BlastHit` skips `underground()` sources) and no blast perspectives.
   - The server puts the whole charge into voids around it (`Warheads.BunkerBlast`: "in bunker/cave/cavity voids it
     damages bodies/walls").
   - So a 2.4 t charge going off in the player's own room sounds like a distant underground rumble. Its real pressure
     there would be about 2,750 kPa (400 psi); the 8.5 kg thud gives 44 kPa.
   - The same applies at 15:05:35 (21 m, depth about 15 m). The bombs at 15:05:31 and 15:05:39 (depth about 11 m,
     λ 0.82) break out and play as normal blasts.
   - This breaks the "one set of laws" rule: server and client disagree about the same charge.

### Could an arrival be silent?

The data does not show one. No log records per-blast sound in normal play, so a silent arrival can be neither proven
nor ruled out.

The most likely reasons it seemed unheard:
- **(2)**, measured: dozens of blasts all at the ceiling, so one more arrival adds nothing audible.
- **(5)**, measured as a defect: bombs inside his building heard as a faint far-away rumble with no jolt.
- **(3)**, a guess: an arrival pushed into the rumble loses its bang.

Excluded with numbers: hearing damage (off), device switch (none after 14:18:52), Dynamic FPS (window focused at
40–90 fps), Sound Physics (rate 0 for all events), occlusion alone (it can only lower by 4 dB).

**Run that settles it** (headless sandbox client, about 10 min). Use `tools/client_scenario.sh` with `fx` commands:
- `house 11 20` with the camera inside under the roof.
- `raid 20 40 0.4 rocket`, then `raid 8 30 2 missile`, recording `audio.wav` and the `SCENARIO blast-sound` line with
  `voices` for every blast.
- The same take outdoors.
- A B-2 bomb into a closed room under about 14 m of cover, with the camera in that room. No existing sandbox command
  builds this (`real … concrete` is a deck over water), so it needs a small sandbox addition or a GameTest-built room
  on the dev server.

Pass condition: every arrival within 50 m shows an onset at least 6 dB above the preceding 400 ms of the WAV, and gets
its own voice rather than rumble. Any arrival that fails reproduces observation 6.

### Defect or intended, and fix proposals

| Finding | Verdict | What the player hears after the fix | When |
|---|---|---|---|
| (5) Bunker buster going off in the room or cavity you are in sounds like a distant underground thud with no jolt | **Defect** (client and server laws disagree) | A bomb that bursts in the space you stand in hits like a blast in that space: the bang, the shove, and hearing damage if it is on. Through solid ground it stays a deep thud | Next update. It blocks 3.15.0 only if the run above shows it was his silent arrival |
| (2) In a dense near barrage every blast sits at the speaker ceiling, so later arrivals and distance do not stand out | Intended mix (HDR), presentation | Each new close hit still cuts through: a short attack accent for a fresh arrival over the running roar, and a far hit audibly smaller than a near one | Next update (`look` skill, WAV judged by ear) |
| (3) An arrival that gets no channel plays only in the rumble, without its bang | Intended virtualization; impact on audibility unmeasured | The nearest fresh arrival always gets its own bang | Decide after the run. Block 3.15.0 if the run shows a near arrival losing its voice |
| (1) A roof and 20 blocks of earth both give the same −4 dB | Minor, implausible the other way (underground too loud) | Underground, surface hits become a dull thump through the rock; under a thin roof little changes | Next update |

## 7. The ringing ("unbearable"; he turned hearing damage off)

### What the effect consists of (code and file, measured)

- **One switch for everything:** `nuke_tinnitus`, shown as "Hearing damage" (default on). It turns on both the
  muffling (OpenAL low-pass: gain and highs from `HearingModel.loudnessLoss`) and the ringing.
  - Camera shake (`camera_shake`) and the screen effect (`screen_effects`: blur, desaturation, darkening) are separate
    settings. So he keeps the shake and light loss he likes, but turning the ringing off also removed the muffling he
    likes.
  - There is no setting for the tone alone.
- **The tone:** `nuke_tinnitus.ogg`, built by `synth_mod_sounds.nuke_tinnitus`.
  - Measured: a pure sine at **4,870 Hz** with a second sine at 0.35 amplitude 3.1 Hz above it (beats), slight 0.1 Hz
    wobble.
  - A 10 s loop: −22.5 LUFS, peak −20.6 dBFS, 100 % of its energy above 2 kHz.
  - It plays inside the head (non-positional) in `MASTER`, exempt from muffling and the dust pall. So only the master
    slider lowers it.
- **Level:** `Deafness.ring`: volume = min(0.75, 0.75 × `HearingModel.ringing(shift)`), where ringing =
  10^((shift + 15 − 70)/20). That is 15 dB above the *shifted* threshold, measured against a game level of 70 dB. It
  reaches the 0.75 cap (as loud as the world) from a 55 dB shift.
- **Duration:** the tone follows the threshold shift and is audible while the volume is ≥ 0.01 (shift ≥ 17.5 dB).
  - The shift recovers in **real time while the strike's show lasts**: Shahed fuel 2.5 min, cruise missile fuel 16 min,
    cloud apex 1.7–5 min. After that it recovers by game hours (50 s each).
  - Recovery takes 16 game hours up to a 40 dB shift, doubling per extra 10 dB.

| Case (`HearingModel`, computed with the shipped code) | Shift | Ringing re game sound | Loop volume | How long the tone lasts |
|---|---|---|---|---|
| Shahed 50 kg at 30 m | 31.7 dB | −23 dB | 0.05 | about 3 min (show 2.5 min, barely recovering, then about 30 s) |
| Cruise missile 150 kg at 30 m | 48.6 dB | −6 dB | 0.36 | about 18 min (16 min show: still −21 dB at its end; then about 2 min) |
| Cruise missile at 13 m | 96.8 dB | cap | **0.75** | at the cap for the show plus about 2.6 game h, audible about 1.8 real hours |
| Grad 6.4 kg at 13 m | 38.6 dB | −16 dB | 0.11 | minutes |
| Candidate A barrage (20 mixed blasts at 13–50 m, one dose) | 99 dB | cap | **0.75** | as above, about 2 hours |

Also measured: with hearing damage on, a cruise missile at 13 m gives a cochlear loss of 70 dB (`loudnessLoss`, the
cap at a 70 dB shift). The world goes silent for game hours, and the guide calls this "muffled". The shift law is
anchored at 50 dB for 5 psi but extrapolates linearly without a cap: 97–99 dB for close hits, with recovery of 820–958
game hours.

### Real sources it is based on

The `HearingModel` Javadoc cites:
- TTS from audible A-weighted energy, with the onset at 85 dBA for 8 h (ISO 1999, NIOSH).
- Sonic-boom data (DTIC AD0680800).
- The 140 dB CHABA/NIOSH limit, explained as not applicable.
- Recovery linear in log time (Ward 1960).
- Eardrum rupture 1 % at 5 psi and 50 % at 15 psi (Glasstone & Dolan, table 12.38).
- Perforation loss (Mehta et al. 2006).
- The ringing at 15 dB sensation level above the shifted threshold ("transient tinnitus after intense low-frequency
  sound, 28 of 28 normal-hearing subjects"; the paper is not named in the code).
- The tone at 4.87 kHz, near the 4 kHz post-impulse notch.

The code marks it "Approximation: … without recruitment".

**The cause of the loudness is that approximation.** A tinnitus match of 15 dB SL is how loud the tone is *to the
damaged ear*. The same model maps world sound to the player's healthy ears through recruitment: loudness catches up
with normal by 100 dB, `loudnessLoss`. The ringing skips that mapping. Put through the model's own law, a tone at
shift + 15 dB sounds like 100 − (85 − s)·100/(100 − s) dB to a normal ear:

| Shift | Ringing re game, shipped | Ringing re game, own recruitment law |
|---|---|---|
| 13 dB | −42 dB | −53 dB |
| 30 dB | −25 dB | −49 dB |
| 50 dB | −5 dB | −40 dB |
| 70 dB (cap) | cap | −20 dB |

So the tone plays 11–35 dB louder than the model's own laws give. It is a pure sine at the ear's most sensitive
frequency, over headphones (Bose QC), for minutes to hours.

### What the guide promises

- `docs/guide/settings.md`: "muffled hearing and **faint ringing**".
- `defense.md`: "your ears also ring **faintly; you hear the ringing only when it is quiet**".
- `nuke.md`: "A faint ringing … heard only when it is quiet … **loud and long only within about 1 km**".
- `ru` says the same: «тихий звон», «слышен только в тишине».

The code breaks "faint, only in quiet" for any shift above about 40 dB: a cruise missile within about 30 m, or a few
Grad rockets within about 15 m. There the tone is at −6 dB to the cap, above the muffled world.

### Verdict and fix proposal

**Defect.** The ringing breaks the guide's promise, and its loudness comes from an approximation that contradicts the
model's own recruitment law. Its length follows the full threshold-shift recovery, which no player tolerates as a
steady sine.

What the player will hear after the fix:
- Right after a close blast, a soft, high ring under everything else, mostly noticeable in a lull, fading out within
  tens of seconds (real time). Never louder than quiet background.
- The muffling, camera shake and light loss stay exactly as now.
- Hearing damage can be left on again; no new setting is needed.

Implementation direction (the owner decides, by the law):
- Pass the ring through the same recruitment mapping as world sound (one law).
- Tie it to the acute phase after the wave rather than the hours-long shift. This is a presentation deviation marked
  in code.
- Soften the pure sine into a narrow noise band near 4 kHz if a WAV check confirms it is less piercing.
- Clamp the shift extrapolation past the 5 psi anchor.
- Update the guide lines above (EN and RU, same PR) to say "short".

**Blocks 3.15.0** (recommended): it is a small, contained change (one formula, an envelope, a unit test pinning the
ringing level and length per case above, and the guide line), it fixes a broken guide promise, and today it makes the
owner turn off a whole feature he otherwise likes. If the lead holds release scope strictly to the agreed look
criteria, it is the first item of the patch release.
