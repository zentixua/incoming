---
paths:
  - "mod/src/test/**"
---

# Unit tests

- A test that takes over half a second (a sweep of a law, a cost) is marked `@Tag("manual")`: only `./gradlew test -PallTests` runs it, by who changes that part.
- In a sweep of thousands of moments write `if (!(…)) fail("…" + x)`: `assertTrue(…, "…" + x)` builds its message for every check that passes.
- Blocks and items start by `GameRegistries.start()` (`startWithStateIds()`), never `Bootstrap` itself: a process's tests share them, a wrong start fails dozens.
- A file opened outside the class path is an input of `test` (`build.gradle`), else the cache gives an old result.
- No wall time (CI runners stall): counting clocks (`WorkClock.counting`); unit tests that guard
  GameTest contracts (`PayloadIdsTest`, `RecipeTagsTest`, `ClimbOutTest`): `gametest.md`.
