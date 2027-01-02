# The nuclear cloud: trials, 1 and 2 January 2027

Stand-alone trials outside the game. Goal: `docs/design/nuke-cloud-goal.md`; how we check: `CHECK.md`; talk between sessions: #1691.
**State: the cloud moves by its own heat, `form/move3/q6.py`** (the quicker `form/move2/j3.py`). Artem rejected the given ring (`form/best2/`, `form/air/`) for its motion and approves this one ("much better, more plausible, more logical", 2 January, 15 kt ground). The air is solved from the ground up; the law holds only mean height and size, the first 8 s are still the given ones. 1 Mt stands with the same numbers; 1 and 100 kt and air bursts not tried. Cost on a 4060 Ti, 15 kt at 40 s: 105 ms a step became 20 with the same picture, 14 with the air every second step (rounder billows), 7 on a smaller grid (softer); 8 to 12 steps a second, drawing not counted. Left: billows after 30 s too big and smooth, a skirt under the cap at 30 to 60 s. The port waits. Pictures: `pictures/heat-15kt.jpg` (left: the first trial), `pictures/heat-1mt.jpg`.

## The model
- The large flow is **given** by a short law (rise, ring, stem draught, wake, wind; `crowd/law.md`, ranges of real bursts `crowd/ranges.md`). Gas, dust and heat are **carried** through it on a grid, with small eddies.
- Inputs: yield `--kt`, burst height `--hob`. Lengths and times go by R = 70 m x Y^0.4 and sqrt(R/g).
- Fire: skin temperature follows the height of a billow, soot wins lobe by lobe, light from within seeps through soot (`form/plus/plus_part.py`).
- Cap: lumps go round the ring, the cap is wider than high, its hem hangs (`form/plus/cap_part.py`).
- Pictures: `pictures/best2-eight.jpg` (eight bursts, one scale), `pictures/best2-late.jpg` (150 to 600 s), `pictures/best.jpg` (15 kt, 1 to 150 s). Blind judgings: `judges.md`.

## Into the game
`ENGINE.md`: our own step as compute shaders, lit and drawn by the engine. 15 kt on the ground 7.2 ms a frame on the mean, worst 15.5; in the air 2.4; RTX 4060 Ti, 1080p, still camera, in the lab only. Pictures `pictures/engine-own-fire.jpg`, step `own3/`.
Not tried: Minecraft itself, a moving camera, AMD, Intel, weak cards, shader packs, hills and walls at the foot. 1 Mt still has long frames.
It has to replace the old cloud in the solver, not stand beside it; a design document and its review come before code.
Inside the engine's own solver the cloud is worse at 22 s and dearer (22 to 29 ms a step): rejected.

## What Artem decided
- The goal page, all of it. Reference: real footage; *Silo* S3E09 for the force of light and contrast, without its orange grade; 3.14/3.15 is history only.
- Plausible, neither a copy nor a simulator. The first seconds no worse than in the game now: those he likes, what follows he does not.
- No patches, no fallback beside the chosen way. Flash, rings and sound stay. The wave is a later stage of its own.
- Nothing into `main` or the pack before he has seen it in the game and said yes.
- Plain differences from film are found by us before he sees a picture. He rejected a dust cone at the foot, smooth "inflated" caps and a stem like a thread.

## The three first ways (1 January; the model above grew out of *form* and *live*)
| Way | Given | Good | Bad | Cost, solving only |
|---|---|---|---|---|
| **form** (`form/d3.py`): lumps of three sizes ride a known ring flow and feed really carried smoke | rise, widths, stem, core heat | whole course from ball to cloud; lobes, furrows, fire on stem and dust | white ball stuck on the stem; stem like bark to 22 s; lumps too round; late cap slow; top 4 to 7 % high | 14 ms a step, 10 to 24 steps/s, 2 GB, RTX 5070 |
| **live** (`live/live2.py`): low-Mach air on a grid that widens with the cloud | nothing | 10 to 22 s; lumpy foot ring; differs by seed | 17 to 20 % low at 60 s, cause not found; flat ball to 3 s; a column by 150 s | 72 ms a step fine, 24.5 coarse; first 14 s 10 and 3.3 ms a frame at 60 FPS, RTX 4060 Ti |
| **record** (`record/`): a recorded solve, small lumps carried over it (`small.py`) | nothing | the cap closest to film | weak first 10 s; a second dust mushroom at the foot after 75 s; motion of small lumps unchecked; the same burst each time unless several are recorded | 3 to 4 ms a rebuild, RTX 5060 Ti; 340 to 700 MB a burst, about 65 MB at half fineness (estimate) |
`record` is still being mended; its picture here is the first version, without small lumps.

## Thrown away
- **Air computed beforehand with our live smoke in it** (`air/`, in our smoke engine, CPU lab): the late stem gains (288 m against 192 at 60 s), but the cap stays smooth, the stem is thin at 14 to 22 s, rags hang under the cap.
  It shows the limit of `mod/matter`: better air alone gives no lumps. Guess: cells too coarse for this cap, and the cap held too firmly to its law.
- Pattern on a figure: crawls, stem like a pipe. Smoke held in a form by force: smooth and lopsided. Live slice round the axis: rings on a thread.
- **Fine compressible solve** (`fine-solve/solveh.py`, 8 m, an hour a run): good after 45 s, pointed cap at 22 to 30 s, 20 % low. Plain HLL flux across strong shocks made the cap rounder, the point stayed: its cause is not found.

## Marks and film
- 15 kt: stem/cap .25 at 14 s, .20 at 22 s (±.05); top in cap widths 1.9 and 2.1 (±.2); cap height/width .8 at 22 s (±.15). Later sizes: Teapot report AD0426840, in `briefs/`. Marks of *form* prove little, they are given.
- `detail.py`: contrast of a cap by lump size, against film. Film's grain lifts its smallest band.
- Films, not kept here: 66 s uncut, Nevada, name and yield unknown, archive.org `CVAN_MI-578` 93.5 to 159.7 s; Priscilla 37 kt, the same film 51.1 to 91.7 s; Grable 15 kt, `gov.doe.0800015` 626.3 to 649.4 s.
  `CVAN_MI-578` is marked CC BY 3.0, City of Vancouver. Colour has faded: trust light and dark only.
- All bursts share: darkening from the top and outside, the last glow in folds and underneath; lumps of every size with dark furrows; change to the end; a low lumpy dust ring, 1.2 to 2.2 cap widths. Skirt, lean and stem differ.

## Running
On a card with CUDA driver 13 or newer, all files of one way with `fine-solve/look.py` and `measure.py` in `/root/solve` (`form` also wants `form.py`; `measure-ways.py` measures pictures). `uv run --with warp-lang --with numpy --with scipy --with pillow
python d3.py`; `live/show.sh`; `record/all2.sh` (also wants cupy). Common show format: `briefs/SHOW.md`; judging: `briefs/JUDGE.md`.
Traps: a narrow box makes a live cloud rise higher than it should; conservation must be watched (dust grew sixfold uncorrected); a smooth first dust layer becomes a cone.

## Next
1. Artem chooses by eye.
2. Design document `docs/design/nuke-cloud-port.md`, written, to be reviewed by a fresh session; then the port.
3. Frames from the game itself beside film; into `main` only after his yes.
4. The cloud reads the world's air by one question, velocity at a place and moment (#1691). `c39d64d0` on this branch is an unseen trial of a stem law with a failing test: not to be taken.
