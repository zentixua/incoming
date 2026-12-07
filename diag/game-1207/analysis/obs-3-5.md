# Observations 3 and 5: diagnosis

Read-only diagnosis against `main` 85f50b2 (3.15.0-rc.6). All times CET. Nothing changed on the server, world or instance.

Version note: the earlier session (13:18-15:25, point 3) ran **rc.5 (65f8c633)** on both client and server (client and server
logs, "Found mod file incoming-3.15.0-rc.5+65f8c633fb.jar"). rc.5 to rc.6 changes only server-side nuclear ruins, clear,
status and lang files (`git diff --stat 65f8c633f 85f50b20d -- mod/src/main`). Neither the conventional smoke code nor the
mushroom code changed, so the point-3 findings hold for rc.6.

---

## Point 3: inside the dust of several B-2 bunker-busters

### What the data shows

**Events (server log `2026-12-07-4.log.gz`, debug-4).** These are Artem's own bunker strikes at 817 -111. The ground there
is at y 73-77.

| Entry | Entered at | Path | Detonation (strike summary / collapse) |
|---|---|---|---|
| 15:22:09 | 815 77 -111 | 14.1 m | ~y 62-63 (collapse at 814 62 -111) |
| 15:23:22 | 813 73 -110 | 4.6 m | ~y 68 |
| 15:23:26 | 813 76 -111 | 10.2 m (void) | ~y 65 |
| 15:23:30 | 814 66 -106 | 14.9 m | 814 **51** -106, 48 blocks removed |
| 15:23:33 | 819 69 -114 | 26.7 m | 819 **42** -113, 239 blocks removed |
| 15:23:37 | 810 75 -110 | 29.9 m | 810 **45** -110, 361 blocks removed |

So the hole reached down to about y 42-51. Artem was in **spectator mode** from 15:19:39. Shaders were **off**: Iris logged
"Shaders are disabled" at 14:46:45, and F3 at 15:24:30 shows "[Iris] Shaders are disabled". These are vanilla frames.
Effects quality was MEDIUM (`incoming-client.toml`).

**Frames (`earlier/client/frames.csv`).** Artem went down the shaft to y 50.8 at 15:23:45, then rose. Screenshots
15:23:53-57 (y 62 → 70) were taken 16-23 s after the last detonation. Frame p50 was 9-10 ms, so this was not a slow-frame
moment.

**Detail rung (client log).** From 15:23:25 the volume pass sat on **rung 10, the lowest rung**, the whole time. That is
half resolution, 12 ray steps, and each pixel's ray recomputed only every 4th frame (interleave 2). The pass still cost
5.5-6.6 ms against the 5.0 ms budget for conventional clouds at MEDIUM (`Quality.heroBudget`). It went between rungs 6 and
10 all through 15:21-15:23.

**Screenshots.**

| Shot | Eye y | What it shows |
|---|---|---|
| 15.23.53 | 62 | Looking up from inside the hole. The lower hole is **clear**, the stone walls are untouched by dust, and a black dust "ceiling" starts a few blocks above the eye. The ceiling's lower edge is a pixel-level stochastic dither (zoomed crop: 6-8 px speckle clumps), not a soft gradient. |
| 15.23.54_2 | 65 | Nearly black screen (mean luminance 9.5/255) with faint dots. |
| 15.23.55 | 67 | Bright beige, opaque (mean 157/255), with a field of small dark dots. |
| 15.23.56 | 68 | Brown, opaque (mean 55/255), with dots. |
| 15.23.57 | 70 | Looking down. Bright dust with dark blotches that have hard straight edges. The blotches carry a fine regular grid, measured as a 4-pixel spectral peak 2.5-3x its neighbours inside the blotches and absent in the smooth areas: the half-resolution 2x2 interleave. |
| 15.24.04 | 79 | Seen from above, the dust lies inside the hole and looks plausible. |
| 15.24.30 | 59 | F3 visible, inside the hole at 816 58 -112, 53 s after the last blast. A smooth, see-through haze is present at this height. |

**Reproduced.**

- **Opaque:** yes.
- **Raw speckle / "grey noise" and hard-edged blotches:** yes, without shaders.
- **Clear air below a flat dust floor inside the hole:** yes at 15:23:53, with the floor near y 64-66 while the hole goes to
  y 42-51.
- **Not reproduced as permanent:** at 15:24:30 haze was present at y 59-60. The floor moved down later, or a later bomb's
  cloud reached lower (see the second cause under A).

Brightness inside the dust jumps black → beige → brown within 5 blocks of eye height (9.5 → 157 → 55 mean luminance). This
reads as "buggy" more than the opacity does.

### Which model draws it

Bunker-buster cloud: `FarBlasts.blast` → `CloudModel.buried`. The cloud is drawn by the conventional cloud volume
`fx/smoke/HeroShape` + `hero.glsl` in the pall ray program. It goes through the screen grid (froxel cells, 12 px at MEDIUM)
plus the per-pixel carve (`client-smoke.md`). The ladder rung decides the ray resolution, steps and interleave
(`PallPass.LADDER`, `Quality`).

### Causes

**A. Dust ends on a hard floor in the air above the crater (defect, measured mechanism).**

The cloud's base is the cover surface, not the charge:

- `FarBlasts.blast` sets `top = (x, p.surfaceY(), z)`.
- `surfaceY` is the server's `BunkerCover.surface`, the lower median of a ring 2 blocks around the shaft (`Warheads.BunkerBlast`).

The skirt and ground dust stand on `HeroShape.Low.base` and are mirrored below it only down to `Low.floor`, the lowest
surface any of its clumps rests on. `hero.glsl heroFlatD` returns density 0 below that floor (`if (q.y < 0.0 && p.y < w)`).
The resting surfaces come from the relief read when the packet arrives (`FarBlasts.ground`, `GroundDust.sample`). That read
happens before this bomb's crater is dug, and `GroundDust.floorOf` deliberately measures the ring from the skirt edge
outward ("streets, not impact pit"). Nothing re-reads the ground after the crater forms.

So the dust can never reach below the field level around the hole, plus whatever pit an earlier bomb had already dug
inside the ring. The crater from this blast and the shaft stay clear air under a flat cut.

The floor dropping later (15:24:30) is a **guess**. The later bombs (15:23:30-37) read a relief that already had the
earlier bombs' hole, so their floors sit lower.

Design intent: "dust never lies below that [lowest resting surface]" is the stated law (`client-smoke.md`). The defect is
in its input, the ground as it was before the crater. It is not covered by any documented deviation.

**B. Speckle, 4-px grid and hard-edged blotches (artefact of the lowest rung; known limit class).**

The data shows the pass pinned at rung 10 (half resolution, 12 steps, interleave 2, volume 4), with sample budget halved
below LOW (`PallPass.Quality` comment: at 2 samples "speckle and a denser haze"). With the eye inside a dense cloud, every
pixel's ray starts in matter. Two to four stochastic samples per crossing over a long, dense crossing give high variance.
The reprojected history is invalid while the eye flies at 2-3 blocks/s, and the ordered 2x2 interleave shows as the
measured 4-px grid.

The hard straight-edged blotches in 15.23.57 match the documented failure where the carve walk stops ("a stopped ray beside
one of the next tile carved whole draws a straight seam on the tile line", `client-smoke.md`). That attribution is a
**guess**: the edges do not line up cleanly with the 80x89 or 160x178 px tile grids at 2561x1601.

**C. Brightness swings inside (guess).**

Light inside comes from the light cache baked at `HERO_LIGHT_N`³ nodes over each cloud's envelope (`fx_hero_light`). The
screen-grid cells hold a cell's mean colour. With six overlapping clouds in a 10 m shaft, the eye crosses between their
cache nodes and the cap's soot shadow ("a high cap shades the sun ... on points below", `heroCapAbove`) within a few
blocks. Not measured.

**Opacity itself is plausible:** standing inside fresh dust from six 2.4 t blasts in a 10 m shaft, real visibility is near
zero. The complaint holds for the noise, the flat floor and the jumps, not for "I cannot see".

### Against the 3.15.0 done criteria (smoke the modern-game way, no noticeable artefacts, with and without shaders)

It fails "no noticeable artefacts" without shaders, from inside:

- dithered speckle at edges;
- a visible 4-px grid;
- straight-edged blotches;
- a flat dust floor in mid-air with clear air below it in the crater.

Modern volumetric fog (Frostbite/UE froxels, Hillaire 2015) is smooth from inside because density near the eye is
integrated in froxels with temporal accumulation and no per-pixel stochastic carve. Under shaders it was not observed this
session.

### Fix proposal (what the player will see)

1. **Dust fills the crater.** The low parts' floor follows the ground after the crater: the server sends the crater bowl
   depth and radius it digs (`BuriedBlast.craterDepth/Radius`, or the measured post-dig floor), and `Low.floor` takes the
   crater bottom under the burst. Optionally a cloud re-reads its relief once when its crater has landed.
   - Player: the bomb hole is filled with dust to its bottom, thinner low down as it settles. There is no flat clear layer
     under a dust ceiling.
   - Needs a test: a buried blast's dust density at the crater bottom is above 0 for the first N seconds.
2. **Eye inside a cloud.** For the stretch of ray inside the volume around the eye, use the noise-free envelope integrated
   exactly (as `heroCrowd` already does for matter rows) or the froxel cells alone, with billows only past a few metres.
   Keep this path at full sample budget on every rung: it costs a few samples a pixel only while the eye is inside.
   - Player: inside the dust, a smooth brown fog whose density and light change gently with height. Visibility is a few
     blocks with soft shapes. No dot field, grid or hard blotches while flying through.
3. Measure the light jumps (cause C) before touching lighting.

**Release ranking:**

- **1 blocks 3.15.0:** player-visible wrong behaviour on every buried bomb you look into, and the fix is local.
- **2 blocks 3.15.0 if** a non-spectator repro shows it in ordinary play, for example a player standing in a Grad or
  Shahed-136 cloud at the crater rim. That is common, since strikes land near players. Otherwise it goes to the next update.
- **3 is next update** unless the repro shows the jumps outside spectator shafts.

**Run that settles what is not measured:** `tools/client_scenario.sh` with a bunker x5 at one spot, then a second scene
with a Grad salvo next to a standing player.

- Camera path: descending the shaft at 15/30/60 s, and standing at the rim inside the cloud.
- Settings: MEDIUM, vanilla and Iris, `INCOMING_DIAG_RUNG` pinned at 2 and at 10.
- Recording: frames plus a debug line per cloud with `Low.base`, `Low.floor`, `surfaceY` and crater depth.

It answers three things: the floor height against the crater bottom over time, whether the speckle survives on rung 2,
and whether a normal player position shows it.

---

## Point 5: many nukes, mushrooms stop drawing, zoom brings one back

### What the data shows

**Session.** 41 random 1-5 kt ground bursts ran 20:55-21:14 across ±5.5 km, cleared at 21:07:37 and 21:14:59. Mushrooms
live about 20 min, so 15-21 were alive at once before each clear.

**Frame time (`frames.csv`, per-minute medians of p50).** It rose with the live count:

| Time | Live detonations | p50 frame |
|---|---|---|
| 21:05 | 16 | 33 ms |
| 21:12 | 15 | 37 ms |
| 21:13 | 20 | 48 ms |
| 21:14 | ~21 | 44 ms |

The "~50 ms" Artem felt is the same moment as "many mushrooms alive". It is a correlation, not the cause.

**Detail rung.** The pall pass sat on the lowest rung (10) from 21:12:04 with no change through 21:14:3x. It cost 10-25 ms
against the 15 ms MEDIUM budget. Zooming did **not** change the rung.

**Direct reproduction (screenshots, F3 visible).** The eye is at 2090 451 -2139 for all five shots. Ok Zoomer is on C
(`options.txt`). FOV is 70° vertical (`fov:0.0`), which is 96.5° horizontal at 2561x1601.

| Shot | View | Facing (yaw/pitch) | Centre of screen |
|---|---|---|---|
| 21.14.24 | normal | -130.0 / 1.2 | Empty sky. One drawn column at right (#41, 4 kt, 3.4 km, 38° off axis). |
| 21.14.27 | zoomed | -128.2 / -2.2 | A full mushroom. |
| 21.14.28 | normal | -128.2 / -2.2 | Empty again. |
| 21.14.29 | zoomed | -128.2 / -2.2 | Mushroom. |
| 21.14.31 | normal | -128.2 / -2.2 | Empty. |

The mushroom on the view axis is #44 (2 kt, 21:13:49, 4,068 blocks, 0.2° off axis). Same position, same facing and the
same rung within 7 s: the only change is the projection.

Note: the warning "Nuclear dust wave: 17 detonations' dust in view, the nearest 16 drawn" (21:06:28) is the cap on the
**ground dust** (`DustWallPass.MAX_SOURCES` 16), not on mushrooms. It is a separate limit with the same kind of behaviour.

### Which model draws it and how it chooses

`client/nuclear/MushroomField.frame` fills the pall program's mushroom table. Its limits:

- **Hard cap `MUSHROOMS = 4`.** It is also a constant in `mushroom.glsl`, and the textures are sized by it in `PallPass`.
- **Candidates are every live detonation whose bound passes `inView`.** That test intersects an **axis-aligned world box**
  of the whole shape (radius `reach(...)`: cap, stem, skirt and the dust foot layer, plus half the wind drift) with the
  frustum's side and near planes (`SIDES_AND_NEAR`, no far plane). By day, a mushroom whose sun shadow enters the frame
  also qualifies, ranked after directly visible ones.
- **Among candidates, the 4 largest by angular size are kept:** `capR / distance to cap centre`, without regard to how
  much of the mushroom is actually on screen.
- **No fallback:** the 5th and later are not drawn at all. Nothing else draws a mushroom body: the pall draws no ground
  dust and the dust wave draws only ground dust.
- There is no distance or screen-size threshold and no frame-time link. The rung changes steps and resolution, not the
  count.

### Cause

Mushrooms beyond the 4 slots vanish whole. The slots go to the largest-by-angle candidates of a **generous** test: a world
AABB of a kilometre-scale shape seen diagonally (yaw -128°) counts as "in view" even when the visible mushroom is beside or
almost behind the camera. Zooming narrows the side planes, drops those near off-screen candidates, and frees a slot for the
mushroom in the centre.

Numbers for 21:14:24-27 (live set after the 21:07:37 clear, angular-size proxy kt^0.4/distance):

- Bodies inside the 96.5° view: #41 (38°) and #44 (0.2°).
- Larger by angle than #44 but outside the view axis cone: #36 (2 kt, 1,065 blocks, 73° off axis), #31 (2 kt, 1,414 blocks,
  60°) and #32 (5 kt, 2,465 blocks, 77°).
- If their world boxes reach into the frustum, #44 ranks 5th or later and is dropped. The boxes would need about 200, 315
  and 840 blocks half-width, allowing for the diagonal AABB.
- With the 4x zoom (half-angle 15.6°) none of them qualify, and #44 is drawn.

That the boxes are that large at 1-3 min after a 2-5 kt burst (skirt plus foot layer plus drift) is a **guess**, plausible
but not computed: the built classes on disk are stale, and the shape needs `MushroomModel` at those ages.

The cap of 4 and the ranking are measured from the code. The zoom on/off behaviour is measured from the screenshots.

### Defect or intended

The cap of 4 is a deliberate budget (slot textures, the shadow map is 128 px per mushroom, `mushroom.glsl` loops). It is
not documented as a deviation in `docs/DESIGN-nuke.md` or the player guide. The only mention is "up to four at a time" for
in-game screens in `docs/guide/compatibility.md`.

Mushrooms popping out of a sky with more than 4 alive breaks concept 2 ("the same in every ... case (one strike or a
hundred)") and "Nothing appears finished". The choice of which 4 is a defect: a mushroom on screen loses its slot to ones
not on screen. Decision: **defect.** The cap without a fallback is an undocumented limit.

### Fix proposal (what the player will see)

1. **Rank only what is on screen.**
   - Test each mushroom with a tight bound: an upright cylinder or capsule of cap and stem, plus the skirt disc, against
     the frustum. Not a world AABB of the largest reach including the foot layer.
   - Rank by the bound's projected on-screen area, so the frustum and zoom enter through the projection.
   - Keep hysteresis so slots do not flip with small turns.
   - Player: every mushroom in the middle of the view is drawn. Turning or zooming no longer makes one appear or vanish
     while fewer than five are actually on screen.
2. **More than 4 actually on screen.**
   - Draw the rest as a cheap far mushroom: the same noise-free field (`MushroomField` shape, `mushTau` grid) with a few
     steps and no shadow tile, crossfading into a full slot when one frees. The alternative is raising the cap, measured on
     the scene bench against the frame-cost limit.
   - Player: a sky with ten mushrooms shows all ten. The farthest are smoother and less detailed, and nothing pops.
   - Document the limit in the guide's deviation list until then.

**Release ranking:**

- **1 blocks 3.15.0.** It is a small, local CPU change in `MushroomField.frame`/`inView` with a unit test: a frustum with 6
  mushrooms, 2 on screen, both selected. It removes the reported symptom whenever no more than 4 are really on screen,
  which covers Artem's zoom case.
- **2 is next update.** It needs a frame-cost measurement and a look pass. Several simultaneous nukes in view is a stress
  case, not the first-play path.
- The dust-wave cap of 16 nearest belongs to the same next-update item: ranking by screen presence and a cheaper far form.

**Run that settles the unmeasured part:** a unit probe calling `MushroomField.frame` with Artem's 21:14:24 live set.

- Inputs: positions and yields from `extracts/detonations-cet.txt`, ages at 21:14:24, eye 2090 451 -2139, yaw -130 / -128.2,
  FOV 70° and 70°/4, aspect 1.6, the day sun of that moment.
- It should log each candidate's box radius, `inView`, size and the 4 selected.
- Then a client scenario `nuke` with 6 staggered bursts around the camera, normal against zoomed, to confirm on screen.
