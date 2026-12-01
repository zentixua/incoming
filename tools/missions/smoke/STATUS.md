# Status (owner: smokelead executor; updated 01.12)
Heads to film go to the rig branch file tools/missions/smoke-heads.md (the laptop mission films what is listed there).

- twitch-free budget base (jitter2): READY, head 9acc152b0 (branch -puffs). AIOOBE fixed (growPlaces), share/merge/fit
  change over 0.75 s; unit probe 7 pops on 7 frames (= no budget) vs 53 on 9 at 00b346d0b. Rig gate runs on soft's takes.
  Puff techniques (soft) merge this head.
- flipbook groups 1-4: head bae33cb0e (branch -flipbook, draft #847), build green. Fix round (smokelead subagent, 01.12
  ~07:40 UTC, worktree in the holder container): water column box + its close-water pops, ground-dust flat discs,
  edge-on card bands, strip-joint tick marks, crater-foot comb, then the eye-in-smoke veil. Other gaps: no eye-in-smoke
  veil, no shared haze (old cards thin by their law), quad count at 150 unmeasured.
- ribbon group 4: head 56e692b0e (branch -ribbon, on flipbook bae33cb0e), build green. Waits for flipbook's fix (rebase onto it). Water stays
  flipbook; projectile trail ends not rounded.
- soft groups 1-4 + fog-tint haze: head e58458c57 (branch -soft, draft #848), CI green; jitter2 9acc152b0 merged: head a49f60422 (merge 8dd9e2d48 + rule trim for the knowledge check),
  build green; raid probe 3/120 frames with a pop near, 2/120 far, share step 0. READY TO FILM (listed).
- fullvol groups 1-3 + haze field: head 339d78f69 (branch -fullvol, #849); fix round running (smokelead subagent,
  01.12 ~07:40 UTC): fire plumes too light, tile overflow at 135-140 s. Not yet listed for filming.
- Executors: the old container's executors (fullvol, soft3, flipbook, ribbon, jitter2) are gone with it; their
  branches remain. smokelead (holder container, 01.12 07:20 restart) has no executor token, so fix rounds run as its
  own subagents; at most three builds at once (15 GB container). Ribbon rebases onto flipbook's next head.
- Skill fix (claude3 as a laptop account in delegate/mission): zentixua/claude-plugins unreachable from the container;
  patch at full/skill-claude3.patch (plugin tests 102 passed), the laptop owner applies it.
- Open-skies-friends team rule (main account coordinates only): branch claude/project-thread-skwxs5-team, ec954df.
- Laptop: mission tools/missions/smoke-film.md on the rig branch; start line in LAPTOP-START.md (waits on Artem).
- flipbook bae33cb0e laptop review (02:14 UTC): raid smoke-only 0.0 % PASS, fps 71 / 10.5; close-land 1.2 % PASS; close-launch 0.0 % PASS; close-water 7.4 % / 0.82 FAIL. New defects (laptop mod/run/agents/smoke-rig/review-flipbook3/): water column = hard-edged white box/card; ground-dust sheet = flat disc with crisp straight top edge (raid day-60s, close-land 10s); big cards seen near edge-on show straight bands/seams (street-80s, street-100s). Fix: card/strip geometry (water column, ground-dust sheets, edge-on cards). Send to flipbook executor.
