# fullvol c8fea29c6: PASS (gate and frame check)

The takes were filmed by `tools/raid_rig.py run --root smoke-rig fullvol c8fea29c6 --town volcano --view angle-2`
with no extra properties. The raid had 150 orders. The close-ups used `smoke-rig/close-{land,launch}`. Numbers are in
`gate.json`.

| take | smoke_pops | smoke_pop_p95 | fps p50 / 1 % low |
|---|---|---|---|
| raid day-angle-2, 130-178 s (gate) | 0.14 % | 0.0 | 127.8 / 12.4 (raid) |
| raid day-angle-2, whole | 0.07 % | 0.0 | |
| raid dusk-angle-2, whole | 0.17 % | 0.009 | |
| raid day-street, whole | 6.9 % | 0.72 | |
| close-land, whole | 0.5 % | 0.0 | 86.6 / 27.0 |
| close-launch, whole | 0.45 % | 0.0 | 238.8 / 23.2 (see the fps note in media/smoke-flipbook-b9e26b775) |

## Frame check: the d206e5e41 defect is fixed
- No near-camera haze jump. The street goes fully inside smoke at about 60 s (frame `street-60s-inside-smoke.jpg`) and
  clears smoothly by 75 s. The pop clusters are debris blocks (173.4 and 179.3 s), a near fireball (98 s), clouds
  arriving at the frame edge (55.5 s) and a low dust layer with burning debris (138-155 s, at most 4 % of smoke
  pixels per frame).
- The wave-lifted ground dust is now visible: a low grey-beige layer over the beach (frame
  `street-145s-ground-dust.jpg`) and a wide pale skirt in close-land. Its top reads fairly flat from the street, but
  the edge is soft.

## Frame-check lines
- Twitch: none.
- One-frame haze flash near the camera (street): none.
- Squares and card edges: none.
- White or lit band: none.
- Missing smoke: none seen. In this take the first clouds appear at about the same time as in the other variants.
- take.log and film.log: no crash, no AIOOBE and no Incoming exceptions.

## Look against REQUIREMENTS (groups 1-3)
- Blast cloud: dense volumetric dark clouds with depth; the raid ends in a tall grey-brown mass from angle-2.
- Ground dust: wave-lifted dust over the beach, and a wide pale skirt in close-land.
- Ejecta: not distinct at these distances.
- Fire columns: the close-land plume is dark and tall, leaning with the wind.
- Launch clouds: low and wide, then lingering grey clouds that lift (close-launch).
- Trails: grey booster trails.
- Haze: a grey layer over the town; at the street, a smooth veil that comes and goes without jumps.
