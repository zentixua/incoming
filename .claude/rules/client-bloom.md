---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/FxBloom.java"
  - "mod/src/main/resources/assets/incoming/shaders/core/fx_bloom*"
  - "mod/src/main/resources/assets/incoming/shaders/include/bloom.glsl"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/layer/FxBloom*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/layer/FxQuadsGlow*"
---

# Bloom of the effects layer

Glow of fire, fireballs, flashes and torches: `fx/layer/FxBloom` (presentation; `glow`, at `AUTO` by `effects_quality`:
OFF none, LOW/MEDIUM FAST, HIGH FULL). The layer itself: `client-fx.md`.

## Pitfalls
- Not a second render target inside the layer (MRT cost +0.6–0.85 ms at 2560×1600: every smoke fragment blended two
  more targets). After the quads the same `fx` shader (`FxGlowPass`) redraws them from the farthest glowing one
  (`FxQuads.drawGlow`, same vertex buffer) at `FxBloom.glowLevel` over the whole frame (a scissor box let dust cut the
  halo in a rectangle). The start depth is the farthest glowing quad plus its half-size (`FxQuads.glowStart`: the
  fireball frame stands at the ball's front half; side sleeves at mid-ball were skipped).
- Writes emission (R11F_G11F_B10F) and the covered share in front (R8, `bloomCovers`) with the same blending: smoke in
  front of fire cuts its emission by its opacity. Behind-the-world is judged by `SceneDepth` distance (no hardware
  depth); soft edge, veil and fog as the colour (`FxBloomTest.glowIsCutLikeTheColour`).
- What glows is the vertex `Emit` byte (own format element under `VertexFormatElement.findNextId()`, as in Iris;
  `FxQuads.emission`, layout `FxBloom.SKIP`/`EMITTER`/`SPOT`): shown light × clipped overexposure. Fire frames take the
  model ball's brightness against the frame (`FarBlasts`: b·exposure / fireLightAt^2.2; the shown value was 10× too
  weak), capped at the film curve's white point 7.24. Eye halos, smoke and models emit 0.
- A quad about three pixels across the pass flickers on pixel centres: it enters as spots (`FxBloom.spots`, `far/glow`
  formula, half-size 3 px, up to 8, energy within 1 % at any shift, `spotKeepsItsEnergyWhereverItFalls`) with energy
  from the sheet's mean light (`FxAtlas.means`); the quad itself is `SKIP`. Spot light and cover live in the 16 bits of
  `UV2`, logarithmic (`FxBloom.magnitude`), tint in the colour (a colour byte zeroed 0.09 px sources and gave 187 % at
  0.10; `FxQuadsGlowTest`).
- The halo is air scatter around the source; eye glare and veil are separate quads (`FarSprites.glare`).
- The halo passes only the share not covered in front (`bloomThrough`); none on the glowing quad itself (it lit folds
  and soot into "soap"). Smoke nearer than the farthest glowing quad cuts the halo by its opacity
  (`smokeInFrontAbsorbsTheHalo`). ⚠ No halo depth per pixel: smoke between two fires also cuts the near one's halo.
- Pyramid: Jimenez 2014 13-tap downsample, levels gathered in one B-spline pass (`fx_bloom_gather`), levels 2–8 at
  1080 p, one octave deeper above (`FxBloom.first`); equal weights, 1/r² (CIE eye scatter), share 0.12 with one
  normalization (a second division gave 0.017, `chainGivesTheShareOfTheEnergy`); curve 1 − e^(−x), dithered output
  (8-bit rings). Never `glGenerateMipmap` instead of the downsample: deep levels snap to their grid and a moving halo
  jumps several-fold. Level samples by `gl_FragCoord` (texture-size midpoints stretch odd sides ~20 %). Own full-frame
  triangle and vertex array, then `BufferUploader.invalidate()`.
- Cost is the chain of small dependent passes, not pixels: trust part timings only on `LayerTimes` drain frames, the
  whole only by A/B of the layer (line `bloom`). `BloomPicture.halo` is the CPU replica the test uses. The nuclear ball
  (`NukePass`) does not glow here.
