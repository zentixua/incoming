# How the matter is seen

`client/matter/MatterPicture` and `shaders/matter/` (`coords`, `light`, `march`, `resolve`, `shade`, `composite`). It reads the
solver's state and never changes it. The engine: `docs/design/matter-engine.md`.

```java
engine.picture.stain(...);                         // colour of the dust the next step adds, when it is not the view's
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
- The noise is read where the gas was when its phase began. Two phases of 1.6 s are renewed in turn; each sample reads one of
  them, by its age and by how little the flow has stretched it (stretched noise reads as fur). The moment of renewal varies
  over tens of metres (`node.glsl` `lives`): renewed everywhere at once, the whole cloud changes its face together.
- `w` of the carried coordinates is how broken the matter is: made by shear and wherever a source or a wave gives matter,
  carried by the gas, spent in `calm` seconds. Old haze is smooth, a young front is crisp. It is carried by the matter, not by
  volume: clean air has no say, or outlines, where air and matter mix, would go smooth first.

## Light
Nodes two cells apart, 10³ a brick. The sun's depth, five sky directions, the sunlit ground below, and up to 64 balls of
light are each traced through matter and block faces; a closed face shuts the way, so a room is lit through its door. A
node inside a block answers for the air beside it. The march adds what a node cannot hold: the billow's own shade toward the
sun and in its creases.

## March, past, composite
- One jittered ray a half-resolution pixel, from brick to brick by their links; eighths of a brick that hold nothing are
  skipped (`walk.glsl`). Coarser levels begin at a dithered range.
- **Fronts.** A step of half a cell cuts lobes finer than itself at random depths; averaged over frames that looks like brush
  strokes. So a step that turns out too opaque is taken back and repeated in short ones (down to .08 cell); every ray finds the
  same surface. A faint sample may not stand for a long step either: the limit is an optical depth of .1 at the front, more
  as less is seen. Deep in matter steps grow again.
- Between two solutions matter goes on with its velocity (`FLOW`).
- The past is found by the matter's own motion. The motion is stored as an offset: a place in half floats is a fifth of a pixel
  off, and a still picture gathered that way breaks into blocks.
- New pixels start from their neighbours, not from noise.
- The composite weighs the four rays by the surface behind them, only as far as the matter reaches that surface.
