# Together: all parts in one scene

Not part of the mod: a standalone NeoForge 1.21.1 project where a TNT goes off in a wooden house: walls fly out, part of the house falls, the
rest burns, all in one air of the volume engine. It also tries the shared types of the libraries (`api/`) in real use.

`./film.sh` films it (`run/film/out/house.mp4`, events for the sound in `site.csv`); `PROBE_SHOTS=1.7,3,8 ./film.sh` saves only these seconds as
PNG; `./bench.sh <n>` measures n houses blown up in one tick on a dedicated server. `fetch.sh` takes the parts from their own branches at
pinned commits into `ext/`: nothing of theirs is copied here.

## Where a part plugs in
| Part | Now | Replace by |
|---|---|---|
| Volume | the real engine, one, held by `scene/Scene` | - |
| Destruction | the real model of `probe/collapse` behind `destruction/Wreck` (`breaks`, `lets`, `speed` are guesses: the probe has no `ask`) | its own `ask`/`contact` |
| Blast | stand-in `blast/Burst.detonate(at, kg, Cause, Blocks, Wreck, BlockWriter)`; look: `scene/Picture.burst` | `probe/blast` |
| Fire | stand-in `fire/Blaze` (`heat`, `moved`, `tick`, `state()` = hearths); smoke and light: `scene/Picture.frame` | `probe/fire` |

Parts meet only in `Site` and through `Consequences`, wired by the event's `Cause`. A client part gives `Scene.ONE.add(MatterSource, at, ground, seed)`,
`Scene.ONE.lamps(...)`, `Scene.ONE.shake(...)`. Film mode shares memory between server and client of one game; packets are not tried here.

## What the types taught
- `Consequences` needs `moved(from, to, piece)`: otherwise a burning wall that falls leaves its fire in the air and lies in the pile unburnt.
- Who changes how a block looks (charring) must tell whoever carries it on: `Wreck.looks`.
- Heat must be handed over before the blocks are removed, or what flies away never burns.
- The change of a block and the birth of its piece must reach the client in one packet.
