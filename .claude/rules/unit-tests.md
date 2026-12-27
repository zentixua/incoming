---
paths:
  - "mod/src/test/**"
---

# Unit tests

- A test that takes seconds is cut to fewer samples, or marked `@Tag("manual")`: CI and an ordinary build leave it out, `./gradlew test -PallTests` runs it.
- Unit tests share one JVM: a test calling `Bootstrap.bootStrap()` first stubs the mod list as `PackDocsTest` does (`if
  (LoadingModList.get() == null) LoadingModList.of(…)`), else `Blocks` init fails and dozens of unrelated tests fail
  with `NoClassDefFoundError`.
- Never measure wall time (shared CI runners stall): use counting clocks (`WorkClock.counting`); GameTest pitfalls and the unit tests
  guarding GameTest contracts (`PayloadIdsTest`, `RecipeTagsTest`, `ClimbOutTest`): `gametest.md`.
