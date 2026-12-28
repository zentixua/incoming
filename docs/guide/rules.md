# Strike rules

English · [Русский](ru/rules.md)

By default the designator works for every player, and nuclear weapons only for operators and the host of a single-player or LAN world ([nuclear strike](nuke.md)). A server with a permission mod can set these rights per player, group and weapon ([permissions](packs.md#permissions)).

## Spotting

Places, mobs and players of your side can always be struck. **Another player** and **any aircraft**, your own too, can be
struck only if you or your team have spotted them: with your own eyes or through the camera of your projectile.

- If you see the target now, the strike goes at it. If it was seen within the last 30 seconds, the strike goes to the
  place where it was seen.
- The designator refuses a target nobody has spotted and says that the player has not been spotted.
- A team shares its sight: once one member spots someone, anyone on the team can strike.
- If you hide behind a wall or go over the horizon, the other side loses you after 30 seconds.

Your team is a vanilla team that an operator sets up (`/team add <name>`, then `/team join <name> <players>`), or your
party in FTB Teams or Open Parties and Claims if the server has one of them ([sides](packs.md#sides)). Without a team,
your own side is you alone.

## Moving targets

Only the Shaheds and the Lancet follow a moving target, and only while you keep it in frame in their
[camera](camera.md). Other weapons hit where the target was at launch.

## Limits

Up to 30 rounds in a salvo, spread up to 150 blocks, binoculars lock onto targets up to 400 blocks, the map up to 10,000 blocks. These
are defaults that the world owner can change in the [world settings](settings.md#world-settings), the salvo and the spread also with [`/incoming rule`](commands.md#world-rules). How many strikes you can make is limited by your munitions.
