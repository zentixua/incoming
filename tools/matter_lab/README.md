# Matter lab

`strike.py` and `house.py` run a prototype of the matter engine's solver and a simple renderer outside Minecraft (OpenGL 4.3 compute; Mesa llvmpipe on the CPU is
enough), so a law or a source can be tried in a minute. The equations and their reasons: `docs/design/matter-engine.md`; sources: `docs/design/matter/sources.md`.

```sh
apt-get install -y libegl1 libegl-mesa0 && ln -sf libEGL.so.1 /usr/lib/x86_64-linux-gnu/libEGL.so \
  && ln -sf libGL.so.1 /usr/lib/x86_64-linux-gnu/libGL.so                       # cloud container
MATTER_LAB_OUT=/tmp uv run --with moderngl --with numpy --with pillow tools/matter_lab/strike.py   # 9 s of a missile strike, ~2 min
MATTER_LAB_OUT=/tmp uv run --with moderngl --with numpy --with pillow tools/matter_lab/house.py    # open and closed house, pit
```
`lab.py`: `Sim(cells, cell size, wind, open_cells)`, `step(dt, sources, wave)`, `view(...)` (a frame), `stats()` (total matter,
largest speed and divergence, height). `strike.py`: how a source is written. Shaders: `shaders/`.

The engine itself, with the mod's own sources (`client/matter/source`) and its own shaders, runs in `run.sh` (devtest `MatterLab`, `LabScenes`):
```sh
tools/matter_lab/run.sh strike /tmp/out weapon=missile ground=turf end=8   # grad, shahed, missile, buster on any Ground; sheet at 0.5 … 30 s
tools/matter_lab/run.sh house /tmp/out weapon=shahed ground=sand end=4     # closed house, open house, pit, wall
```
A line every ten steps gives what the sources put in (soot, fine dust + the wave's, coarse + the wave's, heat) and what the engine
holds. About half a minute of CPU for a second of a missile strike; keys: `angle` (cell seen from the eye, rad), `dist`, `up`, `fov`, `slots`, `wind`.
