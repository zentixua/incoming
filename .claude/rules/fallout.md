---
paths:
  - "mod/src/main/java/ua/zentix/incoming/nuclear/radiation/**"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/model/FalloutModel.java"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/model/BlackRainModel.java"
  - "mod/src/main/java/ua/zentix/incoming/util/StrikeHistory.java"
  - "mod/src/test/java/ua/zentix/incoming/nuclear/radiation/**"
  - "mod/src/devtest/java/ua/zentix/incoming/nuclear/radiation/**"
---

# Fallout on the ground (`GroundFallout`, `FalloutModel`, `StrikeHistory`)

Clocks, the nuke and the rain law: `nuclear.md`; rule: time.md §8.3 rule 4.

- Landing on motion age M (`NuclearEvents.landingByMotion`), never the strike clock, which a vanilla day runs ahead of
  the rain (`probe_rain_landing`): plume at `FalloutModel.arrivalHours` (also once invisible), black-rain dust at
  `BlackRainModel.startSeconds`.
- Then ageing on ground clock G (`NuclearEvents.ground`: S plus `unseen` jumps; an awake night moves doses, not air or
  fires): ground age = landing age + G since (`FalloutModel.Landing`, `StrikeHistory.groundLead`/`ageAtMotion`). One
  age per field reads 1/53–1/129 of the law at 13–40 km (`FalloutGroundAgeTest`). Doses step by ΔG
  (`NuclearEvents.stepFrom`) as the analytic integral from landing (`groundDose`), mob gaps (`MobFallout`, `falloutAt`)
  and sleeps alike; body contamination ages as the youngest deposit underfoot.
- Uneven trace = the even fitted law (4-argument `FalloutModel`) turned about the epicenter by distance alone (`Path`,
  following `Wind.at(x, height, z, tick)` once a burst: keeps every r and area, so `boundH1` needs no change) times `patch` (mean 1; `PATCH` < 1.4, else the axial law could grow with
  distance and the bound and peak fail). Shape comes from burst tick and place (`Wind.at`, `patchesAt`), never from
  `Detonation.seed`: `Detonation.forecast` must equal the trace that lands. A point "downwind" is `falloutAxis`, not
  `windDir`. Smoke, clouds, flight and black rain keep `Wind.at(tick)`, one wind for all places and heights: the
  place-and-height wind would change their look, so not unasked.
- `FLOOR` 0.01 R/h. History compacts once the last plume landing above it (`lastLandingHours`, thickest patches: 406 km,
  16.9 h; even law 270 km, 11.24 h; 15 kt, 24 km/h) and all rain landed on M (`StrikeHistory.compact`: ≤ 96 samples, < 4 KB; later jumps one sample each; a full
  history merges a jump into the earlier sample, never later).
- Forgotten at day 7 of S (`FORGET_AFTER_S`), fallout stays a ground field (`NuclearEvents.groundFields`, in `past`)
  while its peak tops the floor (15 kt surface: 9.55·10⁵ world h, 1.5 real years); `/incoming clear` drops it.
- Read only within `Detonation.groundReach` (`FalloutModel.boundH1`, proven at `GroundFallout.NEGLIGIBLE` = floor/10: 15
  kt 655 km after a week, 68 km after a year) at the step's youngest start age (`GroundFallout.reach`). Cost: one
  distance check per player a second and mob pass, reach reused under 5 % age growth (`GroundFalloutCostTest`); a mob near fallout costs its
  40 rays to the dust (`Shielding.fallout`). Bench of all a burst does to bodies, with digests: `-PgametestOnly=nuke_bodies_cost`. Tests
  `nuke_ground_field`, `nuke_ground_unseen`, `NuclearGroundFieldTest`.
