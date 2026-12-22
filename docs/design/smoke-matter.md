# Smoke and dust as matter: design and the probe (stages 1-2)

Status: agreed design v3 (Artem, 13.12.2026), interim; this document maps it onto the published architecture and
fixes what the probe builds. The probe sits behind the client switch `-Dincoming.smokeProbe=true` (default off: the
game is exactly main) on branch `claude/smoke-probe-core`, never merged. After the probe Artem decides yes or no.
The player-facing text of the design (Russian) is the lead's Appendix A; the review that shaped it is review-2
(project files `reports/smoke-design-1213`). This document is the engineering contract.

## 1. The model in one paragraph

Lagrangian puffs are the only time-integrated state. Everything a frame draws is a pure function of
(puffs, blocks now, time): a near-eye clipmap of low-frequency mass (1/2/4 m cells, +-64/128/256 m) filled on the GPU,
block-resolution gas occupancy and closed-form box-model rooms, a camera froxel volume for puffs beyond the clipmap
with exact per-slice integrals, and a closed-form ground-bound haze for the widest puffs. One march reads all of them
with one light model and one temporal resolve. The young cloud of a conventional strike stays the shaped volume it is
today (with today's wall mask) and hands its matter to the puffs by resolvability over 2-5 s, conserving extinction.

## 2. Published architecture, layer by layer

| Layer | Published precedent | What we take | What we change and why |
|---|---|---|---|
| Puff ledger | HYSPLIT puff mode (Draxler and Hess 1998; Stein et al. 2015, BAMS): Gaussian puffs advected by the wind field, sigma growth by turbulence, horizontal split into four when sigma exceeds the met grid, merge of old coincident puffs | Gaussian puffs with separate sigma_h and sigma_v; split into four at (+-sigma/2, +-sigma/2) with child sigma = sigma*sqrt(3)/2 (second moments conserved exactly); merge by moments; per-bin dry deposition | No met grid: the split size is set by what the near grid resolves (24 m). Wind is the mod's world wind law (`util/Wind`), never a met field. Puffs of different strikes never interact (no cross-seed merge), so each strike's state is a function of its own seed and time |
| Gas occupancy | Counter-Strike 2 smoke fill (community reverse engineering: geometry-bounded flood fill on a voxel grid); rooms-and-portals topology (Wwise Spatial Audio rooms and portals) | Block faces that hold gas, found from collision faces plus block tags | Minecraft blocks are the voxels; no flood of matter, only topology |
| Rooms | NIST CFAST (zone model of compartments joined by vents; Peacock et al., NIST TN 1889) | One well-mixed zone per room, inflow through openings; indoor concentration = outdoor concentration at the openings convolved with exp(-t Q/V) | One zone, not two: the probe's matter is settled dust and cold smoke; the hot upper layer of a burning room is out of scope (fire is vanilla's). Exchange rate Q from single-sided wind ventilation (Warren and Parkins 1985: Q = 0.025 A U), est. |
| Near clipmap | GPU Gems 3 ch. 30 (Crane, Llamas, Tariq: fluid in a 3D texture, slices filled by rendering with `gl_Layer`); clipmaps (Tanner et al. 1998; Losasso and Hoppe 2004 geometry clipmaps) | Three nested levels of the same texel count; filled by rasterizing puff footprints into 3D texture slices with additive blending | Filled from scratch every frame (no persistent cells, so no second state and no toroidal update). The fill writes the exact cell average of each Gaussian (erf in x, y, z), never point samples |
| Far froxels | Wronski 2014 (AC4 volumetric fog), Hillaire 2015 (Frostbite: physically based unified volumetrics), UE4/5 Volumetric Fog | Camera-frustum volume, exponential depth slices, inject once per frame, march reads textures only | Injection stores optical depth per slice integrated exactly along the froxel's centre ray (erf along depth), not density at the slice centre: a 40 m cap in one 300 m deep slice keeps its depth (the 29.11 grid failure was this blur) |
| Haze | Closed-form height fog (Hillaire 2015; UE exponential height fog); Gaussian plume with ground reflection (Pasquill-Gifford, Turner workbook) | A ray integral of a Gaussian puff with its image below ground is an erf in closed form | Only the widest puffs (sigma_h >= 48 m, at most 32): noise-free, no steps, no flicker |
| Young cloud | Smolder (SIGGRAPH 2026, IO Interactive): baked volumes for young explosions | Today's shaped cloud (`HeroShape`, `CloudModel`) keeps drawing the first seconds | Hands over by resolvability, not age (section 7) |
| Temporal resolve | Karis 2014 (UE4 TAA), Hillaire 2015 (temporal reprojection of froxels) | Jittered march, reprojection with the previous view, neighbourhood clamp, history rejection by depth | History weight capped so a 180 degree turn is clean within 0.25 s (gate) |

## 3. State ownership and determinism

- **The ledger is the only state.** It lives on a client worker, steps at a fixed 0.25 s (5 ticks) on the
  conventional air's motion age M (`docs/design/time.md` 8.3 rule 2, `BlastTime`), and is seeded from server strike
  events (`S2C.Blast`, live and resent). Its inputs are observer-independent only: the world wind law at game time and
  height (`util/Wind.at(gameTime)`, neutral profile), time, and each strike's server-measured ground height
  (`S2C.Blast.surfaceY`). It never reads client chunks, loaded terrain or block collision.
- **Per-seed independence.** Puffs of one strike never interact with another strike's, so the state of seed s at time t
  is f(s, t). A late joiner, a Flashback seek or a player arriving later re-integrates each seed from its birth with
  the same arithmetic in the same order and gets bit-identical floats (`PuffLedgerTest.reintegrationIsBitIdentical`).
  Keyframes every 10 s (last 64 kept) serve the room history (section 6) and a backward step of a live track; a
  Flashback seek or world change resets the probe (a new generation: the worker drops seeds and snapshots of the old
  one) and the resent strikes re-integrate from their seeds.
- **Everything else is derived, never integrated:** clipmap and froxels from the current puffs; rooms from the blocks
  now; the room concentration in closed form from the ledger's keyframed history (section 6); haze from the current
  widest puffs. Nothing derived carries a value from one frame to the next except the screen-space temporal history,
  which is presentation and converges in 0.25 s.
- **Re-integration budget:** 300 strikes x 64 puffs x 10 minutes (2400 steps) = 46 M puff-steps, about 0.5-1 s on
  one core in Java, in one worker turn; the young cloud stays whole until the snapshot holds a strike's puffs and the
  renderer drew the frame (`SmokeProbe.keep`), so nothing fades into an empty sky meanwhile. Gate:
  seek and late join show the live picture within 0.5 s for the probe's slice scenes (tens of strikes).
- **Known simplification in the probe:** the ground under a puff is the strike's own server-measured surface (a plane
  per strike). The full design takes terrain at a fixed resolution from the server (the nuclear material tiles' 64 m
  cells already exist server-side); a puff drifting over a valley in the probe keeps its strike's floor.

## 4. Puff law (probe numbers)

Units: block = metre, seconds. Each puff: centre (x, y, z), sigma_h, sigma_v, extinction cross-section per bin
(m^2: soot, fine dust, coarse dust), age, rise speed, growth rates, billow phase, ground or cloud. Extinction is what the screen sees, so it is what the ledger
conserves; mass follows by the bins' mass extinction efficiencies.

| Term | Law | Number |
|---|---|---|
| Wind | `Wind.at(gameTime).at(h, alpha_D)` x direction | neutral D profile (the stability class needs historical rain and sun: not observer-independent on a seek) |
| Guided phase | from the blast (0 s) to t_e = min(60 s, model life): the puffs are the cloud model's clumps (below) | samples from 0 s, spaced a quarter of the age between 0.1 and 2 s (`Guide.step`), linear between |
| Rise | free: a cloud clump rises at its young cloud's thermal rise (`CloudModel.height` slope, carried in the guide every 2 s); ground dust and heavy puffs do not rise | a seed without a guide: w0 exp(-age / 20 s) (est.); a fixed decay leaves freed puffs far under the young cloud by 120 s |
| Thinning | free: each puff's matter keeps the young cloud's shown share (`CloudModel.shown`: the measured exp(-L u^n) thinning toward the visible end, cap law for cloud clumps, ground law for ground dust) | without it the puffs held twice the young cloud's extinction at 120 s (`ProbeSeedsTest.freedPuffsFollowTheYoungCloudsThinningAndRise`: extinction, height, spread within 5-10 % at 90 and 120 s; spread 16 % wide at 180 s, the free growth stays linear) |
| Spread | free: d sigma / dt per puff = its clump's growth over the last guided interval (the young cloud's own rate continues) | a puff without one: a_h 0.5 m/s, a_v 0.15 m/s (Gifford 1982, est.); sigma_v <= 400 m |
| Settling | per bin Stokes speed | soot 0, fine (10 um) 0.003 m/s, coarse (100 um) 0.30 m/s |
| Deposition | flux v_s C at the ground with the image puff: d m / dt = -m v_s 2 g(z0) | g = Gaussian density of the centre height above the floor |
| Floor | centre >= floor + 0 (ground reflection handles the rest) | strike surface |
| Split | sigma_h > 24 m and the seed has < 64 puffs: four children, sigma x sqrt(3)/2, offsets +-sigma/2 | moments conserved exactly |
| Merge | free age > 60 s and centres closer than half the smaller sigma (same bin family) | moments conserved (`PuffLedgerTest.mergeConservesExtinctionAndMoments`) |
| Budget | at t_e the clumps beyond 64 merge, nearest pairs of one family first (rounds of disjoint pairs); a seed at 64 puffs stops splitting | moments conserved (`ProbeSeedsTest.freedPuffsKeepTheirExtinction`) |
| End | centre horizontal column tau e / (2 pi sigma_h sigma_v) < 1e-4: removed; a split never makes children under ten times that | thinning, never a cut on screen |

Guided phase (`Guide`, `ProbeSeeds.sample`): a strike enters the ledger at the blast, as the cloud model's structure
(cap layers, stem, wave dust, crater skirt) from its first instant: every clump the model emits
(`CloudModel.blobs`) becomes a puff with the matter the young cloud draws (`FarBlasts` event emit): cap soot
`SOOT_K seenSoot`, the rest of the cap's soot as cap dust of the same extinction, `dustK` of its albedo for every
dust; heatless clumps on the strike's floor at `HEATLESS_FINE`; wave dust whole and the skirt at `SKIRT_FINE`, both
split 0.4 fine / 0.6 coarse (heavy puffs); the stem's tube pieces as Gaussians spaced by sigma, each with its soot
and dust. Water, condensation and the ejecta curtain stay with the young cloud's path and are never faded. Samples are
taken from 0 s, 0.1 s apart while the cloud is small and fast and a quarter of its age apart after (2 s at most: 45
samples to 60 s), on the client thread (the model is client-thread state; a sample 0.18-0.55 ms, 1.5 ms a tick, one sample
ahead of now, the most behind first) with the sampler's own ground-dust clump paths (`GroundDust.swapPaths`: sampling ahead of
the frames sent their paths back to the start at every sample); between samples a clump known in both moves linearly
(matched by slot and ordinal) and one known in only one fades linearly, so the drawn extinction never pops; a step at
a sample's age reads the interval ending there, whether or not a later sample exists yet. A sample is a pure function
of the model and the age (`CloudBuildTest` holds out-of-order queries) and re-integrates bit-identically
(`ProbeSeedsTest.guidedReintegrationIsBitIdenticalAndRewinds`). Limit: the model itself reads the client's terrain
(wave dust and skirt clumps follow `GroundDust` relief, ground cells from loaded chunks), so two players with
different chunks around the target get different guided puffs, as they get different young clouds today; the server
does not send that ground (a later stage). The worker waits for samples it does not have yet; a
strike more than half a second behind the clock is published as behind and draws nothing until it catches up. At t_e the
puffs become free (age 0, their clump's rise and growth) and follow the ledger's laws. Why 60 s: the conventional caps
still climb through the first minute (Grad 0.5 m/s at 60 s, Shahed-136 1.6 m/s); a free law from the apex (Grad
17 s) parted from the young cloud by 7-11 % column tau at 20 s (its own cap loses dust and grows 0.14 m/s, not 0.5).

## 5. Gas occupancy

Per block, three bits: gas cannot cross along X, Y, Z. A block blocks an axis when its collision shape covers the
full face projection along that axis (stone, glass, a closed door across a doorway, a full trapdoor flat), unless it
carries tag `incoming:gas_passes` (leaves, fences, walls of bars, carpets, scaffolding); tag `incoming:gas_holds`
forces all three (mods with odd collision). An open door, a fence gate open, an opening without glass pass. A block
blocking all three axes holds no matter (the march reads zero inside it). The window is block resolution, +-64 m
around the eye (the 1 m level), uploaded per 16^3 section like `Solids`; sections not yet read are open air (as
`OpenAir`), changed sections reread nearest first.

## 6. Rooms (box model, closed form)

- A block is **outdoors** when no gas-holding block lies above it in its column within the window (heightmap
  `MOTION_BLOCKING` first, then the column read). Air blocks not outdoors form **rooms**: face-connected components
  through faces gas can cross. Openings are the room faces shared with outdoor air; their count is the opening area A
  in m^2. A component touching the window edge or larger than 8192 blocks counts as outdoors (unknown is open, as
  `OpenAir`).
- Q = max(0.025 A U, 0.05 A) m^3/s (Warren and Parkins 1985 single-sided, est. floor 0.05 m/s), U the wind at the
  room's height; V = block count. Room rate k = Q / V.
- Indoor concentration C_in(t) = integral over tau of C_out(t - tau) k exp(-k tau), C_out the puff concentration at the
  openings' centroid. The ledger's keyframes give C_out at 2 s nodes back to 7 / k (at least 2 s, at most 600 s); the integral is
  exact for C_out piecewise linear between nodes. No room carries a value between frames: a room appearing (a wall
  broken, a late join) has the indoor concentration it would have had.
- A sealed room (A = 0: closed door, glass) has C_in = 0: the gate's tau < 0.02 across it. An open door: half the
  outdoor concentration after ln 2 / k (a 75 m^3 room, a 2 m^2 door, 5 m/s wind: 208 s).
- Rooms are found at block resolution in a +-32 x +-16 x +-32 window around the eye, recomputed on the worker every
  20 ticks from a copy of the occupancy flags (the probe's scenes; the design extends it to every clipmap level so a
  1-block door inside a 4 m cell still counts). The march reads room ids from an R8 texture over that window and the
  rooms' concentrations from a uniform table of 64.

## 7. One method from birth

- With the probe on and its renderer drawing, a conventional strike's smoke and dust (cap, stem, wave dust, skirt, ground
  dust) are drawn only by the probe, from the blast to the end: the young cloud's volume and matter rows are not drawn
  (`SmokeProbe.keep(id)` = 0, one sink wrapper in `FarBlasts` and the volume slot's share). The fireball and flash, flame,
  ejecta and solid debris, water, condensation and the curtain keep their own paths (other phenomena). A strike's fire
  plumes (`FireSmoke`, the crater fuel's smoke) are probe matter too, kind `FIRE`: each build lays puffs along the plume's
  own law (`ProbePlumes`: centres 0.8 sigma apart along its axis, the extinction per metre of path kept), and
  `SmokeProbe.keepPlume` takes a plume from the young cloud's rows only while the published snapshot holds it. A strike the
  puffs do not draw yet (its model pending, behind the clock, re-integrating after a seek) and a failed renderer keep
  the young cloud whole (keep 1): no strike is ever drawn by neither.
- The glowing ball is the fire body: it melts the cap's drawn smoke by its glow share (`SmokeProbe.capSmoke`, 1 -
  `CloudModel.glowShare(kelvin, sky)`, as the young cloud's volume does); the ledger's matter is kept.
- Each puff keeps one kernel and one law for its whole life. The only switch is by distance: the clipmap near, the
  froxels and the haze far, the same puffs. The clipmap draws a puff whole while its near edge (2 sigma) is within 40 m
  of the eye and hands it to the froxels over the next 30 m (`ProbePass.clipNear`): a clipmap cell is many pixels wide
  farther out (1 m is 9 px at 57 m; the cap drawn in 2 m cells at 90 m was a smooth blurred ball), a froxel about two
  pixels at any distance; puffs around the eye stay in the grid up to the splat cap. A puff leaving the outer clipmap level
  moves its matter to the far layers smoothly too (`ProbePass.clipShare`): whole deep inside, none where its 3 sigma box meets the level's edge (a band of 0.12
  of the extent, 61 m) or its fill reaches the splat cap (by its share of it); the rest draws in the froxels or the haze,
  which the march reads inside the clipmap span too. No step above 5 % of its matter for a metre's move or a 1 %
  growth (`ProbeGridTest.distanceSwitchHasNoStep`). Between clipmap levels a puff moves whole (both draw its exact
  extinction; the finer level draws more billow detail).
- Early seconds: the cloud is small and fast; the guide follows it at 0.1 s samples, and where the grid cannot resolve
  a puff the far layers' exact integrals (froxel footprint widening) draw it. A cap draws as its plateau only where its
  layer resolves it (`ProbePass.capResolved`: its radius 2.29 sigma_h over one cell of its layer none, over two whole),
  else as the joint Gaussian of the same moments (a sub-froxel plateau was caught or missed by whole columns).

## 8. The fill path: GL facts (re-checked 13.12)

The claim "GL 3.2 has no 3D targets" (`client-pall.md`) is wrong for rendering into slices:
- `glFramebufferTextureLayer` (core since GL 3.0) attaches one slice of a 3D texture as a colour attachment;
  `glFramebufferTexture` with `gl_Layer` from a geometry shader (core 3.2) attaches all slices layered. R16F, RG16F and
  RGBA16F are required colour-renderable formats since GL 3.0, with blending.
- Mesa llvmpipe 25.2 (cloud): GL 3.2 core context, RGBA16F/RG16F/R16F 3D textures, slice attachment complete, additive
  blending into slice 5 correct and slice 4 untouched (check script in the PR). `GL_MAX_TEXTURE_IMAGE_UNITS` 32.
- macOS (GL 4.1 core) and Intel (Windows GL 4.6, Mesa iris) support both entry points by conformance; the probe uses
  only `glFramebufferTextureLayer` (no geometry shader: Minecraft's shader loader has none, and a per-slice draw is
  enough). Real Intel, AMD and macOS runs: "Needs the laptop / hardware" in the probe report.
- Sampler packing: the probe has its own programs, not the pall composite (which is at 15-16 of GL's 16). The march
  binds 7: the three clipmap levels in one RG16F texture stacked along z (128 x 128 x 3 x 130 with one guard slice per
  side), froxels RGBA16F, occupancy R8, room ids R8, scene depth (6; jitter is interleaved gradient
  noise, no texture). Resolve binds 3 (current, stats, history), the composite 1.

## 9. Renderer

- **Clipmap fill.** Each level's 128 z-slices take one instanced draw of the puffs assigned to that level whose 4 sigma
  footprint crosses the slice (puffs bucketed by 16-slice slabs on the CPU over 4 sigma plus a cell; one VBO per frame;
  a 3 sigma footprint lost 0.7 % of the mass, 4 sigma loses none at half precision). A puff goes to the finest level
  whose box holds its 3 sigma box and where its 4 sigma footprint touches no more cells than a ball of 8 cells' sigma;
  else to froxels (splat-size cap on the fill's cost: a 300 strike raid's old puffs never dominate the fill, while a flat
  ground-dust ring of sigma_h 40 m, sigma_v 1.2 m costs a tenth of that ball and stays in the grid with its walls and rooms;
  read back from 4 m cells it draws about 2.4 m sigma tall, where the froxels drew it thinner within ~250 m). The fragment writes the cell average: product of three erf
  differences, times the puff's billows at the cell's centre (below). Channels: R extinction (1/m), G soot extinction.
- **Billows.** Each puff draws as the young cloud draws its matter rows (`hero.glsl` `matterAt`): its Gaussian
  profile eroded by noise (Schneider 2015 remap, erosion 0.5), the noise tile 4 sigma (about eight billows across a
  cap) riding with the puff at its own phase (`PuffLedger.NOISE`, fixed for life: a guided clump's from its key and
  the strike's place; split children and merges keep or offset theirs), divided by the erosion's mean keep over a
  ball (`ProbeMath.keepBall`, 0.36 for the probe's noise), so the eroded puff carries its extinction (`core_gl_check`:
  sixteen clumps 1594 vs 1599 m^2; `ProbeMathTest` within 3 % at any phase). Billows fade in from 1.5 to 3 cells per
  sigma; below that the cell mean stays exact. The froxels erode at the ray's densest point with the disc keep
  (`keepDisc`): a column's profile across the screen is the eroded two-dimensional Gaussian (1.7 % under the smooth
  sum in `core_gl_check`). Smooth Gaussians with a coarse shared detail noise draw a blurred ball.
- **The cap kernel.** A strike's cap layers (`PuffLedger.KIND` CAP, the young cloud's `SLOT_CAP` clumps; kinds never
  join) draw together each frame as the young cloud draws its cap (`HeroShape`, `hero.glsl` `heroCapProfile`,
  `heroCapD`): one plateau of radii 2.29 times the layers' joint sigmas (own sigma squared plus the spread of their
  centres per axis: the same second moment), shaped as a ring of radius 0.5 times the torus share under a dome, the
  share the young cloud's own roll-up (`HeroShape.capTorus`, 0.8 once rolled), edge band 0.05, its edge shifted in and
  out by dome noise of amplitude 0.32 cap radii (two domes per cap radius plus a half-weight octave, riding with the cap
  at its first layer's phase). Its matter is per unit cap volume (`ProbeMath.capVolume`), divided by the shift's mean
  keep (`ProbeMath.capKeep`: cells and froxels shift each point, keeping a distance's mean over the shift). The cells
  take the kernel's mean over eight sub-cell points; the froxels sixteen samples along the ray in each slice, with the
  young cloud's fine octave (0.2) while a froxel resolves a 32nd of the cap, lit by eight-sample depths toward and
  across the sun from the matter's centre on the ray (one shift per ray drew a smooth hard outline, and light taken
  nearest the centre fell in the ring's hollow and lit the underside). A cap is never
  haze. Measured on the Grad ledger at 20 s, the layers' own Gaussians drew the cap 0.73 as wide as 3.15.2 and stacked
  it as a tall column over the stem; a plateau on each layer alone widens it only 1.10x (the width is the layers'
  spread).
- **The stem's top.** Stem clumps (`PuffLedger.KIND` CLOUD) keep the Gaussian kernel and its erosion, drawn with the
  young cloud's stem top fade (`hero.glsl`: 1 - smoothstep(0.85, 1, h) along the stem) by their centre's share of the
  strike's stem clump span (`ProbePass.stemFade`, presentation, as the young cloud). Without it the stem joined the cap
  in one dark column where 3.15.2 shows a gap under the cap. Wave dust and ground puffs keep the Gaussian kernel.
- **Froxels.** 512 x 288 x 64 (a 2.4 m column at 500 m in a 70 degree view: the Grad cap, sigma 3.8 m at 12 s, is
  1.56 of them), depth slices exponential from 1 m to 4096 m (Frostbite's distribution). Each slice takes
  the puffs not in the clipmap and not in the haze; the fragment writes the slice's optical depth along the froxel
  centre ray (erf along depth), with the lateral Gaussian widened by the froxel's footprint (sigma^2 += w^2 / 12), plus
  tau x sun transmittance (puff self-shadow from its own column toward the sun), tau x soot share and tau x the puff's
  whole depth along the sun's line, both light depths taken where the puff is densest on the ray in the slice.
- **Haze.** Puffs with sigma_h >= 48 m, at most 32 (the 32 with the most extinction; the rest go to froxels), each with its image below its floor: exact ray integral from the
  eye to the scene depth, one erf pair per puff per pixel; in-scattering by the same light as the march, noise-free.
- **March.** Half resolution, one ray per pixel: steps through the clipmap span (step = the level's cell, jittered by
  blue noise rotated per frame), the froxel slices beyond, the haze in closed form; occupancy and rooms applied to the
  clipmap samples; the clipmap is read with a smooth (B-spline via 8 bilinear taps) fetch within 30 m; the billows are
  the fill's and the froxels' (no detail noise in the march). Light: the
  young cloud's law (`hero.glsl` `heroShade`), so the crossfade changes no light: the sun by the two-stream slab
  (`pallDiffuse`, copied verbatim as `probeDiffuse`) through the depth toward the sun and beyond it, plus its
  single-scattered peak; sky and the sunlit ground below by the vertical slab; sun and sky from `NukePall.sun` and the
  hero's sky (open-sky light map, linear, less the sun); delta-Eddington soot (w 0.31, g 0.33) and dust (g 0.375) with
  the drawn strikes' cap dust albedo. Depths: clipmap taps toward the sun (4 to 50 m), away from it, up and down (2 to
  20 m); froxels their slice sums (vertical paths take the sun's slab); haze half its depth each way. Checked against
  the law in `core_gl_check.py` (a thick Grad cap from 500 m: radiance 0.256 vs 0.255, sunlit top over underside 1.34
  vs 1.37). Single scattering with a flat ambient draws the puffs dark grey. To the screen as the young cloud
  (`fx_pall.glsl` `passMatter` and its composite): each crossing's light reaches the eye through the frame's air
  (`pallAir`; the air of `NukePall.lightFrame`, `NukePall.air`), the rest of its opacity shows the airlight
  (`pallAirLightOf`), and the march writes display values (`pallShown` over the share the air does not cover, plus the
  airlight's share); every function a verbatim copy (`ProbeShaderTest`). Without the air a cloud at 1 km read 18 %
  more contrast than 3.15.2's, browner. The resolve blends display values; the composite passes them through. Room interiors draw their box-model extinction; a block holding gas on all three axes holds none.
- **Temporal resolve.** Reproject by the previous view-projection at the march depth, clamp to the 3x3 neighbourhood,
  blend 0.85 history; history from off-screen is dropped (no depth rejection in the probe: the 3x3 clamp limits ghosts). The composite upsamples bilinearly (a
  depth-aware upsample is a stage 3 item if the close gate shows edge halos) and draws after the heat pass, before the
  layer's quads, premultiplied (ONE, SRC_ALPHA), alpha writes masked.
- **No hard caps that change the look:** a seed at its puff budget stops splitting (the look keeps its mass); haze over
  32 sends the rest to froxels; the near march's 256 steps hold the longest path through the clipmap boxes, so frame
  cost scales steps and resolution, never which matter is drawn.
- **Empty-space skipping:** the near loop runs only to the box of the outermost clipmap level holding matter (none when
  the clipmap is empty), the froxel loop only when froxels hold matter (measured on llvmpipe in the `fx-late` scene
  before skipping: a frame with all matter in the haze spent 1.2 s marching empty boxes against 0.1-0.6 ms for the
  haze).
- **Rooms** draw their box-model extinction while any strike is listed (per-strike room shares are a stage 3 item). Known gap: the ground image puff (reflection) is in
  the ledger's deposition and the haze only; clipmap and froxel puffs near the floor draw without it.

## 10. Budgets and the stats line

Targets (RTX 4060 laptop, 2560x1600; decided only on real GPUs): 1 strike <= 2 ms, 300-strike raid inside <= 10 ms,
1 Mt from 20 km <= 6 ms, idle <= 0.3 ms, haze <= 2 ms, client CPU <= 1 ms, VRAM <= 200 MB (clipmap 3 x 128^3 x RG16F
= 25 MB, froxels 512 x 288 x 64 x RGBA16F = 76 MB, occupancy 128^3 R8 = 2 MB, history and march targets ~45 MB at
2560x1600 half resolution). LOW (1080p, iGPU): raid <= 16 ms, strike <= 4 ms. AMD register and scratch via
`tools/amd_shader_check.py`. Client memory: a guided strike holds its young cloud's samples (30 samples, 80-140 KB)
until its puffs are gone (the ledger needs them to rewind into the guided phase); its client record drops them when the
guide is complete and is pruned once the ledger no longer lists it. Not yet measured on the GPU: the guided phase holds
every clump of the young cloud (150-200 puffs a strike to 60 s, past the free budget of 64), so a raid's first minute
carries about 50 000 puffs through the fill and froxels.

With the probe on, once a second:
`[smoke-probe] t=<s> puffs=<n> nearShare=<0..1> gridShare=<0..1> clipmapFillMs=<gpu> froxelMs=<gpu> marchMs=<gpu> hazeMs=<gpu> cpuMs=<worker> uploadKB=<per frame> vramMB=<n>`
GPU times from `GL_TIMESTAMP` pairs (never `GL_TIME_ELAPSED`); nearShare is the frame mean over pixels with any matter
of clipmap tau / total tau along the pixel's ray (the march writes both; a 1x1 reduction over every 8th half-res
pixel, once a second, read back through a PBO when the next one is due; -1 until the first readback or with no
matter on screen). gridShare is the share of the frame's drawn extinction whose puffs are in the clipmap (-1: none drawn).
`-Dincoming.smokeProbe.diag=flatNear,flatFar` draws the clipmap or froxel puffs without billows (diagnosis). hazeMs is the haze's share inside the march: once a second the march runs once more
with its clipmap and froxel loops skipped (Mode 1), timed, then the full march again so the frame is unchanged; the
extra pass is not counted in marchMs. The line also carries, in brackets: puffs in the clipmap, froxels and haze,
ledger steps, compose ms, fps, the largest drawn strike share (hMax, 1 with any strike), the nearest drawn puff (dMin, m) and the strikes known
on the render thread.

## 11. Gates (v3), and how the probe answers them

Handoff (+-5 % column tau), far (Grad cap at 20 s from 500 m within 10 % of the exact), share in grid (number fixed
by the harness at stage 0), close (no squares, no grey noise from 2-30 m), walls (tau < 0.02 behind a closed door or
glass; open door half in box-model time; no matter in blocks; crater filled), flicker (< 0.5 % far-band pixels > 8
levels per second; clean 0.25 s after 180 degrees), one state (seek and join within 0.5 s), cost (above). The harness
(`claude/smoke-probe-harness`) owns scenes, cameras, metrics and the 3.15.2 baseline; the core owns the function and
the stats line. Kill rule: cost, far look or share in grid failing after one revision stops the probe with the data.

## 12. Files

`client/fx/probe/`: `SmokeProbe` (switch, frame hook, stats line), `PuffLedger` (pure Java), `ProbeMath` (erf and
integrals shared with GLSL), `Rooms` and `BoxModel` (pure Java), `GasCells` (occupancy window);
`client/fx/layer/ProbePass` (GL passes, timers, stats line); `Guide` (the guided phase's samples);
`client/fx/smoke/ProbeSeeds` (guide samples from the cloud model's clumps, the young cloud's keep sink); hooks in `SmokeGrid`, `FarBlasts`, `FxLayer` that do nothing with the switch off.
Check script: `docs/design/smoke-matter/core_gl_check.py`. Shaders under `assets/incoming/shaders/probe/` (own GL programs, not `core`: Veil does not
touch them and the pall's sampler count is not shared). Rule: `.claude/rules/smoke-probe.md`.
