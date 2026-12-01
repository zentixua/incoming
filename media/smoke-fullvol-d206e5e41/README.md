# fullvol d206e5e41: FAIL (gate passes; the frame check finds a near-camera haze twitch)

The takes were filmed by `tools/raid_rig.py run --root smoke-rig fullvol d206e5e41 --town volcano --view angle-2`
with no extra properties. The raid had 150 orders. The close-ups used `smoke-rig/close-{land,launch}`, the scenes of
groups 1-3. Numbers are in `gate.json`.

| take | smoke_pops | smoke_pop_p95 | fps p50 / 1 % low |
|---|---|---|---|
| raid day-angle-2, 130-178 s (gate) | 0.0 % | 0.0 | 119.1 / 10.8 (raid) |
| raid day-angle-2, whole | 0.0 % | 0.0 | |
| raid dusk-angle-2, whole | 0.22 % | 0.013 | |
| raid day-street, whole | 8.8 % | 0.97 | |
| close-land, whole | 0.61 % | 0.0 | 94.0 / 31.9 |
| close-launch, whole | 0.82 % | 0.17 | 103.9 / 33.8 |

## Defects (the defects that fail the take come first)
1. **Twitch, day-street 99.77 s** (frame `street-99.73-vs-99.80-haze-jump.jpg`). The milky near-camera haze in front
   of the palm and the beach roofs clears in one frame. A darker, grainy cloud with a sharp outline shows behind
   it at once. It is not a fireball and not a camera cut. This is the same kind of jump as soft a49f60422's 84.17 s
   (media/smoke-soft-a49f60422): a near haze that drops out in one frame.
2. Day-street 160-175 s: the pops come from debris blocks and burning debris crossing near the lens. These are not
   smoke.
3. The raid's first clouds from angle-2 appear about 15-20 s later than in the flipbook and ribbon takes. The first
   fireball is at 48 s and the first cloud at 52 s. Every fireball still gets its cloud, so no smoke is missing. The
   delay is the take's own timing (raid_start_tick 2947 against 2943), so it should be watched in the split screen.
4. film.log: Lithium `missingPaletteEntryCrash` stack traces during the replay export. They come from Lithium, not
   Incoming, and the export exit code is 0.

## Frame-check lines
- Twitch: one real twitch (defect 1). Angle-2 day and dusk are clean.
- One-frame haze flash near the camera (street): yes, at 99.77 s.
- Squares and card edges: none. The cloud edges are soft, though grainy on dark clouds up close.
- White or lit band: none. The close-launch launch cloud is a low, pale, translucent disc over the water, which
  is plausible.
- Missing smoke: none seen (see defect 3 for the timing).
- take.log: no crash and no AIOOBE.

## Look against REQUIREMENTS
- Blast cloud: solid volumetric dark clouds with good depth. From angle-2 the raid ends in a tall grey-brown mass.
- Ground dust: hardly any beige skirt in close-land; the cloud base is the dust. Group 2 is weak here.
- Ejecta: not distinct in close-land.
- Fire columns: the close-land plume is dark and tall, rising and leaning with the wind; the plumes carry
  full smoke.
- Launch clouds: close-launch shows a low, wide, translucent launch cloud, then grey clouds that linger and lift.
- Trails: grey booster trails are visible.
- Water spray: not filmed (fullvol does not take part in group 4).
- Haze: the haze field shows as a grey-brown layer over the town late in the raid. At the street it is a milky
  veil that jumps once (defect 1).
