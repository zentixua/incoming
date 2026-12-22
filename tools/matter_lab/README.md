# Matter lab

Runs the matter engine's solver and a simple renderer outside Minecraft (OpenGL 4.3 compute; Mesa llvmpipe on the CPU is
enough), so a law or a source can be tried in a minute. The equations and their reasons: `docs/design/matter-engine.md`; sources: `docs/design/matter/sources.md`.

```sh
apt-get install -y libegl1 libegl-mesa0 && ln -sf libEGL.so.1 /usr/lib/x86_64-linux-gnu/libEGL.so \
  && ln -sf libGL.so.1 /usr/lib/x86_64-linux-gnu/libGL.so                       # cloud container
MATTER_LAB_OUT=/tmp uv run --with moderngl --with numpy --with pillow tools/matter_lab/strike.py   # 9 s of a missile strike, ~2 min
MATTER_LAB_OUT=/tmp uv run --with moderngl --with numpy --with pillow tools/matter_lab/house.py    # open and closed house, pit
```
`lab.py`: `Sim(cells, cell size, wind, open_cells)`, `step(dt, sources, wave)`, `view(...)` (a frame), `stats()` (total matter,
largest speed and divergence, height). `strike.py`: how a source is written. Shaders: `shaders/`.

`sources.py` runs the mod's own sources: `sources.json` is written by `SourceFixtureTest` (`INCOMING_RECORD=1`).
```sh
uv run tools/matter_lab/sources.py check                             # the reading here against Java's numbers, seconds
MATTER_LAB_OUT=/tmp uv run tools/matter_lab/sources.py house         # the wave's dust: field, closed room, pit, roof
MATTER_LAB_OUT=/tmp uv run tools/matter_lab/sources.py run "missile turf" "grad sand"   # 0.5 … 30 s, 2–3 min each; UNTIL=4: 1 min
MATTER_LAB_OUT=/tmp uv run tools/matter_lab/sources.py sheet missile # one weapon's runs as one sheet
```
