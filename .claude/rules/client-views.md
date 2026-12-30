---
paths:
  - "mod/effects/src/scene/java/ua/zentix/scene/view/FxViews.java"
  - "mod/effects/src/scene/java/ua/zentix/scene/view/SecondaryViews.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/LayerView.java"
  - "mod/src/test/java/ua/zentix/scene/view/SecondaryViewsTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/TrailViewsTest.java"
  - "mod/src/devtest/java/ua/zentix/incoming/scenario/ViewFxScenario.java"
---

# Secondary camera views of the effects layer

Camera feeds (Vista TVs, other camera mods) are render invocations, not player frames. The layer itself: `client-fx.md`.
The scene library keeps the scopes (`scene.view.FxViews`: world entry, frame, tick and exit are its own events); whoever draws after the world says what one
view keeps (`FxViews.keep`): `LayerView` ours, the plain scene its distances, light round the eye, picture and fog. What a pass keeps of a view stands in one object of its own
(`State` in `FxLayer`, `FxBloom`, `HalfPass`, `HeatPass`, `WaterDecal`, `LayerTimes`), and another view puts its object in that place: a new field of a frame goes into it, never beside it as a static.

## Pitfalls
- Who draws among the world, before `AFTER_LEVEL`, draws into `FxViews.surface(camera)`, never `getMainRenderTarget`: a camera mod may draw into a framebuffer of its own.
  Null: this view gets nothing. `incoming.viewfx.fire` (`INCOMING_VIEWFX_FIRE=1`) checks it with flames, in Vista and in such a framebuffer.
- `FxViews` remembers the true primary camera and target outside nested rendering: camera mods can replace both
  Minecraft getters. Never assume the window or the current main-target getter identifies the output.
- A secondary scope starts before nuclear fog/light preparation, saves all optical, history and plume state and
  restores its parent after `AFTER_LEVEL`. Use that invocation's `AFTER_ENTITIES` matrices: Vista restores the outer
  global matrix before dispatching `AFTER_LEVEL`.
- Validate the bound depth texture and viewport; default, renderbuffer or multisample targets skip Incoming FX with
  one INFO line, no copy/resolve fallback. Override `ScreenSize` after default uniforms at each FX shader bind.
- Secondary views use world depth only, their own targets, and never end the primary LOD frame
  or clear its plumes. Each has its own pictures of the engine's matter (`MatterView` in `MatterPass.ViewState`). Four lazy secondary histories live five seconds after last use; pin suspended scopes, retire
  replaced attachments, skip a fifth live feed rather than reallocate. The primary path keeps its storage and order.
- `NukeLight.prepared`, exposure and fog belong to the view; body flash, hearing, concussion and camera shake to the
  player.
- Secondary visibility rays have per-view tick budgets (16 terrain traces, 8 glowing-ball checks; no catch-up burst).
  Views of one frame time reuse the first one's trail point laws (`FarFlightView.LAW_T`; `TrailViewsTest`).
- Keep initializer sentinels: bloom texture/FBO arrays start at -1 (`FxBloom.State`), never zero (the default framebuffer).
- The GPU watch is per session, not per view (`client-fx.md`).
- Fixture: `tools/client_scenario.sh viewfx vista` (`INCOMING_VIEWFX_FEEDS=4` four TVs, `INCOMING_VIEWFX_STRIKES=100`
  raid cost; without `vista` the ordinary renderer). Vista/Moonlight are development-only mods: no production
  dependency or camera-mod mixin. Without Incoming, or in a second: the sandbox's `snap <name> <distance> …` draws the moment by another camera.
