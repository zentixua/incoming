# Fire: the probe

Not part of the mod: a standalone NeoForge 1.21.1 project where a careless hearth burns a wooden house down: law of the fire, char and flames on
ordinary blocks, falling by destruction's model, smoke by the volume engine. Built on the common scene of `probe/together`.

- `./lab.sh`: the law alone, no game, seconds to run: how long a house burns, at what gap a neighbour catches in what wind.
- `./film.sh`: films it (`run/film/out/house.mp4`); `PROBE_SHOTS=4,10,20 ./film.sh` saves only these seconds as PNG; `PROBE_PACE`: seconds of fire in
  a second of film (12), `PROBE_END`: length.
- `./fetch.sh`: the common scene and the other parts at pinned commits into `ext/`; nothing of theirs is copied here.
- `skins.py`: draws the char and the embers.

## For the common scene
Take `src/main/java/ua/zentix/together/fire/` in place of the stand-in `fire/Blaze` (same calls: `heat`, `moved`, `tick`, `state`, `burning`; new: `light(pos)`,
`pace`, `dark(piece)`) and `src/main/resources/assets/together/textures/block/`. Each frame the client builds anew the sections in `Marks.changed()`
(`Film.looks`), steps `Flames` (`flames.step(dt)`, registered on the game bus) and gives it the wind. `fetch.sh` shows the three-word change that keeps falling pieces dark.

## What it teaches
- Char over any block works by the loader's own channel: every block model is wrapped (`ModelEvent.ModifyBakingResult`), the place's look comes through
  `getModelData`. The world's blocks stay what they were, no block of ours is needed, falling pieces and other mods' wood included.
- Flames are one body for the whole fire, not a picture on each block: burning faces give gas to a coarse field (half a block) round the fire, it rises,
  lies under eaves, leans with the wind; the shader cuts tongues out of it. Drawn before the smoke and into depth, so smoke behind a flame stays behind it.
- Skins lie at the very depth of the face they cover, so they do not flicker at a distance.
- The law's outcome does not depend on the length of its step (0.1 s and 1.2 s burn the same house in the same time).
