# Small eddies for the smoke engine: a trial, 1 January 2027

Code: `mod/matter` on this branch (`Stir.java`, `ride.csh`, `astray.csh`, `churned.glsl`, `march.csh`), off unless the game or lab is started with `-Dmatter.small=1`; only the light of the skin in `march.csh` is always on. Results, numbers and the verdict: #1693. Nothing of it is for `main` as it stands.

- **Seen:** `LAB_OPTS=-Dmatter.small=1 tools/matter_lab/run.sh mushroom <out> kt=15 dist=3400 stand=80 end=60 take=10 light=morning haze=.00004`: `near-*.png`, the cap fills the frame, and `far-*.png`, a sixteenth of it. Say the haze: the lab's own air is four times as thick as the game's between the eye and a great cloud.
- **From a saved state** the eddies begin with none of their work done: add `-Dmatter.small.had=3`.
- **Trials:** `-Dmatter.strays=` how far an eddy takes smoke (share of its wave), `-Dmatter.small.wide=` its widest wave in cells, `-Dmatter.small.frays=` how much less the narrower ones do, `-Dmatter.small.lasts=` radians a pattern lives, `-Dmatter.small.moves=1` the matter in the cells moves too (tried, dropped).
- **Measured by:** `patch.py` (sizes and contrast of light and dark), `pct.py` (lit over shaded), `motion.py` (change from frame to frame with motion taken out; a jump is a spike), `spectrum.py` (motion by size in a saved state): `uv run --with numpy --with scipy --with pillow python patch.py name=file:x,y@width`. Cap in `near-*.png`: `480,238@432`.
