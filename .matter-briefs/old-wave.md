Task matter-old-wave. Repo zentixua/incoming, a Minecraft game mod. Base branch and PR target: `claude/project-thread-rq987c` (the matter engine's integration branch). Work on your own branch, open the draft PR against that base.

Goal. The engine of volumetric matter (docs/design/matter-engine.md, docs/design/matter/*.md, client/matter/) now draws the nuclear blast wave's ground dust and the fire zone's haze in the game (`MatterGame.nuclear`, `NuclearHaze`, `GroundWave`, `Waves`, `Breach`). The old models of the same things must go, whole: groups C (dust wave) and D (fire-zone haze) of the inventory below, plus `BlastDust` (breach streaks). The mushroom, stem, firestorm glow, condensation and water column stay on the old drawer; they are the next step.

Group C: `DustWallPass`, `DustSources`, `client/nuclear/DustGround`, `DustMaterialTiles`, `SourceMaterial`, `DustNoise`, `DustIntervals`, `DustWallDiag`, `dustwall.glsl`, `wall_layer.glsl`, `fx_dustwall*`. Rewire first: pall composite and ray ends (`fx_dustwall_limit`), `fx_probe`, the mushroom's ground under it (`PallField.drawnTau`), `PallField.drawnTop`, dust at the eye (`NukePall.eyeDust`), diagnostics hero and pall borrow from `DustWallDiag`.
Group D: the haze row of `PallField` and its shader branches.

Must keep answering: `NukePall.muffle` (sound inside dust), `PallField.ashRate/paperRate/fireLight/visible`, late join and replay seek, terrain readers (`FarTerrain`, `DustHeightCache`, `util/DustGround`, `Terrain.dustTop`, `GroundChanges`), server and network (packets are only ever appended). Where such an answer needs "how much dust is here", take it from the law (`GroundWave`, `NuclearHaze`), not from a kept old model; dust at the eye comes from the engine's own march.

Limits.
- `MatterGame.ON` stays a developer switch for the conventional events until another executor (matter-sources, branch claude/task-hvao7g) removes groups A and B: do not touch hero volumes, matter rows, ribbons, veil. For the nuclear wave remove the switch's branches: only the engine draws it.
- Do not change how the mushroom looks. Compare a sandbox frame before and after (`tools/sandbox.sh`, `INCOMING_MATTER=exact`, see .claude/rules/client-scenario.md); on llvmpipe an engine step takes seconds, so take few frames.
- Remove tests, tools, settings text and rules that only served the deleted models (`.claude/rules/dust-wave.md`, `client-pall.md`, the list in AGENTS.md, docs/guide both languages: nuke.md dust-wave paragraphs and not-physical.md row, stating only what the engine does and what you checked).
- Push small commits; merge the integration branch often. The lead merges. No release, nothing public.

Done: the code is gone with no dead branch left, `./gradlew build` and the nuclear GameTests green, before/after frames and the count of removed lines in the PR, one review by a fresh agent with its serious findings fixed.
