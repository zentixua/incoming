# Smoke probe: one matter, one flow from the blast

Status: design, for independent review before code.

## Why
Artem's direction: a blast's cloud and its stem are one phenomenon and one matter. Their shapes differ only because of how
the hot air rises and rolls up. Today the probe's first 60 s copy the young cloud's model (`CloudModel` through
`ProbeSeeds`), and that model builds a blast from separate parts with separate rules:
- cap layers;
- stem tube pieces;
- wave dust;
- skirt.

So the stem is a pale tube with no soot under a black cap. The measured cause is two rules, not a gate:
- the missile's explosive has no free carbon (`heSoot` 0 kg), so `STEM_SOOT` has nothing to split;
- its fuel soot (8.25 kg by 20 s) is assigned to the cap by rule ("fuel soot burns in the fireball and stays in the cap").

Measured for the missile:
- stem soot is 0 at every age;
- the stem's side optical depth falls from 9 at 6 s to 1 at 25 s;
- the cap holds 52 to 11 over the same ages.

The blind reviewer reads the two as different materials. Correcting the parts' shares would keep the parts. This design
removes them.

## The model in one paragraph
At the blast, all of its matter enters the ledger as puffs at the fireball:
- the detonation and fuel soot;
- the dust lifted under the ball.

From then on, one velocity field moves every puff. It is the sum of three parts:
- the buoyant thermal, a rising vortex ring whose height, radius and rise speed come from the existing thermal law
  (`CloudModel.height`, `sigmaH`, `rise`: Morton, Taylor and Turner 1956, already sourced);
- the ground image of that ring, so no flow crosses the ground;
- the world wind.

Ground dust enters where the ring's induced inflow sweeps the ground near the crater. The cap and the stem are where the
flow puts the matter:
- the ring core holds most of it (the cap);
- the thermal's wake and the inflow column under it hold the rest (the stem).

The stem's colour is whatever the flow mixed into it: soot shed from the ring's rear plus dust drawn from the ground. No
part has its own composition rule.

## Published architecture, layer by layer
| Layer | Published method | Mapping here |
|---|---|---|
| Thermal | Integral model of a buoyant thermal (Morton, Taylor and Turner 1956; Turner 1957, buoyant vortex rings) | Existing `CloudModel` height, radius and rise. Unchanged, so the cap still rises and grows as now |
| Flow inside and around it | Hill's spherical vortex (Lamb, Hydrodynamics §165), closed form, in the thermal's frame. Outside it, potential flow around the sphere | Velocity at any point from R(t) and U(t). A ground image removes the normal flow at the floor |
| Wake and stem | Thermals shed part of their matter into a wake (Scorer 1957; Turner 1957). The ring's inflow lifts ground dust (`MushroomModel.STEM_INFLOW`, nuclear model) | Puffs that leave the ring's closed streamlines trail below it. Ground dust is seeded where the inflow speed at the floor exceeds the dust's lift threshold |
| Detail | Curl noise for procedural flow (Bridson, Hourihan and Nordenstam 2007) | The march's existing billows (erosion noise anchored to the matter). No new noise |
| Matter carriers | Lagrangian puff-particle model (de Haan and Rotach 1998), the probe's ledger | Unchanged ledger: split, merge, settle and meander after the thermal stabilises |

## What changes
- **`PuffLedger`.** A new kind of step for a strike's own puffs while its thermal is active: advect by the field above,
  with RK2. Below 2 s it sub-steps at 0.05 s; the fireball's first second moves tens of metres. After the thermal
  stabilises, the ledger's free law takes over as it does now. The state is still a pure function of (seed, age).
- **Seeding.** At t = 0 the blast's matter goes in as puffs distributed over the fireball volume (count from the budget):
  - soot from `CloudModel.heSoot` and `sootBurnt`;
  - lifted dust from `ballShare` and the stem share's ground dust.

  Ground dust enters over time on the floor ring where the inflow lifts it. Its mass is the model's stem and wave dust,
  entered at the rate `ground().drawn(t)` gives.
- **The shape rules go:**
  - the guide sampling of `CloudModel.blobs` (`ProbeSeeds`, `Guide`) for these kinds;
  - the cap kernel (`joinCaps`, the cap plateau);
  - the stem fade.

  The cap's look comes from the puffs gathering in the ring.
- **The fireball and flash** keep their own path. The fireball's glow still melts the smoke at its place (`capSmoke`, by
  position now, not by kind).
- **Fire plumes** stay as now: a separate phenomenon with its own law.
- **The young cloud with the probe off** is untouched. Main does not change.

## The one new number
The share of the ring's matter shed into its wake per unit rise, sigma_w. Thermal experiments give the order of the
entrainment coefficient (alpha about 0.25, `CloudModel.ALPHA` 0.285); the shed share is not published for blasts. It is
set from footage so that the stem's darkness at 5-10 s matches the reference clips, and marked `(est.)`. Everything else
comes from existing sourced laws.

## Gates
- **Matter conservation.** Total soot and dust in the ledger equal the model's at every step, within 1 % (a test).
- **Determinism.** A seek or late join is bit-identical (the existing `PuffLedgerTest` pattern).
- **Cost.**
  - Worker CPU: the advection is 256 puffs × the field (a few dozen flops) × 20 sub-steps a second for 2 s, then 4 a second.
    It must stay under 250 ms/s in the burst raid, and the raid measurement needs the laptop.
  - Reads/sample is unchanged, since the bricks are the same.
- **Look.**
  - Blind plausibility against footage, scene by scene, not lower than the current probe in any scene.
  - Stem and cap read as one mass (the reviewer's question).
  - Artem's yes on the clips.

## Risks
- Hill's vortex is a laminar idealisation. A real thermal is turbulent, so the puffs need the billows and meander to look
  turbulent, not a smooth torus. If frames show a clean doughnut, add the ring's own instability as a deterministic
  azimuthal perturbation (est.), not new physics.
- The early fireball is not a thermal. For the first ~1 s the puffs ride the ball's expansion (`ballRadius`) and then
  join the field. This handoff must not step: blend the two velocities over the burn-to-Draper interval (`handoff`).

# Revision after the design review
The review found that the field as first written cannot make a connected stem:
- Hill's vortex has closed streamlines, and potential flow outside it lifts almost nothing from the floor after a few
  seconds (inflow ~ U·a³/h³).
- So the stem would come entirely from the shed share, which is a hand rule again.
- Gaussians that keep their shape cannot draw a ring.

Changes:
1. **Field:**
   - Hill's vortex;
   - plus self-similar expansion inside, u = (ȧ/a)·r, so the matter's spread keeps matching `sigmaH`;
   - plus MTT rear entrainment, d(a³)/dt = 3αa²U at the thermal's rear (Morton, Taylor and Turner 1956; dry thermals as
     Hill-like with rear inflow: Lecoanet and Jeevanjee 2019, McKim, Jeevanjee and Lecoanet 2020), with α = `ALPHA`;
   - plus the axial updraft under the ring at `MushroomModel.STEM_INFLOW` of the cap's rise.

   The stem is the entrainment path, from two sourced numbers. The shed share stays only as a residual, est.
2. **One centre and one wind.** The vortex centre follows the blended ball-to-thermal centre, `by + hand·(cy − by)`, as
   `blobs()` does. Puffs move with the thermal's own drift plus the field.
3. **Puff shape.**
   - Each puff carries a full covariance, dΣ/dt = JΣ + ΣJᵀ, with J the velocity gradient.
   - A puff splits along its stretch axis.
   - `splat.csh` takes the rotated covariance (as 3D Gaussian splatting does).

   The cap kernel stays until frames show the flow's ring and billows read as well without it. It is removed only on
   that evidence, never earlier.
4. **Every estimated number, listed:**
   - the residual shed share;
   - the dust lift threshold speed (no threshold: dust enters on the floor ring where the inflow is strongest, by the
     model's `drawn(t)` mass, so conservation holds whatever the flow);
   - the fireball expansion blend (`handoff`);
   - the initial puff layout and sigma;
   - the budget split between initial and inflow puffs;
   - the sub-step schedule;
   - the moment the thermal counts as stabilised (the model's `capLife` handoff).

   Per-kind composition rules that remain (`shown` thinning, `seenSoot`) are named in the code. The claim is "no part
   rule for shape and placement", not "no rule at all".
5. **Worker tables.** The client thread publishes R, U, centre and drift at 0.05 s for the first 2 s, then at 0.25 s.
6. **Seek cost gate.** A seek or late join of the field phase re-integrates within 0.5 s for one strike. For raids, the
   field phase keyframes every 5 s.
7. **Affected tests and rules**, updated in the same change:
   - tests: `ProbeSeedsTest`, `PuffLedgerTest` guided cases, `BricksTest` (`joinCaps`), `ProbeShaderTest`, `ProbeMathTest`;
   - `ProbePass.stemFade`;
   - rules: `smoke-probe.md` (guided phase, one method from birth, cap kernel, freed puffs);
   - design: `smoke-matter.md` sections 4 and 7.
8. **Alternative considered: a vortex filament ring with an image ring** (Weißmann and Pinkall 2010; Angelidis and
   Neyret 2005). It is more faithful and could be shared with the nuclear mushroom's ring, one law for both blast sizes.
   It is a few times costlier, and worse for seeks. Chosen: Hill plus entrainment first, because its centre, radius and
   rise are the existing sourced thermal law. Filaments are the next step if frames show the ring's motion is wrong.

# As built (`FlowField`, `PuffLedger` flow puffs, kind `FLOW`)
What frames showed and what the field does about it; every number here is est. unless sourced above.
- **Covariance:** a puff keeps axis-aligned sigmas, not a full covariance. Its strain is the field's deviatoric part
  (volume kept), clamped to ±0.5 a step; only matter within 1.5 radii grows with the thermal. Unbounded strain shot a
  jet out of the cap top; strain without volume conservation tore the cap into dark beads. A puff stretched over 1.9
  times taller than wide splits vertically, only outside the ball (inside, splits used up the 160-puff budget in 3 s).
- **Wake (`WAKE` 0.3):** outside the ball the ideal flow behind it keeps 0.3 of its speed on the rear axis, from 1 at the
  equator by cos². The ideal flow dragged the whole rear region into the cap and left no stem.
- **Floor (`FLOOR_LAYER` 0.25 a):** the ideal flow's rise fades to nothing at the ground over a quarter radius. Without
  it the flow beside the ball lifted the whole low dust cloud into the cap.
- **Column:** the updraft under the ring runs from `STEM_INFLOW` of the cap's rise at the floor to the full rise at the
  ball (by the square of the height share), and takes the faster of itself and the ring's flow. A column faded under
  the ring slowed the axis there and piled the stem's matter into one lump below the cap.
- **Rear pole:** the rear entrainment carries on inside the ball, fading to the centre. The ideal vortex's rear pole
  moves with its boundary, so matter the column brought up sat on it as a lump and never entered.
- **Ground dust:** dust under a ball that has not yet lifted enters half as a wide low ring (1.6 radii, flat) that stays
  as ground dust, half at the column's foot. Loose ground gives much, grass little, stone and water none (`GroundDust`).
- Tests: `FlowFieldTest` (rise never slows toward the ball along the axis, the rear pole takes matter in, no rise at the
  floor), `ProbeSeedsTest.flowingReintegrationIsBitIdenticalAndRewinds`.
