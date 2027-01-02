---
paths:
  - "mod/src/main/java/ua/zentix/incoming/compat/{SableTerrain,SubLevels}.java"
  - "mod/effects/src/base/java/ua/zentix/base/api/Craft.java"
  - "mod/effects/src/base/java/ua/zentix/base/{compat,mixin/sable}/**"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/**"
  - "mod/src/main/java/ua/zentix/incoming/warhead/**"
---

# Sable (Create Aeronautics craft)

Explosions at craft: `warhead.md`.

## Pitfalls
- Sable 2.0.5–2.0.6 crashes ("assembly attempted inside plot of already removed sub-level") when a craft splits into
  many pieces and a removed piece's plot is reused. `SubLevelSplitGuardMixin` (base library, so the explosions mod alone has it too) on
  `SubLevelHeatMapManager.split` swallows only that (`compat/SplitGuard`). Mixins are `required: false` (failure only
  warns), so each has a GameTest (`craftSplitIsGuarded`).
- Each block change makes Sable read neighbours up to 2 blocks (`NuclearTickets.SABLE_REACH`): write only where
  adjacent chunks are ready (`neighbourhoodLoaded`, `aroundLoaded`), else it loads one synchronously. Writes bypassing
  `setBlock` call `SableTerrain.changed` under the same rule; `FlashScorch` checks before background work and again
  before writing (`flashLayerWaitsNeighboursAtCraft`, `flashLayerRechecksNeighboursBeforeWrite`).
- Sable reads block-entity collision shapes at `BlockPos.ZERO` (`VoxelNeighborhoodState`), loading chunk (0, 0)
  synchronously (Zearth: 50–140 ms per ruin block). `NuclearTickets.ORIGIN` holds it during nuclear and impact work
  (blasts, collapse); drop the hold once `sableShapeLoadsOrigin` fails.
