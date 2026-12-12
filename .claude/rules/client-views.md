---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/FxViews.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/SecondaryViews.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/layer/SecondaryViewsTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/layer/PallWatchViewsTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/TrailViewsTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/ViewSlotsTest.java"
  - "mod/src/devtest/java/ua/zentix/incoming/scenario/ViewFxScenario.java"
---

# Secondary camera views of the effects layer

Camera feeds (Vista TVs, other camera mods) are render invocations, not player frames. The layer itself: `client-fx.md`.

## Pitfalls
- `FxViews` remembers the true primary camera and target outside nested rendering: camera mods can replace both
  Minecraft getters. Never assume the window or the current main-target getter identifies the output.
- A secondary scope starts before nuclear fog/light preparation, saves all optical, history and plume state and
  restores its parent after `AFTER_LEVEL`. Use that invocation's `AFTER_ENTITIES` matrices: Vista restores the outer
  global matrix before dispatching `AFTER_LEVEL`.
- Validate the bound depth texture and viewport; default, renderbuffer or multisample targets skip Incoming FX with
  one INFO line, no copy/resolve fallback. Override `ScreenSize` after default uniforms at each FX shader bind.
- Secondary views use world depth only, their own LOW pall history and smoke plan, and never end the primary LOD frame
  or clear its plumes. Each holds its own volume slots, chosen by its own camera direction (`FarBlasts.Slots`, first
  met from the main view's; `ViewSlotsTest`): shared slots faded the main view's clouds in and out. Four lazy secondary histories live five seconds after last use; pin suspended scopes, retire
  replaced attachments, skip a fifth live feed rather than reallocate. The primary path keeps its storage and order.
- `NukeLight.prepared`, exposure and fog belong to the view; body flash, hearing, concussion and camera shake to the
  player. A delayed smoke worker captures its own Draw, never the currently bound view's static job.
- Secondary visibility rays have per-view tick budgets (16 terrain traces, 8 glowing-ball checks; no catch-up burst).
  Views of one frame time reuse the first one's trail point laws (`FarFlightView.LAW_T`; `TrailViewsTest`).
- Keep initializer sentinels: bloom texture/FBO arrays start at -1, never zero (the default framebuffer).
- The GPU watch is per session, not per view (`client-fx.md`, `PallWatchViewsTest`).
- Fixture: `tools/client_scenario.sh viewfx vista` (`INCOMING_VIEWFX_FEEDS=4` four TVs, `INCOMING_VIEWFX_STRIKES=100`
  raid cost; without `vista` the ordinary renderer). Vista/Moonlight are scenario-only runtime mods: no production
  dependency or camera-mod mixin.
