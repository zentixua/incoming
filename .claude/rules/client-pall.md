---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/PallPass.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/OpenAir.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/HeroTiles.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/layer/SourceProbes.java"
  - "mod/src/main/resources/assets/incoming/shaders/core/fx_pall*"
  - "mod/src/main/resources/assets/incoming/shaders/core/fx_mush*"
  - "mod/src/main/resources/assets/incoming/shaders/core/fx_hero*"
  - "mod/src/main/resources/assets/incoming/shaders/include/pall*.glsl"
  - "mod/src/main/resources/assets/incoming/shaders/include/fx_pall.glsl"
  - "mod/src/main/resources/assets/incoming/shaders/include/hero*.glsl"
  - "mod/src/main/resources/assets/incoming/shaders/include/mushroom.glsl"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/layer/Pall*"
  - "tools/pall_*"
  - "tools/hero_*"
  - "tools/mushroom_stem_floor_gl.py"
---

# Nuclear pall, Wilson cloud and firestorm volume

The pall volume pass of the effects layer (`fx/layer/PallPass`); the layer itself, its passes and budgets: `client-fx.md`.

## Pitfalls
- Block light in the pall: `OpenAir`'s window is RG8 (skylight, block light from the client light engine); with
  LambDynamicLights (`compat/DynamicLights`, reflection on its public runtime class: its `api` package has no level query)
  `MovingLight` overlays light carried by entities in a 17³ box around the eye (asked on a 2-block grid, interpolated; the
  previous box restored from the CPU mirror each frame). Dust scatters block light by Minecraft's own lightmap
  (`pallLampLight`: linear lightmap(level, 0) over lightmap(0, 0), factor 1 — block light is direction-free); the shadow on
  the world keeps the pixel's block-light share (`pallKeepLamps`: (s·sky + block) / lightmap(block, sky), luminance; identity
  without block light). The surface level skips unlit voxels (opaque blocks hold 0). Lightmap: `LightTexture.lightTexture`
  (AT), read by `texelFetch`. `SCENARIO shot` lines print the eye's levels, the kept share and moving-light cost.
- Nuclear dust pall (`fx/layer/PallPass`) — a volume in the same stage of the layer, before the squares: rays per frame
  are a factor of 2 coarser per axis (`fx_pall`; never coarser: a third and a quarter drew distant ridges as stairs and
  grain; budget per setting, `Quality.budget`), and on lower rungs interleaved: one ray pixel of
  every n × n block per frame (n up to 2, `Step.interleave`, order `ORDER`), the others keep their reprojected history;
  the rays start at the near volume's far boundary (below);
  accumulation over frames with transfer by world depth (`fx_pall_resolve`): a pixel taking a ray keeps history weight 0.9
  for any n (0.9^n² drew grain on thin lobes against the sky), and history moves 1/n of
  the way to the bounds of the neighbour rays per frame (snapped: square tiles). History comes only from pixels that saw the same place: their previous-frame world distance
  (`SceneDepth.previous`, `Sampler4`) against this point's from the previous eye (`placed`, TAA depth rejection). The edge clamp alone missed edges the rays did not catch (trails behind a passed tree, the hand); it
  remains only without previous distances; a pixel without history
  takes the same-place rays weighted by screen distance (the nearest alone left n × n blocks). A history
  pixel keeps its length n (R8 `fragAge`, `PallPass.AGES`): weight min(0.9, n/(n + 1)), still pixels unchanged; under 3
  rays it blends the fill (`tools/pall_resolve_gl.py`). The
  march's viewport is the ray cells; the accumulation sets the whole reduced frame itself. Mushroom mean optical depths
  (up, down, away from the eye, sunward past the billow layer, away from the sun, toward and away from the ball) are
  smooth fields of position, baked once per frame into a 48³ grid per mushroom (`fx_mush_taus`, `Sampler10`,
  `mushTauGrid`; cells farther than 1.5 cell diagonals from matter by `mushGap` stay zero; within two cells of the
  eye “away from the eye” is traced along the ray itself), not five four-sample paths at
  every step (−25–40 % of ray time); without the grid (`PallTauReady` 0) steps compute
  them (`mushTausAt`). Sunward billows are traced once per first-segment length along a ray (`gSunK`); a ray ends at
  `RAY_EXIT` 2 % left, the rest filled like the matter so far; per-frame compositing with blend `ONE, SRC_ALPHA` and a weight by the similarity of distance to
  the world (`fx_pall_composite`). The layer's squares then take their share of the pall in front of them (`fx.vsh`, six
  steps over the field without noise, `pall.glsl` — shared by all): otherwise a mushroom and smoke behind thick dust
  would be drawn over it. The pall's light in front of a square is the share of the pall's light in the frame by its
  share of attenuation (`fx.fsh`, `Sampler6`), not the average light: with the average, squares of a dust wall kilometres
  away, behind thick pall, came out as light specks on dark pall. The frame's pall alpha is attenuation only; the
  pall's shadow on the world is in `fx_pall_composite` (over the noise-free field at each pixel). With shadow in the
  alpha, the pall's light in front of a square would be divided by the wrong share, and particles in front of shaded
  ground would come out darker. Also there — the mushroom's shadow by day: before the rays, the pass `fx_mush_shadow`
  computes a shadow map (a 128² tile per mushroom in the plane across the sun, RGBA16F: the share of sunlight that the
  mushroom, without noise, passes on a straight line to the sun to three heights — the ground under the epicentre, the
  middle between it and the top of the world, and the top; the tile is the projection of the mushroom's box with a
  margin of 2 texels, `MushroomField.shadowRect`). The output per frame takes one sample per mushroom from it and
  multiplies the sun's beam by it — before the pall, and through it further, by its laws. The share is the direct beam
  e^(−τ) plus the forward-scattered part (two streams in the column along the sun; albedo and asymmetry are each part's
  own, the water column's are droplets'), taken at the share in which the cloud is seen from the ground (`mushSeen`,
  `MushroomField.seen`). A cloud with half-width w (the radius of the circle of its shadow's area across the sun,
  `mushAcross`: the cap and skirt are flat — at a low sun a narrow strip; the stem is seen from the side over its whole
  height) at distance d straight toward the sun covers a share v = w²/(w² + d²) of the hemisphere, and on horizontal
  ground v·(μ + (1 − μ)v/2) of the layer's flux (for an infinite layer, (1 + μ)/2). Without this, a thin stem of shadow
  gave almost nothing: the two streams treat the layer as infinite sideways, and the forward-scattered light from it
  would come from the whole sky. Not steps along the sun at each pixel: the cap is a layer hundreds of metres thick, a
  kilometre above the ground, and sparse steps would sometimes hit it and sometimes miss, giving bands across the
  shadow. A mushroom whose shadow is in the frame while it itself is not goes into the frame (`MushroomField.inView`: a
  box extended along the sun down to the bottom of the world). Below 0.05 (sine) the sun casts the shadow as from this
  height (`MUSH_SHADOW_LOW`): from a setting sun the shadow reaches hundreds of kilometres. Sky covered by the cap is not
  reduced — less than a tenth of its light reaches the ground. Beyond 100 optical depths the direct beam is not computed
  (`MUSH_SHADOW_DARK`): through them, both the water dust and the whitest cap (0.1 kt at the end of life, ω' 0.9975: at
  80 optical depths, about 1 %) less than a percent passes — `MushroomGlslTest`. The sun above the pall (the ray step of
  `fx_pall`: `pallSunAt`) — through the same map, with the point's height not below the map's middle (`mushShadowFrom`:
  the map's layers are ground, middle and top; for dust in the air, the ground's shadow would carry the material below
  the point along its straight line — a false band at the stem's base at a low sun; ⚠ the stem between the point and
  the middle gives the shadow no blanket). The dust blanket under the cap is in the cap's shadow, as is the stem, which
  the cap shades from the sun (`mushSunTau`). Without this, the grey stem in shadow stood on the blanket in full sun with
  a sharp border (`ShaderSourceTest.pallUnderTheCapIsInItsShadow`). By day, per step — up to 3
  samples of the table and one of the map per mushroom whose tile covers the point. The mushroom's shadow on the layer's
  particles does not yet exist. Also there — the light of the fireballs on the world (`ballLight`): up to 4 balls from
  all detonations, not only the visible ones (`MushroomField.balls`: the light falls even when the ball is behind one's
  back). Each is a Lambertian ball of the cap's radius, with the light of a black body at its visible temperature
  (`MushroomModel.light`: L·R²/max(d², R²), white wall, with eye adaptation), fading in the air along the way. Through
  the pall above the point: the direct beam e^(−τ/μ) and the part it scatters downward (`pallDiffuse`), by the share of
  sky that the face sees, (1 + n.y)/2. The normal comes from the depth of neighbouring pixels (on each axis, the
  neighbour nearer in place: at an object's edge the other one is background; at the screen edge, the inner one, or the
  screen border would become a pixel without light), toward the eye. There are no shadows of terrain or houses: behind a
  hill the ball shines the same; only the slope turned away from it is dark. Blending can only attenuate, while light
  makes the world brighter, so while the ball shines, `PallPass` copies the frame before output (`glCopyTexSubImage2D`
  into RGBA8, `Sampler9`), and the output writes the whole pixel (alpha 0): the pall and the world behind it in the
  balls' light. A block's colour is the pixel divided by the frame's open-sky light (the Minecraft light map pixel
  “block 0, sky 15”, `LightTexture.lightPixels` — AT) and by the shading of its own face (`ClientLevel.getShade` along the
  axis nearest the normal, — `PallFaceShade`: in Minecraft, east and west are 0.6 times darker, and the ball's light on
  a face follows the cosine to it, or a face toward the ball would take a third of the light), and not whiter than white
  (`MushroomField.relit`): with the player's gamma the night is brighter, and we divide by that too. In a cave or a house
  Minecraft's light is weaker, and so is the ball's light there. For a block under a torch the colour comes out white
  (the ball's light there is slightly stronger); the corner shading of smooth lighting stays in the colour. Brighter than
  white is clipped to white (`CROSS`, as the substance's light in `fx_pall`), and not brighter than 1 with the same hue.
  The ball shines on the world while the light on the ground beneath it is at least 0.005 of the open-sky light
  (`MushroomField.BALL_SEEN`; at 15 kt at night ~12 s, by day ~9 s); otherwise there is neither a frame copy nor the
  count. 15 kt at night at 3 km (scenario `mushroom` with `INCOMING_MUSHROOM=glow`): the first seconds the light is
  white, by 5–7 s yellow and orange, and by 9 s it goes out. This is the eye adapted to night (`Sight.adapted`, ×1200,
  one for the whole nuke): on a face toward the ball at 3 km, for 3 s — ~4 noons; at 7 s — 2 %. By day, the first 3–5 s
  the world kilometres around is also brighter than noon. The GPU cost (RTX 4060, night, MEDIUM) is no more than 0.03 ms
  on top of the pall passes. Under a shader pack the pixel is the pack's own light, not the Minecraft light map, and the
  block's colour is approximate: with Complementary Reimagined (with DH) the order and hue are the same, but in the 3–5 s
  overexposure the pattern of foliage and grass vanishes — the pack desaturates at night, and the overexposure leaves
  only the hue of the block's colour. Besides the direct beam, the ball's light scattered by the air lands on a face
  (the light that reaches the impulse both directly and scattered together, `ThermalModel.transmittance`, without the
  direct e^(−σd); from the sky around the ball onto a face — (1 + n·v)/2, an estimate), and the light reflected by the
  ground it lights (the ground's albedo under the pall, `pallOver`: without a pall — always `PALL_LAND`, and over water;
  onto a face — (1 − n.y)/2; nearer than ~0.05 V the Glasstone formula is below the direct, so there is no scattered
  part): `mushBallFace` in `mushroom.glsl` ↔ `MushroomField.ballFace` (`MushroomGlslTest`). Without them, a face turned
  away from the ball at 15 kt, at 4 km in the second maximum, stayed at one daylight, while a face toward it was ~250
  times brighter than noon (a “second sun”, sharp shadows across the whole map). With them: 7 noons
  away, 45 at the side, 70 upward (`ballLightsWhatFacesAway`) — the whole world white, and after 2 s a face toward the
  ball is 5–6 times brighter than a side one. The brightness and size of the ball are right: a disc of ~6° at an
  altitude of ~9°, in the second maximum ~250 noons, as by the light power of Glasstone and Dolan (P_max = 4·W^0.56 kt/s).
  There are no shadows from the ball at all (the penumbra of a 6° disc is 0.1 blocks per block of height): the light
  falls there too, behind a hill and a house. Under a shader pack the block's colour is the pack's pixel divided by the
  open-sky light: in the pack's sun shadow it is darker, and the ball's light there is weaker by the same factor, so the
  pack's sun shadows under the ball's light keep the same sharpness (without access to the pack's buffers this cannot be
  fixed).
  Where there is no world behind the pixel (beyond the draw distance without DH, beyond the edge of DH's LOD, and between
  them), the pall's ray ends on the terrain below it (`client/nuclear/PallGround`, `pallFloor` in `pall.glsl`);
  otherwise the pall under the ground (for lowlands) hung below the horizon as brown blotches. Not on the plane of the
  ground under the epicentre: a camera in a valley below it looks below the horizon, and the ray goes under the plane
  right at the eye — emptiness without a pall, and a flat cut at the horizon (the dark line on the trailer frames). The
  height map is 128² cells around the epicentre for the pall at the source (`PallField.sourceExtent`: the table, the
  haze trail, the base wave — without drift), the dust wave's reach (`BlastWall.reach`: its fading edge — up to
  0.3 psi, twice as far as the pall's dust; beyond the map, the wave would stand on the terrain of its edge), and the
  camera with a margin of 2 km (`PallGround.AROUND_EYE_M`), no wider than the whole box of the pall
  (`PallField.extent`); it grows — the map becomes larger, the known part stays. It does not grow to the whole drift: in
  an hour the wind carries dust tens of kilometres away, and a map covering the whole box would have coarsened even near
  the camera, where the layer's floor and the ray's end are seen up close (15 kt, wind 8 m/s: a cell at one hour ~0.5 km,
  at one and a half 0.6–0.7), whereas with the bounded map the camera at the epicentre is 0.17–0.24 km from the end of the
  pall. Dust carried beyond the map lies on the terrain of its edge (the layer's floor, the ray's end); the substance is
  at the place it was lifted from, and that is at the source, on the map. A cell is read once, outward from the
  epicentre (4 columns: client chunks, map tiles), then only on `far/GroundChanges` (`SurveyCostProbeTest`).
  An unknown height is taken from the known around it (pull-push); the ground under the epicentre (which the server
  knows) counts with the weight of one cell; where nothing is known, its height. The second channel is the water share
  (`FarTerrain.water`); unknown is taken from the nearest known (the epicentre — by `NukeWater.under`; a flag, not a
  field: averaged, it would become “half-water”, which exists nowhere). Into video memory (RG16F, 64 KB per slot) only new
  fills go. A ray into emptiness that passed the whole drawn world without hitting anything: terrain is searched beyond
  the draw distance (`floorFrom`), with 24 steps growing with distance and a secant between the step above the terrain
  and below it. Where the coarse map at the start is above the ray, it is lowered beneath the ray (down to four cells —
  as is, again). The cost is only at pixels without world and within the map's heights (sky above the terrain is one
  box check). Flame on surfaces is also there (`fx_pall_composite`, 16 steps).
  The pall's own matter is the fire-zone haze: the table holds one row per slot (`PallField.row`), `pallField` returns
  `PallAt` for the haze alone, and all ground dust, spray and the base surge are the dust pass's (`DustWallPass`). Water
  droplets (dust the stem's foot inflow lifts over water, the Wilson shell) are white (`MIST` = `CloudPuffs.SPRAY`,
  checked by `PallGlslTest`). Droplets of tens of microns barely absorb
  and scatter forward (g ≈ 0.85). The light in it is the same as for the whole pall (below): the table's attenuation is
  already the delta-Eddington σ' (the forward peak goes into unscattered light), and both the view ray (volume step,
  `fx.vsh`) and the light toward the point use it, while droplets scatter with albedo ω' ≈ 0.996 and residual phase
  g' ≈ 0.46 (`PALL_MIST_W`, `PALL_MIST_G`). Not a “transport optical depth” for one light (0.28 of the full) with full
  scattering at the same residual phase: that counted the forward peak twice, and thin water spray glowed up to 3.6 times
  brighter — a white wall across half the frame for a minute (frames `nuke-water`, step 6). Fires under the matter
  (`pallBurn`) do not glow over water (× (1 − the water share under the point)). The water map is read in `pallField` only
  if there is water under the pall (slot `S[3].w`) and only where haze or fires are: the haze's source on the trail axis
  (no fires over water) and the ground under the layer; over land, not one extra sample.
  Light of the pall (`client/nuclear/PallLight`; in the shader `pallDiffuse`, `pallK` — checked by `PallGlslTest`, the
  physics by `PallLightTest`): the pall above the point and below it is a flat layer by the noise-free table (optical
  depth τ above the point, τc from the floor, `PallAt.slab`), in which two Eddington streams after delta-Eddington. The
  solution is in decaying exponentials e^(−kτ) and e^(−k(τc − τ)), k² = 3(1 − ω')(1 − ω'g') (without overflow in a thick
  layer; k ≥ 10⁻³ — and for fog without absorption). Sources: the sun and the ball with its cap — beams from above (the
  strength is what a beam gives on a white wall, with the cosine to vertical at least 0.12: the layer is not infinite, so
  a shallow light enters from the side too); the sky from above; fires under dust — light from below, from the ground
  under the layer (land 0.2, water 0.06 — by the share of water under the substance). Toward the eye the point scatters
  ω'·(beams with the Henyey–Greenstein phase g' + I0 + g'·μ·I1). The substance: ω' per channel from the linear colour of
  the thick layer (inverting the two-stream reflectance R∞: `DUST`, `SMOKE`, `HAZE`, `MIST`, `SOOT` → `PALL_*_W`; dust
  0.87–0.73, smoke ≈ 0.5). Smoke has k > 1, and for a beam with kμ = 1 the denominator of the particular solution,
  k²μ² − 1, vanishes: within ±0.05 the beam is shifted entirely to its edge, both in the solution and in transmission
  (`pallBeamMu`). A clamped denominator at the same μ was not a solution: near noon, smoke's light in the layer came out
  several times wrong. g' = g/(1 + g) (dust, smoke and haze g = 0.6, droplets 0.85, soot 0.5). A thick pall takes the
  colours of the dust wall and spray; a thin one glows over its own thickness (“three quarters of light without
  thickness”, the multiple-scattering limit, draws thin fog a white wall). In dense dust the light fades as e^(−kτ): brown dusk below, not black and not a flat colour.
  The layer's floor is the terrain under the point (`pallField`: `floorUp` = `pallRelief`, map `PallGround`; the same for
  the ray, the layer's squares and the shadow on the world). In a valley the pall above it is also a layer, with fires
  and ground at the bottom. Above a hill (terrain higher than the ground under the epicentre), the layer rises from its
  top, as the wind lifts dust up its slope; otherwise a hill a kilometre away stood bare above the pall, and behind it
  dust hung as a wall. With the floor at the epicentre's level, every point below it (a viewer in a valley, scenario
  `pall-low`) was “at the bottom” — in full fire light, with no height difference.
  Light is computed linearly (transport is linear in radiance), while the Minecraft frame holds screen values (textures,
  light map, sky — sRGB without conversion). On output, `fx_pall` converts the pall's colour as a substance — light
  divided by opacity — into screen space (`pallDisplay`, γ 2.2) and multiplies by opacity; the effects layer takes this
  colour as rgb / (1 − a) (`fx.fsh`); the shadow on the world in `fx_pall_composite` uses power 1/γ. Screen colours (wall,
  soot, the whirlwind's flame) are converted to linear (`pallLinear`, `*_LINEAR`): a pure power, not the piecewise sRGB
  curve, since the conversion of a product is the product of conversions, and the flux from a thick layer of colour R in
  light L on screen is exactly R·L (toward the eye at a grazing angle a thick layer is brighter, as a real cloud is). In
  screen values the midtones came out darker (0.3 linear — 0.58 on screen): thin fog a dirty grey, dusk in dense dust
  black.
  The frame's light (`NukePall.light`): a white horizontal wall at noon — 1, like the top of a white block by day; the
  sky as Minecraft draws it, in linear × 0.5 (`PallLight.SKY`: at noon about a fifth of the daylight); the sun — the rest
  up to white (the blue of the sky is taken from its beam), times the air along its path (`Sight.sunThroughAir`: Beer–Lambert
  along the slant column (`Sight.column`: Chapman function, erfcx bound, round earth) of the clear-day air of `Sight.Air`,
  Rayleigh λ^−4.08 + haze λ^−1.3, each with its scale height, relative to the overhead sun at the lit point's height; at 19°
  red/blue ×1.5 against noon and half as bright, one law at every elevation (a ramp only below 20° leaves a 19° sun
  white); our lighting input only, vanilla/shaderpack sun untouched). The beam depends on the lit point's height:
  `PallSunLight` is the ground's; the frame passes the beam above the air (`PallSunTop`, `NukePall.Sky.top`: weather,
  remainder to white; zero once the sun is below the horizon of the frame's highest matter, `NukePall.litTop`: the mushroom
  top, `Sight.SUN_TOP` without one), and `fx_pall` applies the law per point (`pallSunBeam(pallSunHeight(p))`: altitude above
  sea level `WaterDecal.SEA_LEVEL`, eye-relative y + `PallSunTop.w`, one reference for cap, stem, pall and wall of every
  detonation: a slot's ground zero as reference would change the pall's sun whenever another detonation takes slot 0; Java
  wall dust `Sky.sunAt` at `y − SEA_LEVEL`). The cap's sunward depths are taken whenever the frame has sun, not by its own
  beam: they also bound the escape of its emission, and a beam threshold there steps the hot cloud's glow by a third. The
  eye's daylight `day` does not gate the beam: the ground's sun is gone with the eye's sunset (0.012/0.005/0.0005 at
  dayTime 12600, zero by 12750), and a cap lit by it alone draws flat blue-grey in vanilla's sky light against a golden
  shader-pack dusk. A cap 10 km up at a 3° sun keeps 0.78/0.68/0.46, at −1.9° red 0.20/0.09/0.01; the earth's shadow
  climbs the cloud (dip √(2z/R)); `SightTest.capAloftKeepsTheSunAfterGroundSunset`, `shaderSunIsThisLaw`. The light of the ball and of fires on dust follows the same
  laws for the pall and Wilson clouds (the slot's numbers — `CloudPuffs.pallLight`). The ball is the same source as the mushroom's body
  (`MushroomModel.light`): a Lambertian ball of the cap's radius with the brightness of a black body at its visible
  temperature, L·R²/d² × `PallExposure`, directly in the frame's linear units (`pallBallLight` ↔ `CloudPuffs.ball`), as a
  beam from the cap's centre (`pallBall`: the epicentre, the cap's drift with the wind `MushroomField.driftAlong`, height).
  The light of the ball and of fires, in choosing the main light (`keyDir`), is in
  the same units: linear light on a white wall.
  Fires under dust — light from below with strength `pallBurn` × `PallGlowOnSmoke` / `DUST` — on screen on top of the sky
  light (`PallBase` = `FarView.ambient`), into linear by the difference of conversions (`pallLift`: (base + x)^γ − base^γ):
  thick dust in it, on screen, takes the colours of the glow. Dust near the camera comes out on screen as a pall
  (`PallLight.screen`: overexposure to white `CROSS`, γ, a shoulder by the largest channel). Likewise the glow of fires
  under haze (`PallFireLight`), of the storm and of the surroundings. The fire's light (fires under dust, haze, storm,
  surroundings, whirlwind) is not brighter than the flame itself (`pallFlame` = min(`pallLift`, linear colour of the
  flame), `PallLight.flame`): a scattering substance is not brighter than its source, per channel. All fires at a point
  together likewise (`fx_pall`: `fire` under the limit `flame`, of the brightest flame in the frame): each within its own
  limit, while the sum over the storm's fires came out to 1.3 flame in blue — whiter than fire. At night over the fire
  zone the glow on screen is already the colour of fire, and converting through the dust's colour gave light three times
  brighter than the fire: dust at the floor came out brighter than 1 on screen, and in the shadow of a puff too; the
  shoulder reduced the frame to a flat orange. There the pall is dust in flame light: at the side, not brighter than the
  flame and not less than 0.6 of it in red (`PallGlslTest`).
  Sky light on dust at night — at least 0.17 on screen (`FarView.ambient`, `NukePall.nightSky`). Lit only by the night sky
  (four times darker) and fires (a minute to flare up), the pall behind the front would be a black curtain over the city. Local lights — the glow of fires under haze (`PallFireLight`) and
  of the storm — are a flux from below: the point scatters it as ω'·(1/2 + 3/4·g'·μ) (downward, toward the fire, brighter),
  and in the shadow of puffs beneath it, as e^(−kτ); the surroundings' glow (`fireAround`) fades along the way as e^(−kτ)
  (half as from a bright half-space). In a thick pall the light is seen from a depth of one mean free path (less than a
  large puff), and at uniform light the colour is even: the structure comes from differences in light and from puffs,
  which the eye tells apart.
  The haze is a mixed layer (`pallMixed` at full mixing, half its puffs' contrast); the dust the stem's foot inflow lifts
  keeps its patches. The laws are in `nuclear.md`. Noise is a cascade (`coarseAt`, `fineAt`): large puffs by tile (`VolumeNoise.shape`: smoothly from gaps
  to twice as dense as the average — a “there / not there” step gave one density and one shadow); within them, small ones
  by tile four times finer (`pallDetail`, 0.3–1.7, averaging 1: density and visibility of the field are the same,
  `PallNoiseTest`), as long as the ray distinguishes them (pixel width or a third of a step no more than 1/32 of a tile;
  beyond that — their average, without a sample). The field is one at any eye position: from the eye more detail is
  visible, not other puffs. The puffs' shadow (the foot inflow's dust only; the thin mixed haze casts none) is the
  deviation of optical depth toward the main light from the average,
  summed over the cascade's scales: large ones by two samples at 0.06 and 0.22 tile, small ones at 0.015 and 0.055 (its
  quarters), × the density of the large puff (`clumpShade`). For each light: how far it is from the main one's side. It
  shifts the point deeper into the layer (light from above) or farther from the floor (fires), and cuts beams as
  e^(−τ). A shadow of the small ones only, while they are visible, lost the large masses: in dense dust the large ones
  give a difference of units of optical depth, while small ones (their optical depth ~0.3) give a barely visible ripple.
  Above 0.6 — a shoulder, as in film (`shoulder`), on the brightest channel, the others at the same share: the frame
  clips everything above 1 (at night puffs merged into a flat orange), while a per-channel shoulder changed the hue
  (white water spray in the ball's glow came out pink). `ShaderInstance` binds all its textures as two-dimensional, so
  the 3D noise is not declared in the JSON: its own texture unit (7), and the binding and sampler number are set by hand
  after `apply()`. An undeclared `sampler3D` would have stayed on unit 0 together with `sampler2D` — a draw failure.
  Samplers of different types cannot share one unit. Haze holds until morning, but is not visible in the frame all the
  time: only detonations with haze in the table, a Wilson shell, a mushroom or a firestorm (`NukePall.visible`; ground dust
  alone takes no slot) and whose box is in the view pyramid go into the frame
  (`NukePall.frame`; without a far plane, the pall is visible beyond 4 draw distances), otherwise null, and the layer
  computes neither pall passes nor `SceneDepth` (if there are no squares either). The frame's cost is bounded by
  construction: rays — the frame's pixels / factor² (LOW — 1/16 and 20 steps; MEDIUM — 1/4 and 28; HIGH — 1/4 and 48);
  per step — at most two detonations, each up to 4 noise samples (3 where puffs are finer than the ray; 10 in the foot
  inflow's dust, with its puffs' shadow), 1 table lookup (haze row, `PallField.ROWS`), 1 terrain-map lookup (floor); the light — 3 two-stream solutions per step (6 where fires
  are under the matter; 7 exponentials each, without samples); if there is water under the pall, where there is haze or
  fires, two water-map samples (the haze's source, the ground under the point); a pixel without world, up to 26 more
  terrain-map samples per detonation. Accumulation and output take 9 and 4 samples per pixel. By day the output's shadow:
  1 table lookup per detonation, 0–2 water-map lookups, one two-stream solution (sun and pall-scattered light against the
  sky without it). Per mushroom: 3 samples of the mushroom table, and in its shadow
  tile 4, plus 1 sample of the shadow map. While the ball shines on the world: a frame copy, per pixel 4 depth samples and
  1 frame-copy sample; for the ball, a two-stream solution; at night the pall above the point as for the shadow. The shadow
  map, once per frame: 128² lines per mushroom, up to 129 steps (empty space jumps to matter) of the noiseless mushroom
  field (a ground shadow's edge spans hundreds of metres), three two-stream solutions a line; it costs the pall passes +2–8 %
  (llvmpipe, scenario `mushroom`, `INCOMING_MUSHROOM=shadow`; 256²: +18 %).
  Detail keeps a budget per setting (`PallPass.Quality.budget`: LOW 7, MEDIUM 15, HIGH 24 GPU ms, `PallPass.Detail`):
  two half-second windows over (or one over 1.25 budgets) drop to the `PallPass.LADDER` rung estimated to fit; up one when
  its estimate is ≤ 0.9 of the budget two windows running, 3 s after the last change. Estimates scale rays and wall march
  by samples, wall pack/resolve by pixels, near volume by cells per frame; composites are fixed (scaled, or a drop on
  one window 0.04 ms over, held MEDIUM at the floor for minutes: `PallDetailTest`). A game-mode switch skips 1 s
  (`Detail.viewChanged`); turn windows (≥ 30°/s, `Detail.look`) never step down for 2.5 s of credit still windows refill (their cost
  ends with the turn; a drop held a still cloud a rung down 3.7–12 s); world exit resets the ladder (`PallPass.leaveWorld`).
  Never above the setting, below half frame or interleave 2 (3–4 burnt a lattice into a still view); the settings' rungs
  keep their pictures; the two below LOW take 16/12 ray and 88/80 dust steps, a quarter of near-volume slices a frame in
  cells a third wider (`Step.volume`, `volumeTile`), dust 1/7 on the last (rays alone left the old floor at 27 ms). A new cell width remakes the atlases the frame writes (its layout
  from `PallFroxel.x`) and reads the previous medium volume in its own cells (`volumeRemade`, `PallReproject.w`;
  `aWiderCellKeepsTheNearVolumesHistory`, `tools/pall_froxel_tile_change_probe.py`). Budgets: RTX 4060 Laptop, 2560×1600, 150 kt firestorm (LOW ≤ 6.1, MEDIUM ≤ 12.5, HIGH ≤ 19.2 ms
  looking up); measure the passage with adaptive detail on. INFO logs rung changes. The timing
  summary splits wall march, pack, resolve, then composites. On a divisor change the wall resolves
  against the last image on its original sample lattice, then reuses that storage for the next output.
  Near volume (froxels, the standard fog-the-camera-stands-in method: Wronski AC4 2014, Frostbite): the pall nearer than
  `VOLUME_FAR` 256 blocks along the view axis is a screen-aligned volume of 64 exponential slices, each slice a tile of a
  2D RGBA16F atlas (GL 3.2: no 3D targets); cells 16/12/8 px wide for LOW/MEDIUM/HIGH (`Quality.tile`). `fx_pall_froxel` evaluates `pallSource` at a jittered point per cell and blends it into the previous
  volume reprojected in world space (weight `VOLUME_CURRENT` 0.1); `fx_pall_froxel_sum` integrates front to back with
  the rays' step law and air haze into linear light and transmittance, in two draws (8-slice blocks, then cells; one
  loop over all slices in front cost 1.0–1.3 ms, `pall_froxel_sum_gl.py`). Coarse rungs update whole slices in turn
  (`Step.volume`; a cell checkerboard saved nothing). The composite reads it at each pixel's own depth (no screen-space
  history at silhouettes: interleaved near rays leave trails and rims)
  and joins it with the rays beyond in linear light (`froxelOver`); layer quads read `fx_pall_mix` (volume plus rays per
  reduced pixel). Mushrooms (eye depth `mushEyeTau`), explosion smoke and fire whirls (`whirlCell`) nearer than the
  boundary are injected into the cells; the rays take them from the boundary on, ordering near matter against near haze. The Wilson cloud stays in the rays, which begin at the volume's far boundary; the march, the composite (read-out and upsample correction) and `fx_pall_mix` take the same boundary
  (`ShaderSourceTest.nearVolumeEndsWhereTheRaysBegin`). Emission past half-float range is
  clamped, not dropped (a hole). Same-frame A/B only (32-px checker tiles, history off): volume over 0–256 = the per-pixel ray (red 100.8 vs 101.2).
  Time — `glQueryCounter(GL_TIMESTAMP)` marks before and after the passes, in a ring of 4 pairs, read when ready,
  never waited for. Not `GL_TIME_ELAPSED`: that query is single in OpenGL for everyone, and Minecraft holds it for the whole frame
  while F3's GPU load is on screen (`TimerQuery`) — a nested one would not start. Pairs taken before the pall had gone
  from the frame (`PallPass.reset`), or before a change of frame size, are not counted (`Detail.restart`: a new
  generation of the step). In the client scenario, and while Flashback exports video (`FlashbackReplay.exporting` — `Flashback.EXPORT_JOB`), the step is pinned to the setting (`Detail.pin`): frames there are not real-time, a slow frame
  costs nothing, while the trailer and the guide's frames with a coarsened pall would come out worse. The `SCENARIO pall`
  line shows the step, “pinned” and the GPU time; when pinned — an INFO line “Nuclear dust pall: … detail pinned at the
  setting …”, a step change in game — DEBUG “Nuclear dust pall: … ms on the GPU”.
  Invalid values do not reach the frame. A distance to the world that is NaN, infinite or behind the eye (another mod's
  LOD depth) is treated as sky (`pallScene`; `fx_depth` takes the DH distance only if it is in front of the eye and
  finite). An invalid ray result (`pallValid`: NaN, light above 6·10⁴, transmittance outside 0..1) gets alpha −1; the
  accumulation takes this pixel's past, and without it — a pixel with no pall. Nothing invalid enters the history, the
  frame (`fx_pall_composite`), or the layer's squares (`fx.fsh`): NaN in the blend `ONE, SRC_ALPHA` is a black world pixel.

- Pall dust — the substance of outdoor air: attenuation of the field at the ray (`fx_pall`: `pallStep`), at the pall in
  front of the quads and probes (`pall_front.glsl`: `pallThrough`) and the pall's shadow on the world
  (`fx_pall_composite`, place — the air block in front of the surface) — × the share of outdoor air at the point
  (`pall.glsl`: `pallOpen`): Minecraft's sky light / 15 in the window of 96×64×96 blocks around the eye
  (`fx/layer/OpenAir`, R8 3D on the block of texture 13, by sections modulo the size: at most `OpenAir.FILL` (12) section reads
  a frame, missing ones nearest first, then 4 held ones in turn; unread is open air (a whole fresh window cost 349 ms
  in one frame; `OpenAirTest`); where there is no chunk — 1; beyond the window — open above the coarse terrain map of the slot
  (the pall beyond the far mouth of an adit is visible from its depth); below it — the share of the block where the ray
  from the eye left the window: all places of the pall and its shadow lie on rays from the eye through air, so a long
  adit and a big cave beyond the window stay closed; in a dimension without sky there is no window; in shaders —
  `pallOpenHere`, the first slot's terrain map, whatever it has). For the eye the same goes for sound, for the break of
  a ray and for dust at the camera (`NukePall.tick`: σ × sky light at the eye / 15). Without this the field is a
  function of height above the coarse terrain map, and in an adit under the pall a ray went several blocks through dense
  dust — murk underground (client scenario `pall-mine`: an adit, a shaft to the sky). Sky light is a measure of the link
  with the sky of Minecraft itself (in a shaft to the sky — 15 down to the bottom, into an adit — 1 less per block); the
  share from it is an estimate, air exchange with the street is not counted. The new path of pall matter also goes
  through `pallOpen`
  (`pallOpenHere`, `ShaderSourceTest.pallKnowsWhereTheOpenAirIs`).
- The pall frame is smaller than the full one (two to four times; under a shader pack the GPU budget more often holds
  1/4): at an object's edge against the pall it has no ray of its own. The output (`fx_pall_composite`: `upsample`) is
  weighted by the similarity of distance to the world (`pallAlike`); rays are in their own lattice (`pallLattice`: the
  ray of pixel t goes through the centre of the full-frame pixel floor((t + 0.5)·factor)); "the same place" is the
  distance the pixel's surface would have (`pallSlope`, `pallAhead`: for a plane, 1/distance on screen is linear;
  without slope, flat ground far away under a grazing ray came out as an edge at every row of rays); an object already
  narrower than the ray step (rods, a fence, foliage, a block's edge far away) has no ray of its own among the four near
  rays of its place — then the nearest ray by distance out of 4×4, and the rest by the field without noise (transmission
  × e^(∓thickness between places); for a nearly opaque ray — transmission to the pixel by the field: RGBA16F behind a
  thickness of ~17 stores zero; light — the same share onto opacity). Without this the lattice at 5 blocks sank into the
  pall behind it, and along block edges a rim of its colour ran (scenario `pall-mine`, `INCOMING_PALL=LOW`, frames
  `mine_rim_*`). Accumulation (`fx_pall_resolve`) takes the past in the same lattice (at the centre of a pall-frame
  pixel — offset by half a full-frame pixel: a blur with neighbours every frame and when the gaze is still) and clamps
  it within the neighbours of only the same distance to the world: with neighbours beyond an object's edge, the
  background's pall dug into the edge when the gaze moved.
- The Wilson cloud is in the same pall passes (`client/nuclear/BlastWall`, the laws — `nuclear.md`; slot numbers
  `PallWilson0/1`, `pallWilson`), not as square puffs: a thin shell whose two passes by the ray are events, like tornadoes
  (light and transmission in advance, into the ray when the step reaches the pass). The quads of the layer take it in
  front of them (`pallWilsonThrough`, in haze at its place). The slot's frame grows to include the shell
  (`NukePall.slot`). The pall draws no ground dust: the dust wall, the settled dust, spray and the base surge are the dust
  pass's (below), and `BlastWall`'s head laws serve only the camera (`NukePall.tick`: dust at the eye, sound). The pall
  and the Wilson cloud far
  away fade in the air haze like a mushroom (`pallAir`, the frame's air `PallAir` — `Sight.Air` in the model's blocks):
  the share of their opacity that the haze took up to the place (`haze`, `passMatter` in `fx_pall`) shows airlight
  (`pallAirLight`: vanilla's sky along the pixel from the sky/fog colours, added after `pallShown`), their opacity stays whole; quads and probes behind them take the real transmittance
  (`pall_front`, `fx_probe`, `mushTransmit` in `fx.vsh`): in rain the wall at 8 km does not stand as a dark ring on
  the horizon, and the sun quad never shows through it.
- The dust wave (all nuclear ground dust: `DustWallPass`, `include/dustwall.glsl`, `DustSources`): `dust-wave.md`.
- The nuke's fire storm is in the same pall passes (`client/nuclear/FireStorm`, `FireStorms`): at the blast slot the
  fire map is RGBA16F by cells of 32 blocks (R — flame, G — smoke presentation, B — it × column rise), with mip levels.
  The levels are themselves clusters of sources (instead of the list of lamps `FxLights` or clusters per frame): glow at
  height h — from the level where the cell ≈ 2h (and it fades with height — smoke under the point: to a fifth of the
  storm's top, three times; it shines to each by whiteness — more dust, less soot); the column — from the level of its
  width; at the ground, while the column is already a cell, — the four near cells (`texelFetch`), each with its own
  column at its own place (`fireSpot`): the columns stand apart and merge by ~65 blocks. Thinner than a third of a ray
  step the column is not read (`cone` in `storm` — the pixel's width or a third of the step): a column already
  step-wide, the ray either went straight through or passed by, and accumulation gave thin translucent grey streaks by
  day — "rain"; farther from the eye the columns come from the map's level with a width of a step, wide and soft. The
  column's edge is bent and torn into puffs by the same noise (the core is solid); wide smoke curls in puffs of the pall
  at the point (`Sample.clumps`, without its own sample); and the sunlight on the column's smoke fades in its own
  thickness toward the sun (a Gaussian column: across — a Gaussian, along — erfc through tanh; wide — to the edge or the
  top): soot scatters little, and without this shadow the column is a flat grey stripe. Above unburnt ground (the sample
  of a wide column from a level not finer than 64 blocks is zero) the columns and the noise are not read. The
  surroundings' glow (`fireAround`) — all of the map's fire (its copy 1×1) as a source the size of a city, 1/r² from the
  epicentre, with the dust's phase and extinction by haze from the zone's edge: without it the dust around a burning
  city glowed at night only above the fire, and from 2 km the city stood as a dark mass behind a kilometre of unlit
  dust. Smoke of the columns — in the same ray march of `fx_pall` (the storm frame `PallFireMin/Max`: its own grid up to
  half the steps with the ordinary ones already there, on top of them; ordinary steps stay the same on every ray: taking
  the frame's steps from the rest of the ray sampled the pall behind it coarser than beside it, and coarse steps pass more
  light through clumped dust, so the frame stood far away as a lighter rectangle); tornadoes (up to 4 in the frame, the
  near ones) — their own short march along the cylinder, merged into the ray when the step reaches the entry. Flame on surfaces — in `fx_pall_composite` by the world's depth: not nearer than
  `FireStorms.FLAME_NEAR` (it shows up to one and a half; there a spot of paint is visible, while real vanilla fire
  burns), not higher than Minecraft's clouds (`F[3].w`: clouds write depth, so without the cut-off the clouds "burned"),
  and beyond the edge of drawing without DH — on the terrain under the pall (`pallFloor`). The layer's quads take the
  fires' light from below (`fx.vsh`, `Sampler7/8`); they do not count the smoke of columns in front of a quad (only the
  pall's field). The even haze glow of the table, while the storm goes on, fades (×(1 − trust)): it is replaced by the
  glow from the map. The pall OFF — no storm.
