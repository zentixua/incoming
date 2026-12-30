# Design: nuclear ruins on blocks (`nuclear/world/`)

How a nuclear strike's wave and light turn Minecraft blocks into ruins. Physics and numbers of the nuke itself:
`DESIGN-nuke.md`; scheduling, memory and pitfalls: `.claude/rules/nuclear-world.md`, `nuclear-flash.md`. Every law below except the crater
(`CraterJob`, server thread under the budget) runs off the server thread (`RuinWorkers`) on block properties the server
published (`Blast.Props`) and gives the same plan in
advance, on site, from disk and in any chunk order.

## Pressure (`Blast`)
- Pressure reaches only faces beside sky-connected air: above tops, 4 blocks into openings, and past breaches through
  connected air in columns ± 9. Bunkers, sealed caves and basements stay.
- What breaks is decided by the destruction library's strength law (`destruction.law.Break`), the same as for every other
  explosion: the block's material, thickness, weight, span and supports. The nuke brings only its load (`WaveLoad`):
  first the reflected blow on faces turned to the burst until relief from the edges clears it (3S/U), then, through the
  positive phase, the whole overpressure on a closed room or the drag of the wind on what the wave flows round.
- The law sees 7 blocks around the asked one (`Blast.SEEN`; farther counts as held), so any chunk's plan gives the same
  answer. A plate is up to 4 blocks deep (`THICK`) and goes through its whole thickness; thicker is a mass and stands:
  a bunker with 4 blocks of roof holds, 2 blocks over a room cave in. A pane (glass, a door) spans its own cell, so it
  breaks before a mass too (glass set in a floor or in the face of a thick wall), and what it covered answers for itself.
- Tall narrow elements (≤ 6 along the axis, ground ≤ 4; `H ≥ 4t`, H counted while air is behind) topple when the wind
  bends them off at the foot, or when the wave took what braced them and they are too tall to stand alone (Greenhill's
  height, `WaveLoad.standsAlone`). What stood as tall before the wave, or carries something on its top, stands on.
- Rounds: the second breaks what stood behind first breaches (≤ 6 wide, ground 4); the third goes through all
  neighbours' breaches (`remnants`).
- Trees (log column with leaves, ≤ `Blast.MAX_TRUNK`) fall only whole, with the chance from `ForestBlowdown`
  (Glasstone fig. 5.146; drag reaches past ∛W, conifers stronger; `ForestBlowdownTest`). Other logs are timber like
  planks, 5 psi. A broken log that was not felled (`Collapse.markFelled`) starts the support pass and lands as rubble.

## Support (`Collapse`)
- 0-1 traversal from supports (up 0, sideways and down +1, ≤ 8). Supports: bearing blocks at the window bottom no higher
  than their chunk's ground, plus fixed blocks (strength < 0 or ≥ 50, `Props.fixed`).
- A chunk's ground (`ChunkShot.ground`) is the lowest top of the chunk and the eight around it, if at that height at least half of their columns are solid
  for 16 blocks down; else that is a roof or a platform, and the ground is what lies under the air below it
  (over the void the platform is the land; land over a cave wider than the half is taken for a roof, not physical). It lies below the chunk's own first- and
  second-round breaks. It never depends on the plan's window; only the window's bottom layer still does.
- A block holds within `Props.span`; ground inside structures (masonry) holds only if its support did not lengthen.
  Masonry that held as a row between supports and no longer does becomes a cantilever and falls. Its fall repairs
  distances only through itself (`reroute`). Row ends support only with a span. Masonry cascades more than two spans
  from their chunk do not cross chunk lines (rare).
- A block falls if the wave removed its support (it was within span, or the distance grew by ≥ 3); falling blocks
  support nobody. Structures unsupported before the strike (a tower that leans or twists steps sideways more than 8
  times) cascade only from broken blocks. Ground laid as floors and walls goes with them; a mass of it (a solid cube of
  `Collapse.MASS`) does not, so natural arches and overhangs that thick stand, whatever falls off them
  (`leaningTowerLeavesNoFloorsInTheAir`, `groundMassStandsInTheAir`).
- After the fall a tower core or pier up to 3 blocks wide with nothing left beside it falls if it is taller than it can
  stand alone (`Collapse.alone`).
- Leaves without trunks fall; water bodies up to `Collapse.MAX_DRAIN` positions and `DRAIN_WIDTH` wide with a breached
  bottom drain; attached blocks follow; liquids beside a breach tick.

## Rubble (`Debris`)
- A share of fallen blocks (0.12) lands as own-material rubble, drifted by the decaying blast wind (0.2 m fragments) and
  by fall height. Drift is exact within 8 blocks; farther drift is exported and each chunk imports `importFraction` of
  its own exports.
- Containers fall straight with their contents (`RuinPlan.moves`; `SLOW` states go through the world). Rubble rests at
  the angle of repose (`repose`); only piles roll, and only onto open ground (air, plants, thin snow), else a container
  loses items (`DebrisTest`).

## Crater (`CraterJob`, `CraterGround`)
- The bowl starts from each column's ground, never its top ground-tagged block (terracotta floors, roof gardens).
- `CraterGround.fit` fits a plane through the low surface around the bowl; `base` walks up from 3 below it: non-ground
  under ground thinner than 6 (or, with a built block, thinner than tall, or within 3 of the plane) is a building; ground
  columns and hill interiors (ores, caves, mineshafts) keep their surface; the rim is per column
  (`groundBurstDigsCraterProfile`, `CraterGroundTest`).

## Light on the ground (`RuinPlanner.finish`, `Grid`)
- The trace sits on the highest supporting block. The wave strips turf (`STRIP_PSI`). Light (`Grid.lit`: fluence ×
  visible share of the ball × `incidence`; slope gain ≤ ×2.5 for scorch, plants and biomes only; penumbra `LOW_SUN`; fade
  to zero at `ruinRadius` over `EDGE_FADE`) burns plant columns (`PLANT_Q`, `nuke_plants`), turf to dirt (`BURN_Q`),
  podzol (`CHAR_Q`); snow melts and `snowy` follows.
- Curves are lognormal (`model/Fragility`); spatial noise `model/WorldNoise` (one layer per consequence, patches ≥ 12)
  plus a position hash, ±2.5σ.
- `RuinPlanner.scorch` gives the trace without ruins from one snapshot (ground: highest supporting non-log, ≥ 16 below
  the lowest support; none under deep water) for distant LODs.
- Ignition (`RuinPlanner.land` → `fire`) compares facing exposure `min(q, lit)` with `ThermalModel.ignite(yield)`.
- `FlashFaces` (DESIGN-nuke §3.7) chars open faces toward the sphere (`Props.flash`, `FlashChar`); a face under a full
  original neighbour stays clean (`Grid.sees`).
- `ScorchedBiomes` (`singed|scorched|charred`): average light per 4×4 cell from 8 below its lower ground quartile up.
- Flash-layer fires: dry fuel only (`Kindling`: `pulse_paper`, `pulse_fabric`, `pulse_dry`), on a ray to the ball
  through air, glass (`GlassPath` ×0.8 once per window) and no-collision cells; turf only in cured cells with downfall
  ≤ `DRY_DOWNFALL`; chance `PulseIgnition.share`. Writes wait for ignition light at the chunk's nearest point
  (`FireballModel.thermalFraction`; pulse 10·t_max).

## Conventional strikes
Conventional strikes do not use it: they break and fall by the destruction library (`mod/effects/src/destruction`).
