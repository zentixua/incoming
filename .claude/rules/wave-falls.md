---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/WaveFalls.java"
  - "mod/src/main/java/ua/zentix/incoming/client/VoxyHold.java"
  - "mod/src/main/java/ua/zentix/incoming/client/map/VoxyCells.java"
  - "mod/src/main/java/ua/zentix/incoming/mixin/voxy/**"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/FarAhead.java"
  - "mod/effects/src/destruction/java/ua/zentix/destruction/client/sweep/**"
  - "mod/effects/src/destruction/resources/assets/zentix_effects/shaders/sweep/**"
---

# Houses break as the nuclear wave passes

- **Way.** A chunk's ruins come before the wave (`ruins-ahead.md`; chunks nobody holds: `FarAhead`). `client/WaveFalls` takes what goes (old minus ruin), `Cut` makes it slabs and pieces
  with the blocks' own faces in the background, `Sweep` moves and draws them on the card alone: a piece's place is a closed formula of the time since the blow, nothing is kept from frame
  to frame. The pieces stand in the place of the house from the moment the world shows its ruins (`Batch.shown`). Needs Sodium; far away also Voxy.
- **One rule at any distance:** the smallest thing cut takes about six pixels (cells of 1 to 16 blocks), by the camera, so a zoom counts by itself; what falls by less than two pixels
  only changes to its ruins. The fuller the card, the coarser what comes next. No limit in blocks and no special case for a view.
- **Hidden pieces are not drawn** (`Hides`): `hide.csh` makes squares of the farthest depth from the last frame, `piece.csh` drops what lies behind them or in thick smoke. Only while the depth
  of exactly the last frame is known (`SceneDepth.made`).
- **Past the world's far plane** pieces are drawn with Voxy's projection into its depth (`LodTarget`), before the entities. Clamped to the far plane they were all lost: Voxy pins its whole
  far terrain one step before it. A piece counted as drawn is not yet seen: check far away with ground behind the pieces, not sky or houses still standing.
- **Voxy meshes the ruins in flight** (`VoxyHold`): given at the burst, a city's 11 000 chunks took all cores for twenty seconds and houses stood whole meanwhile. Now it gets the blocks early, the finished
  meshes of a held square (512 blocks) wait, and go to the card when the first house in it is about to break. A chunk still standing in the world keeps out of the far picture
  once its ruins were sent (`NuclearWorld.shownRuined`), or its scorched copy puts the house up again. A strike called off: `FarAhead.undo` sends the land as it stands.
  Known gap: Voxy saves the blocks at once, so a world left in the last seconds of a flight shows far ruins there until the strike lands.
- **Shaders.** NVIDIA takes no int among the floats of `mix` and `clamp`: float literals only. llvmpipe reads one level for all lanes in a `texelFetch` whose level differs: constant levels (`farAt`).
- **Lab** (`StreetPart`): `street`, `streetlaunch`, `falls info|voxy|all|keep`, `fallsplay <s> [pace]` (pace 0 holds the moment). Off: `-Dincoming.falls.off=true`; faces drawn:
  `-Dincoming.falls.count=true`.
