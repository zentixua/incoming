# Task: what blocks let gas through, for the matter engine

You are an executor of Artem's Incoming project (Minecraft 1.21.1 NeoForge mod). Everything here is in-game matter: smoke
and dust between Minecraft blocks. Goal agreement (read first, wins over everything): the engine of volumetric matter;
its goal 4 is "matter knows blocks: does not pass walls, enters a house through openings, sinks into pits; a broken wall
or a dug pit changes it at once".

First PR comment: state the exact model that serves you (`claude-...`).

Work from branch `claude/project-thread-rq987c` (integration branch of the engine; it has `tools/matter_lab`, a working
prototype of the gas solver: run it once to see what your data feeds). Open your PR into THAT branch, not main.

## What the solver needs
World-aligned cubic cells of size h = 1, 2, 4, 8, 16, 32 blocks, stored in bricks of 16x16x16 cells. For each cell, 4
bytes: how open its -x, -y and -z faces are (0 closed .. 255 open) and which share of the cell is air. A face joins two
cell centres: its openness is the share of block lines from the centre plane of one cell to the centre plane of the other
along which gas can pass, so a one-block wall inside a coarse cell still closes it. For h = 1 it is the face between two
blocks. A shut one-block wall must be closed at every h, whatever its place in the cell.

## Deliver
1. Minecraft-free code that computes a brick from per-block gas flags (unit tested: walls at every offset, doorway, glass,
   pit, stairs/slabs, coarse levels; no leak through any closed box at any level).
2. Per-block flags from the client's chunks: collision-shape faces plus block tags for exceptions (leaves, fences, bars
   pass; glass, closed doors and trapdoors hold; open ones pass). Prior art you may reuse or drop: `GasCells`, the tags
   `gas_passes`/`gas_holds` and `GasOccupancyReference` on branch `claude/smoke-probe-p2`.
3. A provider: ask for bricks (level, x, y, z), get their bytes when read, within a time budget a frame, nearest first;
   notified of block changes so an asked brick is rebuilt within about 2 ticks of a broken wall, an opened door, a crater;
   never loads or waits for a chunk (AGENTS.md, `server-chunks.md`); an unread column falls back to the ground height the
   client knows. Off-thread building where it is safe. Measure: ms per brick by level, a 300-strike town asking ~2000
   bricks, memory.
4. Package `ua.zentix.incoming.client.matter.blocks`; no weapon knowledge in it; nothing in the game calls it yet.
Open question to answer by measurement: Voxy/LSS distant terrain has no blocks on the client; say what height data exists.

## Rules
Own the task to the end: draft PR at once, code, `./gradlew build`, tests, one independent review by a fresh subagent given
only the diff, fixes, then comment DONE. Do not merge: the lead merges into the integration branch. No release, no main,
no servers. Stay subscribed to your PR: further tasks and questions from the lead come as PR comments.
