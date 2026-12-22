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

## The engine itself
`run.sh` runs the mod's engine and picture (devtest `MatterLab`, `LabScenes`) without the game; `NOBUILD=1` skips Gradle.
```sh
tools/matter_lab/run.sh strike /tmp/m end=9                          # or house; saves strike-<seconds>.state and pictures
tools/matter_lab/run.sh view /tmp/v state=/tmp/m/strike-2.0.state view=near,mid,far,inside light=day,low,night,dull,back width=1280
                       # house also room, pit, top; crop=30: field of view; frames=8; on=1.5: go on first; save=<file>
                       # ball=x:y:z:radius:r:g:b: a fire among the matter. States of one call are of one scene
tools/matter_lab/run.sh film /tmp/f state=… move=turn|walk|still     # frame by frame, how far from a 64-frame picture
tools/matter_lab/run.sh film /tmp/f state=… live=1                   # 60 frames a second, the matter goes on
tools/matter_lab/run.sh check /tmp/c state=… count=1                 # texture reads a node and a pixel
tools/matter_lab/run.sh check /tmp/c state=…                         # matter with and without the detail, front volume against rays
```
