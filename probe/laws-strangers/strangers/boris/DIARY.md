# Diary

## 5. Proper Weather
- `Gift.put(substance, kg)`: no list of substance names, and an unknown word throws. I guessed "water" and "snow". Block ids would be the other reading.
- `put`: "else falls and lies". I took it that rain given high in the air falls, lands on the first roof or ground and is carried by "wind" on the way. Nothing says that wind moves falling matter, or that anything falls from 100 m.
- `Gift.at`: "evenly into the blocks whose middles lie in a ball". A rain cell is flat and a ball is not, so I lay a grid of small balls high in the sky.
- `Rule`: "what holds in a ball is (the world's own + all additions)". I first read a wind rule as weather outdoors. It covers every block in the ball, indoors too. Nothing says walls shelter from it. I trust that they do.
- `Reading` "lies/<substance>": "kg on the block". I read this at the block under the water or snow, not at the air above it.
- `Deed` has no getter for its gift or rule, so after a restart I end every old deed of mine and start again.
- Looked for and did not find: rain as a thing, a front, evaporation, mud.

## 7. Spellweather
- `Gift.heat`: "below 0 cools. At once it is a blast". I do not know what a large negative heat at once does, so every cold spell is spread with `over` or `steady`.
- `heat`: "into the air and the matter there". The split is not said, so I cannot work out how much of my cold freezes water. I budget 2 times the latent heat of one block of water (334 MJ).
- Freezing, thawing and growth from the hit point: no sentence promises that water turns to ice. I assume matter does. A ball fills evenly, so I grow the path by saying new balls one after another.
- `Rule.at` on a creature frame: "a ball about it lies in the world ... and holds for all in it". A radius would lighten the floor too. I use radius 0 and hope "the one its middle is in" means the creature and its air block.
- `times("density", ...)`: I assume lower density means less weight. On a boulder still joined to the ground I also have to weaken "shear" or the push does nothing.
- "its rules do not hold for them" (`spares`): used so that a caster's own stream does not freeze the caster.
- Looked for and did not find: a rule for warmth (so that frost would not melt), and any way to ask where two streams are or whether they meet.

## 13. Salt and Tide
- There is no way to say "the sea stands at this level". `put` adds or takes loose water, and "blocks are never dug by it". I could not tell whether the sea's own water is loose, or whether what I take would be refilled from next door.
- So the mod places and removes water blocks itself and calls `touched`: "The caller has changed blocks in this box ... by himself". This is the clearest sentence in the library.
- `Reading` "pressure ... standing water's by its depth included": used for leaks. I take it that it is read in the water block next to the door.
- `Reading` "kg/<substance>" is "in a cubic metre of air", so it does not tell me whether a boat sits in water. I compare `text("matter")` with "water", a guessed name.
- "bears/iron: of one substance only": I use "bears/sand", again a guessed name.
- Looked for and did not find: water level, waves, flow rate through an opening, work done by flowing water.

## 18. Bell Valley
- "what is heard is the pressure that arrives": I first took this to mean that the library does sound. It is about blasts made by `heat`. There is no word for a sound with a pitch, and `push` or `heat` would give a bang, not a note. The sound side of this mod is therefore its own.
- `hear`: the name means an ear on changes, not sound. I misread it at first glance.
- What the library does give: "warmth" (speed of sound, and a warm layer above cold ground), "wind" (carrying), "matter" and "lies/snow" (how the ground soaks sound up). Substance names such as "bronze" or "leaves" are guesses.
- Looked for and did not find: sound, pitch, echo, the path between two points (no ray of any kind), the density of a substance for the bell's pitch.


## Found on re-reading
- Proper Weather: my first rain front was one row of 3 m balls. It would have rained for under a second in thin stripes, because a gift's ball is where the water starts, not an area of weather. Now 64 balls of 9 m radius that linger over the base. Still open: wind drift over a 128 m fall may carry the rain well away from where I aim it.
- Spellweather: I first ended all old deeds at start, which also ended the rules of a marked place. `deeds` does not tell a rule from a gift. Now nothing is ended. The mark's steady cold stays asleep after a restart.
- `over(double seconds)` on `Gift`: "Of over and steady the last said holds". `push` with neither is a single impulse; I used that for shoves.
