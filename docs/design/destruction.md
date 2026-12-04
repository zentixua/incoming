# Design: what a conventional hit breaks, and where the pieces go

Scope: a Shahed-136, a Lancet, a Grad rocket or a cruise missile hitting Minecraft blocks (houses, caves, bunkers,
Create Aeronautics craft). Inputs are only:
- the block's material: its tag or data map entry, otherwise its mining tool and hardness;
- the projectile's own numbers (`WeaponSpec`);
- whether the air around the burst is enclosed.

There is no building detection, no per-weapon branch and no strength multiplier. The nuke has its own laws
(`DESIGN-nuke.md`) and appears here only where the two must agree.

Each stage names the published method it follows, how it maps onto blocks, and what is home-made and why. "Est." marks
a number with no direct source.

## 1. Where the charge goes off: penetration and fuze (`warhead/ContactPath`, `Penetration`)

| Item | Published method | Mapping onto blocks |
|---|---|---|
| Body path through a material | Young, *Penetration Equations*, Sandia SAND97-2426 (1997): depth D = f(S, N, m/A, V), the layered form, and the light-body corrections (K = 0.46·m^0.15 below 182 kg in rock and concrete, K = 0.27·m^0.4 below 27 kg in soil) | Each block crossed is one layer. Its S and its represented thickness come from the data map `incoming:penetration`: planks 0.04 m (USDA Wood Handbook ch. 17), brick 0.38 m, concrete 0.2 m, glazing 8 mm (sources in the map). The path inside a block's collision shape is multiplied by that thickness once. |
| Speed inside a layer | Young's layer law v = v₀·√(1 − x/D), constant deceleration | The time across a layer is 2x/(v_in + v_out). |
| Fuze function time | Not published for these fuzes. Grad's MRV-U instantaneous setting is faster than its shortest delay, 1–5 ms (Arcus JSC). The US M739/M557 manuals say only "superquick". | 0.5 ms (est.) for every warhead. Sensitivity is in `WeaponSpec.CONTACT_FUZE`: the Shahed crosses a plank roof in 0.41 ms. |
| Airframe nose | Young's nose factor N | A flat nose for bodies without a penetrator, N = 0.56 (a 0.25-calibre ogive). |

Home-made, with reasons:
- **A block stands for a thin element.** A block is a metre of world but stands for a 4 cm board or a 38 cm wall. No
  published voxel method covers this, so the data map states it per material.
- **Where the burst sits inside a block.** The point is placed proportionally along the walk from where it entered
  the cell. This is a voxel approximation: up to half a block off in a bottom slab. `SlabBreach` puts surface charges
  back on their face.

## 2. What the blast breaks (`warhead/StagedExplosion`, `nuclear/model/BlastDamage`, `SlabBreach`)

| Item | Published method | Mapping onto blocks |
|---|---|---|
| Blast load at a block | Kinney and Graham, *Explosive Shocks in Air* (1985): ground-burst overpressure and impulse; UFC 3-340-02 (2008) checks within 20 % (`BlastDamageTest.impulseMatchesUfc`) | Rays leave the charge in vanilla's 1,352 explosion directions (game practice: the vanilla explosion ray set). Each block on a ray gets the incident P and I at its distance from the charge. |
| Damage criterion | Pressure–impulse (P–I) iso-damage curves: Baker et al., *Explosion Hazards and Evaluation* (1983), ch. 4; the method of UFC 3-340-02. Damage radii for brick houses: Jarrett, *Derivation of the British explosives safety distances* (1968), levels A, B, Cb, Ca, D. | The curve for each threshold is tabulated from Jarrett's radius law for charges from 1 kg to 10⁷ kg. A wall block is one piece of wall, so its median is level B (half the walls go). Glazing is level D and is the farthest any block breaks. Leaves and logs keep the pressure range. |
| Block strength | Glasstone and Dolan, *The Effects of Nuclear Weapons* (1977), ch. 5, wall thresholds; FM 5-250 (1992), table B-3 (concrete K against masonry K) | Thresholds per tag (`DESIGN-nuke.md` §3.3): masonry 12 psi, wood 4–5 psi, glass 0.8 psi. Concrete is 24 psi (est.: the FM breaching factor ratio, a contact-cutting datum carried over to wall strength for want of a wave datum on both walls). |
| Nuclear agreement | Rankine–Hugoniot normal reflection | The B-level pressure reflects to the nuclear threshold within 6 % (`wallLevelReflectsToTheNuclearThreshold`). |
| Contact breach | FM 5-250 breaching charge law R = f(W, K, C), material groups (earth, timber, masonry, reinforced concrete) | Breach rays march into the contacted obstacle. The sum of the represented paths, each divided by its material's breach radius, must stay ≤ 1 before the ray reaches covered air behind. Then the traversed blocks go. |
| Gases in a room | UFC 3-340-02 fig. 2-152: quasi-static pressure P = 2.25·(W/V)^0.72 MPa, capped by the gases' energy (γ − 1)·Q·W/V (Cooper, *Explosives Engineering*, 1996). Vent time τ = V/(C_d·A·c), the partially vented chamber of the same chapter. | The room is a flood fill of covered air (under the no-leaves heightmap), up to 4,000 cells. Glass, wooden doors, broken blocks and open-sky cells are vents. Every wall block facing the room is tested on the same P–I curve with P·τ. |

Home-made, with reasons:
- **Ray share through a broken block.** A broken block passes 1 − I_needed/I of the wave behind it. This is est.: a
  ray model has no diffraction, and the share keeps a thick wall from vanishing at once.
- **Gas share behind a breach.** Equal to the share of rays that breached (est.). No published split of detonation
  products between the two sides of a breached wall was found.
- **Which covered air holds gas.** Covered air holds gas only if venting takes longer than one sound crossing of it
  (`BlastDamage.holdsGas`; est., the least time reflections need to even the pressure). This puts the air under an
  eave or a porch outside the partially vented domain of the UFC charts.
- **Threshold jitter.** ±15 % per block (est.), so identical walls do not break on a ruler line.

## 3. Rubble of broken blocks (proposed, next PR)

| Item | Published method | Mapping onto blocks |
|---|---|---|
| Launch speed of a wall piece | Debris from frangible walls: initial velocity = specific impulse / areal mass, v₀ = i/(ρ·d). This is the impulsive limit used for building debris in Baker et al. (1983), ch. 6, and in the DDESB debris methods (DDESB Technical Paper 13, *Prediction of building debris for quantity-distance siting*, 1991). | i is the impulse the block failed under: the ray's impulse, the gas P·τ, or the contact impulse. ρ is masonry or wood (`Debris`). d is the block's represented thickness. Direction: the ray, or the wall's outward normal for gas. |
| Flight | Point-mass trajectory with gravity and quadratic drag, the TRAJ approach of the DDESB debris codes | `Debris` drag on a 0.2 m fragment (`Debris.FRAGMENT_M`), stopped by the ground or the first standing block, then a skid (`Debris.SKID_S`). |
| How much lands as blocks | No published number for voxel worlds | The collapse's own share, `Debris.SOLID_SHARE` = 0.12 (est.: a 0.15–0.3 m real wall in a 1 m block, ×1.3–1.5 bulking, minus dust and fines). |
| Rest and piles | Angle of repose of broken masonry, 35–45° | `Debris.repose` and `StrikeCollapse` rest: one step per block. |
| Moving blocks in the world | Game practice: vanilla falling-block entities, capped per area (`CraterFalls.LIVE_CAP`); beyond the cap, placement at the rest cell | The same writers and claim checks as collapse rubble. |

Home-made, with reasons:
- **One impulse for a whole block.** It is the block's failing impulse, the panel's break-up energy taken as small.
  This gives the upper bound of the frangible-wall speed that the DDESB method also uses for siting.

## 4. Collapse of what lost support (`StrikeCollapse`, `nuclear/world/Collapse`)

| Item | Published method or game practice | Mapping onto blocks |
|---|---|---|
| What falls | The support-distance rule of voxel games: vanilla's own leaves (distance 7) and scaffolding (distance 7) use a 0–1 breadth-first distance from a support; 7 Days to Die's structural integrity uses the same idea with per-material horizontal reach | Support distance from the ground, up 0 and sideways or down +1, held while within the material's span (`Blast.Props.span`). Only blocks the strike deprived of support fall. Already hanging arches stand. |
| Fall order and rubble | Same rubble share and repose as §3 | Non-bearing blocks first, bearing blocks bottom-up. Rubble lands as falling blocks while the area cap allows. |

Home-made, with reasons:
- **Material spans.** The spans per material are est. (`DESIGN-nuke.md` §3.3). No published per-material span exists
  for one-metre voxels, and an engineering progressive-collapse analysis (UFC 4-023-03 alternate path) is far below what
  the screen shows (concept 3: no deeper than the screen).

## 5. Known limits
- A contact breach into open air behind a wall (a free-standing wall, a roofless house) counts as crater ground: only
  the struck block breaks. Next update.
- The wave does not go round buildings (ray model).
- Create Aeronautics craft interiors take the craft path, without room gases.
