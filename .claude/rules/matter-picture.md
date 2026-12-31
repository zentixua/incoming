---
paths:
  - "mod/matter/src/main/java/ua/zentix/matter/{Matter,MatterPicture,MatterDraw,MatterLay,MatterView,MatterSight}.java"
  - "mod/matter/src/main/resources/assets/matter/shaders/**"
  - "mod/src/main/java/ua/zentix/incoming/client/matter/MatterPass.java"
  - "mod/src/main/java/ua/zentix/incoming/client/matter/source/**"
  - "tools/matter_lab/registers.py"
---

# The picture of matter

The engine: `matter.md`. Design: `docs/design/matter/picture.md`. Trials of a look and the register count: skill `smoke-lab`.

- The pictures of a view are 41 bytes a pixel of the frame, 170 MB at 2560×1600, and a window drawn by hand has a new size every frame: they follow the size by `Resting` (the first change at once, of a run
  only the size that stands), and till then the last picture is laid over the whole frame (`MatterLay`) while its shape is within 5 %. Who reads them does so by places on the screen, never by the frame's pixels. Check: `tools/gl_calls/run.sh`.
- `march.csh` runs its loop for every pixel in every scene: a value kept through it costs registers, so all rays, used or not (the night's
  colours alone took 128 to 144 on AMD's compiler). What only some frames need is a program of its own (`NIGHT`).
  Cards work on fewer rays at once past certain counts: with 144, on an RTX 4060, any one of three pieces of the loop taken out gave the same 1.7 of 6.2 ms, two no more; with 112 the
  loop as it is takes 4.7 (96 now). Look at the count first: `tools/matter_lab/registers.py march` (AMD's compiler; NVIDIA's driver tells none; `march:NOFOLD` with switches) names it and what is live at
  the fullest place. Compilers move what does not change in a loop out of it and keep it: a value from uniforms alone comes ready as one, a packing they can see through is undone, and what holds for a brick is read once and kept, unless its index seems to change (`NIL`).
- Strokes, hair or combs in the detail: the place in the noise is no even copy of the place in the gas. A parcel has its piece as one body (`parcel.glsl`), but for the share of the height that a great cloud draws out (`long_`, drawn.glsl), so look there or at
  borders where two parcels meet. Copies of a parcel on one level must be the same to the last bit: move them only by whole steps of the lattice and by numbers all copies share. `StrikeLab view … detail=0` tells the detail from the matter.
- Matter is lit by `Daylight` (sun and sky parted by the air), never by the frame's sky colour; dust albedos come from `Dust.red`/`blue`, never from
  `fx.smoke.Matter.r`/`b`, which are screen colours. Either mistake turns clouds violet.
- Whatever draws after the engine at a distance asks it how much matter is in front (`matter_front.glsl`, `Matter.seen`, `MatterPass.bindFront`).
  It divides the picture by `keptBefore` (`front.glsl`).
- What a view keeps between frames is its `MatterView`; a camera feed has its own (`Matter.Frame.own` false) and never steps the engine.
- A great wave's dust is thinner in the fine cells round the eye than on the same ground in wide ones, and a place there clears and is covered again: `docs/design/matter/village-dust.md`.
