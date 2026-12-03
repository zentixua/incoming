---
paths:
  - "mod/src/main/java/ua/zentix/incoming/launcher/**"
  - "mod/src/main/java/ua/zentix/incoming/entity/Launcher.java"
  - "mod/src/main/java/ua/zentix/incoming/entity/LaunchQueue.java"
  - "mod/src/main/java/ua/zentix/incoming/entity/LauncherMount.java"
  - "mod/src/main/java/ua/zentix/incoming/strike/LaunchOrigin.java"
  - "mod/src/main/java/ua/zentix/incoming/util/Magazine.java"
  - "mod/src/main/java/ua/zentix/incoming/client/render/FixedLauncherRenderer.java"
  - "mod/src/test/java/ua/zentix/incoming/entity/LaunchQueueTest.java"
  - "mod/src/devtest/java/ua/zentix/incoming/gametest/FixedLauncherGameTests.java"
  - "mod/src/main/java/ua/zentix/incoming/info/**"
  - "mod/src/main/java/ua/zentix/incoming/compat/jade/**"
  - "mod/src/main/java/ua/zentix/incoming/compat/computercraft/**"
  - "mod/src/main/java/ua/zentix/incoming/compat/create/**"
  - "mod/src/devtest/java/ua/zentix/incoming/gametest/DisplayLinkGameTests.java"
  - "mod/src/devtest/java/ua/zentix/incoming/gametest/ReadoutGameTests.java"
  - "mod/src/devtest/java/ua/zentix/incoming/gametest/AutomationGameTests.java"
---

# Fixed launcher (`launcher/`)

## Structure
- `entity/Launcher`: logic shared by `LauncherEntity` (trailer) and `FixedLauncherBlockEntity` (`LauncherRack` on a
  `LauncherMount`, `LaunchQueue`; turns only a silent rack, only by > 15°).
- `FixedLauncherBlockEntity`: owner is the placer (a Create mechanism's `FakePlayer` carries its owner's UUID). Stock
  `util/Magazine` (as SAM): 9 exposed slots for rack weapons (`Mission.accepts`: not B-2/ICBM); external access inserts
  only (any side and `null`); breaking drops stock. A hidden reserve slot holds an opened Grad pack's remainder
  (`Magazine.stow`) while a hopper keeps exposed slots full; otherwise every rocket would open a new pack and drop the
  rest (`Munitions.take` takes opened packs first, opens a stack last). Mission and stock stay server-side
  (`getUpdateTag`).
- Redstone as a dispenser: rising edge (at its position or above) sets `TRIGGERED`, a tick 4 ticks later issues one
  order (`LauncherOrders.fire`); failure clicks (`levelEvent(1001)`) and puts the launch's own reason (e.g. "sector
  blocked", from `report`) in the status line.
- Remote linking: right-click with the remote (`LauncherLinks`, component `incoming:launchers`, ≤ 16 `GlobalPos`). While
  linked, "Fire" assigns missions (`LauncherOrders.assign`) under player rules: launcher in this world, ready chunk
  (never loaded for a mission), owned by the player or their side (`LauncherLinks.refusal`, `Authority` LINK first),
  idle; target within `map_range`, route within weapon range of it. A launcher whose ready chunk lacks the block is
  unlinked (`LauncherLinks.forget`), else the remote stays in mission mode forever.
- Launch follows the player-order path (`ServerActions.fromLauncher`, origin `LaunchOrigin.Fixed`). It launches only
  from its rack (`StrikeService.Stand`; `aimFixed` turns a silent rack onto the route, a busy one fires on its heading;
  `aimedFixed` for MLRS/Lancet); blocked sector, unready chunk, missing block fail the launch (no distant approach),
  reason in `report`. Projectiles act for the owner (`/team` friendliness, their Cancel, their active limit); no salvo
  lines to the owner (`Salvo.reporter`). Owner rules via `strike/Authority` even offline; ownerless has none. Stock must
  cover the whole order (`Munitions.shortage`) but is charged per projectile entering the rail (`Munitions.pay`), so
  cancelled or failed rounds stay in stock and nothing returns to an unloaded chunk. Busy (`LauncherOrders.busy`) while
  its salvo runs or its rack is not silent: no orders, no missions (`StrikeService` launches only the rack's weapon).
- `info/` (no foreign types): `LauncherOrders.problem` is the one "why it cannot fire" law (`fire` = `problem` +
  launch). `Readout` builds Jade lines server-side; owner, mission and refusals outside `Readout.PUBLIC_REFUSALS` only
  for `Readout.privileged` (operator level 2 or `Sides.friendly` with the owner; ownerless: operators). Same rule for
  the empty-hand status line and computers (no identity: stranger's view; `MissionPrivacyGameTests`). `info/Automation`:
  CC:Tweaked tables and `fire`; nothing changes a mission.
- Bridges: `compat/jade` (found by Jade's `@WailaPlugin` scan, never named), `compat/computercraft`
  (`PeripheralCapability` behind `isLoaded("computercraft")`; API compiled at 1.113.0); `OptionalModsTest` scans
  bytecode for other references. Neither mod is in the GameTest runtime: `ReadoutGameTests`, `AutomationGameTests` probe
  the core, `LinesTest`, `PeripheralsTest` the adapters.
- `compat/create/DisplaySources` (behind `isLoaded("create")`): Create `display_source` registry plus
  `DisplaySource.BY_BLOCK_ENTITY` (in `enqueueWork`); show computer values, never refusal text. SAM source refreshes
  every `SamBlockEntity.SWEEP` (Create's 100-tick default lags the alarm up to 5 s; each refresh pulses the bulb). Name
  keys `incoming.display_source.<registry name>` are invisible to `LangTest` (`DisplaySourceLangTest`). In
  `DisplayLinkGameTests` Create types sit in a nested class (test methods must load without Create); devtest compiles
  against Ponder (`VirtualBlockEntity`).
- `/incoming launcher <x y z>` (operator, no player rules): ready chunk only; `mission`/`clear` refuse a busy one.

## Pitfalls
- The rack exceeds a block: `FixedLauncherRenderer` overrides `getRenderBoundingBox` (else culled) and `getViewDistance`
  160; the block is opaque, so light is sampled above it.
- A launcher salvo waits while its chunk is unready, loads it (`strike/LaunchPlaces` `AreaLoader` area for the salvo),
  and ends if the block is gone (a broken launcher already dropped its stock).
- On a Create Aeronautics craft the block sits in Sable's plot grid, far from the craft. Rack heading (`rackYaw`) and
  rails are in plot frame; `position()`, `yaw()`, `rails(yaw)`, `LaunchOrigin.at(level)` and every sector ray
  (`LaunchSite.clearAhead` on `entity/Rails`; Sable's `clip` hits the craft's own blocks too) are world values through
  the pose (`SubLevels.carrying`, `toWorld`). Never use the block position as a world place. An unloaded craft has no
  world place (`located()`): orders refuse, salvo waits. A craft launcher's salvo holds no `LaunchPlaces` area (plot
  chunks are Sable's; an area would trail the craft). Rounds ride the rail (`entity.md`). `CraftLauncherGameTests`.
- Non-Sable Create contraptions carry the block as data: the launcher does nothing while moving (guide-stated limit).
- `loadAdditional` reads owner, stock and mission only when present: update packets must not erase them.
