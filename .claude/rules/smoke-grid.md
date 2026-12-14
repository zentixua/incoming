---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/grid/**"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/GridPass.java"
  - "mod/src/main/resources/assets/incoming/shaders/grid/**"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/grid/**"
---
# Smoke probe P1, the matter grid (`client/fx/grid`)

Experiment, never merged to main. Design and gate numbers: `docs/design/smoke-grid-probe.md`. Off unless
`-Dincoming.smokeGrid=true` (`GridProbe.ON`; with `incoming.smokeProbe` also on, the matter probe runs instead); off,
every hook (`FarBlasts`, `SmokeGrid`, `FxLayer`) returns before doing anything.

## Pitfalls
- `MatterGrid` is the reference the GPU mirrors line for line: `faceFlux` = `transport.comp` `faceFlux`, `StrikeFlow` =
  `flow.glsl` `flowAxis`/`mixAt`, `MatterGrid.deposit` = `deposit.comp`, `coarser` = `coarsen.comp`. Change both. The
  GPU rounds with a 32-bit hash (no 64-bit integers in GL 4.3), not bit-exact with the CPU; both are unbiased.
- Sub-steps (`MatterGrid.subStepsOf`) bound three things: Courant number by `COURANT` (whole cells are exact), the
  within-cell Courant plus diffusion number by `CFL` together (each alone in bounds went unstable: mass grew 30x in 2 s
  when Courant 0.65 met diffusion 0.9), and the flow's own-axis strain by `STRAIN`. A new flow states `maxStrain`.
- The apron (`APRON`) and margin (`MARGIN`) follow `COURANT`; `transport.comp` hard-codes `A = 6` and the Courant cap 4.
- Brick allocation runs on the CPU from flags the GPU writes each pass (bit 0 matter, bits 1-6 faces within `MARGIN`,
  bits 7-12 within the allocation margin); `GridProbe.refresh` reads them back synchronously once a step. Matter that
  leaves into a brick not allocated is lost and counted (`lost` in the stats line): a nonzero `lost` means the margin is
  short. A full pool coarsens the strike early (`forcedCoarsen`), never drops matter silently.
- Strikes never interact: one grid per strike, its own cell size, all in one pool (`GridGpu.SLOTS`). The march draws the
  nearest `GridPass.MAX_GRIDS`.
- Flags buffers rotate per strike (`Live.rot`); a pass zeroes its own slots' output flags behind a barrier, so strikes
  sharing the buffers never clear each other's.
- The local wind among blocks (`ProjectedWind` with zones) is solved once per strike on the worker from a copy of the
  blocks; the GPU reads it as a MAC texture (low faces, zone K, -1 solid). Only the wind is projected; the strike's
  divergent outflow turns up a blocked face (`StrikeFlow.deflectAt`).
- GPU objects and `Level` reads stay on the render thread; compute state (images, storage buffers, unit 9) is unbound
  or left to raw GL only; `GridPass` restores what `GlStateManager` tracks.
- Gates: `INCOMING_GRID_GATES=1 ./gradlew test --tests '*grid.GridGatesTest*'` (minutes each; gate 4 over an hour to
  10 s, `INCOMING_GRID_LOG` writes its per-second lines as it goes).
- Handoff: the young cloud keeps the strike while its ball or gas glows (`CloudModel.ballRadius`, `glowShare`,
  `GridProbe.keep`); only grids the march took (`GridProbe.marched`) take the cloud, so a strike past
  `GridPass.MAX_GRIDS` stays the young cloud's. `keep` and the march's drawn share must add to one.
- Any texture upload here resets the unpack state first (the light map leaves `UNPACK_ROW_LENGTH` set every tick:
  the local wind came out scrambled).
- The pool is fp16: every transport pass rounds stochastically (`Round`, hashed by step and pass); a nearest store
  rounds slow settling and weak diffusion away.
- A grid that falls behind its clock fast-forwards coarser and stays coarse: sandbox frames of P1 need frames at most
  `Sandbox.PACE_LEAD` apart from the first second (the world is stepped with the frames only then); an unpaced stretch
  on llvmpipe left a missile's grid at 16 m cells by 6 s.
