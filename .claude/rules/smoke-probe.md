---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/probe/**"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/ProbePass.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/ProbeSeeds.java"
  - "mod/src/main/resources/assets/incoming/shaders/probe/**"
  - "mod/src/main/resources/data/incoming/tags/block/gas_*.json"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/probe/**"
---
# Smoke matter probe (`client/fx/probe`)

Design, sources and gates: `docs/design/smoke-matter.md`. Off unless `-Dincoming.smokeProbe=true`
(`SmokeProbe.ON`); with it off every hook (`SmokeGrid`, `FarBlasts`, `FxLayer`) returns before doing anything, and the
game must stay identical to main.

## Pitfalls
- The ledger's state is a pure function of (seed, motion age): no input may depend on the observer (eye, loaded
  chunks, stability from the player's surroundings, frame rate). Wind is the server-synced profile at neutral
  stability; the floor is the strike's server-measured surface. Strikes never interact (that is what makes seek and
  late join exact: `PuffLedgerTest`). Splitting and merging conserve extinction and second moments; a new removal
  rule needs a conservation test.
- The guided phase (0-60 s) is the cloud model's clumps with the matter `FarBlasts` emit draws (`ProbeSeeds.sample`):
  a change to that emit's presentation shares (`seenSoot`, `HEATLESS_FINE`, `SKIRT_FINE`, albedos) changes the sample
  in the same PR, or the probe and the young cloud (probe off) draw different matter (`ProbeSeedsTest`). Samples use
  the model only on the client thread with the probe's own `GroundDust` clump paths (`swapPaths`: sampling ahead must
  not rebuild the frame's paths); the model's own terrain reads are its observer dependence, as the young cloud's.
- One method from birth (`smoke-matter.md` section 7): with the renderer drawing, a strike's cloud smoke and dust are
  the probe's from the blast and the young cloud draws none of them (`SmokeProbe.keep`); the only switch is by distance
  (`ProbePass.clipShare`, a smooth matter split at the outer clipmap level's edge and splat cap,
  `ProbeGridTest.distanceSwitchHasNoStep`). Never add an age switch or a second model for early seconds: the guide
  samples them densely (`Guide.step`). The cap's smoke under the glowing ball follows the young cloud's glow law
  (`capSmoke`).
- The light is the young cloud's law (`probeLight` in `common.glsl`; `probeDiffuse` is `pallDiffuse` renamed,
  `ProbeShaderTest`): change the hero's light law and the probe's together, or the crossfade changes brightness.
- A strike's cap layers (`PuffLedger.KIND` CAP) draw together with the young cloud's cap kernel (`ProbePass.collect`
  joint moments, `common.glsl` probeCapProfile and probeCapD, `ProbeMath.CAP_*` and `capDistance` = `HeroShape`'s
  `BALL_SIGMAS`, `EDGE`, `LOBES`, `RING`, `DOME_*`, `capDistance`, `ProbeSeedsTest`); stem clumps take the hero's stem
  top fade (`ProbePass.stemFade`). Change the hero's cap shape, profile, billow law or stem fade and the probe's
  together; a new kind of puff states whether it joins the cap.
- The march writes display values through the frame's air (`pallShown`, `pallAir`, `pallAirLightOf` copied verbatim,
  `ProbeShaderTest`): change the young cloud's composite and the probe's together.
- Billows are per puff (`probeBillow` in the fill and froxels, the young cloud's matter-row erosion), riding with the
  puff at its own `PuffLedger.NOISE` phase and divided by the erosion's mean keep (`ProbeMath.keepBall`, `keepDisc`):
  a new noise or erosion changes the keep in the same change (`ProbeMathTest`, `core_gl_check`), or puffs lose or gain
  extinction. Never add screen- or eye-anchored noise (a 128 m tile scaled about the eye slid with the camera).
- Free puffs keep the young cloud's laws through its guide (`CloudModel.shown` thinning, the thermal's height): a change
  to the cloud's thinning or rise reaches the puffs by itself; a new free-phase law needs the same comparison with the
  model (`ProbeSeedsTest.freedPuffsFollowTheYoungCloudsThinningAndRise`).
- The ledger runs only on its worker thread; the render thread reads published snapshots. GL objects and `Level`
  reads stay on the render thread (`GasCells` reads chunk sections there within its budget; `Rooms` gets a copy).
- Probe shaders are raw GL programs (`ProbePass`), not Veil or `ShaderInstance`: globals start with a value
  (`client-fx.md`), and the GLSL math mirrors `ProbeMath` (erf, ray integrals): change both and run
  `uv run docs/design/smoke-matter/core_gl_check.py` (llvmpipe, EGL surfaceless).
- 3D textures bind on units 10-14 through raw GL and are unbound after the pass: `GlStateManager` tracks only 2D.
  Float 3D textures are created with a null buffer and cleared through an FBO (a sized zero buffer is wrong for half
  floats).
- Clipmap footprints are 4 sigma (3 sigma lost 0.7 % of the mass); the CPU slab range and `ProbePass.fillCells`
  (the splat cap's cost) must match `fill.vsh`.
- GPU times use `GL_TIMESTAMP` pairs read back a few frames late, never `GL_TIME_ELAPSED` or a sync readback.
