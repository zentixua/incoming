# soft a49f60422: FAIL (gate passes; the frame check finds two real smoke twitches)

The takes were filmed by `tools/raid_rig.py run --root smoke-rig soft a49f60422 --town volcano --view angle-2` with
no extra properties, so the variant's own smoke budget is on. The raid had 150 orders. The close-ups used the roots
`smoke-rig/close-{land,launch,water}`. Numbers are in `gate.json`.

| take | smoke_pops | smoke_pop_p95 | fps p50 / 1 % low |
|---|---|---|---|
| raid day-angle-2, 130-178 s (gate) | 0.0 % | 0.0 | 70.1 / 11.2 (raid) |
| raid day-angle-2, whole | 0.09 % | 0.0 | |
| raid dusk-angle-2, whole | 0.0 % | 0.0 | |
| raid day-street, whole | 6.3 % | 0.63 | |
| close-land, whole | 0.33 % | 0.0 | 110.3 / 28.3 |
| close-launch, whole | 0.74 % | 0.035 | 100.5 / 33.1 |
| close-water, whole | 3.7 % | 0.21 | 137.9 / 39.9 |

## Defects (the defects that fail the take come first)
1. **Twitch, day-street 84.17 s** (frame `street-84.10-vs-84.17-veil-jump.jpg`). In one frame the grey smoke veil
   over the whole near view disappears. The sand, paths and sea turn flat white, and they stay white afterwards. This
   is not a camera cut and not a fireball. It is near-camera haze or ground-dust jumping, and it is the biggest
   pop cluster of the street clip (17.6 % of smoke pixels).
2. **Twitch, close-water 18.87 s** (frame `close-water-18.83-vs-18.90-mist-jump.jpg`). The white mist sheet on the
   water changes shape in one frame (30 % of smoke pixels pop), then again a frame later. The pops at 10.0-10.3 s are
   the fireball and do not count.
3. **White band, close-water** from 12 s to the end (frame `close-water-25s-mist-disc.jpg`). The mist is one bright
   white flat disc lying on the bay. It is opaque in the middle and reads like a sheet, not like mist.
4. **Whitish haze, day-street** from about 130 s to the end (frame `street-165s-flat-fog.jpg`). The whole street
   sits under a flat beige fog. Sea, sand and buildings are washed out evenly, with no depth structure.
5. Day-street 58-65 s: the pops come from a near water strike's spray droplets (fast white flakes), not from
   smoke. At 63.9 s a near cloud brightens when the blast next to it detonates, with debris flying. At 90.4 s a
   wooden debris block crosses the lens. None of these is a twitch.
6. close-land 17-28 s (frame `close-land-22s.jpg`): a faint flat whitish patch lies over the bay at the right edge,
   probably drifting dust or haze. It is minor.

## Frame-check lines
- Twitch: two real ones (defects 1 and 2). The raid's day and dusk views are clean (0.09 % / 0.0 %).
- One-frame haze flash near the camera (street): yes, at 84.17 s (defect 1).
- Squares, block patches, burning leaves, card edges: none seen. The cubes in frame are solid debris blocks.
- White or lit band: yes, the close-water mist disc and the street's late whitish haze (defects 3 and 4).
- Missing smoke: none seen. Every strike in the day sheet has a cloud, and there are no holes or straight cut edges.
- take.log: no crash and no AIOOBE. The only errors and warnings come from other mods (Essential, mixin class
  loading, model warnings) and from launch-place "not loaded" warnings.

## Look against REQUIREMENTS
- Blast cloud: soft grey caps and stems; the raid clouds merge into one tall smooth mass over the town. It reads
  well from angle-2, though it is smooth and has little billow detail.
- Ground dust: light and low at the launch (close-launch). In close-land it is barely visible at 22 s.
- Ejecta: hard to see in the close-land shot; the strike leaves mostly a grey plume.
- Fire columns: the close-land plume rises and bends left with the wind. In the raid the columns join the big mass.
- Launch clouds: close-launch shows a low, wide sandy cloud that lifts and thins, which is right. It lingers as a
  flat beige sheet over the water.
- Trails: grey rocket trails are visible at the top of close-launch.
- Water spray: there is a column and a mist, but the mist is a flat white disc (defect 3) and it twitches (defect 2).
- Haze: from angle-2 the town haze is a smooth grey cloud. At street level it is a flat beige fog over everything
  (defect 4).
