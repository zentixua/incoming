# Matter sources: what an event puts into the air

One engine moves all smoke and dust; it knows matter, not weapons. A **source** tells it how much matter, of what kind, where, when and with
what force. The types are the engine's (`ua.zentix.matter.source`), the laws and makers ours (`client/matter/source/`); both Minecraft-free. The shape of a cloud comes from the motion of the air, so a source holds causes
only: no caps, stems or outlines.

## Form

`MatterSource` = a list of `Emitter`s and an optional `Front`.

- **Emitter**: totals (`Amounts`) and a table of moments: age, share released so far, `Shape` (ball, disc, ring along the ground, column, jet).
  A step from t₀ to t₁ gets totals × (share(t₁) − share(t₀)), so any frame rate releases exactly the totals.
- **Amounts**, all in units the solver integrates over volume: soot, fine dust, coarse dust, mist and thrown grains as extinction area, m²
  (mass × mass extinction); heat as buoyancy, m⁴/s² (g·Q/(ρ·c_p·T)); gas, m³; push, m⁴/s (momentum over air density), with a part directed
  away from the axis. `Emitter.rate` gives them per second.
- **Front** (`GroundWave` makes a detonation's, `LandBlast.wave` of the explosions library a charge's): by distance and kind of ground, the dust the blast wind lifts from a square metre, its arrival, duration and layer top.
  A front may also throw the air near the ground (`ahead`, `up` by distance, `hurl.csh`): along the ground, then up in tongues, then no more. What still rises over the crest is stopped, else the wall
  grew to twice its crest in two seconds. Where it stands differs from place to place (`stands` in `thrown.glsl`: ridges,
  hollows, flutes along its way, long swells), or its top is a lid. The dust is born nearly to that height right behind the edge, so the face is steep and opaque; the thrown air shapes it, so the wall has lobes and hollows of its own and not a layer's flat top: two or three crests wide and one (`tongues`). Reference: the wave in Silo S3E09 (2:08), followed picture by picture: at an edge of 200 m/s the dust goes 25-65 m/s ahead and 25-45 up;
  opaque to two thirds of the crest in .12 s, at the crest of 25 m in .3 s, then no growth and no curl over it. Behind the edge its billows go on and turn over: 6 px a frame and 113 °/s there, lumps .33 alike after .2 s; ours 3.5, 51 and .74 from the same place in the game before the whirls were let go.
  So the front leaves a wind behind it, a pressure wave's stretched in time, and whirls as wide as the crest. That wind is of pressed air: without its own divergence (`u.w`) the pressure undid it, and the dust stood still .3 s after the edge.
  It drives the whirls (`eddies`) for half its time, or they mixed the hollows full and the dust was even a second later; then they turn on and die by the air's own law, for held down the dust crept at half the speed for seconds. From then on only the wind along its way is held, by both level parts of the speed together: held part by part, the whirls lived only where the front went along an axis of the world (across its way 1.2 m/s on a diagonal, now 4-5, 5-7 on an axis; `run.sh surge turn=45`). In cells as wide as the crest is high no ridge is told from a hollow, and the dust ended in a line as straight
  as the horizon: there it lies in heaps six crests wide, few high and many low (`far` in `wave.csh`). How wide the cells are is asked of a whole column by those on its ground (`footing`): where wide cells lay over finer ones each had a height of its own, and the top of a heap hung in clean air (`run.sh column`).
  A heap is seen from the ground up: what has been given of it fills its column evenly to a top that rises as it comes (`filled`), whatever the step, within .3 of the time the wind blows (`STEEPFAR`). And it has dust by its height (`SPREADFAR`), low places less of it, the same in all.
  Spread over the whole height at each step, and a third more at most in a heap five crests high, its top was so thin beside its foot that the detail left scraps of it, and they stood in the sky as puffs before the heap was seen (`run.sh heaps`; [`heaps.jpg`](heaps.jpg): 100 kt from 3300 m at 9.8, 10.65, 10.75, 10.85, 10.95 s, before on the left).
  Greater rolls lie in the layer (`rolls`): 1.5 and 4.5 crests wide, five times as long along the wave's way, by a potential that is nothing at the ground and at .8 crests, under the dust's top, so no air goes through either and none that is clear is turned in; in cells too wide to tell them there are none. Rolls whose speed was only cut off at the layer's top stood over it as draughts, swept clear air down to the ground in holes that stayed for ten seconds. Hollows stand a quarter of a crest and more (`HOLLOW`, `LOWEST`): lower ones lay under the rolls, which swept them bare, and one saw the sky from inside. No ridge is born over 1.5 crests (`HIGHEST`), and the raised dust weighs threefold what it would (`HEAVY`, hurl.csh; presentation): else the whirls lifted the layer to twice the crest in fifteen seconds and hid the stem. Height `HIGHEST`, `HEAPED`, `TALL`; ragged edge `late`.
  `tools/matter_lab/check.sh` holds the order and the speeds (`run.sh surge check=1`).
  The swell that lifts the dust is less where walls stand beside it (`roomy`): held to that of open ground, a yard's air left through its slits and windows at 420 m/s, of 240 in the open, and each step was cut in parts
  for it. Check: `run.sh surge town=1 check=1 law=1`.
- **Unevenness**: a weight by direction (for the wave: by place on the ground) from an integer hash of the seed, the same on every client. Where
  a ball throws more it reaches farther, not denser (radius × weight^⅓): a denser patch inside opaque matter is not seen. On the ground more is
  denser. presentation.

Fine dust is the 3, 15 and 40 µm bins of `DustModel` (settling at most 0.12 m/s), coarse the 120 and 400 µm bins (0.95 m/s, mean by extinction).

## Laws

What a charge gives (the first ten rows, and water) is computed by the explosions library, one law for a strike and for a TNT: `LandBlast`, `WaterBlast` in `mod/effects/src/blast`; `Burst` names a strike's charge, fuel, ground and crater.

| Cause | Law | Source |
|---|---|---|
| Charge heat | 1.3 MJ/kg TNT left in the air, over 0.02·W^⅓ s (est.) | Church 1969 |
| Charge soot | free carbon × 0.03 × 10⁴ m²/kg | EPA/600/R-98/103 |
| Charge gas | the volume its heat makes, B/g, and 0.7 m³/kg of products (est.) | constant-pressure heating |
| Stirring | 0.1 of 2000 m/s of the products' mass, outward (est.) | only its uneven part survives the pressure |
| Tank fuel | ¾ burns in a ball of 5.8·M^⅓ m over 0.45·M^⅓ s, what is left falling as (1 − t/T)³ (est.: burnt at its surface), 0.3 radiated; flight momentum along the ground kept | CCPS 1994 through `FuelBall` |
| Fuel soot | pool-fire yield 0.04 × 0.1 (est.) | held to footage: grey-brown clouds, albedo about 0.6 with the crater's dust |
| Crater dust | mass × 0.00253 with the detonation products, × 0.00734 with the thrown soil, both small, the slowest half of the latter also in the products (est.: such grains stop in millimetres of air and go with the gas; none for the fuel's ball); × 0.0185 coarse along the ground | COMBIC, ARL-TR-1831, table B-9. Plumes over open detonations hold 0.13 to 0.20 kg of PM10 a kilogram of TNT, soil taken in (Aurell et al. 2011 and the optical measurement in J. Air Waste Manage. Assoc., doi 10.1080/10962247.2013.851045); here 0.17 |
| Stem | 0.3 of the heat and soot of products and fuel, and with it 0.4 of the slowest soil's small dust, goes up from the crater with the ball and after it, over 0.8·B^¼ s (B: buoyancy, m⁴/s²; a missile 16 s, a Shahed-136 10 s), dying down, from a foot 0.8 of the radius the gas fills; in raids and far strikes in half the time (all est.) | what stays in the crater, its soil and the sprayed fuel; COMBIC has three times the cap's dust in the stem. A missile's stem after 15 s is 20 m wide under a head of 68 m; all given at once it was 1 m |
| Crushed hard ground | fines `Matter.fines`, split in the same proportions; no thrown grains | `BlastTarget.Matter` |
| Thrown soil | jets at 45° ± 10°, uneven shares, by classes of speed ending at 4, 15, 50, 100 % of the mass (est.): eight, eight, four, and the slowest half as one low column over the crater; in a raid or from 400 m away one stream a class: thin streaks tens of metres long, half the soil low round the crater; slowed as 5 cm clods where soil is cohesive or as one body until it has swept its mass of air (est.); the air of a stream takes its push only until both move together (est.); dust shed on the way up | Housen, Schmidt, Holsapple 1983; drag of a sphere |
| Ground skirt | ring from the crater to 4·W^⅓ m in 0.5 s; in a bowl wider than the crater (walls from 2 m high and steeper than 1:2 all round, est.: `OurLand.open`) to its walls | ASL-CR-80-32 |
| Wave dust | by ground, a table of the entrainment law over W^⅓ (`LandBlast.wave`; under a charge high in the air it gives about half of the law's dust): sand threshold 0.28 m/s, bare soil 0.34, snow as soil (white, est.), a fifth of it (est.: the wind lasts hundredths of a second); turf: a twelfth (est.) of the soil torn turf frees, by the excess of the wind's shear over the turf's strength; stone, brick, wood: the same wind takes the dust that lies on them, 1.2 g/m² at most (quiet streets, AP-42: 2.5 in 1996, 0.6 in 2011; presentation: twice `DustModel.Surface.HARD`), and it lies there once: a later wave finds what earlier ones left, a day of the world later all of it (est.; `Swept`: by the ground the engine reads for the wave, so a shut yard, a roof or a hall keeps the street's dust where it lies, and in whatever order strikes are told); water: none | Gaj and Small 1991, Kuhl; `Ground.lies` |
| Buried burst | crater, heat, soot, skirt and wave by `BuriedBlast`; throw steeper by up to 30° (est.); held in: a choked jet from the bore until the gas is out, then subsidence | `BuriedBlast` |
| Collapse | 0.032 m²/kg after an 8 m fall, by the energy that broke something, in the fall or as a blast tore it out, no more than 240 J/kg a blow, 0.4 of it fine (est.); air under it leaves sideways at half the fall's speed (est.). Ground that sinks over a held bomb gives by its own fall, nothing beside it; a block that burnt through gives none | `Rubble`, `Struck`, `Collapse.FINEST` of the destruction library; Rittinger; Costa and others 2025 |
| Crater fuel, substation oil | convective 0.7 of the heat and the soot over the flame's height, course of `FuelPool.share` | Heskestad; NFPA 92 |
| Launch and trail | one law along the path: `LaunchJet.groundShare` of heat, smoke and push goes into the ground's disc with its dust, the rest into the air behind the nozzle, along the run a starting jet makes meanwhile; the smoke the trail lays in the air under a nozzle that climbs is not given at the ground again (`LaunchJet.lands`) | Papanicolaou and List 1988; Hill and Ouellette 1999 |
| Water | twenty jets of drops of some 4 mm (est.), of three speeds, few and thin the fast, a dome the slow (est.), in raids and far off a dozen thicker ones; then a ring of spray, .3 of the column's radius high (est.), as the slow water falls: a share of it, the column's height / 300 m and at most 1, is mist, the rest drops that are down again in seconds (est.; [`pond.jpg`](pond.jpg): one TNT in a pond at 5, 9, 12, 20 s, on the left with mist alone); fuel burns above it as over land; no dust. Ordinary explosions throw it half as high (not physical) | Swisdak 1978; `WaterBlast` of the explosions library |
| Nuclear wave | `DustModel.column` to where its depth is 0.02, with the flash's heat in the ground given off over 60 s; a town gives debris dust | `DustModel` |
| Fire-zone haze | depth × 2R × wind × `FireStormLaw.smoke`: what keeps the haze over the zone while the wind carries it away | `SmokeParcels` |

Of what hides light in a Shahed-136's cloud on soil 47 % is soot and 53 % fine dust, in a missile's 40 % and 60 %; on stone six sevenths are soot.

Soot and dust are born together: apart, the soot of the products is a black lobe of its own, and where it stands on the eye's side the near cloud is black, though
the whole holds as much dust as footage asks for. Only what the fuel's ball leaves is dark. [`soot-dust.jpg`](soot-dust.jpg): a Shahed-136 on turf in the game from 14 m, about 0.5 to 2 s, dust apart from the soot
(above) and with it (below); under them the lab at 1 s from four sides, in the same order.

The soil of a crater is the law's bowl, half as deep as its radius (`BlastClient.place`, `CraterModel`), for a TNT as for a strike, never the wider hole the game digs. [`tnt-dust.jpg`](tnt-dust.jpg): 50 TNT on grass at 2, 5, 10, 20, 40 and
60 s in the default wind, above with a bowl as deep as its radius (160 000 m² of fine dust), below by the law (80 000): less dust along the ground, and what is hot rises higher and darker, for its soot is the same.

The wave lifts dust from the first surface under open sky only, so none rises inside a closed house; what enters through a door comes with the air.

## The account

Every giver counts from its cause: kilograms of charge, fuel or soil, joules of a blow, square metres swept. One event is given by one of them, a factor laid over another's matter is no cause, and
nothing is given once the cause has ended: a fire gives while it burns, a wave while it runs, a fall until its last piece lies. `BirthsTest` counts a standard set by hand against
the givers and lists every file that makes matter: a new giver enters the list, the count and the table above. Given per unit, m²: soot 55 a kilogram of TNT; fine dust 83 a kilogram in soil, 12 in
rock; .0004 a joule of a blow; 298 a kilogram of wood that burns. A nuclear burst's town gives its debris dust by the wave and by its broken walls (`Breach`) both: the wave .1 kg on
a square metre of hard ground where all houses fall (99 % of what it lifts there, 10.9 m² a square metre), a broken block of masonry 1.15 kg (124 m²) within 160 blocks of the eye. The haze of its fire zone and the columns of its fires
have no common sum either: the haze is .1 to .3 % of the soot (15 kt on the ground: 3.8·10⁸ of 1.75·10¹¹ m² over the whole fire).

## In the engine

`Release` is one emitter's part of one step: its shape and the amounts. `weigh.csh` sums the shapes' weights over the open air of the finest
cells in sight of the shape's middle, then `src_m.csh` (matter, heat) and `push.csh` (push, gas) share the amounts by those sums, so a step gives
its whole amounts at any cell size and beside any blocks. Gas goes into the divergence the pressure step solves for. `Waves` holds a running wave's
map: the first surface under open sky and what a square metre of it gives.

The solver carries six kinds of matter and the dust's colour in two volumes that move in one pass: soot, fine and coarse dust with the heat;
mist (white: spray, snow), thrown grains (`Amounts.grains`: soil and drops, falling at 5 m/s and pulling the air down by their weight, 0.3 m of extinction to the air's (est.)), and the red and blue of the dust, each times
its extinction, so clouds of different ground mix as their matter does (presentation: green is their plain mean). Colour falls with the coarse
dust and the grains it belongs to.

`MatterGame` turns the game's events into sources: strikes (with the weapon's speed for its fuel), water strikes, buried bombs, bomb entries, vents,
collapses, fires one second at a time (they follow extinguishing and power), and the share of a launch the ground takes. A motor's trail in the air
is the engine's too where it is a few cells wide and has a body, in bricks and card time that give way to every other cloud; a thinner or fainter one stays the tube. A launch's cloud left alone in the air gives up nearly half of its bricks within its first minute (`MatterEngine.resting`). An event met
up to 2 s late gives at once what it has missed. An older one plays its past unseen, its first 90 s in the steps and cells of a live client where the card can keep up, the rest on coarse ones. The past waits until the
ground of every cloud on the server's list is there (up to 5 s): a cloud that came after it would give only what is left of it. A fire found
burning gives its last minute (est.) the same way; since when a substation burns comes with its chunk (`S2C.SubstationFire`).

A fire narrower than its cells gives its smoke along the way of its plume by Briggs' law (`Release.fitted`), or it would warm the lowest cell and creep
along the ground: oil at 3.6 MW stood 9.6 m high after 26 s in cells of 4 m, now 12.4, and 18.7 in cells of 1 m.

A source is nowhere narrower than a cell. Beside fine cells a coarse one would therefore see a wider source and, by its volume, take nearly all of it: of a
rocket at 500 m 11 m² of 355 stayed with it, the rest hung 63 m up in a cell of 64 m. The weights are divided by the volume the source has in such cells (`over`,
`source.glsl`), and a cell coarser than those it is made for counts only where it touches the source (`touches`; check: `run.sh corner`).

What a strike throws stays on its side of the walls. A ball that rises from its burst stops under a roof (`Release.held`) and goes on once the
roof is broken; a beam, an eave or the wall above a hole is no roof, the cloud goes round it (2 or 4 m, est.). Of 17 ways looked along from a
burst, 14 ending at full blocks within 24 m make a building (est.; doors and windows allowed): its streams and skirt are born only where the
burst's own place sees them, so none lie on the roof, what a skirt would raise beyond the walls is not raised, and the wave lifts nothing in the
street. All 17 make a closed room. New gas leaves only as fast as the way out is wide: at 100 m/s (est.) through the cross-section of the
air that goes on for 24 m, measured along the same ways and beside them (`MatterBlocks.opening`; a door 2 m², the sky over a courtyard hundreds, so
only houses, cellars and caves hold any back; a fire's gas is not measured). A missile's gas of a second through one door went at 1000 to 2900 m/s, and
the solver made matter of it. What cannot leave waits, cools in 4 s (est.) and comes over a second from the burst's place once there is
room, also after the source has ended (`Release.indoors`). The server breaks walls some ticks after the burst: then the wave comes at once.
In a building the first 0.3 s go in half steps (`Matter.indoors`, for an event marked `sudden`): in
a room of 9 m a whole step takes more out of a cell than it holds and the solver makes up the difference (a Shahed-136's soot 26 % over what it
gave, in halves 0.6 %). Detonations are left out: their matter is born over kilometres. The
fireball, still drawn as a picture of its own, would show through walls: in a building (the same 14 of 17 ways, from the middle of the free height at
the burst, and a roof over most of it: out of a yard or a pit it rises) its size and its rise stay within the nearest wall, for ordinary explosions and strikes alike (`Room`), and once the walls break it grows
out by 2 m a tick (est.). For an eye in the same covered space it is drawn in its whole size: its gas fills the room, and the walls in sight cut the picture. Burning drops and sparks collide with blocks and go out where they land (`Fx.Spec.spent`); in a closed room they draw no smoke.

A bomb held in the ground shakes dust off loose ground above it (`Buried.shaken`); turf and hard ground give none. A Lancet's launch is one puff.

In a raid (over 6 strikes in 2 s) and beyond 400 m a crater's soil goes in one stream a class of speed.


Frames: [`sources-lab.jpg`](sources-lab.jpg): four weapons on turf, sand and stone and one in water, .5 to 30 s in the lab's daylight; the camera
stands 2.4 times farther from 8 s on. [`rooms-game.jpg`](rooms-game.jpg): a closed room, a house shut and broken open, concrete, a fuel fire and a
late joiner in the game.

The few big lobes of a missile's head from 8 s on are the motion's own: with cells half as wide the head breaks into as many. A trail thinner than
the engine's cells spreads and pales in them (Grad's from 60 m), so such trails, burning pieces and boosters stay tubes.
