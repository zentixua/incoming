# Inventory of today's smoke, dust and haze models

Incoming `origin/main` fcec85d (21.12.2026), read 22.12.2026. Method: source reading, searches and a class reference
graph. Nothing was built, run or changed. "Must go together" and dependency statements come from references in the code;
no trial deletion was made. The step of a model the agreement does not name is marked **proposal**.

Paths: `client/…`, `nuclear/…` etc. are under `mod/src/main/java/ua/zentix/incoming/`; shaders under
`mod/src/main/resources/assets/incoming/shaders/{core,include}`. Numbers in brackets are lines per file.

## 1. Result

- **22 separate models, not about 15:** 11 laws that say how much conventional matter is where, 4 ways of drawing them,
  7 nuclear models. In addition: shared plumbing (16) and a few vanilla smoke/dust particles (section 6).
- **First step:** 1–18 (17–18 are the nuclear haze blanket), plus 22 and 23, which are nuclear but ride on the
  conventional drawers. **Mushroom step:** 21, and by proposal 19 and 20. **Outside:** section 7.
- **Main obstacle to deletion:** the conventional cloud and the mushroom are not separate in code. The cloud's rows,
  tiles and light grid live in the mushroom's texture (`MushroomField`), its shader is imported by the pall shader
  (`fx_pall.glsl:905`), and one class, `PallPass` (2849), draws cloud, haze, mushroom and firestorm.
- **Second obstacle:** the interim. While the mushroom stays old, new matter and `PallPass` must be composited in depth
  order, or a seam appears where a mushroom stands in the haze blanket. The design needs an answer to this.
- **Server state, packets and blast laws stay.** No server class refers to a client smoke class.

| # | Model | Player sees | Step | Named by the agreement |
|---|---|---|---|---|
| 1 | Blast cloud: cap and stem | cloud after every hit | first | yes |
| 2 | Ground dust | dust the wave lifts, skirt, stem inflow | first | yes |
| 3 | Heatless dust | collapse, bomb entry | first | yes, as dust |
| 4 | Ejecta curtain | dirt fan in the first seconds | first | as part of the strike cloud |
| 5 | Conventional condensation | white flash of mist in humid air | first | no, proposal |
| 6 | Water blast | column, jets, spray, base surge | first | no, proposal |
| 7 | Launch cloud | cloud at the pad | first | yes |
| 8 | Projectile trails | smoke behind boosters, contrails | first | no, proposal |
| 9 | Fire smoke | burning crater, substation | first | yes |
| 10 | Puffs | smoking debris, clod dust, spent booster | first | no, proposal |
| 11 | Wisps | vapour collar, SAM puffs, near dust | first | no, proposal |
| 12 | Hero volumes | drawer of 1–3 | first | goes with its sources |
| 13 | Matter rows | drawer of the rest, and the fallback | first | goes with its sources |
| 14 | Smoke ribbons | drawer of trails | first | goes with its sources |
| 15 | Veil | haze when the eye is inside a ribbon | first | goes with 14 |
| 16 | Plumbing (not a model) | nothing | first | – |
| 17 | Dust wave | nuclear blanket: wave dust, sand, spray, surge | first | yes |
| 18 | Fire-zone haze | nuclear blanket over the burning area | first | yes |
| 19 | Wilson shell | nuclear condensation shell | mushroom | no, proposal |
| 20 | Firestorm smoke | smoke columns and whirls | mushroom | no, proposal |
| 21 | Mushroom | cap, stem, skirt, foot inflow, water column | mushroom | yes |
| 22 | Breach dust streaks | dust from walls the nuclear wave breaks | first | no, proposal |
| 23 | Flash wisps | thin smoke off surfaces after the flash | first | no, proposal |

## 2. Decisions the design has to take

1. **Trails (8).** The agreement says "launch smoke". Recommendation: first step. The launch cloud's jet column is
   itself drawn as a trail ribbon, and ribbons are the only other user of drawers 14–15. Leaving trails out keeps
   2400+ lines and a visible seam at the pad.
2. **Water (6), condensation (5), puffs and wisps (10, 11).** Recommendation: first step. All are matter rows; one left
   behind keeps `MatterRows` and all of hero rendering alive.
3. **Breach streaks (22) and flash wisps (23).** Same reason: `BlastDust` feeds `MatterRows`, flash wisps use `Puffs`.
4. **Firestorm (20) and Wilson shell (19).** Recommendation: mushroom step. They share `PallPass` rays and light with
   the mushroom, and nothing conventional depends on them.
5. **When the engine cannot run.** Today `MatterRows.ribbons` draws everything as ribbons when the volume is off or not
   ready. Deleting ribbons deletes this path: decide on a cheap engine level, or none.
6. **`effects_quality = OFF`** today hides the dust wave and the haze, but keeps strike smoke, mushroom and water column
   at LOW. The engine needs one stated meaning, in the tooltips and the guide too.

## 3. What can be deleted, and only together

**A. Hero volumes and matter rows (12, 13).** Only after every source has moved: `FarBlasts.Event`, `LaunchCloud`,
`Puffs`, `Wisps`, `BlastDust` and the rows of `FireSmoke`. Then in one change:
`HeroShape`, `ShapeTrack`, `LowGround`, `HeroTiles`, `MatterRows`, `SmokeFrame`; `hero.glsl`, `hero_list.glsl`,
`fx_balls.glsl`, `fx_pall_hero`, `fx_hero_froxel`, `fx_hero_light`; and the hero parts of `PallPass`, `MushroomField`
(`HERO_*`, `GRID_*`, `GROUND_ROW` rows), `fx_pall.glsl`, `fx_pall_composite`, `fx.vsh`, `fx.fsh`, `fx_probe`.
`OpenAir`'s strike-dust channel goes here; the rest of `OpenAir` stays.

**B. Ribbons and veil (14, 15).** Only after trails, puff trails, `LaunchCloud.column` and the fallback have moved. Then
`SmokeRibbons`, `RibbonNoise`, `FarSprites.ribbon/veil`, the ribbon and veil code of `fx.vsh`/`fx.fsh`, the `VEIL` and
`RIBBONS` parts of `FxQuads`/`HalfPass`. The rest of `FarSprites` (flames, bodies, far light) stays.

**C. Dust wave (17).** `DustWallPass`, `DustSources`, `client/nuclear/DustGround`, `DustMaterialTiles`,
`SourceMaterial`, `DustNoise`, `DustIntervals`, `DustWallDiag`, `dustwall.glsl`, `wall_layer.glsl`, `fx_dustwall*`.
First rewire: pall composite and ray ends (`fx_dustwall_limit`), `fx_probe`, the mushroom's ground under it
(`PallField.drawnTau`), breach streaks (`PallField.drawnTop`), dust at the eye (`NukePall.eyeDust`), and the
diagnostics that hero and pall borrow from `DustWallDiag`. `DustIntervals` has no production caller today, only a test.

**D. Fire-zone haze (18).** The haze row of `PallField` and its shader branches can go before the mushroom.
`PallPass`, `pall.glsl`, froxels, resolve, composite, `PallLight`, `VolumeNoise`, `OpenAir`, `GpuWatch` stay until 19–21
move. `NukePall.lightFrame` also lights conventional-only frames, so it cannot go before A.

**E. Mushroom step (19–21).** After this the rest of `PallPass`, `MushroomField`, `FootColumn`, `mushroom.glsl`,
`fx_pall.glsl`, `pall_front.glsl`, the remaining `fx_pall*` and `fx_mush_*` can go.

**Safe order:** move sources → A and B; C and the haze part of D in parallel with that; E last.

## 4. What must stay

- **Server and network.** `nuclear/model/*`, `strike/StrikeClouds` (late join and replay seek), `warhead/FuelFires`,
  `nuclear/material/DustGrid`, `warhead/StrikeShow`. Packets `Blast`, `BunkerImpact`, `Vent`, `Collapse`, `Intercept`,
  `FuelFire`, `GridFailure`, `StrikeClouds`, `NukeDetonation/Sync/Tick/Clock/Material/MaterialSources/Debris`. A field
  is only ever appended (`S2CGoldenTest`): old recordings must open.
- **`FarBlasts` (2011) is split, not deleted:** fireball, light, glare, front refraction, far sound timing and the water
  decal live beside the cloud. `Event.visible` also feeds `NukeLight`.
- **`CloudModel` (1588)** holds the fireball, flash and burn times read by `BlastEffects`, and the fuel pool for old
  packets. Its rise and mass laws are candidates for engine sources; its shape and drawing parts go.
- **`BlastTarget`, `Ejecta`** also size the solid clods and debris sound.
- **`FirePlume`, `FuelBurn`:** heat shimmer, nuclear aftermath fires, exhaust, crater fire sound. In `FireSmoke` only the
  smoke goes; hearth light, far flame and heat stay.
- **`client/fx/plume/Smoke`** (optical constants) and **the clock in `SmokeGrid`** (`seconds()`, used by `Exhaust`,
  `FarFlightView`, `FlashAftermath`, `FxLayer`, `FxParticle`, `CountedJump`, `IncomingClient`): move out before
  `SmokeGrid` is deleted.
- **Law values non-visual code reads from the haze and dust models:** sound muffling (`NukePall.muffle`), ash and paper
  rate (`PallField.ashRate/paperRate`), fire light (`PallField.fireLight`), detonation lifetime (`PallField.visible` in
  `ClientNuclear`). The engine or the law must keep answering these.
- **Terrain readers:** `FarTerrain`, `DustHeightCache`, `util/DustGround`, `Terrain.dustTop`, `GroundChanges`.
- `WaterDecal`, `NukeAsh`, `FrontLitter`, solid `NearLitter`, `Fragments`, `Fx.drop`, `BlastGust`.

## 5. Model by model

Shared by 1–11 unless noted: setting `blast_effects` hides the player's conventional effects (not air defence or nuclear);
`effects_quality` sets the volume budget (hero 3/5/8 ms, pall 7/15/24 ms). Developer switches: `incoming.dust.inline`
(clouds and dust built on the client thread), `incoming.smoke.inline` (ribbon planner, 14).

### 1. Blast cloud
- **Sees:** cap and stem rising after a hit, up to an hour in the model (`CloudModel.LIFE_MAX`).
- **Fed by:** `S2C.Blast` (Shahed, Lancet, cruise missile, Grad, bunker-buster), `S2C.Intercept` (airburst),
  `S2C.Vent` (gas from a buried burst); `StrikeClouds` for late join and seek.
- **Code:** `client/fx/smoke/CloudModel` (1588), `Thermal` (215), `Matter` (23), `BlastTarget` (310), event in
  `client/far/FarBlasts`, `client/far/ClientStrikeClouds` (210). **Shaders:** drawer 12.
- **Tests:** `CloudModelTest`, `CloudBuild/Later/ReturnTest`, `StrikeLifeLawTest`, `CraterDustTest`,
  `SootAlbedoTest`, `ShownLightTest`, `BlastTargetTest`, `ClientStrikeClouds*Test`; GameTest `StrikeCloudsGameTests`.
- **Depends on it:** fireball and flash (`BlastEffects`), far light, sound timing, `NukeAfter` secondary explosions.

### 2. Ground dust
- **Sees:** dust lifted by the wave (with soil from torn turf), skirt at the crater, dust drawn into the stem.
- **Fed by:** the same blasts, by ground material. **Code:** `GroundDust` (1749), built on threads "Incoming Dust".
- **Shaders:** drawer 12, low layer `LowGround`.
- **Tests:** `GroundDust*Test`, `TurfHazeTest`, `HazeAtTheEyeTest`, `HeroSkirtTest`, `Review852SkirtPathsTest`.
- **Depends on it:** nothing outside smoke found; `NearLitter` and `FrontLitter` only divide the work with it in prose.

### 3. Heatless dust
- **Sees:** dust of a collapsing building and of a bomb entering the ground.
- **Fed by:** `S2C.Collapse`, `S2C.BunkerImpact`. **Code:** `CloudModel.dust`, `HeroShape.cold`. **Test:** `ColdDustTest`.

### 4. Ejecta curtain
- **Sees:** fan of dirt in the first seconds. **Fed by:** ground blasts. **Code:** `Ejecta` (201),
  `FarBlasts.curtain/curtainClubs`. **Drawer:** 13. **Test:** `EjectaTest`. Solid clods use the same class.

### 5. Conventional condensation
- **Sees:** short white mist behind the front in humid air. **Code:** `Condensation` (131). **Drawer:** 13.
- **Test:** `CondensationTest`. **Depends on it:** nuclear `BlastWall` uses `Condensation.water`, which must stay for 19.

### 6. Water blast
- **Sees:** column, jets, spray, surge along the water, soot held over it. **Fed by:** blasts on water.
- **Code:** `WaterBlast` (611). **Drawer:** 13. Surface foam (`WaterDecal`) and drops (`Fx.drop`) stay.
- **Tests:** `WaterBlastTest`, `WaterCrownTest`, `WaterBlastAirTest`, `WaterMatterSwitch/Replay/Smudge/FloorTest`.

### 7. Launch cloud
- **Sees:** cloud at the pad of Shahed, cruise missile, Grad, SAM and ICBM.
- **Fed by:** client flight view (`client/far/FarFlightView`), no packet of its own.
- **Code:** `LaunchCloud` (454), `WallJet` (88). **Drawers:** 13, jet column 14. **Tests:** `LaunchCloudTest`, `WallJetTest`.

### 8. Projectile trails
- **Sees:** smoke behind the Shahed and missile boosters, Grad motor, SAM, ICBM stage; four B-2 contrails. Lancet and
  GBU-57 have none.
- **Code:** `client/fx/plume/TrailModel` (476), `Contrail` (84), `client/far/TrailPoints` (176), part of `FarFlightView`
  (2020). Flight display in `FarFlightView` stays. **Drawers:** 14, 15.
- **Tests:** `TrailModelTest`, `Trail*Test`, `GradRibbonTest`, `SamLaunchTrailTest`, `SamTrailScreenTest`,
  `EndOnTrailLightTest`, `TubeEndTest`.

### 9. Fire smoke
- **Sees:** smoke from burning crater fuel and substation oil.
- **Fed by:** `S2C.FuelFire`, `S2C.GridFailure`, substation random tick (`GridEffects`).
- **Code:** `client/fx/FireSmoke` (659), `FirePlume` (238), `PlumeShape` (258), `FuelBurn` (101), `FuelCells` (52).
- **Shaders:** plume rows of `hero.glsl`.
- **Tests:** `FirePlume*Test`, `Plume*Test`, `FuelBurnTest`, `FuelCellsTest`, `FireMergeTest`, `FarthestPoolTest`.
- **Depends on it:** see section 4. Ordinary Minecraft fire does not feed it.

### 10. Puffs
- **Sees:** smoke of burning debris and fuel drops, dust off clods, spent booster smoke.
- **Fed by:** `Exhaust`, `Explosions.solids`, `FxParticle`; `spread()` by model 23.
- **Code:** `Puffs` (500). **Drawers:** 13, 14. **Tests:** `PuffsTest`, `PuffsTrailTest`.

### 11. Wisps
- **Sees:** vapour collar near Mach 1 (falling bomb, cruise missile), SAM canister and tip-over puffs, dust at the feet.
- **Fed by:** `VapourCollar`, `Exhaust`, `NearLitter.dust`. **Code:** `Wisps` (204). **Drawer:** 13.
- **Tests:** `WispsTest`, `VapourCollarTest`, `NearLitterTest`.

### 12. Hero volumes (drawer)
- **Draws:** 1–3, with four internal modes: per-pixel ray, screen grid, carving, crowd samples.
- **Code:** `HeroShape` (592), `ShapeTrack` (158), `LowGround` (473), `HeroTiles` (520), slots in `FarBlasts`.
- **Shaders:** `hero.glsl` (1607), `hero_list.glsl` (126), `fx_balls.glsl`, `fx_pall_hero`, `fx_hero_froxel`,
  `fx_hero_light`.
- **Tests:** `Hero*Test`, `ShapeTrackTest`, `LowGround*Test`, `ScreenGrid*Test` (8), `RaidTilesTest`, `VolumeSlotsTest`,
  `Review852*Test`. **CI tools:** `hero_front_gl.py`, `hero_grid_gl.py`.
- **Depends on it:** particles and sprites fade behind it (`heroFront` in `fx.vsh`/`fx.fsh`), light probes (`fx_probe`).

### 13. Matter rows (drawer)
- **Draws:** every other source as capsules; holds the ribbon fallback. **Code:** `client/far/MatterRows` (639).
- **Shaders:** row kind 1 of `hero.glsl`.
- **Tests:** `MatterRowsTest`, `Scattered*Test`, `CapsuleLightTest`, `StemRowTaperTest`, `VolumeFallbackTest`.

### 14–15. Smoke ribbons and veil (drawers)
- **Code:** `client/far/SmokeRibbons` (1938, planner thread "Incoming Smoke"; veil is `SmokeRibbons.Veil`),
  `client/fx/layer/RibbonNoise` (472), parts of `FarSprites`. **Shaders:** ribbon and veil parts of `fx.vsh`/`fx.fsh`.
- **Tests:** `SmokeRibbonsTest`, `Ribbon*Test`, `SmokePipeline/RaidTest`, `Veil*Test`, `SmokeVeilContinuityTest`,
  `EyeInSmokeTest`, `ColumnReliefTest`. **CI tool:** `ribbon_noise_gl.py` with fixture `ribbon_noise.tsv`.

### 16. Plumbing
`SmokeGrid` (269: source registry, clock), `SmokePreparation` (358), `SmokeFrame` (105), `SmokeBounds` (47),
`SmokeVisibility` (26). Goes with A and B once the clock is moved. Tests: `SmokeGrid/Preparation/Bounds/VisibilityTest`.

### 17. Dust wave
- **Sees:** wall of dust behind the nuclear front, then the lingering low blanket; sand, spray and surge over water.
- **Fed by:** `S2C.NukeDetonation/NukeSync/NukeMaterial/NukeMaterialSources` (server `DustGrid`), `NukeClock`.
- **Code:** `client/fx/layer/DustWallPass` (938), `DustMaterialTiles` (281), `client/nuclear/DustSources` (535),
  `DustGround` (412); law in `PallField` (1344), `BlastWall` (587), server-shared `DustModel`, `WaterModel`.
- **Shaders:** `dustwall.glsl` (1681), `wall_layer.glsl`, `fx_dustwall`, `_limit`, `_pack`, `_resolve`.
- **Settings:** `effects_quality`; server `effects_scale`, `wave_speed`. Developer: `incoming.dustwave.notReadyFrames`.
- **Tests:** `Dust*Test` in `client/nuclear` and `client/fx/layer`, `BlastWallTest`, `SourceMaterialTest`,
  `FrontMeetingTest`, `MaterialRecommitLatencyTest`, `HazeGlslTest`. **Tools:** `dust_wall_*.py`, `wall_layer_identity.py`.
- **Depends on it:** see 3C; also replay (`ReplayMaterialDelivery`) and sound muffling.

### 18. Fire-zone haze
- **Sees:** smoky haze over the area the bomb set alight. **Fed by:** the detonation packets; server setting `fires`.
- **Code:** `client/nuclear/NukePall` (778), haze row of `PallField`, `PallGround` (631), `PallLight` (191),
  `CloudPuffs` (116, now only light on dust), `client/fx/layer/PallPass` (2849).
- **Shaders:** `fx_pall.glsl` (2285), `pall.glsl` (774), `pall_front.glsl` (105), `fx_pall*`.
- **Tests:** `Pall*Test`, `HazeTest`, `DownwindFireZoneSmokeTest`, `NuclearVolumeBudgetTest`.
  **Tools:** `pall_resolve_gl.py` (CI), other `pall_*.py`.
- **Stays:** `nuclear/model/SmokeParcels`, shared with the server for black rain and radiation.

### 19. Wilson shell
- **Sees:** condensation shell around the nuclear front. **Code:** `BlastWall.condenses`; `pallWilson` in the pall
  shaders. **Test:** `WilsonShellSunTest`.

### 20. Firestorm smoke
- **Sees:** smoke columns and whirls over a burning city. **Code:** `FireStorm` (865), `FireStorms` (304), `FireField`
  (183). **Shaders:** `storm*`/`fire*` in the pall shaders. **Tests:** `FireStormTest`, `FireFieldTest`.
- **Stays:** flame map, glow and heat shimmer.

### 21. Mushroom
- **Sees:** cap, stem, skirt, inflow at the foot, water column.
- **Code:** `MushroomField` (1251), `FootColumn` (113), part of `NukeWater` (267); laws `nuclear/model/MushroomModel`,
  `StemDust`, `CloudModel`. **Shaders:** `mushroom.glsl` (873), `fx_mush_shadow`, `fx_mush_taus`, `fx_pall_foot`.
- **Tests:** `Mushroom*Test`, `StemFootTest`, `FootColumnTest`. **CI tool:** `mushroom_stem_floor_gl.py`.
- **Depends on it:** all of 12–13 through its texture (section 1).

### 22. Breach dust streaks
- **Sees:** dust out of walls the nuclear wave breaks. **Fed by:** `S2C.NukeDebris` through `NukeDust.debris`.
- **Code:** `client/nuclear/BlastDust` (227, up to 256 streaks). **Drawer:** 13. Hands over to 17 by `PallField.drawnTop`.

### 23. Flash wisps
- **Sees:** thin smoke off wood, leaves and grass after the flash. **Code:** `FlashAftermath.Smoke` through
  `Puffs.spread`; the rest of `FlashAftermath` stays. **Test:** `FlashAftermathClockTest`.

## 6. Small vanilla particles that read as smoke or dust

Not volume models; without a decision they stay beside the new matter.

| Where | Particle | When |
|---|---|---|
| `entity/LoiterEntity:153` | CLOUD | Lancet launch |
| `entity/DebrisEntity:291` | POOF | debris lands |
| `entity/LauncherEntity:178`, `:203` | CLOUD, LARGE_SMOKE | launcher hydraulics; launcher broken |
| `client/fx/BlastEffects:674` | FALLING_DUST | cavity after a buried burst |
| `client/fx/BlastEffects:688` | soil-coloured ring | ground heave |

Recommendation: the Lancet launch and the heave ring become engine sources (launch smoke and ground dust are in the first
step); the others may stay as small block effects. `FxParticles.dust` has no caller found and can be removed.

## 7. Outside

Ordinary Minecraft fire and its smoke, other mods' smoke, weather, black rain streaks and fog (`NukeSky`,
`NukeRenderer`), fireball, flash, flames, heat shimmer, front refraction, ICBM re-entry glow, solid debris, ash, foam.
Fireball and flash stay separate but must pass into smoke without a seam, so `FarBlasts` needs a clear hand-over point.

## 8. What else a deletion touches

- **Shared passes:** `fx_heat`, `fx_heat_shadow`, `fx_water`, `fx_half_*` import pall shaders; `FxViews` keeps a state
  per pass for camera feeds; `VolumeReload` warms the shaders; `GpuTimer`, `LayerTimes`, `GpuWatch` time them.
- **Tests:** about 175 unit test files mention these models (name search, so an upper estimate). `ShaderSourceTest`
  covers all shaders. Dev scenarios using their hooks: `Sandbox`, `SandboxCommand`, `ClientScenario`, `ViewFxScenario`,
  `ProbeScenario`, `DustWallSteps`, `FlashScenario`, `WallProbe`. Tests of laws should move with the law.
- **CI and tools:** `amd_shader_check.py` (`amd_shader_budget.json`), `heat_shimmer_gl.py`, `shader_samplers_gl.py`,
  `see_through_gl.py`, `nuclear_volume_warmup_gl.py`, `uw_probe/`; `tools/stand` reads these names in `scenes.json`,
  `results.py`, `test_gate.py`, `DiagSwitches.java`.
- **Interface text:** `effects_quality`, `blast_effects`, `incoming.pall.gpu_off` in `en_us` and `ru_ru`.
- **Guide, both languages:** `not-physical.md`, `settings.md`, weapon, nuclear and air defence pages; README; store texts.
- **Area rules:** `client-smoke`, `client-smoke-volume`, `client-ribbons`, `client-ground-dust`, `client-low-ground`,
  `client-pall`, `dust-wave`, `nuclear-client`; in part `client-blast-cloud`, `client-blast-fx`, `client-plume`,
  `client-fx`, `client-fx-passes`, `client-glsl`. Design: `nuclear-pall.md`, `nuke-mushroom.md`, `time.md`.
- **Earlier drafts, not on main:** variant A is #964 on top of #959; it adds its own `ProbePass`, `Bricks`, `PuffLedger`
  and `probe/*` shaders behind a switch and deletes none of the models above. Of these paths it edits only `FireSmoke`
  and `GroundDust`.

## 9. Checklist for "old models deleted"

1. No class or shader from 3A–3D is left, and `MushroomField` has no `HERO_*`, `GRID_*` or `GROUND_ROW` rows.
2. `SmokeGrid.Source` has no implementers and is gone; the clock lives elsewhere.
3. Old recordings and late join still show strikes (`S2CGoldenTest`, `StrikeCloudsGameTests`).
4. Sound muffling, ash rate, fire light and heat shimmer still work.
5. Settings text, guide, area rules, `tools/stand` and the CI tools name nothing that was deleted.
