# Design proposal: the first seconds of a nuclear burst — light, eyes, sound

Status: 4.1, 4.2, the eye's veil of 4.3, 4.5 and 4.6 are in the mod; the lit air and corona of 4.3 and 4.4 are not. Section 3 is the state before all of them.
Scope (Artem, 27.11.2026): the whole first-seconds experience of a nuclear burst, first of all the fireball's light,
judged by AGENTS.md's concept: the picture is the judge, physics is the frame, presentation free within plausibility,
nothing reality lacks. Target reaction: "wow, this is insane, run".

## 1. The reported symptom
Artem, in creative, 27.11: the flash blinds him for the first seconds, then the blindness ends abruptly and the fireball
is there at once. In its first seconds the ball reads as a bright, high-contrast texture pasted on the scene: it does
not light its surroundings like a second sun, there is no radiance, no rays.

Reproduced on `main` (cf465e85c) in the sandbox: flat world, 15 kt airburst, creative player at eye height, vanilla.
Also reproduced under the host's shader pack from a release-candidate take. Section 3 gives the numbers and frames.

## 2. Real fireball light, first 0.1–10 s
Sources:
- Glasstone and Dolan, *The Effects of Nuclear Weapons*, 1977 (G&D);
- eyewitness accounts from Trinity, Hiroshima and the Nevada troop exercises;
- the declassified LLNL/EG&G test films.

Reference frames and clips stay outside the repository. The numbers below are measured on them with the same scripts
as our frames, inside the picture area (one film is pillar-boxed). The films are edited and their playback speed is
unknown, so a reference "time" is a position in the clip, not an age after the burst.

**Light.**
- The first pulse (milliseconds) and the second maximum (0.14 s for 15 kt, 0.5 s for 300 kt; G&D §7.85) merge into
  one blinding flash to the eye. 80 % of the heat is out by ten times that: 1.4 s for 15 kt.
- At the second maximum, the light on a surface facing the ball is about 1,200 / 190 / 21 times noon sunlight at
  2 / 5 / 15 km for 15 kt (P_max = 3.18·W^0.56 kt/s over 4πD², G&D §7.85, before air losses).
- The mod's own model gives 1,045 / 150 / 11.5 after the air losses of a clear day, with the 592 m burst height. Its
  bare source (7,700 K at the maximum radius) is about 25 % above the G&D power before the air; the comparison holds
  within that.
- The spectrum is sun-like (G&D §7.01), so this is visible light: for a moment the ball is a second sun hundreds of
  times stronger than the first.
- It falls fast as the ball cools. In the model at 2 km: 158 noons at 0.5 s, 21 at 1 s, 1.2 at 2 s. At 15 km: 0.24
  noon at 1 s.

**What the light does to the world.**
- Everything facing the ball is lit: "darkness to brilliant sunshine in an instant" (Lawrence, Trinity); "a sheet of
  sun" (Tanimoto, Hiroshima).
- Direct light casts shadows pointing away from the ball: Hiroshima's flash shadows were used to find the burst point
  (G&D §7.44–7.45).
- Scattered light comes "from all directions" (G&D §7.19), so the air, the haze and the sky glow too.
- Colour runs blue-white, then yellow, orange, red-brown (Feynman, Serber).

**What films show.**
- Every camera was overexposed at first (Sandia, Benjamin: "the first pictures were overexposed"). After the white-out,
  the ball sits inside a soft glow several radii wide: halation in the film and the lit haze.
- **Trinity** colour film (before dawn): the ring at 2 ball radii is 0.21–0.33 of the ball, and 0.09–0.16 at 3 radii.
  It shrinks to 0.02 as the ball cools. The ball is 8–48 times the sky and ~50 times the ground, which is lit red.
- **Plumbbob Priscilla** colour film (just after sunrise, from far away): the ball is 2.1–4.0 times the sky and 8–9
  times the ground. The ring at 2 radii is 1.6–1.9 times the sky beside it: the haze around the ball glows white.
- **Upshot-Knothole Grable** colour film (15 kt, morning, daylight). For several seconds of the clip, with the cap
  already risen over its stem, the whole frame carries a uniform pale lavender cast: contrast 1.4–3.3 and saturation
  0.17–0.36, against 3.2–6.3 and 0.35–0.44 later in the same clip. The ball's light falls more than ten times over
  those frames while the cast holds, so the cast is the film (fogging, flare, the print), not lit air or an eye. It is
  film look, not a target for the light.

**What people perceive.**
- Flash blindness: seconds to minutes, worse at night (G&D §12.83–12.84). Serber, 20 miles, naked eye before dawn:
  "completely blinded", vision back after 20–30 s. An afterimage (Feynman's "purple splotch"). Through welders'
  goggles: blinded "for an instant". The blink (0.25 s) is too slow for a 15 kt pulse (G&D §12.87).
- Heat on the skin facing the ball within the first second ("like an oven door", Trinity at 10 miles). Derived from
  Hardy's pain threshold (0.22 cal/cm²/s): pain within ~5 km for 15 kt.
- Silence: nothing is heard until the blast arrives at sound speed. "Almost no one in Hiroshima recalls hearing any
  noise" (Hersey); at Trinity, 27–90 s by distance; Spindel: "the most intimidating minute I have ever spent".
- Shaking comes with the ground shock and the blast, seconds after the flash. Apple II trench, 1955: flash, heat,
  then "the earth suddenly jumped", then the blast "like a freight train". People were knocked flat only by the blast.
- Fear and awe: "They've miscalculated and blown up the whole world" (Apple II), "the end of the world" (Castle Bravo
  sailor). No account found reports dizziness or swaying at the flash.

Film: *Oppenheimer* (2023) builds its tension on the real 30–40 s of silence before the shock. Silo S3E09 blinds and
deafens at once: the blinding is real, the instant deafening at a distance is not.

## 3. Ours on `main`
Takes:
- Sandbox: flat grass, 15 kt airburst, creative player at eye height, 1280×720, vanilla, CPU renderer.
- Cameras 2, 5 and 15 km from ground zero, and 40 m behind two houses and three oaks with the burst 2 km beyond them.
- Day and night; frames at fixed ages from 0.03 s to 10 s, and 30 fps sequences from the burst to the blast.

Measured in linear light: ball core, sky corner and ground patch inside the picture, the ring around the ball, and the
frame's contrast and saturation.

| What the frame shows | Number | Code that makes it |
|---|---|---|
| White frame, then the scene back within ~0.6 s | 2 km, night: frame mean ~0.9 at 0.4 s, 0.27 at 0.75 s, 0.13 at 1.0 s | `NukeFlash.overexposed`: X = K^(e^(−u/0.2 s)) after the second maximum; `NukeLight.update`: one 0.2 s constant up and down |
| Nothing after that in creative | no veil, only the orange retina spot | `NukeFlash.eyes`: creative and spectator get no dazzle |
| In survival, a flat veil for up to tens of seconds | veil 0.9 opacity, (1 − t/T)² over `EyeInjury.dazzleSeconds` (up to 60 s by day, 600 s at night; weaker below 10 s); grey by day, black at night | `NukeFlash.veil`: one uniform fill, which hid the whole picture when tried in creative (mock round 1) |
| No glow around the ball once the frame settles, by day | ring at 2 radii / sky beside it: 1.0–1.07 (Priscilla 1.6–1.9); glare 0.007 of white | `NukeRenderer.fireballs` → `FarSprites.glare`: glare and veil sized by the ball's film-curve value and capped by it (`min(HALO, SCATTER·seen)`, veil radius ≤ 10°); the nuclear ball is not in `FxBloom` |
| No lit air: the frame keeps its full daylight contrast | contrast 6.5–8.5 at 0.64–1.5 s against 9.8 in the same scene unflashed | the ball's light is added only to faces, at the flash exposure, over the unchanged daylight; no lit air, no wide eye veil |
| The ball itself is a mid-bright disc | white for ~2 s, then yellow and orange with its pattern readable | `NukeExposure`: the ball on the film curve K·L^β, by design, to keep its pattern |
| A darker ring around the ball by day | Wilson shell visibly darker than the sky beside it (0.75–1.5 s), as a blue-grey dome under the shader pack | the shell's ball light is capped to the ball's on-screen value (`mushBallCap`) while its sun and sky light and the sky behind it keep the daylight exposure |
| The world not lit like by a second sun | the ground gets at most about one noon from the ball | `fx_nuke` `relit`: world × kept + albedo × F × exposure; the daylight never passes through the flash exposure |
| No shadows from the ball | — | `ballLight`: "no terrain/building shadows" by design |
| Sky: white, amber ~1 s, blue again by ~2 s | — | vanilla sky flash, `NukeSky.amber` |

Under the host's shader pack the same holds, more strongly. The take is a Flashback export from the 3.14.0 release
candidate in a copy of Artem's instance with his options and shader pack: 15 kt at 1.65 km over water, by day.
- For the first seconds the sky and clouds keep their ordinary daylight and the water is only tinted peach.
- The ball is a crisp golden disc inside a dark blue-grey Wilson dome; ball/sky 1.7–2.6.
- The relit foliage turns neon green from 0.5 to 2 s: the relit path under the pack.

At night `main` works far better: the ring at 2 radii is 0.14–0.27 of the ball at 2–5 km (Trinity 0.21–0.33), and the
ground and sky are lit orange. The defect is mainly a daytime one, plus the abrupt end of the flash at any time of day.

The cause in one line: physics gives the light (the model's thousand noons at the peak at 2 km is right within 25 %),
but the frame shows it through separate cameras:
- the ball has its own exposure, set to keep its pattern;
- the world keeps its daylight exposure and gets the ball's light only as a small addition;
- the glare follows the ball's camera, not the light that reaches the eye;
- the 0.2 s auto-exposure ends the flash long before an eye would.

## 4. Proposal
One idea carries it: **the frame sees the burst through one eye.** The light the model already computes reaches the
world, the air and the glow through one exposure. The eye's own after-effects are drawn over the picture and never dim
it. No new physics: every change is in how the frame shows light the model already has (concept 3). Each is a fix of
code that exists, not an effect painted on top.

**Core (small):** 4.1–4.3, then 4.5. 4.6. **Later, if wanted:** 4.4.

### Mock
A throwaway probe branch, `fireball-light-probe`, never merged. Its last round draws 4.1 on the world and sky terms
and the eye's veiling glare of 4.3, plus the screen-space part of 4.5. It is shown in the clips beside `main`.

Measured by day at 2 km with the same scripts as the references. The ring is taken at 2 ball radii, with the ball's
radius from `main`'s take of the same geometry:

| | contrast at 0.75–1.5 s (unflashed scene: 9.8) | ring at 2R / sky, at 1–1.5 s | ring at 2R / ball | ball pattern (variation in the disc) |
|---|---|---|---|---|
| `main` | 7.8–8.5 | 1.04 | 0.62–0.70 | 0.11–0.13 |
| mock, last round | 4.3–8.4 | 2.6–2.8 | 0.96–1.3 | 0.19–0.25 (incl. a mask crescent) |
| Priscilla | — | 1.4–1.75 | — | — |
| Trinity | — | — | 0.15–0.33 | — |

The mock lights the day and keeps the ball's pattern, but its glow is too strong: about twice Priscilla's ring over
the sky, as bright as the ball at 2 radii. Its disc mask is analytic and leaves a dark crescent where it misses the
drawn ball. The implementation masks by the ball's drawn coverage, as the bloom pass does, and tunes the veil's
strength to the gate of section 8.

**Not in the mock:**
- the afterimage and pale-eye overlay of 4.2;
- the aureole, the halation and the shafts;
- the hand and the pall matter terms of 4.1;
- the water path;
- the mock dims the amber sky by day, which the real change must not.

**Mock rounds:**
- Round 1 gave creative players the present dazzle veil: a beige-grey screen.
- Round 2 fully adapted the frame: the day turned black.
- Round 3 dimmed the daylight without raising the ball's light: a slate dusk.
- Round 4 lit the day but erased the ball's pattern under the glare, and darkened the night sky.
- Rounds 5–6 apply the exposure by day only, keep the night as `main`, and keep the glow off the ball's own disc.

The two reviews measured each round. Their findings are why the proposal reads as it does.

### 4.1 One exposure for the world by day (physics; how far the frame follows is presentation)
- **Cause:** the ball's light at the eye, F in noon whites (`FlashLight`, summed in `NukeLight`). Anchored to the eye.
  Ends as F falls: about 2 s at 2 km for 15 kt.
- **Change:** by day, one frame exposure E_f = E₀·r^½, where r = E/E₀ is the flash exposure against the unflashed
  one. Every term on screen passes through it, each consumer named:
  - the composite's world: the daylight `kept` × r^½, the ball's added light × r^−½;
  - the sky pixels and the vanilla clouds × r^½;
  - the amber sky and the aureole (4.3), already in flash-exposure units, × r^−½;
  - the matter (the engine's light): their sun and sky terms × r^½, their ball
    terms × r^−½;
  - the layer quads (`FarView.exposure`) and the first-person hand. Vanilla draws the hand after the composite, so it
    needs its own pass.
- **Result:** faces toward the ball blow out white and the ordinary day steps back behind the light. Then the frame
  returns at the present 0.2 s camera follow.
- **At night nothing changes.** `main`'s night works (section 3): a dark-adapted view already takes the ball's light
  in full.
- **Presentation:** the power ½ for a flash, one marked constant like the fire film curve's `FOLLOW`. A lasting light
  is followed further: the power moves to 0.85 as the eye adapts (`NukeLight.FOLLOW_LASTING`, time constant 4 s both
  ways): held at ½ through a megaton's ten-second pulse the world and dust the ball lights stand at 3–9 whites for 15 s
  at 4.5 km from 1 Mt, one flat white and orange fill; a 15 kt flash keeps at least 0.8 of its square-root brightness. A
  world pixel far above white washes toward white (`pallWashWhite`), never to a neon copy of its hue; conventional light
  on the world (a few whites at most) keeps the hue-kept ceiling. Full adaptation turns the
  day black (mock round 2), none shows nothing (`main`). Its weight follows the sky's ambient light (`FarView.ambient`),
  1 by day and 0 at night.
- **The frame is held by what the land on it gives back** (`NukeLight.metered`, `fx/layer/BallMeter`). By the square root alone what faces the ball stands at 25-60 whites and even its shade is white, so far over
  white the frame follows further (`BLINDING`). How far is metered as cameras and games do it, by the logarithmic mean of the picture
  ([Reinhard et al. 2002](https://users.cs.utah.edu/docs/techreports/2002/pdf/UUCS-02-001.pdf), eq. 1): `fx_nuke` answers in 32 by 18 places what share of the ball's light the land there gives back, read some frames
  later without waiting. An open field is the measure (`FIELD`: .052 of a wall that faces the ball, as measured at 1000 m). Held by that wall alone, a street 490 m from 15 kt, whose walls stand along the light and
  in shade and give back a quarter of what a field does, was nearly black under a ball that fills half the sky. The haze and the wave's dust before the land are left out: they show themselves instead of it.

  | 15 kt on the ground, noon | whites on a wall that faces the ball: by the square root | held as a field | held as metered |
  |---|---|---|---|
  | field, 1000 m, .5 / 1 / 2 s | 42 / 13 / 9 | 5.9 / 2.9 / 2.9 | the same |
  | street, 490 m, .5 / .6 / .75 s | 87 / 57 / 37 | 6.7 / 4.6 / 3.5 | 16 / 15 / 14 |
- **To the screen.** By day the bright end is drawn together under white by one share for all channels (`pallPeak`, the curve of the
  [Khronos PBR Neutral](https://github.com/KhronosGroup/ToneMapping/tree/main/PBR_Neutral) tone mapper with an earlier knee): cut off at white, lit land lost its blocks. Only by what the ball adds: snow and far haze stay as they are at its first
  and last light. By night, and with the flash switched off, it is cut off as before.
- **Under a shader pack** the frame has been through the pack's film curve, so what it shows is no plain colour: the light is taken back through the curve, the ball's added, and both shown through it again
  (`packLit`; x / (1 + x), Reinhard's eq. 3, which is within .06 of Photon's own curve from a third of white on). The daylight in the pixel is dimmed as the sky beside it is, and only what the ball adds bends the curve. Multiplied as a colour, Photon's sunlit dirt (.36 of white against .24 of Minecraft's own) was a flat orange
  at the limit of red in a third of its pixels a second after the flash.
- **Earlier complaint (18.10):** "in the first seconds the second sun gives sharp shadows across the entire map". The
  fix gave faces turned away scattered and ground-reflected light, so the world is white at the peak and a face toward
  the ball is 5–6 times a side face by 2 s (`NukeGlslTest.ballLightsWhatFacesAway`). 4.1 keeps that law: faces
  turned away get the same scattered light × r^−½. A new screen-level check holds the toward/away ratio on screen to
  the test's at its geometry (15 kt, 4 km). The old test checks the model, not the screen.
- **Mist round the ball** (`fx_rings`): before the open sky it takes nothing of the sky away (mist gives back what it scatters), so it is never darker
  than the sky beside it, by day, under the flash or under a shader pack; the sun's and the ball's light come on top, added as light. The ball's
  light falls off in full and only then goes under 0.85 of what the picture shows of fire at that temperature (`NukeRings.shown`, fitted to night frames), so mist dims and reddens with it, and mist and ball never become one white disk
  (`CondensationRingsTest.neverOutshinesTheBall`).
- **Where:** `fx_nuke` (`relit`, the sky pixels), the engine's light on matter, `NukeLight`
  (the ratio and its weight), the hand, `FarView.exposure`.

### 4.2 The eye: flash blindness drawn over the picture, recovering at an eye's pace (physics: bleaching; its look is presentation)
- **Cause:** bleached photopigments (G&D §12.83). The dose at the eye is already computed (`NukeLight.sample`: distance,
  line of sight, openings, weather), and so is its recovery time (`EyeInjury.dazzleSeconds`: 10 s at the edge of the
  flash-blindness range, up to 60 s by day and 600 s at night).
- **One eye state, an overlay only.** A bleached share B from that dose, fading by that law, drives one GUI post pass
  over the finished picture. It never lowers the frame's exposure: an exposure tail would hold the world dark while the
  ball's light falls fifty times within a second, which is how mock round 3 darkened the night. The pass draws:
  - a strong afterimage where the ball was on the retina: white-yellow first, then a coloured negative (Feynman's
    purple), by then a faint stain without a core (`NukeFlash.LATE`): bright, it hung over a street as a violet lamp. It is larger than the ball, follows the gaze, and grows from the existing retina spot;
  - lifted blacks, lower contrast and colour, each at most a bounded share of B: Artem's "pale screen". The world
    always stays visible through it;
  - the bleached eye's own glow first: a white clearing that holds for 0.5 % of the dazzle time (at most 0.3 s) and
    fades over 0.7 s. Facing the ball (its image on the retina) at full strength; turned away, from scattered light
    alone, a third. The positive afterimage of an intense flash lasts seconds, and the spot carries that.
  - In the sandbox the full view could take far less than first planned. A 2 s near-white hold with desaturation 0.75,
    and then a 0.6 s hold with desaturation 0.35 and a night dimming of 0.4, turned the frames of the second sun into a
    pale card by day and killed the orange-lit night; a desaturation of 0.15 with a dimming of 0.25 still turned the
    night brownish grey. The full-view part is now a light desaturation by day (≤ 0.15) and the white clearing; at night
    only the clearing, so the orange-lit night keeps its colour. The afterimage spot, local and colour-shifting, carries
    the long dazzle.
  - The film's white-out is overexposed film and is not a target (Artem, 27.11).
  - Near-white seconds for 15 kt (lift ≥ 0.4) after the pulse maximum: about 0.6 s facing the ball at 2 km and 0.4 s at
    15 km; turned away, none beyond the white frame itself.
- **It replaces** the uniform grey or black fill at 0.9 opacity (`NukeFlash.veil`), which erased the picture (mock
  round 1). The white frame of the flash itself keeps its present 0.2 s camera catch-up, so the end of the white is
  carried by the afterimage and the pale view, never by a cut.
- **Creative players get it too.** Flash blindness is perception, not injury: a creative player cannot be hurt, but
  has eyes. Spectators and replay viewers stay a camera, without it. Permanent retinal burns stay survival-only.
- **Night:** the long night dose (up to 600 s at the full bleach) applies in creative as in survival: the white clearing
  and the afterimage, whose own time (5–30 s) is the existing retina-spot law. The `flash` client setting and calm mode
  scale or disable it, as they do every flash path today.
- **Where:** `NukeFlash` (the veil as a post pass shaped like `Concussion`'s `PostChain`; `eyes`).

### 4.3 Radiance: a glow around the ball, as bright as the ball is (physics: eye scatter and lit air)
- **Cause:** the ball's true brightness against E_f. Anchored to the ball and the eye. It ends as the ball cools: the
  glow shrinks with brightness, as on the Trinity film (ring at 2 radii 0.3 of the ball at the brightest, 0.02 late).
- **Change 1, the eye's veiling glare.** It is sized by the ball's real light at the eye × E_f, with the
  Stiles–Holladay tail (10·E/θ², falling faster beyond 30°) instead of the present 10° cap. It ends under the ball's
  torn edge, inside its law's radius (ended there, a dark ring stood round the ball): the existing rule of the bloom
  pass, no glow over the glowing body. So the ball shows its pattern
  (`NukeExposureTest.fireballBlindsAndThenKeepsItsPattern`). Its peak stays below the
  ball's on-screen value, with the half-step noise the bloom and the smoke veil use against 8-bit rings. By day the ball's
  exposure alone leaves it none from 2 s: while the ball blinds, `NukeExposure.halo` keeps a modest glow (presentation; the
  wide white halo on film is mostly the film's own).
- **Change 2, lit air (aureole).** The air along each view ray scatters the ball's light forward (G&D §7.19), with
  Henyey–Greenstein in the existing `Sight.Air` haze. It is brightest beside the ball and spread over the whole sky:
  the glowing haze around the ball on the Priscilla film. An analytic term like the present `Haze` extinction: no
  march.
- **Change 3, the eye's ciliary corona.** Faint radial streaks around the brightest light: the eye's own optics, never
  a camera's hexagonal flare. A shape for the existing glare quad, only while the ball outshines everything else.
- **Halation** (the nuclear ball in the bloom pass) is not needed: changes 1 and 2 carry the glow. It would need a new
  emission write from `fx_nuke_ball` into the bloom target.

### 4.4 Later: shafts of light through clouds, smoke and dust (physics)
Where a cloud, the Wilson cloud, smoke, dust or terrain stands between the ball and a stretch of air, that stretch does
not glow: crepuscular rays, as the sun makes. The pall's haze has a short march to carry it. Shafts behind vanilla
clouds or terrain in clear air need new march steps, a new cost.

### 4.5 Shadows of the second sun (physics)
In the mod: `client/fx/layer/BallShadow`, `BallGround`, `Solids`, `SolidShapes`; shaders `fx_nuke_shadow`, `fx_nuke_soft`, `include/ball_shadow.glsl`.

- **Cause:** direct light travels in straight lines from the ball (G&D §7.18). Anchored to the world: a ray goes from the lit point over heights of
  the land and through blocks kept on the card, never over the frame's depth. A march over the frame's depth was built and taken out: a caster off
  screen casts nothing, so a shadow came and went as the head turned.
- **What stands in the way.** Within about 78 blocks of the eye the blocks themselves: whole ones, leaves that thin the beam, part blocks by the
  boxes of their own shape (slab, stairs, door, fence, snow, path); glass, water and plants let it through. Farther out the top of each column,
  one block a texel to 480 blocks, then 4 to 896, then 16 to 3584: from the client's chunks, past them from the aiming map's relief. Out there
  what hangs over air (a crown, an arch) is solid down to the ground.
- **No seams.** Each of a shadow's rays leaves one map for the next at its own distance, so over 24 to 128 blocks one map gives way to the other
  and nothing jumps as the player walks. The maps wrap; only new land is read, and changed land again (`GroundChanges`).
- **One ray a frame.** While one ball shines a texel asks one of its four rays in turn and keeps the mean of the last 4 to 16 frames, found again by the texel's place in the world: the land and its
  shadows stand still, so nothing drags behind a turned head. The mean is short while the ball grows, and never longer than .2 s of a broken house. Fewer places without the past showed as bands
  (16 of 64: up to a fifth of the beam); asking the rest only where neighbours disagree saved nothing, for in a town by so wide a ball nearly all is half shade.
- **Half of them rest.** From 40 FPS up, and once the ball changes slowly, every second square of eight texels carries its mean over without a ray (`BallShadow.rests`): as long a memory of half as many
  answers. What the frame before did not show is asked at once, and no place rests twice running, whatever squares it crosses in a turn. The rays' order (`ballFirst`) spreads each frame's sixteen over the disc and goes round among groups, or a wide edge would pulse as a whole.
- **What others do.** Ours is their common shape: one ray a texel, reuse in space and time, steps over empty land by a pyramid of its highest points
  ([Tevs, Ihrke, Seidel 2008](https://pure.mpg.de/pubman/item/item_1325622_5/component/file_3590464/i3d08.pdf); the same idea in a sparse grid:
  [HDDA](https://history.siggraph.org/learning/hierarchical-digital-differential-analyzer-for-efficient-ray-marching-in-openvdb-by-museth); in a game of voxels:
  [Teardown](https://juandiegomontoya.github.io/teardown_breakdown.html), one jittered ray and the frame before). A denoiser of the shelf costs what our filter does or more
  ([SIGMA](https://github.com/NVIDIA-RTX/NRD), .40 ms on an RTX 4080 at 1440p). Not taken yet, the next step if the rays are still dear: squares sorted before the rays, rays only where the answer is open
  ([AMD's classifier](https://gpuopen.com/manuals/fidelityfx_sdk/techniques/classifier/)).
- **The light at half resolution.** Light, shade and haze run evenly over a face, the colours of blocks do not: the first are worked out for every fourth pixel (`fx_nuke_half`) and laid on the frame's own
  colours at full resolution (`fx_nuke_even`), as in inferred lighting
  ([Kircher, Lawrance 2009](https://faculty.digipen.edu/~gherron/references/References/DeferredShading/inferred_lighting_paper.pdf): light at a lower resolution, a filter that knows the edges). A pixel takes the light only of texels whose face it lies on (`fx_nuke_sort`); where it lies on none, or two faces meet, it is worked out for itself by `fx_nuke`.
- **One answer all round** is not laid together: the filter passes it on and says so in its alpha, and the composite reads one texel there for eight.
- **Soft edges.** Rays go to 64 places over the ball's disc: four a texel at half resolution, each texel of a four by four its own, laid together where
  they lie on one surface. The edge is as wide as the disc makes it, 2R/d of the way from the caster. The disc's part under the burst's own ground is
  mirrored above it: the light of a ball on the ground already counts whole.
- **Mobs, players, the viewer's body:** up to three boxes each, the 16 nearest within 96 blocks, their cover of the disc counted exactly.
- **Only the direct beam is shadowed,** and half of the haze's light, which comes from close round the ball (`nukeBallNear`). The rest of the
  scattered light, the lit ground's and that of lit walls (`nukeBallBounce`) stay: a shade is dark and warm, never black.
- **Presentation:** the ground takes a low light better than a plane would (`nukeBallRough`); green things turn golden in it (`ballGold`); the
  light on the world is held as long as the fire is seen (`FlashLight.world`: whole to about a third of the roll-up, gone at three quarters, only ever
  falling); by day the frame follows what lies far over white (`NukeLight.BLINDING`, 4.1), or the shade itself was white for the first two seconds.
- **The hand:** vanilla draws it after the layer; `ItemInHandMixin` lights it there by its own depth, with what the eye sees of the ball.
- **The eye's veil** (4.3) comes only from the part of a ball the eye sees: it shone through the roof of a shelter. It is held under its peak as a whole, hue
  kept (`ballHeld`): held channel by channel, the orange light turned white, then green, in rings round the ball. Over what stands close before the eye it is a
  fifth of itself and grows to whole at the ball's distance (presentation): a tree trunk stands before the ball, not behind a disc of light.
- **Far smoke and dust** take no less of the ball's light than the land beside them (`Detonated.beyond`): by the light of its skin alone, an eightieth of the land's at 4.5 s of 15 kt,
  dust stood dark blue by night over orange land. What they lack is a second light at the ball's place that the cloud's own smoke does not get: with one light for both the cap turned white.
- **Under the wave's dust** land, water, creatures and the hand take the ball's light through that dust (`ballDust`): by the depth and top the wave itself has where its wind has just done lifting (`UnderDust`, the
  engine's `Front`), as grey light comes through a cloud, 1 / (1 + 3/4 (1 - g) t), evenly while the wind lifts it. Before the front and over the layer it is 1. Presentation: by its own albedo
  the dust left black land. The eye's exposure does not follow it, or the dust would glow. Estimates: grass's dust everywhere, the height of the ground under the eye for the whole view, each ball by its own wave.
- **In a room** the ball lights the block's own colour, found by the light Minecraft itself put on that face (its light map at the sky and block light before it,
  `faceLight`): by the open sky's, planks of a dim room were almost black and the light through a window was a dull stain on them.
- **Flash off** (`flash` 0, for whom it blinds or harms): the light on the world rises evenly on screen over half a second and stays under half a
  noon white, near the ball too (`NukeLight.GENTLE`, `ballGentle`), and on smoke and dust (`Detonated.wide`: a wide light whose own surface has the ceiling), each ball by its own age,
  whatever hides it from the eye meanwhile. Any other value changes nothing.
- **Without shadows** (the setting off, a program that failed) the light itself is the same, and the
  open sky at a place says how much of it gets there; so it is too until the land and blocks round the eye are read.
- **The scorch** (`FlashMarks`) is computed on the server by its own rays from the burst point; the live shadow is of the whole, rising ball and softer.

### 4.6 Water, the second sun's glitter path (physics)
In the mod (`ballGlitter`): the ball stands in level water as a path of light toward the eye, white at the flash, orange as the ball cools, by the slopes of small waves
(Cox–Munk) and Fresnel, and with the shadows of what stands on the shore. Water, ice and glass roofs seen from above take the light through their own surface
(`sceneLevel`), so a pond's bed is not shaded by its banks. Not under a shader pack or in another camera's view: there the frame does not say what is water.

### 4.7 Order and time (kept)
The flash, the light, the heat and the fires come first, in silence. The sirens fade and the animals go quiet
(`AnimalSilence`). Then the wave arrives at its own speed with the ground jolt, the body hit, the roar, the dulled
hearing and the concussion blur, all of which exist (`BodySway`, `CameraShake.ground`, `Deafness`, `Concussion`). The
silence between flash and wave is the most frightening part of every account (Spindel: "the most intimidating
minute"). Nothing is added to it.

### 4.8 Conditions
- **Yields:** 1 kt flashes and fades within about half a second. 1 Mt's pulse lasts ~9 s (10·t_max), so its day
  stays lit and glowing about that long, which is what that yield does. The 250 kt rollup case
  (`NukeExposureTest.bigCapsDoNotBlowTheFrameAgainAtRollup`) is re-checked under the new glow.
- **Shader pack:** the relit path's neon foliage under the pack gets more weight under 4.1. The acceptance runs under
  the pack in Artem's instance: Photon at the time of this proposal.
- **Multiplayer and server:** nothing changes on the server, and no packet or protocol changes. Each player's light,
  eyes and dazzle follow their own position, gaze and game mode, as now.
- **Settings:** the `flash` client setting (0 disables) and calm mode govern every new term. No new setting.
- **Player guide:** creative players now get flash blindness, and the glow changes the look. Both languages are
  updated in the implementing PR.

## 5. Eyes, ears and body: Artem's question on disorientation
What real people felt in the first seconds:
- a white-out, then an afterimage and seconds to tens of seconds of poor sight;
- heat on the skin facing the ball;
- silence;
- confusion and fear.

No account found reports dizziness or swaying at the flash. Every jolt, shake and fall comes with the ground shock and
the air blast, seconds later.

| Effect | Real? | Recommendation |
|---|---|---|
| Blinding white, then poor sight with an afterimage, recovering slowly | yes, the strongest real effect | **Yes** (4.2), scaled by the dose at the eye and line of sight; creative included |
| Washed-out, pale view while the eyes recover | yes (bleaching) | **Yes**, part of 4.2; its exact look marked presentation |
| The world lit by a second sun, then the ordinary day coming back | yes | **Yes** (4.1, 4.3, 4.5) |
| Camera shake at the flash | no: nothing moves at the flash | **No**. Shake stays with the ground shock and the wave (exists) |
| Swaying or drunk camera after the flash | no account found | **No**. Disorientation comes from not seeing, which 4.2 gives |
| Instant deafening at the flash (Silo) | no: sound comes with the wave | **No**. The silence is kept; deafness, ringing and blur come with the wave (exist) |
| Heat shown on screen (red vignette) | the heat is real, a red screen edge is not | **No**. Heat shows through what it does: flash fires, smoke, burns in survival |
| Seeing one's own hand bones | reported, cause unproven | **No** |

## 6. Cost
| Item | Frame cost (RTX 4060, 1080p) | When |
|---|---|---|
| 4.1 one exposure | multiplies in passes that already run, plus a hand pass | by day, while the ball shines |
| 4.2 eye overlay | one GUI post pass, ~0.1 ms (est., the shape of `Concussion`) | while the eyes recover |
| 4.3 veil, aureole, corona | terms in the composite pass and the glare quad's shape | while the ball shines |
| 4.4 shafts | new march steps through clear air | while the ball shines |
| 4.5 shadows | half-resolution rays (one a texel and frame; steps in `tools/ball_shadow_gl.py`), one filter, about 24 MB of textures at 2560×1600; with four a frame 1.7-2.0 ms on an RTX 4060, now to be measured (`dev_client.sh variants`) | while the ball shines |
| 4.6 glitter path | a term in the composite pass | while the ball shines over water |

Each item is measured on the GPU during implementation (`tools/dev_client.sh probe`).

## 7. Not proposed, and why
- Camera shake, sway or tilt at the flash: reality lacks it (section 5).
- Instant deafening at a distance: sound travels at its speed; the silence is the drama.
- A white or grey screen as the blindness itself: it erases the picture; blindness is shown through the picture.
- A camera's hexagonal lens flare: the player has eyes, not a lens.
- X-ray skeletons, red heat vignettes, fire on every block: invented.
- Making the ball physically brighter or bigger: the model's light is right within 25 %; the defect is how the frame
  shows it.

## 8. Checks a change must pass
- **Day look gate.** At 2 and 5 km, 0.75–2 s after the burst, measured inside the picture as on the films:
  - glow: the ring at 2 ball radii (radius from the model's projected cap) is 1.3–2.0 times the sky beside it
    (Priscilla 1.4–1.75; `main` 1.04). The ring against the ball is not a day gate: by day it is dominated by the sky
    (Priscilla ~0.5, `main` 0.65–0.73); Trinity's 0.15–0.33 is a night film.
  - Shipped head, 2 km by day, 1–2 s, 1080p GPU takes:
    - ring/sky 1.39–1.49 (`main` 1.08–1.24);
    - ring/ball 0.59–0.80;
    - ball pattern variation 0.14–0.16 (`main` 0.10–0.11);
    - contrast in the light pulse 1.9–2.1 (`main` 8.2–8.9), back to 7.5 by 3 s.
  - the ball's pattern: luminance variation inside the disc stays at `main`'s level;
  - the gate passes the reference frames and fails `main`.
- **Night is unchanged:** ground, sky and ring within `main`'s ranges (section 3).
- **Earlier complaints keep their tests:**
  - the ball's pattern at 1–5 s, the rolled cap at night through haze, no re-blown frame at rollup for big yields
    (`NukeExposureTest`);
  - the vanilla sky-flash sawtooth (`NukeFlashSkyTest`);
  - the 18.10 ratio on screen (4.1, new);
  - the shell never merging with the ball (4.1, new).
- **The whole first minute in the matrix:** 1 and 15 kt and 1 Mt; day and night; land and water; 2, 5 and 15 km;
  under the host's shader pack.
