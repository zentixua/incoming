# ribbon e2d8d55e4: FAIL (gate passes; the frame check finds a cloud that vanishes in one frame, plus hard-edged cards)

The takes were filmed by `tools/raid_rig.py run --root smoke-rig ribbon e2d8d55e4 --town volcano --view angle-2`
with no extra properties. The raid had 150 orders. The close-ups used `smoke-rig/close-{launch,water}`, the scenes
of group 4. Numbers are in `gate.json`.

| take | smoke_pops | smoke_pop_p95 | fps p50 / 1 % low |
|---|---|---|---|
| raid day-angle-2, 130-178 s (gate) | 0.56 % | 0.0 | 47.1 / 11.4 (raid) |
| raid day-angle-2, whole | 0.26 % | 0.0 | |
| raid dusk-angle-2, whole | 0.33 % | 0.0 | |
| raid day-street, whole | 8.3 % | 0.79 | |
| close-launch, whole | 1.3 % | 0.0 | 125.2 / 40.3 |
| close-water, whole | 2.6 % | 0.16 | 141.8 / 44.0 |

## Defects (the defects that fail the take come first)
1. **Twitch / missing smoke, day-street 74.93 s** (frame `street-74.90-vs-74.97-cloud-vanishes.jpg`). The big dark
   cloud over the street, about a third of the frame, disappears in one frame. Only a thin column is left behind it.
2. **Card edges, day-street 177.5 s** (frame `street-177.5s-hard-edged-cards.jpg`). Large translucent grey shards
   with straight edges cross the sky near the camera. These are the same flipbook card edges as in flipbook
   6ca5e7a56 (its defects 1 and 2), which this head merges.
3. Ground dust: the same thick beige dust walls as in flipbook (street 36-95 s).
4. The raid's fps p50 is 47 against flipbook's 71 on the same base. The 1 % low is about the same (11.4 against
   11.8).
5. Close-launch 0.1-1.1 s and close-water 7-11 s: the pops are the launch flash and the fireball. Close-water at
   43.9 s is a short flicker of 8.7 %, too small to judge.

## Frame-check lines
- Twitch: one real twitch (defect 1).
- One-frame haze flash near the camera (street): none besides defect 1.
- Squares and card edges: yes (defect 2).
- White or lit band: none.
- Missing smoke: yes, the vanishing cloud at 74.93 s.
- take.log: no crash and no AIOOBE.

## Look against REQUIREMENTS (group 4)
- Rocket trails: the close-launch Grad trails are dark grey ribbons, widening and fading with age (frame
  `close-launch-6s-trails.jpg`). The trail ends are not rounded, as the head's notes say.
- Debris smoke trails: thin dark curved trails from burning debris (street, close-water).
- Water: the flipbook column and spray are the same as in flipbook (frame `close-water-15s.jpg`).
- Everything else is the flipbook base (blast clouds, dust, fire) with its defects.
