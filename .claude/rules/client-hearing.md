---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/Deafness.java"
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/NukeDrama.java"
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/drama/**"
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
- Dramatic mode (`NukeDrama`, per player, off by default; presentation): `drama/DramaRow` is the clock of the ears, `drama/DramaLaw` the loudness from its causes (light at
  the eye, the cloud's size, rise and heat, the front's way to the ear). One more effect: a line in `IncomingConfig.Client.Drama` (`on()`), its two strings per lang file; the
  settings page lists the enum. Its dullness meets the hurt ear in `SoundFilters.Hearing` (the deeper of the two is heard), never enters the dose, returns to exactly 1; the real wave's blow is exempt (`whole`), its wind is not. A wave
  over `DramaRow.SOON` s away finds the ears clear; a nearer one strikes through, and the strike makes way for it (`DramaLaw.before`). Levels between its sounds live in the
  files (`build_sounds.py`, section `drama`, against `DRAMA_HIT_DB`): the client only turns them down.
