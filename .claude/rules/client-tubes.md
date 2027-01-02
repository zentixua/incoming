---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/far/SmokeTubes.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/Tube*.java"
  - "mod/src/main/resources/assets/incoming/shaders/include/tube.glsl"
  - "mod/src/test/java/ua/zentix/incoming/client/far/SmokeTubes*"
  - "mod/src/test/java/ua/zentix/incoming/client/far/Tube*"
  - "tools/tube_gl.py"
---

# Thin smoke as tubes

All smoke the matter engine does not hold (trails: `client-plume.md`; debris smoke, wisps, a blast's fog: `client-smoke.md`) is drawn as volume: pieces of a line,
each spread by a Gaussian to all sides (`far/SmokeTubes`, `FxQuads.tube`, `include/tube.glsl`, `fx.fsh` `tubeSmoke`).

- **A piece needs nothing of its neighbours.** The depth along a ray is exact for a straight line, and pieces that share a node add up to the trail's from any side,
  with the eye inside too. So there are no mitres, discs, caps or veil around the eye, and none may come back: a seam means a wrong depth, not a missing joint.
- **Its square** (`SmokeTubes.square`) covers all that is seen of the piece (`RIM`) at the near side of the smoke; with the eye at or in it, the part of the screen
  that sees any (`inside`). A square too small cuts straight edges into smoke (`SmokeTubesTest.aSquareHoldsAllThatIsSeen`).
- **Light and colour are the engine's picture law** (`march.csh`: phases, sky, ground, air, shown curve), at four places along the ray that hold equal shares
  of the matter; `TubePass.light` copies the engine's numbers, the white of a shader pack's picture too (`WorldLight.packWhite`, `TubeWhite`). A change of that law is made here too, or the joint with the engine's smoke shows.
- **Fire's light** is taken at each pixel, at the place its smoke is seen (`balls`, `fx_balls.glsl`): one value for a whole piece lit pieces by the flame alone,
  as orange clots in a Grad's raid. A trail over 16-48 m wide has a side lit by it and a shaded one (`tubeLit`); its shade comes off the light already held to the ball's own (`ballAt`). A great burst's light
  (radius over 40-100 m) is the engine's law in linear light (`tubeBalls` `burst`: `light.csh` `beyond`, `BALLLIT`; `march.csh` `WITHIN`, the folds squared), for a launch's column is the engine's below and a tube above: a change of one is made in the other.
- **The four places stand for equal shares of what is seen,** not of the smoke: by smoke the first lay deep in a dense column, which came out dark with a bright rim.
- **Lumps grow with age and body** (`lumps`, `fx.fsh`): smoke leaves the flame smooth, and a trail one sees through has fewer, wider and softer ones than a dense one.
- **Clumps move matter, never add it.** Three lengths of a baked noise (`TubeNoise`), the largest as wide as the trail, at the matter's place of birth in the world;
  lengths are powers of two that fade into each other, so nothing slides as the trail widens. Smoke evens out in clumps, so `tubeEvened` raises the depth until
  the mean opacity is the law's. Lengths a pixel or a slanted ray does not resolve fade to their mean: else a trail seen aslant shows a comb of teeth (look at it from a steep slant, torn part too). All of it is
  held to a point-by-point sum by `tools/tube_gl.py`.
- **Beside the engine's part** the tube is torn by the engine's share (`FarFlightView.handed`), unless what is left of it is dense: thinned as one smooth body it ended beside torn smoke as a cone.
- **Thinner than a pixel** a trail is drawn `Sight.MIN_PIXELS` wide with the same matter (`look`), and goes out over its last doubling of depth.
- **Price** is the screen covered: pieces overlap by their width, so straight runs merge (`FarFlightView.straight`) and a bend is curved only where a corner would show
  (`curve`, `CORNER`). Past `FINE` screens the least visible pieces lose clumps and three of their four places, coming in gradually, and past `MOST` nothing is drawn.
  `TubePriceTest` (by hand) has
  the scenes; most tubes draw at half resolution (`client-fx-passes.md`).
- A tube's numbers go through a texture (`TubePass`), its vertices hold only its number: a check that compares quads' bytes must compare the numbers too.
