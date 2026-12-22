# Task: what each event puts into the air, for the matter engine

You are an executor of Artem's Incoming project (Minecraft 1.21.1 NeoForge mod). Everything here is in-game matter: smoke
and dust of in-game events in a Minecraft world. Goal agreement (wins over everything): one engine of volumetric matter;
the engine knows only matter; a **source** tells it how much matter, of what kind, where and with what force. "Shape comes
from the motion of the air, not from separately drawn parts." "The main mass after a strike is grey-brown and rises from
the ground. The blast wave raises haze: much from sand and dry earth, little from grass, none from stone and water." Judge:
the best real footage, not earlier versions of the mod.

First PR comment: state the exact model that serves you (`claude-...`).

Work from branch `claude/project-thread-rq987c` (integration branch of the engine). It has `tools/matter_lab`: a real gas
solver (heat, momentum, blocks, conservative transport) with a quick renderer. Run `strike.py` first: cap, column and
billows appear by themselves from one hot dusty push at the ground. Its source numbers are guesses: replacing them with
laws is your task. Open your PR into THAT branch, not main.

## Deliver
1. A Minecraft-free Java package `ua.zentix.incoming.client.matter.source`: a source is a list of emitters over time, each
   with a shape (ball, disc, ring running along the ground, column, jet), extinction rate of soot, fine dust, coarse dust and
   water mist (m^2/s), heat as buoyancy flux (m^4/s^3), gas volume rate (m^3/s), momentum, its unevenness (what makes jets
   and billows differ) and seed. Everything is a pure function of the event and its age, the same on every client.
2. The laws, each number with its source or `(est.)`, for: strikes of every conventional weapon (soot and heat of the charge
   and fuel, crater dust and throw, by ground kind: sand, dry soil, turf, stone, snow, water); the haze the blast wave lifts;
   collapse and buried bursts; launches; burning crater fuel and substations; motor trails; the nuclear haze blanket (its wave
   lifting dust out to kilometres, and the fire-zone haze). Take existing sourced laws (`CloudModel`, `GroundDust`, `Ejecta`,
   `LaunchCloud`, `FirePlume`, `TrailModel`, `PallField`, `DustModel`, `WaterBlast`); take causes (mass, energy, radii of the
   wave), never their drawn shapes. List of models: `/mnt/project-files` is not visible to you, so read the code.
3. Mirror them in the lab (Python reading a small JSON the Java test writes, or the same formulas) and check in frames, at
   0.5, 1, 2, 4, 8, 15, 30 s, day light: Grad rocket, Shahed-136, cruise missile, bunker-buster; on turf, sand, stone. Compare
   against published footage and measurements you find (heights and widths by age, darkness of the column, the low dust's
   height). Fix laws, not frames. Put contact sheets on the PR (jpg in the branch under `docs/design/matter/`, small).
   The wave must lift dust only from ground it reaches in the open: not inside a closed house.
4. Unit tests: totals conserved by the emitters, monotone in yield, stone and water give no wave dust, determinism.

## Rules
Own the task to the end: draft PR at once, code, `./gradlew build`, tests, one independent review by a fresh subagent given
only the diff, fixes, then comment DONE. Do not change the solver's shaders for a look; report what you need from it on the
PR. Do not merge: the lead merges into the integration branch. No release, no main, no servers. Stay subscribed to your PR:
further tasks and answers from the lead come as PR comments.
