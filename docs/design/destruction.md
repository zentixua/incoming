# Design: where a conventional warhead goes off

Scope: a Shahed-136, a Lancet, a Grad rocket or a cruise missile hitting Minecraft blocks (houses, caves, bunkers,
Create Aeronautics craft). Inputs are only:
- the block's material: its tag or data map entry, otherwise its mining tool and hardness;
- the projectile's own numbers (`WeaponSpec`).

There is no building detection, no per-weapon branch and no strength multiplier. The nuke has its own laws
(`DESIGN-nuke.md`) and appears here only where the two must agree.

Each stage names the published method it follows, how it maps onto blocks, and what is home-made and why. "Est." marks
a number with no direct source.

## 1. Where the charge goes off: penetration and fuze (`warhead/ContactPath`, `Penetration`)

| Item | Published method | Mapping onto blocks |
|---|---|---|
| Body path through a material | Young, *Penetration Equations*, Sandia SAND97-2426 (1997): depth D = f(S, N, m/A, V), the layered form (§6.1), and the light-body corrections (app. A, eqs. A-3.3/A-3.4: K = 0.46·m^0.15 below 182 kg in rock and concrete, K = 0.27·m^0.4 below 27 kg in soil) | Each block crossed is one layer. Its S and its represented thickness come from the data map `incoming:penetration`: planks 0.04 m (USDA Wood Handbook ch. 17 for the thickness; S = 1.5 from Young §4.5, stacked plywood sheets, "use with caution"), brick 0.25 m and stone masonry 0.30 m (the walls of the destruction library, one number for both), concrete 0.2 m, glazing 8 mm (sources in the map). The path inside a block's collision shape is multiplied by that thickness once. |
| Speed inside a layer | Young's layer law v = v₀·√(1 − x/D), constant deceleration | The time across a layer is 2x/(v_in + v_out). |
| Where the charge rides, and what the fuze meets | Riera, *On the stress analysis of structures subjected to aircraft impact forces* (1968): a soft missile crushes at the face, F = P_c(x) + μ(x)·v², while its dense rear section moves on at nearly the impact speed | Each warhead states the distance from the nose tip to the front of its charge (`Article.Charge.nose`, est. per article in `WeaponSpec`) and where its fuze sits (`tipFuze`). A nose fuze (Grad's MRV-U) meets matter at first contact, and the charge stays its distance behind the tip. A fuze in the warhead meets matter where the charge does: the airframe ahead of it pierces an element only if its own mass passes it by Young and the element is no thicker than the nose, and it comes out with at least 0.28 of its speed (est.: a slower one is a wreck the charge runs into at once); otherwise it crushes at the face and the charge closes on it at the body's speed. |
| Fuze function time | Not published for these fuzes. Grad's MRV-U instantaneous setting is faster than its shortest delay, 1–5 ms (Arcus JSC). The US M739/M557 manuals say only "superquick". | 0.5 ms (est.) after the fuze meets matter, for every warhead (`WeaponSpec.CONTACT_FUZE`). The burst is the front of the charge then. |
| Airframe nose | Young's nose factor N for a flat or zero-length nose (eq. 3.7 with L = 0): N = 0.56 | Bodies without a penetrator use it; the airframe ahead of a warhead-fuzed charge is a body of its own, with the article's dry mass shared along its length (est.; an upper bound, since a fairing or a seeker is lighter than the average). |

Outcomes (`ContactPathTest`, `ContactPathGameTests`): a cruise missile's guidance section (about 0.2 t ahead of the
charge) pierces a plank roof, a window or a 0.2 m concrete wall, and its charge goes off at the next obstacle inside;
it crushes on a 0.25 m brick wall, and on the concrete one when it meets it more than about 15° off head-on. A Shahed's fairing crushes on boards; its charge meets them and crosses them while
the fuze functions, going off just under the roof; it passes a window and goes off at the far wall or the floor. A
Grad rocket's nose fuze bursts it just past the boards it touched. The light, slow Lancet stops in a plank roof and goes
off there. Every body goes off in a one-brick wall. On open ground every charge goes off within 0.2 m of the surface,
so craters keep their law.

Limits of the published method, and what is home-made:
- **Young's validity.** SAND97-2426 §3: the penetrator stays intact (an airframe does not), results are questionable
  below about three calibres of penetration (a Shahed's three calibres are 1.5 m, against 4–40 cm elements), and glass
  is outside its material list. The Young numbers here decide only whether a thin element stops a body; the result is
  marked est.
- **A block stands for a thin element.** A block is a metre of world but stands for a 4 cm board or a 25 cm wall. No
  published voxel method covers this, so the data map states it per material. Glass S = 1 is home-made.
- **Concrete layers** use Young's soil and rock layering (§6.1), not the concrete-structure layering of §6.2 (thin
  layers with air on both sides lose about half their effective thickness). It matters only for a delay fuze.
- **Where the burst sits inside a block.** The point is placed proportionally along the walk from where it entered
  the cell. This is a voxel approximation: up to half a block off in a bottom slab. The charge is given to the library on
  its face.
- **The airframe ahead of the charge as a body of its own** (uniform mass along the article, flat nose) is est.
- **The impact speed** is the article's real one (`Article.Impact`); the direction is the game flight's at the target.

## 2. What it breaks and what falls

The charge, its gases, what breaks, flies, falls and lies is counted by the explosions and destruction libraries for a charge of any origin:
borders and calls in `modules.md`, laws and their sources in the code (`mod/effects/src/blast`, `mod/effects/src/destruction`, packages `law`).
Incoming gives them the charge's kilograms, place, way, face and what the body pierced (`Warheads.SurfaceBlast.detonation`).
