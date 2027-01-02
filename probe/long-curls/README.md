# Long curls: flow maps tried in the smoke engine, 2 January 2027

A trial, off unless started with `-Dmatter.maps=5`; nothing of it is for `main`. Results, numbers and the verdict: #1769.

- **Code:** `Maps.java` with `path.csh` (where the air came from and goes to), `pull.csh` (the old air brought over that way), `less.csh` (what the forces gave), `hold.csh` (the net). Switches: `-Dmatter.maps=` steps to a cycle, `-Dmatter.maps.slack=` how far past the ordinary steps' speeds it may go (`0` is the best form; the default .25 makes more heat; under 0 no net, runs away), `-Dmatter.loose=true` today's transport without its limiter, for comparison.
- **The life of a curl alone:** `LAB_OPTS="-Dmatter.maps=5 -Dmatter.maps.slack=0" tools/matter_lab/run.sh curl <out> cells=2 speed=10 dt=.05 turns=8` (Hill's vortex; `cells=` its radius).
- **The life of a curl in a cap:** `run.sh mushroom <out> … state=<14 s> curl=14/96/10/.5/0 states=14.1:14.5:15:16` and the same without `curl=`, then `lives.py <with> <without> 96 1256 1244 4096 14.1 14.5 15 16`. From a saved state: for numbers, never for pictures.
- **The film:** `run.sh mushroom <out> kt=15 dist=3400 stand=80 end=60.2 take=10 light=morning haze=.00004`, from the burst on.
- `spectrum.py`, `patch.py`, `motion.py` are those of #1693; `fine.py` the air's motion by size in a strike's smoke (its window is 240 m, so not for smoke that has drifted).
