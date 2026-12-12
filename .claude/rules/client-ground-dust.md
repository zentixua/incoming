---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/GroundDust.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/GroundDust*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/DustGround*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/LoftShareProbe.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/HazeAtTheEyeTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/R483*"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/CloudModel.java"
---

# Conventional ground dust and stem

`fx/smoke/GroundDust`: the dust the wave lifts, the crushed fines and the stem. The cloud law: `client-blast-cloud.md`;
how the dust is drawn on the ground: `client-smoke-volume.md`; preparation and off-thread build: `client-smoke.md`.

## Source
- One law with the nuke (`DustModel.chemical`: Gaj–Small transport, the Kuhl layer, baskets, suction into the stem, no
  debris dust). Saltation develops over `SALTATION_S`: the HE wave phase is milliseconds, the nuke's law is steady.
- Surface: 8 sectors × 5 radii (3–48 m) of top blocks (`FarBlasts.ground`), each with its material and top height
  above the blast point; no "ground or building" split (Artem 23.10). `Surface.FIELD` loose, `COVERED` turf, `HARD`
  (stone, brick, planks, roof or rock) only settled dust after AP-42; water no dust.
- Turf gives the dust lying on the grass (the `HARD` inventory) and, where the front tears it (`BlastLitter.tearsTurf`,
  the grass ring's law, ~1 psi: ~85 m round a cruise missile, ~50 m round a Shahed-136), the soil it frees: each ring's
  torn area share at `GroundDust.TURF_TAU` (presentation, est. from field footage), capped by the loose-soil law's mass,
  outside the fireball rings (under them it is the skirt's). It is the wave layer itself: a wide low beige layer from the
  front's passage that drifts and settles for one to two minutes (`TurfHazeTest`). The ~20 m entrainment ring alone
  gives no wide layer; the turf's whole soil supply is a brown wall (τ 30–40 at 3–5 s). Under a permeable crown the forest
  floor counts (`FarTerrain.dustY`: only foliage and air pass). On a paved road low dust remains even with almost no
  settled stock.
- Terrain: `FarTerrain.dust` caches samples per tick (rewinds too). Without a chunk the server's columns
  (`S2C.Blast.around`: beyond view, replays; without them a far roof's dust lay in a disc at roof height); the layer's terrain falls back to the nearest known; else soil at the
  tile's ground; no tile at all: at the blast height above what is under the point, lower (else a far SAM break's dust
  lies as a plate in air). Material sets the source and the cold flow's terrain.
- Power: a nuclear burst of the same surface pressure (`CloudModel.equivalentKt`: W/0.5, the nuke's wave share is half;
  Broad against Kinney–Graham within a third, `GroundDustTest`). Height above each surface is its own (a surface hit
  `CloudModel.hob` 0; a SAM break above terrain, `FarBlasts.heightAbove`; contact by what is under the point,
  `FarBlasts.overSurface`: roof and wall 0, an aircraft its height).
- The ring of display is the surface's radius. A sector puff has the one surface it was lifted from: mass-share mixing jumps between roof and street. Each charge's
  rings are counted once (cached).
- Crushed fines at the target: `CloudModel.crushed`, a second `GroundDust`, mass = what was destroyed
  (`BlastTarget.mass`) × 0.02, not from `HARD`. Total mass is preserved: the charge's fines (crater fines and, at
  contact, dust lifted under the fireball) split by COMBIC table B-9 (`CAP_SHARE`, `STEM_SHARE`, `SKIRT_SHARE`; WES TR
  EL-85-12: the buoyant top is burn products, dust lies low); the skirt shows `GroundDust.SKIRT_TOP`·W^⅓ high
  (`SKIRT_SEEN` σv). Initial area: crater with rim (2 radii), a uniform disc (estimate); no double counting in
  `underBall` or the stem. No crater above 0.1 of the products' ball radius (`CloudModel.digs`).
- Ring dust rises with the front by the share `lifted`, in phase: Kuhl's top (decimetres for a Shahed), then the layer
  grows by the air's turbulence (Briggs by class; HE has no ground-heating flash) and the wind carries it off its
  surface; what is torn off under the fireball is in the cloud.

## Heavy layer path
- A layer heavier than air spreads as a gravity current (Huppert–Simpson, R² = R₀² + 2Fr√(gM/(πρ))t, Fr 1.19;
  `GroundDust.stretch`).
- The puff's path (`GroundDust.level`): grid `PATH` 0.25–2 s, each node counted once, straight between nodes; a rewind
  rebuilds; catch-up at most `CATCH_UP` nodes a call; built from `PATH_FROM` (until then the front still lifts the ring
  and the puff's mean radius runs outward). It follows the surface under the trail if the strip's point and the puff
  share one surface (slope, yard), and across a wall never higher than the surface it was lifted from: heavy dust does
  not climb onto roofs (`GroundDust.begin`).
- The surface under the puff is the third lowest of 13 terrain samples under the trail (`GroundDust.under`,
  `FOOTPRINT` at ±σh/2, ±0.62·σh/2 and diagonals): a post or trunk holds nothing (`postsDoNotHoldTheLayer`), a gap
  catching one or two samples does not take the puff (`gullyAndSteepUpslopeKeepDustOnTheSurface`), and a trail that is
  a multiple of the block step does not land wholly on roofs.
- Down: along the surface while no steeper than 45°; past a steeper edge the faster of a heavy MTT thermal of the dust
  mass vs the puff's size (`GroundDust.fall`, checked against `Thermal`) and the lee wind (`LEE` 0.5 m per metre of
  drift: flow reattaches in ~2 heights, Castro and Robins 1977); over a slope it rides it down until it lands
  (`dustFallingOffACliffLandsOnTheSlopeBelow`).
- Up: no steeper than 45°, and only over a rise no higher than the layer's 2σv (Rottman and Simpson 1983); a higher rise
  dams it: drift and drain stop (`Track.held`) until the layer is thicker (⚠ no flow around the obstacle).
- Unknown terrain: a lying puff holds its level, a falling one falls to the last known surface (else the sector's
  lowest).
- Simpler rules each fail a test: one-point surface holds the puff on a column; a path mean lifts street dust to roofs
  (`calmStreetDustStaysInTheStreet`, `windyStreetDustStaysInTheStreet`); a flagged wall sinks it under a hill
  (`dustClimbsStepsAndHillsBehindThem`); no path memory jumps it onto a roof (`fallenDustStaysDown`); a per-step
  threshold tears it off slopes (`dustFollowsSlopes`); unknown terrain leaves it hanging
  (`fallingDustOverUnknownReliefStillFalls`). Also `dustNeverHangsOverTheVoid` (life exactly the law) and
  `roofAndGroundAreOneLaw` (a roof on all sides and bare ground give one layer).

## Stem
- Suction dust from the ground to the cloud base: `STEM_PIECES` pieces of a tube (`CloudModel.Blobs.tube`), σ from
  `STEM_FOOT` of the cap's σh at the foot (one bomb's footage) linear to `STEM_WIDTH` under the cap (DIRT-I); one width
  all the way read as one body with the cap.
- Dust at height h entered h / `STEM_INFLOW` of rise ago and drifted only since (`stemLean`): the foot stands on the
  crater and the axis bends; drifting for the whole age hung the foot 52 m off its skirt at 10 s. Dust is even by height.
- A contact burst's stem dust (crater and under-ball share) is the fireball's trail and joins ground to cloud base at
  once; an inflow-only stem's top grows from suction start (`GroundDust.drawnFrom`) at `STEM_INFLOW` × the rise, no
  higher than the base (`stemTop`, `stemRisesFromTheGround`, BLASTSEQ D09). `FarBlasts.StemRow` gives the pieces as one
  tapered segment (`Sink.segment` `taper`).
