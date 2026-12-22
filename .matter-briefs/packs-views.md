Task matter-packs-views. Repo zentixua/incoming, a Minecraft game mod. Base branch and PR target: `claude/project-thread-rq987c` (the matter engine's integration branch). Work on your own branch, open the draft PR against that base.

Goal. The engine of volumetric matter (docs/design/matter-engine.md, docs/design/matter/*.md, client/matter/) must look right and break nothing everywhere the player can see it, not only in a plain vanilla frame. Check in the game and fix what is wrong:
1. A shader pack through Iris (the project's usual test packs; tools/client_scenario.sh and .claude/rules/client-scenario.md, client.md, client-fx-passes.md say how): the cloud is there, its colour, brightness and shadow fit the frame by day, at dusk and at night, no wrong depth, no broken GL state after it.
2. Behind and in front of glass, ice, water; a cloud over water; the eye under water; in fog, rain and night.
3. A camera feed (projectile camera, in-game screens): own past, no step of the engine, no smear.
4. World exit, dimension change, resource reload, window resize, pause, `/tick freeze`, `/tick rate`, a Flashback seek back and forth where it can run here (`replay.md`): nothing jumps, doubles, leaks or stays behind.
5. OpenGL without 4.3 or a failed shader: the game goes on, one clear log line, one chat line for the player as the nuclear volume has today (`PallPass`, `GpuWatch`; the engine's own watch is `MatterCost`), and the guide says what the player then sees.
6. Memory: GPU memory for LOW, MEDIUM and HIGH counted and written into docs/design/matter/picture.md; everything is freed when the air is clean for some minutes.

Limits. The solver, sources and blocks belong to others: report defects there with the scene and the number, do not redo them. On llvmpipe a step takes seconds, so choose few, telling frames (`INCOMING_MATTER=exact`, fewer bricks by `INCOMING_MATTER_BRICKS`). Everything of Minecraft's and other mods' state is restored after the pass. Push small commits, merge the integration branch often; the lead merges. No release, nothing public.

Done: a contact sheet of the cases above, defects fixed with a test where one can hold them, `./gradlew build` green, one review by a fresh agent with its serious findings fixed.
