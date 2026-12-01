**Accepted practice in shipped games** (Battlefield, CoD, Arma, MSFS, UE5 Niagara): every effect uses flipbooks with lighting baked in from six directions ("6-way lightmap"). The game re-lights them every frame, so they do not look like a fixed texture. Soft depth fade hides edges where smoke meets the ground or walls. Real volumes (UE5 heterogeneous volumes, ray marching) are kept for a few large hero events, under a strict slot budget. Long-lived haze is never particles; it is a fog volume. A mass raid is held by levels of detail (LOD): a near cloud is fully detailed, a far one is simplified, and old ones hand over to the shared haze. Our list lacks **6-way-lit flipbooks**, and they are the industry default.

1. **Blast cloud (cap and stem).** Practice: flipbook with 6-way lighting; a volume only for hero blasts.
   1) Full volume while slots are free, with the rest as flipbook and a crossfade between them; fullvol passes the flicker gate at 0.1 %.
   2) 6-way-lit flipbook (missing from our list): the industry default at 150 strikes.
   3) Soft puffs: cheapest, 0 % pops.
2. **Ground dust (skirt, wave-lifted, crushed).** Practice: low, wide flipbook sprites that stay near the ground and fade softly; at a distance, a height-fog band.
   1) Soft low-contrast puffs: dust has no edges, and they had 0 % pops and the best fps (44).
   2) Flipbook.
   3) Part of the full-volume cloud's base, for hero blasts only.
3. **Ejecta curtain.** Practice: real debris meshes or entities, plus stretched streak sprites that last about one second.
   1) Streaks plus flipbook (streaks are missing from our list).
   2) Flipbook.
   Volume is wasted here: the effect is too short and too fast to see it.
4. **Fire smoke columns (crater fuel, substation oil).** Practice: a stream of flipbook particles rising and bending in the wind; seen from far away, one stretched volume or a single sprite stand-in.
   1) Flipbook stream.
   2) Full volume as one long column per source: few sources, long life, so it pays off.
   3) Soft puffs.
5. **Smoke trails of burning debris.** Practice: ribbon or trail sprites, or a small chain of sprites, short-lived.
   1) Ribbon trail (missing from our list).
   2) Soft puffs.
   Or remove them (the rig-facts option): at a distance they are barely visible, and they are a source of "flat smoke".
6. **Launch clouds at launchers.** Practice: a flipbook burst, then a slowly spreading lingering cloud.
   1) Flipbook.
   2) Full volume: launchers are few, and the player is standing near them.
   3) Soft puffs.
7. **Projectile smoke trails (Grad rockets, boosters, SAM).** Practice: a camera-facing ribbon with noise and widening, which turns into sparse puffs as it ages.
   1) Ribbon plus soft puffs (the ribbon is missing from our list).
   2) Flipbook puffs.
   A volume is excessive for thin lines.
8. **Water strike spray and mist.** Practice: a spray mesh or "sheet" plus a flipbook of droplets plus a low mist sprite.
   1) Flipbook.
   2) Soft puffs for the mist.
   Pixel sprites look sharp here, so they do not fit.
9. **Long-lived haze over the town and its far view.** Practice: a fog volume or height fog (in Minecraft: the fog colour and density, or a shader fog volume), not particles.
   1) Full volume as one large low-resolution haze field: one volume for the whole town costs little.
   2) Fog tint driven by smoke density (missing from our list): it works in vanilla, under Iris and on Voxy far terrain.
   Particles here are a source of flashes and fill cost.
10. **The 150-strike raid as a whole.** Practice: a hierarchy of LOD plus a budget. Only the N nearest or newest blasts get full quality, the rest are simplified, and old clouds merge into the shared haze (fog), not into merged particle groups.
    1) Full volume for N hero slots, flipbook or soft puffs for the rest, and haze as a fog field.
    2) All soft puffs plus a fog field: the most robust option on weak PCs.
    The current merging of puffs is what produces the pops (3.3–6.3 % on the default budget, the "completed" and "fit_in" frames). Pass on merging; hand over to fog instead.
    Rejected: toon, voxel, dither (inherent flicker) and half volume as currently made (2.0 % pops; it can come back as a crossfade between volume and flipbook).
