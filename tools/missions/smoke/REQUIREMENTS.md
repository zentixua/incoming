# Complete techniques: every smoke and dust effect drawn by the technique (Artem 01.12 00:25 Warsaw)

Artem: "Finish each technique properly in every aspect, so that the picture of each technique fully reflects it: all types of visual effects that belong to it." The comparison clips showed half-done techniques (fullvol still drew fire smoke, debris trails and water spray as old PNG puffs; puff variants ran with the smoke budget switched off).

## Requirement
A technique is complete when EVERY smoke, dust and vapour effect Incoming draws for conventional strikes and launches is drawn by that technique, for the effect's whole life, with no fallback to another technique (no first-instant puffs, no far-cloud fallback, no crossfade from or to another look), and it runs as it would ship: no diagnostic switches, its own frame budget on, no twitching, cost reported.

## Effect checklist (each one must be in the technique)
1. Blast cloud: cap and stem of every land strike (Shahed-136, Lancet, Grad, cruise missile, B-2), from the first frame to its end.
2. Ground dust: the low skirt, the wave-lifted dust and the crushed-debris dust (light and thin, foot optical depth ~0.35-0.55 as in footage, coloured by the soil).
3. Ejecta curtain: soil and debris dust thrown up by the crater.
4. Fire smoke: crater-fuel fires, substation oil fires and other Incoming fire sources: rising columns bent by wind, for the fire's whole life.
5. Smoke trails of burning debris flying out of the blast.
6. Launch clouds at launchers (Grad salvo, cruise booster, SAM), low and wide at first, then lifting and thinning.
7. Projectile smoke trails that the mod keeps (Grad rockets, rocket boosters, SAM interceptors).
8. Water strikes: spray column, mist and condensation.
9. Haze: the long-lived smoke layer that drifts over the town after a raid, and its far view (Voxy distances).
10. Many strikes at once: 150-strike raid without missing smoke, holes, cut edges, blocks or pops.

Not part of the technique (stays as is): fireball and flames (fire, not smoke), solid debris pieces, vanilla block-fire smoke (vanilla's own), the nuclear effects.

## Shipping conditions for every clip
- Real frame budget on (no "draw everything" switch); no twitching: rig gate, shake off, smoke-only pops <= 1.5 %, p95 <= 0.2 (flipbook 0.4 %, fullvol 0.1 %).
- Three views: day from above (angle-2), dusk, street (beach spot, 8 m).
- Live fps p50 / 1 % low in the legend.
- Laws unchanged: where, when, how much, colour, lifetime from CloudModel/GroundDust/LaunchCloud/fire laws.
