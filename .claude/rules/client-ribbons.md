---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/far/SmokeRibbons.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/SmokeRibbons*"
  - "mod/src/test/java/ua/zentix/incoming/client/far/Veil*"
  - "mod/src/test/java/ua/zentix/incoming/client/far/SmokeVeil*"
  - "mod/src/test/java/ua/zentix/incoming/client/far/EyeInSmokeTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/SmokePipelineTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/SmokeRaid.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/PlumeContinuityTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/Ribbon*"
  - "mod/src/test/java/ua/zentix/incoming/client/far/GradRibbonTest.java"
  - "mod/src/main/java/ua/zentix/incoming/client/far/FarSprites.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/FarSpritesTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/layer/VeilGlslTest.java"
---

# Smoke ribbons and the veil

`far/SmokeRibbons`: the frame's ribbon pieces (flight trails, thin smoke) and the veil around the eye. A trail is thinner than a cell
of the matter engine; all other smoke is the engine's (`matter.md`). Thin sources: `client-smoke.md`; trails: `client-plume.md`.

A node's shape comes from one call for the whole end (`RibbonNoise.end`), its light from `StripJoint`, which keeps the last end's:
the next piece of the run starts there. Both are exact, without a tolerance (`StripLightTest`).

## Planning off the client thread
- `SmokeRibbons.flush` plans with a `Planner`: one daemon thread "Incoming Smoke", started by its first plan, drained
  and stopped by `SmokeRibbons.reset` on world exit and replay seek; `-Dincoming.smoke.inline=true` plans inline.
- The client thread fills one `Draw` (ribbon pieces, veil Gaussians), seals it into a `Recording` and hands it over;
  the other `Draw` plans the previous frame (fill, `fit`). Each frame draws the last completed plan, its ribbons
  re-anchored at the current eye; the veil is merged and laid on the client thread (`VEIL`). The plan lags one frame;
  an unfinished plan after `WAIT_NANOS` keeps the previous one drawn.
- A plan draws only across a small change of projection and eye (`Recording.fits`: 3 % pixel angle and half-diagonal,
  1 m): after a zoom or jump the frame is planned at once and drawn the same frame (a 4× zoom drew 121 screens of the
  old plan), waiting at most `ZOOM_WAIT_NANOS` on the client thread (a slower plan: no ribbons until it is done). At any other view the recording is measured on the current screen by the plan's fill law
  (`Recording.trim`: a 30° turn brings 20.2 screens of a 13.3-screen plan into view); over budget the most visible are
  kept in `fit`'s order; over by more than 1 − `FIT_FADE` the frame is replanned at once. Never draw a recording
  without `trim`.
- Camera vectors go into the filling `Draw` (`cameraBasis`), never one being planned, with no per-frame allocation.
  The planning `Draw` reads only its arrays and frozen inputs (`FarView` holds camera copies); a strip's terrain
  visibility is taken on the client thread when laid. No Level, chunk or BlockState access in planning.
  `SmokePipelineTest`: planned frame k + 1 draws exactly inline frame k on the smoke of 100 burning craters, also threaded; world
  exit mid-plan drains it.

## Veil
- The veil (`SmokeRibbons.Veil`, drawn by `FarSprites.veil`) holds the matter of ribbon pieces around the eye and of
  pieces the ribbon budget fades (`Draw.veilPiece`): 12×12 cells 2 blocks in front of the eye, at each vertex the depth
  along its ray through all veil Gaussians (`sightDepth`), linear between, noise at half a step at the output of
  `fx.fsh` (a smooth veil steps in 8 bits). At most `VEIL_MAX` Gaussians (~0.3 ms CPU); more merge near ones by the same
  law (direction through the cube's faces, octaves of distance and size, mean colour of the visible).
- Coarsening keeps the previous level until the finer one has 20 % headroom under the cap: a 0.5° yaw at the boundary
  adds or drops a whole merge pass, a transmittance jump. Budget or world reset and an empty frame clear this.
- Where the matter lies along the ray (`Veil.split`; `fx.fsh` `veilBefore`, vertex mode `FxQuads.VEIL`): the world at
  view-axis distance x takes (1 − e^(−τ(x)))/(1 − e^(−τ)) of the vertex's opacity. Matter is two parts, each even over
  a segment: around the eye from 0 with the eye's extinction as density (`eyeSigma` × share), and ahead over its middle
  ± √3 spread (`sightMoments`). Each Gaussian splits by how much of its depth its extinction at the eye explains
  (`INSIDE_FROM`…`INSIDE_TO`), per Gaussian, so order-free and continuous. Failed alternatives: a chain of segments
  joined to the eye jumps when a gap opens (0.1° turn: T 0.78 → 0.12); one profile per vertex cannot hold haze at the
  eye and a clump ahead; half-Gaussian parts leave a gap along a trail in the gaze.
- τ is the ray's true depth: the byte alpha carries at most −ln 0.001, the fog byte (the veil takes no Minecraft fog)
  the ratio beyond, log₁₀₀₀ (`Veil.deeper`); a capped τ squeezes the parts apart. Words: middle and width ahead in
  quarter metres (UV2, to 8 km: a budget clump at the edge of distant terrain keeps its place), near share in `Normal.z`, its extent in softness; `fx.vsh` turns them into each part's
  depth so a cell interpolates depths, not share × total (that put a wall mid-cell), and a vertex without a part does
  not pull it. `VeilGlslTest` ties the shader to the Java words.
- ⚠ Two even segments are the 6-numbers-per-vertex limit: a cloud centred at the eye (σ 5 m, depth 2) leaves a wall at
  6.25 m, T 0.137 against 0.206. Exact would be every Gaussian per pixel (`VeilRegressionTest`, `VeilSplitTest`).
  `SmokeRibbonsTest.veilFadesToTheWorld…` holds the share within 0.2 and world transmittance within 35 % where above
  0.05 (SAM trail, distant clump, thin haze, dense dust off its middle, haze with a clump ahead, eye at a cloud's edge,
  small cloud centred at the eye).
- The mesh lies at `SmokeRibbons.MESH_AT` (exempt from the near-plane fade); the hand (`SmokeRibbons.HAND` =
  `PALL_HAND`) takes no veil. The frame's depth cuts the mesh at 2 m: a surface crossing 2 m shows a hard edge and nearer
  walls lose the veil. A linear ramp from the mesh instead of the law lays the whole veil on everything past ~3 m.
  Without a scene depth texture the veil covers everything.
- Sort key: the matter's half-opacity depth (`Veil.depth`, alpha-weighted over all nodes), one key for all cells. A
  2 m key put veil matter over clumps nearer than it; a key per cell put neighbour cells on opposite sides of a clump
  (hard screen rectangles in smoke). Reordering preserves T, so a transmittance-only test misses it (`VeilDepthTest`: one key for all cells,
  near/far clump order, dense eye-local matter keeps its order).
- `EyeInSmokeTest`: a tube through the eye against ray-traced matter, without jumps. Inside a dense tube the haze is
  almost even by the law; it shows where denser (along the tube) and where it ends.
