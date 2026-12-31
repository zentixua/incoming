# The dust wave of a nuclear burst

The picture agreed on (the reference and its numbers: `wave-passport.md`; it is a presentation, marked so in the code): dust stands along the whole front at its full height from the first moment, with no gap; its face is dark, the crest's edge lit from
behind; behind it lies an uneven, restless mass with a sharp top under a clear sky. The dust does not run on with the front.

**One law for every burst**, told in the front's own measures: a length by the crest (`Front.top`), a speed by the throw (`Front.ahead`, `up`), an age by the time the wind blows (`Front.duration`). What a wave gives (mass by ground, crest, throw,
arrival) stays `GroundWave`'s: 15 kt at 1.9 km has a crest of 20 m thrown at 36 m/s; in the default world its front runs at 206 m/s there, the reference's at 204.

## The law
**One shape for all that show the front** (`bank.glsl`): how high its dust stands so many metres behind its edge. The picture draws it, the dust is stamped by it, the grains climb it; nobody keeps a height of their own. Two laws, one near and one far, met
at 60 m from the eye in a step, and the face sank before it came.

| Step | Where |
|---|---|
| The face goes up as a wall and rounds to the crest within `RISES` metres behind the edge, a little over the murk (`TUBE`); no place is lower than that, heaps are only added | `bank()`, `more()`, `begins()` (`bank.glsl`) |
| The front stamps the dust to that height as it runs over a place, once, and throws the air there once; behind the crest the dust stands where the law comes to rest | `filled()` (`thrown.glsl`), `wave.csh`, `hurl.csh` |
| From then on the air has it: whirls for a while, the dust's weight and its drag on the ground bring it to rest | `hurl.csh` |
| Light: the burst's own goes through this dust far more easily than the eye does, with a shade by the dust nearest on its way, so crests are lit and the side turned away is dark; of other light in its own shade it keeps little | `light.csh`, `march.csh` |

**Why no air lifts it:** the front goes some 10 m in a step of the simulation, and its face stands 12 m high after that way. No push lifts dust so fast, and the pressure takes an even push up away again.

**Whether it rolls** is measured on a film: lumps followed in the picture that rides with the front climb the reference's far face at 43 m/s, 9 and 6 m under the crest, at 21 three metres under it and at 1 on it. Dust that stands and is only uncovered gives 9, 6 and 3.

## What the eye is shown
The cells hold all the dust and move it. At 2 m by the eye and a third of a crest afar they cannot hold the shape of a lump, so two things tell the picture how a cell's dust lies in it; neither has mass, nor acts on the air.

| Where | What | Files |
|---|---|---|
| To some 230 m from the eye | Grains: they wake in the ground as the front passes, go with the solved air and small whirls of their own, and live 4 to 8 s. Where they are dense the cell's dust is denser | `Grains`, `grains.csh`, `gather.csh`, `grained.glsl` |
| The face everywhere, to the eye itself; behind the crest from some 110 m on | The drawn roll: the law's shape, and lumps that climb it, pass over the crest and stay behind. By the eye the mass behind the crest is the cells' own, but not for an eye over thin dust, where the crest is under some 11 to 15 m and the land about it gentle: from there it was a round clearing of bare land (`Waves.over`). Between hills it is the cells' own all the same (`Waves.gentle`). On the face within 420 m of the eye it has round lumps of its own besides, over 15 kt so many times farther as the burst's crest is higher | `Waves.roll`, `bank.glsl`, `rolling.glsl` |

- **An eye in the dust sees no clear way out.** The grains take a fixed amount from every cell, the fog mixed into the air beside a lump; three seconds behind the front the murk is thinner than that, and the sky stood open over a player. Half of a cell's dust stays within 20 m of an eye under the crest (`INMURK`). An eye over the crest gets no such floor: it made smooth balls of the billows.
- **The shade the lumps of the grains throw on each other** is worked out once a step for a cell of a small volume of its own (`gather.csh`, `SHADE`; 5 MB), by the light of the last picture. The march reads it once; it had asked the windows three times more for every sample.
- **One front has the drawn roll:** the one nearest to the eye in time, by its arrival there, coming or gone by (`Waves.away`). Any other is shown by its cells alone, pale and flat from afar.
- **Lumps of one size stand on the whole face,** near the eye with smaller ones on them. The great lump alone gives the tone: told by themselves the small ones were white balls. By a greater crest they grow by its root only and keep their size while the front runs. The edge begins at one distance everywhere, some 6 m behind the front by any crest (by a share of a megaton's, the bare land between lay in shadow as a black line); a ragged edge by the place stood in steps with upright sides.
- **The cells are thrown forward and never up,** in cells of any width: the bank is filled to its height, no more than 1.7 crests (`STANDS`). A throw upward hung scraps 40 to 60 m high in the sky.
- **A wall leaves dust behind it wherever it is still a wall** (`GroundWave.left`): a quarter of a metre of depth from above for each metre of crest, five at most, none under two metres. What breaks and is swept up ends far sooner than the wall, and 4 km from 20 kt a wall of ten metres left bare grass. Near a burst the law gives more and nothing is added.
- **What only the drawn dust has fades toward the eye.** Far behind the front it rises in hills (`SWELLS`) and toward the stem in a mound (`MOUND`), and no cell stands so high: the two begin 300 m from the eye on the burst's side and are whole at 1000. Where the roll goes over into the cells they are of one height and of one light, or a dark band lies there, seen from a hill: far off the wave's cells take the light over the crest, as the roll does (`banked`, `top_`). By their own the tops that stand over the mass were a thin dark line across at eye height.
- **Over water** the front goes on with the dust of its shore for 600 m and is white spray by 1200; on land it is of earth again within some tens of metres (`Front.Water`, `Waves.Wave.cross`). Matter and roll ask the same number. Ground the client knows nothing of is neither: the wall goes on as it was.
- **Once the front has gone over the eye the law lets go** (`Waves.holds`): one second and the wind's time there after it has passed, over half as long again. The matter was stamped by the same law and has come to rest by it, so the
  cells hold what is seen; of the drawn bank there was only a ruled pale strip along the horizon. From then on, and in any picture without a front, the march is a program without the law (`CALM`): the same picture with 112 registers and
  34 KB of code for 128 and 58. On a card the law cost a third of the march there although it was hardly asked. The rust that lies on the stem and the cap while the bank is drawn fades with it.
- **A lump tells the join of the frames which way it goes** (`rolls`), or each climbing one was drawn out into a strand. But no lump of the foot was under the ground a frame ago: there the last picture had no dust, and land and sky shone through the foot in every other frame.
- **Under the flash the ball alone lights the face:** the day is dimmed for the eye, dust and all. What the shade of the bank holds of the ball's light has an end (`MOST_`), and that end is the face's as a whole: a fold keeps its share under it, or every lump came up to one brown.
- **The dust lies level in the low ground, and hills stand out of it.** It is heavier than air: its top is told from the level the layer rests on (`Country`: the mean of the country some eight crests wide, then of that ground alone which lies no higher), its bottom is the ground itself. Both belong to the place (`land.glsl`) and are final before the front is there, so nothing jumps as the front runs on. With one height for the whole front, that on the way to the eye, the wall leapt with every hill on that line. The engine's own weight can not make the level while the front goes by: down a slope of 25 % its dust runs 1 to 2 m/s, and a valley 300 m wide would take half a minute. Beyond a plateau's edge the layer is thin for the first 100 to 200 m. On ground that comes near the layer's top or over it, the shadow on the land leaves out what the cells hold over that top (`shade.csh`): a summit is as light as the picture shows the dust round it. The ball's light on land, too, is dimmed by how high a place lies over that level (`Matter.level` at the eye, `NukePall`), not over the ground under the eye. The wall's foot lies on the ground itself (`overSoil`): over 25 m of crest it leans back, and told by the level it left each slope before it bare.
- **Thin dust seen from over it is a veil.** Where the crest is low (`Waves.over`: the eye out of the dust, a crest under some 11 to 15 m) the fine detail breaks the layer up less (`EVENLY`): by its lumps, right for an eye in it, it lay in rags on bare grass. It goes over in some seconds (`MatterPicture.eased`): a second front that takes the first one's place, or the last one gone, would tear the veil at once.

## Cost
The march over a great wave takes 128 registers on AMD, by day and by night, all there are: who adds to it gives back (`registers.py march:VAST march:VAST:NIGHT`). The grains take 210 MB of the card's memory, only from the first wave that throws dust on (`Grains.make`). The dust's bricks are asked for as any other wave's, so a step's cost has the bound it had, whatever the number of strikes.
