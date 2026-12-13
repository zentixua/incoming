---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/PallPass.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/OpenAir.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/HeroTiles.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/SourceProbes.java"
  - "mod/src/main/resources/assets/incoming/shaders/core/fx_pall*"
  - "mod/src/main/resources/assets/incoming/shaders/core/fx_mush*"
  - "mod/src/main/resources/assets/incoming/shaders/core/fx_hero*"
  - "mod/src/main/resources/assets/incoming/shaders/include/pall*.glsl"
  - "mod/src/main/resources/assets/incoming/shaders/include/fx_pall.glsl"
  - "mod/src/main/resources/assets/incoming/shaders/include/hero*.glsl"
  - "mod/src/main/resources/assets/incoming/shaders/include/mushroom.glsl"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/layer/Pall*"
  - "tools/pall_*"
  - "tools/hero_*"
  - "tools/mushroom_stem_floor_gl.py"
  - "docs/design/nuclear-pall.md"
---

# Nuclear pall, Wilson cloud and firestorm volume

`fx/layer/PallPass`: fire-zone haze, mushrooms, Wilson shell, firestorm in one ray-marched volume before the layer's
quads. Its model, light and cost in full: `docs/design/nuclear-pall.md` (read the section before changing a law). The
layer: `client-fx.md`; all nuclear ground dust: `dust-wave.md`; the laws: `nuclear.md`.

## Rays, history, compositing
- Rays are 2× coarser per axis, never more (a third or quarter drew ridges as stairs); lower rungs interleave at most
  2 × 2 (`Step.interleave`; 3–4 burnt a lattice into a still view). A pixel taking a ray keeps history weight 0.9 for any
  n (0.9^n² drew grain on thin lobes); history only from pixels that saw the same place (`SceneDepth.previous` against
  the previous eye, TAA depth rejection; the edge clamp alone missed trails behind a passed tree).
- The frame's pall alpha is attenuation only; the pall's shadow on the world lives in `fx_pall_composite`. Quads take
  the pall's light in front of them by their share of attenuation (`fx.fsh`), not the average light (far dust-wall
  quads turned to light specks), and the pall's attenuation by six noiseless steps (`fx.vsh`, `pall.glsl`).
- Mushroom mean optical depths are baked once a frame into a 48³ grid per mushroom (`fx_mush_taus`, `mushTauGrid`),
  not traced per step; without the grid steps compute them (`mushTausAt`).
- Upsampling (`fx_pall_composite` `upsample`): rays sit on their own lattice (`pallLattice`); "same place" is the
  distance the pixel's surface would have (`pallSlope`, `pallAhead`: else grazing ground draws an edge every ray row);
  an object thinner than the ray step takes the nearest ray of 4×4 and the noiseless field for the rest (else a rim of
  pall colour along block edges, scenario `pall-mine`). Resolve clamps only within same-distance neighbours.
- Invalid values never reach the frame: NaN, infinite or behind-eye world distance is sky (`pallScene`; `fx_depth`
  takes DH distance only if finite and in front); `pallValid` failures get alpha −1 and keep the pixel's past. NaN in
  blend `ONE, SRC_ALPHA` is a black world pixel.
- `ShaderInstance` binds every texture as 2D: the 3D noise is undeclared in the JSON, on its own unit (7), bound and
  its sampler set by hand after `apply()`. Samplers of different types never share a unit. The composite is at GL's
  16-sampler minimum (`client-fx-passes.md`).

## Shadows and light
- Mushroom shadow by day is a per-frame shadow map (`fx_mush_shadow`, 128² per mushroom across the sun, three heights),
  never steps toward the sun per pixel (a thick cap far up gave bands). The forward-scattered part is scaled by the
  cloud's share of the sky, v = w²/(w² + d²) (`mushSeen`): two streams treat the layer as infinite sideways. The point's
  height is taken not below the map's middle (`mushShadowFrom`; else a false band at the stem base). ⚠ The stem between
  point and middle gives no blanket; the mushroom casts no shadow on layer particles.
- Fireball light on the world: blending only attenuates, so while a ball shines `PallPass` copies the frame and the
  output writes whole pixels. Block colour = pixel / open-sky light pixel / face shade (`PallFaceShade`,
  `MushroomField.relit`); scattered and ground-reflected parts `mushBallFace` ↔ `MushroomField.ballFace`
  (`MushroomGlslTest`; without them a turned-away face stayed at daylight beside a 250-noon side). No shadows from the
  ball at all (a 6° disc: decision). Shines while ground light ≥ `MushroomField.BALL_SEEN`. Under a shader pack the
  block colour is approximate (pack light, not the light map).
- Block light: `OpenAir` window RGBA8 (sky, block; B: strike dust's outdoor share, below); LambDynamicLights via `compat/DynamicLights` reflection overlays
  `MovingLight`; the lightmap `LightTexture.lightTexture` is an access-transformed field read by `texelFetch`.
- Light is linear; the frame holds screen values: convert with a pure power γ 2.2 (`pallDisplay`, `pallLinear`), never
  the piecewise sRGB curve (the product of conversions must be the conversion of the product).
- Two-stream slab (`client/nuclear/PallLight`, `pallDiffuse`, `PallGlslTest`, `PallLightTest`): k ≥ 10⁻³; for kμ = 1
  the particular solution's denominator vanishes and the beam shifts to the band edge (`pallBeamMu`); a clamped
  denominator is not a solution. The floor follows terrain and rises over hills (`floorUp` = `pallRelief`).
- Droplets use the delta-Eddington σ' with ω' ≈ 0.996, g' ≈ 0.46 (`PALL_MIST_W`, `PALL_MIST_G`), never a transport
  optical depth with full scattering (forward peak counted twice: a white wall). Fires do not glow over water.
- Sun per point by height above sea level (`pallSunHeight`, `WaterDecal.SEA_LEVEL` reference for every detonation: a
  slot's ground zero changes when another detonation takes slot 0); air path `Sight.sunThroughAir` (one law at every
  elevation). Cap sunward depths are taken whenever the frame has sun; the eye's daylight never gates the beam (a cap
  aloft keeps sun after ground sunset, `SightTest.capAloftKeepsTheSunAfterGroundSunset`).
- Fire light on matter is never brighter than the flame per channel (`pallFlame`), all fires at a point under the
  brightest flame. Night sky on dust ≥ 0.17 (`NukePall.nightSky`). Tone shoulder on the brightest channel only (per
  channel turned white spray pink).

## Matter and space
- The pall's own matter is the fire-zone haze only (one table row per slot, `PallField.ROWS`); ground dust, spray and
  base surge are the dust pass's. The noise field is one at any eye position (detail, never other puffs).
  Far puffs keep a box average's spread over the pixel and step (`pallKept`, `gStep`); what the pixel averages returns
  as transmittance (`pallThin`): point samples shimmered 3× too clear, mean density drew a wall (`PallLodTest`).
- Outdoor air (`pallOpen`, `fx/layer/OpenAir` sky light / 15 in a 96×64×96 window): at most `OpenAir.FILL` section
  reads a frame, unread is open (a fresh window cost 349 ms in one frame, `OpenAirTest`); beyond the window, the share of
  the block where the eye's ray left it. Every new pall matter path goes through `pallOpen`
  (`ShaderSourceTest.pallKnowsWhereTheOpenAirIs`).
- Strike smoke and dust are outdoor air too: every hero density the eye sees (carve and grid envelope samples
  `heroSmoothSeen`, billows `heroSig`, the crowd chord `heroCrowd` at its deepest point, the low parts' channels alike) ×
  `heroOpen`; light depths keep the whole envelope (the share in every light path cost `fx_pall_hero`/`fx_hero_froxel`
  12–13 % of AMD code). The share is `OpenAir.dustOpen` (B, bound for `fx_pall`, `fx_pall_hero`, `fx_hero_froxel`,
  declared in `fx_hero_light`): 1 above the column's dust surface (`Terrain.dustTop`: leaves pass, a canopy floor keeps
  its haze), below it skylight 14–15 → 1 falling to 0 over `HERO_OPEN_REACH` 3 blocks (presentation, est.), 0 in opaque
  blocks; max of own voxel and trilinear, blend clamped half a voxel inside; past the window 1 (`HeroOpenGlslTest`). Why:
  the low dust's heightfield floor runs under roofs and eye fog filled a house beside an impact (sandbox `scenery
  house`). Limits: open-sided roofs take dust 3 blocks in; glass passes skylight. A held section whose light layer the
  engine replaced (copy-on-write: broken wall, crater; `OpenAir.changed`) is reread nearest first; an engine handing a
  new layer each read (`OpenAir.engineCopies`, window renewed 3 frames running) latches to rotation, one INFO line.
- Where no world is drawn the ray ends on terrain (`client/nuclear/PallGround`, `pallFloor`), never on the plane under
  ground zero (a valley camera saw a flat cut). The map is bounded (source, wave reach, eye + 2 km), not the whole drift
  (it would coarsen near the camera); cells read once outward, then on `far/GroundChanges`; water share is a flag
  (nearest known), never averaged.
- Wilson cloud: a thin shell in the same rays as events (`pallWilson`); far pall and Wilson fade in air haze with
  opacity kept whole (`pallAir`) while quads behind take the real transmittance.
- Firestorm (`client/nuclear/FireStorm`, `FireStorms`): fire map mip levels are the light clusters. A column thinner
  than a third of a ray step is not read (grey "rain" streaks). Storm-frame steps are added on top of ordinary steps,
  which stay identical on every ray (else a lighter rectangle). Surface flame not nearer than `FireStorms.FLAME_NEAR`
  and not above Minecraft clouds (they write depth). Quads skip column smoke. Pall OFF: no storm.

## Budget and detail
- Frame membership: `NukePall.visible`/`frame` (no far plane); nothing visible, no pall passes and no `SceneDepth`.
- Adaptive detail (`PallPass.Detail`, budgets `Quality.budget` LOW 7, MEDIUM 15, HIGH 24 GPU ms, `LADDER`,
  `PallDetailTest`): never above the setting; turn windows never step down; a game-mode switch skips 1 s; world exit
  resets (`leaveWorld`). A new cell width remakes the atlases and reprojects the old volume (`volumeRemade`). Budgets are
  measured on RTX 4060 Laptop, 2560×1600, 150 kt firestorm with adaptive detail on.
- Near volume (froxels, `VOLUME_FAR` 256): 2D RGBA16F atlas (`ShaderInstance` binds only 2D; GL 3.0+ renders into 3D
  slices, `docs/design/smoke-matter.md` section 8); the boundary is shared by
  march, composite and `fx_pall_mix` (`ShaderSourceTest.nearVolumeEndsWhereTheRaysBegin`); emission past half-float is
  clamped, never dropped. A/B only same-frame (checker tiles, history off).
- GPU time uses `GL_TIMESTAMP` pairs, never `GL_TIME_ELAPSED` (one query in GL; Minecraft holds it under F3's GPU
  meter). Detail is pinned to the setting in client scenarios and Flashback export (`Detail.pin`).
