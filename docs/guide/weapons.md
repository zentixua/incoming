# Weapons

English · [Русский](ru/weapons.md)

Eight weapons, in the order the designator lists them. Each launch uses [munitions](munitions.md) from your inventory.

| | Shahed-136 | Shahed-238 | Lancet | Tomahawk | Kh-101 | Grad | Bomb (B-2) | Nuclear (ICBM) |
|---|---|---|---|---|---|---|---|---|
| Time to impact | ≈50 s | ≈30 s | approach plus ≈25 s circling | ≈30 s | ≈30 s | 7–10 s | ≈40 s | 90 s |
| Warhead, TNT | 50 kg | 50 kg | 3 kg | ≈150 kg | ≈250 kg | 6.4 kg per rocket | 2.4 t, underground | 1 kt to 1 Mt |
| Follows a moving target | yes, through the camera | yes, through the camera | yes, through the camera | no | no | no | no | no |
| Route on the map | yes | yes | yes | yes | yes | no | yes | no |
| Shot down by a SAM | yes | yes | yes | yes | yes, but its flares fool the first interceptor | no | yes | no |

Times are for a nearby target. The world owner can change flight times.

Weapon details: [Shahed-136](#shahed), [Shahed-238](#shahed-238), [Lancet](#lancet), [Tomahawk](#tomahawk), [Kh-101](#kh-101), [Grad](#grad),
[B-2 bomb](#bomb-b-2), [ICBM](#nuclear-icbm). Reference sections cover [blast damage](#what-a-blast-does),
[flight](#how-they-fly), [appearance](#what-a-blast-looks-like) and [trails](#flames-and-smoke-trails).

Fuel burning in a crater produces a continuous roar and crackle from where it burns. It fades as the fuel runs out; the
recording does not fade and restart every few seconds. Its level and arrival time depend on the heat output and the path
to you. A fully burning Tomahawk crater is modeled at about 79 dBA at 20 blocks and 64 dBA at 100
blocks over open grass at night, from sound measurements of open gas flames.

A fireball grows from the ground and rises smoothly, drifting with the wind together with its smoke. While it burns,
orange flame with bright cores churns among dark soot, and the fuel's soot appears as the fuel burns; as it cools, it
darkens into smoke without a jump. Windows break with their own sound and shards where they stand.

## The real weapons

Each weapon is a real one. Its size, mass, warhead and engines come from open data; where a number is not published
(some engines, the share of explosive in a warhead), it is worked out from the published ones by physics. The warhead
sets everything the blast does: what it breaks and how far, the crater, wounds, and the size, timing and course of
what you see and hear.

| | Shahed-136 | Shahed-238 | Lancet-3 | Tomahawk | Kh-101 | Grad 9M22U | GBU-57 (from B-2) | Minuteman III |
|---|---|---|---|---|---|---|---|---|
| Length | 3.5 m | 3.5 m | 1.65 m | 5.56 m | 7.45 m | 2.87 m | 6.2 m | 18.2 m |
| Mass | 200 kg | 300 kg | 12 kg | 1.3 t (1.6 t with booster) | 2.4 t | 66.6 kg | 13.6 t | 36 t |
| Warhead, TNT | 50 kg | 50 kg | 3 kg | ≈150 kg | ≈250 kg | 6.4 kg | 2.4 t of explosive, underground | nuclear |
| Breaks windows up to | ≈110 m | ≈110 m | ≈25 m | ≈180 m | ≈225 m | ≈40 m | — | — |
| Brings down plank walls up to | ≈11 m | ≈11 m | ≈3 m | ≈20 m | ≈26 m | ≈5 m | — | — |
| Brings down brick walls up to | ≈6 m | ≈6 m | a hole | ≈8 m | ≈11 m | a hole | — | — |
| Brings down concrete walls up to | a hole | a hole | a hole | ≈3 m | ≈4 m | a hole | — | — |
| Crater in soil, across | ≈4.8 m | ≈4.8 m | ≈1.9 m | ≈6.9 m | ≈8.2 m | ≈2.4 m | — | — |
| Fuel left at impact | ≈30 kg | ≈40 kg | none | ≈275 kg | ≈400 kg | none | none | — |
| Real speed | 185 km/h | ≈550 km/h | 110 km/h, ≈300 in a dive | ≈900 km/h | ≈720 km/h, up to 970 | ≈690 m/s at burnout | ≈510 m/s at impact (calculated) | — |
| Goes through stone | — | — | — | — | — | — | ≈4 m in the game, ≈8–9 m in real life | — |
| Real flight height | 1.5–2.8 km | ≈3 km | 600–800 m when circling | 30–50 m over the ground | 30–70 m over the ground | apogee ≈7 km | dropped from ≈12 km | — |
| Speed in the game | ≈180 km/h | ≈540 km/h | ≈115 km/h | ≈580 km/h | ≈580 km/h | by its arc | B-2 ≈860 km/h, 170 blocks up | — |

## What a blast does

A blast is the warhead's charge in TNT, not a game explosion power. Everything follows from it:

- **The shock wave** has the pressure and impulse of a real charge of that size on the ground. A wall is judged whole: by its
  material, its thickness and how far it spans between what holds it. It breaks when the wave has pushed it so far that it can
  no longer spring back, so a short wave of a small charge breaks much less than its pressure alone suggests. In the front of
  a house about nine blocks wide and four high, one block thick:

  | Falls out to about, m (for the most part / in places) | Lancet | Grad | Shaheds | Tomahawk | Kh-101 |
  |---|---|---|---|---|---|
  | Plank walls | 3 / 4 | 5 / 7 | 11 / 22 | 20 / 40 | 26 / 52 |
  | Brick walls | hole at the hit | hole at the hit | 6 / 9 | 8 / 16 | 11 / 21 |
  | Stone walls | hole at the hit | hole at the hit | 4 / 6 | 7 / 12 | 9 / 16 |
  | Concrete walls | hole at the hit | hole at the hit | hole at the hit | 3 / 6 | 4 / 9 |

  A wall with a wider span or no support gives way farther out, a thick one closer. The wave bends round houses and over
  walls: behind a wall that holds it is much weaker close by and recovers farther on.
- **Where it goes off.** A warhead's impact fuze fires about half a millisecond after the fuze itself meets something
  (an estimate: the fuze of the Grad rocket is faster than its shortest delay setting of 1–5 ms; the others' are not
  published). The Grad's fuze sits in its nose tip. The others' sit in the warhead behind the nose: the nose crushes
  against what it cannot break through and the warhead hits that, while what the nose does break through is only a hole
  the warhead passes. Meanwhile the body keeps moving, slowed by the material by Young's penetration law, the same law
  as for the bomb. So a Tomahawk's heavy nose breaks through a plank roof, a window or a thin concrete wall met nearly head-on and
  the missile goes off inside, at the floor or the far wall; a Shahed goes off just under a plank roof and, after a
  window, at the floor or the far wall; a Grad goes off just past the boards it hit; the lighter, slower Lancet goes
  off in a plank roof; a brick or stone wall stops every body, which goes off in the wall. What the body went through
  breaks with the blast. This holds for every block by its material, whatever the building.
- **Inside a room** the hot gases of the explosion keep pushing on every wall until they escape through windows and
  doors. A Shahed that flies into a closed room blows the whole room out, the way a hit floor looks on real footage.
  A room is the air around the charge under a roof or a ceiling, a cave or a bunker as much as a house: an empty
  window or door is a vent, not open air, so a room whose windows are already gone still holds the gases long enough.
  The air under an eave, a porch or a bridge is open along a whole side: the gases leave it at once, so it is no room.
  A charge that breaches a wall or a roof from outside sends the part of its gases that went through the breach into
  the room behind. A Shahed's share blows that room's walls out; a Grad's does it to brick and
  wooden walls, not to concrete. A Lancet's share through a brick or
  concrete wall is too little for those walls, which stand while the windows, doors and plank roof go; through a plank
  roof about a third of its gases get in, enough for wooden walls and, in a small room, brick ones, but not concrete. The gases can never push
  harder than their heat allows.
- **Pieces of broken walls** fly out as real bodies: they turn, strike the ground and each other, roll and come to rest in
  a heap of blocks of their own material. The wave throws a wall it breaks by the push it gives it (its reflected impulse over
  the wall's weight per square metre); a room's gases push a wall out until it has moved its own thickness and the
  gases escape around it. How much of a broken wall flies as whole blocks depends on what a block of it stands for: about two
  blocks in three for brick and stone walls, one in three for concrete, one in fifteen for planks. The rest goes to bits,
  and the harder the wall is thrown, the more of it does, so a close wall is mostly dust and splinters while a
  farther one lies in a heap at its foot. Light pieces are held back by the air. A piece that falls or flies into a mob or a
  player hurts it. A block that lands as rubble drops no item, one that goes to bits sometimes does. A block with something of
  its own (a chest or other storage, modded storage included, a head, a bed) never lands as rubble: it breaks and drops as in
  any explosion. What the charge crushed in contact or the body went through is shattered and leaves no block. Rubble
  lands only where claims let the strike change blocks; with `world.debris_stay` off no rubble lands.
- **The crater** follows the law for a charge on the ground, 0.65·∛W metres across and a quarter of that deep, made twice as large (not
  physical: by the law a block of TNT digs a single block of a metre), the same for every explosion of the game: about 1.3·∛W metres across. Only ground is dug so wide; what people build loses what the law takes. It is
  smaller in rock; dry sand and the gravel of a rail bed dig like soil. A charge that goes off in water breaks no blocks. A crater is only dug where the blast is at the ground. A Tomahawk crater is a pit up to seven blocks across
  and two deep at this charge, a Kh-101 crater about eight across. A bomb that goes off under the ground digs by the law alone.
- **Paving on solid ground** cannot bend like a free wall. It is dug by the crater law for its material, without the doubling:
  the harder the material, the smaller the hole. Blocks that bent but held show cracks near you, stay cracked when you come back,
  and give way sooner to the next blast. With `world.debris_stay` on, ground clods remain on loose ground, and the weapon's own
  parts stay lying where they fell.
- **Debris** follows the crater and the charge. Most of what a blast throws (soil, clods, chips, fragment hits) is drawn
  and gone; what the world keeps is the crater's clods and the weapon's own parts. A Lancet or a Grad keeps no clods, a
  Shahed about one, a Tomahawk about two. The parts that survive a weapon's own blast fly out whole, as far as
  their share of its energy throws them: the Shahed-136's engine and propeller, the engines of the Shahed-238 and the Kh-101, the Lancet's wings and propeller. A hit on a
  craft throws the craft's own blocks. Debris falls under real gravity and air drag; a light wing flutters down, an engine
  flies far. Nothing becomes a campfire or a block of embers. A wreck lying in the world is saved with it; hit it by hand
  to clear it away (not inside a claim that protects against you; blasts never clear it). Near each new blast at most 128 wrecks are kept, the oldest go first.
  Small surface chips disperse; ground/charred fallout does not plant metre-sized blocks on intact cohesive paving.
  A shallow crater cannot open a metre-thick slab.
- **A slab over a void** (a bridge deck, a roof over a room, the ceiling of a cave) is breached when the charge
  touches it and the slab is thinner than the breaching radius of the US Army demolition manual (FM 5-250): everything
  between the charge and the void within that radius is blown out, and the blast carries on into the void. This works
  the same for every block, natural or built; what matters is the material and how thick it is down to the void. A
  Tomahawk breaches about 2.7 m of stone or masonry and 4.2 m of earth, a Kh-101 about 3.2 m and 5 m: a 1 m stone bridge deck gets a hole about five
  blocks across from a Tomahawk, 3 m of stone holds against it. A Shahed breaches about 1.75 m of stone, a Grad rocket less than a metre. The
  bomb, which explodes deep in the ground, breaches into a bunker or cave up to about 8 m of rock away. The manual's
  rule is meant to be sure of a breach, so a real charge may break somewhat more. What the hole leaves without support
  falls (next point).
- **Collapse.** Every block of a building carries what stands on it and passes the load on to the ground, by the strength of
  its material: concrete and metal hold the most, planks little, and glass bears nothing while anything else can. When a blast takes blocks out, their
  load goes to the neighbours. What can bear it stands, what cannot gives way, and the load moves on, so a house may stand
  for a moment, sag and come down storey by storey. There are no scripts for kinds of buildings: a wall over
  a door-wide hole stands, a part left on a foot too narrow leans and topples, and a flat blown out by a
  Shahed usually leaves the storeys above on the walls around it, while a missile in the same flat takes out enough of
  them for the part above to come down. Hits add up: a second one meets a house the first has weakened. Only what the
  blast touched can fall, and the state before the hit is the measure: a build that no real wall could hold (a wide roof without
  columns, a floating platform) stands until it is hit and then loses what the blast broke and what
  that held up. Natural ground that goes down into the land stays as it is, except over a hollow blown under it. A house of natural
  stone, or a rock on a foot, comes down when nothing holds it any more. Sand, gravel and concrete powder that hung in the air before the hit stay there;
  of them a blast brings down only what stood on the blocks it took out.
  What falls, falls as whole parts: they break when they strike, knock out what they land on, and raise dust
  where they strike. The heap that is left is rubble of the building's own blocks. About one in four of the blocks that went to bits leaves its
  item (ore always does), gathered in a few piles; in a very large collapse the share is smaller. What was in chests is all there. The same laws bring down the houses in a nuclear wave.
  A neighbouring house loses what the falling parts break in it, and what that held up. A fall of any size runs to its end: if you close the world
  in the middle of one, what was falling lies down at once, and after a crash the fall goes on from where it was last saved.
  With `world.debris_stay` off, falling rubble disappears on landing. Fallen chests, barrels, shulker boxes, modded storage such as Create
  vaults or depots, and other blocks with something of their own (signs, banners, heads, beds) drop as when broken, even when empty, and never land as rubble.
  Shulker boxes keep their name and contents. A chest, barrel or dispenser with unopened structure loot drops as
  its item with the loot still inside: placed and opened, it fills with the loot it held. The world setting `world.collapse` turns collapse off.
- **Fire** starts from fuel, burning debris and the heat of the blast itself, which can light wool or leaves close by. The Shaheds and the cruise missiles still carry fuel; three quarters of it
  burns as a fireball (≈16 m across for the Shahed-136, ≈18 m for the Shahed-238, ≈34 m for the Tomahawk, ≈39 m for the Kh-101) for one to three seconds. That flash ignites
  thin, dry fuel it reaches: leaves, dry grass, hay, books, and with the missile now and then cloth and wool. The flash
  comes from the fireball you see, which rises and drifts with the wind: tree crowns above the impact catch fire, grass on
  the ground catches more often downwind, and with the missile leaves catch a little past the ball's edge too. Planks, logs
  and other thick wood only char in a flash that short. In rain, fuel the rain falls on is wet and does not catch, whole
  tree crowns included, since rain runs down through the leaves; under a roof it stays dry and can. The flash leaves its fire only on what burns: sand, stone,
  earth, metal and rails never burn, and no flames from it are left standing on them. So a Shahed in a town leaves a
  few fires on dry plants near the impact, not a burning circle.
- **Fuel in the crater**: the last quarter of the fuel stays in the crater and burns there:
  about 5 blocks for the Shaheds, for about 2.5 minutes (Shahed-136) or nearly 5 (Shahed-238), about 9 blocks for the Tomahawk and 13 for the Kh-101, for about a quarter of
  an hour. The fuel falls to the first solid surface under the impact (the bottom of the crater, the floor under a
  broken roof). The initial spill favors lower surfaces and can splash onto an adjacent one-block step; it does not
  pass through walls. Fuel drains down over edges and does not burn on water. On bare earth
  or stone the flames stand on top of the block. The fuel keeps them alight for its whole life, rain
  included; a block placed on it or water poured over it puts that part out. If the block under the fuel burns or
  breaks away, the fuel drips down to the next surface, so fuel fire never hangs in the air. Planks, logs and anything
  else that burns catch fire from it. Near the end the flames go out from the edge inward, and
  when the fuel is gone they die, unless something flammable beside them is still burning.
- **A fire that a strike lit** starts small and grows: it climbs, passes to what stands beside it, and jumps to the next house
  only close by or downwind. A wooden house burns whole in minutes; leaves, wool and thin boards are gone, logs stay as a
  charred frame. Smoke gathers under the ceiling of a room and comes down: it chokes whoever has their eyes in it, so crouch
  below it and get out; an open door or a hole in the wall lets it out. Water puts the fire out with a puff of steam and a
  hiss, best while it is small. A wind charge blows out a small fire (the breeze's own reaches further); a wall on fire and
  poured fuel burn on. Fire that a strike did not light (lightning, lava, flint and steel) stays the game's own.
- The Grad and the Lancet carry no fuel. A part soaked in fuel burns in flight and on the ground until that fuel is gone (a
  Shahed's engine about a minute and a half) and starts a fire only where it lands on or beside something that burns. With "Blasts start fires" off, neither the flash nor the fuel leaves fire.
  There are no scripted secondary explosions.
- **People and mobs** are hurt by the wave itself: by its pressure on the lungs and by being thrown. Close to a Shahed the wave kills; at 30 m in the open it does nothing, but fragments still
  do (below). Someone behind a wall that holds is safe from the wave; in the room where the charge went off it reaches
  everyone. The front resolves blocks and bodies from the charge outwards: a wall or slab broken before
  the front reaches someone behind it no longer shields that person. An intact wall still does.
- **Fragments.** The steel casing of the warhead breaks into thousands of pieces. Their masses follow Mott's law for
  the casing's thickness and diameter, their starting speed Gurney's law for the charge and casing mass, and the air
  slows each one by its size. They fly out in a belt across the warhead's axis. The detonation running from the nose to
  the tail tilts the belt back (Taylor's angle), the warhead's own speed tilts it forward: the Shahed's and Lancet's
  belts lean about 9° back, the Grad's about 6° forward. A warhead diving at 60° sends half of the belt into the ground
  on one side and up into the air on the other. A fragment stops in the first body or solid block on its way. It hurts by its impact energy: from about 79 J
  (the US safety board's threshold for a hazardous fragment) it can wound badly, and a heavy, fast one can kill.
  Fragments go through glass and break it, chip stone bricks, deepslate bricks and tiles, polished blackstone bricks
  and nether bricks (the block becomes its cracked version; other blocks have no cracked look and stay as they are),
  and stop in earth, wood, leaves and water. A shield held towards the blast stops them. Nobody behind a wall is hit. The fragments do not glow: the steel comes out at roughly 500–700 K,
  below the 798 K at which metal starts to glow, so you see where fragments hit (sparks on stone and metal, puffs of
  dust from earth and wood, glass) rather than the fragments themselves.

  | | Shahed-136, -238 | Lancet-3 | Tomahawk | Kh-101 | Grad 9M22U |
  |---|---|---|---|---|---|
  | Fragments | ≈7200 | ≈6500 | ≈4900 | ≈6500 | ≈5100 |
  | Starting speed | ≈3.0 km/s | ≈3.0 km/s | ≈1.8 km/s | ≈2.2 km/s | ≈1.6 km/s |
  | Average fragment | ≈1.4 g | ≈0.1 g | ≈39 g | ≈31 g | ≈2.4 g |
  | Hazardous up to | ≈125 m | ≈55 m | ≈205 m | ≈225 m | ≈115 m |

  "Hazardous up to" is where one hazardous fragment falls on every 56 m² in the middle of the belt, the distance the
  US safety board uses. Single heavy fragments fly much farther. The casing's shape and the share of explosive are
  estimates for most of these warheads; real ones also have nose and base plates and sometimes ready-made fragments.
- **Aircraft** of Create Aeronautics lose the blocks that the same law breaks at their distance.

A building block represents an element made of its material: boarding or a masonry wall can occupy one block without being a solid metre of timber or brick. How deep the bomb goes and where a warhead's fuze fires are counted by the path inside the block's collision shape times `thickness` in `data/incoming/data_maps/block/penetration.json`; the table below lists these values. The hole a charge blows through a wall or a slab is counted by the block's material in the data map `zentix_effects:facts` ([for pack makers](packs.md#strength-against-a-blast-the-facts-data-map)): planks, brick, stone masonry and concrete as in the table, a log 0.25 m, terracotta 0.38 m, deepslate tiles 0.10 m, smooth stone and quartz 0.20 m as concrete. Datapacks can replace both. The values below are assumptions about what each block depicts (est.), independent of where it is placed: there is no roof or wall recognition. Slabs and stairs contribute only their actual shape, once. The depth of the hole is counted in metres of material too: a Shahed-136 opens a wall of 6 concrete blocks, a Tomahawk one of 10, and no hole is longer than 16 blocks. A Grad can breach a one-block brick wall or plank roof; four brick layers represent 1 m and stop its 0.77 m contact breach. A breach reaches no farther from the hit than its largest radius plus the block it struck, so a charge on a plank roof opens a hole rather than lifting the whole roof. Natural ground and rock count as solid.

| Blocks | Metres of material per full-block path (est.) | Interpretation and source |
|---|---:|---|
| Planks, wooden slabs and stairs | 0.04 | Boarding: approximately two 19 mm boards; a half slab gives 20 mm. [USDA Wood Handbook, ch. 17](<https://research.fs.usda.gov/treesearch/37440>). |
| Wooden doors and trapdoors | 0.20 | Their 3/16-block shape gives 37.5 mm, approximately a 38 mm timber section. [USDA, ch. 17](<https://research.fs.usda.gov/treesearch/37440>). |
| Wooden fences and fence gates | 0.16 | A quarter-block post gives 40 mm; a 1/8-block rail gives 20 mm. [USDA, ch. 17](<https://research.fs.usda.gov/treesearch/37440>). |
| Bricks, nether bricks (cracked and chiseled too), red nether bricks, mud bricks, and their slabs/stairs/walls | 0.25 | A house wall one brick thick; the same wall a blast wave breaks. |
| Stone bricks, cobblestone, mossy variants, end-stone bricks, deepslate bricks, polished blackstone bricks, and their cracked or slab/stair/wall variants | 0.30 | Dressed or rubble stone masonry; the same wall a blast wave breaks. |
| Deepslate tiles, and their cracked or slab/stair/wall variants | 0.40 | Stone masonry; chosen within the 350–450 mm range. [Nepal NBC 203, table 7.1(b)](<https://giwmscdnone.gov.np/media/pdf_upload/low-strength-masonry_mwykate.pdf>). |
| All concrete colours | 0.20 | Reinforced concrete wall or floor element, rounded from 8 inches. [HUD Residential Structural Design Guide, §4.3](<https://www.govinfo.gov/content/pkg/GOVPUB-HH14-PURL-gpo86806/pdf/GOVPUB-HH14-PURL-gpo86806.pdf>), typical walls 6/8/10 inches. |
| Natural soil, rock and ores; terracotta; logs | 1.00 | Solid material, counted in full. |
| Glass blocks and panes, other mods' included through the common `c:glass_blocks` and `c:glass_panes` tags | 0.008 | Double glazing of two 4 mm float panes (EN 572-2 nominal 4 mm); a pane's 2/16-block shape gives the same 8 mm. |
| Bookshelves, workstations, note blocks, composters, pumpkins, melons and mushroom blocks | 1.00 | Solid wooden goods fill their block; the bomb meets them as timber. |
| Other mods' wood without an entry (blocks mined with an axe, without a container or machine inside) | 0.04 if not a full block, 1 if full | A thin shape counts as planks, a full block as a bookshelf. |
| Smooth stone, polished stone, quartz and prismarine; other blocks without a thickness entry | 1.00 | No unambiguous thin element is assumed. Missing material entries count as brick-hard rock for the bomb. |

Known limits: the short wave of a small charge kills somewhat farther than by the injury tables (not physical), so that death
reaches about as far as in the game's own explosions. Fragments fly in straight lines (gravity bends a dangerous fragment's path by less than a metre), do not
ricochet and pass through Create Aeronautics aircraft. A chipped block turns cracked as a whole, while a real
fragment leaves a pit of a few centimetres (not physical).

## How they fly

Flight is the mod's own game model, not a copy of the real weapons: the same rules for every weapon, with each one's
own game numbers (not physical, chosen for blocks and for how a flight reads on screen). Blast effects use the charge
and material models, with the [scale exceptions and limits](not-physical.md).

By default speeds and flight heights are game values, lower than the real ones (not physical): a block is a metre,
but you see only a few hundred blocks, and at real speed a fast weapon crosses that in a second or two. The world
setting [`scale.flight_speed`](settings.md#world-settings) (or Speed “as in life”) brings them up to the real ones: 0 is
the game values, 1 is true to life, and in between every weapon goes the same share of the way, so their order stays.

| | Game (0) | Real (1) |
|---|---|---|
| Shahed-136 | 50 m/s, dive 70 m/s, 45 blocks up | 51 m/s, dive 105 m/s, 2 km up |
| Shahed-238 | 150 m/s, dive 170 m/s, 135 blocks up | 153 m/s, dive 235 m/s, 3 km up |
| Lancet | 32 m/s, dive 80 m/s, circles 45 blocks up | 31 m/s, dive 83 m/s, circles 700 m up |
| Tomahawk | 160 m/s, dive 200 m/s, 12 blocks over the terrain | 250 m/s, 40 m over the terrain |
| Kh-101 | 160 m/s, dive 200 m/s, 16 blocks over the terrain | 200 m/s, dive 269 m/s, 50 m over the terrain |
| Grad, leaving the tubes | 80 m/s from a battery 600 blocks away | 683 m/s from about 19 km |
| B-2 | 240 m/s, 170 blocks over the drop point | 250 m/s, 12 km up |
| SAM missile | 280 m/s | 1000 m/s |

Each weapon turns, climbs and dives within its own load limit: a Shahed-136 pulls up to 2 g in a turn, a Lancet 3 g and a
Shahed-238 4 g (estimates: no figures are published), the Tomahawk and the Kh-101 4.5 g in a turn and 10 g in the dive (game values, not
physical). The turn radius grows with the square of the speed, so a faster weapon turns wider: at game speed a
Shahed-136's tightest turn has a radius of about 130 blocks, a Shahed-238's about 570 and a cruise missile's about 580. A Lancet circles its target close enough
to dive on it steeply: a radius of about 54 blocks over a standing target (43 to 54 in a salvo, so the circles
stack), wider around a moving one and back within seconds once it stops. Flight times stay, so a faster weapon starts
further away. A Grad battery near you still fires from where it stands; only a battery placed without you stands
further away. At 1 the B-2 bomb falls for about 50 seconds after the drop, so it arrives that much later.

- **Turns** build up and ease off smoothly; nothing turns on the spot. A Shahed or a missile rolls into a turn at its
  roll rate and banks as steeply as the turn needs, a Shahed-136 up to about 63°, a Shahed-238 and a missile up to about 77° in its
  tightest level turn; on a straight path and in a straight dive the wings stay level. Over a crest it eases its nose
  down gently rather than pushing hard. The B-2 rolls slowly, as a large aircraft does, and
  turns away from its target at up to about 50° of bank; a hard turn on the way in may take it to about 83°. A Lancet's cross-shaped wings turn it without banking. Its nose holds steady over the terrain and follows the shape of the hills.
- **Climbs and dives** trade height for speed: a Shahed-136 climbing at 15° loses about 13 % of its speed, a dive speeds it up
  faster than the engine alone, and afterwards it settles back to its cruising speed.
- **A salvo flies as a wave**, not a string. Shaheds, missiles and Lancets leave the launcher one after another, and
  each takes its own lane beside the path: up to 32 blocks to either side for the Shahed-136 and the Lancet, 64 for the Shahed-238, 96 for the
  Tomahawk and the Kh-101 (not physical: about the gap between rounds, so the salvo reads as a wave). A round moves into its lane over
  the first 180 blocks of the route (Shahed-238 about 540, a cruise missile 660, Lancet 90) and comes back to its own aim point over the last 300
  (Shahed-238 at least 600, a cruise missile about 1400, Lancet 150), so accuracy does not change. A route on the map is shared by the whole salvo, each round
  in its lane. The rounds still arrive a second or two apart.
- **Grad rockets** fly by gravity and air drag: the way down is steeper than the way up. The fire control knows only the
  wind at the ground; higher up it blows harder, so a salvo lands a little downwind. Each rocket leaves its tube with a
  small spread in angle and speed, so the impacts scatter by about 1 % of the range. The Grad also fires at targets
  closer than its real minimum of about 5 km (not physical: the rockets leave the tubes slower than real ones).
- **The bomb** falls under gravity and drag; its fins steer it to the aim point. It leaves the B-2 with the bomber's own speed,
  so the B-2 releases it about 145 blocks before the target (at 12 km up, about 10 km), and it comes down almost
  vertically. The wind barely moves it; the B-2 turns away, climbs and flies on until it is out of everyone's sight and hearing. Towards real speeds the drag of the Grad rocket and the bomb also goes from
  the game value to the real one, with the rise near the speed of sound.

## Shahed

![Shahed-136 in flight](img/weapon-shahed.jpg)

A kamikaze drone: it takes off from a trailer next to you, flies with a loud engine buzz and dives at the end. Use it
on buildings and on moving targets. Its two-stroke engine has no muffler: on a quiet night it can be heard about 6 km away, by day about 3 km, long
before it arrives. A SAM can shoot it down, so
against air defense send a salvo or route it around. If a hill or building hides the target, the drone stays in cruise
for longer, climbing only to clear an obstacle on its way. It can still start its dive while the target is hidden. It does not aim ahead of a moving
target. A tall building right next to the target or a roof over it can still be in the way: it then hits the
building or the roof.

## Shahed-238

The jet version of the Shahed: black, with a turbojet instead of the propeller. It takes off from the same trailer, flies
three times as fast and carries the same 50 kg warhead. Its rising whistle is heard about 4 km away on a quiet night, but that is
only some 15 seconds before it arrives, and air defense has a third of the time to shoot. The price is a costlier
[recipe](munitions.md#recipes) and wide turns: about 570 blocks in radius against 130, so it flies higher, 135 blocks up, and needs a longer
straight run to the target. Like the Shahed-136 it follows a moving target while you keep it in its camera's frame.

## Lancet

![Lancet catapult](img/weapon-lancet-launcher.jpg)

A small drone launched from a catapult. Its electric motor is quiet: it is heard only a few hundred blocks away. It
circles over the target while you pick what to hit in its
[camera](camera.md#lancet), and does not miss. The blast is small: enough for a vehicle, a player or a single house. If a
hill on its way is too steep to climb over straight away, for example right behind the catapult, it first circles up
until it can clear it, then flies on.

## Tomahawk

![Tomahawk against the sky above the factory](img/weapon-missile.jpg)

A cruise missile: it flies low over the terrain and dives just before the target. A heavy strike on a target that does not move. Can carry
a nuclear warhead. It sees the terrain along its whole route, also where nobody is near and the world is not
loaded: it reads the saved height of each place, and for land nobody has explored yet it uses the world generator, which
knows the ground but not trees or buildings. Chunks still saved in the pre-1.18 format stay unknown to it until they load. A heightmap already
converted to the current format remains usable even if the chunk still needs terrain below zero. It flies over a hill on its way and dives behind it. It does not look for a
way around through valleys: the route is yours to set. If a hill, the rim of a pit or a building hides the target, the
missile climbs until the path opens or it needs to commit to the dive. Its pop-up starts about 1400 blocks before the
target, and it dives onto the target about 60° down. A steep obstacle right next to the target (for example, a
building 40 blocks taller than the target and 20 blocks away) can take the hit. A missile given a new target closer
than that dives less steeply, the closer the flatter. If a turn or a new target leaves the target too close to dive
on, the missile flies on, turns around and comes back. The same can happen when
your route points bring it to a target soon after launch: it first rises about 300 blocks and may arrive too high. A roof or wall can
take the hit when the aim point is inside a closed building. Use the bomb to reach a target beneath a roof.

## Kh-101

An air-launched cruise missile. It needs no launcher: an aircraft you do not see releases it beyond the edge of the map, 150 blocks above its cruising
height (not physical); it unfolds its wings, lowers its engine from the body and comes down to 16 blocks over the terrain. From there it flies like
the [Tomahawk](#tomahawk), with the same speed, turns and dive, and carries more: about 250 kg of TNT against 150. It is for a target that does not
move. A launch point set on the map only decides which side it comes from. It has no nuclear warhead.

From 1200 to 150 blocks before the target it drops pairs of burning flares. The first interceptor that comes near there goes for
a flare, the second does not: a game rule without dice (not physical). So near the target a [SAM](defense.md#surface-to-air-missile-system-sam) needs two
interceptors and the time to launch both; farther out on the route one is enough.

## Grad

![Grad launcher](img/weapon-grad.jpg)

A trailer with 40 tubes fires a ripple of unguided rockets. It covers an area, a SAM cannot shoot it down, and the
siren at the target sounds only 8 seconds before impact. Each rocket leaves its tube with the hiss and crackle of a
real BM-21 Grad launch, half a second after the one before.

## Bomb (B-2)

The B-2 accepts up to five map/command route points over a path of up to 30 km. It finishes them before a straight bomb run; a final point close to the target may require another approach. The selected launch site sets its approach side.


![B-2 in flight](img/weapon-b2.jpg)

A B-2 arrives from far away and drops a GBU-57 bunker buster. Use it on bunkers and underground bases. SAM radar
detects the B-2 very late. Can carry a nuclear warhead. The falling bomb is heard as tearing, rushing air; a smooth
bomb body does not whistle.

**How deep it goes.** The bomb hits the ground with the speed and angle its fall gives it and keeps going in a straight
line. How far depends on that speed, on the bomb (13.6 t, 0.8 m across, a pointed nose) and on what it goes through:
Young's penetration equations (Sandia, 1997), layer by layer. With game flight speeds the B-2 flies 170 blocks up
instead of about 12 km (not physical, so you can see it). The bomb leaves it at the bomber's 240 m/s and falls with
gravity and drag, so it hits at about 235 m/s instead of about 510 m/s. With `scale.flight_speed` 1 the B-2 flies at
12 km and the bomb hits at about 510 m/s. So it goes through:

| | Game flight speeds (≈235 m/s) | Real drop, `flight_speed` 1 (≈510 m/s) |
|---|---|---|
| Natural stone | ≈4 blocks | ≈8–9 blocks |
| Concrete (0.20 m per block) | ≈20 blocks | ≈40–45 blocks |
| Deepslate | ≈3 blocks | ≈7 m |
| Gravel | ≈23 blocks | ≈40–65 m |
| Dirt and grass | ≈55 blocks | ≈100–200 m |

Dirt right under a concrete slab is twice as hard for the first 5 blocks. Water slows the bomb only a little. Bedrock
and reinforced deepslate stop it. For rock the equations are good only to within a factor of two. Which block is what
material is in the data map `incoming:penetration` (`data/incoming/data_maps/block/penetration.json`): a data pack or
mod can add its own blocks; a block without an entry counts as a full metre of brick-hard rock, wood as boards or solid timber. A thin block (carpet, slab, stairs) counts only
its shape path multiplied by the represented thickness above.

**The fuze.** If the bomb breaks into a cave or a bunker room after at least 4 metres of represented solid material, it goes off once
it is all the way inside. Leaves, wool and powder snow barely slow it down and do not count. Otherwise it goes off where
it stops.

**The underground blast.** 2.4 t of TNT. What it does depends on how deep it is for its size, the depth divided by the
cube root of the charge (all radii here are estimates with a wide range, U.S. Army TM 5-855-1):

- Deeper than about 13 blocks the blast stays underground. It leaves a cavity about 3 blocks in radius, crushes rock to
  cobblestone or gravel out to about 10 blocks (blocks with contents, such as chests, and wood stay), and brings down parts of the roofs of tunnels and caves out to about 27 blocks.
  Gas and dust shoot out of the hole the bomb made, and the ground shakes. If the charge is less than about 19 blocks
  deep in stone, or 27 in soil, the ground over the cavity caves in all the way up a second later and leaves a pit on the surface.
- Shallower than about 13 blocks it blows a crater open: near the surface as wide as the law gives for a surface blast, without the doubling, widest
  (about one and a half times that) at around half that depth, and shrinking to nothing towards 13 blocks. The closer to the surface, the more of the charge goes into
  the air: blast wave, broken windows and the cloud above are those of a surface blast of that part of the charge.
- Anything in a void next to the charge, a bunker room or a cave, takes the blast wave and the gas pressure like a
  room hit by any warhead; a player in that void hears and feels the whole charge go off, while outside it one hears
  only what reaches the surface: a breakout or a dull thud. Anyone in the crushed zone dies.

## Nuclear (ICBM)

![ICBM during boost](img/weapon-icbm.jpg)

An intercontinental ballistic missile lifts off behind you, and 90 seconds later its warhead detonates at the target.
It climbs like a real ICBM: slowly off the pad, faster as its fuel burns. Its first stage burns for about a minute, climbing all that time.
Everything about it is in [Nuclear strike](nuke.md).

## What a blast looks like

The smoke, dust and haze of every strike are one body of matter in air that moves. A strike gives the air what it really gives:
the heat of the charge and of the burning fuel, soot, the fine dust and the thrown soil of the crater, the push of the blast.
Your graphics card then works out how that air moves, ten or twenty times a second, and the smoke goes where the air carries it. Nobody draws
a cloud's cap, its column or the haze under it: they come out of the motion, so no two strikes look the same, and every player sees
nearly the same cloud.

A blast's clouds and smoke run in real time, at the pace of the game's ticks. A paused game, `/tick freeze` and a
paused Flashback replay hold its clouds, crater smoke, ground shake and the shimmer of hot air where they are;
`/tick step` moves them on, a slower `/tick rate` slows them with the world, and an exported Flashback video plays
them at the replay's pace.

Clouds and crater fires belong to the world, not to whoever watched the hit: a player who joins later, comes back from
another dimension or respawns sees those still up at their age, carried as far as the wind has taken them, and a
Flashback replay shows them after a jump forward or back. So does the ash of a nuclear burst: a video that begins minutes after it opens with ash already in the air. Leaving the world or restarting the server clears the clouds still in the air; the
crater fires burn on.

The fireball's size, rise, colour and light come from the charge and the fuel left in the tanks; it is drawn from simulations of real
gas, baked in Blender, the same way up close and far away. A film curve keeps its bright folds and dark soot visible as it billows
and cools. This changes how its light is shown, not its physical size, lifetime or heat. When the fuel has
burnt, the fireball does not switch off: it cools as it mixes with air, from yellow through orange and dark red into
smoke. You see it as fire while its glow outshines the light on its smoke, so by day it turns into smoke sooner than at
night: the bomb's ball is smoke by day 3 s after the blast and still glows at night.

The hot smoke rises and draws the air beneath it in and up, with the dust lying there: that is the column under the cloud. The cloud
takes in air as it climbs, so it widens, cools and thins, and stops where it is no warmer than the air around it. Wind grows
over the first hundred metres above the ground and is steady above that, so the cloud leans and stretches downwind. The sun lights the smoke from its side and shines through its thin edges, a thick cloud
shades itself, and a fireball or a burning crater lights the smoke around it.

The light falling on the ground has an energy budget: 0.24% of the charge energy in visible light, and 30% of the
burning fuel's energy across the whole spectrum, including the cooling glow. Both are estimates: the first extends
[a small explosive test](https://doi.org/10.1134/S0010508214010122) to larger charges; the second uses a
[TNO fireball estimate](https://publications.tno.nl/publication/34634119/QIKv78/TNO-2005-yellow.pdf), not a measurement of
a crashed fuel tank. The explosive flash rises and fades within that same budget. Its time shape is one triangular
approximation of the measured visible pulse, scaled with the cube root of charge mass; the unresolved millisecond
peak is included in the broad pulse so it cannot vanish between frames.
The source emits the same light by day and night. Direct illumination fades with distance squared,
air absorption and the angle of the surface; the same flash is much easier to see against dark ground. Night adaptation,
glare and bloom are presentation. Scattered light from an ordinary flash onto the world and shadows from distant terrain
are not yet simulated.

Near the ground the wind also depends on what stands around. Between houses and under trees it is several times weaker
than over an open field; on a hilltop it is stronger, and in a hollow weaker. So the dust, the haze and the smoke of a
fire linger in a street for a minute or two, and blow off a hill sooner. The game reads this from the blocks around the
hit, from the height and spacing of houses and trees, by rules fitted to wind measurements in towns (Macdonald 1998) and
over hills (Taylor and Lee 1984); the numbers are estimates. A projectile in flight still feels only the wind of the world.

- **Shahed-136 and -238**: a short flash, then a ball of burning fuel about 16 blocks across (18 for the Shahed-238) that burns for about 1.3 seconds and
  glows for about another second as it cools. About a quarter of the fuel stays in the crater, soaked into the soil, and
  burns for about 2.5 minutes (nearly 5 for the Shahed-238) on about five blocks of the crater floor; at night it lights the ground
  around with an orange glow. Far away, where the fire blocks fade out, the fire is a glowing spot of the same colour
  and brightness, with a glare at night. Its black smoke rises from the fire the whole time and leans downwind. The smoke of the ball, with the dust
  torn up under it, rises well over a hundred blocks as a grey-brown cloud on a column of dust from the ground.
- **Tomahawk**: a bigger flash and a fuel ball about 34 blocks across that burns for about 2.7 seconds; the fuel left
  in the crater burns for about a quarter of an hour on about nine blocks. Its own charge gives little soot, so the smoke is mostly from the burning fuel,
  with a lot of dust. The cloud is grey-brown, as in footage of such strikes: the soot that stays in it is a
  tenth of what a pool of the same fuel would give (an estimate, listed among the deviations).
- **Kh-101**: the same as the Tomahawk but larger, with a fuel ball about 39 blocks across that burns for about 3 seconds, and a crater fire on about 13 blocks.
- **Grad**: a flash and a small grey-brown puff, no fuel ball: mostly dust, a little darker from the charge's smoke (an
  open blast burns nearly all its carbon; measured detonations leave about 1.5 % of it as soot). A salvo leaves a
  field of puffs that merge and drift downwind over the dust from all the hits.
- **Lancet**: a small flash and a cloud a few tens of blocks high.

The blast wind tears dust off the ground it runs over, the same way as the wave of a nuclear strike does. Bare dirt, sand, gravel and
snow give it up easily: a low ring of light dust races out with the wave, then thickens to several blocks and drifts off with the wind.
Grass holds most of the soil: only where the wave tears the turf does a small part of the soil between the tufts go up, so a meadow is
left with a light beige haze you can see through. From paving, roofs, stone, brick and planks the wave takes only the thin dust that has
settled there, so in a town a low, light edge of dust runs along the street and over the roofs. Water gives none. A leafy canopy is permeable: the ground
beneath it supplies the dust. The wave lifts dust only under open sky, so none rises inside a closed house.

Of the dust the crater gives, a small part rises with the hot gas and the thrown soil, and most runs out of the crater along the ground
as a low surge, as measured at explosive tests. Dusty air is heavier than clean air, so this dust spreads along the ground, runs
downhill and spills over edges, and its coarse grains settle first.

Blocks stop the smoke as they stop the air. In a street the dust runs along the street; under a roof the smoke spreads below the
ceiling and leaves through doors, windows and the hole the blast made; a cloud outside a house comes in only through what is open. When walls break,
the way through opens. Dust raised without a blast's heat, where a building comes down or a bunker bomb drives into the ground, stays low
and drifts.

What the blast looks like depends on what it hits, not on whether it is a roof, a road or a field: the server goes
from the face the warhead struck straight into the block, square to that face, with the same breach rule it uses for
damage, and tells every player what it found. So a roof the charge breaks through looks like one at any distance, and
a slab the charge cannot break looks like a hit on solid ground.

- **Soil, sand, gravel, snow or clay:** the crater throws dark streams of earth up and out at about 45°. Most of
  it is slow and is back on the ground within seconds, trailing dust. Sand gives light streams, soil dark ones.
- **Stone, concrete, brick or planks on solid ground:** no cone of earth. The crater in rock is smaller, and what the
  charge crushes rises as dust of its own colour: light grey from stone and concrete, darker from deepslate, the colour
  of mortar from masonry, ochre sawdust from planks. Chips fly on short arcs; fragments strike sparks on stone.
- **A slab over empty space** (a roof, a bridge deck, a floor) that the charge breaks through: pieces fly off the face
  that was hit, and the back of the slab is punched straight out of its far side into the space behind, at any angle
  of the hit (down under a roof, sideways through a wall): the blast pushes the plate square to its face. Dust of the
  slab's material comes out of the hole. Rear-piece speeds use an estimate from the upper bound of the Gurney formula. The back's dust goes into
  the room behind, and the hot gas follows it.
- **Water:** the column of spray below.
- **In the air** (an interceptor, a hit high above the ground): a ball of hot gas centred where it burst, with no
  crater, no earth and no column of dust under it.

The masses of crushed material, the size of the grains, the share thrown as clods and the split of slab pieces up and down are estimates; the
sources give no measurements for these targets and charges.

A blast on water throws up a white column of spray instead of dust. A surface hit gives about 78 blocks for the Shahed,
113 for the Tomahawk and 39 for Grad, estimated from Swisdak's conventional-charge plume table with its safety margin
reduced. Charge depth changes the height and width. The column is a crown of jets of different heights. The Shahed's column reaches
its top in under four seconds and is back in the water by about seven and a half; its fall drives a low ring of fine spray out along
the water, which drifts downwind and settles. A wave ring spreads across the water at a
speed that depends on water depth. Clumps of water fly as drops of water, never as mud or stones from the bottom. Fuel that lands on water spreads too
thin to keep burning, so no fire is left after the ball. A Shahed or a Tomahawk burns its fuel in a fireball above the spray, and
its smoke rises as over land.

The fireball lights the ground and walls around it, like the fireball of a nuclear strike: at night an orange glow
spreads over the blocks around the crater and fades as the ball cools. The fuel burning in the crater lights its
surroundings the same way, from where it burns, until it runs out. Blocks cast shadows from this
light: a house or a hill between the fire and the ground leaves it dark, even when the house is outside your view.
Shadows are worked out for about 90 blocks around you and 40 up and down; further away the light has
none. Hot gas over the fire, over the fireball and in a rocket's exhaust bends light, so whatever is behind it
shimmers. The shimmer is shown as large as your eye would see it: about a pixel over a fire or a fireball on a normal
screen, so it shows on edges behind them, and less in a rocket's exhaust, whose fast gas blurs; through binoculars it
is the true angle.

Fire, the fireball, flashes and rocket flames glow on the screen: a soft halo of light scattered by the air around the
flame, which follows its shape and fades with distance from it. It is the same whether you use a shader pack or not. It
shows best at night against the dark; by day it is faint. Smoke in front of the fire, a blast cloud included, dims both the fire and its halo, and fire hidden behind a wall or a hill gives none. This changes how the light is shown, not how bright the
fire is or how much it lights around it. A lower effects quality makes the glow cheaper; OFF turns it off (Quality in the settings). The Glow setting sets it apart from the effects quality.

The shock front itself is seen the way it is on film. The compressed air behind it bends light, so a thin ring of
shimmer runs out from the fireball over the sky and the ground: a few pixels for a fraction of a second, fading as the
pressure drops. On grass and under trees the front tears off grass, turf and leaves as it arrives and flicks them up,
so a ring of flying bits races out at the speed of the front and settles right behind it: the air behind the front
moves only a few tenths of a block, so nothing is carried far. A Shahed tears them within about 50 blocks, a Tomahawk
within about 85, a Lancet within about 20. Bare soil, sand and snow give dust there. The soil the torn turf lets go rises with the ring: its coarse grit
settles within seconds, its fine dust stays as the low haze described above.
Refraction, clump size, lift and contrast are emphasised for presentation; the ring keeps the pressure front’s radius
and timing. The shimmer shifts the image by no more than three pixels.

When the front reaches you, you feel it. It throws your head back for a moment and the picture shakes briefly.
Everything light within about 16 blocks of you, grass, leaves, grit and fine dust, jumps and is blown away from the
blast in one puff. The air moves only that one short push, so the bits hang, settle and drift off with the ordinary
wind. A wave strong enough to stun you blurs the picture, drains its colour and darkens its edges for one to three
seconds. A weaker wave leaves the screen alone. When and how strongly this happens follows the wave at your head: its
pressure and impulse, the hearing loss it causes and how hard it moves your head. The blur, grey and dark edges are
presentation. You can weaken or turn it off in the settings (Concussion on screen), and the vanilla Distortion Effects
option scales it and the camera shake too.

The bunker bomb also sends a wave through the ground. It reaches you at the speed of the ground under the bomb: through
rock and wet clay before the bang in the air; through loam and loose sand it is slower than the air wave and fades
sooner, and a few hundred blocks away you no longer feel it. The ground jolts you up and down, harder the faster it
moves, and you hear it rumble.

In sufficiently humid air a white condensation shell appears briefly behind the pressure front, after the air expands
and cools below its dew point. It evaporates as pressure recovers. Rain makes it much easier to see; dry air may give
no shell. Its negative-phase history and outer extent are estimates. By day the cloud rises higher than at
night, when cold air near the ground holds it down. It thins out where it drifts and is never cut off at once. Sparks, clods of earth, the dust and sparks of fragment hits and, where fuel was left in the tank, burning
pieces are particles. The sparks grow with the charge: a 3 kg Lancet throws a handful, a 150 kg Tomahawk a shower;
burning drops fly only where there was fuel. Flames are animated fire, rendered from a fire simulation. A burning piece in flight leaves a thin trail of grey-black wood smoke that rises with
its own heat and drifts away, and its flame lights the smoke around it; a flying clod of loose earth leaves a thin trail of dust. The bunker bomb's blast follows the same rules: a
breach gives the air the part of the charge that broke out, a deeper blast a jet of gas and dust from the mouth of
the hole; the dust of the impact and of a caved-in pit stays low and drifts. Inside a thick cloud,
nearby blocks stay visible and farther ones fade by the cloud's density.

Fuel left in a crater keeps burning, and so does the oil of a substation the strike knocked out. Black smoke rises over them for as
long as they burn, leans downwind and stretches out with it; a bigger fire sends it higher, and the smoke of fires side by side joins.
On a calm night it stays low and drifts flat. At night the flames light the smoke from below. When the fire goes out, the last of the
smoke drifts away. Blocks the blast sets on fire burn with the same flames and smoke
([how such a fire spreads](#what-a-blast-does)). Fire of any other origin looks as it does in your game without Incoming.

In a big raid each blast is heard as its share of the din: the nearest one sounds about as loud as it would alone, a
nearer hit stands out over farther ones, and the far ones lie under it while it can still be heard, then come back up
within a second or two. When more blasts sound at
once than the game has sound channels for, the quietest stop being separate sounds and merge into a low rumble around
you, just as loud.

Past your render distance the mod draws projectiles, blasts and smoke itself, as far as the server's visibility range
(8 km by default), launches included: the booster flame, the launch cloud and the smoke trail of a launch kilometres away. With **Distant Horizons** or **Voxy** the distant terrain hides them the way a real hill would: a
blast behind a far ridge is hidden by the ridge, one in front of it is seen whole. This works with and without a shader
pack. Without either mod there is no distant terrain to hide behind.

## Flames and smoke trails

Every engine flame and smoke trail is worked out from the motor's data, the same way for every weapon, and looks the
same up close and far away.

- **Rocket motors** (the boosters of both Shaheds and the Tomahawk, the Grad rocket, the ICBM stage) have a short hot
  core at the nozzle and a brighter orange flame behind it, where the exhaust burns in the air. Its length and colour
  come from the motor, and so does its brightness: a booster's flame is many times brighter than the daylight sky, so by
  day as well as at night it is white at the nozzle and turns yellow, then orange where it cools. Shock diamonds form in
  the core, but the burning flame around it is 10 to 1000 times brighter, so they are not seen. At night the cooling tail
  glows further back, and the flame lights the smoke around it. The flame also lights the ground, the launcher and walls
  nearby along its whole length above the ground, from the nozzle to the end of the glowing tail, and blocks cast shadows
  from it. A booster does not switch off: in its last moments the remaining propellant burns out and the pressure in the
  motor falls, so the flame shortens and dims and the roar fades over about half a second on the Tomahawk (about a
  tenth of a second on the Shahed's small booster) before the empty booster drops away with the pop of its separation
  charge. The nozzle stays hot after
  that: seen from behind, the Tomahawk's spent booster glows yellow-white in the nozzle as it separates, then
  reddens as it cools. The Shahed's booster burns for only 2.5 seconds and its nozzle is small, so it fades within a few
  seconds. For its first 3.5 seconds of falling a spent booster trails thin grey smoke from its smouldering nozzle. By day the glow is visible only in the first seconds; at night it stays visible longer. Empty boosters are
  cleaned up after 5 seconds on the ground or 20 seconds after separation, whichever comes first. Before cleanup,
  both the body and its glow fade together over 2 seconds, becoming invisible one second before removal. This cleanup
  is **not physical**; the physical cooling model continues beneath the fade, but its longer cooling times are not shown.
- **Ignition**: when a rocket motor lights, a short burst of fire, about as wide as half its burning flame is long, flares
  at the nozzle for a split second; the Grad's bursts out of the back of the tube, and again, smaller, at the front as
  the rocket leaves it. After that only the motor's own flame burns, the SAM's included.
- **Engines without a flame**: the Shahed-136's piston engine, the jet engines of the Shahed-238, the Tomahawk and the Kh-101 and the Lancet's electric
  motor show no flame and leave no visible smoke. So the Shaheds and the Tomahawk leave a trail only from their
  booster (the Kh-101, which has none, leaves no trail), a short one for its 2–3 seconds of burning; in cruise they leave none, and the air at the heights they really
  fly is too warm for a contrail.
- **Smoke trails**: boosters with aluminium in their fuel and the ICBM leave thick white smoke, and the Grad leaves a
  greyer trail. A slower rocket leaves a denser trail. The hot trail rises a little. By day it spreads and fades sooner;
  on a calm night it stays narrow and hangs much longer. Turbulence bends its axis while the smoke itself spreads more
  slowly: a SAM trail remains visible for tens of seconds by day and minutes on a calm night, drifting with the wind
  at its height. The SAM's trail continues beyond entity tracking distance, including its sustainer section.
  A trail is a body of smoke, round from every side and with you inside it, densest along its middle and fading outward. It leaves the
  flame smooth and grows billows as it ages. Near you a thick one is the same moving smoke as a strike's cloud, and one passes
  into the other without a seam. The sun, the sky and the flame light it, near and kilometres away alike. When many strikes smoke at
  once, trails lose detail first. While it is dense it is unbroken; as it
  thins out toward invisibility it breaks up into clumps with clear sky between them. Thin smoke scatters back nearly
  all the light it stops, so a fresh thin trail of white smoke is almost white against the sky; only a thick column of
  the same smoke turns grey, bright on its sunlit side and darker in its own shade. A booster's trail rises unbroken out of
  its launch cloud. At sunset it turns gold, at night it is pale under the open sky.
  The smoke starts where the visible flame ends: closer to the nozzle the exhaust is still the flame itself.
  A Grad trail covers the real burn path at any `scale.flight_speed`: a real 9M22U speeds up to about 690 m/s over its
  2 s burn and leaves about 680 m of smoke, with the smoke of all its fuel spread over that length. At game speed the
  rocket's flame goes out after 2 s, about 160 blocks from the tubes, and the smoke keeps coming without a flame until
  the rocket has flown the whole 680 blocks (not physical: at game speed the motor would burn out sooner). With
  `scale.flight_speed` 1 the rocket leaves the tubes at full speed (not physical), and the trail ends at 680 blocks while
  the flame still burns.
- **Launch cloud**: while a rocket's exhaust still hits the ground, its smoke stays at the launcher, together with the
  dust it blows up, and rises and drifts as one warm cloud. A Shahed leaves a short white puff at the rail, a
  Tomahawk's booster a bigger one, and a full Grad salvo buries the launcher in smoke and
  dust that hang and drift downwind. Stone and concrete raise no dust. The ICBM leaves a large cloud at the pad. The
  jet blows the dust along the ground the way it points: from a slanted rail or tube (the Shahed, the Grad, the
  Tomahawk) it streams out behind the launcher, from a jet straight down it spreads all around.
- **From behind**: looking along a trail or straight at a nozzle you see the round end of the smoke and the flame, not a
  flat strip.
- **Your eyes adjust to fire**: next to a launch at night or a fireball, your eyes adjust to the fire's light. The flame
  is bright but does not wash the whole screen out; a flame far away does not change how your eyes see the night.
- **Wind**: smoke drifts with the world's wind, the same wind that carries nuclear fallout. Every 20 minutes of play
  (24 000 game ticks, one vanilla day) has its own wind, and it turns slowly from one to the next
  ([not physical](not-physical.md) under longer days). Near the ground it is weaker, most of all at night.
- **Contrails**: the B-2 leaves a contrail only where the air is cold enough for one to form. At the height it flies
  now the air is too warm, so it leaves none. The falling bomb leaves no trail. A white vapour collar forms around a body
  only near the speed of sound in humid air; the bomb and the Tomahawk's dive are slower in the game, so they have
  none (at real speeds a fast dive in humid air can show one).

## No room for the launcher

The launcher sets up next to you. If there is no room around you, the designator says "No room for a launcher…" and
the projectile comes in from far away instead. To watch the launch, move to open ground.
