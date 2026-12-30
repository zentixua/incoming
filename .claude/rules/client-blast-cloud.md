---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/CloudModel.java"
  - "mod/effects/src/blast/java/ua/zentix/blast/law/Fireball.java"
  - "mod/effects/src/blast/java/ua/zentix/blast/law/Radiation.java"
  - "mod/effects/src/blast/java/ua/zentix/blast/law/Thermal.java"
  - "mod/src/main/resources/assets/incoming/textures/fx/particle/fireball.json"
  - "mod/effects/src/blast/resources/assets/zentix_effects/textures/fireball/**"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/CloudModelTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/ShownLightTest.java"
  - "mod/effects/src/test/java/ua/zentix/blast/law/RadiationTest.java"
  - "mod/effects/src/test/java/ua/zentix/blast/law/FireballTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/SootAlbedoTest.java"
---

# Conventional fireball

One fireball for ordinary explosions and strikes: size, rise, temperature, light, heat and burn times are the explosions library's `Fireball`; `fx/smoke/CloudModel` adds to it what only a strike has (crater fuel, the vapour, the target).
Who draws it: `BlastClient.fires`. With Incoming an ordinary explosion gets the same event as a strike (`FarBlasts.ordinary`, silent: picture, glare, light on land, front, far sight); without it the library's `FireDraw` draws the same law. The smoke and
dust it leaves are the matter engine's (`matter.md`), given by the explosions library's laws (`blast.md`; `client/matter/source/Burst` only names charge, fuel, ground and crater); other blast effects:
`client-blast-fx.md`.

## Law
- Sources of each term (the constants hold the numbers): charge heat after Church's 1969 clouds; fuel heat of combustion without the
  radiated share; rise by MTT thermals in stable air (`Thermal`, α 0.285, top at π/N); fuel ball CCPS; spreading Briggs. `Thermal`
  shares bounded immutable rise tables keyed by buoyancy, initial acceleration, minimum radius and stratification.
- `CloudModel.life` is the time its fire, hot gas and crater fuel are worth following, not the smoke's.

## Fire body and its light
- Glowing gas (above the Draper point) is the ball, the fire body; it melts into the engine's smoke by the share it
  still glows (`Fireball.glowShare(K, sky)`: 798 → 1200 K, B(T) against the sky's light on smoke `SMOKE_SEEN`·sky from
  `FarView.skyLuminance`; exactly 0 and 1 beyond the 0.02 contrast threshold both ways, between by the log of the
  ratio). B/(B + s) never reaches 1, and the ball carries tons of dust: 0.04 % of it is a dark clump by day.
  As it melts its own soot goes with the fire and is lit by it (`fx_pixel.glsl` `ballSoot`): black, or gone before the fire, it showed the sky as a blue film.
- The ball's light outward is one flux (`Fireball.emittedLight`: a grey body with the `Radiation` budget ×
  `glowShare(K)`), taken alike by `FxLights`, the world (`FarBlasts.heat` →
  `HeatPass`) and the clouds' glow, independent of sky light (`ShownLightTest`). The body's contrast with day smoke is
  presentation of visibility, not of emission. Below the Draper point the flux fades smoothly within the budget.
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
- Frames `textures/fireball` (one copy, the blast library's; both draw it) burn from a simulation (CC0 "Gasoline Explosion", JangaFX EmberGen;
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
  motion vectors (`fireballv_*`, 128², Farneback; `fx_pixel.glsl` `fireFrames`) with multiplied alpha: two weighted squares dip
  in brightness.
- A frame holds all its matter (`half` × r): a circle cut the cooling soot into a ghost sphere
  (`FxAtlasTest.fireballFramesHoldAllTheirMatter`). Render 512², 256 samples, no adaptive sampling
  (`coolingSootIsRenderedWithoutGrain`: the denoiser leaves 32-sample soot speckled). `pack.py` keeps alpha at least the on-screen
  brightness: a thin fringe reddens and darkens instead of a muddy mix with sky. The glow around fire is `FxBloom`,
  not a halo sprite.

## Cooling and handoff
- After burning the ball cools by drawing in air (`Fireball.cooling`: MTT thermal from the ball's radius and
  temperature at burn end; radius from the CCPS ball to the heat-holding volume, `Fireball.handoff`); light is that
  temperature's black body down to the Draper point.
- The ball has one place for everything (`ballX`/`ballHeight`/`ballZ`: sprite, light and heat move with the wind). The fuel ball grows from the ground, centre rising exactly to 0.75·D at burn end
  (`fireballGrowsFromTheGroundWithoutJumps`, `fireballTravelsWithTheWind`). An air burst's products ball sits at
  the burst point (`Fireball.onGround`: 0.45 R·(1 − hob/R)), not a hemisphere.
