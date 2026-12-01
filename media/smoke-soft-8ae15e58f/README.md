# soft 8ae15e58f: PASS (gate and frame check)

The takes were filmed by `tools/raid_rig.py run --root smoke-rig soft 8ae15e58f --town volcano --view angle-2` with
no extra properties. The raid had 150 orders. The close-ups used `smoke-rig/close-{land,launch,water}`. Numbers are
in `gate.json`.

| take | smoke_pops | smoke_pop_p95 | fps p50 / 1 % low |
|---|---|---|---|
| raid day-angle-2, 130-178 s (gate) | 0.0 % | 0.0 | 73.0 / 12.0 (raid; p50 varies by laptop state, see media/smoke-flipbook-b9e26b775) |
| raid day-angle-2, whole | 0.0 % | 0.0 | |
| raid dusk-angle-2, whole | 0.0 % | 0.0 | |
| raid day-street, whole | 5.2 % | 0.52 | |
| close-land, whole | 0.06 % | 0.0 | 119.9 / 34.5 |
| close-launch, whole | 0.30 % | 0.0 | 110.3 / 35.6 |
| close-water, whole | 1.9 % | 0.15 | 146.0 / 40.9 |

## Frame check
- Street pops, checked frame by frame, are not smoke twitches. The biggest, 60.0 s at 37 %, is large debris blocks
  crossing the lens (frame `street-60s-debris.jpg`). The others are a near blast at 34 s, burning debris at 36.4 s,
  debris showers at 79 s and 85 s, and drifting smoke at 150 s. Close-land at 6.2 s is the fireball's first frame,
  and close-water at 10.0 s is the fireball.
- Limit: in this take no strike lands right beside the street camera. The raid's flight timing differs slightly
  between takes, so the moment that broke 97e168b5d (the camera standing in a near cloud) did not occur, and the
  fix of the in-smoke veil (it now eases each puff over 0.25 s) is not exercised on film here.
- The water column falls as jets of different heights with soft tops, and there is no box (frame
  `close-water-13-19s-column-jets.jpg`).

## Frame-check lines
- Twitch: none.
- One-frame haze flash near the camera (street): none (see the limit above).
- Squares and card edges: none.
- White or lit band: none.
- Missing smoke: none seen.
- take.log and film.log: no crash, no AIOOBE and no Incoming exceptions.

## Look against REQUIREMENTS
- Blast cloud: soft grey clouds that merge into a broad light-grey mass. It is less dark and billowy than flipbook
  or fullvol.
- Ground dust: light and low. Close-launch shows a wide, pale skirt that thins out.
- Ejecta: barely visible.
- Fire columns: the close-land plume rises and leans with the wind.
- Launch clouds: low and wide, then lifting and thinning.
- Trails: grey rocket trails.
- Water spray: a column falling as jets, and a thin mist.
- Haze: a light smoky haze with depth over the street; no fog tint.
