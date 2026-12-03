# Mission f-film: Artem's acceptance F, one showcase per weapon and the raid, vanilla then shaders, to his phone

Budget: GPU about 4 h (14 takes), CPU alongside; laptop only, one GPU job at a time.

## Goal (Artem, binding)
One clip per weapon, each from launch to the last dust: Shahed-136, Lancet, Grad salvo, cruise missile, B-2 bunker-buster,
air defense shooting down an incoming Shahed-136, plus the 150-strike raid. Each filmed without shaders, then with Artem's
shader pack, and sent to Artem's phone with a one-line Russian legend. Start only when the lead says the smoke look is final
(fxgrid, PR #866) and names the head to film (REF below).

## What is ready (branch claude/fxpar-f, from the raid rig branch)
- `tools/raid_rig.py run … --scene show-<weapon>`: one take per showcase (Flashback recording of a scripted world on the rig's
  template, the volcano town), filmed afterwards from the replay with several fixed cameras, joined into `show-<weapon>.mp4`
  (the shots in order, cuts between cameras). Scene data, cameras and the reasons for each: `tools/showcase.py`.
- `tools/raid_rig.py check --root R`: every showcase's plan rules (shots in time order, every camera within the recording
  player's loaded world for its whole shot, the last shot past the last dust) and every camera's sight lines over the
  template world's region files (`tools/map_sight.py`). Exit 0 = no problem; run it after any change to showcase.py.
- `tools/show_check.py --root R --scene show-<weapon> --tree <tree>`: the scene's commands on a headless dedicated server
  over a copy of the template world (no GPU): orders accepted, launcher spots, tracks, impact time and place.
- The raid scene is unchanged (`--scene raid`, the default).

## Takes
R=/mnt/data/projects/incoming/mod/run/agents/smoke-rig (the existing rig root and its template; nothing there is changed).
REF: the head the lead names (a git ref or a jar). Each `run` is one `laptop_job.sh --gpu --wait --full --acceptance` job
(waits while Artem plays). Run them one after another, in this order; gate each before the next.

| # | take | command | min (take + export) |
|---|------|---------|---------------------|
| 1 | Shahed-136 | `tools/raid_rig.py run --root $R f-shahed-v REF --scene show-shahed` | 10 + 12 |
| 2 | Lancet | `tools/raid_rig.py run --root $R f-lancet-v REF --scene show-lancet` | 8 + 10 |
| 3 | Grad | `tools/raid_rig.py run --root $R f-grad-v REF --scene show-grad` | 8 + 11 |
| 4 | cruise missile | `tools/raid_rig.py run --root $R f-missile-v REF --scene show-missile` | 23 + 18 |
| 5 | B-2 | `tools/raid_rig.py run --root $R f-b2-v REF --scene show-b2` | 20 + 15 |
| 6 | air defense | `tools/raid_rig.py run --root $R f-sam-v REF --scene show-sam` | 7 + 7 |
| 7 | raid | `tools/raid_rig.py run --root $R f-raid-v REF --town volcano --view angle-2` | 10 + 30 |
| 8-14 | the same with shaders | the same commands, names `f-<weapon>-s`, plus `--shaders` | about the same + 20 % |

Vanilla first (all seven), then shaders (Concept: the look is accepted without shaders first). Each take's output is
`R/<name>/`: one mp4 per shot, `show-<weapon>.mp4` (the joined clip; the raid: day-angle-2.mp4, day-street.mp4,
dusk-angle-2.mp4), summary.json, check.jsonl, take.log, film.log, frametimes.txt.

A take that fails a gate for a reason in the rig (a camera, a timing) is fixed in showcase.py, `raid_rig.py check` passes,
and the take is redone; `--reuse` films the same take again after a camera-only change (no new GPU take).

## Gate per take (all must hold before delivery)
1. Ran: summary.json `film_exit` 0 and `clip_check_exit` 0 (clip_check: no black, torn or frozen frames, constant clock,
   audio as long as the video, peak under -0.5 dBFS); every shot has its mp4 and the joined clip exists.
2. The strike happened as checked: take.log has the scene's `Strike:` line (Grad: `rocket ×40`), an `Impact series summary`
   line, no `/ERROR]` line from `ua.zentix` and no exception from the mod (AIOOBE included). Air defense: a
   `Projectiles: … shot down by a SAM` line.
3. No twitch: `uv run tools/raid_jitter.py --smoke-mask R/<name>/impact.mp4 --from 8 --to <its length - 1>` (air defense:
   `intercept.mp4 --from 12`), and the same over `end.mp4` where the show has one: `smoke_pops` <= 0.015 and
   `smoke_pop_p95` <= 0.2 (thresholds of tools/missions/smoke-film.md; references with camera shake off: flipbook 0.4 % /
   0.0, fullvol 0.1 % / 0.0). The raid: `day-angle-2.mp4 --from 130 --to 178` as in smoke-film, and the whole of the others
   reported.
4. Frame check (you judge stills and short crops, ffmpeg): the subject mid-frame in every shot and never hidden (the
   launcher and the projectile leaving it; the projectile against the sky growing and passing over in the approach; the
   impact, fireball, debris and the cloud rising in the impact shot; the last dust fading in the end shot); no foreground
   block, tree or roof in front of the subject; the world built in the first frame of each shot (no void, no missing
   chunks; a shot starting in an unbuilt world means the player came back too late: raise `back_s` or the launch range);
   no twitch, no one-frame haze flash near the camera, no squares (block-shaped opaque patches, burning leaves, card edges),
   no white or lit band, no missing smoke (a strike with no cloud, dust or fire smoke, a hole or a straight cut edge). One
   line per shot in the take's README (pass, or the defect with its time and shot).
5. Shaders takes: everything above, and nothing broken or worse than the vanilla take of the same show (Concept: under a
   shader pack every effect works and looks at least as good).

Record per take, as smoke-film did: `media/f-<name>/` on this branch with `gate.json` (jitter lines, fps from summary.json),
`README.md` (pass or fail, the frame-check lines) and at most 6 JPEG frames of at most 300 KB (defects first). No video in
git.

## Delivery
Each take that passes goes to Artem's phone at once, with its legend, the way smoke-film sent its clips
(`tailscale file cp <file> pixel-9a:`; retry until it succeeds):
```sh
cp R/f-shahed-v/show-shahed.mp4 R/deliver/F-shahed-vanilla.mp4
printf '%s\n' "<legend>" > R/deliver/F-shahed-vanilla.txt
tailscale file cp R/deliver/F-shahed-vanilla.mp4 pixel-9a: && tailscale file cp R/deliver/F-shahed-vanilla.txt pixel-9a:
```
The raid sends `day-angle-2.mp4` (and day-street, dusk-angle-2 only if the lead asks). Record each delivery in the mission's
events and on the PR.

Legends (one line each; add « — без шейдеров» or « — с шейдерами»):
- Шахед-136: «Шахед-136: старт с катапульты на побережье, полёт вдоль берега, удар у набережной, дым и пыль до конца.»
- Ланцет: «Ланцет: старт с катапульты, кружит над пляжем, пикирует; пыль до конца.»
- Град: «Град: залп всеми 40 ракетами за 3,5 км от города, разрывы на пляже у набережной, пыль до конца.»
- крылатая ракета: «Крылатая ракета: старт в 3,5 км, полёт низко над землёй, горка и удар по пляжу; пожар и дым до конца.»
- B-2: «B-2 проходит над городом, бомба уходит под землю и взрывается; пыль до конца.»
- ПВО: «ПВО на пляже сбивает Шахед-136 на подлёте.»
- налёт: «Налёт: 150 ударов по городу за две минуты (Шахеды, Грады, крылатые ракеты).»

Shows with long dust (the missile's fuel fire 15.7 min, the B-2's dust 12.4 min, the Shahed's 3.2 min) jump to the end
in their last shot (the missile also shows its fire at 5 min); the legend may add «последние секунды — через N минут» with
N from the end shot (missile 15, B-2 12, Shahed 3).

## What each show does (headless checks, origin/main fe841d5bf, R/show-check/<show>/facts.json)
| show | launch (launcher) | flight | impact | cameras |
|------|-------------------|--------|--------|---------|
| Shahed-136 | catapult -2370.5 69 546.5, fires east | along the coast at 117 m | 35.8 s, dives 17-30 m past the beach aim point | launch 55 m south of the catapult; approach over the water 100 m short, looking west 12° up; impact 95 m upwind over the bay; end = impact camera |
| Lancet | catapult -2369.5 69 546.5 | 110 m, over its beach target at 43 s, circles 47 m out for 25 s ± 20 % | 71.5 s on the aim point | launch as Shahed; approach on the shore 80 m short; impact 110 m upwind (orbit in frame) |
| Grad | BM-21 2428.5 64 484.5 (3.46 km east), 40 rockets in 20 s | ballistic | first rockets 33 s, last 51 s, 30 m spread | launch 45 m north of the launcher; approach east over the water looking 29° up; wide 210 m upwind |
| cruise missile | launcher 2428.5 64 484.5 | low over the land and the shore | 47.3 s on the beach | launch as Grad; approach east; impact, then the fire at 5 min and the end at 15.7 min |
| B-2 | from the west (heading only) | 170 m over the target at 240 m/s | bomb into the sand 41.2 s, rests 9.5 m deep | approach looking 37° up to the west; wide 210 m upwind; end at 12.4 min |
| air defense | Shahed as above; SAM -1037 64 575 armed at 26 s | | interceptor off the rail 27.3 s, drone down at 30 s 230 m west, 116 m up | launch as Shahed; SAM camera 40 m east of the SAM over the water, looking west at the drone's path past the rack |

## Known limits
- Camera shake is off in the rig's copies (`no_shake`, as for every raid take: the jitter gate reads a shaking frame's
  edges as smoke pops; replayscan's film mode turns it off anyway). Page media (client-scenario.md) keeps it on: if these
  clips become page media, that is the lead's call.
- Wind is fixed by the template world's game time (Pasquill C, 7.3 m/s toward north-north-west): the cameras stand upwind.
  A new template (another `prepare`) changes the game time and so the wind: rerun `show_check.py` and redo the cameras.
- The Lancet's loiter time is random (25 s ± 20 %): its impact shot covers the whole range; the cut lands within ±5 s.
- The B-2's dust lifetime comes from the cloud model of this branch's base (the other lifetimes from origin/main
  fe841d5bf); the smoke work in flight may change lifetimes: the lead's final REF decides, the end shots have a 5 s margin.
- Numbers from the headless checks (show_check facts under R/show-check/) were taken with the mod at origin/main
  fe841d5bf; if REF changes flight or launcher placement, rerun `show_check.py` for each show before its take (5 min each,
  CPU) and compare the impact time with `hit_s`.
