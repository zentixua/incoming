---
paths:
  - "mod/src/test/**"
---

# Unit tests

- A test that takes over half a second (a sweep of a physical law, a measurement of cost) is marked `@Tag("manual")`: CI and an ordinary build leave it out, `./gradlew test -PallTests` runs it, by whoever changes that part.
- A test that needs the game's blocks or items starts them by `GameRegistries.start()`, never by `Bootstrap` itself: the tests of a process share them, and
  a wrong start fails dozens of others (`NoClassDefFoundError`).
- Never measure wall time (shared CI runners stall): use counting clocks (`WorkClock.counting`); GameTest pitfalls and the unit tests
  guarding GameTest contracts (`PayloadIdsTest`, `RecipeTagsTest`, `ClimbOutTest`): `gametest.md`.
