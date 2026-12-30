---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/HeatPass.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/HeatArea.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/Solids.java"
  - "mod/src/main/java/ua/zentix/incoming/client/nuclear/NukeHeat.java"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/model/ShockOptics.java"
  - "mod/src/main/resources/assets/incoming/shaders/core/fx_heat*"
  - "mod/src/main/resources/assets/incoming/shaders/include/heat.glsl"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/layer/Heat*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/layer/Haze*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/layer/SolidsTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/nuclear/HazeGlslTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/nuclear/ShockOpticsGlslTest.java"
  - "tools/heat_shimmer_gl.py"
---

# Fire light on the world and heat shimmer

`fx/layer/HeatPass` (shader `fx_heat`) runs after the matter engine, before the quads, on its own linear frame copy, writing whole
pixels. The layer itself: `client-fx.md`. Nuclear balls light the world in `fx_nuke` (`nuclear-client.md`).

## Light
- A conventional ball's light is a direct law only, L·R²/max(d², R²)·exp(−σd)·max(n·v, 0) (`heatBallGain` ↔
  `HeatPass.ballGain`, `HeatLightGlslTest`): Glasstone's thermal transmission has no angular law for visible light and
  raised light on the horizon past a kilometre. Sources: `FarBlasts.heat`, fuel pools, substation oil, burning debris.
  Vanilla block fire is the game's: no light or shimmer here. Shared `relit` in `include/scene.glsl`.
- Normals from depth: the world's depth buffer tells apart z²/(near·2²⁴) blocks (.05 at 200 m, .3 at 500 m), as much as a pixel is wide, so next-door pixels gave
  white strokes on roofs and water. `sceneNormal` steps over the longest straight run there (`sceneRun`).
- An engine torch is a jet (`HeatPass.Frame.jet` from `FarFlightView.lit`): core, flame and tail to the Draper point
  as even segments, direct light the exact integral over each part above the face (`HeatPass.segment` =
  `heatSegment`, no subtraction of close numbers in float); far away it converges to the ball of equal area
  (`HeatPassTest`). The jet ends where its axis enters the ground (first `MOTION_BLOCKING` block under the nozzle; else
  a launch-pad wall took 3× light from the buried part). ⚠ No glow of the wall jet.
- Shadows come from blocks, not frame depth (behind a visible face may be a house or the void behind a pole): occluder
  window `fx/layer/Solids` (for fire full `isSolidRender` blocks only; its other codes are the nuclear ball's: `canOcclude` gave snow layers, paths, slabs, carpets a
  full-cell shadow; 192×96×192 by modulus like `OpenAir`; block reads ≤ 1 ms a frame, at most half to sections near the
  frame's sources, the rest new ones and rings from the eye, at least one: else sections at fires took the whole budget and the window never filled; air-only or full-only sections by palette;
  unchanged sections skipped by fingerprint). Sections upload in one batch through a new PBO per frame (direct upload
  into a texture the previous frame reads waited +6.7 ms). No shadows beyond the window.
- Shadow ray: Amanatides–Woo through the window (`HeatPass.blocked` = `heatBlocked`, ≤ 160 cells), no divisions or
  branches per step (texture repeat for the modulus, `step` for the axis: `%` and `if` cost more than a sample; a 4³
  two-level pass cost more too — measure first). Skipped when the source's direct light is under 2 % of the face's
  total (`WEBER`, Blackwell 1946) or under the sRGB black step 3e-4. A ball's visible share is a Gauss–Chebyshev
  quadrature of the vertical diameter (`HeatPass.ballSeen` = `heatBallSeen`, shares 0, ¼, ¾, 1): one ray to the middle
  blacked a ball whose top showed over a hill.
- Shadow rays run at half resolution (`fx_heat_shadow`, RGBA16F visibility codes plus scene distance); the light pass
  takes the nearest-distance sample of four, so an edge never takes the background's visibility. Full-frame shadow
  rays at a night Grad salvo: 2.7–3.3 ms GPU, 0.27 without.
- Loops over sources end at how many there are (`HeatCount`), never at a constant: a fixed end the compiler writes out source by source, two and three times the
  code, past the 32 KB a card's instruction cache holds (`tools/amd_shader_check.py --only heat`).

## Shimmer
- Along hot-gas columns on their own axis (`HeatPass.Frame.hot`/`plume` upward, `exhaust` along a jet): Kolmogorov
  arrival angle (`hazeAngle`), the eye averages fast eddies (`hazeSeen`); shift in arc-minutes, not pixels (`resolve`,
  presentation: true sub-pixel shifts are unseen). Pattern carried by flow with two layers half a cycle apart on level
  time (`HeatClock`; float time shifted by place tears jets to grain). Replicas `haze*` in `fx_heat.fsh` (`HazeGlslTest`), visibility `HazeTest`.
- Nuclear front (`client/nuclear/NukeHeat`, up to two spheres `HeatPass.Frame.front`): Rankine–Hugoniot and
  Gladstone–Dale index jump, Dawson path, deflection averaged over the pixel (a tangent ray has infinite slope: sparks),
  ≤ √(2δn) per crossing (`nuclear/model/ShockOptics`, replica `front*`, `ShockOpticsGlslTest`). Air burst uses the free
  wave (`HobBlast.freeAirPsi`), ground Mach region the stem (`Detonation.overpressureKpa`, an upper estimate). Shifts
  under `SHIFT_MIN` are not taken and unshifted pixels copied by `texelFetch` (else idle nuclear frames blur).
- Firestorm air (`HeatPass.Frame.storm`): own RG16F (f, f²) map copy, `stormShift` marching the hot layer (≤ 8 cells,
  4 taps a step: a wide read skips fireless steps; llvmpipe's anisotropic read is a point sample), Heskestad plume (`storm*` = `FirePlume`) at share mean(f²)/mean(f); ⚠ height from ground zero's
  ground. `tools/heat_shimmer_gl.py`.
- Conventional fronts use the same `front` (`FarBlasts.front`, `nuclear/model/ChemicalFront` table per charge while
  beyond the fireball, thickness `DECAY_SHARE` × t₊·U). Sound and body shove take arrival from the same table
  (`BlastEffects.Timeline.arrivalTicks`): near the charge the front outruns sound.

## Cost
- The pass runs only where it can move a display channel by half an 8-bit step at the most sensitive pixel
  (`HeatArea`: balls and jets by their light, hot gas and conventional fronts by volume), in screen rectangles of those
  spheres, shifts clamped to `SHIFT_REACH` 32 px; a nuclear front takes the whole screen; nothing on screen, no pass
  (full screen costs 0.94 ms at 2560×1600). `HeatAreaTest` checks no sub-threshold pixel changes and every lit pixel is
  inside. Time: layer line `heat pass`.
