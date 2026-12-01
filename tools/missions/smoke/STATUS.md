# Status (owner: smokelead executor; updated 01.12)
Heads to film go to the rig branch file tools/missions/smoke-heads.md (the laptop mission films what is listed there).

- twitch-free budget base (jitter2): READY, head 9acc152b0 (branch -puffs). AIOOBE fixed (growPlaces), share/merge/fit
  change over 0.75 s; unit probe 7 pops on 7 frames (= no budget) vs 53 on 9 at 00b346d0b. Rig gate runs on soft's takes.
  Puff techniques (soft) merge this head.
- flipbook groups 1-4: head 6ca5e7a56 (fix round for the laptop review of bae33cb0e: water column foot from the water
  surface and size blends (close-water pops), soft layer/column cards, edge-on fades, one shared joint per strip; build
  green, shaders link, FlipbookGeometryTest). LISTED ready. Gaps: no eye-in-smoke veil, cost at 150 unmeasured.
  Old cards thin by their law (no shared haze).
- ribbon group 4: head e2d8d55e4 (flipbook 6ca5e7a56 merged; build green, 2524 tests, shaders link). LISTED ready.
- soft groups 1-4: laptop film of a49f60422 FAILED the frame check (street 84 s veil jump, close-water mist jump and
  white disc, street flat beige fog). Fix head d9e01e560: water mist keeps frames/slots (unit pops 52.9 % -> 0.0 %,
  27.1 % -> 0.7 %), mist optical depth 3.2-4.0 -> 0.32-0.40, fog-tint haze REMOVED (vanilla fog is one distance rule,
  cannot show smoke along the view; old clouds stay puffs). LISTED ready. Group 1 haze comparison is therefore fullvol
  haze field vs puffs/flipbook, no fog-tint panel.
- fullvol groups 1-3 + haze field: head d206e5e41: fire plumes carry their law's matter (downwind 6-27 % -> 100 %;
  even sampling, full soot k), screen tiles share one pool (raid peak dropped 34,000 entries -> 0). LISTED ready. Gaps:
  AMD scratch over budget (fx_pall 316 vs 212 dwords, already over before), stems draw ~50 % of their matter.
- Executors: the old container's executors (fullvol, soft3, flipbook, ribbon, jitter2) are gone with it; their
  branches remain. smokelead (holder container, 01.12 07:20 restart) has no executor token, so fix rounds run as its
  own subagents; at most three builds at once (15 GB container).
- Skill fix (claude3 as a laptop account in delegate/mission): zentixua/claude-plugins unreachable from the container;
  patch at full/skill-claude3.patch (plugin tests 102 passed), the laptop owner applies it.
- Open-skies-friends team rule (main account coordinates only): branch claude/project-thread-skwxs5-team, ec954df.
- Laptop: film run LIVE on claude3 since 07:25 UTC (unit smoke-film; draft PR #850 of the rig branch, events in
  media/smoke-film-events.md). Filmed soft a49f60422 (fail, above); now has flipbook, ribbon, fullvol, soft heads listed.
- flipbook bae33cb0e laptop review (02:14 UTC): raid smoke-only 0.0 % PASS, fps 71 / 10.5; close-land 1.2 % PASS; close-launch 0.0 % PASS; close-water 7.4 % / 0.82 FAIL. New defects (laptop mod/run/agents/smoke-rig/review-flipbook3/): water column = hard-edged white box/card; ground-dust sheet = flat disc with crisp straight top edge (raid day-60s, close-land 10s); big cards seen near edge-on show straight bands/seams (street-80s, street-100s). Fix: card/strip geometry (water column, ground-dust sheets, edge-on cards). Fixed in 6ca5e7a56 (above), to be re-filmed.
