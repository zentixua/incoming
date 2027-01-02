# Incoming: Air Strikes & Nukes

![Incoming: a nuclear fireball rising over the horizon at night](docs/media/banner.jpg)

Air strikes and air defense for Minecraft 1.21.1.

[Русский](README.ru.md)

Incoming adds air strikes with explosions, smoke, fires and block destruction, from drone attacks to nuclear strikes.
It includes six weapons, air defense and sirens, with a designator for choosing targets and planning salvos.

All weapons, targets and strikes exist only inside Minecraft.

## Features

- **Explosions and aftermath:** fireballs light up nearby terrain, blasts break blocks and shatter windows, and dust and smoke rise and drift with the wind. Strikes can start fires; leftover fuel burns in the crater.
- **Blackout:** strike a transformer substation to cut electric lights in its district.

![Cruise missile salvo over a factory in Project Zearth, seen from a fixed camera on a low terrace](docs/media/hero.webp)

### Nuclear strikes

Flash, blast wave, mushroom cloud, fires and ruins. Ground bursts leave a crater and fallout downwind.
Launch an ICBM or fit a nuclear warhead to a cruise missile or B-2 bomb. By default for operators and the host of a single-player or LAN world.

![A 6 kt ground burst at dusk, seen from a fixed ground camera: flash, rising cloud and the wave reaching the observer](docs/media/nuke-dusk.webp)

**Flashing light:** explosions flash on screen, and a nuclear one can turn the whole picture white. "Flash brightness" in your own Incoming settings (Mods → Incoming → Config) goes from 1 (default) down to 0, which removes the on-screen flash; the vanilla Hide Lightning Flashes option keeps it dim.

### Weapons

- **Shahed-136:** send a drone toward a target, alone or in a salvo.
- **Lancet:** circle above the target, look through its camera and choose where to dive.
- **Cruise missile:** fly low over the terrain, then climb and dive into the target.
- **Grad:** fire unguided rockets across an area.
- **B-2:** call in a bomber with a bunker buster that penetrates the ground before exploding.
- **ICBM:** carries a nuclear warhead to the target after a warning period.

### Air defense and sirens

- **SAM:** shoots down hostile drones, cruise missiles and B-2s; it cannot intercept Grad rockets or ICBMs.
- **Sirens:** warn players near a target.

### Launching

- **Strike Designator:** aim through binoculars, or press Shift+RMB with it in hand to open the console: weapon, salvo, spread, target and map. Set routes, or watch through a projectile's camera.
- **Fixed launchers:** load ammunition, assign a target with the designator and fire with redstone, also from a Create Aeronautics aircraft in flight.

### For servers and modpacks

- **Events and commands:** scripts and other mods (KubeJS included) see every strike order, round, nuclear burst and power outage and can refuse an order, so a pack can set its own price, cooldown or scoring. Strikes take tags, `/incoming status` lists them, and `/incoming rule` changes world rules while the world runs.
- **Rules:** a permission mod such as LuckPerms decides who may launch; claims from Open Parties and Claims, FTB Chunks and others keep their blocks against every strike; FTB Teams and Open Parties and Claims parties are sides, and the SAM spares their rounds.
- **Signals:** advancements and statistics; redstone from the SAM during an air raid and from a working substation; Create Display Links, Jade and CC:Tweaked computers read the SAM and the fixed launcher.
- **Data:** recipes take common ingredients from other mods, and packs can give any worn item radiation shielding (Mekanism's hazmat suit works out of the box). See [For server owners and pack makers](https://github.com/zentixua/incoming/blob/v3.15.3/docs/guide/packs.md).

## Requirements and dependencies

**Minecraft 1.21.1 · NeoForge 21.1.264+ · Java 21.** Incoming is required on the server and every client.
No other mods are required.

Create, Create Aeronautics with Sable, Distant Horizons, Voxy through Roxy, Iris, Vista, Jade, CC:Tweaked, Mekanism, FTB Teams and Open Parties and Claims are optional.
See [compatibility and supported versions](https://github.com/zentixua/incoming/blob/v3.15.3/docs/guide/compatibility.md).

## Installation

Install NeoForge for Minecraft 1.21.1, then put the [Incoming jar](https://github.com/zentixua/incoming/releases/latest)
in `mods`. For multiplayer, install the same version on the server and every client.
Start with the [player guide](https://github.com/zentixua/incoming/blob/v3.15.3/docs/guide/README.md).

## Build from source

```sh
git clone --branch v3.15.3 --depth 1 https://github.com/zentixua/incoming.git
cd incoming/mod
./gradlew -PnoRecompile jar
```

This needs JDK 21 and an internet connection for Gradle's first download of NeoForge, Minecraft and the libraries; python3 is not needed.
The jar appears as `mod/build/libs/incoming-3.15.3.jar`. The same source at the same commit gives a file with the same hash, if you use exactly this command: without `-PnoRecompile` one class comes out with other bytes.
Only `mod/src/main` goes into the jar, with the licence, generated metadata and the nested sable-companion library; the rest of the repository [tests, films and documents the mod](tools/README.md).

## FAQ

**Fabric or Forge?** This version is for NeoForge only.

**Other Minecraft versions?** Incoming currently supports 1.21.1.

**Can I use it in a modpack?** Yes, under the GPL-3.0 license.

**Client or server?** Both. It works in single-player, LAN worlds and dedicated servers. Use the same Incoming version on both sides.

**How demanding is it?** Large salvos, nuclear strikes and shaders can be demanding. See [performance help](https://github.com/zentixua/incoming/blob/v3.15.3/docs/guide/faq.md#troubleshooting).

**Why do blasts break so little?** Damage follows each weapon's published charge, and one block is one metre. A Shahed (50 kg of TNT) leaves a crater in soil about 2.4 m across and breaks brick walls within about 5 m; a cruise missile (about 150 kg) within about 10 m; a Grad rocket (6.4 kg) within about 1.3 m, so a tree a couple of blocks away can stay standing. Blocks left without support fall: a hit low in a tall build can bring down the floors above. Smoke and dust reach much farther than the broken blocks. The default 15 kt nuke brings down brick buildings out to about 700 m and wooden ones out to about 1.3 km. See [what a blast does](https://github.com/zentixua/incoming/blob/v3.15.3/docs/guide/weapons.md#what-a-blast-does).

**Nuke too big or too small for my world?** Choose the yield on the console, from 1 kt up to the world's limit (100 kt by default). The world owner can raise the limit up to 1 Mt with `nuclear.max_yield`, or shrink every nuclear distance: set `scale.scale_preset` to `CUSTOM` and lower `nuclear.effects_scale` (1.0 is true to life; at 0.1 a 15 kt blast brings down brick out to about 70 m). Open settings with the Settings button on the console (Shift+RMB with the Strike Designator) or under Mods → Incoming → Config; world settings can be changed there in a single-player world not opened to LAN, otherwise in `incoming-server.toml`. See [world settings](https://github.com/zentixua/incoming/blob/v3.15.3/docs/guide/settings.md#world-settings).

**Can I protect builds?** The owner can restrict launches and disable destruction and fires in [world settings](https://github.com/zentixua/incoming/blob/v3.15.3/docs/guide/settings.md#world-settings). Destruction is on by default.

## Network, files and data

Incoming opens no network connection of its own: no telemetry, update check or download. The client and the server exchange the mod's data only over the game's own connection.

- **Settings:** `config/incoming-client.toml` and `config/incoming-server.toml`, or the world's own copy in its `serverconfig` folder.
- **World:** strikes, ruins and power outages are saved with the world.
- **Map terrain:** only if LOD Server Support is installed, the map keeps the terrain it received in `incoming/lss-terrain/` in the game folder, in a folder named after the server's address. It never leaves your computer and can be deleted. See [compatibility](https://github.com/zentixua/incoming/blob/v3.15.3/docs/guide/compatibility.md#where-the-map-keeps-server-terrain).
- **Old worlds:** when a world from the old Airstrike mod is opened, its `data/airstrike_*.dat` files are renamed to `incoming_*.dat`.

## How it is made

I'm the author and designer of Incoming. The idea, the physics concept, the direction of the architecture and the choice of how everything looks and sounds are mine. I play and test every major version myself and decide what goes into it. The mod is developed with the use of AI ( the code and texts are written with Claude Code and Codex under my direction). Screenshots are taken in the game

## Links

[Player guide](https://github.com/zentixua/incoming/blob/v3.15.3/docs/guide/README.md) · [Issues](https://github.com/zentixua/incoming/issues) · [Source](https://github.com/zentixua/incoming)

Source of this version: https://github.com/zentixua/incoming/tree/v3.15.3

## License and credits

Made by ZentixUA. [GPL-3.0-only](LICENSE). [Sound credits](SOUND-CREDITS.md) · [Credits for images, libraries and maps](docs/credits.md).
Includes sable-companion by RyanHCode and Ocelot (MIT) and FastNoiseLite by Jordan Peck (MIT); fireball and flame textures are made from JangaFX CC0 simulations.
Maps in the pictures: [Project Zearth](https://project-zearth.com) and [City of Newisle](https://www.planetminecraft.com/project/city-of-newisle-v-07032015-solo-modern-build/) by Blip Noir.

Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.
