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
| Body path through a material | Young, *Penetration Equations*, Sandia SAND97-2426 (1997): depth D = f(S, N, m/A, V), the layered form (§6.1), and the light-body corrections (app. A, eqs. A-3.3/A-3.4: K = 0.46·m^0.15 below 182 kg in rock and concrete, K = 0.27·m^0.4 below 27 kg in soil) | Each block crossed is one layer. Its S and its represented thickness come from the data map `incoming:penetration`: planks 0.04 m (USDA Wood Handbook ch. 17 for the thickness; S = 1.5 from Young §4.5, stacked plywood sheets, "use with caution"), brick 0.38 m, concrete 0.2 m, glazing 8 mm (sources in the map). The path inside a block's collision shape is multiplied by that thickness once. |
| Speed inside a layer | Young's layer law v = v₀·√(1 − x/D), constant deceleration | The time across a layer is 2x/(v_in + v_out). |
| Where the charge rides, and what the fuze meets | Riera, *On the stress analysis of structures subjected to aircraft impact forces* (1968): a soft missile crushes at the face, F = P_c(x) + μ(x)·v², while its dense rear section moves on at nearly the impact speed | Each warhead states the distance from the nose tip to the front of its charge (`Article.Charge.nose`, est. per article in `WeaponSpec`) and where its fuze sits (`tipFuze`). A nose fuze (Grad's MRV-U) meets matter at first contact, and the charge stays its distance behind the tip. A fuze in the warhead meets matter where the charge does: the airframe ahead of it pierces an element only if its own mass passes it by Young and the element is no thicker than the nose; otherwise it crushes at the face and the charge closes on it at the body's speed. |
| Fuze function time | Not published for these fuzes. Grad's MRV-U instantaneous setting is faster than its shortest delay, 1–5 ms (Arcus JSC). The US M739/M557 manuals say only "superquick". | 0.5 ms (est.) after the fuze meets matter, for every warhead (`WeaponSpec.CONTACT_FUZE`). The burst is the front of the charge then. |
| Airframe nose | Young's nose factor N for a flat or zero-length nose (eq. 3.7 with L = 0): N = 0.56 | Bodies without a penetrator use it; the airframe ahead of a warhead-fuzed charge is a body of its own, with the article's dry mass shared along its length (est.; an upper bound, since a fairing or a seeker is lighter than the average). |

Outcomes (`ContactPathTest`, `ContactPathGameTests`): a cruise missile's guidance section (about 0.2 t ahead of the
charge) pierces a plank roof, a window or a 0.2 m concrete wall, and its charge goes off at the next obstacle inside;
it crushes on a 0.38 m brick wall. A Shahed's fairing crushes on boards; its charge meets them and crosses them while
the fuze functions, going off just under the roof; it passes a window and goes off at the far wall or the floor. A
Grad rocket's nose fuze bursts it just past the boards it touched. The light, slow Lancet stops in a plank roof and goes
off there. Every body goes off in a one-brick wall. On open ground every charge goes off within 0.2 m of the surface,
so craters keep their law.

Limits of the published method, and what is home-made:
- **Young's validity.** SAND97-2426 §3: the penetrator stays intact (an airframe does not), results are questionable
  below about three calibres of penetration (a Shahed's three calibres are 1.5 m, against 4–38 cm elements), and glass
  is outside its material list. The Young numbers here decide only whether a thin element stops a body; the result is
  marked est.
- **A block stands for a thin element.** A block is a metre of world but stands for a 4 cm board or a 38 cm wall. No
  published voxel method covers this, so the data map states it per material. Glass S = 1 is home-made.
- **Concrete layers** use Young's soil and rock layering (§6.1), not the concrete-structure layering of §6.2 (thin
  layers with air on both sides lose about half their effective thickness). It matters only for a delay fuze.
- **Where the burst sits inside a block.** The point is placed proportionally along the walk from where it entered
  the cell. This is a voxel approximation: up to half a block off in a bottom slab. `SlabBreach` puts surface charges
  back on their face.
- **The airframe ahead of the charge as a body of its own** (uniform mass along the article, flat nose) is est.
- **The impact speed** is the article's real one (`Article.Impact`); the direction is the game flight's at the target.

## 2. What the blast breaks (`warhead/StagedExplosion`, `nuclear/model/BlastDamage`, `SlabBreach`)

| Item | Published method | Mapping onto blocks |
|---|---|---|
| Blast load at a block | Kinney and Graham, *Explosive Shocks in Air* (1985): ground-burst overpressure and impulse; UFC 3-340-02 (2008) checks within 20 % (`BlastDamageTest.impulseMatchesUfc`) | Rays leave the charge in vanilla's 1,352 explosion directions (game practice: the vanilla explosion ray set). Each block on a ray gets the incident P and I at its distance from the charge. |
| Damage criterion | Pressure–impulse (P–I) iso-damage curves: Baker et al., *Explosion Hazards and Evaluation* (1983), ch. 8 (damage criteria; the house P–I curves); the method of UFC 3-340-02. Damage radii for brick houses: Jarrett, *Derivation of the British explosives safety distances* (1968), levels A, B, Cb, Ca, D. | The curve for each threshold is tabulated from Jarrett's radius law for charges from 1 kg to 10⁷ kg; Jarrett's B and A ranges converted by Kinney–Graham reproduce Merrifield's pressures within 3–9 % (TNO, IChemE Symp. 124). A wall block is one piece of wall, so its median is level B: B is "50–75 % of external brickwork destroyed or rendered unsafe", so the 50 % level lies just beyond B. Leaves and logs keep the pressure range. Jarrett's W is the charge of cased WWII bombs: for the rays this cancels (the game also uses the bare charge at the same W); room gases from a bare-charge chart load walls slightly harder than Jarrett implies. |
| Block strength | Glasstone and Dolan, *The Effects of Nuclear Weapons* (1977), Table 5.145: side-on pressures for panels facing the burst (brick 3–10 psi, unreinforced concrete or cinder block 1.5–5.5, wood siding 1–2, glass 0.5–1.0); FM 5-250 (1992), table B-3 (concrete K against masonry K) | Thresholds per tag (`DESIGN-nuke.md` §3.3) are reflected facing-wall loads: masonry 12 psi (incident about 5.4 psi, inside Table 5.145's 3–10), wood 4–5 psi (incident 2.2–2.5, a little above its 1–2), glass 0.8 psi. Concrete is reinforced, 24 psi (est.: the FM breaching factor ratio of reinforced concrete to masonry; Table 5.145 has no reinforced-concrete row). |
| Nuclear agreement | Rankine–Hugoniot normal reflection | The B-level pressure reflects to the nuclear threshold within 6 % (`wallLevelReflectsToTheNuclearThreshold`). |
| Contact breach | FM 5-250 breaching charge law R = f(W, K, C), material groups (earth, timber, masonry, reinforced concrete) | Breach rays march into the contacted obstacle. The sum of the represented paths, each divided by its material's breach radius, must stay ≤ 1 before the ray reaches covered air behind. Then the traversed blocks go. FM 5-250 is a prescriptive demolition rule that rounds up so a breach is certain: the inverted radius is a lower bound. |
| Gases in a room | UFC 3-340-02 fig. 2-152: quasi-static pressure P = 2.25·(W/V)^0.72 MPa, capped by the gases' energy (γ − 1)·Q·W/V (Cooper, *Explosives Engineering*, 1996); the fit and the cap cross at 0.03 kg/m³, the chart's low end | The room is a flood fill of covered air (under the no-leaves heightmap), up to 4,000 cells. Glass, wooden doors, broken blocks and open-sky cells are vents. Every wall block facing the room is tested on the same P–I curve with P·τ. |
| Glass | Glasstone and Dolan Table 5.145: glass panels fail at 0.5–1.0 psi side-on (long-duration loads) | Windows break by pressure alone at 0.8 psi with the threshold spread (`Shatter`), the farthest any block breaks. On the rays glass takes the wall curve at its own threshold, capped at the glazing range; `Shatter`'s pressure law reaches farther and decides what players see. |

Home-made, with reasons:
- **Materials other than brick.** Jarrett's law is brick houses only. Each other material's curve is scaled from it:
  its threshold P_c is taken as its Jarrett A level, its median sits at the same B/A ratio, and it shares Jarrett's
  impulse-to-pressure transition. So in the impulse regime (Lancet, Grad) boards and concrete break at nearly the same
  scaled range, where component P–I curves (USACE PDC CEDAW, 2005; UFC 3-340-02 ch. 3 single-degree-of-freedom
  response) set them far apart by areal mass. Replacing the scaling with component ratios is next-update work.
- **Glass by pressure alone.** Jarrett's D level (≥ 10 % of panes) converted by Kinney–Graham is impulse-aware and
  reaches much less far for small charges (8 m for a Lancet). The long-duration pressure law is kept as one law for
  the windows players see; one impulse-aware glass law for `Shatter` and the rays is next-update work.
- **Ray share through a broken block.** A broken block passes 1 − I_needed/I of the wave behind it. This is est.: a
  ray model has no diffraction, and the share keeps a thick wall from vanishing at once.
- **A backed block stops the wave.** A ray stops at any block with a solid block behind its entry face, so a two-block
  wall (0.76 m of brick) never breaks by the wave (only by a contact breach). Component P–I curves scale with areal
  mass, and UFC 3-340-02 ch. 4 spall and breach curves cover standoff charges (McVay 1988); both are next-update work.
- **Gas share behind a breach.** Equal to the share of rays that breached (est.). No published split of detonation
  products between the two sides of a breached wall was found.
- **Vent time** τ = V/(C_d·A·c) with the ambient sound speed is a home-made blowdown (est.). Blowdown runs at the hot
  products' sound speed (Baker and Oldham, 1975), so τ is likely 2–3 times long; it changes no breaking (the room
  pressure is far above every threshold) and enters the wall pieces' launch only as an upper limit (§3).
- **Which covered air holds gas.** Covered air holds gas only if venting takes longer than one sound crossing of it
  (`BlastDamage.holdsGas`; est., the least time reflections need to even the pressure). The limit is A/V^⅔ ≈ 1.7,
  outside the partially vented domain of the UFC charts: the air under an eave or a porch holds none.
- **Threshold jitter.** ±15 % uniform per block (est.), so identical walls do not break on a ruler line. Published
  practice is a lognormal or probit spread around the median (TNO Green Book CPR 16E; fragility β 0.2–0.4).

## 3. Rubble of broken blocks (`warhead/ThrownRubble`, `ThrowLaw`)

| Item | Published method | Mapping onto blocks |
|---|---|---|
| How much lands as blocks | No published number for voxel worlds | The block's own element: rubble share = represented thickness (`incoming:penetration`) × bulking 1.4 (est., broken masonry swells 1.3–1.5) × (1 − 0.2 fines and dust, est.), at most the whole block (`Debris.solidShare`): brick 0.43, concrete 0.22, boards 0.045; a block with no thinner element lands whole. Collapse rubble uses the same share. |
| Launch speed of a wall piece | The momentum balance of an impulsively loaded frangible panel: Baker et al. (1983) ch. 6; DOE/TIC-11268 | v₀ = i/(ρ·d), ρ masonry 2,000 or wood 600 kg/m³, d the represented thickness. A wave meets a wall face-on: i is the reflected impulse, taken as the incident impulse times the Rankine–Hugoniot pressure ratio (est.: the reflected pulse keeps the incident duration; UFC 3-340-02's reflected impulse charts give 2–8 times the incident one over the same range). Room gases push a wall until it has moved its own thickness and they vent around it (the frangible-cover model: the wall is the vent): v = √(2·P/ρ), at most the room's own venting P·τ/(ρ·d). |
| Direction | | The ray's direction for the wave; the wall's outward normal from the room cells it faces for gases. |
| Flight | Point mass under gravity and quadratic drag, the trajectory approach of the DDESB debris codes; drag coefficient 0.6 for brick or concrete debris (DDESB Technical Paper 21 rev. 2, §4.9.6) | A tumbling piece 0.2 m across (est.: broken masonry 10–30 cm) and as thick as its element up to 0.2 m, presenting a quarter of its surface on average (Cauchy), so a board piece meets 7/3 times the air per kilogram of a block piece; from the block's centre until it meets the ground or a standing block; it lands in the first free cell above what stays there. A piece that never leaves its cell (a floor driven into the ground) is crushed there. |
| Moving blocks in the world | Game practice: placement at rest, as collapse rubble beyond its live cap | Pieces in flight are the client's debris particles; the block appears where the piece comes to rest, after the strike's collapse has fallen (so the collapse never reads a piece as a support built back). Claims, ready chunks, no fluid, no Sable plot grid, no mob or player in the cell, no cell another open strike removed (its collapse may still solve it), `world.debris_stay`. |

Speeds (`ThrowLawTest`): room gases at 300 kPa (a Shahed in a house room) push brick out at about 17 m/s and boards at
about 32 m/s from rest, so brick lands some 10 m out and boards farther; in a small house the wave breaks most walls
first and throws them at a few m/s, the gases then add their work (`ThrowLaw.pushed`, at most the room's venting
impulse), and the farthest brick lands about 6 m from the walls (`ThrownRubbleGameTests`); a Lancet's breach share (26 kPa) pushes brick at about
5 m/s. A wave at 100 kPa with 300 Pa·s throws a brick wall at about 1 m/s: pieces broken by the wave alone fall at the
wall's foot, those nearer the charge fly farther; boards thrown by a close wave at 150 m/s land about 70 m out flat and
about 200 m out at 30 degrees. Contact-breached and pierced blocks are crushed to fragments and land
as no block; a block that lands as rubble drops no item.

Home-made, with reasons:
- **One impulse for a whole block.** The block's failing impulse launches all of it, the panel's resistance and
  break-up energy taken as small: an upper bound of the frangible-wall speed.
- **Placement at rest.** A block appears where its piece lands rather than flying as a falling block: vanilla
  falling-block physics differs from the trajectory law, and one phenomenon keeps one model.

## 4. Collapse of what lost support (`StrikeCollapse`, `nuclear/world/Collapse`)

| Item | Published method or game practice | Mapping onto blocks |
|---|---|---|
| What falls | The support-distance rule of voxel games: vanilla scaffolding counts distance 0 upward and +1 sideways to 7 (leaves count +1 in every direction); Valheim's structural integrity decays per piece by material, with separate vertical and horizontal losses | Support distance from the ground, up 0 and sideways or down +1, held while within the material's span (`Blast.Props.span`; vertical loss 0, so any tower holds). Only blocks the strike deprived of support fall. Already hanging arches stand. |
| Masonry over an opening | Unreinforced masonry has no flexural span: over an opening it holds only by arching, and the masonry inside the 45° triangle over the opening's width is the load a lintel must carry (BIA Technical Note 31B; Eurocode 6 practice) | Strike collapses: a brick or stone-brick block stands on the block beneath it or corbelled one block out from a standing block beside it that stands on the course below; each course reaches one block farther over the hole, so the triangle falls and the wall above stands as an arch (`brickOverAHoleFallsInsideTheTriangle`: a 3-wide hole loses one brick, an 8-wide one 12). Blocks that already hung before the strike (a lintel over a doorway) stand as before. Reinforced concrete keeps its span. |
| Fall order and rubble | Same rubble share as §3; rubble piles at most one block above a neighbour (angle of repose 35–45°, est.: crushed rock and gravel) | Non-bearing blocks first, bearing blocks bottom-up. Rubble lands as falling blocks while the area cap allows. |

Home-made, with reasons:
- **Material spans.** The spans per material are est. (`DESIGN-nuke.md` §3.3). No published per-material span exists
  for one-metre voxels, and an engineering progressive-collapse analysis (UFC 4-023-03 alternate path) is far below what
  the screen shows (concept 3: no deeper than the screen). The nuclear ruins keep the spans for masonry too, and their
  landing keeps a flat rubble share of 0.12; bringing them to §3 and §4 is next-update work.

## 5. Known limits
- A contact breach into open air behind a wall (a free-standing wall, a roofless house) counts as crater ground: only
  the struck block breaks. Next update.
- The wave does not go round buildings (ray model).
- Create Aeronautics craft interiors take the craft path, without room gases.
- Floor-onto-floor structural collapse and rubble that hurts those under it are next-update work.
