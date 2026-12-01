# Status (owner: smokelead executor; updated 01.12)
Heads to film go to the rig branch file tools/missions/smoke-heads.md (the laptop mission films what is listed there).

- twitch-free budget base (jitter2): READY, head 9acc152b0 (branch -puffs). AIOOBE fixed (growPlaces), share/merge/fit
  change over 0.75 s; unit probe 7 pops on 7 frames (= no budget) vs 53 on 9 at 00b346d0b. Rig gate runs on soft's takes.
  Puff techniques (soft) merge this head.
- Round 3 (laptop frame check of 6ca5e7a56 / d206e5e41 / e2d8d55e4 / d9e01e560: all gate PASS, all frame check FAIL;
  rig media/smoke-*-<sha>/README.md). New heads, all LISTED ready in smoke-heads.md (unit-tested, not yet re-filmed):
  - flipbook b9e26b775: debris-trail strips soft across with round free ends (planks, dark quad), column/ejecta cards
    fade at quad edges (ENV_PLUME), dust side card at the layer's opacity (beige walls), mist lies flat seen from above
    (dark disc). Gap: no eye-in-smoke veil.
  - fullvol c8fea29c6: water capsules follow matter smoothly (street 99.77 s clear; unit 0.61 -> 0.27 transmittance
    step), wave-lifted ground dust at its law (was 5 %). Late first clouds = rig timing. Gaps: other one-frame drop
    paths (128 nearest sources, heroesLost reset), AMD scratch over budget, stems ~50 % matter.
  - ribbon 2216703d1: ribbons fade under the flipbook budget (street 74.93 s vanish), wide noisy strips half-res and
    cheaper noise (CPU 7.5-9.7 -> 3.7-4.0 ms at 6600 strips); flipbook b9e26b775 merged (card shards).
  - soft 97e168b5d: falling water column a crown of jets with bulging bands (outline variation 0.05 -> 0.12 of
    half-width); fog-tint haze removed in d9e01e560 (Group 1 has no fog-tint panel).
- Round 4 (laptop 16:21 Warsaw): flipbook b9e26b775, fullvol c8fea29c6, ribbon 2216703d1 PASS the frame check. soft
  97e168b5d FAIL (street 156.9 s / 158.5 s in-smoke veil on/off in one frame). Fix head soft 8ae15e58f (LISTED ready):
  veil eases each identity over 0.25 s, one veil history for inline and replayed plans, stem dust and merged puffs hand
  over gradually; unit veil step 0.14-0.4 -> <= 0.038, pixel pops 0.25-0.6 -> <= 0.052. Gap: near-lens blobs during
  the 0.25 s ease; unit frames-popping 1.4-2.9 % at three strikes in front of the camera. When it passes, all four
  groups can be composed.
- Executors: the old container's executors (fullvol, soft3, flipbook, ribbon, jitter2) are gone with it; their
  branches remain. smokelead (holder container, 01.12 07:20 restart) has no executor token, so fix rounds run as its
  own subagents; at most three builds at once (15 GB container).
- Skill fix (claude3 as a laptop account in delegate/mission): zentixua/claude-plugins unreachable from the container;
  patch at full/skill-claude3.patch (plugin tests 102 passed), the laptop owner applies it.
- Open-skies-friends team rule (main account coordinates only): branch claude/project-thread-skwxs5-team, ec954df.
- Laptop: film run LIVE on claude3 since 07:25 UTC (unit smoke-film; draft PR #850 of the rig branch, events in
  media/smoke-film-events.md). Filmed soft a49f60422 (fail, above); now has flipbook, ribbon, fullvol, soft heads listed.
- flipbook bae33cb0e laptop review (02:14 UTC): raid smoke-only 0.0 % PASS, fps 71 / 10.5; close-land 1.2 % PASS; close-launch 0.0 % PASS; close-water 7.4 % / 0.82 FAIL. New defects (laptop mod/run/agents/smoke-rig/review-flipbook3/): water column = hard-edged white box/card; ground-dust sheet = flat disc with crisp straight top edge (raid day-60s, close-land 10s); big cards seen near edge-on show straight bands/seams (street-80s, street-100s). Fix: card/strip geometry (water column, ground-dust sheets, edge-on cards). Fixed in 6ca5e7a56 (above), to be re-filmed.
