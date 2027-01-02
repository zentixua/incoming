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

- Owner is the placer (a Create `FakePlayer` carries its owner's UUID).
- Stock (`util/Magazine`): external access only inserts (any side and `null`). A hidden reserve
  slot keeps an opened Grad pack's remainder (`Magazine.stow`) while a hopper fills the exposed slots, else every rocket
  opens a new pack and drops the rest (`Munitions.take`). Mission and stock stay server-side
  (`getUpdateTag`); `loadAdditional` reads owner, stock and mission only when present, so update packets cannot erase
  them.
- Stock must cover the whole order (`Munitions.shortage`) but is charged per projectile entering the rail
  (`Munitions.pay`), so cancelled or failed rounds stay in stock and nothing returns to an unloaded chunk.
- Redstone acts like a dispenser (`TRIGGERED`, then `LauncherOrders.fire`); a failure clicks and shows the launch's own
  reason (`report`) in the status line.
- Remote linking (`LauncherLinks`): missions are assigned under player rules, only to a launcher in a ready chunk (never
  loaded for a mission), owned by the player or their side (`LauncherLinks.refusal`, `Authority` LINK first), idle. A
  launcher whose ready chunk lacks the block is unlinked (`LauncherLinks.forget`), else the remote stays in mission mode
  forever. A held right button repeats the click every 4 ticks: clicks on one launcher closer than `PRESS_GAP` are one
  press (`LauncherLinks.begins`).
- Launch follows the player-order path (`ServerActions.fromLauncher`, origin `LaunchOrigin.Fixed`), only from its rack:
  a blocked sector, unready chunk or missing block fails the launch (no distant approach). Projectiles act for the owner
  (friendliness, Cancel, active limit); owner rules go through `strike/Authority` even offline; ownerless has none. Busy
  (`LauncherOrders.busy`) while its salvo runs or its rack is not silent; `aimFixed` turns a silent rack onto the route,
  a busy one fires on its heading; a busy launcher takes no orders or missions, and `mission`/`clear` refuse it.
  `/incoming launcher <x y z>` (operator, no player rules): ready chunk only.
- A launcher salvo waits while its chunk is unready, loads it (`LaunchPlaces` area), ends if the block is gone.
- `info/` holds no foreign types: `LauncherOrders.problem` is the one "why it cannot fire" law. Owner, mission and
  refusals outside `Readout.PUBLIC_REFUSALS` show only to `Readout.privileged` (operator or friendly side; ownerless:
  operators), in Jade and the empty-hand status line; computers have no identity and always get the stranger's view
  (`MissionPrivacyGameTests`). `info/Automation`: nothing changes a mission.
- Bridges: `compat/jade` is found by Jade's `@WailaPlugin` scan, never named; `compat/computercraft` sits behind
  `isLoaded`; `OptionalModsTest` scans bytecode for other references. Neither mod is in the GameTest runtime:
  `ReadoutGameTests`, `AutomationGameTests` probe the core, `LinesTest`, `PeripheralsTest` the adapters.
- `compat/create/DisplaySources`: show computer values, never refusal text. The SAM source refreshes every
  `SamBlockEntity.SWEEP` (Create's default lags the alarm; each refresh pulses the bulb). Its name keys are invisible to
  `LangTest` (`DisplaySourceLangTest`). In `DisplayLinkGameTests` Create types sit in a nested class (test methods must
  load without Create).
- The rack exceeds a block: `FixedLauncherRenderer` overrides `getRenderBoundingBox` (else culled) and
  `getViewDistance`; the block is opaque, so light is sampled above it.
- On a Create Aeronautics craft the block sits in Sable's plot. Rack heading and rails are in plot frame; `position()`,
  `yaw()`, `rails(yaw)`, `LaunchOrigin.at(level)` and every sector ray are world values through the pose
  (`SubLevels.carrying`, `toWorld`); Sable's `clip` hits the craft's own blocks too. Never use the block position as a
  world place. An unloaded craft has no world place (`located()`): orders refuse, salvo waits. A craft launcher's salvo
  holds no `LaunchPlaces` area. Rounds ride the rail (`entity.md`). `CraftLauncherGameTests`.
- Non-Sable Create contraptions carry the block as data: the launcher does nothing while moving (stated in the guide).
