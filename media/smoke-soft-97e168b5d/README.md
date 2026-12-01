# soft 97e168b5d: FAIL (gate passes; the frame check finds the near-camera veil switching on and off)

The takes were filmed by `tools/raid_rig.py run --root smoke-rig soft 97e168b5d --town volcano --view angle-2` with
no extra properties. The raid had 150 orders. The close-ups used `smoke-rig/close-{land,launch,water}`. Numbers are
in `gate.json`.

| take | smoke_pops | smoke_pop_p95 | fps p50 / 1 % low |
|---|---|---|---|
| raid day-angle-2, 130-178 s (gate) | 0.0 % | 0.0 | 116.3 / 11.9 (raid; p50 varies by laptop state, see media/smoke-flipbook-b9e26b775) |
| raid day-angle-2, whole | 0.0 % | 0.0 | |
| raid dusk-angle-2, whole | 0.0 % | 0.0 | |
| raid day-street, whole | 7.1 % | 0.84 | |
| close-land, whole | 0.17 % | 0.0 | 120.3 / 31.6 |
| close-launch, whole | 0.96 % | 0.0 | 103.4 / 32.5 |
| close-water, whole | 1.8 % | 0.14 | 133.1 / 40.9 |

## Defects
1. **Twitch, day-street 156.9 s and 158.5-158.7 s** (frames `street-156.77-157.0-veil-switches-on.jpg` and
   `street-158.5-158.73-veil-off-on.jpg`, consecutive frames). A strike lands next to the street camera at 155.3 s
   (its fireball flash turns the frame warm white, which is right), and the camera then stands in its cloud. The
   milky near-camera veil goes from off to fully on in one frame at 156.9 s (81 % of smoke pixels pop). At 158.5 s
   it goes off for two frames and back on, which shows the dark plume behind it for two frames. This is the
   in-smoke veil switching rather than fading, the same kind of jump as a49f60422's 84.17 s.
2. Near the lens, while the camera is in that cloud (155.5-160 s), grey and white puffs show as distinct blobs,
   like drops on a lens.

## Fixed since d9e01e560
- The water column is no longer a box. In this take the strike lands at 14.7 s, and from 18 to 23 s the column falls as
  jets of different heights, with soft tops and bulges, and no flat top or straight sides (frame
  `close-water-16-23s-column-jets.jpg`). No band steps are visible.

## Other pops (not twitches)
Debris blocks at 82.5 s and 134.7 s, fireballs, and a near blast's flash at 155.3 s. Close-launch at 0.6-1.1 s is
the launch flash, and close-water at 14.7 s is the fireball.

## Frame-check lines
- Twitch: yes (defect 1).
- One-frame haze flash near the camera (street): yes (defect 1).
- Squares and card edges: none.
- White or lit band: none.
- Missing smoke: none seen.
- take.log and film.log: no crash, no AIOOBE and no Incoming exceptions.

## Look against REQUIREMENTS
The same as d9e01e560: soft grey clouds, a light low skirt and launch cloud, the plume bending with the wind, and
a haze with depth. The water column is now good (see above).
