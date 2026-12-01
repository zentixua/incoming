# ribbon 2216703d1: PASS (gate and frame check)

The takes were filmed by `tools/raid_rig.py run --root smoke-rig ribbon 2216703d1 --town volcano --view angle-2`
with no extra properties. The raid had 150 orders. The close-ups used `smoke-rig/close-{launch,water}`, the scenes of
group 4. Numbers are in `gate.json`.

| take | smoke_pops | smoke_pop_p95 | fps p50 / 1 % low |
|---|---|---|---|
| raid day-angle-2, 130-178 s (gate) | 0.56 % | 0.0 | 62.9 / 11.5 (raid; p50 varies by laptop state, see media/smoke-flipbook-b9e26b775) |
| raid day-angle-2, whole | 0.28 % | 0.0 | |
| raid dusk-angle-2, whole | 0.0 % | 0.0 | |
| raid day-street, whole | 6.5 % | 0.62 | |
| close-launch, whole | 1.6 % | 0.057 | 108.1 / 33.7 |
| close-water, whole | 2.7 % | 0.16 | 132.2 / 39.6 |

## Frame check: the e2d8d55e4 defects are fixed
- No cloud vanishes. The biggest street pop (86.7 s, 14 %) is a new dark cloud growing in at the right edge, and
  the 75 s view (frame `street-75s.jpg`) is clean.
- No hard-edged cards, thanks to the flipbook b9e26b775 base. A near blast at 32 s (frame `street-32s-near-blast.jpg`)
  draws its debris trails as soft dark strips.

## Other pops (not twitches)
Debris blocks (57.1 and 59.0 s), water spray at the right edge (59 s), and fireballs. Close-launch at 1.5-2.4 s is
the launch flash and the start of the rocket trails. Close-water at 10.4 s is the fireball; 46.4 s is a tiny
change at the frame corner.

## Frame-check lines
- Twitch: none.
- One-frame haze flash near the camera (street): none.
- Squares and card edges: none.
- White or lit band: none.
- Missing smoke: none seen.
- take.log and film.log: no crash, no AIOOBE and no Incoming exceptions.

## Look against REQUIREMENTS (group 4)
- Rocket trails: the close-launch Grad trails are thin grey ribbons that fade with age (frame
  `close-launch-6s-trails.jpg`). They are fainter than in e2d8d55e4.
- Debris smoke trails: soft dark strips around near blasts.
- Water: the flipbook column, spray and thin mist (frame `close-water-15s.jpg`).
- The rest is the flipbook base, including the large soft beige ground-dust layer in the street.
