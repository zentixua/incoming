# matter-speed, cloud part
Budget: time 10h, cpu 12h, gpu 60m

This continues PR #989 (branch `claude/matter-speed`), begun on the laptop. Read its description, comments and commits first, and go on in that branch and PR.

## Goal
Make the volumetric matter engine of Incoming fast enough for the game on Artem's RTX 4060 Laptop, with the picture kept. Artem, 22.12: smoke must have a justified frame cost, far cheaper than near, and hundreds of strikes must work. Artem, 22.12 12:24 UTC (translated): "work in the cloud, use the laptop only when necessary"; another project of his uses the same card with equal right. He asked for the deep-debug method. Follow the `deep-debug` skill: real time per pass first, the cause named with a number, then the fix, before and after on the same rig.

## Where things are
- Repo zentixua/incoming. Integration branch `origin/claude/project-thread-rq987c`; your branch `claude/matter-speed`. Its PR goes into the integration branch, never into main. Merge the integration branch in when it moves: a large deletion of old smoke models (#987) is on its way.
- Read first: .claude/rules/matter.md, docs/design/matter-engine.md, docs/design/matter/*.md. Code: client/matter/*, shaders/matter/*. Lab: tools/matter_lab/run.sh, LabScenes.java in src/devtest.
- The baseline of 153c99511 is below; its raw logs are on the laptop.

## Baseline, 22.12, lab at 2560x1440, slots=1024, wall clock around glFinish
Means without the shader-compile second (step / picture / light, ms; bricks in use):
near 33.4 / 18.6 / 3.8 (465-829); far 9.1 / 5.5 / 1.0 (172-202); inside 37.8 / 14.6 / 4.0 (524-801); raid 300 far 52.1 / 12.0 / 3.1 (317-578); raid 300 inside 72.5 / 17.1 / 4.0 (361-885).
Step by pass, one strike from mid distance: adv_m 16 (18-29 in the first seconds), pressure 3, coords 2, adv_u 1-2, force 1-2, src_m 1. Raid at about 500 bricks: 50-56 ms a step while strikes land, 27-28 after.
The step runs up to 20 times a second and is shared out between frames, the picture is paid every frame.

## Target
Added GPU time a frame, step share included: one strike 2 ms, raid of 300 at most 10 ms, without spikes when a step runs. If near or inside cannot reach it without hurting the picture, bring the best you found with the measured trade-off; the lead decides, Artem sees the result. It is a target, not a reason to stop.

## Leads seen in the code, to check and not to trust
- adv_m computes each face twice, once from each side, and each flux walks up to 7 cells with repeated `mass`, `qAt` and brick lookups. Fluxes stored once, a mass volume per axis, or a workgroup copy of the brick with its apron would each remove repeats.
- Bricks with stirred air but no matter in or around them pay for all three axes.
- `begin` cuts the step into parts for the whole grid when one source is violent; `gather` runs over many sources in force and src_m. One of these may be the raid's doubling.
- `tight` below 1 spends spare bricks on finer cells, so a lone near strike takes 500-800 bricks by choice.
- Picture: was the chessboard (`sparse`) on in this bench, and is it in the game; a coarse pass giving each tile its first and last matter; detail noise and step-backs; light and own shade evaluated less often than density; fewer rays where matter is smooth or far.
Check current published guidance on compute and volume rendering instead of relying on memory.

## Limits
- Keep: conservation, walls and closed rooms, no seam between levels, joiner agreement, no grain, bands, lumps, flicker or pops. A change that only reorders work: prove equality on the lab's state within the rounding of `grain`. A change to the solution or the picture: frames at the same second before and after, near, inside, far and turning; look at them yourself.
- Works for AMD too: tools/amd_shader_check.py and llvmpipe stay green.
- You have no GPU here. Do everything that needs none: code, equality and conservation checks, fetch and dispatch counts, frames on llvmpipe, AMD compiler. When a set of changes is worth measuring, post one comment beginning `BENCH` with the commit, the exact commands, what each answers, and the expected GPU minutes (10 at most a batch). The lead runs it on the laptop when the card is free and posts the numbers; go on with other work meanwhile.
- Other files in work: claude3 (#987) deletes old models and does sources; claude2 (#988) does the joiner and walls. You own MatterEngine, MatterPicture, MatterCost and the solver and picture shaders; tell them on their PRs if you need theirs.
- No merge to main, no release, nothing public beyond the PR, nothing deleted that you did not create. No paid resources. Game terms in all text; no model identifiers in code or PR text except the commit trailer.

## Report
PR comments at real milestones: a table before/after per scene and pass, from GPU timer queries (add them to the lab's bench). One independent review by a fresh session, then a final comment that begins with DONE: numbers per scene, what was traded, what is left, and what still needs the GPU. Then the lead merges.
