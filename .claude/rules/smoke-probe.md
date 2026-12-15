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
- With thermal samples (`Guide.flows()`) the cloud's own clumps are left out and its matter moves as `FLOW` puffs by
  `FlowField` (`docs/design/smoke-probe-p2/one-flow.md`, "As built"). Along the axis the stem's rise must never slow
  toward the ball and the ball's rear pole must take matter in (`FlowFieldTest`): either broken piles the stem into one
  lump under the cap. The flow phase is still a pure function of motion age (`ProbeSeedsTest` flowing rewind).
- One method from birth (`smoke-matter.md` section 7): with the renderer drawing, a strike's cloud smoke and dust are
  the probe's from the blast and the young cloud draws none of them (`SmokeProbe.keep`); never add an age or distance
  switch or a second model for early seconds: the guide samples them densely (`Guide.step`). The cap's smoke under the
  glowing ball follows the young cloud's glow law (`capSmoke`).
- The light is the young cloud's law (`probeLight` in `common.glsl`; `probeDiffuse` is `pallDiffuse` renamed,
  `ProbeShaderTest`): change the hero's light law and the probe's together, or the crossfade changes brightness. Its
  four depths come from the light sweeps (`sweep.csh`, `SweepGrid`: one grid along the sun, one along the vertical,
  swept once a build since the bricks change only then) plus the sample's billows against the smooth matter.
- A strike's cap layers (`PuffLedger.KIND` CAP) join into one instance on the worker (`Bricks.joinCaps`, joint moments)
  drawn by the young cloud's cap kernel in the splat (`common.glsl` probeCapProfile and probeCapD, `ProbeMath.CAP_*`
  and `capDistance` = `HeroShape`'s `BALL_SIGMAS`, `EDGE`, `LOBES`, `RING`, `DOME_*`, `capDistance`; domes from the
  brick noise's B channel, matter divided by `BrickNoise.capKeep`), one level finer (`Bricks.CAP_FINER`); stem clumps
  take the hero's stem top fade (`ProbePass.stemFade`). Change the hero's cap shape, profile or stem fade and the
  probe's together; a new kind of puff states whether it joins the cap.
- The march writes display values through the frame's air (`pallShown`, `pallAir`, `pallAirLightOf` copied verbatim,
  `ProbeShaderTest`): change the young cloud's composite and the probe's together.
- Billows are the march's erosion of the bricks' smooth matter by its own profile (atlas .w: the puffs' density over
  their peaks) with `BrickNoise` octaves anchored to the matter's cell in the world and riding with the wind's drift;
  the factor `BrickNoise.factor` keeps each sample's mean transmittance over its path (`BrickNoiseTest`): a new noise
  or erosion recomputes the table in the same change, or matter is lost or gained. Never add screen- or eye-anchored
  noise (a tile scaled about the eye slid with the camera). The summed octaves are stretched to span the cut
  (`BrickNoise.CONTRAST`; they spanned 0.39-0.62, so the cut held a hard silhouette over a flat interior: the "lump") and
  the cut is soft (`SOFT` 0.35: a hard cut amplified sparse survivors into dark beads, and at 0.2 near edges stayed
  grainy; that grain is the erosion's, not sampling noise: history length and spatial filtering left it unchanged); each octave fades once its finest
  detail (a quarter of its wavelength) is under the pixel (a coarser fade drew a checker on a near cap).
- Noise cell σ/8 (`ProbePass.scale`, `NOISE_SIGMAS`: octaves 4σ, 2σ, σ/2, σ/8, the hero's 4σ tile); at a cell of σ/2 the
  octaves were 2σ-16σ and every puff drew as a smooth ball. The march picks one of the two whole octaves around the
  scale per sample: a fractional scale slid the pattern as a puff grew.
- Light depths: the sweeps are read past the near path (~0.34σ, as the young cloud's envelope depth starts 0.15 cap
  radii from the point) and at least past their own smear (`SweepGrid.bias`: the read level's cell, 16 m over several
  strikes, or a cell along the light); the near path takes the sample's own billowed matter, at most one free path
  (`own` in `march.fsh`). Read at the point, a dense cap's lit face lay in its own smooth matter and drew black; the
  billows' shadow over 8σ of K-amplified specks drew dark hard rims and a dark lump under the cap. With the sun high a
  dense cap's underside stays dark, as the young cloud's. Limit: for flat puffs the near path along the vertical can
  pass most of a thin layer.
- Every random choice per sample (noise octave and phase, the sweeps' one-cell dither) comes from `rnd` (pixel, frame,
  sample), never from the ray's jitter, which places the sample: a choice from it is a function of the depth and drew
  rings around the eye. History about 16 frames (`ProbePass.BLEND`): at six the step shells stayed as rings.
- Reads move by their brick's drift since the build, and a moved read with no brick at its level reads the coarser one:
  an empty read opened a gap of the drift's width along brick faces, drawn edge-on as a bright vertical line
  (`ProbeShaderTest`). A drift grid read per sample (continuous across bricks) cost 1-2 reads a sample and the line was
  gone without it.
- A family's brick search starts at the pixel's read level (level 0 at 90 m) and climbs to the first brick: a found brick
  with no finer brick under it (`brickMeta` .w, its finest level, equals its own) answers every place in it without a new
  search, exactly, since every brick holds its ancestors to the top. Without it each 16-32 m step through old smoke climbed
  five levels per shape (9 reads a sample at 90 m against the 7.5 gate). The billows' own shadow toward the sun skips its
  noise fetch where that path is thin (`OWN_SUN_THIN`, optical depth 0.1: their mean, factor 1).
- Fire plumes (`FireSmoke`, kind `FIRE`) are probe matter laid on the plume's own law each build (`ProbePlumes`: puffs
  along the axis at 0.8σ, extinction per metre of path kept, `ProbePlumesTest`); `SmokeProbe.keepPlume` hands a plume
  from the young cloud's rows to the probe only while the published snapshot holds it, so no plume draws twice or never.
- Open look limits (near views, seen at doubled contrast): faint arcs and straight-edged facets in a sunlit dense stem
  come from the sun sweep's light (gone without it, unchanged by blurring or dithering the sweep, by brick level, step
  size, drift or erosion); cause not found.
- The march steps finer matter again at its own size (`kMatter`, when the step is over four of its cells): a 45 m step
  through a 10 m Grad cap drew it faint and grainy.
- Free puffs keep the young cloud's laws through its guide (`CloudModel.shown` thinning, the thermal's height): a change
  to the cloud's thinning or rise reaches the puffs by itself; a new free-phase law needs the same comparison with the
  model (`ProbeSeedsTest.freedPuffsFollowTheYoungCloudsThinningAndRise`).
- The ledger runs only on its worker thread; the render thread reads published snapshots. GL objects and `Level`
  reads stay on the render thread (`GasCells` reads chunk sections there within its budget; `Rooms` gets a copy).
- Probe shaders are raw GL programs (`ProbePass`), not Veil or `ShaderInstance`: globals start with a value
  (`client-fx.md`), and the GLSL math mirrors `ProbeMath` (erf, ray integrals). Compute passes (`splat.csh`, `sweep.csh`)
  are outside `amd_shader_check.py`'s pairs; the fragment programs are checked there.
- 3D textures bind on units 8-15 through raw GL and are unbound after the pass: `GlStateManager` tracks only 2D.
  Float 3D textures are created with `glTexStorage3D` and written by compute (a sized zero buffer is wrong for half
  floats).
- Bricks: cells 0.5·2^L m, 8³ cells plus a one-cell apron, a puff at the level of its size (`Bricks.REACH` sigma
  footprints); the splat runs finest level first, so a coarser brick restricts its children: the march reads any level.
  Flat bricks are 16 times wider than tall, for puffs at least its cube root as wide as tall (`FLAT_FROM`): at 4 a
  young strike's thin wave dust took nine tenths of its bricks and ten strikes filled the atlas. Builds take the last
  frame's eye (`Bricks.View`): no puff is built finer than the march reads at its nearest point, and over the atlas the
  bias coarsens by the footprint, so a raid's far matter goes coarse first (a global bias coarsened the near smoke as
  much, `BricksTest`). A strike's bricks do not shrink with distance until its puffs are under the pixel: a raid of 300
  strikes within 1.5 km still needs bias 5-6 (far puffs 3-4 levels over their own, near ones about one).
- GPU times use `GL_TIMESTAMP` pairs read back a few frames late, never `GL_TIME_ELAPSED` or a sync readback.
