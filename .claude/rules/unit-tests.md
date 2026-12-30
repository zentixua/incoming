---
paths:
  - "mod/src/test/**"
---

# Unit tests

- A test that takes over half a second (a sweep of a physical law, a measurement of cost) is marked `@Tag("manual")`: CI and an ordinary build leave it out, `./gradlew test -PallTests` runs it, by whoever changes that part.
- In a sweep of thousands of moments write `if (!(…)) fail("…" + x)`: `assertTrue(…, "…" + x)` builds its message for every check that passes.
- Unit tests share one JVM: a test calling `Bootstrap.bootStrap()` first stubs the mod list as `PackDocsTest` does (`if
  (LoadingModList.get() == null) LoadingModList.of(…)`), else `Blocks` init fails and dozens of unrelated tests fail
  with `NoClassDefFoundError`.
- No wall time (CI runners stall): counting clocks (`WorkClock.counting`); GameTest pitfalls and the unit tests
  guarding GameTest contracts (`PayloadIdsTest`, `RecipeTagsTest`, `ClimbOutTest`): `gametest.md`.
