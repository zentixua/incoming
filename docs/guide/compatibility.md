# Compatibility

English · [Русский](ru/compatibility.md)

Incoming needs **Minecraft 1.21.1, NeoForge 21.1.264+ and Java 21**. It works without any of the mods below.
On a server, install the same Incoming version for everyone: the server refuses a player whose version differs and
names both versions.

## Optional mods

| Mod | What it adds to Incoming | Install it on |
|---|---|---|
| Create | Munition recipes using Create parts; vanilla recipes are available without it. A Display Link shows the SAM's air-raid alert ([SAM](defense.md#redstone)) and a fixed launcher's munitions and readiness ([launcher](launcher.md#firing)) on display boards, signs and nixie tubes | Server and clients |
| Create Aeronautics with Sable 2.0.6+ | Flying craft as targets; explosions break and push them | Server and clients |
| Distant Horizons 3.3.3 | Distant terrain on the map and visible changes after strikes | Clients; also the host or dedicated server for damage updates |
| Voxy through Roxy | Distant terrain on the map and in the world | Clients only |
| LOD Server Support | Server terrain on the targeting map, even without Voxy | Server and clients; for a local world, open it to LAN |
| Iris | Nuclear effects with shaders | Clients only |
| Flashback | Recording and replaying strikes | Clients only |
| Vista and other in-game camera and screen mods | Strikes, smoke and the mushroom cloud on in-game screens (up to four at a time, with low cloud detail) | Clients only |
| Mekanism | Its hazmat suit and other radiation-shielding items protect from nuclear radiation ([pack makers](packs.md#radiation-shielding-incomingradiation_shielding)) | Server and clients |
| Jade | Looking at a launcher, SAM, substation or strike projectile shows its state; owner and mission only to the owner's side and operators ([details](packs.md#jade)) | Server and clients |
| FTB Teams | Players in one party are one side: they share spotting, the SAM spares their rounds, they link each other's launchers ([sides](packs.md#sides)) | Server and clients |
| Open Parties and Claims | Players in one party are one side, as with FTB Teams ([sides](packs.md#sides)) | Server and clients |
| CC:Tweaked | Computers read the fixed launcher and the SAM, fire a launcher's mission and receive air-raid events ([details](packs.md#computers-cctweaked)) | Server and clients |

Explosions, smoke, trails and the nuclear cloud stay visible behind stained and tinted glass, ice, slime, honey and water,
tinted by them as the world behind them is. With a shader pack, and in camera views from other mods, these blocks hide
the effects behind them as any other block does.

Under a shader pack far smoke stands in the pack's own haze: it takes its colour and pales with distance, less than the land
does, so that a distant strike stays visible. The paling is read from
far land, so it needs Distant Horizons or Voxy.
Spray, snow powder and other white dust are as white as the pack's own clouds, and in the evening take their colour.

## Voxy on NeoForge 1.21.1

Use [Roxy 0.4.1](https://modrinth.com/mod/roxy/version/VnJRhuAn) with **Fabric Voxy 0.2.16-beta for Minecraft 1.21.11**.
That version number is intentional: Roxy makes it run on 1.21.1. Its other requirements are
[Sodium 0.8.12 for NeoForge 1.21.1](https://modrinth.com/mod/sodium/version/S3DUMfBo) and
[Forgified Fabric API 0.116.14+2.3.0 for 1.21.1](https://modrinth.com/mod/forgified-fabric-api/version/dAxle9F7).
None of these are required if you do not use Voxy.

For LOD Server Support, Incoming targets [NeoForge 0.19.0](https://modrinth.com/mod/lod-server-support/version/ydDRzPcM).
If the map is blank, see [map troubleshooting](map.md#if-the-map-is-empty).
Distant damage can take time to appear; see [nuclear strikes](nuke.md#what-happens).
Incoming sends its Voxy terrain updates in batches, waiting for your client to confirm receipt before sending the next.
The batch size adapts to your client’s measured receive rate; delivery pauses while the connection is busy.
On a slow connection, distant changes arrive gradually.
These versions do not guarantee that every shader and mod combination works together.

## Other sound and explosion mods

Sound Physics Remastered processes the world's sounds. Incoming keeps its own sounds out of it automatically;
otherwise their echoes would double. There is nothing to set up. Details are in the [integration reference](../dev/integration-reference.md).

If you prefer another mod's blast effects, turn off **Incoming's blast effects** in Incoming's settings.
This hides Incoming's conventional blast picture and sound; it does not guarantee that another mod will replace them.
Damage still happens, and SAM and nuclear effects remain visible.

## Network, files and data

Incoming opens no network connection of its own: no statistics, no update check, no downloads. The server and the players'
games exchange its data only over the game's own connection. Your game tells the server you play on whether it has
Voxy and Sodium, and with Voxy how much of the processor it uses, in percent, so that far terrain comes no faster than your
computer takes it in.

On disk it writes only these:

- its settings in `config/` and its data with the world;
- the physics library for falling pieces of buildings (Jolt), copied from the jar to `zentix_effects/` in the game folder when a
  world starts, because a system loads such code only from a file;
- with LOD Server Support, the far terrain of the map in `incoming/lss-terrain/`, in a folder named after the server's address or the
  world. It never leaves your computer and can be deleted: run `/lss clearcache` too, or the map stays empty where the server has sent
  its terrain already. It is saved every two minutes, on leaving a server and on closing the game: after a crash up to two minutes of it
  may be missing;
- while you watch a Flashback replay with Voxy, temporary files, which go when the replay is closed;
- once, in a world or game of the old Airstrike mod: a copy of its settings under the new name, and its world data renamed; in a
  world of Incoming up to 3.15, one data file renamed.

What the jar holds, and which parts of other mods it hooks into: `META-INF/CONTENTS.txt` inside it.
