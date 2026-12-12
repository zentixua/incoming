---
paths:
  - "mod/src/main/java/ua/zentix/incoming/target/Sides.java"
  - "mod/src/main/java/ua/zentix/incoming/api/SideResolveEvent.java"
  - "mod/src/main/java/ua/zentix/incoming/compat/ftbteams/**"
  - "mod/src/main/java/ua/zentix/incoming/compat/opac/**"
  - "mod/src/test/java/ua/zentix/incoming/api/SideResolveEventTest.java"
  - "mod/src/test/java/ua/zentix/incoming/compat/{ftbteams,opac}/**"
  - "mod/src/devtest/java/ua/zentix/incoming/gametest/SideGameTests.java"
---

# Sides (`target/Sides`, `api/SideResolveEvent`)

- One key per player; friendly = same UUID or equal keys; null owner friendly to nobody. Every friend-or-foe rule asks
  `Sides`, never `isAlliedTo` or pairwise team tests. Exception: damage keeps vanilla PvP and `/team` friendly fire
  (`Player.canHarmPlayer` in burn/flash paths).
- Key per cache miss via `SideResolveEvent` (first answer wins): vanilla team `HIGH`, `compat/ftbteams` `NORMAL`
  (personal team abstains), `compat/opac` `LOW`; default `incoming:player/<uuid>`.
- Cache: unsaved overworld attachment `SIDES`, invalidated by static `Sides.EPOCH` (scoreboard listener, FTB events,
  `invalidate()`), login/logout and `RECHECK` (the bound for OPAC, which has no event). A nameless entry is re-asked once
  named. A radar sweep asks at most once per owner per cache lifetime; contacts keep the key that recorded them.
  `SideGameTests` (`TestParties` mimics the absent mods), `FtbTeamsSidesTest`, `OpacSidesTest`, `OptionalModsTest`.
