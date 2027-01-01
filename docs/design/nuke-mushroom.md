# Nuclear cloud and fireball

What draws a nuclear burst and why it is made so. The working rules are in `.claude/rules/nuclear-client.md`; the laws (rise,
fireball, lifetime) are in `nuclear/model/` and `.claude/rules/nuclear.md`; the engine is `matter-engine.md`.

## The cloud
- Cap, ring, stem, the dust drawn into it, the smoke of the fires and a water column are matter in the engine's solved air,
  at life size: cells grow to 512 m (`docs/design/matter/`), so a cap of some kilometres is some thirty cells across, wherever it is seen
  from (`Mushroom.cell`: a tenth of its radius, so the young cap is round too; with twice as many cells the grown one falls apart). Nothing
  tells the cloud its shape: wind, a hill, a neighbouring burst or the fires' smoke meet it in the same air.
- `matter/source/Mushroom` gives the causes; their sizes are measured on film of Grable (15 kt at 160 m, 7 to 30 s) and Dog (21 kt at 432 m):
  - **Lift.** The engine's air has one density and one stability; real air thins with height and the cloud's own water warms
    it, so the ball's heat alone would carry it two to three times lower. The missing lift comes from the balance of a rising
    ball (Turner 1973) that must climb as the measured clouds did (`CloudModel`); it is given in the
    cloud's own ring.
  - **Air for thin air.** A real cloud widens as the air thins; in the engine that share comes in as air.
  - **NO₂** of the ball, brown in and through the light; **drops** of the air taken in, which whiten the outside in 1–2 min
    (`MushroomModel.capDrops`, DESIGN-nuke §1.3), born in the cap's middle once it has risen (DESIGN-nuke §1.3), over land three quarters of them soot, soil and gas, grey brown (`CAP`, `FOUL`, presentation); **soil** by its share of a surface burst's, and the
    **stem's** dust under a ball that passed over the ground: a column that grows from the ground after the cap, 1.7 times as fast (`CLIMBS`), a sixth of the cap wide (`SLIM`), near the ground nearly twice that while the ball rolls up (`STOUT`), up into the cap,
    thinner under a higher burst. Given at the ground alone, it came up as separate puffs in coarse cells;
    the **foot of the ball** (`foot`): what of a ball near the ground stays behind as its upper part goes up, given in the first four seconds; without it a white ball stood on a dark stem. No second cap comes of it (owner's word: one cap on one stem, as in Silo, though film of Fizeau has two); what is left of it hangs under the cap in torn strands;
    the **bank** of hot dust heaps round the foot (`bank`), one against the next and lower outwards (one alone stood over the wave's dust as a bush), where the wave's own dust is an even sheet.
  - **Light** of the core that the cap rolls round (`Mushroom.shine`): the folds shut it in by some twenty seconds at 15 kt (`OPENS`), or it lights what hangs under the cap like another blast. Its colour is of matter no cooler than 2100 K (`ORANGE`, presentation): as cool as the law has it, the slit was dull pink by day where film of Grable has it bright orange, at 12 and 18 s and not at 30.
  - **Water** when the burst is on or low over water: `WaterModel`'s height and width by the law of every water blast
    (`WaterBlast.thrown`).
- The cap is made of lobes with creases between them, as on film of Grable at 12 to 30 s: a ring that rises comes apart round itself (Widnall 1974). In cells of a fifth of its radius the air
  does not do it by itself, so the motion its law gives it is that of a lobed body (`lobes.glsl`, `MatterEngine.lobes`: from the first rise on, whole after a radius and a fifth, gone after three: a burning ball is torn into great masses, a grown cap is round), and its fire is tied to them: a lobe burns, the crease between two is dark (`fiery`), turned another way in
  each cloud. Smooth, it was one dome under even knobs, "cotton wool", whatever the light.
  The lobes are of unequal strength (`UNEVEN`), so both sides are not alike, and push the smoke out where they stand and in at the creases (`BULGES`). Over its top the creases are shallow: where one fell there a cap was split in two.
  As its fire goes out they go, and the cap's eddies take their place (`eddies.glsl`, `Mushroom.grown`). In cells of a fifteenth of the radius, held to its law's smooth motion, the air has none of its own, so they were worked out once in fine
  cells (`tools/bake_fx/eddies.py`): a rising ball of hot gas in its own measure, lengths over its radius, speeds over its rise, time as radii risen. In that measure all such balls are one, and its eddies stay as strong and as wide
  (Turner 1957), so with one record the lobes of any yield grow with the cloud, get fewer in the view and slower, for as long as it rises; it moves in the cloud's own frame, with its lean and the wind. Only the motion is given, less that of
  the ring: the gas makes the lobes. This smoke is so thick that a trace of it, smeared by the cells, shuts a crease, so the eddies of a young cap are half as strong again (`DEEPER`). Sixty bumps laid evenly over the ball (tried) were an even field by themselves, the "brain", and
  begun before the fire was out the eddies mixed its last embers away.
  The lobes go out from a little above the cloud's middle down to a little below it: one that stood on the middle pushed the smoke out under it too, so the burning ball hung lower on that side, and what was drawn in under the cap later left that lump beside the stem as a hook.
  Under it air is drawn in from behind to the axis, up into it and out to the sides within it (`DRAWS`, `drawn`; Turner 1957), and takes back the smoke that the cap lost: without it, or with too little under a young cap, that smoke hung beside the stem as a slanting lump. A third of it comes in along the ground (`EARTH`), so that the stem is one width down to it. That flow has no source at any height: what comes in without going on falls, strikes the ground at 80 m/s and sweeps the dust of the foot into mounds that hide the stem.
  Look at it from a player's place too (`dist=1900 stand=80`): from ten kilometres the cells are others, and so is the form. The cells of a rising body that cross its edge
  change size one after another along a slant (`MatterEngine.sweep`), or the whole outline jumped in one frame.
- For the first second its gas and soil are given within the ball, which starts at the burst's height (`Mushroom.inside`, `Rise.high`): what stood out over it was a black ring round the fire.
- A high burst's stem starts apart from the cloud, with clean air between them, and comes up to it later; from three ball radii up there is none. It is much slimmer than the ball
  (`SLENDER`: finer cells of its own) and made of swellings of unequal size off its axis (`knobs`), as on film of Dog (21 kt at 432 m); an even column was a tower.
- Finer cells are asked for a third of its radius round the cloud as well (`Mushroom.fine`, `ROOM`): the top rises 25 m in a step, and in the coarse cells above it was a flat slab over the cap till finer ones came.
- `NuclearHaze` gives each burning place's soot and heat; columns, their merging and the smoke's top are the flow's. Fire
  whirls are turning air. `FireStorms` gives the fires to the engine as lamps, so their smoke glows from below.
- Life size and time are tried without the game first (`strikeLab`: `LabMushroom`, `LabStorm`); only a take from the game proves them.

## The fireball
- `NukeBall` (law) and `fx/layer/NukePass` (`fx_nuke_ball`, `fx_nuke`): the smooth white ball of the first two seconds or so, then only its light. The cloud is in the engine from the first
  second, and the ball gives way to it while both are still white (`NukeBall.stands`: `GIVES` .17 to `GIVEN` .26 of the roll-up: sooner the smoke is not yet hot to its top, and the ball stood as grey glass).
- **All fire after that is the smoke itself**: the engine's gas shines by the heat it carries (`Mushroom.hot`, `Matter.Event.hot`, `matter/picture.md` "Fire of a great cloud"). So the crust grows where cold air is
  drawn in, the folds let the fire out, and it goes out by mixing; nothing is drawn over the smoke. The gas at first has the temperature `GLOWS`, falls to `EMBERS`, slowly to the fourth second and then fast, and goes out.
  By film of Fizeau (11 kt on a tower): white lumps at 2 to 3 s, fire in cells between
  dark smoke at 5, in the cracks at 7, embers at 9, none at 12. A body of fire of its own over the smoke, however it is shaped, reads as a sticker: smooth, with an edge, and it ends at once.
- A burst counts as one on the ground when its ball touches it (`NuclearWarhead.geometry`): its ball is larger and its clock slower. Compare with film by that law, in the lab too (`LabMushroom`, `surface=`).
- The stem is strands of dust round the thin trunk of soil that the ball took up; the strands give its width (`Mushroom.stem`). They stand close and most of their dust comes at once: far apart and dense, the little that mixed out of them hid the sky as a veil and then as a stem over half the cap wide. It is there under every burst near the ground, one on the ground included; in life .27 of the cap at 14 s and .21 to .23 at 19 to 23 s (by eye, film of Fizeau); the goal is .25 to .45 of the cap across from 14 s on, over its whole height, not a triangle widening to the ground (the owner's reference; Fizeau, on a tower, is the wider one), from 19 s on .21 is enough. Its dust (`STEM`) is no more than hides what is behind the whole stem: were one cell of it enough, its outline would be the steps of the cells and its face flat. So thin it shows the fire at the ball's foot too: white to the ground at 3 s, orange at 5, dark by 7 (Fizeau). Its cells stay those of the young stem (16 m at 15 kt): in
  32 m it was a square tower with one straight line between light and shade. Bent strands were tried: a heap of boulders.
- The stem's relief is long smooth strands, two and a half times as long as wide, the cap's and that of the collar under it is round clubs (film of Fizeau at 13 to 23 s). It is one law of the drawing for every cloud that rises: gas
  dragged up between the ground and the cloud has been drawn out, so its lumps begin drawn out (`drawn.glsl`, added where the picture reads the place in the noise), some seconds after the fire is out (`DRAWS`: on film the stem is
  one column at 13 to 16 s, strands are plain by 19 s). It goes by the cloud's way; measured from the air's motion cell by cell it laid folds across the stem. What lies thin round the stem is a soft veil with little relief
  (`most` in light.csh): by whole lumps it was torn, and the sky stood in its gaps.
- Surface pattern is baked (`NukeBallSurface`, `textures/fx/nukeball.bin`, `tools/bake_fx`: Mantaflow hot-gas bubble); it
  follows the rise in ball radii (`surfaceRise`, one pattern for all yields). The bake uses a 1 m sphere: Mantaflow buoyancy
  is per cell, a 200 m one does not rise.
- Its light is a Lambertian sphere at black-body brightness (`MushroomModel.light`, L·R²/d²) on the world (`NukeBall.balls`),
  the engine's matter, particles (`FxLights`), glare (`NukeRenderer.fireballs`), amber sky (`NukeSky.amber`; glare uses the
  weather at the burst) and the condensation rings. It stays in frame measure; capping it to the on-screen ball's brightness kills
  the night haze glow and the day orange ground light.
- The ball gets fireball exposure and a film curve (presentation; `NukeExposure` ↔ `nukeBallGain`, `nukeFilm*`): exposed for
  the visible surface. 15 kt is white till its smoke takes over (`NukeBall.stands`). No handover to the frame's own exposure: the curve ends in it, where the ball is dimmer
  than white, and a handover made the fading ball brighter for a moment. Blend finished images, never emission.
- The ball is shown between its skin's temperature and its core's (`NukeBall.SKIN`): the fire shows between the knobs. The light on the world stays the skin's (`FlashLight.source`).
- The smoke's lobes stand out over the ball that is given, so a grown cap is given `LEAN` of the law's radius: the law's is that of the outline seen. It comes slowly: a body whose motion draws in
  faster than its smoke drops the smoke's edge under itself, and from 14 s on cap and stem were one cone. For the same reason the soil of a ball on the ground goes
  into its upper part, which rises with the cap. What to measure: the width by height over the cap's, from 14 s on: the stem .25 to .45 of it at its narrowest, no dust round the foot higher than a fifth of the cloud.
- The core inside the rolled cap lights the cloud from within; what leaves the cloud is the light of its skin (`Mushroom.shine`, `Matter.Glow`: the share kept). Lit by the core itself, far dust at night was brighter at 9 s than the cloud, for
  the eye adapts to the skin's light.
- Fire and smoke are one body: the ball, its light and the cloud go with the wind by one way (`ClientNuclear.Active.cap`), and the smoke's skin, the stem's included, is burnt brown beside its fire while the cap is a
  ball, as on film of Fizeau, and slowly pale from the roll-up on (`Mushroom.skin`, presentation; the engine's `SKIN` and `HUE`): once the fire is out it is dark smoke grey (`ASH`), then pale (`SLATE`), its lit side twice as light as the shaded one at 21 s. No wider than the cap, or other smoke beside it is burnt too; over water it is white.
- Lumps of the cap's smoke have sizes in metres. While the fire shows they are knobs of 32 to 64 m, the dark crust it breaks through; when it goes out (`Mushroom.EASES` to `EASED` of the roll-up) they give way to a few
  great lobes of 128 to 256 m with the fine on them (`RELIEF` in `detail.glsl`: one law with the dust on the ground, each lump as high as it is wide by the same share; what is wider than four cells is the engine's to make). By film the light and shade of small sizes is half to three quarters of that of great ones; as strong as they, the cap is a brain. The stem keeps its knobs, and their light as long as they are
  its burnt crust: as the skin turns pale (`TURNS` to `PALE` of the roll-up, 17 to 36 s at 15 kt) it is lit by its own form like the cap, with an eighth of that light left to the knobs. By all of it the late stem was a net of pale and dark scales, all of one size. Only the light
  goes over: with the cap's weights of lumps too the steps of its cells stood out on its sides as squares.
- Matter cannot exceed screen white: overbrightness becomes pixel coverage over what is behind; otherwise a ball in distant
  haze is a pale patch in the day sky.
- `NukeExposure.cap` (≤ on-screen ball, then L·R²/d²) is only for glare/veil
  (`NukeExposure.capShown`). Droplet phase near the ball averages its disc (`hgDisc`): a point peak makes the mist outshine
  the ball.
- Flash frame: `NukeFlash.overexposed` (DESIGN-nuke §6); eye veil from the pulse maximum.

## Air and distance
- Far clip is `renderDistance × 4`: ball and sky beyond are compressed (`NukeRenderer`).
- Distant ball: Koschmieder, L = T·L_ball + (1 − T)·airlight, airlight being vanilla's sky along the pixel without sun, moon
  and stars (`getSkyColor`, `FxLayer.fogColor`). Never sample the frame for it: it carries the sun and nearby blocks. Haze
  thins with altitude, rain and storm do not (the cap is invisible in a thunderstorm).
