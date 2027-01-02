# The air of a world: masses, fronts, wind by height

A design for the update after 4.0.0, with a working prototype in `mod/air`: plain Java, in nobody's jar, compiled and tested with the rest. The game does not read it yet.
Today's air (`ua.zentix.base.api`: `Air`, `Wind`, `Stability`, `LocalWind`, `SiteAir`, `StandardAtmosphere`) stays as it is until the plan at the end is taken.

## What there is now, and what is missing

`Wind.at(tick)`: one wind for the whole world, 5–15 m/s at 1 km, a new one every 24 000 game ticks, blended smoothly. `Air` adds the Pasquill class from sun, rain and wind,
and a humidity of two values. `Wind.at(x, height, z, tick)` also turns by height and place; only the fallout trace reads it. `LocalWind` corrects for houses and hills near by. All of
it follows from the clock, the game's rain and the height maps both sides have, so server and client agree without a packet.

Missing: every world has the same winds on the same tick (the seed is not read); there is no temperature; weather does not come from anywhere; the wind has no reason to turn; another mod
cannot say that it knows the wind better.

## The law

An air mass is a body of air of one kind: so warm, so dry, so heavy, some 16 km across. Everything else follows from the masses.

1. **Place.** Each mass is one cell of a lattice of 16 km that drifts with the steering wind, its centre scattered and slowly wandering. The drift is a closed formula (a steady part and two
   slow swings), so where the masses are at any moment is one step of arithmetic: nothing is stored or simulated, and tomorrow can be asked today.
2. **Kind.** From the seed and the cell: warmth −8…+8 K, dew point 2…14 K below the temperature, pressure at the centre (cold air is heavier).
3. **Fronts.** The masses share space by a soft choice of the nearest. Where two are equally near lies a front, about 1 km wide. How strong it is, is the spread of temperatures among the shares;
   whether it is warm or cold is whether it brings warmth or cold. Nobody marks a front, and three masses meeting need no case of their own.
4. **Height.** The higher, the nearer warm air counts. So cold air lies under warm as a wedge, a front leans over the cold side, and a cold mass is smaller aloft.
5. **Wind.** Pressure at a height follows from the centres and the warmth below (hydrostatics); the masses add to the steering wind one along their isobars, with the low on its left. So the wind turns when a front passes and
   turns with height, by the same law, and is strongest some 7 km up. Near the ground it slackens by the present profile (`Stability.alpha`) and turns to the left. The even slope of pressure that drives the steering wind itself is not in the
   pressure we report: whoever compares the two sees the difference.
6. **Cloud and rain.** Air that climbs, over a front or up a slope the wind blows against, makes cloud if it is damp, then rain. So rain lies ahead of a warm front, behind a cold one and on the windward side of hills.
7. **Day and night.** The ground warms and cools the air, less under cloud and over the sea. The dew point keeps, so afternoons are dry and clear nights damp. A coast draws the sea's air in by day and
   lets the land's out at night.

![Three days](air/three-days.png)
![One moment at four heights](air/heights.png)
![A front from the side](air/section.png)
![Three days at one place](air/place.png)

Drawn by `cd mod && ./gradlew :air:map [-Pseed=7]` over a made-up land: hills in the west, sea in the east.

**Sizes.** Real masses are 1000 km across and pass in days. The game's day is 72 times shorter, and the wind keeps its real speed, so masses are 72 times smaller: 16 km, a front 1.1 km wide, a front of over 2 K over a
player every second day, a sharp one of over 5 K every third. The turning of the planet, which bends the wind along the isobars, is 72 times faster by the same reasoning; with it the ordinary pressure differences of 5–13 hPa give ordinary winds. One number,
`AirMasses.HASTE`. Not physical, and to be listed as such.

**Measured** (8 seeds, 8000 points and moments, `ordinaryWeather`): wind at 1 km 9 m/s on average, at most 27, under 3 m/s 7 % of the time, over 15 m/s 10 %; rain 14 % of the time (the game's own timers give about 16 %); a
front of over 5 K 7 %. Aloft (`windAloftHasABound`): 14 m/s on average and at most 55 at 7.5 km, 9 and 30 at 14 km, 8 and 24 at 25 km.
The drawing tool measures about 3 microseconds a point on a cloud processor, twice that for points that alternate between far places: cheap for a cloud, a craft or a map; whoever moves thousands of particles asks once per cloud, as now.

**Left out,** because no screen would show it yet: cyclones that are born and die, bent fronts (ours are nearly straight between two masses), a difference of steepness between warm and cold fronts, air that
changes its kind over sea or desert, valley winds, gusts. Each can be added where its law stands, without a change of the interface.

## Clocks

- **The masses go by game time,** as `Wind` does and for its reason (`docs/design/time.md`: the air in real time): a slept night or `/time add` must not swing the smoke of a fire in one tick.
- **Heat goes by the sun:** after a slept night it is morning in the same mass.
- With a day of 24 real hours the masses still pass every 20–40 minutes of play, as the wind does today. Slower masses for such worlds would be a setting of the world; not proposed.

## The same on both sides

- **The seed.** A client never learns the world's seed, but every login carries its SHA-256 for biome blending (`ServerPlayer.createCommonSpawnInfo`, `BiomeManager.obfuscateSeed`), and both sides hold it in
  `BiomeManager.biomeZoomSeed`. The masses take that number: no packet, and it tells nobody the seed. The field is private: one access transformer line.
- **Masses, fronts, pressure, free wind:** the seed and the clock alone. Equal everywhere, for unloaded places, for replays and for a moment ahead.
- **The land under them** (biome temperature, relief, sea) a client does not know beyond its chunks. The server can ask its generator without loading a chunk: `BiomeSource.getNoiseBiome` for the climate and the sea by biome tags,
  `ChunkGenerator.getBaseHeight` for relief. That costs far too much for every question (to be measured), so it fills a map of 512-block squares in the background, three bytes each; a client gets the squares around it once, as it goes: 40 x 40 km are
  18 KB. Until a square is there, the land is a plain. The interface is ready for it (`Land`); this map is the only packet of the design.
- **What must agree to the metre** (flight, the fallout trace, a forecast) reads the masses without the land, or is told by the server as now.

## Rain and thunder of the game

The game rains everywhere at once, by its own timers, which nobody can foretell. Two ways, in this order:

1. **The air follows the game** (the prototype, and the default for good): where the game says rain, the air is damp and the sky covered; the masses' own cloud and rain are only reported (`AirAt.cloud`, `AirAt.rain`), they wet and shade nothing. A front may pass dry, and it may rain in the middle of a mass.
2. **The game follows the air,** only as a mod or a setting a player chose for it: the server starts and stops the rain by the masses over its players (`ServerLevel.setWeatherParameters`). It is one rain for the world, so with players
   far apart it is wrong for some. Rain by place changes the game's drawing, crops and fire: a weather mod of its own, not a library.

Thunder: later, as the third state of the same climb (warm, damp air by a sharp cold front). Until then the game's.

## The interface

| Type | What |
|---|---|
| `WorldAir(seed, land, sources)` | the air of one world; no state, any thread |
| `WorldAir.at(moment).at(x, altitude, z)` → `AirAt` | temperature, humidity, pressure, wind, stability, cloud, rain, front and its warming; one `at(moment)` for many points |
| `Moment(seconds, day, rain)` | game time, time of the sun, the game's rain |
| `Land` | climate, relief and sea under a point |
| `AirSource` → `Offer(wind, temperature, humidity, trust)` | another's air. It answers for the places it knows; `trust` falls to 0 at its edge, so nothing jumps; what it leaves out stays ours; the first in the list is heard first |

In the game the base would keep one `WorldAir` per level (an attachment, never a static), and a mod registers its source by a loader event when the level opens.

Readers, and what each would take:

| Reader | Now | From the masses |
|---|---|---|
| Smoke, fire, dust (`OurSurroundings`, `PlainScene`, `Field`, `Flames`, `Ember`) | `Wind.at(…).low()`, 45 % at every height | wind at its place and height |
| Strike clouds and trails (`StrikeClouds`, `ClientAir`, `SiteAir`) | `Air` of the world | the same record, at the place |
| Fallout (`Detonation.falloutNow`) | `Wind.at(x, height, z, tick)` with a drawn turn | the same question, the turn from the law |
| Flight (`StrikeProjectile`, `Ballistics`) | `Air` of the moment, wind and density at its height | the wind of the place, which turns with height; density by temperature |
| Sound (`SoundWeather`, `Propagation`) | class, humidity, 20 °C | temperature too, so the speed of sound; wind along the path carries sound |
| Sails and propellers of other mods | nothing | `at` by the open interface |
| A map | nothing | fronts, wind and rain now and hours ahead |

## Other mods for 1.21.1 (NeoForge)

Read in December 2026 from the public names in the NeoForge 1.21.1 jars on Modrinth, of the versions named; for Aerodynamics4MC, Simple Clouds, Sable and Atmos from their sources too, whose main branch may be of another version or loader (Atmos: Fabric 1.21.11, Simple Clouds: Forge 1.20.1). Nothing is copied. Units and behaviour in a running game were not tried.

| Mod | What it offers others | Licence | We read it | It reads us |
|---|---|---|---|---|
| [Aerodynamics4MC](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core) 1.1.0 | the best of them: `AeroMinecraftWindApi.sample` on the server and `AeroMinecraftClientWindApi.sample` on the client give wind, temperature, humidity, stability and a confidence; `AeroAtmosphereApi.registerBackgroundWindProvider` takes a wind from outside, `AeroTerrainApi` the land | MIT | yes, as an `AirSource`: its confidence is our `trust`, `Level.NONE` is no answer | yes, our wind as its background: one for a column, without height, at most 40 m/s, asked on its own thread, one provider for a dimension (a second is an error) |
| [Simple Clouds](https://github.com/nonamecrackers2/simple-clouds) 0.7.3 | an API of cloud regions: `getRainLevel(x, y, z)`, `calculateWindDirection`, region movement (`setMovementDirection`), `setExternalWeatherControl` | PolyForm Perimeter: no code | rain and cloud at a point; its wind is only a direction | regions placed and moved by the masses: clouds would show the fronts |
| Weather, Storms & Tornadoes (Weather2) 2.8.7 | no API; public `WindReader.getWindSpeed/Angle(level, pos)`, the angle for the point too | all rights reserved | by reflection, its speed in units of its own | no |
| ProtoManly's Weather 0.17.24 | no API; public `WindEngine.getWind(pos, level)`, on both sides; Sable itself reads it | all rights reserved | by reflection | no |
| [Project Atmosphere](https://github.com/xGabou/Project-Atmosphere) 0.9.1 | an API on the server: `AtmoApi.getCurrentWeather(level, pos)`: temperature, wind in m/s and its angle, cloud, rain; also a snapshot for a time | all rights reserved | yes on the server; a client needs our packet | no |
| [Advanced Weather](https://github.com/Antop90fr1/AdvancedWeather1.21.1) 0.1.5 | an API on the server: `getWindVelocity(level, pos)`, local temperature, humidity, pressure; `applyForcing` | MIT | yes on the server | by `applyForcing`, one state for the world |
| [Atmos](https://github.com/KecksKruemmel/atmos) 1.0.4 | no API; fronts, pressure systems and local rain of its own, the nearest to this design | LGPL-3.0 | by its `Snapshot.wind(x, z)`, public | no |
| [Serene Seasons](https://github.com/Glitchfiend/SereneSeasons) 10.1 | `SeasonHelper.getSeasonState(level)`; no wind or weather | all rights reserved | the season as a shift of the climate in `Land` | nothing to read |
| Immersive Winds 0.9 | public fields: one direction and one strength for the world | CC BY-NC-ND | by reflection | no |
| [Sable](https://github.com/ryanhcode/sable) 2.0.6 with Create Aeronautics 1.3.3 | no weather. Air pressure by height from a data pack (`DimensionPhysicsData.getAirPressure`), which lift, propellers and balloons use. `SubLevelHelper.registerWindProvider(position, level)` takes a wind | PolyForm Shield; Simulated Project licence: no code | pressure by height only | see below |

**Aerodynamics4MC first.** Three things decide how:
- **One direction only.** It reads us or we read it, never both, or the wind feeds itself. Proposed: with it installed it is the authority near the players (it knows terrain, walls and fans), and ours fills the rest. Giving it our wind as background would then
  be for a player who wants our fronts in its simulation; since 1.1 its natural weather makes its own wind by default, and an outside wind replaces that one only in what it publishes.
- **Reach.** Its server grid covers about 5 km around the players, its fine one 1 km. Its client is told only 9 x 5 x 9 points 32 blocks apart: some 130 blocks to each side of the player and 64 up and down. Smoke 2 km away is outside, and there the client would show our wind while
  the server's says another. So its wind must come to our clients by the server, on a coarse grid of our own (step 5), or be used only near the player.
- **Speed.** Its natural weather is calm, 1–3 m/s in its own trials against 9 m/s of ours. Smoke would stand more and a cloud spread less; correct, but the player sees the difference.

**Craft.** Sable takes a wind, but in 2.0.6 and 2.0.7 nothing reads it: lift and drag come from the craft's own velocity (`BlockSubLevelLiftProvider`), `getVelocityRelativeToAir` has no caller in Sable or in Create Aeronautics. So registering alone
moves no craft. Aerodynamics4MC and PMWeather Aeronautics push craft by their own code. Providers are also summed, not chosen: two mods that register give a double wind. Hence ours registers only when no other
weather mod is there, for whoever reads it, and pushes no craft: that is not what a player installs Incoming for.

## The move, step by step

Each step is a PR of its own, useful alone, judged in the running game by before and after. Do not start before 4.0.0 is out.

| Step | Work | What the player sees |
|---|---|---|
| 1. A home | `mod/air` joins the libraries as a part of the base; `Stability`, `StandardAtmosphere` move in with it, `Air` and `Wind` stay the entrance for all readers and answer as before | nothing |
| 2. The wind of the seed | `Wind.at(level)` and `Wind.at(x, height, z, tick)` answer from the masses at the asked place; callers that pass only a tick get a level or a seed (`Detonation`, `NuclearWarhead`, `IcbmArrivalRenderer`, `OurSurroundings`, `PlainScene`). Detonations saved before keep their own `windDir` and `windSpeed`; their trace must keep its old law, by a version in the save | each world has its own winds; smoke of two distant places drifts differently; the wind turns as a front passes; mostly from the west, so a town can be built upwind |
| 3. Wind by height | clouds, trails and smoke ask at their own height and not once for all | a tall column bends and shears; its top leaves another way than its foot; near ground on a clear night smoke hangs |
| 4. The land | the map of 512-block squares and its packet; breeze, climate, humidity by place | on a coast smoke goes inland by day and out at night; condensation and sound differ between a desert and a swamp |
| 5. Others' air | `AirSource` in the base, `compat/aerodynamics4mc`, then those with an API; a coarse grid of the server's wind to clients | with such a mod installed, our smoke, fires and fallout go with its wind |
| 6. A map and a forecast | fronts, wind and rain on the strike map, hours ahead | the player chooses an hour when the fallout goes away from home |
| 7. Weather of our own | a separate small mod or setting: the game's rain by the masses, thunder, later clouds | rain comes with a front and can be foreseen |

Step 2 is the one with risk: it changes every drift at once. The forecast before a launch, the flight of a missile and the trace must ask the same place and moment, or they part. Winds of over 15 m/s, one moment in ten, are
new for smoke, rockets and the fallout, and near a sharp front the wind changes by 10 m/s within a kilometre; clouds that read one wind for their whole body have to take it at their middle.

## To decide

1. Does Artem want weather that has places (steps 2 to 4), or only another mod's wind when one is installed (step 5 alone, with `Wind` as it is)? Proposed: 2 and 3 first, they are seen most.
2. A wind mostly from the west in every world, or as today from anywhere? Proposed: mostly west, varied by the seed; it makes a place in the world matter.
3. With Aerodynamics4MC installed: its wind for our smoke, also when it is calm? Proposed: yes, near its players.
