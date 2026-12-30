# The dust wave of a nuclear burst

The picture agreed on (the reference and its numbers: `wave-passport.md`; it is a presentation, marked so in the code): dust stands along the whole front at its full height from the first moment, with no gap; its face is dark, the crest's edge lit from
behind; behind it lies an uneven, restless mass with a sharp top under a clear sky. The dust does not run on with the front.

**One law for every burst**, told in the front's own measures: a length by the crest (`Front.top`), a speed by the throw (`Front.ahead`, `up`), an age by the time the wind blows (`Front.duration`). What a wave gives (mass by ground, crest, throw,
arrival) stays `GroundWave`'s: 15 kt at 1.9 km has a crest of 20 m thrown at 36 m/s; in the default world its front runs at 206 m/s there, the reference's at 204.

## The law
An effects artist's shockwave: a ring that runs out gives everything once, and one ordinary solve does the rest.

| Step | Where |
|---|---|
| The ring is over a place for a tenth of the wind's time (`LASTS`). It stamps the dust there to its full height, uneven by lumps under a crest wide on swells of three and a half | `stands()`, `late()` (`thrown.glsl`), `wave.csh` |
| It sets the air of that layer going ahead and whirling, once: no lift, no hold to a height, no wind afterwards. What it gives is a share of a speed for the part of the step it is there, so a longer step gives the same | `hurl.csh` |
| Then the dust's weight and its drag on the ground. The layer rolls, tears and settles by the solved air | `hurl.csh` (`HEAVY`, `DRAG`), the engine |
| Light: the burst's own goes through this dust far more easily than the eye does, with a short shade toward it, so crests are lit and the side turned away is dark; of other light in its own shade it keeps little | `light.csh`, `march.csh` |

**Why no push up:** the layer is a hundred times wider than high, and the pressure takes an even push up away again; of 32 m/s four to eight are left. So the height is stamped. **Why no steady whirls:** pushed for as long as they are
seen, they carry the dust over an eye 31 m up within three seconds, soonest in the small cells by the eye, where nothing slows them.

## Cost
No new pass, texture or value in the march (96 registers). The dust's bricks are asked for as any other wave's, so a step's cost has the bound it had, whatever the number of strikes.
