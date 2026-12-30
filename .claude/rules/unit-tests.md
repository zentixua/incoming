---
paths:
  - "mod/src/test/**"
---

# Unit tests

- A test that takes over half a second (a sweep of a physical law, a measurement of cost) is marked `@Tag("manual")`: CI and an ordinary build leave it out, `./gradlew test -PallTests` runs it, by whoever changes that part.
- A test of code that holds blocks or items is marked `@ExtendWith(Vanilla.class)` (the game's registries), one that reads settings
  `@ExtendWith(TestConfig.class)` (their defaults, in memory). Never `Bootstrap.bootStrap()` by itself: without the stub of the mod list `Blocks` fails to
  initialize, and dozens of unrelated tests of the same process with it (`NoClassDefFoundError`).
- Never measure wall time (shared CI runners stall): use counting clocks (`WorkClock.counting`); GameTest pitfalls and the unit tests
  guarding GameTest contracts (`PayloadIdsTest`, `RecipeTagsTest`, `ClimbOutTest`): `gametest.md`.
