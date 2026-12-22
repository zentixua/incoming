# Smoke probe P2: status and handoff

The state of the smoke matter probe (branch `claude/smoke-probe-p2`, PR #964, draft) for the next session that picks
it up. The agreed target is `docs/design/smoke-target.md`; how the probe is built is in `.claude/rules/smoke-probe.md`,
`docs/design/smoke-matter.md` and `one-flow.md` here.

## What Artem agreed

- The judge is the best real footage of strikes. 3.15.2 (the smoke in the game now) is shown beside the probe only
  for comparison; it is not a reference.
- Everything a strike puts into the air is one matter: smoke, dust and haze. The cap and the stem are one phenomenon,
  and their shapes come from how the air moves, never from separately drawn parts.
- The model is built in full now, so the whole strike is plausible. The main body is a grey-brown dust mass rooted at
  the ground; a cap never flies off without a stem.
- The haze the blast wave raises is ground dust lifted by the wave and the ground's jolt. It depends on the ground,
  starts about waist high, grows taller, wider and thinner, and drifts. It mixes with the rest with no seams or layer
  edges, and it is modelled as clouds of matter, never as single particles (`smoke-target.md`).
- The experiment ends when Artem likes the side-by-side clips. The laptop GPU checks come after, as release work.
- Limits of this work: no merge, no release, nothing public, no pack or server change. Rooms and pits (dust filling
  craters) are under discussion with Artem and are not touched.

The target from the player's side:
1. A strike looks like the best real footage: one grey-brown mass from the ground to the cap, with no seams or parts.
2. The blast-wave dust rises from the ground itself, follows the ground under it, spreads, thins and drifts.
3. Smoke lives as long as in reality, then spreads and drifts away; it stays visible from far off.
4. It is equally plausible near, from inside the cloud, from far away, by day and by night.
5. No grain, lumps, straight edges or rings.
6. Hundreds of strikes across the map keep the game smooth; far strikes cost less than near ones.

## Where it stands

- Flow phase: the cloud's matter moves as one flow (Hill's vortex, the column under the ring, floor feed). The stem
  grows from the ground into the cap without a lump; a Grad's dust enters in pieces (no dense egg on the ground).
- Clips: branch `claude/smoke-probe-clips`, folder `p2j` (7 scenes, 3.15.2 left, probe right, Russian legend). Blind
  review against real footage: 4 to 6 of 10 per scene. Its main findings: grain on edges and in dense dust; the Grad's
  cloud reads as stacked balls and the missile's from 90 m as a cap on a narrow waist; the low dust reads as a thin flat
  disc.
- Grain: the softer erosion cut (`BrickNoise.SOFT` 0.35) takes a quarter to a third of the edge grain off in the first
  seconds; it is the erosion's own, not sampling noise.
- Raid capacity: flat bricks 16 wide and footprint-based coarsening keep near smoke detailed over the atlas.

  | Strikes in 3 km | Near smoke, levels coarser | Far smoke, levels coarser | One build (cloud CPU) |
  |---|---|---|---|
  | 30 | 0.1-0.4 | 2.1-2.7 | 0.1-0.2 s |
  | 100 | 0.5-0.6 | 2.6-3.0 | 0.1-0.3 s |
  | 300 | 1.2-1.5 | 3.7-4.1 | 0.2-0.45 s |

- Gates (one strike, cloud CPU renderer): reads per sample 3 to 6.4 against 7.5, worker under 90 ms/s against 250.

## Next, in order

1. The Grad's stacked look: at 8 s the axis density is 1.0 in the ground lobe (0-4 m), 0.2 at the neck and 0.7 in
   the cap. The lobe is the pre-lift low dust, about as wide as the cap. It should spread wide and drift as the
   target's low mass, so it no longer reads as a second ball. Feeding lifted dust along the column was tried and not
   kept: it changed the Grad little and thinned the missile's stem.
2. Billows in the low dust at its own scale: its height follows `GroundDust`'s sourced law (sigma_v 0.55 m at 1 s on
   grass), and it reads flat from 90 m because it is smooth.
3. A sand scene take (`scenery sand` exists in the sandbox): loose ground must raise far more dust than grass.
4. A far representation that is cheaper than bricks, so hundreds of strikes do not blur far smoke; then incremental
   builds.
5. Every round: full harness takes (`tools/smoke_probe/run.py`), the gates, a blind review against real footage, clips
   in a new folder of `claude/smoke-probe-clips`, a short report to Artem in Russian.

## Needs Artem's word

Smoke flowing around buildings; dust filling pits and craters; merging the clouds of neighbouring strikes; dust over a
crater as a ring or a disc; the dark cap underside under a high sun; whether the probe replaces 3.15.2's smoke.

## Pitfalls for the next session

- Compare looks only between full harness takes, each from a fresh world: quick shots in a row land in the previous
  strike's crater and draw different dust.
- The branch is behind `origin/main`; merge main into it before new work.
- The take scripts, run tree and frame folders of earlier sessions lived in their containers and are gone; the
  harness in `tools/smoke_probe/` and the clips branch are what persist.
