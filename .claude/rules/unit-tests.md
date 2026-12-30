---
paths:
  - "mod/src/test/**"
---

# Unit tests

- A test that takes over half a second (a sweep of a law, a cost) is marked `@Tag("manual")`: only `./gradlew test -PallTests` runs it, by who changes that part.
- In a sweep of thousands of moments write `if (!(…)) fail("…" + x)`: `assertTrue(…, "…" + x)` builds its message for every check that passes.
- The game's blocks and items are started by `GameRegistries.start()`, never by `Bootstrap` itself: the tests of a process share them, and a wrong start
  fails dozens of others (`NoClassDefFoundError`).
- A file a test opens outside the class path is an input of `test` in `build.gradle`, or Gradle gives an old result from its cache.
- No wall time (CI runners stall): counting clocks (`WorkClock.counting`); unit tests that guard
  GameTest contracts (`PayloadIdsTest`, `RecipeTagsTest`, `ClimbOutTest`): `gametest.md`.
