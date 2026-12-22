# Task: the picture of the matter engine (light, detail, march)

Read first: `docs/design/matter-engine.md` (sections 1-3, 6, 9), `AGENTS.md`, `.claude/rules/client-fx.md`,
`client-pall.md`, `client-glsl.md`. Base branch and target of your PR: `claude/project-thread-rq987c` (not main).
Everything here is Minecraft: a mod's in-game smoke and dust.

Goal in Artem's words: smoke, dust and haze that look like the best real footage, near, inside and from afar, day and night, with
and without a shader pack; no grain, lumps, bands or flicker; one matter without seams.

The core exists: `client/matter/` and `shaders/matter/` solve the flow on nested bricks. You own how it is seen:
`light.csh`, `march.csh`, `coords.csh`, `noise.csh` and new shaders beside them, plus their Java in a class of your own
(`MatterPicture`, taken out of `MatterEngine.shine`/`draw`). The solver, allocator and the game's hook are the lead's; sources
and blocks belong to #970 and #969. Tell the lead in the PR when you need a change there.

It runs without the game: `tools/matter_lab/run.sh <scene> <out> [key=value]` (devtest `MatterLab`, `LabScenes`; on the CPU here;
the scene's strike is a rough push, not a weapon's law). Make yourself a way to save a state and render it again: simulating
again for each look change is the slow part.

What to reach:
1. **Detail below the cell.** Real young clouds are dense cauliflower with crisp edges down to centimetres of a near view; the
   core gives rolling billows of 3-5 cells, soft at the edge. The first version (noise carried by the flow in two phases, an
   edge the noise breaks, `shaped`) is too weak and too even. It must stay attached to the gas, keep the amount of matter,
   fade by what the cell already shows and by the pixel, show no change where a level begins or ends, and vanish in calm old haze.
2. **Light.** Sun through the matter, sky, light from the ground, forward glow at the edge toward the sun, dark soot, dust in the
   colour of its ground (a second small volume with colour may be added; keep memory in mind), flashes and fires inside the matter
   as light sources (a list of balls: place, radius, colour), night. Blocks shade: matter inside a house or a pit is dark.
3. **March.** Half resolution, per-sample random choice, temporal accumulation that holds still and in motion (no trails, no
   grain; the eye turning 180 degrees is clean in 0.25 s), upsampling that keeps block edges and see-through blocks
   (`client-fx-passes.md`), the eye inside the matter, a smooth change when a brick of another level appears or goes, motion between two
   solver steps (20 a second). Matter must be handed out for others too: transmittance at a point for layer quads and
   probes (what `heroFront`, `pallThrough` give today).
4. **Shadow on the world** and air perspective as the pall has today (`fx_pall_composite`).
5. **Cost.** Texture reads per pixel and per lit cell counted and written down; goal for the whole engine on an RTX 4060 laptop at
   2560 x 1600: one strike 2.5 ms, a 300-strike raid 8 ms.

Judge by frames beside footage: `/mnt/project-files` is not visible to you, so take footage sheets from the archive links in the
README of branch `claude/project-thread-bckbmi`, `tools/matter_scenes`. Look at your own frames critically before every
milestone: what tells it from a photograph? Fix that first.

Done: the lab scenes `strike` and `house` at 25 m, 90 m, 500 m and from inside, day, low sun and night, look like footage to a
critical eye; no level seam; the numbers of 5; build green; one independent review of the diff; then merge into the base branch
yourself and end with a DONE comment: frames, numbers, what is not done. Post milestones with frames (commit them under
`docs/design/matter/`, small jpg) after each clear step, so the lead can use the state at any time; merge useful steps early.
