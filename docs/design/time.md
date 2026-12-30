# Time in Incoming: how long consequences last

*Everything a strike puts into the air (clouds, dust, the mushroom, smoke, rain and fallout on their way down) lives in real time and leaves
with the wind, like Minecraft's own clouds. What it leaves in place (fires, contamination, power, your body) runs in real time while the strike
is still playing out, then ages with the world's day: a 24-hour day is real life, a vanilla day compresses it with its sky. When everyone sleeps,
the night moves both on.*

Decided by Artem, 26.11; built. The rules are §8.3 (code and tests name them by that number). Numbers: 15 kt surface burst, default settings, game scale.

## The two rates

- **Real time** is the game's running time: ticks on the server, unpaused client ticks on the client. Lag, `/tick rate`, `/tick freeze` and pause slow or stop
  it with the rest of the world.
- **The world's day** is `base/api/WorldClock` (1000 clock ticks = one hour of the day, never slower than real, never backward). Its rate k against real
  time: vanilla 72 (an hour in 50 s), a 2-hour day 12, a 24-hour day 1.
- `nuclear/NukeClock` and `util/StrikeClock` join them for a strike: real for its show, then the world's rate.

Vanilla itself runs almost everything on ticks: crops, fire and mobs do not move on during sleep; only the sky and the weather timer jump.

## What runs on which

| Real time, all days alike | Lasts |
|---|---|
| Flight, warnings, launchers, air defence, sirens; flash, fireball, wave, damage, ruins, panic | seconds to minutes |
| Mushroom cloud (`MushroomModel.lifeSeconds`) | 1 kt 22 min, 15 kt 27 min |
| Nuclear dust (`PallField`) | 1.6 h; at 1.5 km 1 % of the light passes at 21 min, 11 % at 31, 47 % at 45, 86 % at 65 |
| Conventional cloud and ground dust | until the air has thinned them below sight: tens of seconds to minutes; the law's own cap 1 h (`CloudModel.LIFE_MAX`) |
| Trails | at most 20 min (`TrailModel.LONGEST`) |
| Crater fuel fire | Shahed 2.5 min, missile 16 min |

| Real for the show, then the world's day | World time |
|---|---|
| Firestorm, its light and heat | full at 20 min, held about 3 h, out by 9–12 h (28–30 real min on a vanilla day) |
| Fallout and contamination on the ground | t^−1.2, to the law's end |
| Radiation sickness; burns; hearing | 36 h to 6 weeks; heal in 7–35 days; 16 h, eardrum 28–56 days |
| Power | tripped zone 2–24 h, damaged belt 2–14 days, substation `restore_hours` 18 h |

## 8.3 The rules

1. **Two ages per strike.** The motion age M is real time plus every counted jump (rule 7) since the strike. The
   strike clock S equals M during the show and runs at the world's rate after it; S ≥ M always.
2. **The air on M, whole.** Every body in the air lives its whole law on M: rise, spread, drift, settling, thinning,
   light, and what falls from it. This covers the blast and conventional clouds, ground dust, the nuclear dust blanket,
   the mushroom and its stem, trails, fire smoke, black rain and fallout in flight. Such a body leaves by its own
   motion. All bodies share this rate, so two strikes' dust in the same air ages alike.
3. **In place on S.** What stays in place reads S:
   - fires (growth, strength, burning down), their light and heat;
   - contamination and fallout on the ground, and their decay;
   - outages and repairs;
   - injuries (rule 8).

   Ruins are permanent; the staged collapse is part of the blast (real).
4. **Handoffs carry the state at the moment.**
   - Smoke leaving a fire is emitted per real second at the law's rate for the fire's strength at its S, then lives on
     M. A fire never flares when the day compresses it; on a short day it emits less in total, because it burns for
     less real time.
   - The haze over and downwind of the fires is these parcels. Black rain is their rain-out, where they are, while they
     are drawn; the rain's window (`BlackRainModel.END_S`) becomes the parcels' law. At k = 1 a point gets its 90 min;
     on a vanilla day the fires stop feeding the parcels within ~10 min of the show, so a point gets at most ~8–10 min.
   - Fallout arrives where and when its law carries it (M), also from the stabilized cloud after it is too thin to
     see, as in reality. Its age on the ground at a place is its arrival age (M) plus the strike clock that has passed
     there since it landed (S now − S at arrival). The same holds for black-rain deposit. S at any past real time comes
     from a saved history of the world clock per detonation (one sample a real minute until its last arrival, at
     most ~17 h).
   - Fallout on the ground follows its law to the end. After the trace's last arrival above the radiation model's floor (15 kt: out to ~400 km,
     ~17 h at most) a detonation keeps only a compact ground field (bounded cells, evaluated near players), dropped when its strongest cell falls
     below that floor: years of world time at ground zero, as after a real surface burst.
5. **The show is the strike's own phase, from its laws.**
   - A detonation's show lasts 20 min: Hiroshima's firestorm formed about 20 min after the burst.
   - A conventional strike's show lasts until its cloud has stopped rising (the cloud law's apex, π/N: 2–5 min) and its
     own crater fuel has burnt out (`FuelPool`: Shahed 2.5 min, missile 16 min), so a crater fire's fade (its last
     fifth, 192 s for a missile) is never compressed. The firestorm burns down on S by design: it lasts hours of world
     time.
   - After a show, S joins the world's rate by a new rate blend: dS/dt = 1 + (k − 1)·u, with u a smoothstep of r / 60 s
     (presentation), r the real seconds since the show's end and k the world's rate without jumps. It never overshoots
     k and never catches up the show.
6. **The world's rate k** is the day's measured advance per real time, never below 1 (`base/api/WorldClock`).
   - When the day stops advancing (the `doDaylightCycle` gamerule, or a mod that holds the time), k keeps the last
     running rate, vanilla 72 if it never ran. Stopping the sun stops the light, not the world.
   - A mod that turns the vanilla cycle off but advances the time itself is measured as running.
7. **Jumps.** A jump is a forward step of the day of at least an hour in one tick: a sleep skip, `/time add`, or,
   while the day runs, a `/time set` whose forward distance (modulo one day) is under 12 hours (a night skip).
   - With no awake player (spectators and idle players included) in its dimension (single-player sleep, or every
     player there asleep), a jump adds its hours once to M and S of every strike in that dimension and ends their
     shows.
   - With an awake player there, nothing drawn changes in front of anyone: the air (M), the fires and the shows keep
     their time. The jump still moves what nobody sees change: ground dose and contamination, injuries, outages and
     repairs (each a recovery clock of its own, rule 8). So a sleep or an op's `/time add` heals and repairs as a night
     does, while the watchers' picture stays whole.
   - A step under an hour is a rate, not a jump: the in-place clocks follow it through the world clock, the air ignores
     it. With the day stopped, `/time set` only chooses the light. A backward set never invents days.
   - Flight and the blast wave are never jumped: they finish in seconds at their speed, and their damage stays in the
     work budget. A jump that falls while a front is still crossing waits for the front to end (within ~1 min), then
     counts only if nobody in the dimension is awake by then. The sleepers woke with the skip and watch the strike, so
     it is usually a jump someone sees.
   - Gradual time-lapse sleep mods are a rate: the ground follows it and the air keeps real time (limit: after a lapsed
     night the plumes are where real time puts them).
8. **Shared states and bodies.** A state with several causes (a body's hearing, burns and sickness; a district's
   outage) recovers at real rate while any cause is in its show, then at the world's rate through the same blend;
   counted jumps count. A body's injuries, hearing included, are kept by the
   server and advance only while it is in the world: relogging cures nothing and a night offline kills nobody. Exposure windows (the ear's 2-min
   dose) are event time, M.
9. **Real time is game time.** Lag, `/tick rate`, `/tick freeze` and pause slow or stop every clock with the world, on
   the server and on the client (the client level's tick, the replay position).
10. **Server-defined.** The clocks are functions of server anchors: the world clock at the strike, the real time and
    world clock at the show's end, and the saved counter of counted jumps. Conventional strikes are recorded on the
    server and sent to late joiners and on a replay seek like detonations, so everyone sees one state.
11. **`doFireTick false`.** Strikes light no block fire that the rule would keep burning forever. The crater fuel fire
    removes all of its own blocks at burn-out, and the firestorm runs its law.

## Why the split goes by body

With space and speeds real, no term of anything in the air can be compressed: it would race, lose mass it never lost, shrink its footprint or pop.
Tried by number:
- The dust ends by dilution and transport (`DustModel.FINE_S`, 800 s e-folding, fitted to Hiroshima: dark ~20 min at 1.42 km, lighter by 30). Settling alone keeps
  82–92 % of it through 95 min, so compressing that leaves the dust an hour; compressing `FINE_S` too clears it in about 1.5 min with its
  mass landing nowhere.
- Compressed settling shrinks a footprint by about k: on a vanilla day 29 % of all fallout on a 2 km stretch at 8 km (12 times the law's dose), black rain on
  0.39–0.65 km instead of 21.6–36.
- A compressed fuel fire of a missile passes its last fifth, 192 s, in 4 s.

Compression has no seam only for what stays in place and changes in place.

Other principles looked at, and what each does that a player objects to:

| Principle | Fails by |
|---|---|
| Everything on the day | the show over in 20 s on a vanilla day; the same nuke differs from pack to pack |
| Everything real | a firestorm of 12 real hours; sleep changes nothing; a war server piles them up |
| The show real, then all of it on the day | dust at 180–540 m/s |
| Only the look on the day | a Shahed's smoke gone 3–6 min after the hit, mass drawn that was never lost |
| Real where watched, or near, or by each player's own sleep | state depends on who looks: a replay and two neighbours disagree |
| Always the vanilla pace | a 24-hour day no longer plays as real life |
| Rain washes the air | this principle on a dry day, chance on others |
| Motion real, amounts on the day | the three numbers above |

## What no principle removes

- **The dust's hour on a vanilla day.** Players of survival and owners of servers want it gone by 20–25 min, those who want realism its physical hour. In single player the
  next night comes at most ~11 min after the show, and sleep clears the air. On a server that takes every player of the dimension asleep; else the dust leaves by its law, by ~95 min.
  A shorter one would be a deviation against "smoke or fire shorter than its law"; not taken.
- **One sleeps, others watch.** The watchers win: nothing drawn changes in front of anyone; doses, injuries and repairs move.
- **The wind stays on game ticks** (`base/api/Wind`), 72 winds a day under a 24-hour day: else a sleep would swing the live wind in one tick.
- Durations have no setting. They come from the laws; the only time constants are the length of the show and marked blends (`presentation`).
