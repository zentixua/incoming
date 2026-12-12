# Nuclear mushroom and fireball render

Design notes behind the client mushroom render (`client/nuclear/MushroomField`, `NukeRenderer`, `NukeExposure`,
`shaders/include/mushroom.glsl`, `mush*` in `fx_pall.glsl`). The working rules are in `.claude/rules/nuclear-client.md`;
the laws (rise, fireball, lifetime, stem dust) are in `nuclear/model/` and `.claude/rules/nuclear.md`.

## Look and light
- The mushroom is a volume in the pall pass (`fx_pall`); laws `MushroomModel`, `BlackBody`, `CloudModel` (`nuclear.md`).
  Table `MushroomField`; shader `include/mushroom.glsl` + `mush*` in `fx_pall.glsl`; Java law copies checked by
  `MushroomGlslTest`. Billows: noise channel B domes; stem: R-channel patches. Water column: smooth-minimum union.
- The jet hollow (`MUSH_HOLLOW_*`) is subtracted by smooth maximum, only removing matter
  (`MushroomGlslTest.capRollKeepsRimAndBounds`). Edge mixing `MushroomModel.edgeShare`.
- Surface pattern is baked (`NukeBallSurface`, `textures/fx/nukeball.bin`, `tools/bake_fx`: Mantaflow hot-gas bubble);
  it follows the rise in fireball radii (`surfaceRise`, one pattern for all yields) and gives way to billows `SKIN`
  during rollup. The bake uses a 1 m sphere: Mantaflow buoyancy is per cell, a 200 m one does not rise.
- Fireball light on its surroundings is a Lambertian sphere at black-body brightness (`MushroomModel.light`, L·R²/d²) on
  stem, skirt, column, particles (`FxLights`), world (`MushroomField.balls`), glare (`NukeRenderer.fireballs`), amber
  sky (`NukeSky.amber`; glare uses weather at burst, `Detonation.visibility`, `ThermalModel.transmittance`), dust, pall
  and Wilson cloud (`CloudPuffs.pallLight`). It stays in frame measure (real brightness, beam through dust e^(−τ));
  capping it to on-screen sphere brightness kills the night haze glow and the day orange ground light.
- Matter cannot exceed screen white: at pall ray end overbrightness becomes pixel coverage (cover·L) added over what is
  behind; transmittance stays real. Otherwise a sphere in distant haze is a pale patch in the day sky.
- Emission (`mushAt` → `emitted`) gets fireball exposure and a film curve (presentation; `NukeExposure` ↔
  `mushBallGain`, `mushFilm*`, constants and fit in `NukeExposure` javadoc): exposed for the visible surface (cap-edge
  temperature, not core), only while the sphere is a sphere. The ring share (`filmShare`) hands over to the `pallShown`
  path only once the surface through air is dimmer than a few noon whites (`filmShare(roll, lit)`: above ~50 kt rollup
  precedes cooling; `NukeExposureTest.bigCapsDoNotBlowTheFrameAgainAtRollup`). Blend finished images, never emission.
- Shader and its Java copy (`NukeExposure.pixel`) are edited together: `shaderBlocksAreWhatTheJavaCopyModels` compares
  whole `fx_pall` blocks, `silentShaderEditsFailTheCheck`, `rolledCapIsComposedAsBeforeThroughHaze`,
  `fireballKeepsItsPatternFromOneToFiveSeconds`.
- `mushBallCap` (≤ on-screen sphere, then L·R²/d²) only for the Wilson shell (else a white disk at 0.5–1 s) and
  glare/veil (`NukeExposure.capShown`). Droplet phase near the sphere averages its disc (`hgDisc`): a point peak makes
  the shell outshine the sphere.
- Flash frame `NukeFlash.overexposed` (DESIGN-nuke §6); eye veil from the pulse maximum. Volume noise is prepared at
  world entry (`IncomingClient.login`), because `/incoming nuke now` gives no warning. Day world shadow:
  `fx_mush_shadow`.

## Render details
- Far clip is `renderDistance × 4`: sphere and sky beyond are compressed (`NukeRenderer`).
- Slots (`MUSHROOMS`) go by screen share: `MushroomField.body` bounds each part by an octagonal prism around the drifted
  axis over its own heights, `screen` measures the union of the parts' near-cut silhouettes through the layer's
  eye-relative view-projection (bob, zoom) row by row, retention `KEEP` (`HELD` per view); shadow-only ones fill what is
  left (`describe` lists slots in `SCENARIO shot … nuke:`). Summed part areas overcount and misrank; square boxes let a
  diagonal corner enter the view 90° off axis; a whole-shape box ranked by angle starves the centre mushroom
  (`MushroomSlotsTest`).
- The table epicentre is (x, z, ground y) like the pall slot: shaders read `t0.xzy`.
- The stem has no floor (a floor clears ground below the horizon): world depth ends rays; outdoor air only
  (`pallOpenHere`). Light/shadow paths end 5 % of height under ground zero, `mushTauOf` adds the stem below
  (`MushroomStemFloorTest`, `tools/mushroom_stem_floor_gl.py`).
- Sun depth from the mean field flattens the cap: the nearest 0.75 tile uses real billows (`mushSunTau`). Eye depth for
  skylight is ray-traversed (`gTauEye`). Empty steps need frame jitter.
- Fire under the mushroom comes from `FireStorm.meanFlame`, not the haze table (that has no water: orange over sea).
- Distant mushroom: Koschmieder (`pallAir`), L = T·L_cap + (1 − T)·airlight, cap opacity whole. Airlight
  (`pallAirLight`) is vanilla's sky along the pixel without sun, moon and stars (`getSkyColor`, `FxLayer.fogColor`).
  Never sample the frame: it carries the sun and nearby blocks into the cap. Alpha is matter transmittance only
  (`hazeNeverShowsWhatLiesBehindTheCap`, `opaqueCapNeverShowsTheSunNorItsNeighbours`). Haze thins with altitude, rain
  and storm do not (the cap is invisible in a thunderstorm).
- Cap matter: droplets and NO₂, no colour clock (`capDrops`/`capNo2`, DESIGN-nuke §1.3); soil adds gray `CAP_DUSTY` only
  if the sphere touched land; delta-Eddington. Outside ochre, transmitted reddish brown, reflected never reddish brown
  (`MushroomFieldTest`). Trough walls use hemispheric-mean closure (`mushWallR`, Toon et al. 1989): Eddington R∞ < 0 at
  ω' < 1/(4 − 3g'). Steam mixes by extinction-weighted ω' (`STEAM_SHARE`), never screen blending.
- Stem and skirt are local dust (`NukePall.DUST`; stem table built in background). Ground under them is the layer top
  (`MushroomField.groundUnder`, e^(−2kτ)), not bare ground; sun on pall under the cap passes its shadow map
  (`pallSunAt`). A gray stem by day is cap shadow. Stem jets rise with `MushroomModel.stemRise`; storm smoke top under
  the mushroom is `PallField.hazeTop`, storm columns rise to it in pall too (`FireStorms.slot`).
- Stem foot inflow (`MushroomField.foot` ↔ `mushFoot*`, `MushroomGlslTest.footMatchesJava`): corner flow ψ = x·z; band
  top/√(1 + (h/top)²), layer + inflow = σ/(1 + (h/top)²) (no step at carpet top), tapering into the wall by `footMerge`;
  inflow share `DustModel.stemShare` is band width, not density; no carpet dust above the inflow front; stem and inflow
  are one dust (`mushDense`). Never truncate the band by density: a flat-topped "cartridge case" ledge appears. Inflow
  light is shared with the carpet via prepass `fx_pall_foot` (raw HDR), constants via `mushLoad`; separate stem lighting
  makes a bluish bell. `FootColumn` subtracts dust above the band edge so hills are not shadowed (`FootColumnTest`).
  Flow map `carpetFlow`: two half-cycle offset segments (Vlachos 2010), displacement ≤ ⅓ tile. `StemFootTest` (no steps
  or voids; unchanged above merge) holds the slope bounds. Planar corner and height decay (est.).
- Rays stop past 12 dust optical depths along the ray (`pallClip`, `PallEyeTau`), never closer than half a billow tile
  (the eye may sit in a gap); an eye-local 12/σ cutoff hides the mushroom under thin dust. Mushrooms ignore the cutoff;
  pall OFF never cuts.
- Texel 12: `frame` writes churn to w, `fire` writes rgb keeping w. Churn is a function of detonation age, never
  accumulated (seek and late entry match).
