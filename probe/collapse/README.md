# Collapse probe

Not part of the mod: a standalone NeoForge 1.21.1 project that shows and measures falling buildings.
`./film.sh <scene>` films `tower`, `flats`, `flats_shahed`, `bridge`, `house` or `wood` into `run/film-<scene>/out`;
`./bench.sh <scene> <copies>` measures simultaneous falls on a dedicated server; `PROBE_SCENE=<a,b> ./gradlew simTest`
runs the model without the game and checks the calls below.

## Using the model from another probe
Take the sources, not a copy: `Mat`, `Sim` and `Scenes`, all free of Minecraft (they need joml).

```groovy
sourceSets.main.java { srcDir '../collapse/src/main/java'; exclude '**/P.java', '**/Film.java', '**/SimTest.java' }
```
`Scenes` stays in: `Sim.blast` uses its `Hit`. Copy the jolt lines of
`build.gradle` (`joltNative`, `joltClasses`, `unpackJolt`, `processResources`, `probe.jolt`): the jolt classes must sit in the
mod itself, a native library binds to the class loader that loads it.

- `Sim.load(Path)` once, then `new Sim(nx, ny, nz, cells, seed, threads)`; a cell key is `x + nx * (z + nz * y)`, y = 0 stands
  on the ground, material by `Mat`. Build it before anything breaks: strength comes from the load carried then.
- `open()`; `remove(x, y, z, vx, vy, vz, crushed)` near to far, blocks a second; `close()`: support is solved from then on.
  Left open, it closes itself after a second.
- `weakened(x, y, z, left)`: share of strength left, counted from the whole block; 0 = burnt through, gone.
- `step()` is 1/60 s: three a tick. All calls from one thread.
- After steps drain and clear: `removed` {id, x, y, z}, `placed` (use only if `at(x, y, z)` is still that id), `crumbs`, `dust`,
  `gone`. Draw `bodies` and `settling` as `Film.render` does. `free()` at the end.

The box is fixed: pieces leaving it settle as gone, so leave about 20 cells around a building.
