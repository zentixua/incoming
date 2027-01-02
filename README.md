# Incoming: Air Strikes & Nukes

> This branch is the version in development. The released 3.15.3 is at its tag: [source](https://github.com/zentixua/incoming/tree/v3.15.3), [guide](https://github.com/zentixua/incoming/blob/v3.15.3/docs/guide/README.md).

![Incoming: a nuclear fireball rising over the horizon at night](docs/media/banner.jpg)

Air strikes and air defense for Minecraft 1.21.1. All weapons, targets and damage exist only in the game world.

[Русский](README.ru.md)

Incoming adds air strikes with explosions, smoke, fires and block destruction, from drone attacks to nuclear strikes.
It includes six weapons, air defense and sirens, with a designator for choosing targets and planning salvos.

## Features

- **Explosions and aftermath:** fireballs light up nearby terrain, blasts break blocks and shatter windows, and dust and smoke rise and drift with the wind. Strikes can start fires; leftover fuel burns in the crater.
- **Blackout:** strike a transformer substation to cut electric lights in its district.

![Cruise missile salvo over a factory in Project Zearth, seen from a fixed camera on a low terrace](docs/media/hero.webp)

### Nuclear strikes

Flash, blast wave, mushroom cloud, fires and ruins. Ground bursts leave a crater and fallout downwind.
Launch an ICBM or fit a nuclear warhead to a cruise missile or B-2 bomb. By default for operators and the host of a single-player or LAN world.

![A 6 kt ground burst at dusk, seen from a fixed ground camera: flash, rising cloud and the wave reaching the observer](docs/media/nuke-dusk.webp)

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

- **Strike Designator:** aim through binoculars, or press Shift+RMB with it in hand to open the map: weapon, salvo, spread, target and route. Launch from there, and watch through a projectile's camera.
- **Fixed launchers:** load ammunition, assign a target with the designator and fire with redstone, also from a Create Aeronautics aircraft in flight.

### For servers and modpacks

- **Events and commands:** scripts and other mods (KubeJS included) see every strike order, round, nuclear burst and power outage and can refuse an order, so a pack can set its own price, cooldown or scoring. Strikes take tags, `/incoming status` lists them, and `/incoming rule` changes world rules while the world runs.
- **Rules:** a permission mod such as LuckPerms decides who may launch; claims from Open Parties and Claims, FTB Chunks and others keep their blocks against every strike; FTB Teams and Open Parties and Claims parties are sides, and the SAM spares their rounds.
- **Signals:** advancements and statistics; redstone from the SAM during an air raid and from a working substation; Create Display Links, Jade and CC:Tweaked computers read the SAM and the fixed launcher.
- **Data:** recipes take common ingredients from other mods, and packs can give any worn item radiation shielding (Mekanism's hazmat suit works out of the box). See [For server owners and pack makers](docs/guide/packs.md).

## Requirements and dependencies

**Minecraft 1.21.1 · NeoForge 21.1.264+ · Java 21.** Incoming is required on the server and every client.
No other mods are required.

Create, Create Aeronautics with Sable, Distant Horizons, Voxy through Roxy, Iris, Vista, Jade, CC:Tweaked, Mekanism, FTB Teams and Open Parties and Claims are optional.
See [compatibility and supported versions](docs/guide/compatibility.md).

## Installation

Install NeoForge for Minecraft 1.21.1, then put the [Incoming jar](https://github.com/zentixua/incoming/releases/latest)
in `mods`. For multiplayer, install the same version on the server and every client.
Start with the [player guide](docs/guide/README.md).

## FAQ

**Fabric or Forge?** This version is for NeoForge only.

**Other Minecraft versions?** Incoming currently supports 1.21.1.

**Can I use it in a modpack?** Yes, under the GPL-3.0 license.

**Client or server?** Both. It works in single-player, LAN worlds and dedicated servers. Use the same Incoming version on both sides.

**How demanding is it?** Large salvos, nuclear strikes and shaders can be demanding. See [performance help](docs/guide/faq.md#troubleshooting).

**Why do blasts break so little?** Damage follows each weapon's published charge, and a block is a metre. A Shahed (50 kg of TNT) leaves a crater in soil about 5 m across and breaks brick walls within about 3 m; a cruise missile (about 150 kg) within about 7 m; a Grad rocket (6.4 kg) within about 1 m, so trees next to it can stay standing. Blocks left without support fall: a hit low in a tall build can bring down the floors above. Smoke and dust reach much farther than the broken blocks. The default 15 kt nuke brings down brick buildings out to about 700 m and wooden ones out to about 1.3 km. See [what a blast does](docs/guide/weapons.md#what-a-blast-does).

**Nuke too big or too small for my world?** Choose the yield on the map, from 1 kt up to the world's limit (100 kt by default). The world owner can raise the limit up to 1 Mt with `nuclear.max_yield`, or shrink every nuclear distance: set `scale.scale_preset` to `CUSTOM` and lower `nuclear.effects_scale` (1.0 is true to life; at 0.1 a 15 kt blast brings down brick out to about 70 m). Open settings with the button in the corner of the map (Shift+RMB with the Strike Designator) or under Mods → Incoming → Config; world settings can be changed there in a single-player world not opened to LAN, otherwise in `incoming-server.toml`. See [world settings](docs/guide/settings.md#world-settings).

**Can I protect builds?** The owner can restrict launches and disable destruction and fires in [world settings](docs/guide/settings.md#world-settings). Destruction is on by default.

**What does it send and write?** No network connections of its own, no statistics; files only in the game's folder and the world's. See [network, files and data](docs/guide/compatibility.md#network-files-and-data).

## Build from source

JDK 21 and git; a release is built from its tag (without `--branch`: the version in development):

```sh
git clone --depth 1 --branch v3.15.3 https://github.com/zentixua/incoming.git
cd incoming/mod
./gradlew -PnoRecompile jar
```

The jar appears in `mod/build/libs`. Exactly this command gives the same file as the published one, byte for byte. Only `mod/src/main` and, from 4.0.0, the libraries `mod/matter` and `mod/effects` go into it; `tools/` and the other source
folders test and film the mod ([tools/README.md](tools/README.md)). More: [CONTRIBUTING.md](CONTRIBUTING.md).

## Links

[Player guide](docs/guide/README.md) · [Issues](https://github.com/zentixua/incoming/issues) · [Source](https://github.com/zentixua/incoming)

## License and credits

I'm the author and designer of Incoming. The idea, the physics concept, the direction of the architecture and the choice of how everything looks and sounds are mine. I play and test every major version myself and decide what goes into it. The mod is developed with the use of AI ( the code and texts are written with Claude Code and Codex under my direction). Screenshots are taken in the game

[GPL-3.0-only](LICENSE). [Sound credits](SOUND-CREDITS.md) · [Asset credits](ASSET-CREDITS.md). The arm raised at a nuclear flash moves by motion capture from [100STYLE](https://doi.org/10.5281/zenodo.8127870) (Ian Mason, Sebastian Starke, Taku Komura, [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)), [changed](mod/src/main/resources/assets/incoming/motion/credits.txt).

Includes [Jolt Physics](https://github.com/jrouwe/JoltPhysics) by Jorrit Rouwe with [jolt-jni](https://github.com/stephengold/jolt-jni) by Stephen Gold, [sable-companion](https://github.com/ryanhcode/sable-companion) by RyanHCode and Ocelot, and [FastNoiseLite](https://github.com/Auburn/FastNoiseLite) by Jordan Peck (all MIT); fireball and flame textures use JangaFX CC0 simulations.

Jolt moves the falling pieces of broken buildings. It is native code: the jar holds its library for Windows, Linux and macOS unchanged from Maven Central, and when a world starts, the one for your system is copied into the game folder (`zentix_effects/`) and loaded from there. What else is in the jar and what the mod does outside the game's own data: `META-INF/CONTENTS.txt` inside it.

Maps in the pictures: [Project Zearth](https://project-zearth.com/) and [City of Newisle](https://www.planetminecraft.com/project/city-of-newisle-v-07032015-solo-modern-build) by Blip Noir.

Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.
