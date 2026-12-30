# Strike Designator

English · [Русский](ru/designator.md)

The designator aims and launches every strike: from its binoculars or from the [map](map.md).
Shift+RMB with the designator in hand opens the map; the first time you hold a designator, a hint in the corner of the
screen says so.

## Crafting

Recipe: redstone dust on top; iron ingot, spyglass and iron ingot in the middle row; compass at the bottom.

![Strike Designator recipe](img/recipe-strike_designator.png)

Ingredients: 1 redstone dust, 2 iron ingots, 1 spyglass and 1 compass. Makes 1 designator. The recipe appears in the
recipe book once you carry any of its ingredients.

In Creative mode the designator is in the Incoming tab. If the world owner has limited the designator to operators, it
does not fire for other players.

## Binoculars

![Binoculars: the reticle, the weapons and the launch key](img/scope.jpg)

Hold RMB to look through the binoculars. The distance stands under the reticle, the weapons at the bottom, with what
will fly and when it lands above them. When the reticle locks onto a mob, a player or an aircraft, the designator beeps.

| Action | Key |
|---|---|
| weapon | mouse wheel |
| launch | LMB |
| how many | Shift+wheel |
| how widely to spread them | Ctrl+wheel |
| nuclear yield | Shift+wheel |
| nuclear burst on the ground or in the air | Ctrl+wheel |
| launch a nuclear strike | hold LMB for three seconds |

The red circle on the ground is where a salvo can land. It lies on the ground itself, under trees and wires, and on distant land drawn by Voxy or Distant Horizons too. For a nuclear strike a small map in the corner shows how far it
reaches and whether it reaches you.

The binoculars lock onto mobs, players, aircraft and blocks up to 400 blocks away; the world owner can [set](settings.md#world-settings) from 32 to 1024. Farther out they mark the ground you
see, as far as the air lets you make it out: 20 km in clear weather, 5 km in rain, 1 km in a thunderstorm, and no farther
than the map reaches. Past your render distance this needs distant terrain from Voxy, Distant Horizons or LOD Server
Support; without one, use [the map](map.md).

The map and the binoculars share the weapon, count, spread and nuclear settings: what you set on one, the other launches. The
route and the launch site work only for launches from the map.

## Projectiles on screen

While your projectiles are in flight, the top left corner shows them by weapon: how many, the time to the first impact
and how far along the way each one is. In the world a yellow frame marks every projectile and a red one its target. A
frame stays on a moving player or mob and grows with it when you zoom in.

The time to impact counts the turns along the route and the turn back to a target too close to dive on, so a missile
launched away from its target or sent through a sharp waypoint shows its real flight time.

![A Shahed salvo: the flight list in the top left](img/hud.jpg)

## Call off

The **Call off** button under the flight list on the map calls off **your** strikes: projectiles self-destruct in the air without exploding, the
B-2 turns away, and unfired rounds of a salvo return to your inventory. An ICBM still in
[preparation](nuke.md#how-to-launch) stays on the ground and is returned too. A nuclear strike under way, Grad rockets in flight and a
dropped bomb still hit.
