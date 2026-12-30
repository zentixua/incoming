# Settings and keys

English · [Русский](ru/settings.md)

Settings open with the button in the lower left corner of the [map](map.md) or under Mods → Incoming → Config. Four tabs
hold what players change most; **All settings** opens the full list. Every option has a tooltip.

## Four choices

You need change nothing: the first value of each is the default and the mod at its best. What does not suit you is changed by one choice, not by
fifteen switches.

| Question | Values | Whose |
|---|---|---|
| **Style**: how you see and hear a strike | cinematic, realistic, gentle | yours |
| **Quality**: what your machine can do | medium, low, high; off too | yours |
| **Speed**: how fast everything flies | game, as in life | the world's |
| **Aftermath**: what a strike leaves | full, no radiation, no destruction | the world's |

Your choice never changes another player's game; the world's two are the owner's. Style, Speed and Aftermath are names for settings that you can also
change one by one: then the choice becomes **custom** by itself, and the rest stays as it was.

- **Style** (`atmosphere`: CINEMA, LIFE, SOFT). The strike, its light on the world and its damage are the same in all. Gentle: no white or
  blurred screen, no blocked or ringing ears, hardly a shake, no frightened voices of mobs; the fireball and the light it casts still show that something burst. Cinematic and
  realistic differ at a nuclear flash. Realistic: you blink, an arm flies up for about a second, you see the fireball almost at once, and hear nothing
  of it until the wave comes. Cinematic: your eyes stay shut for a second, then a golden light comes through the slit of the lids, and the arm hides the
  fireball until it is revealed, about four seconds after a 15 kt flash; with it come a blow at the flash, a short deafness and the cloud's
  roar (see [what you hear at the flash](nuke.md#what-you-hear-at-the-flash)). Each is a switch of its own under "Nuclear flash…"
  (`flash_hand`, `flash_eyes`: OFF, SHORT, LONG; `flash_strike`, `flash_deafness`, `mushroom_roar`). The style also sets `wide_haze` in the file:
  its effect is not in the mod yet.
- **Speed** (`scale.scale_preset`: GAME, REAL). As in life, missiles and the nuclear wave come faster. Damage, craters and nuclear radii are the same.
- **Aftermath** (`world.aftermath`: FULL, NO_RADIATION, NO_DESTRUCTION). No radiation: no fallout, radiation or black rain; a mob near a nuclear burst
  can still die of its first rays. No destruction: neither these nor ruins, craters, broken glass, fires, falls, debris or blackout, and what is built
  stays as it is, pictures, item frames and armor stands included. Players and mobs are hurt in all three, and dropped items, boats and minecarts near a
  blast can be lost.

## Your settings

Each player has their own, stored in `config/incoming-client.toml`.

| Setting | Default | What it does |
|---|---|---|
| Camera shake | 1 | how hard blast waves jolt and lean the view; 0: no shake; also scaled by the vanilla Distortion Effects |
| Flash brightness | 1 | 0: no on-screen flash from explosions and no blind spots after a nuclear one; the light of a nuclear fireball rises over half a second and turns neither land nor smoke and dust white, while the fireball itself stays bright, and the sky darkens round it as with the flash on; with the vanilla Hide Lightning Flashes on, the flash stays dim |
| Concussion on screen | 1 | how strongly a blast wave that stuns you blurs, greys and darkens the picture for one to three seconds; 0: off; also scaled by the vanilla Distortion Effects; hidden with F1, like the game's own screen overlays |
| Show strikes in flight | on | list of your projectiles and marks in the world |
| Projectile camera on launch | off | the camera shows every launch by itself |
| Binocular zoom | 4 | from 1.5 to 10 |
| Quality | MEDIUM | detail of the smoke and dust of every strike, the nuclear fireball and mushroom cloud with the water column of a burst on water, the dust wave of a nuclear blast (the dust it tears from the ground, and the spray over water), the firestorm over a burning town, all drawn as volumes, and, while Glow is AUTO, the glow around fire, fireballs, flashes and rocket flames; lower is lighter on a weak graphics card, HIGH also gives a finer glow close to small flames; every setting lowers its own detail when the card falls behind (not while Flashback exports a video); OFF hides the smoke and dust of strikes, the dust wave, the smoke of a burning town and the glow at AUTO; falling ash, fireballs and thin trails stay, and the nuclear fireball and mushroom cloud stay at LOW |
| Glow | AUTO | the glow around fire, fireballs, flashes and rocket flames: AUTO follows Quality (none at OFF, finer close to small flames at HIGH); OFF, FAST and FULL set it on its own, FAST lighter on a weak graphics card, FULL finer close to small flames |
| Fireball shadows | on | the light of a nuclear fireball casts shadows of the land, houses, trees, mobs and players; costs a little while a nuclear missile is on its way and its fireball shines, nothing at any other time |
| Hearing damage | on | muffled hearing and a short, faint ringing after a blast wave that hurts the ears; torn eardrums from 5 psi |
| Trembling ground | 2.2 | how strongly the ground trembles before a nuclear wave comes, 1 is life and 0 is off: the view, dust from roofs and mine ceilings, hopping pebbles, the rumble; the style sets it: 2.2 cinematic, 1 realistic, 0.5 gentle |
| Mobs shield their eyes | on | villagers, witches, illagers and piglins who see a nuclear flash throw their arms before their faces, animals start, hidden villagers sit low |
| Frightened voices | on | villagers and other mobs gasp and call out at a nuclear flash; the Friendly Creatures volume slider applies; the style sets it: off in Gentle |
| Incoming's blast effects | on | the flash, fireball, smoke, dust, debris, blast wave, sound, echo, jolt and hearing loss of strike blasts, and the bunker bomb's impact, ground tremor, gas vent and collapse; off hides these effects but does not make another mod replace them; only your picture and sound change, destruction and damage are the server's; air defense hits and nuclear blasts stay |
| Muffle distant and hidden strikes | on | distant strikes lose high tones, hidden ones sound muffled, and inside the dust pall all distant sounds are muffled |
| Prepare map terrain in advance | on | with Distant Horizons, the terrain around you is made ready while a designator is in your inventory or once you have opened the map in this world, so the map opens at once |
| Hints already shown | empty | first-use hints this game has already shown or whose action you have already used, such as the map hint the first time you hold a designator; clear the list to see them again |

The smoke and dust of strikes, the mushroom cloud and the nuclear dust wave need a graphics card with OpenGL 4.3; without it, and on an NVIDIA card run by the open Linux driver nouveau, strikes have fireballs, light, debris and sound but no smoke or dust, and only thin trails are drawn. The flames on burning blocks need OpenGL 4.4; without it, and with nouveau, the burning blocks nearest to you show the game's own fire. The game prepares them while it loads: the first start after you install or update the mod or the graphics driver takes longer, about 15 seconds on a recent card. If **Quality** was OFF as the game started, they are prepared behind the same loading screen when you turn it on. If the graphics card spends at least 250 ms but less than one second drawing them in one frame, their detail drops to its lowest until 600 frames in a row take under 50 ms each (after each repeat, twice as many). At one second or more they turn off and come back by themselves once the game has run smoothly for a while, a minute at the soonest; the third time they stay off until you restart the game.

Most of the mod's sounds follow the Ambient/Environment volume slider. The nuclear blast wave, the wind after it, the ringing in
your ears and the siren of a detected nuclear launch follow only Master Volume; black rain follows Weather.

## Keys

Options → Controls → Key Binds → Incoming: launch in the binoculars (LMB), projectile camera (`N`), targeting map
(`,`), second key for a nuclear launch (`.`), a second key for the map (unbound by default). The binoculars and the map also use the
regular Use Item key (RMB and Shift+RMB).

## World settings

The owner edits `config/incoming-server.toml`: under the game folder in single-player (the instance's `minecraft`
folder in Prism), or under the server folder on a dedicated server.
Start the world/server once to create it. NeoForge uses a world override instead if it already exists at startup:
`saves/<world>/serverconfig/incoming-server.toml` (single-player) or
`<level-name>/serverconfig/incoming-server.toml` (dedicated; `level-name` is in `server.properties`, usually `world`).

Edits to the active file reload automatically unless NeoForge's config watcher is disabled; then restart the
world/server. The most useful settings are below; the rest are in the same file, each with a comment.
Operators can also read and change some of these world rules in the game with
[`/incoming rule`](commands.md#world-rules), which writes the same file.

| Key | Default | What it does |
|---|---|---|
| `launch.designator_for_everyone` | on | the designator works for all players, not only operators; a permission mod can override it per player ([permissions](packs.md#permissions)) |
| `launch.max_salvo`, `max_spread` | 30, 150 | largest salvo and spread |
| `launch.max_active_per_player` | 0 | rejects a new order when the player already has this many active rounds; counts flight, rounds on launchers, unfired salvo rounds, nuclear orders waiting for a second key and ICBMs in preparation. One accepted salvo can exceed the limit; operators are exempt; 0: no limit |
| `launch.sight_rules` | on | [spotting](rules.md#spotting): strike only spotted targets |
| `world.early_warning` | on | an early-warning network exists: sirens, target banners and nuclear launch notices. Off: only the owner gets flight data/countdowns; other players rely on sight, sound or their SAM radar. Legacy `world.siren` migrates automatically; an explicit new key takes precedence |
| `world.aftermath` | FULL | what strikes leave: [the choice](#four-choices) over the switches of ruins, fires, blackout and radiation below; it follows them when you change one here |
| `world.block_damage`, `world.fire` | on | conventional strike destruction and fires; nuclear strikes have separate switches below. With the game rule `doFireTick` off, strikes light nothing, the fuel in the crater included |
| `world.shatter_glass`, `world.debris_stay` | on, on | the blast wave breaks glass; clods and rubble stay as blocks, wreck parts lie where they fell |
| `world.collapse` | on | [what a blast leaves without support falls](weapons.md#what-a-blast-does): storeys above blown-out walls and floors, the roof of a cavity above an underground bomb |
| `nuclear.enabled`, `ops_only` | on, on | nuclear weapons exist; only operators and the host of a single-player or LAN world launch them (a permission mod can grant others the right, [permissions](packs.md#permissions)) |
| `nuclear.default_yield`, `max_yield` | 15, 100 | yield of a command without a number; largest allowed yield, kt (up to 1000 = 1 Mt) |
| `nuclear.launch_preparation` | 110 | ICBM [preparation](nuke.md#how-to-launch) when the order sets none: seconds for each tenfold yield above 15 kt (90 s at 100 kt, 200 s at 1 Mt); 0: lift-off at once |
| `nuclear.block_damage`, `nuclear.fires` | on | nuclear ruins/craters and thermal fires; independent of `world.block_damage` and `world.fire`. Both off: the flash leaves grass, plants, snow and walls as they are too. With the game rule `doFireTick` off, the flash and ruins light no block fire; the firestorm over a burning town is still drawn and heard |
| `nuclear.black_rain` | on | smoke from the fires of a nuclear strike rains out downwind as black rain, washing a little radioactivity to the ground and contaminating skin and clothes; off: no black rain, the fires stay. Applies to new detonations |
| `nuclear.villagers_take_cover` | on | villagers and wandering traders who see a nuclear flash hide in the nearest house until the wave has passed; off: they run away from it |
| `scale.scale_preset` | GAME | Speed in the settings. GAME: game flight speeds/heights, full nuclear radii, distant nuclear wave at 0.6 of the speed of sound; REAL: reference flight speeds/heights, full radii and physical wave timing; CUSTOM: the three numbers below. Flight and air defense remain a game model in every preset; see [Not physical](not-physical.md) |
| `scale.flight_speed` | 0 | with CUSTOM: [flight speeds and heights](weapons.md#how-they-fly), 0 the game values, 1 true to life; in between every weapon goes the same share of the way. Turns stay game values. Flight times stay, so a faster weapon starts further away |
| `nuclear.effects_scale` | 1.0 | with CUSTOM: scale of nuclear strike radii (1.0 is true to life) |
| `nuclear.wave_speed` | 0.6 | with CUSTOM: speed of the blast wave away from the fireball, as a share of the speed of sound (1.0 is true to life) |
| `air_defense.rails`, `air_defense.reload_seconds` | 4, 8 | ready SAM rails and seconds to load one missile from stock, including the first |
| `grid.enabled` | on | [blackout](blackout.md) |
| `grid.nuke_blackout`, `grid.max_radius` | on, 4096 | nuclear blackout without a substation; maximum radius of a substation or command outage in blocks (a nuke darkens its whole damage reach, at most 16384) |
| `performance.work_ms_per_tick` | 30 | server budget for the mod's heavy work, 5–45 ms; lower makes craters and ruins finish later and leaves more tick time for other work; it does not set client graphics quality; the server also reserves time for world simulation |

During dense salvos, ready impact destruction gets time before optional chunk saving. Work on older fires and
windows takes turns with newer blast fronts, so one long sweep does not hold up the next blast's main destruction.
Very busy servers can still spread destruction over several ticks.

For example, to change flight speed while keeping full nuclear radii, set `scale_preset = "CUSTOM"` and
`flight_speed = 0.5` inside `[scale]`, and keep `effects_scale = 1.0` inside `[nuclear]`. GAME and REAL override the
three manual scale values. Reducing `nuclear.effects_scale` below 1 also shrinks nuclear damage distances, so a
block no longer represents a meter of the nuclear model.
