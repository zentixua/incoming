---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/render/*Model*.java"
  - "mod/src/main/java/ua/zentix/incoming/client/render/{QuadMesh,DebrisRenderer}.java"
  - "mod/src/main/java/ua/zentix/incoming/client/render/FarDraw.java"
  - "mod/src/main/java/ua/zentix/incoming/client/render/ProjectilePose.java"
  - "mod/src/main/java/ua/zentix/incoming/client/render/*LauncherRenderer.java"
  - "mod/src/main/java/ua/zentix/incoming/client/render/SamRenderer.java"
  - "mod/src/main/java/ua/zentix/incoming/client/render/StrikeProjectileRenderer.java"
  - "mod/src/main/java/ua/zentix/incoming/client/render/InterceptorRenderer.java"
  - "mod/src/main/java/ua/zentix/incoming/client/render/SpentBoosterRenderer.java"
  - "tools/gen_models.py"
  - "mod/src/main/resources/assets/incoming/models/**"
---

# Projectile and launcher models

## Pitfalls
- Projectile models are OBJ (`neoforge:obj` loader), additional models (`ModelEvent.RegisterAdditional`), with textures
  in `textures/block/weapon`, hence in the block atlas; they use the entity rendering path, so world light and Iris
  shaders (and their shadows) work as for entities. OBJ faces and block-based launcher models (`PartModel`: one entity
  layer per block layer, with block tint, like `renderSingleBlock`) are parsed once into `QuadMesh` (again after model
  reload); each frame only writes vertices. Custom layer buffers (`RegisterRenderBuffersEvent`) do nothing on the host:
  with Iris (even without shaders), entity buffers are its `FullyBufferedMultiBufferSource`, which accumulates all frame
  layers itself and ignores `endBatch(layer)`. Do not upload custom VBOs for entities: Iris appends its own attributes
  to entity vertices and also draws them in the shadow pass. Glowing parts use the `glow` material (`Ka 1 1 1`, baked
  light). Moving-part pivots use the same numbers in `gen_models.py` and `WeaponModels`. At distance, the same model is drawn into
  the `FarModels` atlas with its own shader in `AFTER_LEVEL` (Iris replaces shaders only while rendering the world; it
  has no shaderpack shadow); animations share one code path (`WeaponModels.Look` passes parts to `Parts`: nearby as
  vertices into the layer buffer, far away as a part and its matrices). Distant part meshes live in VRAM (`VertexBuffer`,
  like vanilla sky and chunks: this is not the entity path), uploaded on world entry (`FarRenderer` warmup); each frame
  submits part matrices and a draw call (CPU vertices cost up to 1 ms for a full B-2 in frame). Add new
  parts to `FarModelsTest` (the entire model fits in the tile sphere `TILE_RADIUS × FarLook.size`). A nearby body shorter than
  `COARSE_BELOW` pixels takes the same simplified parts (`FarModels.coarse`; a Shahed from about 70 blocks at 1080 lines, 100 at 1600): each of its vertices is written anew every
  frame, under a shader pack twice.
- Every frame has a flight's body once: its entity draws it while the path's last point is that entity's (`FlightTrack.byEntity`), else the far view. Near the
  edge of the loaded world the body passes to the far view before the edge fog (a pack's from 0.7 of the render distance) eats the entity
  (`FarView.bodyShare`). A body without an entity too near for a tile, and entities over sections not built yet, are drawn in the game's own entity pass
  (`FlightBodiesMixin`): drawn after it, a pack takes them for sky.
- Under a shader pack the parts go into `WeaponModels.SOLID` whole, through Sodium's `VertexBufferWriter` (`client/sodium/BulkQuads`): single vertices cost
  twice as much there, Iris works out every face from them. Without a pack both cost the same. Only `QuadMesh.drawAlone` may write that render type:
  Iris counts single vertices by fours and loses count when a whole mesh follows them, hence a type of our own. Iris gives single vertices their
  face's normal and leaves a whole mesh's alone: `QuadMesh.write` puts the face's normal itself, else the light on bodies changes. A block's crack buffer is shared: there `Mesh.drawPlain`. In the interface Iris leaves normals alone and a model stands still: `WeaponView` uploads it once. Each piece has a
  `MemoryStack` frame of its own (the glowing outline copies it there twice).
- Models are life-size (block = meter); `gen_models.py` builds some models in its own units and scales them down on
  output (`Model(scale=…)`). When resizing, update together: pivots in `WeaponModels`, nozzles, exhaust flames and the
  dropped booster in `ClientWeaponSpec`, `noseLength` in `WeaponSpec`, hitbox size in `ModEntities`, slots in
  `LauncherRack.slotOffset`; for the SAM rack, numbers in `SamBlockEntity` (render bounds and missile position in the tube).
