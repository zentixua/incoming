# soft d9e01e560: FAIL (gate passes; the frame check finds one box-shaped water column, everything else is clean)

The takes were filmed by `tools/raid_rig.py run --root smoke-rig soft d9e01e560 --town volcano --view angle-2` with
no extra properties. The raid had 150 orders. The close-ups used `smoke-rig/close-{land,launch,water}`. Numbers are
in `gate.json`.

| take | smoke_pops | smoke_pop_p95 | fps p50 / 1 % low |
|---|---|---|---|
| raid day-angle-2, 130-178 s (gate) | 0.0 % | 0.0 | 67.8 / 12.9 (raid) |
| raid day-angle-2, whole | 0.0 % | 0.0 | |
| raid dusk-angle-2, whole | 0.89 % | 0.0 | |
| raid day-street, whole | 7.8 % | 1.0 | |
| close-land, whole | 0.28 % | 0.0 | 123.2 / 33.1 |
| close-launch, whole | 0.45 % | 0.0 | 109.7 / 36.9 |
| close-water, whole | 2.9 % | 0.12 | 151.4 / 46.2 |

## Defects
1. **Card edges, close-water 13.7-14.3 s** (frame `close-water-13-15s-column-box.jpg`). As the spray column falls
   it turns into a flat-topped white slab with straight vertical sides, a box, for about half a second. It then
   collapses into a low spray. Before 13.5 s the column is fine: soft, with droplets at its edges.
2. Day-street pop clusters, checked frame by frame, are not smoke twitches. At 52 s and 92-97 s debris blocks cross
   near the lens (one is a large block at 92.2 s). At 63-66 s falling leaves cross a smoothly evolving near-camera
   veil (at most 3.5 % of smoke pixels per frame). Close-water at 7.5 s and close-launch at 0.4 s are the fireball and
   the launch flash.
3. The earlier soft a49f60422 defects are fixed. The near-camera veil no longer drops (street 84 s is clean). The
   close-water mist no longer twitches and is no longer a white disc. The street no longer turns flat beige after
   130 s (frame `street-165s.jpg`).

## Frame-check lines
- Twitch: none.
- One-frame haze flash near the camera (street): none.
- Squares and card edges: one, the water column box (defect 1). The blue-grey pixel clumps over the burning
  buildings late in the street clip are by their look vanilla block-fire smoke, not ours.
- White or lit band: none. The beach stays sand-coloured.
- Missing smoke: none seen. Every strike has a cloud, with no holes or cut edges.
- take.log and film.log: no crash, no AIOOBE and no Incoming exceptions.

## Look against REQUIREMENTS
- Blast cloud: soft grey puffs. The raid builds into a broad, light-grey mass from angle-2; it is less dark and
  billowy than flipbook or fullvol.
- Ground dust: light and low. Close-launch shows a wide, pale skirt over sand and water that thins out by 30 s.
- Ejecta: barely visible in close-land.
- Fire columns: the close-land plume rises and leans left with the wind.
- Launch clouds: low and wide at first, then lifting and thinning (close-launch), which is right.
- Trails: grey rocket trails above the launcher.
- Water spray: the column is good until it falls (defect 1). The mist is thin.
- Haze: the fog tint is removed. Old clouds stay soft puffs, and the street keeps a light smoky haze with depth.
