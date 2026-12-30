---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/Foretold.java"
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/WaveLayers.java"
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/RuinClatter.java"
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/TornMatter.java"
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/WaveEvents.java"
---

# The client's tick after a flash

- **Made in flight** (`Foretold`): `S2C.NukeApproach` tells every client the burst's geometry up to 30 s ahead. Of it are made the wave's dust tables (`WaveLayers`, a worker), the sections
  with lamps (`FlashAftermath.foretell`) and the panes round the ear (`TremorSounds.search`), a little each tick. A burst without a flight makes the same at once. What hangs on wind,
  seed, number or `wave_speed` (the front's own times too) cannot be made there: the approach does not tell them.
- **Torn blocks** come by tens of thousands in the first second. What a block is once torn off is asked once for a kind of block (`TornMatter`; never for one whose shape or sound
  hangs on its place); a piece in flight to the front is two numbers of its batch (`WaveEvents`); a wind is worked out only where the pool has room for the piece (`Fragments.takes`).
- **Ruins' sounds** (`RuinClatter`): how fast each piece is thrown is a worker's, the landings are asked of the world within a share of the tick, what is heard first before the rest; what may be at
  the ear this tick is asked in any case, so no sound starts later (`RuinClatterTest`).
- `Detonation.front` is asked thousands of times in a row: it keeps the last one by identity, for the map's key is the whole record.
