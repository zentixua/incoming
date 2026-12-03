---
paths:
  - "mod/src/main/java/ua/zentix/incoming/nuclear/radiation/**"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/model/FalloutModel.java"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/model/BlackRainModel.java"
  - "mod/src/main/java/ua/zentix/incoming/util/StrikeHistory.java"
  - "mod/src/test/java/ua/zentix/incoming/nuclear/radiation/**"
  - "mod/src/devtest/java/ua/zentix/incoming/nuclear/radiation/**"
---

# Fallout on the ground (`nuclear/radiation/GroundFallout`, `FalloutModel`, `StrikeHistory`)

Clocks, the rest of the nuke and the rain's own law: `nuclear.md`. Rule: time.md §8.3 rule 4.

## Landing and ageing
- Each deposit lands when its carrier brings it, on motion age M (`NuclearEvents.landingByMotion`), never the strike
  clock, which a vanilla day runs ahead of the rain (`probe_rain_landing`): plume at `FalloutModel.arrivalHours` (also
  after the mushroom is invisible), black-rain dust at `BlackRainModel.startSeconds`.
- Then it ages on the ground clock G (`NuclearEvents.ground`: S plus `unseen` jumps; an awake night moves doses, not
  air or fires): ground age = landing age + G since (`FalloutModel.Landing`, `StrikeHistory.groundLead` via
  `ageAtMotion`). One age for the whole field reads 1/53, 1/91, 1/129 of the law at 13, 20, 40 km on a vanilla day
  (`FalloutGroundAgeTest`).
- Doses step per source by ΔG (`NuclearEvents.stepFrom`) as the analytic integral from landing
  (`FalloutModel.groundDose`): a mob's gap (`MobFallout` since its `falloutAt`) and a sleep's long step alike. Body
  contamination ages as the youngest deposit where the body stands.

## History, forgetting, reach
- `FalloutModel.FLOOR` 0.01 R/h. History is compacted once the plume's last landing above the floor (`lastLandingHours`:
  270 km, 11.24 h for 15 kt in 24 km/h wind) and all rain have landed on M (`StrikeHistory.compact`, ≤ 96 samples,
  < 4 KB; later jumps one sample each; a full history merges a jump into the one before, read earlier, never later).
- A detonation forgotten at day 7 of S (`FORGET_AFTER_S`) keeps fallout as a ground field (`NuclearEvents.groundFields`:
  in `past` with anchors and history) while its peak at the youngest ground age exceeds the floor (15 kt surface burst:
  9.55·10⁵ world hours, 1.5 real years on a vanilla day); `/incoming clear` drops it.
- Sources are read only within `Detonation.groundReach` (`FalloutModel.boundH1`, proven bound at `GroundFallout.NEGLIGIBLE`
  = floor/10: 15 kt 344 km after a world week, 36 km after a world year), taken at the youngest ground age at the step's
  start (`GroundFallout.reach`, so a mob's months-long account reads every point above the cut). Far/old sources cost
  one distance check per player a second and per mob pass; within reach one H+1 evaluation and a history binary search
  (0.4 µs; reach 0.9 µs, reused while age grows < 5 %: `GroundFalloutCostTest`).
- Tests: GameTests `nuke_ground_field` (no step at day 7), `nuke_ground_unseen` (awake night), `NuclearGroundFieldTest`.
