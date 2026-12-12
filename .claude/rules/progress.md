---
paths:
  - "mod/src/main/java/ua/zentix/incoming/progress/**"
  - "mod/src/test/java/ua/zentix/incoming/progress/**"
  - "mod/src/devtest/java/ua/zentix/incoming/gametest/Progress*GameTests.java"
---

# Advancements and statistics (`progress/`)

- `Progress` credits only from delivered api events (`Released`, `Ended`, `Progress.Relit`), never from our loops;
  credit follows the owner UUID across off-world flight and restarts. Nuclear: `Progress.witness` in
  `NuclearWarhead.detonate` (survives a same-tick clear), `Progress.blasted` in `BlastFront.work` (burial alone or a ring
  below `HIT_KPA` is no hit). Credited = in the player list (not `level.players()`) and not `isFakePlayer()`; nothing
  queued offline. Interceptions skip rounds friendly to the interceptor.
- Camera credit `StrikeProjectile.cameraGuided` (saved) → `Ended.isCameraGuided`; `handCameraMark` carries it B-2 → bomb.
- Nuclear survival: watched from the hit unless creative/spectator, granted alive, vulnerable, same dimension; unsaved
  attachment `SURVIVAL`, cleared on death/dimension change; due watches leave the list before the trigger (a reward may
  kill). Restore credit tests the district as the grid does (`Outage.covers`, `darkAt < lightAt`, `PowerGrid.dark`),
  never a circle.
- `ModStats` are created at common setup (the stats screen lists only created stats); a new weapon's
  `rounds_launched.<id>` fails `ProgressTest` until translated. GameTest players earning stats are real `ServerPlayer`s
  (`ProgressGameTests.Credited`; `FakePlayer` drops them; connect before `moveTo`).
