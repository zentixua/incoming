# The dust wave of a nuclear burst

The picture agreed on (the reference and its numbers: `wave-passport.md`; it is a presentation, marked so in the code): dust stands along the whole front at its full height from the first moment, with no gap; its face is dark, the crest's edge lit from
behind; behind it lies an uneven, restless mass with a sharp top under a clear sky. The dust does not run on with the front.

**One law for every burst**, told in the front's own measures: a length by the crest (`Front.top`), a speed by the throw (`Front.ahead`, `up`), an age by the time the wind blows (`Front.duration`). What a wave gives (mass by ground, crest, throw,
arrival) stays `GroundWave`'s: 15 kt at 1.9 km has a crest of 20 m thrown at 36 m/s; in the default world its front runs at 206 m/s there, the reference's at 204.

## The law
A hump runs along under the front, as a cable under earth: the dust is cloth over it.

| Step | Where |
|---|---|
| Dust is cut from the ground at the front's edge and stands to about half a crest at once, uneven by lumps under a crest wide on swells of three and a half | `stands()`, `late()` (`thrown.glsl`), `wave.csh` |
| The hump lifts it up the front's face, fast at the foot and slow at the crest, and lets it down a little behind; it goes ahead no more than some ten metres and stays there while the front runs on. The air is given that motion and exactly the room it needs | `hump()` (`thrown.glsl`), `rides()` (`hurl.csh`) |
| Behind it whirls go on for a while, and the dust's weight and its drag on the ground bring it to rest | `hurl.csh` |
| Light: the burst's own goes through this dust far more easily than the eye does, with a shade by the dust nearest on its way, so crests are lit and the side turned away is dark; of other light in its own shade it keeps little | `light.csh`, `march.csh` |

**Why dust is born low:** a column stamped at once to its full height never climbs. What the front then shows is standing dust that is uncovered, and nothing in it goes over the crest. **Why the hump gives room and does not push:** the layer is a hundred
times wider than high, and the pressure takes an even push up away again; of 32 m/s four to eight are left.

**Whether it rolls** is measured on a film: lumps followed in the picture that rides with the front climb the reference's far face at 43 m/s, 9 and 6 m under the crest, at 21 three metres under it and at 1 on it. Dust that stands and is only uncovered gives 9, 6 and 3.

## What the eye is shown
The cells hold all the dust and move it. At 2 m by the eye and a third of a crest afar they cannot hold the shape of a lump, so two things tell the picture how a cell's dust lies in it; neither has mass, nor acts on the air.

| Where | What | Files |
|---|---|---|
| To some 230 m from the eye | Grains: they wake in the ground as the front passes, go with the solved air and small whirls of their own, and live 4 to 8 s. Where they are dense the cell's dust is denser | `Grains`, `grains.csh`, `gather.csh`, `grained.glsl` |
| From 110 m on, whole from 230 m | The drawn roll: a round face, and lumps named by when they left its foot, so one lump climbs, passes over the crest and stays behind. A sample is the roll's or the cells', whole, by chance | `Waves.roll`, `rolling.glsl` |

- **An eye in the dust sees no clear way out.** The grains take a fixed amount from every cell, the fog mixed into the air beside a lump; three seconds behind the front the murk is thinner than that, and the sky stood open over a player. Half of a cell's dust stays within 20 m of an eye under the crest (`INMURK`). An eye over the crest gets no such floor: it made smooth balls of the billows.
- **One front has the drawn roll:** the one nearest to the eye in time, by its arrival there, coming or gone by (`Waves.away`). Any other is shown by its cells alone, pale and flat from afar.
- **The roll stands on one height of the ground**, that on the way to the eye: over hills its sides are drawn too high or too low.

## Cost
The march over a great wave takes 112 registers on AMD, by day and by night, of 96 without the grains and the roll; what else it draws stays at 96. The grains take 176 MB of the card's memory, only from the first wave that throws dust on (`Grains.make`). The dust's bricks are asked for as any other wave's, so a step's cost has the bound it had, whatever the number of strikes.
