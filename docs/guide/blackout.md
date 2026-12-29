# Blackout

English · [Русский](ru/blackout.md)

A Transformer Substation powers an area with a radius of 512 blocks. Knock it out with a blast and the electric lights
of the area go out district by district. By default power starts coming back after 18 hours of the world's day and returns district by district over the next 1 h 48 min of it: 15 minutes and 90 seconds in a vanilla world, counted from the end of the strike's first minutes. Until then the repair clock runs in real time: for a conventional strike, until its cloud has stopped rising and any crater fuel has burnt out (about 2 to 16 minutes; from the hit for other explosions); see
[time after the strike](nuke.md#time-after-the-strike). While a substation is knocked out,
its transformer oil burns: a column of thick black smoke, flames about 4.5 blocks high that light the area at night, and
the crackle of the broken arc. A working substation hums.

![Transformer Substation recipe](img/recipe-substation.png)

Ingredients: 3 lightning rods, 2 copper ingots, 1 redstone block and 3 iron ingots. Makes 1 substation.

- Lights on the grid go out: glowstone, lanterns, sea lanterns, redstone lamps, copper bulbs, shroomlights, froglights,
  end rods. Torches, candles and campfires keep burning.
- A nuclear strike cuts power without a substation over its whole damage reach, as far as it breaks glass or burns
  skin (at most 16384 blocks). Both `grid.enabled` and `grid.nuke_blackout` must be on. Hit substations can also
  cause outages in their own districts.
- After a nuclear strike, power comes back by what the blast did to each district, in hours of the world's day
  (50 seconds each in a vanilla world; with the day cycle stopped, at the pace the day last ran). The repair clock runs
  in real time through the strike's first 20 minutes; see [time after the strike](nuke.md#time-after-the-strike):
  - where nothing broke (below 1 psi), the grid only tripped: power returns within about 2 to 24 hours, the far edge first (a district can be a quarter sooner or later);
  - where lines are down (1 to 5 psi), crews rebuild them: about 2 to 14 days with the same spread, longest next to the destroyed zone;
  - where the grid is destroyed (5 psi and more), power never comes back by itself. Only fires, torches and the lamps
    you place yourself give light there. For a 250 kt ground burst that is about 3 km around ground zero, with
    lines down to about 9 km.
- A lamp you place in a dark district shines: Minecraft lamps have no wire to the grid, so it runs on your own supply.
  An outage darkens only the lamps that stood there before it. Break a dark lamp and place it again to light it.
- `/incoming grid restore` brings power back at once everywhere, the destroyed zone included.
- A substation gives a redstone signal while it works: strength 15 from every side, like a daylight detector. It goes
  off on the tick it is knocked out (by a blast, a nuclear strike or `/incoming grid node knockout`) and comes back when
  power starts coming back to its area (within a second) or at once with `/incoming grid restore`; near the edge of
  the loaded world it waits until the ground around it loads. An outage from
  another substation or `/incoming grid blackout` that only darkens its district does not knock it out, so the signal
  stays: it tells whether this substation works, not whether the lamps around it are lit. A substation placed where
  the grid is destroyed never works and gives no signal. Examples:
  [For server owners and pack makers](packs.md#redstone).
- With Jade, looking at a substation shows whether it works and, knocked out, in how many hours of the world's day
  repairs start.
- The world is saved with ordinary lamps and opens without the mod. Only Create contraptions assembled in a dark
  district are better disassembled before you remove the mod.
