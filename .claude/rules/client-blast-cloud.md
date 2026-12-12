---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/CloudModel.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/FireballRadiation.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/Thermal.java"
  - "mod/src/main/resources/assets/incoming/textures/fx/particle/fireball*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/CloudModelTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/ShownLightTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/FireballRadiationTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/StrikeLifeLawTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/SootAlbedoTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/MatterProbeTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/ShapeProbeTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/Review1*"
---

# Conventional blast cloud model and fireball

The cloud law of ordinary weapons (`fx/smoke/CloudModel`) and the fireball. Ground dust: `client-ground-dust.md`; other
blast effects: `client-blast-fx.md`; preparation and sources: `client-smoke.md`; the volume that draws the cloud:
`client-smoke-volume.md`.

## Cloud law
- Sources of each term (the constants hold the numbers): charge heat after Church's 1969 clouds; fuel heat of
  combustion without the radiated share; rise by MTT thermals in stable air (α 0.285, top at π/N); fuel ball CCPS;
  soot is free carbon after Kistyakovsky–Wilson, `SOOT_SURVIVES` of it past the afterburn (open detonations,
  EPA/600/R-98/103), plus the fuel's yield, born along the ball's burning (`sootBurnt`, ⚠ an even burn rate); dust from
  the crater; spreading Briggs.
- Life is a·W^⅓ from strike footage and Church (`LIFE_SOIL`, `LIFE_BUILT`, `LIFE_AIR`; ground dust `SKIRT_LIFE` of it).
  A burst off the ground takes its life by its lofted dust's extinction share, full at `LOFT_FULL`: never a switch on
  any gram. Life ends by thinning to the 0.02 threshold (`CloudModel.thin`), never a cut.
- Clumps are Gaussians of mass (`CloudModel.blobs`); dust counts by extinction in kg of mix (`DustModel.K_MIX`,
  `extinctionAloft`: coarse settles, fine extinguishes).
- Cap colour (presentation, `CloudModel.CAP_SOOT_SEEN`): a fuel-carrying weapon's cap is 97–99 % soot by extinction
  (pool-fire yield on the ball's fuel), black at soot's ω'; only that share of the cap's soot draws in soot's colour,
  the rest in the cap dust's at the same extinction (`seenSoot`, `sootAsDust`), in the volume (`HeroShape`) and the
  matter rows (`FarBlasts`) alike; opacity, life and laws keep the whole soot. Held to strike footage: grey-brown.
  `SOOT_W` itself is shared with fire smoke and stays sourced.
- `SmokeGrid` is only the cloud sources' registry and clock: no eye-centred voxel grid. Fixed 8–32 m cells around the
  eye smear a cloud metres wide into cubes and soap.

## Fire body and its light
- Glowing gas (above the Draper point) is the ball, the fire body; the cap's smoke shows through by the share the body
  melts (`CloudModel.glowShare(K, sky)`: 798 → 1200 K, B(T) against the sky's light on smoke `SMOKE_SEEN`·sky from
  `FarView.skyLuminance`; exactly 0 and 1 beyond the 0.02 contrast threshold both ways, between by the log of the
  ratio). B/(B + s) never reaches 1, and the ball carries tons of dust: 0.04 % of it is a dark clump by day.
- Matter inside the glowing ball (stem, ground dust) takes the ball's temperature (`CloudModel.inBall`). Eye adaptation
  is not modelled: adapting to the ball drew cold gas near the eye at night as a black clump over it; temperature
  alone (no sky contrast) kept a ~1.3 t bomb's ball solid orange by day for 3 s.
- The ball's light outward is one flux (`CloudModel.emittedLight`: a grey body with the `FireballRadiation` budget ×
  `glowShare(K)`), taken alike by `FxLights`, the grid's smoke (`FarBlasts.fireballs`), the world (`FarBlasts.heat` →
  `HeatPass`) and the clouds' glow, independent of sky light (`ShownLightTest`). The body's contrast with day smoke is
  presentation of visibility, not of emission. Below the Draper point the flux fades smoothly within the budget.
- A launch cloud has no fire body: its hot cloud draws as smoke (else it vanishes).
- Budgets: HE visible 400–700 nm, η = 0.0024 of TNT energy (Khristoforov 2014, 0.95 kg TG; ⚠ transfer to other
  compositions and 10–500 kg); fuel whole spectrum, χr = 0.3 of the energy burnt in the ball (TNO; ⚠ estimate for a
  tank). HE impulse by t/m^⅓ is one triangle, front to 1/15 s/kg^⅓, decay to 0.2 (⚠ approximation of fig. 2b; the
  millisecond peak is folded into it; integral to 0.1/0.2 s/kg^⅓ is 0.15/0.24 % per the source). Budget and peak are
  checked at 20–240 frames/s with offset frame starts. HE blackness varies in time: impulse power / 4πR²Mvis(T); the
  fuel coefficient is budget over the integral of R(t), T(t), including the shared cooling tail when fuel burned last.
  Geometry sizes and times do not change for this.
- Particles keep an early return on the invisible body: hidden cooling balls by day take no `FxLights` (a presentation
  cut, not a cut of flux on the world; `FarBlastsTest.hiddenCoolingBallsDoNotEnterParticleLights`).

## Fireball frames
- Frames `fx/particle/fireball` burn from a simulation (CC0 "Gasoline Explosion", JangaFX EmberGen;
  `tools/bake_fx/bake.py fireball-vdb`, Blender: soot absorbs and emits by Kirchhoff at its own temperature). ⚠ The
  EmberGen field has no units: its burning 90th percentile is set to 1800 K (surface emission ~314 kW/m², CCPS
  200–350). `fireball.json`: frame time in fractions of burning, colour temperature, `half` (half-size in ball radii).
- Atlas exposure is presentation (`pack.py` `film_exposure`, `film`: ACES per channel, the burning ball's 95th
  percentile at 0.60 of white for all frames, channel coupling above white). Exposed by 1 − e^(−x) against a far
  brighter white wall the ball cuts to a flat yellow disc; a Mantaflow bake gives a smooth ball without puffs
  (`FxAtlasTest.fireballFramesMatchTheBake`: frame fire on screen 0.33–0.75). Light and glare stay the model's black
  body, never brighter than the frame's fire on screen.
- Frame choice by the model ball (`FxAtlas.fireballFrame`: burning by time, cooling by temperature), size its radius.
  48 frames: 32 burning, equal in time to the simulation, 16 cooling to the last glow (10 frames over 2–3 s showed a
  still silhouette). 256², top never rotates (variety by mirroring u); neighbour frames blend in one fragment along
  motion vectors (`fireballv_*`, 128², Farneback; `fx.fsh` `fireFrames`) with multiplied alpha: two weighted squares dip
  in brightness.
- A frame holds all its matter (`half` × r): a circle cut the cooling soot into a ghost sphere
  (`FxAtlasTest.fireballFramesHoldAllTheirMatter`). Render 512², 256 samples, no adaptive sampling
  (`coolingSootIsNotGrainy`: the denoiser leaves 32-sample soot speckled). `pack.py` keeps alpha at least the on-screen
  brightness: a thin fringe reddens and darkens instead of a muddy mix with sky. The glow around fire is `FxBloom`,
  not a halo sprite.

## Cooling and handoff
- After burning the ball cools by drawing in air (`CloudModel.cooling`: MTT thermal from the ball's radius and
  temperature at burn end; radius from the CCPS ball to the heat-holding volume, `CloudModel.handoff`); light is that
  temperature's black body down to the Draper point.
- The cooling ball's soot passes into the cloud-thermal's layers over the same cooling: all at once drew a dark dome in
  one tick (`CloudModelTest.sootCoverageChangesContinuouslyFromBallToCloud`). The smoke share at the body goes by
  opacity, not mass: by mass 1 % already drew solid soot, a dark halo before a missile's ball
  (`fireballFadesWithoutSteps`).
- The ball has one place for everything (`ballX`/`ballHeight`/`ballZ`: puffs, sprite, light and heat carry the smoke's
  wind). The fuel ball grows from the ground, centre rising exactly to 0.75·D at burn end
  (`fireballGrowsFromTheGroundWithoutJumps`, `fireballAndItsSmokeShareOnePlace`). An air burst's products ball sits at
  the burst point (`heBallHeight`: 0.45 R·(1 − hob/R)), not a hemisphere.
