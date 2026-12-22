# Task: independent review of the matter engine design

You are an executor of Artem's Incoming project (Minecraft 1.21.1 NeoForge mod); all matter here is in-game smoke and dust.
You did not write this design and owe it nothing. Read `docs/design/matter-engine.md` on branch
`claude/project-thread-rq987c`, run and read `tools/matter_lab` (its solver), and check the mod's code where the design leans on it
(`client/fx/layer/PallPass.java`, area rules `client-pall.md`, `client-fx-passes.md`, `server-chunks.md`, `docs/design/time.md`).
Past attempts as evidence: `docs/design/smoke-options.md` on `claude/smoke-options`, `docs/design/smoke-grid-probe.md` on
`claude/smoke-probe-grid`, `docs/design/smoke-probe-p2/STATUS.md` on `claude/smoke-probe-p2`.

Goals the design must meet (approved by Artem): real look judged by footage; one matter without seams from the first second to
the last haze, shape from air motion; everything grows from its cause; matter knows blocks (walls, doors, pits, changes at
once); plausible life; good near, inside, far, day, night, with and without shader packs, no grain, lumps, bands, flicker; frame
cost fits what is seen, hundreds of strikes fine; players see about the same, late joiners too. The nuclear mushroom comes next and
must fit. Mac is not required.

Attack it: where would it fail in the game? Check above all, by arithmetic or a small experiment in the lab, not by opinion:
nested levels with separate time steps (mass and pressure at their edges, two strikes and a house across an edge);
flux-form transport at large steps near walls; one V-cycle in brick-local multigrid over a town-wide region; how a cell budget
behaves in a 300-strike raid (what the player sees when it runs out); brick allocation latency at the first second of a blast; the
cost estimate (count reads in the lab shaders); near look at 25 m from 0.5-1 m cells; old smoke over 10 minutes; late join; the
wide nuclear haze over hills; march cost and grain; GL state with Sodium, Iris, Veil; what is missing.

Deliver: a draft PR into `claude/project-thread-rq987c` with `docs/design/matter-engine-review.md`: findings by severity (blocks the
probe / must be answered before parallel work / minor), each with evidence and a concrete fix, then a verdict. Say plainly if a
different method would meet the goals better, and show why. First comment: the serving model. Last comment: DONE. No merge, no
code in the mod.
