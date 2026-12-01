# flipbook b9e26b775: PASS (gate and frame check)

The takes were filmed by `tools/raid_rig.py run --root smoke-rig flipbook b9e26b775 --town volcano --view angle-2`
with no extra properties. The raid had 150 orders. The close-ups used `smoke-rig/close-{land,launch,water}`.
Numbers are in `gate.json`.

| take | smoke_pops | smoke_pop_p95 | fps p50 / 1 % low |
|---|---|---|---|
| raid day-angle-2, 130-178 s (gate) | 0.42 % | 0.0 | 236.5 / 19.1 (raid, see the fps note) |
| raid day-angle-2, whole | 0.33 % | 0.0 | |
| raid dusk-angle-2, whole | 0.95 % | 0.0 | |
| raid day-street, whole | 8.4 % | 0.88 | |
| close-land, whole | 0.44 % | 0.0 | 128.6 / 38.8 |
| close-launch, whole | 0.67 % | 0.0 | 119.6 / 38.4 |
| close-water, whole | 3.7 % | 0.28 | 136.4 / 41.9 |

fps note: this take's raid p50 is 236 (34,686 raid frames, 4.2 ms median). The 6ca5e7a56 take had 71 (9,666 frames),
with the same options (240 cap, no vsync, render distance 12). Nothing in the variant explains a 3x change. fullvol's
close-launch shows the same jump between its two heads (104 to 239), so it is the laptop's state during the take
(power or thermal). The 1 % low (19.1 against 11.8) is the steadier number to compare.

## Frame check: the 6ca5e7a56 defects are fixed
- The hard-edged cards are gone. The near blast at 92.5 s (frame `street-92.6s-near-blast-soft-trails.jpg`) draws its
  debris trails as soft dark strips that fade at the ends, with no planks or flat quads.
- The ground dust is softer: no opaque walls, though the beige layer is still large over the street at 60-90 s
  (frame `street-75s-ground-dust.jpg`).
- Close-water 15 s: no dark disc. The mist is a thin translucent white layer, and the column has no box.

## Street pops (8.4 %), checked frame by frame
None of them is a smoke twitch. They come from debris blocks crossing the lens (61.5, 73.5, 147.8 s), fireballs
(78.5 s) and two near blasts (91.1 and 92.5 s). At 91.1-92.4 s a block-shaped white patch at the left edge is the near
palm's leaves and trunk, lit white by the blast; that is terrain, not smoke.

## Frame-check lines
- Twitch: none.
- One-frame haze flash near the camera (street): none. This head has no veil when the camera is inside smoke.
- Squares and card edges: none from smoke. The blue-grey pixel clumps over burning buildings are, by their look,
  vanilla block-fire smoke.
- White or lit band: none.
- Missing smoke: none seen.
- take.log and film.log: no crash, no AIOOBE and no Incoming exceptions.

## Look against REQUIREMENTS
- Blast cloud: dark, billowy flipbook clouds; the raid builds into a heavy dark mass from angle-2.
- Ground dust: a wide beige skirt in close-land. In the street it is still a big beige layer, but soft.
- Ejecta: soft dark radial strips around near blasts.
- Fire columns: grey plumes rise and lean with the wind.
- Launch clouds: close-launch shows a low sandy cloud that lifts and thins by about 20 s.
- Trails: grey rocket trails above the launcher; burning-debris trails are soft strips.
- Water spray: a narrow white column, dark blast smoke beside it, and a thin mist layer.
- Haze: no shared haze layer; old cards thin out by their law.
