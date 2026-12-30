# Incoming as a building block: universal integration (roadmap)

Approved by Artem 23.11.2026 as the long-term plan. Items A1 to E and two of the later ones are built (list below); what they do for others is told in the guide
for server owners and pack makers, how in the code and its tests. A later item is one task and one pull request, and writes its contract first.

## Verdict

Incoming owns the phenomenon: launch, flight, air defense, the blast, the nuke and its aftermath (fallout, fires,
blackout). It does not grow bunkers, radios, factions, economy or quests. It becomes universal by speaking the
languages packs already speak, so that other mods, datapacks, scripts and a game master can see what happens and set
the rules:

- **Signals out**: events with stable order and round identifiers; advancements and statistics; command results;
  redstone from the blocks that sense something.
- **Rules in**: permission nodes behind one authorization policy; claim protection for every path that changes
  blocks; world rules settable by command.
- **Data in**: tags and data maps for what protects (bunker materials, radiation shielding) and which ingredients a
  recipe accepts.
- **Optional bridges**: small `compat/` modules for the few mods that need an API call (ComputerCraft, Jade,
  Mekanism, party mods), loaded only with that mod.

## What players say

Sources reached: CurseForge comments (34 returned by its API; the site counts 41), YouTube comments (316, of which
307 under one review video, "Minecraft's Deadliest Nuke Mod? (Incoming 1.21.1)" by Dave Kratzy, 315k views), player
GitHub issues (1). Modrinth returns 404 for the project (no public listing visible to its API); Reddit blocks
unauthenticated access. Themes were coded by hand; counts are approximate and one comment can carry several themes.

| Theme | Count | Representative quote |
|---|---|---|
| Visuals and sound praised | ~24 | "sick particle effects though" (135 likes) |
| Compared with HBM's Nuclear Tech, Kiloton and others | ~25 | usually as the deeper mod |
| Conventional damage too small | ~20 | "all bark no bite. INSANE graphics but the damage is way too small" (327 likes) |
| Another version or loader (1.20.1 Forge, Fabric) | 15 | "1.20.1 forge PLS i need this for my war modpack" |
| Combine with other mods | ~15 | Superb Warfare (4), Create/Aeronautics (4), TACZ (3), physics mod (3) |
| Performance | ~14 | a freeze after a nuclear detonation (GitHub #656) |
| Servers, SMP, PvP | ~8 | "Somebody should make a smp with that mod" |
| How to use it | ~8 | "I just didn't have any clue how to use it" |
| Survival, crafting | ~5 | reply comment by @DaveKratzy: "fun to mess with in creative mode but I do not need to fill my survival world with smoke"; "crafts are too easy… HBM's NTM adds whole process lines" |
| Minigames, events | ~3 | "Civilization videos are drooling rn" (top comment, 262 likes) |

What the sample shows:
- No sampled comment reports trying survival and giving up; the "creative only" impression comes from the reviewer's
  reply and from comparisons with HBM, where weapons sit at the end of a long production chain. The sampled requests
  are to put Incoming next to other mods (Superb Warfare, Create, TACZ) and on a server with friends ("civilization"
  videos, "war modpack").
- No sampled comment mentions permissions, claims or admin controls. That is a finding about these comments, not
  proof that server owners do not need them.
- The damage complaint is outside this proposal: blasts carry real charges by design (AGENTS.md concept, no damage
  sliders). "We do not do" notes where it touches integration.
- Most YouTube comments react to one showcase, not to play; Discord, Telegram, TikTok and Russian-language video
  were not searched.

## Principle: what stays ours, what belongs to the pack

Ours, because it is the phenomenon or tied directly to it:
- Weapons, launch and targeting (designator, fixed launcher, spotting rules), flight, air defense (SAM).
- Blast physics, crater, collapse, fires at our sources, debris; the nuke with flash, wave, cloud, ruins, fallout,
  radiation dose and sickness; blackout of the grid we knock out; early warning and sirens.
- The crafting of our own items, and the Geiger counter that reads our radiation.

The pack's, through other mods:
- Bunkers and doors (vanilla, Create, building mods; our `incoming:penetration` data map makes their materials
  count), radios and voice (Simple Voice Chat and its addons), teams and factions (vanilla teams, FTB Teams, Open
  Parties and Claims), claims, economy and shops, quests (FTB Quests and others), ranks and permissions (LuckPerms),
  hazmat suits and gas masks (Mekanism and others), block logging, computers (CC:Tweaked), guns and vehicles (Superb
  Warfare, TACZ, Create Big Cannons).

Rules for every item (AGENTS.md "Mod boundaries" and concept): loader channels first (NeoForge events, tags, data
maps, PermissionAPI, vanilla advancements and statistics); a mod-specific call only in an optional `compat/` module
that loads with that mod; a mixin only where no open way exists; settings stay causes, not consequences; nothing returns a damage or
crater multiplier. Events are posted only on the server thread, never from worker phases. Persisted fields get old-save defaults.

How the popular mods do it (from their 1.21.1 source unless noted): Create Big Cannons keeps munition and block-armor
numbers in datapacks and posts a cancellable per-block projectile damage check; Superb Warfare, TACZ and Ballistix
post their own shot, hit and blast events, and Superb Warfare exposes weapon data to KubeJS and Jade; Mekanism
exposes radiation shielding as an item capability any armor can provide, and computer methods for CC:Tweaked; Create,
Immersive Engineering and Mekanism drive their blocks from CC:Tweaked and redstone; HBM's Nuclear Tech (Forge 1.7.10
original) lets other mods' missiles appear on its radar. None of them ships its own claims, teams or economy.

## Built
A1 order and round events (#741), A2 command results, `status`, `tag` (#744), A3 advancements and statistics (#746), A4 redstone from the SAM and the substation (#747),
B1 permission nodes behind one policy (#745), B2 claim protection for every path that changes blocks (#752), B3 owner identity (#754), B4 world rules by command (#748),
B5 sides from party mods (#757), C1 radiation shielding, Mekanism (#755), C2 common tags in recipes and C3 the Geiger counter's recipe (#749), D1 CC:Tweaked and D2 Jade (#756),
E the Almighty note (#750), a Create Display Link source (#764), launch from Create Aeronautics craft (#763).

## Later, with care
Cost: S up to a day with tests, M a few days, L a week or more.

- **Component items for progression (M, player-visible):** guidance unit, rocket motor, warhead core as
  intermediate items used by several recipes, so a pack gates all guided weapons by changing one recipe (Create
  sequenced assembly, Mekanism, Immersive Engineering). Changes existing recipes for current players.
- **Blackout of modded lamps (M):** an opt-in, reversible state pairing (lit state ↔ dark state) validated for
  property preservation, save and load and data reload; the 19 twins stay. Only lamps whose mechanics survive the
  pairing.
- **Foreign air-defense targets (L):** an entity tag is only eligibility; each supported family (for example Superb
  Warfare drones and missiles, in optional compat) needs discovery in ready chunks, owner and side, kinematics,
  signature and a hit contract. Create Aeronautics craft are Sable sub-levels, not entities, and stay out.
- **Data-driven munition variants (L):** a separate design decision under the real-product rules: weapon numbers
  live in `WeaponSpec`, client ids follow `WeaponType` ordinals, real weapons keep real specs.
- **KubeJS event group (S):** named `IncomingEvents.*`; `NativeEvents` already works without it.

## We do not do

- **Bunkers, shelters, blast doors:** building mods and Create make them; the penetration data map makes their
  materials count against our weapons.
- **Radios, alert networks, voice:** Simple Voice Chat and its addons; we give redstone, events and a computer API.
- **Teams, factions, parties, claims:** vanilla teams, FTB Teams, OPAC, FTB Chunks; we read their answers.
- **Economy, shops, munition prices:** economy mods and scripts through `StrikeOrderEvent.Request`.
- **Our own quests or progression trees:** quest mods use our advancements and statistics.
- **Hazmat suits, gas masks, medicine:** armor and medical mods through the shielding data map.
- **Cooldown and cost sliders, per-weapon limits in config:** permission nodes and the order event cover them for
  those who want them, without new settings.
- **Damage or crater multipliers, "game-size" blasts:** real charges by design (AGENTS.md concept); a pack that wants
  different results changes block data (penetration, nuclear classes), which is a cause.
- **HBM-style production chains:** component items (later) let a pack plug us into its own chains instead.
- **Code for specific mods in the main code:** only optional `compat/` modules: a public API where there is one, else a narrow mixin.

## Sources

Player feedback:
- CurseForge comments: https://www.curseforge.com/minecraft/mc-mods/incoming/comments
- Review video: https://www.youtube.com/watch?v=WSElk2YKfUU
- GitHub issue #656: https://github.com/zentixua/incoming/issues/656

Other mods' interop (source on GitHub):
- Create (`api/registry/CreateRegistries.java`, `compat/computercraft/`): https://github.com/Creators-of-Create/Create
- Create Big Cannons (`munition_properties`, `block_armor`, per-block `ProjectileDamageEvent`):
  https://github.com/Cannoneers-of-Create/CreateBigCannons
- Superb Warfare (`api/event/`, `compat/kubejs/`, `compat/jade/`): https://github.com/Mercurows/SuperbWarfare
- TACZ (`api/event/common/`, gun packs): https://github.com/MCModderAnchor/TACZ
- Ballistix (`api/event/BlastEvent`, `api/missile/MissileManager`): https://github.com/aurilisdev/Ballistix
- Mekanism (`RADIATION_SHIELDING` capability, `IRadiationShielding`): https://github.com/mekanism/Mekanism
- Immersive Engineering (`api/wires/redstone/`, `cctweaked/`): https://github.com/BluSunrize/ImmersiveEngineering
- HBM's Nuclear Tech, Forge 1.7.10 original (`IRadarDetectableNT`, `HazmatRegistry`):
  https://github.com/HbmMods/Hbm-s-Nuclear-Tech-GIT
- CC:Tweaked (`PeripheralCapability`, `ComputerCraftAPI`, `LuaFunction`): https://github.com/cc-tweaked/CC-Tweaked
- KubeJS, branch 2101 (`NativeEvents`, `EventGroup`): https://github.com/KubeJS-Mods/KubeJS
- Jade (`IWailaPlugin`, `IServerDataProvider`): https://github.com/Snownee/Jade
- Open Parties and Claims, branch 1.21 (`ChunkProtection.onExplosionDetonate`, `IPartyManagerAPI`):
  https://github.com/thexaero/open-parties-and-claims
- FTB Chunks (`explosionDetonate`, `canExplosionsDamageTerrain`): https://github.com/FTBTeam/FTB-Chunks
- FTB Teams (`TeamManager`): https://github.com/FTBTeam/FTB-Teams
- FTB Quests (advancement and stat tasks, command reward): https://github.com/FTBTeam/FTB-Quests
- FTB Ranks (NeoForge entry point without a permission handler): https://github.com/FTBTeam/FTB-Ranks
- NeoForge (`PermissionAPI`, `DataMapType`, `ExplosionEvent`): https://github.com/neoforged/NeoForge
- LuckPerms NeoForge permission handler: https://github.com/LuckPerms/LuckPerms
- Almighty (rules on game-bus events, notes, feed): https://github.com/zentixua/almighty
