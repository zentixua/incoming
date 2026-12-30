# Compatibility

English · [Русский](ru/compatibility.md)

Incoming needs **Minecraft 1.21.1, NeoForge 21.1.264+ and Java 21**. It works without any of the mods below.
The smoke and dust of strikes and the mushroom cloud also need a graphics card with OpenGL 4.3 ([details](settings.md#your-settings)).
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
| Sodium | Houses break into pieces as a nuclear wave reaches them, instead of turning into ruins at once (needs OpenGL 4.3; beyond your render distance also Voxy) | Clients only |
| Iris | Every effect with a shader pack | Clients only |
| Flashback | Recording and replaying strikes. With Voxy, distant land in a replay is shown as it was at that moment; start recording before the launch, or ruins prepared during the flight can be there from the start | Clients only |
| Neo-Ledger (checked with 1.3.5) | Its block log gets what conventional blasts, collapses and fires change, so `/ledger rollback` can put it back; so do the game's own fires that `/clearfire` puts out, under the name of the player who asked; nuclear ruins and flying craft are not logged | Server |
| Vista and other in-game camera and screen mods | Strikes, smoke and the mushroom cloud on in-game screens (up to four at a time, with low cloud detail) | Clients only |
| Mekanism | Its hazmat suit and other radiation-shielding items protect from nuclear radiation ([pack makers](packs.md#radiation-shielding-incomingradiation_shielding)) | Server and clients |
| Jade | Looking at a launcher, SAM, substation or strike projectile shows its state; owner and mission only to the owner's side and operators ([details](packs.md#jade)) | Server and clients |
| FTB Teams | Players in one party are one side: they share spotting, the SAM spares their rounds, they link each other's launchers ([sides](packs.md#sides)) | Server and clients |
| Open Parties and Claims | Players in one party are one side, as with FTB Teams ([sides](packs.md#sides)) | Server and clients |
| CC:Tweaked | Computers read the fixed launcher and the SAM, fire a launcher's mission and receive air-raid events ([details](packs.md#computers-cctweaked)) | Server and clients |

Explosions, smoke, trails and the nuclear cloud stay visible behind stained and tinted glass, ice, slime, honey and water,
tinted by them as the world behind them is. With a shader pack, and in camera views from other mods, these blocks hide
the effects behind them as any other block does.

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

Sound Physics Remastered can add a second set of echoes to Incoming's sounds. If you use it, exclude Incoming's
sounds from its processing. Setup details are in the [integration reference](../dev/integration-reference.md).

If you prefer another mod's blast effects, turn off **Incoming's blast effects** in Incoming's settings.
This hides Incoming's conventional blast picture and sound; it does not guarantee that another mod will replace them.
Damage still happens, and SAM and nuclear effects remain visible.

**Explosion Overhaul: A new level of destruction** (versions 0.x): beside it a missile still blows its crater, but fires
lit by strikes go out without burning anything, and a nuclear blast leaves the blocks standing. Turning off
`enableAsyncCrater` in `config/explosionoverhaul/explosionoverhaul-common.toml` brings both back. Checked with 0.2.3.0.
