---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/ThinSmoke.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/SmokeClock.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/SmokeOptics.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/Wisps.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/LaunchJet.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/CountedJump.java"
  - "mod/src/main/java/ua/zentix/incoming/client/far/FarBlasts.java"
  - "mod/src/main/java/ua/zentix/incoming/client/far/ClientStrikeClouds.java"
  - "mod/src/main/java/ua/zentix/incoming/client/far/FarTerrain.java"
  - "mod/src/main/java/ua/zentix/incoming/client/far/DustHeightCache.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/Wisps*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/LaunchJet*"
  - "mod/src/test/java/ua/zentix/incoming/client/far/FarBlastsTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/ClientStrikeClouds*"
  - "mod/src/test/java/ua/zentix/incoming/client/far/FarTerrain*"
  - "mod/src/test/java/ua/zentix/incoming/client/far/DustHeightCacheTest.java"
---

# Conventional strikes on the client: thin smoke, past strikes, time

Smoke, dust and haze of every strike are the matter engine's (`matter.md`, sources in `client/matter/source`). This file: the
smoke thinner than an engine's cell, the `FarBlasts` event, strikes the client did not see, clocks. Fireball:
`client-blast-cloud.md`; other effects: `client-blast-fx.md`; ribbons: `client-ribbons.md`.

## Thin smoke
- `ThinSmoke` holds the sources drawn as strips by `SmokeRibbons.collect`: trails of burning debris, clods and spent boosters
  (`Puffs`), short wisps (`Wisps`), a blast's pressure fog (`Condensation`). A source lays its strips each frame from
  absolute ages (`Source.draw`) and ends itself; it reads no terrain. Anything as wide as a cell of the engine near the eye is
  the engine's, never a new thin source.
- Never a second drawer for the engine's matter: with Effects OFF, without GL 4.3 or after the GPU watch stops the volumes, strikes
  have fire, light, clods and sound but no smoke or dust.
- `Wisps`: short wisps a thing throws, moving like effect particles (per tick push, move, drag; closed form `Wisps.moved`),
  half-size two σ, opacity the Gaussian's centre depth (`WispsTest`); one shared source per use (`Wisps.shared`, new after a
  world change).
- `LaunchJet`: how far a motor's jet reaches as a jet (Morton length), the share of its products the ground takes
  (`groundShare`, a ramp, never a switch) and the column between nozzle and ground. The ground's share goes to the engine each tick
  (`FarFlightView.launch` → `MatterGame.jet`), the rest is the trail's ribbon.

## Strikes the client did not see
- `ClientStrikeClouds` (late join, dimension change, replay seek) builds by the same paths with `FarBlasts.Resent`:
  born its motion age ago, silent, in the server's world air of its moment (wind, stability, humidity; local site under
  that wind), over the ground the server measured before the crater (`StrikeClouds.surface`, `overSurface` columns,
  `Terrain.dustTop`). Resent builds share `BUILD_NANOS` a tick, nearest first, each waiting up to `CHUNK_WAIT` for its chunk; the
  engine gives their past unseen (`matter.md`, Time).
- `FarTerrain.dust` shares one weakly world-owned cell cache across strikes, before every `TerrainTiles` backend (LSS,
  Voxy, DH): loaded columns for a tick, distant for a second, absent heights included; loading chunks or a rewind
  invalidates at once. Cache values must not hold the weak world key.

## Time
- Every conventional effect, smoke source and trail ages on motion age M (`docs/design/time.md` §8.3 rule 2):
  `BlastTime`, the smoke clock (`SmokeClock`, compared only as differences) and trail births (`TrailPoints.age`) move by an unseen
  jump once, when `ClientClock.set` reports it (`fx/CountedJump`), with no crossfade; a counted jump is at least an hour, past
  `CloudModel.LIFE_MAX` and every trail's life; the engine starts anew at the present ages (`MatterGame.again`). Crater fuel ages
  alike on both sides: server cells (`warhead/FuelFires.follow`), the smoke source (`FireSmoke.jump`: ends where its law ran out)
  and its roar (`BlastSounds.jump`); crater fuel burns within its show, where S is M; an oil fire burns on while its substation is
  out. A new source must not hold its own clock that skips jumps.

## Look reference
- Conventional strike (Artem, 25.10, real strike footage): flash → fireball → debris → a light, see-through dust haze
  over the site that settles soon; a smallish beige dust mushroom; tall black columns only later, from fires.
