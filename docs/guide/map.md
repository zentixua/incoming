# Targeting map

English · [Русский](ru/map.md)

The map is where you order a strike: what to launch, how many and where. It reaches any place up to 10,000 blocks away:
behind a hill, in the next town. Open it with `,` or with Shift+RMB while holding the [designator](designator.md).

![Map: weapons on the left, the target and the route, the order on the right](img/map.png)

1. Pick a weapon on the left (or with keys `1`–`8`).
2. Click the target: a place, a player or an aircraft nearby. Click yourself to strike around you, and step away.
3. On the right set how many to launch and how widely to spread them, up to 30 rounds over up to 150 blocks from the
   center. The Tomahawk and the B-2 can carry a [nuclear warhead](nuke.md#how-to-launch).
4. **Launch.** The panel shows how long the flight takes; for an ICBM, its [preparation](nuke.md#how-to-launch) too. If something is missing, a red line above the button says what.

| Action | Key |
|---|---|
| pick the target | LMB |
| menu of a place: strike, route point, launch from here | RMB |
| pan / zoom | drag with LMB / mouse wheel |
| back to your position | Space |
| add a route point (up to five) | Shift+LMB |
| move / remove a point | drag the point / RMB on it |
| pick a launch site (operators and the host) | Ctrl+LMB |
| move / remove the launch site | drag its mark / RMB on it |
| launch | Enter or **Launch** |
| call off your strikes that fly or have not left yet, except Grad rockets in flight, a dropped bomb and nuclear strikes; of those only an ICBM in preparation | **Call off** under the flight list, or RMB menu |
| close | Esc or `,` |

The map shows your projectiles in flight, your teammates, and other players where they were last
[spotted](rules.md#spotting). In Survival the panel shows how many rounds you have beside how many you want. The button in
the lower left corner opens the [settings](settings.md).

## Route

The Shaheds, the Tomahawk, the Kh-101, the Lancet and the B-2 fly through route points: around a SAM, or to come in from the side you
choose. The panel shows the flight time; point at the target for the route length. A route that is too long turns red and cannot be
launched. Without points the projectile picks its own path. A salvo flies the route as a wave, each round in its own
lane beside it ([how they fly](weapons.md#how-they-fly)). The B-2 finishes its points before lining up a straight bomb run; a point close to the target can require another approach. Routes reach up to 30 km (Lancet: 15 km, Kh-101: 60 km). Grad and ICBM trajectories are ballistic and do not take route points.

## Launch site

An operator or the world host can choose where the projectiles take off: Ctrl+LMB on the map, or RMB and
**Launch from here**. A mark appears there. On launch, a launcher sets up at that spot, turns toward the target (or the first
route point) and stays until [calling off](designator.md#call-off); the next strikes with the same weapon from that spot use it
again. If that area is not loaded, the server loads it first, and the strike fires once it is ready (usually within
seconds; after 30 s the projectiles take off from the spot without a launcher). If the spot itself is no place for a
launcher (water, forest, a slope, a roof over it, or a blocked launch sector), the crew drives to the nearest place
that is (level, firm, open sky, clear sector) within about 100 blocks of the mark: a clearing, a road, the shore. Only
if there is none, the projectiles take off from the spot without one. A launch far away is seen from where you stand. The route starts at the launch site. The B-2
and the Kh-101 come in from that side (or follow their route points); the ICBM boosts from the selected site after its area loads. Without a selected site, the ICBM still lifts off behind the launching player. RMB on the mark removes the launch site, and
strikes launch as usual again.

The launch site works like the route: it applies to strikes on a place picked on the map,
and it stays for the next ones. It must be within 10,000 blocks of you. A designator with
[linked launchers](launcher.md) does not use it: they launch from where they stand.

## If the map is empty

Far terrain comes from [LOD Server Support](https://modrinth.com/mod/lod-server-support) when it is on both the server
and your client (the same terrain Voxy draws), otherwise from Voxy's own LOD, otherwise from Distant Horizons. With
none of them, the map shows only loaded chunks, but you can still strike a blank spot. LOD Server Support does not run
in single-player (a world opened to LAN runs it for the host and the friends who have it), so there it is Voxy or
Distant Horizons. Voxy keeps only what you have seen; in single-player `/voxy import current` fills it from the
whole save once. Zoomed out, and for sight lines far away, Incoming reads Voxy's coarse levels: heights there are
right to within 8 blocks, and water shallower than a cell may show as its bed. If you installed LOD Server Support before this version of Incoming, run
`/lss clearcache` once on that server: LOD Server Support only sends terrain it has not sent before. The map does not
work in the Nether.
