# Incoming: Air Strikes & Nukes

![Incoming: a nuclear fireball rising over the horizon at night](https://raw.githubusercontent.com/zentixua/incoming/main/docs/media/banner.jpg)

Air strikes and air defense for Minecraft 1.21.1.

Incoming adds air strikes with explosions, smoke, fires and block destruction, from drone attacks to nuclear strikes.
It includes eight weapons, air defense and sirens, with a designator for choosing targets and planning salvos.

## Features

- **Smoke and dust:** they move with the air around a strike. Dust runs along streets, smoke gathers under ceilings and comes out of windows, and the wind carries it all away.
- **Buildings:** walls break by their material and thickness, and what is left without support comes down storey by storey into a heap of its own blocks.
- **Fires:** a strike can set a house on fire. The fire spreads, fills the rooms with smoke and can jump to the house next door; water puts it out.
- **Sound:** a distant blast reaches you after its flash, and engines change pitch as they fly past.
- **Blackout:** strike a transformer substation to cut electric lights in its district.

![Cruise missile salvo over a factory in Project Zearth, seen from a fixed camera on a low terrace](https://raw.githubusercontent.com/zentixua/incoming/main/docs/media/hero.webp)

### Nuclear strikes

Flash, blast wave, mushroom cloud, fires and ruins. The fireball lights the land and throws shadows across it, and the ground rumbles before the wave comes. A wall of dark dust rolls in over hills and between houses, and a ground burst leaves a crater and fallout downwind. Villagers who see the flash cover their faces and run for the nearest house.
Before the launch the map shows where houses will fall, where the fallout will go and whether it will reach you.
Launch an ICBM or fit a nuclear warhead to a Tomahawk or B-2 bomb, from 1 kt to 1 Mt. By default only operators and the host of a single-player or LAN world can launch one, up to 100 kt.

![A 6 kt ground burst at dusk, seen from a fixed ground camera: flash, rising cloud and the wave reaching the observer](https://raw.githubusercontent.com/zentixua/incoming/main/docs/media/nuke-dusk.webp)

### Weapons

- **Shahed-136:** send a drone toward a target, alone or in a salvo.
- **Shahed-238:** the jet version, three times as fast, with less warning and wider turns.
- **Lancet:** circle above the target, look through its camera and choose where to dive.
- **Tomahawk:** a cruise missile; fly low over the terrain, then climb and dive into the target.
- **Kh-101:** a heavier cruise missile that comes from beyond the map without a launcher and drops flares against interceptors.
- **Grad:** fire unguided rockets across an area.
- **B-2:** call in a bomber with a bunker buster that penetrates the ground before exploding.
- **ICBM:** carries a nuclear warhead to the target after a warning period.

### Air defense and sirens

- **SAM:** shoots down hostile drones, cruise missiles and B-2s; it cannot intercept Grad rockets or ICBMs.
- **Sirens:** warn players near a target.

### Launching

- **Strike Designator:** aim through binoculars, or press Shift+RMB with it in hand to open the map: weapon, salvo, spread, target and route. Launch from there, and watch through a projectile's camera.
- **Fixed launchers:** load ammunition, assign a target with the designator and fire with redstone, also from a Create Aeronautics aircraft in flight.

### For servers and modpacks

- **Events and commands:** scripts and other mods (KubeJS included) see every strike order, round, nuclear burst and power outage and can refuse an order, so a pack can set its own price, cooldown or scoring. Strikes take tags, `/incoming status` lists them, and `/incoming rule` changes world rules while the world runs. `/clearsmoke` takes all smoke out of the air, `/clearfire` puts out every fire.
- **Rules:** a permission mod such as LuckPerms decides who may launch; claims from Open Parties and Claims, FTB Chunks and others keep their blocks against every strike; FTB Teams and Open Parties and Claims parties are sides, and the SAM spares their rounds.
- **Signals:** advancements and statistics; redstone from the SAM during an air raid and from a working substation; Create Display Links, Jade and CC:Tweaked computers read the SAM and the fixed launcher.
- **Data:** recipes take common ingredients from other mods, and packs can give any worn item radiation shielding (Mekanism's hazmat suit works out of the box). See [For server owners and pack makers](https://github.com/zentixua/incoming/blob/main/docs/guide/packs.md).

## Requirements and dependencies

**Minecraft 1.21.1 · NeoForge 21.1.264+ · Java 21.** Incoming is required on the server and every client.
No other mods are required.

The smoke and dust of strikes and the mushroom cloud need a graphics card with OpenGL 4.3, the flames of burning buildings need 4.4; macOS has neither, and we do not promise that the mod works there. Without them, and on NVIDIA cards on Linux with the open driver nouveau, strikes keep their fireballs, debris, damage and sound, and fires look like the game's own.

Create, Create Aeronautics with Sable, Sodium, Iris, Voxy through Roxy, LOD Server Support, Distant Horizons, Flashback, Vista, Jade, CC:Tweaked, Mekanism, Neo-Ledger, FTB Teams and Open Parties and Claims are optional.
With Sodium, houses break into pieces as a nuclear wave reaches them; without it they turn into ruins as it passes.
See [compatibility and supported versions](https://github.com/zentixua/incoming/blob/main/docs/guide/compatibility.md).

## FAQ

**Fabric or Forge?** This version is for NeoForge only.

**Other Minecraft versions?** Incoming currently supports 1.21.1.

**Can I use it in a modpack?** Yes, under the GPL-3.0 license.

**Client or server?** Both. It works in single-player, LAN worlds and dedicated servers. Use the same Incoming version on both sides.

**How demanding is it?** Large salvos, nuclear strikes and shaders can be demanding. See [performance help](https://github.com/zentixua/incoming/blob/main/docs/guide/faq.md#troubleshooting).

**Why do blasts break so little?** Each weapon carries the charge of the real one, and a block is a metre. A Shahed (50 kg of TNT) leaves a crater in soil about 5 m across and brings down brick walls within about 6 m; a Tomahawk (about 150 kg) within about 8 m; a Grad rocket (6.4 kg) only makes a hole in one, so trees next to it can stay standing. What the blast leaves without support then falls: a missile in a ground-floor flat can bring down the storeys above it. Smoke and dust reach much farther than the damage, as in real footage. The default 15 kt nuke brings down most houses out to about 1.1 km, and weak wooden walls farther still. See [what a blast does](https://github.com/zentixua/incoming/blob/main/docs/guide/weapons.md#what-a-blast-does).

**Nuke too big or too small for my world?** Choose the yield on the map, from 1 kt up to the world's limit (100 kt by default). The world owner can raise the limit up to 1 Mt with `nuclear.max_yield`, or shrink every nuclear distance: set `scale.scale_preset` to `CUSTOM` and lower `nuclear.effects_scale` (1.0 is true to life; at 0.1 a 15 kt blast brings down houses out to about 110 m). Open settings with the button in the corner of the map (Shift+RMB with the Strike Designator) or under Mods → Incoming → Config; world settings can be changed there in a single-player world not opened to LAN, otherwise in `incoming-server.toml`. See [world settings](https://github.com/zentixua/incoming/blob/main/docs/guide/settings.md#world-settings).

**Can I protect builds?** The owner can restrict launches and disable destruction and fires in [world settings](https://github.com/zentixua/incoming/blob/main/docs/guide/settings.md#world-settings). Destruction is on by default.

## Links

[Player guide](https://github.com/zentixua/incoming/blob/main/docs/guide/README.md) · [Issues](https://github.com/zentixua/incoming/issues) · [Source](https://github.com/zentixua/incoming)

## License and credits

Made by ZentixUA. [GPL-3.0-only](https://github.com/zentixua/incoming/blob/main/LICENSE). [Sound credits](https://github.com/zentixua/incoming/blob/main/SOUND-CREDITS.md) · [Asset credits](https://github.com/zentixua/incoming/blob/main/tools/bake_fx/SOURCES.md).
Includes Jolt Physics with jolt-jni, sable-companion and FastNoiseLite by Jordan Peck (MIT); fireball and smoke textures use JangaFX CC0 simulations.
