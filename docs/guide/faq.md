# FAQ and troubleshooting

English · [Русский](ru/faq.md)

## What a message means

| Message | What to do |
|---|---|
| "Not enough munitions…" | craft more or make the salvo smaller ([munitions](munitions.md)) |
| "… is out of sight…" | find them with your own eyes or a projectile camera, or have your team spot them ([spotting](rules.md#spotting)) |
| "No room for a launcher…" | the projectile comes in from afar; to watch the launch, move to open ground |
| "Launch failed: the world near the target is not loaded" | the munition was returned; try again |
| "No target found" | nothing is under the reticle, or the ground there is too far to make out: strike from the map |
| "… cannot fly this route…" | remove or move route points |
| "Only operators can use the designator here…" | the world owner set it up that way (Settings → World → Remote for all) |
| "Nothing under the crosshair…" | aim the binoculars at the ground, a block, a mob or an aircraft |
| "Nuclear strikes: operators and the world host only…", "Nuclear weapons are off…", "… is above this world's limit…" | the world owner decides in Settings → Nuclear; in your own single-player world that is you ([nuclear strike](nuke.md)) |
| "Too many strikes at once…" | the world owner set a limit: wait for impacts or [call yours off](designator.md#call-off) |
| "Target given to launchers…" | [launchers](launcher.md#target) are linked to the designator and fire on a redstone signal; unlink them with RMB to make it fire by itself |
| "Incoming: the smoke and dust of strikes and nuclear clouds are not drawn: your graphics driver has no OpenGL 4.3…" | the smoke and dust of every strike and of its fires, the mushroom cloud, the dust of the nuclear wave and the pieces of the houses it breaks need OpenGL 4.3, the flames on burning blocks need 4.4 (below it you see the game's own fire); the rest is drawn, and the strike itself is the same; install the newest driver of your graphics card. On Linux an NVIDIA card run by the open driver nouveau gets this message too, whatever OpenGL it has: that driver cannot carry them, NVIDIA's own can where the card has OpenGL 4.3 |
| "Incoming: the smoke and dust of strikes and nuclear clouds are not drawn for now…" | one frame of them took your graphics card over a second; they come back by themselves once the game has run smoothly for a while. The rest is drawn, and the strike itself is the same. If it happens again, set "Quality" lower and update the graphics driver |
| "Incoming: the smoke and dust of strikes and nuclear clouds are not drawn until you restart the game…", "Incoming: the smoke and dust of strikes and nuclear clouds failed…" | your graphics card stalled on them for the third time, or an error stopped them; the rest is drawn, and the strike itself is the same; update the graphics driver, set "Quality" lower, and [report it](https://github.com/zentixua/incoming/issues) with your log |

## Troubleshooting

**Updating from 3.15.2 to 4.0.0.** The world opens with everything in place except old fallout: it moves once to its new, bent trail, so a safe place can become dangerous. Back it up first all the same: if you go
back to 3.15.2, it still opens, but loses the Shahed-238 and Kh-101 items, the scorch marks, the cracks and the fires still burning.

**A server will not let you in: different mod versions.** Download the same jar the server has from the
[Releases](https://github.com/zentixua/incoming/releases) list: choose the exact version used by the server.
The latest release is for updating the server and all clients together.

**The map is empty far away.** Far terrain needs LOD Server Support on the server and your client, Voxy, or Distant
Horizons; without them only loaded chunks are shown. Voxy shows only what you have seen: in single-player run
`/voxy import current` once. You can still strike there. Installed LOD Server Support before this
version? Run `/lss clearcache` once on that server.

**No sound from the mod.** Check the Ambient/Environment slider.

**The game stutters during a strike.** If only the picture stutters, lower "Quality"
or try without shaders. If mobs and redstone slow down for everyone, reduce simultaneous strikes, especially in
unexplored areas. The owner can also adjust [world settings](settings.md#world-settings); slower destruction gives
the rest of the game more time. Memory needs depend on your modpack.

**A launcher or SAM does not fire.** RMB on it with an empty hand shows why. A SAM needs open sky, missiles on its rails and
a player nearby; it does not shoot down its own side's projectiles, ICBMs or Grad rockets.

**The camera says "Nothing in flight".** The camera shows only your own projectiles that are already launched.

**A strike hit your own base.** A blast hurts everyone: check the target on the map before launching. A target
set on yourself is the place where you stand.

**How do I get rid of the smoke?** The host or an operator runs `/clearsmoke`: all smoke and dust goes at once, for
everyone, and nothing else changes. To end a nuclear blast's fallout and firestorm as well, run `/incoming clear`
([what it ends](nuke.md#ending-the-aftermath)). The smoke of an ordinary strike comes from fuel burning in the crater
or from a knocked-out substation's oil, and stops by itself when it burns out: about 2.5 minutes after a Shahed-136, nearly 5 after a Shahed-238, about
a quarter of an hour after a cruise missile ([burning craters](weapons.md#what-a-blast-looks-like)).

**How do I put out the fires?** The host or an operator runs `/clearfire`: everything that burns goes out within moments,
in places that are not loaded too. Burnt blocks do not come back. Smoke already in the air stays; run `/clearsmoke` after it.

**The crater fire won't go out.** It is the fuel left in the crater; it burns out by itself in the time given
above. Neither rain nor punching it out helps:
burning fuel lights again. Pour water over it or place a block on it, and that part goes out for good. `/incoming clear`
does not put it out. What it has set alight burns on by itself, a house whole in a few minutes, and water puts it out
([what a blast does](weapons.md#what-a-blast-does)).

**Why do blasts break so little?** Each weapon carries the charge of the real one, and a block is a metre. A Shahed
(50 kg of TNT) leaves a crater in soil about 5 m across and brings down brick walls within about 6 m; a Tomahawk (about 150 kg) within about 8 m; a Grad rocket (6.4 kg) only makes a hole in one, so trees next to it can stay standing. What the
blast leaves without support then falls: a missile in a ground-floor flat can bring down the storeys above it. Smoke and
dust reach much farther than the damage, as in real footage. There is no setting to make conventional weapons
stronger ([the real weapons](weapons.md#the-real-weapons), [what a blast does](weapons.md#what-a-blast-does)). The default 15 kt nuke brings down most houses out to about 1.1 km, and weak wooden walls farther still.

**Nuke too big or too small for my world?** Choose the yield on the map, from 1 kt up to the world's limit
(100 kt by default). The world owner can raise the limit up to 1 Mt with `nuclear.max_yield` (at most 1000), or
shrink every nuclear distance: set `scale.scale_preset` to `CUSTOM` and lower `nuclear.effects_scale` (1.0 is true to
life; at 0.1 a 15 kt blast brings down houses out to about 110 m). Settings open with the button in the lower left corner of the map
or under Mods → Incoming → Config; world settings can be changed there in a single-player world
not opened to LAN, otherwise in `incoming-server.toml` ([world settings](settings.md#world-settings)).
