---
paths:
  - "mod/src/main/java/ua/zentix/incoming/warhead/**"
  - "mod/src/test/java/ua/zentix/incoming/warhead/**"
---

# Warheads (`warhead/`)

Unit scheduling: `work.md`. Sable traps: `sable.md`. Explosions, falls and fires: `blast.md`, `destruction.md`, `fire.md`.

## A charge (`Warheads.SurfaceBlast`, `BunkerBlast`)
- A strike's charge is asked of the explosions library (`blast.api.Detonation`, `blast.md`): wave, gases, crater, glass, bodies, craft, and through
  it what breaks and falls (`destruction.md`). Ours: how the body gets to the point, picture and sound (`.unseen()` + `S2C.Blast`), fuel, wreck parts,
  casing fragments, the shaking ground. A wrong hole, wall or fall is fixed in the library's law, never here.
- `Shot` asks once the strike's ground is ready and hears twice: what became of the charge (went off, refused by a claim, not ready) and when its last
  block has left the world. The aftermath waits for the second, or fragments would crack a wall about to go and fuel would lie on a crater not yet dug.
  The area is held until all falls near it have come to rest (`Destruction.falls`): the round's work ends then.
- `Cause` carries the strike's rules (`StrikeWiring.cause`) and an id under which `StrikeWorld.live()` keeps it: `rulesOf`, `showOf` answer for an
  explosion event of ours by it (`OwnExplosions.cause`). Heat of the charge comes back through `Consequences` of `Warheads.ORIGIN`.
- By passport charge (`WeaponSpec.charge`), not vanilla force; `breakReach` serves only areas and the client's support.
- Where an impact-fuzed charge goes off (`ContactPath`): the body walks from first contact through blocks by Young
  (`Penetration.Run`). A nose fuze (Grad) meets matter at contact; a fuze in the warhead meets it where the charge does:
  the airframe ahead pierces a whole element only if Young passes it and it is no thicker than the nose, else it
  crushes and the charge closes on the face; the burst follows `WeaponSpec.fuze()`. Elements are judged whole: cell by
  cell a nose would pierce the first metre of ground or a multi-block concrete wall. Perforated cells go to the library
  as `flying(axis, holed)`. Nuclear warheads, articles without impact data and contacts near a craft burst at contact.
- A contact charge asks with its face and depth 0 (`.on(face, 0)`); one inside the hole its own body punched is asked without a face: open on both sides.
- A strike on a craft: the point in the plot grid is turned into the world's (`Craft.toWorld`), the library finds the craft. No crater, no fuel ball;
  craft blocks are not in the `ExplosionEvent.Detonate` list. A collision before arming (`StrikeProjectile.crash`) stays vanilla.
- Every follow-up block writer asks claims (`claims.md`). A claim-cancelled charge digs, burns, shatters and throws
  nothing. No secondary detonations, fire ring or knockback belts.
- `S2C.Blast.surfaceY` for a ground blast is the strike point: the server does not decide where the ground is (Artem,
  23.10: "the universe does not check whether this is a roof or not"); the client reads surfaces itself; the packet
  also carries the server's columns around the point (`S2C.Blast.around`: measurement, not a decision). A bomb: the top
  above the charge (`BunkerCover`).
- `S2C.Collapse` with a fall and glass in `S2C.Clatter` are only read, for recordings of older versions: the libraries make their own sound and dust. Without a fall (ground sinking over a held bomb) it is sent for its rumble; the dust is the fall's own.
- Tests: `BlastGameTests`, `SurfaceGameTests`, `CollapseGameTests`, `ThrownRubbleGameTests`, `CraftLauncherGameTests`; a bare charge: `gametest/Charge`;
  in-flight detonations via `BlastLog`.

## Ground after the charge
- `CraterFalls`: live falling blocks capped per area and world; other falls become the block placed on its support
  (sand and gravel round a crater would spawn hundreds of entities).
- `SurfaceDamage` (craters saved by older versions; nothing makes new ones): fractional depth in cohesive material; whole metres removed, the
  rest stored; cracks are vanilla break packets refreshed (the client forgets them). Visible trace: `noSave` `block_display`s, capped, restored near
  players; look only (collision kept). A custom renderer must keep `DisplayRenderer`'s synced transform.

## What the charge lies on (`StruckFace`)
- Ours is which face the round struck, from where it came; what is under it and whether the charge goes through is the library's (`Opening.plate`, the way its hole is cut). One answer serves the charge (`.on(face)`) and the client's picture (`S2C.Blast.Support`).
- `incoming:penetration` says what a body goes through before its fuze fires, nothing of what a charge breaks: that is `zentix_effects:facts`.

## Said ahead (`Foretold`)
- A round says where and when it will burst as soon as its ground is in memory, again as it comes nearer, and calls it off when it is shot down, recalled or lost, or bursts elsewhere (`Detonation.ahead`, `off`). Saying it changes nothing in the world.

## Bomb (`Warheads.BunkerBlast`, `BuriedBlast`)
- Asked as a charge under the face of the ground over it: `.on(DOWN, depth)` from a solid block beside the bomb's own bore; in an open void
  (`BunkerCover.inVoid`) as a charge in the air. Crater or hollow, sinking ground, caves broken into: the library's.
- Law by scaled depth λ = d/W^⅓ for the picture and sound, shared with the client. Depth from the top above the charge without its shaft
  (`BunkerCover`). A player in the void the charge is in (`BlastEffects.inVoid`) gets the whole charge, everyone else what the cover lets out.
- Entry has no explosion, only impact knockback (`BunkerImpact`); shaft gases are `S2C.Vent`. `BombGameTests`.

## Fuel fireball and ignition (`Craters.ignite`)
- `FuelBall` (explosions library) is one ball with the client (`CloudModelTest.serverFireballIsTheBallThePlayerSees`).
- Soaked fuel never ignites (Kerr et al. 1971). `Warheads.soaked` uses `MOTION_BLOCKING_NO_LEAVES`, not `isRainingAt`,
  which leaves crown sides dry (`RainCrownGameTests`). The crater pool burns in rain regardless.
- Ignition walks near-to-far (largest-impulse order would stop in the air above a risen ball), capped at column and
  neighbours (`Ignition.ceiling`), in portions. Thin fuel by `nuclear/model/PulseIgnition` tags; thick wood never; a
  solid block gets flame at its face only if the floor under it is fuel or not solid (else sand "burns").
- Burning debris ignites only fuel nearby (`DebrisEntity.ignite`).

## Crater fuel fire
- What the ball has not burnt goes to the fires library as `Heat.Fall(LIQUID, kg, point, spread)` once the crater is dug
  (`Warheads.SurfaceBlast.aftermath`); how it runs, burns, is put out and is saved is in `fire.md`. Cells and seconds come
  from `nuclear/model/FuelPool` (`WeaponSpec.pool`), the kilograms are what the library burns over them. Not on water, not on
  craft, not where the owner may not light fire. A crater smaller than the pool overflows (`FuelFireGameTests`).
- The strike's show (`StrikeShow`) ends with its fuel by the law, whatever puts it out earlier.
- Conventional strikes light fire only through the library (`StrikeWiring`); with `doFireTick` off
  none (`FireTickGameTests`). A GameTest server runs with it off: a test of fire calls `BlastGameTests.fireTicks`; the nuke's
  own choice is `StrikeRules.lightFrozenFireForTest`
  (`GameTestSelection`).

## Casing fragments
- `FragmentModel` (Minecraft-free): Gurney, Mott, Taylor angle; thresholds (DDESB 79 J) the game applies to a hit mob or
  player.
- `FragmentStrike` only after the charge went off and its blocks have left. `FragmentTrace` walks ready chunks only; glass that `SHATTERS` is
  broken and passed, dents are `CRACKED` masonry. `invulnerableTime = 0`
  (the wave's i-frames would cancel fragment damage). Seed and `Warheads.axis` as in `S2C.Blast`: the client traces the
  same rays. Craft neither stop nor break fragments. `FragmentGameTests`.

## Debris (`DebrisSpawner`)
- Entities only for pieces the world keeps or that hurt; kept wrecks never count toward the blast cap (a pile would
  silence later blasts) and have their own cap. Visual mass is client particles from the same laws: never turn the
  stream into `chip()`.
- Clods by Housen (`EjectaLaw`, client `Ejecta`); surviving parts (`WreckPart.survivors`) fly by their energy share.
  Never thrown: campfire, fire, ember, concrete-airframe blocks.
- `incoming:wreck` parts lie under `debris_stay`, saved only while `lying`, removed only by a player's hand (a claim
  mod cancels a stranger's hit itself; an explosion question would refuse the claim's own player), never by blasts. A fuel-soaked part burns at pool rate and lights only fuel beside it.
