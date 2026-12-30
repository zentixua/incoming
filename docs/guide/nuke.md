# Nuclear strike

English · [Русский](ru/nuke.md)

A nuclear warhead of 1 kt to 1 Mt on an ICBM, a Tomahawk or a B-2 bomb: flash, mushroom cloud, blast wave, fires, and
with a ground burst a crater and a fallout trail. By default, one block represents one meter and the distant wave is slowed so you can see it coming.
Distances below assume full radii.
See [Not physical](not-physical.md) and [world settings](settings.md#world-settings).

In an alarm, get under thick ground, avoid windows and do not look at the fireball. After a ground burst, leave the
fallout trail or stay under cover; water washes the dust of black rain off you. [Survival and radiation](#how-to-survive)
come first; [what happens](#what-happens) describes the strike.

## How to launch

By default operators and the host of a single-player or LAN world can, cheats on or off.

1. You need an ICBM item, or a Tomahawk or bomb plus a Nuclear Warhead ([recipes](munitions.md#recipes)).
2. On the [map](map.md) pick the ICBM, or the Tomahawk or the B-2 with **Warhead: nuclear**. Set the yield from 1 kt up to
   the world's limit (`nuclear.max_yield`, 100 kt by default, at most 1 Mt); for the ICBM and the Tomahawk, a burst on the
   ground (the default, with a crater and a fallout trail) or in the air (wider destruction). The bomb explodes
   underground.
3. Pick the target. The map shows at once what the strike will do there.
4. Hold **Hold to launch** for three seconds, or hold Enter. In the binoculars hold LMB. Let go earlier, and nothing is
   launched or spent.

![Map with a nuclear strike: how far it reaches and where the fallout goes](img/remote-nuke.png)

What the map shows before a launch:

- the fireball in red, at its second light maximum; it can grow a little afterwards;
- white rings: houses fall (5 psi), burns on bare skin in the present weather, windows break. Hover over the target for
  the 1 psi distance;
- the fallout trail of a ground burst in the wind there will be by then: where staying outdoors kills in an hour, in a
  day, and where it makes you ill;
- by your own mark, how far you are and whether you will be hit.

These are estimates over flat ground: terrain, shelter, clothing and materials change the result.

After a burst the map shows its trace: the ring of the blast wave running along the ground while it still does damage,
and the fallout as it settles. By your mark stand the seconds until the wave reaches you, or the minutes until the fallout
does.

The strike goes where you aimed when you started holding. If the designator is set above the world's limit, the panel lowers the
yield to it. If nuclear weapons are off, the panel says so and does not launch.

Existing worlds need no config edit: burst mode is not stored in `incoming-server.toml`. Older versions normally
omitted AIR from saved designator settings because it was the default, so those designators switch to GROUND after
updating, even if you selected AIR with the button. A saved `air_burst=true` field still keeps AIR. You can select air burst again on the map before launching. ICBMs already scheduled keep their burst mode.

**Launch preparation.** A powerful ICBM does not leave at once. Up to 15 kt it lifts off right away; 100 kt takes a
minute and a half of preparation, 1 Mt a little over three minutes. The *Preparation* slider on the map sets your own
time, from none to an hour; the time to the burst beside the launch button counts it in. In a command it is `prep <seconds>`.
The flight list counts down to lift-off, vapour drifts over the launch site, and a horn sounds there for the last ten seconds.
Until lift-off, **Call off** on the map cancels the launch and returns the missile. Nobody else is warned before
lift-off, and the flight after it is as long as ever, so the target has the same time to take cover. The ruins of the
loaded area are worked out from the moment of the order, or from ten minutes before the burst if it is further off: the longer they have,
the smoother the burst.

The ICBM lifts off at the launch site selected on the [map](map.md#launch-site), or behind you if none is selected. Its first stage burns for a minute: the flame and white trail climb into the sky,
leaning toward the target, until the stage burns out about 20 km up. By default, the strike follows 90 seconds after
launch; a shorter flight time shortens both the climb and the fall.
Only the warhead comes back down. For the last 30 seconds it falls steeply out of the sky in the direction of the
launch, as bright as a large meteor: the air in front of it turns to glowing plasma. At night it lights the ground
and leaves a long orange-white trail; by day it is a bright point with a short tail. Clouds, haze and terrain can
hide it. It is faster than sound, so you hear nothing before the burst. The flight-speed scale also controls the
approach.

If the world owner has allowed nuclear weapons for everyone, a player without operator rights needs a second key
whenever someone else is online: another player within 16 blocks presses `.` within 30 seconds. A bar at the top of the screen shows both of you the time left. With `world.early_warning = true`, every player is told
about such a launch. With it off, the second-key request still goes to nearby players who can authorize it; there is no automatic launch notice or target alarm. Once ordered, the ordinary launching player cannot recall the nuclear strike, even while it waits for a second key, except an ICBM still in preparation; an operator or the host can
abort it with `/incoming clear`. The non-operator ICBM still flies for at least 90 seconds, and a Tomahawk or B-2
with a nuclear warhead still waits 90 seconds before launch, even with early warning off. The owner keeps their countdown and launch confirmations.

## How to survive

- **Get underground.** A thick mass of natural ground shelters a closed bunker or cave from the wave, and earth
  stops light and attenuates radiation. A roof of one or two blocks over a room caves in close to the burst, be it
  wood, stone or iron (obsidian and netherite blocks hold); four blocks and more hold. An exposed natural ridge, overhang or wall up to three blocks thick can break
  too, and narrow natural pillars can topple.
  A block of stone cuts the radiation of the burst about a hundredfold, a block of earth about thirtyfold. A trench
  or a wall stops what comes straight from the fireball, but not the part
  the air scatters down from the sky.
- **Keep away from walls and windows.** The wave hurts mostly by throwing you against something hard and with glass
  from windows between you and the burst. A wall right behind you reflects the wave and at least doubles the pressure
  on your lungs. A house that collapses buries those inside: dig yourself out before you suffocate.
- **You hear the wave as it passes.** It comes at its own speed, after the flash and after the ground (below): then one heavy blow, the push of
  air with grit in it and a long fall, with the wind behind it. Far away it is one dull push that rolls away for seconds.
- **The ground comes first.** A burst on the ground sends a push through it faster than sound goes through the air: a dull thud under your feet, under a second after the flash at 1.5 km,
  about three at 5.5 km. Then a low rumble grows as the wave nears; close in, panes, doors and flower pots of the houses round you rattle. The view trembles a little, dust trickles from roofs and ledges, and pebbles hop. How strong it is follows the style (`ground_tremor`), and in the air you feel none of it. Just before the wave it holds its breath.
- **In a mine only the ground is heard.** Neither the blow nor the wind of the wave comes down there: a push from below (if the burst touched the ground), grit pattering from a ceiling of earth or rock, a second
  and heavier push as the wave passes overhead, and the last crumbs. Near a cave mouth the wave is heard the weaker, the farther you stand from daylight.
- **You feel the front.** The moment the wave reaches you the view is thrown aside for less than a second, what you hold swings
  after it, and the wind leans you over. Your aim does not move. At 100 kt and 5.5 km it is a hard jolt, at 15 kt and 12 km a light
  shiver. Grass and leaves around you tear off and fly past. From about 1.5 psi the picture also blurs, loses colour and darkens at the
  edges for one to three seconds. Camera shake and Concussion on screen in the [settings](settings.md#your-settings) weaken this or turn it
  off; the gentle style has neither the jolt nor the blur. Sealed underground the wave neither jolts, stuns nor deafens you.
- **The wave deafens.** At 15 kt it reaches your ears out to about 4 km. Close in they block at once, as if water got into them: the
  world goes dull and distant, only low thuds stay, and within about 2 km a quiet ringing rises in a second or two and fades in about half
  a minute. Hearing comes back over about half a minute, high sounds last. A slight dullness stays for game hours: up to 16
  beyond 1.5 km, two game days at 1 km. From 5 psi (about 1.1 km) eardrums can tear, and the slight dullness lasts 4–8 game weeks.
  Death restores your hearing; logging out and back in does not.
- **Do not look at the fireball.** Its light reaches only those who can see it, under open sky or through a window, and
  burns the side of the body that faces it.
- **Burns** depend on the yield: the pulse of a bigger burst is longer, and skin takes more of it. At 15 kt in clear weather
  a ground burst reddens bare skin out to about 2.5 km, blisters it out to 1.9 km and burns it through out to 1.5 km; a cotton
  shirt catches fire out to 1.2 km. An air burst reaches about a third farther: 3.4, 2.5, 2.0 and 1.5 km. Clothes shield you only until they catch fire: burning clothes burn the skin beneath
  them, so where a shirt catches fire a dressed player is burned over the whole side facing the fireball, like an animal.
  Farther out, only the face and arms burn. Iron armour stops the light; leather catches fire later than a shirt.
  Burns take a share of your health and keep it until they heal: two game weeks for blisters, five for deep burns.
  Deep burns over a quarter of the body, or blisters over 30 % of it, bring shock: you die within 12 game hours. Where
  your clothes catch fire, that is shock; beyond, the flash burns a dressed player far less. Milk and potions do not
  heal burns.
- **If you see a flash in the distance**, you have seconds before the wave arrives: get behind a slope, into a
  basement, into a pit.
- **The flash blinds.** It dazzles everyone who sees the fireball, and more weakly everyone under the open sky it lights
  up. The view goes white. As it clears, an afterimage of the fireball stays where you saw it: bright at first, then
  orange, then violet, moving with your gaze; smoke and dust hide it. By day the view stays a little pale and washed out; it recovers over
  seconds or minutes. You can always see through it. The closer you are, the longer it lasts, and at night, when
  your eyes have got used to the dark, far longer: at 15 kt about 50 seconds at 3 km by day, several minutes at 10 km at
  night. If you were looking towards the fireball, its image burns a blind spot into your eyes for good, at 15 kt out to
  about 30 km by day and 50 km at night. The spot moves with your gaze and is fainter off to the side; it goes away only
  when you die. Creative mode is dazzled the same way but gets no blind spots; spectator mode only sees the white flash
  and the afterimage. The "Flash brightness" setting weakens the white view, the dazzle, the afterimage and the blind spots alike; at 0 there are none of them.
  A sealed shelter blocks the new flash; windows and cave mouths admit scattered light according to the opening.
  Torches do not let the flash through rock. A fireball partly hidden by hills or trees lights you only by its visible
  part. Entering cover does not erase an acquired afterimage.
- **Your arm comes up by itself.** When a bright flash is in front of you, your character shuts the eyes and shields them with an arm: for about a
  second in the realistic style, until the fireball is revealed in the cinematic one. Then the arm sinks slowly and you look out from under it; the players around you raise an arm too. It is your main arm with
  whatever it holds, now and then, or while you draw a bow, eat or block, the other one if its hand is empty, and it protects from nothing. An attack, a use, another item, a blow or an open screen takes it away at once.
  The style or its own switches turn it off ([settings](settings.md)).
- **Leave the fallout trail, or wait it out indoors.** Fallout lies on everything open to the sky and shines through
  roofs and walls: a block of stone or earth stops nearly all of it, a block of wood about 95%, glass almost nothing,
  and an open doorway lets it in. Dry fallout does not stick to you; black rain does: its dust stays on you and
  irradiates you until you get into water (ordinary rain does not wash it off), otherwise it fades only as slowly as the fallout itself. Fallout lands where the wind carries the cloud, when the cloud gets there: tens of kilometres
  downwind an hour or more after the burst, even after the cloud is too thin to see. The trail is uneven: it bends, because
  the wind blows differently higher up and from place to place, and lies in patches, so one place can be several times more dangerous than
  another at the same distance. On the ground it weakens as the
  world's day runs, by the same law everywhere: seven times older, ten times weaker. It does not vanish on a set day:
  near ground zero of a ground burst it stays measurable for years of game time (15 kt: about a year and a half of play
  in a vanilla world), ever weaker, until `/incoming clear`.
- **Radiation sickness** starts hours later and keeps game time: nausea and vomiting, then days or weeks of feeling
  well, then weeks of weakness, from 2 Gy without natural healing. Whether it kills depends on the dose: below 2 Gy
  almost nobody dies, at 4.5 Gy half, from 10 Gy everyone, and the higher the dose, the sooner (from 50 Gy within a
  game day or two). From 50 Gy it strikes the brain: within minutes you stagger at a quarter of your speed until you
  die. Milk does not cure it. Animals and villagers get the same dose and sickness; the undead do not.

A Geiger Counter in hand clicks and shows the dose rate and your dose. Craft it from copper and iron ingots, redstone
dust, a note block and an electron tube (without Create, a glass bottle; [recipe](munitions.md#recipes)). In creative mode the dose does not build up.

A protective suit from another mod shields you if it declares radiation shielding: Mekanism's hazmat suit does,
and a datapack can give any armor a share ([for pack makers](packs.md#radiation-shielding-incomingradiation_shielding)).
Each piece you wear stops its share of the burst's radiation, of fallout and of black-rain dust; a full Mekanism hazmat
suit stops all of it. It does not lower a dose you already took or remove dust already on you: water washes that off.
The Geiger Counter still shows the dose rate around you; with the suit your dose grows more slowly. Incoming adds no
suit of its own.

## What you hear at the flash

In life a far burst is silent until its wave comes. In the **cinematic** style (the default) you hear it as in a film, as one sound with a beginning and an
end: a heavy blow with the light; a few seconds of near deafness with a thin ringing; then hearing returns as the fireball shows: the ringing sinks, frays
and dissolves, and out of it the roar of the cloud opens, from the lowest sounds up, and dies away over some twenty seconds. If the wave comes while it still sounds, it draws back for half a second, like a breath, and the wave strikes; the
wind, the rain and the voices around you do not. If the wave is far, there is quiet before it. A second burst within minutes brings less of it. The switches are
**Blow at the flash** (`flash_strike`), **Deafness from the flash** (`flash_deafness`) and **Roar of the cloud** (`mushroom_roar`); the ringing also needs
**Hearing damage** (`nuke_tinnitus`). Only you hear it, and it injures nobody. The **realistic** style has none of it. In both, the game's music breaks off at the
flash and stays away for some minutes; a jukebox plays on.

The blow of the wave is the same in every style, and in the open the strongest sound of all: the ground rumbles as it nears, falls quiet for a moment, then one hard, heavy blow,
the push of air with dust and stones in it, and a long fall into the rumble of the mushroom. A larger burst pushes longer. The farther you are, the duller it
is, down to one deep push that rolls away for seconds; from very far its thunder comes back once more. In the **gentle** style, or with
**Hearing damage** off, it is softer, closes no ears and leaves no ringing.

## What happens

The siren warns players near the target. The flash comes first. By day the fireball outshines the
sun: everything facing it is lit white, then golden, the ordinary daylight steps back behind it, and the air around it glows.
Houses, trees, hills, mobs and you yourself cast long shadows away from it, sharp at the foot and softer farther off; through a window its light falls into a room as a patch, and a closed room stays dark.
At 15 kt this light goes out with the fire you see, by about the ninth second. A larger
burst shines for many seconds: your eyes adjust to it, so the land and dust it lights keep their colour and detail
while the daylight sky behind them dims. Then the day returns, and the fireball rises into a mushroom cloud: it breaks into white lumps, dark smoke closes over them, and fire burns on in its folds to about the tenth second at 15 kt. At night the fireball lights the land orange, with the same shadows.
Then the wave reaches the ground around it, breaking buildings and throwing up dust. The sound reaches you with the wave.
With Sodium installed you see houses in the hard-hit zone break into pieces as the wave passes them; through Voxy also far beyond your render distance.
The game prepares this while the missile flies, and the land the flash will burn as well: after a burst without warning mostly the farther houses break into pieces, and the near ones turn into ruins at once, as all of them do without Sodium.
Fires and thick dust can make the area hard to see through long after the strike. The air shimmers above the parts of
the town that burn; over ground that does not burn it stays still. Torches, lanterns and other light
sources light the dust around them and keep lighting the ground under the dust's shadow; with LambDynamicLights, so does
a torch in your hand.

The flash scorches open ground across the zone: grass burns to dirt and charred litter, plants burn, biomes darken.
The light comes from the whole fireball, which is over a kilometre tall at 1 Mt even for a ground burst, so ground
behind a low rise still burns. A wall, house or hill close by (up to about 40 blocks, toward the burst) shades the
ground behind it; terrain farther away does not, so the trace behind distant hills is stronger than in reality.

Green grass, leaves and flowers char, steam and smoke in the flash but do not keep burning, as in real tests. Fire stays
only on dry fuel the light reaches: hay bales, dried kelp blocks, dead bushes, scaffolding,
bookshelves and lecterns, wool, carpets, beds and banners, in the open or indoors
behind glass. Wood does not catch from the flash. Where the climate is dry (desert, savanna, badlands), the grass is
dry and burns as a field. The blast wave blows out some of these fires: none below 2 psi, half above 5 psi. What still
burns spreads by itself: a wool carpet behind a window sets the wooden house on fire, the house burns down in minutes and
may light the one next to it, close by or downwind. Rooms on fire fill with smoke from the ceiling down, water puts the fire out. A city
burns from the fires lit through its windows; open green country around it does not.
The wave sweeps away any remaining wisps of smoke from flash-heated surfaces as it reaches them.

With the default ground burst, the dust column joins the mushroom cap. With an explicitly selected air burst
at the standard burst height, the column is thinner and starts apart from the cloud, with clean air between them, and
comes up to it later.

The cap stands kilometres above the haze, so it keeps the sun longer than the ground. As the sun sets, its light on the
cloud turns golden, then red, and the edge of the earth's shadow climbs the stem and the cap; a large cap stays lit for a
while after sunset on the ground.

Several bursts share one air: their clouds lean with the same wind, meet and merge.

A ground burst leaves a crater and radioactive fallout downwind. A burst over open water raises white spray instead of
dust; a wave that comes off the land carries its dust out over the water. The dust rises where the wave passes, and only
from ground under the open sky: none is torn up inside a closed house, but it blows in through doors and broken walls. Bare earth, sand, fields and forests throw up thick dust, and so does a town where the
wave breaks its houses; bare rock and ice give none.

From afar the wave is a wide, even wall of dark dust; as it nears, it stands along the whole horizon. At 15 kt it is about 30 m high
1 km from the burst and 20 m at 1.9 km; a larger yield raises it higher. Its face is dark, its crest is lit by the fireball. Billows climb the
face, pass over the crest and stay behind, where an uneven, restless layer of dust lies. The wave goes over hills and round houses, and houses
it is strong enough to break come down as it reaches them. Then it closes over you: on a meadow within some 2.5 km of a 15 kt burst
you see about 10 to 30 metres for the first half minute, on sand less. Over the meadow about half of the dust falls within a minute; after a larger
burst, and over sand, bare earth and towns, it hangs for minutes. The dust moves with the air around it: it rises
over ground the flash has heated, drifts with the wind, spreads, thins and settles. The dust of several bursts shares one
air and adds up; at most eight waves lift dust at once.
In moist air the wave leaves thin rings of mist at several heights round the ball and the stem: behind the front the air expands and cools
below its dew point. They open from the middle, spread and melt within about ten seconds, longer for large yields; how many there are and
how high they stand differ by place and day. In rain a dome of mist joins them.
The wave's dust is dark brown over fields, woods and towns alike, paler over sand and white over snow. As the town burns, the smoke of its fires joins it and drifts away
downwind.
With **Quality** set to OFF, the dust wave and the smoke over the burning town are not drawn; the mushroom cloud stays, at LOW detail. Spray drops near you and dust from breaking buildings remain.
All of them need a graphics card with OpenGL 4.3: without it (macOS has none), and on an NVIDIA card run by the open Linux driver nouveau, they are not drawn at any setting, nor is the dust of breaking buildings, and houses turn into ruins without breaking into pieces. Fires after the strike still show: below OpenGL 4.4, and with nouveau, as the game's own fire on the burning blocks nearest to you.
Burns, radiation and falling debris can still hurt you after the flash, so stay under cover and watch your dose.

Villagers, wandering traders, witches, illagers and piglins who see the fireball stop and throw their arms before their faces.
Some stand and stare at it for a few seconds.
Then the villagers and traders run to the nearest house with a free place, sit low there until the wave has passed and come out one by
one 20–40 seconds later; those with no house in reach run away from the fireball, as animals and most other mobs do.
A villager or a trader who cannot get out of a pen, a pit or a market stall crouches there with its arms over its head until the wave.
If there is time before the wave, one villager runs to the village bell and rings it until the wave comes, for some twenty seconds at most; villagers
outdoors who do not see the fireball itself, and those who hear the bell, hide as well. Your own mobs (tamed, leashed or named) stay where they are. Cries are few and end soon.
Server setting `nuclear.villagers_take_cover`, client settings **Mobs shield their eyes** and **Frightened voices**: each switches its part off.

![A dust wave approaches beneath the mushroom cloud at dusk](../media/blast-wave-dusk-hq.jpg)

Distant Horizons and Voxy can show ruins without you visiting them. ICBM strikes prepare the hardest-hit area during
flight; other nuclear carriers can take longer to update the distant view. Broken windows and fallen trees farther
out appear when you approach. In Voxy, players who missed the strike also need to approach to see its distant ruins.
Incoming keeps a bounded list of recent distant updates and asks the server to refresh terrain overwritten by LOD Server Support. This recovery is best effort; saved world changes remain the durable source of ruins.

The detailed timings, visual behavior and model limits are in the [nuclear effects reference](../dev/nuclear-effects-reference.md).

### Time after the strike

Everything you watch move runs in real time: the flight, the flash, the wave, the mushroom cloud, the smoke and the
first 20 minutes of the fires. The slow consequences then follow your world's day: the town burns and smoulders for about
12 hours, fallout decays, and burns, radiation sickness, hearing and the power grid heal or are repaired. A game hour is
an hour of the world's day:

- in a vanilla world a day lasts 20 minutes, so a game hour passes in 50 seconds and the fires burn out about
  10 minutes after those first 20;
- with a mod that lengthens the day, the same hours take longer, up to real hours;
- with the day cycle stopped (`doDaylightCycle false`, or a mod holding the time) the sun stops, the aftermath does not:
  it keeps the pace the day last ran at, a vanilla day's if it never ran;
- a night everyone in the Overworld sleeps through (in single player, your own sleep) ends the 20 minutes at once and moves
  the strike on by the hours slept: you wake to the town at its age, the fires burning down and the fallout weaker. What
  the strike put into the air is as old as the night makes it: after an ordinary night the dust and the mushroom cloud
  have gone with the wind, and so have the clouds, dust and trails of every other strike, whose crater fires have burnt
  out;
- a night slept through in the first minute after a nuke, while its blast wave is still crossing the land, counts as a
  night you were awake for: you wake to the strike as you left it;
- a night skipped while someone stays awake (an idle or spectating player too) changes nothing in front of them: the
  fires and the rain keep their time, and only what nobody watches change moves on: the fallout on the ground,
  injuries, radiation sickness, hearing and power repairs;
- burns, radiation sickness, hearing and the power in a district heal or are repaired in real time while any strike
  that caused them is in its first minutes: a nuclear blast's 20, a conventional strike's until its cloud has stopped
  rising and any fuel in its crater has burnt out (about 2 to 16 minutes). A body hurt by two blasts close together
  heals in real time until both are over;
- your injuries and hearing change only while you are in the world: logged out, radiation sickness does not progress,
  burns do not heal and hearing does not come back, and you return to them as you left them;
- `/time add` counts like a sleep; `/time set day` at night counts as the night passing while the day runs, and on a
  stopped day only sets the light. Setting an earlier time never turns anything back;
- `/tick freeze` holds the strike's moment like the rest of the world: the flash, wave and clouds stand still while you
  look around, and `/tick step` moves them on.

The town's smoke leaves with the wind in real time: at every moment it carries away as much smoke as the fires make at
that moment, and the smoke drifts downwind and widens for hours, also after the fires are out. Black rain falls from this
smoke where it has drifted to: a place downwind gets about an hour and a half of it with a 24-hour day, and at most about
10 minutes in a vanilla world, where the fires burn down sooner.

An effect never comes before its cause: fallout lands as the cloud passes over, and black rain starts only once the
firestorm has formed, at least 20 real minutes after the burst, and falls only under the drifting smoke, never ahead of
it.

### Ending the aftermath

The host or an operator can end everything nuclear at once with `/incoming clear`. Besides aborting strikes in flight,
it makes the world forget past nuclear blasts: for every player the mushroom cloud, the dust wave and the smoke, the
firestorm and black rain disappear, and fallout stops irradiating. What the blast already did stays: ruins and
scorched ground, blocks that are burning (they burn on by themselves) and the dose players have taken
(`/incoming radiation clear` removes it). Everywhere the blast wave had already reached, the ruins are finished as
without the clear, the fires they start included: the server keeps applying them to saved chunks there,
with nobody near and after a restart, a chunk loaded later still gets them, and an unfinished crater is dug to the end. Mobs,
players and Create Aeronautics craft the wave had already reached still take its hit. Chunks, mobs, players and craft the wave had not
reached yet stay as they were. The clear's message says how many blasts' ruins are still being finished, and
`/incoming status` shows each one's progress. An ordinary player's `/incoming clear` only recalls their own
conventional strikes.

### Saved ruins beyond view distance

After the wave has crossed the ruin zone, the server gradually applies ruins and ground traces to existing chunks
throughout that zone, even without nearby players or a distant-terrain mod. Maps that read the saved world receive
these changes through their normal updates. The pass expands outward from the burst; a large zone takes time to finish.
Concurrency follows spare server time and available memory. Simultaneous strikes share preparation memory across
dimensions; busy preparation can leave distant updates for this background pass. Player-visible ruins take priority.
The pass resumes after a server restart and also catches up retained nuclear strikes from older versions.
`/incoming status` lists every blast whose ruins are still being applied: waiting for its wave to cross the zone,
queued behind another blast, or in progress, with how many of the zone's chunks it has checked once it has counted
them.
