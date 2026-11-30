Frames of fullvol 81b21f36b, raid rig (volcano town, camera shake off, no shader pack, 1280x720 Flashback export).

- street-60s.jpg, street-80s.jpg: large translucent orange and grey squares near the camera (left half); at 80 s the dark
  cloud's underside is a lit band; at 60 s the beach under the haze is flat white.
- street-20s.jpg: camera inside the volume, flat grey (reads as fog).
- street-140s.jpg: grey pixel clusters around a burning building, likely vanilla block-fire smoke.
- day-angle-2-100s-clean.jpg: the view from 60 m, clean.

Jitter (raid_jitter.py, day 130-178 s): flicker 0.083, pops 0 %, p95 0.

Same take with fullvol off (`-Dincoming.smoke.fullvol=false`, the puffs): street-60s-fullvol-off.jpg,
street-80s-fullvol-off.jpg, cmp-60s-fullvol-on-left-off-right.jpg. The orange and grey squares near the camera and the
white beach are there with fullvol off too: they are not drawn by the volume.
