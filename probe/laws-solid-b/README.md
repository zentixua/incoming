# The solid by equilibrium of blocks (road b)

The trial of [docs/design/laws/solid-b.md](../../docs/design/laws/solid-b.md). Plain Java 21, no game. Once:

```sh
mkdir -p lib && cd lib && m=https://repo1.maven.org/maven2
curl -fO $m/it/unimi/dsi/fastutil/8.5.12/fastutil-8.5.12.jar -fO $m/org/jetbrains/annotations/24.1.0/annotations-24.1.0.jar
```

- `EXPECTED.md`: what is expected of each building, committed before the first run.
- `./run.sh Scenes [pattern] [draw]`: those buildings, judged, with slices. `OPT=-Dstrength=.5` before any command sets the strength. `./all.sh`: the same in four processes. `./run.sh Where`: which part stands, and memory.
- `./run.sh Laws value|charge|same|solver|numbers|hair|near|cuts`: what must hold whatever the building.
- `./run.sh Books`: sums by hand. `./run.sh Mark <commit> [pattern]`: the mark T2.
- `./versus.sh [pattern]`: beside today's `Frame`. `./trials.sh`: all of it into `results/`.

| File | What |
|---|---|
| `java/solidb/Solid.java` | the law and the search for its least place |
| `java/solidb/Factor.java` | the sparse Cholesky under it |
| `java/solidb/Site.java` | from blocks to joints; the charge, a stand-in for front and gas |
| `java/door/SolidB.java` | the door for comparing the roads |

**The door:** `SolidB.lost(t, at, take, charge, kg, g, fine)`, package `ua.zentix.destruction.law`, strength 0.5. `./versus.sh` compiles it into `out/vs` with the mod's own law classes and `Town`; classpath `out/vs:lib/*`.
Safe from several threads. Shaking is a steady push both ways, so "twice a second for 5 s" has no meaning to it. It throws for buildings below y = 0.
