# How the matter is seen

`client/matter/MatterPicture` and `shaders/matter/` (`coords`, `light`, `march`, `resolve`, `shade`, `composite`). It reads the
solver's state and never changes it. The engine: `docs/design/matter-engine.md`.

```java
engine.step(...);                                  // the picture's carried fields go with the step
engine.picture.since(level, seconds);              // each frame: time since the level was solved
engine.picture.shine(sunX, sunY, sunZ, balls);     // after a frame's steps, or when a light changed
engine.picture.draw(view, behind, screen);         // each view; one Screen a view
```
`Screen.picture` is the light to add and the share of the frame kept, or the finished frame when `Behind.world` is given.
`Screen.shadow` is the share of its daylight a world pixel keeps. `Screen.front()` with `front.glsl` gives anyone the matter's
light and transmittance in front of a point (layer quads, probes, glass).

## Detail below the cell
- The cell holds e, its densest neighbourhood m. The share e / m is the chance that a normal threshold is passed
  (`detail.glsl`). Octaves of billows that are drawn are the known part of the threshold; octaves hidden by the cell, the
  pixel or calm are its unknown part and soften the edge. The mean stays e whatever is drawn, so nothing jumps where a level
  or a range begins.
- Billows are round lobes with creases (cell noise, squared distance), 4 octaves in one texture, tiled at 1024, 64 and 4 m:
  the same billow in every level.
- The noise is read where the gas was when its phase began. A sheared lump is a hair within half a second (a ring's shear is 5-10
  per second), so two phases of 0.4 s are renewed in turn and each sample reads one, by its age and stretch. Lives of
  different length side by side do not work: where they meet, coordinates tear into hair and rings.
- Both phases begin at a slow coordinate, carried 1.6 s by the flow three levels coarser: it holds the bulk motion and hardly any
  shear, so a lump stays itself from phase to phase. The moment of renewal varies over tens of metres (`node.glsl` `lives`):
  renewed everywhere at once, the whole cloud changes its face together.
- A cell's own share moves the surface by less than a cell, too little for lumps two to four cells wide: broken matter takes 0.7
  of its share from the parent cell (`WIDE`), a band twice as wide with the same matter.
- `w` of the carried coordinates is how broken the matter is: made by shear and wherever a source or a wave gives matter,
  carried by the gas, spent in `calm` seconds. Old haze is smooth, a young front is crisp. It is carried by the matter, not by
  volume: clean air has no say, or outlines, where air and matter mix, would go smooth first.

## Light
Nodes two cells apart, 10³ a brick. The sun's depth, five sky directions, the sunlit ground below, and up to 64 balls of
light are each traced through matter and block faces; a closed face shuts the way, so a room is lit through its door. A
node inside a block answers for the air beside it. The march adds what a node cannot hold: the billow's own shade toward the
sun and in its creases.

## March, past, composite
- One jittered ray for every second pixel of the half-resolution picture, a chessboard that turns over each frame (`sparse`), from brick to brick by their links; eighths of a brick that hold nothing are
  skipped (`walk.glsl`). Coarser levels begin at a dithered range.
- **Fronts.** A step of half a cell cuts lobes finer than itself at random depths; averaged over frames that looks like brush
  strokes. So a step that turns out too opaque is taken back and repeated in short ones (down to .08 cell); every ray finds the
  same surface. A faint sample may not stand for a long step either: the limit is an optical depth of .1 at the front, more
  as less is seen. Deep in matter steps grow again.
- Between two solutions matter goes on with its velocity (`FLOW`).
- The past is found by the matter's own motion. The motion is stored as an offset: a place in half floats is a fifth of a pixel
  off, and a still picture gathered that way breaks into blocks.
- The jitter pattern wanders from frame to frame: a pattern that stands leaves its columns as stripes in dense haze. The past is
  judged by a window of 5 x 5 pixels: the four fresh neighbours alone cut it into scales.
- An empty place beside matter costs one read: a node knows the densest matter two cells around, and the ray skips them.
- New pixels start from their neighbours, not from noise.
- The composite weighs the four rays by the surface behind them, only as far as the matter reaches that surface.
- The game's layer quads stand among the matter: `fx.fsh` reads the front volume at their depth (`MatterPass.bindFront`,
  `matter_front.glsl`), so a trail behind the cloud is hidden and one in it fades.
- The shadow takes only light the surface has from the open sky (`Behind.open`, in the game `OpenAir`): nothing in a room, and
  lamps keep theirs.

## Pictures
Strike at 1 s, 4 s in low sun, 2 s at night with a fire inside, 6 s: ![strike](m2-strike.jpg)
House, 50 kg, 2 s, from 40 m and at the pit: ![house](m2-house.jpg)
A Shahed's burst in the game at 1.2 s; left, without the front volume in the layer's quads: ![game](m2-game.jpg)

## Cost
Texture reads, counted by `check count=1` (strike of 150 kg, 210-300 bricks):

| view | a ray | a ray that meets matter | rays in matter |
|---|---|---|---|
| 25 m | 280-290 | 280-290 | all |
| 90 m | 135-185 | 245 | 36-66 % |
| 500 m | 13-24 | 225-245 | 4-8 % |
| inside | 165-315 | 165-315 | all |

At 2560 x 1600 a frame has 512 000 rays: about 150 million reads with matter over the whole screen, 70-95 million at 90 m. The light
takes 130 reads a node, 31 a cell, 27-39 million for 210-300 bricks, once a step. At 50-100 billion filtered reads of a half-float
volume a second (est., RTX 4060 laptop) that is 1.5-3 ms and 0.7-1.9 ms a frame, and 0.3-0.8 ms a step; `run.sh strike … bench=1`
measures it on a GPU. Memory: seven volumes of 8 KB a brick, 8 MB of noise, 61 bytes a half-resolution pixel, 9 a pixel.
