---
paths:
  - "mod/src/test/**"
---

# Unit tests

- A test that takes over half a second (a sweep of a physical law, a measurement of cost) is marked `@Tag("manual")`: CI and an ordinary build leave it out, `./gradlew test -PallTests` runs it, by whoever changes that part.
- A check inside a sweep of thousands of moments is `if (!(…)) fail("…" + x)`: `assertTrue(…, "…" + x)` writes its message for every one that passes too, and that was nine
  tenths of the dearest test. Blocks of a test town lie in fastutil maps, not `HashMap<Long, …>`: their keys fall into few of its bins.
- Unit tests share one JVM: a test calling `Bootstrap.bootStrap()` first stubs the mod list as `PackDocsTest` does (`if
  (LoadingModList.get() == null) LoadingModList.of(…)`), else `Blocks` init fails and dozens of unrelated tests fail
  with `NoClassDefFoundError`.
- Never measure wall time (shared CI runners stall): use counting clocks (`WorkClock.counting`); GameTest pitfalls and the unit tests
  guarding GameTest contracts (`PayloadIdsTest`, `RecipeTagsTest`, `ClimbOutTest`): `gametest.md`.
