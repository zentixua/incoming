---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/Deafness.java"
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/FlashSounds.java"
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/moment/FlashLaw.java"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/model/HearingModel.java"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/model/BlockedEar.java"
  - "mod/src/test/java/ua/zentix/incoming/nuclear/model/BlockedEarTest.java"
  - "mod/src/test/java/ua/zentix/incoming/nuclear/model/HearingModelTest.java"
  - "mod/src/test/java/ua/zentix/incoming/nuclear/model/RaidHearingTest.java"
  - "mod/src/test/java/ua/zentix/incoming/nuclear/model/RingingTest.java"
---

# Hearing after blast waves

Deafness and ringing after nuclear and conventional waves. Sound laws and filters: `client-sound.md`.

- Deafness (`client/nuclear/Deafness`, `nuclear/model/HearingModel`): threshold shift follows the wave's A-weighted
  energy (`base/api/sound/Exposure`; a long nuclear wave counts its shock, peak − 38.7 dB; a conventional positive phase lasts milliseconds, so its
  whole wave is audible), not peak: a 140 dB peak rule deafens players 70 km from a nuke and a kilometre from a Shahed. `Deafness.gain`/`highs` (cochlear loss with recruitment plus conductive), own
  sources too. Clock `util/RecoveryClock` (time.md rule 8): real during the show (`Deafness.nuke`,
  `ClientNuclear.showEnd`; `Deafness.blast` via `S2C.Blast.show`, `Deafness.announce`), then `ClientClock.rateClock`;
  every jump counts (sleep heals), counters per dimension (rebaseline on `ClientClock.dimension`: a portal is no sleep).
  Told to the server every `TELL_TICKS` while hurt (`C2S.Ear`, never from a replay), restored on login (`S2C.Ear`).
  Respawn: `ClientPlayerNetworkEvent.Clone` with old player dead (a dimension change also clones; hearing remains).
- Waves within 2 minutes are one dose (`HearingModel.Ear`, event time: real plus counted jumps). Wave sounds (hit, pops, glass, own shock `before`) use
  `Deafness.before`, else a decoding recording is muffled by its own wave.
- What the player hears of the shift is `BlockedEar` (presentation): the ear closes within 2 s, as under water, opens within half a minute, highs
  last; the hours-long shift and torn eardrums stay a mild dullness (at most 3 dB of lows, 9 of highs): played in full they were minutes of
  cotton wool, and players turned hearing damage off. The model's shift itself stays true (dose, server, recovery). EFX low-pass is a shelf
  round 5 kHz: `SHELF_DB` was set by what the game's WAV loses per band, not by its number.
- Long sounds of the wave itself are `WaveVoice`: they close with the ear from `OWN_CLEAR` on; a plain one-shot keeps the filter it started with.
- Ringing only after a close blast (`HearingModel.Ring`, `ringingAfter`): starts where the law does (−50 dB under game sound), is at its −20 dB
  ceiling from 5 psi (`ringPlayed`), rises 0.6–2.8 s after the blast, fades by e per 10 client-tick seconds (presentation, ≤ ~35 s; ticks, not the wall clock: a client stall at the
  blast would spend the ring unheard), never from the hours-long shift: a tone for
  minutes makes players turn hearing damage off (`RingingTest`). Its own `relative` loop inside the head (an
  ear-positioned source lags a tick and pans while walking; `nuke.tinnitus`, a steady 20 s loop of whole periods),
  excluded from deafness, non-positional `MASTER` excluded from pall.
- The flash's own sounds (`FlashSounds`; style CINEMA, presentation) are one track: strike, stopped ears (loop), returning hearing with the roar (one long
  recording, begun once by `FlashLaw.returns`), one ring, never without its blow (`Struck.ears`; a blow that finds no channel makes room for itself). With time before the wave (`leisure`) the ring comes forward, sinks and melts into the roar: the loop itself is led
  (`ringLeft`, `ringBends`), the voices that tear off it are `nuke.melt`; without time it goes on as it is through the wave. No steady note may stay under them: a faint
  chord in the recordings was heard as remains of music (`nuke_scene.STEADY`). When: only `NukeMoment.weights()` and `reveal`; how loud: `moment/FlashLaw`; the
  swells are in the files (`tools/nuke_scene.py`), which stand at the wave's level. The strike's file holds the first stopped seconds: a hitch at the flash would
  leave a gap. Before a wave the track alone draws a breath (`FlashLaw.breath`): the world does not dip.
- The scene's deafness meets the hurt ear in `SoundFilters.Hearing` (the deeper is heard), never enters the dose, returns to exactly 1; exempt: the wave's own sounds
  (`whole`), the roar, sounds in the head. All ordinary sounds, cries and bells too, follow it every tick (`SoundFilters.loops`). The game's music: `SelectMusicEvent`, away from
  the flash until the ears are back.
