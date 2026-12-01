# Smoke film: report

Four group clips (G1-G4) were composed with `tools/raid_compose.py`. Each was sent to Artem's phone (pixel-9a,
`tailscale file cp`) together with its Russian legend `G<n>-legend.txt`. The clips and legends are in
`mod/run/agents/smoke-rig/deliver-groups/` on the laptop and are not in git. Each clip is a 1920x1080 split
screen: three panels plus a title cell. Part 1 is the 150-strike raid from day angle-2 (180 s). It is followed by
the group's close-ups: G1 and G2 close-land (60 s), G3 close-land and close-launch (45 s), G4 close-launch and
close-water (50 s). Panel labels, part names and fps lines are in Russian, and each part shows the live fps of the
take it comes from.

| clip | panels (left to right) | length |
|---|---|---|
| G1 blast cloud and haze | fullvol, flipbook, soft | 4:00 |
| G2 ground dust and ejecta | soft, fullvol, flipbook | 4:00 |
| G3 fire smoke and launch clouds | flipbook, fullvol, soft | 4:45 |
| G4 rocket trails, debris smoke, water | ribbon, flipbook, soft | 4:35 |

## Filmed heads: gate, frame check and fps
Gate: `raid_jitter.py --smoke-mask` on the raid's day-angle-2 at 130-178 s; pass means pops <= 1.5 % and
p95 <= 0.2.

| variant | head | gate pops / p95 | frame check | raid fps p50 / 1 % low |
|---|---|---|---|---|
| soft | a49f60422 | 0.0 % / 0.0 | fail: street near-camera veil drops in one frame; water mist twitch and white disc; flat beige fog | 70.1 / 11.2 |
| flipbook | 6ca5e7a56 | 0.0 % / 0.0 | fail: hard-edged cards (dark quad, ejecta planks), dust walls | 71.0 / 11.8 |
| fullvol | d206e5e41 | 0.0 % / 0.0 | fail: street near-camera haze clears in one frame | 119.1 / 10.8 |
| ribbon | e2d8d55e4 | 0.56 % / 0.0 | fail: a big dark cloud vanishes in one frame; card shards | 47.1 / 11.4 |
| soft | d9e01e560 | 0.0 % / 0.0 | fail: the falling water column is a box | 67.8 / 12.9 |
| flipbook | b9e26b775 | 0.42 % / 0.0 | **pass** | 236.5 / 19.1 |
| fullvol | c8fea29c6 | 0.14 % / 0.0 | **pass** | 127.8 / 12.4 |
| soft | 97e168b5d | 0.0 % / 0.0 | fail: in-smoke veil switches on and off in single frames | 116.3 / 11.9 |
| ribbon | 2216703d1 | 0.56 % / 0.0 | **pass** | 62.9 / 11.5 |
| soft | 8ae15e58f | 0.0 % / 0.0 | **pass** | 73.0 / 12.0 |

The clips use the passed heads: flipbook b9e26b775, fullvol c8fea29c6, ribbon 2216703d1 and soft 8ae15e58f.
Per-take details are in `media/smoke-<variant>-<sha>/README.md` and `gate.json`.

## Open points
- The fps p50 varies up to 3x between takes with identical options (240 cap, no vsync, render distance 12). For
  example, flipbook went from 71 to 236 between its heads, and fullvol's close-launch from 104 to 239. The likely
  cause is the laptop's power or thermal state during the take, not the variant. The 1 % low is steadier, and the
  legends say to compare it.
- In soft 8ae15e58f's take no strike landed right beside the street camera, so its in-smoke veil fix (easing over
  0.25 s) is not exercised on film.
- Remaining look gaps, as listed in the legends: fullvol barely shows ejecta and its dark clouds look grainy up
  close; flipbook has no shared haze, no veil inside smoke and a large beige ground-dust layer in the street; soft
  clouds are lighter and less billowy and its ejecta are barely visible; ribbon's rocket trails are thin and faint.
- Raid timing differs by a few seconds between takes (the flight of the strikes), so near-camera events in the
  street view are not identical across variants.
