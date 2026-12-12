---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/LowGround.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/LowGround*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/ColdDustTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/CraterDustTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/HeroSkirtTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/Review852SkirtPathsTest.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/HeroShape.java"
---

# Blast dust on the ground

How a blast cloud's low dust lies on the ground in its volume (`HeroShape` low parts, `LowGround`). The volume itself:
`client-smoke-volume.md`; the dust's own law: `client-ground-dust.md`.

## Skirt, heatless dust, ground grid
- The crushed skirt draws at `HeroShape.SKIRT_FINE` of its extinction on every path, volume and `FarBlasts.Event.emit`
  clumps alike (footage: foot τ 0.35–0.55 over a meadow; applied in one path only, the rows drew it 20× denser,
  `Review852SkirtPathsTest`); the model keeps the whole mass for laws and life. Wave-lifted ground dust draws at its law
  (`GroundDust` size bins).
- Heatless dust (`CloudModel.dust`, buoyancy 0: a collapse, a bomb's entry) is ground dust, never a cap (`HeroShape`
  `blob`; rows centre 0.8·σv over the surface, `HeroShape.cold`): a cap's flat underside hung over lower ground
  (`ColdDustTest`). Its extinction per kg is its own (`HEATLESS_FINE`, est.), held to street collapse footage (0.2–0.4 /m):
  at `SKIRT_FINE` a faint wisp, at all fines a player 45 m from a bunker-buster's collapse stood in a brown wall.
- Density is a profile of height over the ground under each point (height fog over a heightfield, as the pall over
  `PallGround`): `heroFlatD`, `heroSkirtD`, `heroGroundD` read `heroGround`, the cloud's `LowGround` grid of 15 × 15
  nodes over a square holding both discs (rows `MushroomField.GROUND_ROW`, `hero_list.glsl` GROUND_*,
  `LowGroundLayoutTest`), bilinear. One flat floor hung a skirt over a meadow as a slab
  (`HeroSkirtTest.lowDustLiesOnTheGroundUnderIt`).
- A node holds two heights of the dust-carrying surface (`FarTerrain.dust`: water and roofs stop it, leaves do not) on
  a lattice `LowGround.step` apart: the stand (lower sixth over its cell, `GroundDust.UNDER_RANK`), where the profile
  stands, and the floor (lowest over its four cells and a step past), so the bilinear floor is at or below every
  surface a step wide. Between floor and stand the dust has its foot's density (fills a street, a crater, lower ground
  past a terrace); nothing below the floor. A min as stand dropped dust into every pit (`CraterDustTest`); 3 × 3 points
  missed a 6 m street under a 32 m cell.
- `LowGround.Reads` reads one cloud at a time within `FarBlasts.GROUND_NANOS` a frame, resumed across frames, again
  when the discs leave or outgrow the square or after `REFRESH_TICKS`; the old grid draws until then
  (`anOutgrownGridKeepsItsReliefWhileItWaits`); a never-read cloud lies on a flat stand-in (`HeroShape.Low`) that never
  counts as read. Turns go to the neediest: unread first by its wait, then uncovered, then the rest by staleness (`LowGroundReadsTest`: a
  stand-in counted as read left a Grad salvo flat for life; ties in asking order kept a new cloud flat 77 ticks).
- The crater as the world holds it now (`LowGround.lower`, `FarBlasts.craterFloor`, once a tick; the grid's relief may
  predate it) lowers the floor of nodes its disc reaches and the stand of cells it fills a sixth of, walked only when
  the crater or the grid changed. `CloudModel.crater` is the server's one law (`CraterModel.digs`, `Craters.dig`; a breaching bomb's
  ejecta crater at the bore's mouth, `CloudModel.ejecta`). Limits: a hollow narrower than the step holds no dust; a raised
  surface under a sixth of a cell takes the lower ground's dust; unloaded ground takes the part's base.
