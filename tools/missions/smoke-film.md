# Mission smoke-film: film the per-group smoke comparison and send each finished group clip to Artem's phone

Budget: time 24h, cpu 30h, gpu 480m

## Goal (Artem, 01.12 01:18 Warsaw, approved)
Four comparison clips, one per effect group, each sent to Artem's phone as soon as it is ready. A clip is a 3-way split
screen of three smoke techniques: the same deterministic 150-strike volcano-town raid, then the group's one-strike
close-up(s); each panel labelled with its variant and the live fps of its take (p50 / 1 % low); title cell and legend in
Russian. Groups, panel order, close-up scenes and the heads to film: `tools/missions/smoke-heads.md` on this branch
(origin/claude/project-thread-skwxs5-rig), owned by the task owner (smokelead, a cloud executor), who pushes updates.
Background, for reading only: incoming `.claude/rules/rigs.md`, `tools/raid_rig.py`, `tools/raid_compose.py`,
`tools/raid_jitter.py` docstrings on this branch.

## Steps
1. Open a draft PR from this branch (title "Raid rig: per-group smoke comparison takes (review tooling, not for
   merge)") and write it to the mission dir's PR file. Work in a worktree of claude/project-thread-skwxs5-rig; push only
   to that branch (never main, never the variant branches).
2. Read smoke-heads.md from `origin/` after `git fetch`. For every `ready` row whose sha has no passed take yet, film it:
   `tools/raid_rig.py run --root <R> <variant> <sha> --town volcano --view angle-2` (raid: day-angle-2, day-street,
   dusk-angle-2) and the same variant once per close-up scene used by any of its groups
   (`--scene close-land|close-launch|close-water`, each scene its own root `<R>-<scene>`, same variant name). Use the
   existing rig root (the one earlier raid takes used, with its `template/`); `prepare` a new one only if none exists.
   raid_rig runs each take through `tools/laptop_job.sh --gpu --wait` (waits while Artem plays). One GPU job at a time.
3. Gate every take, for a twitch: `uv run tools/raid_jitter.py --smoke-mask <clip> --from 130 --to 178` on the raid's
   day-angle-2. Pass: `smoke_pops` <= 0.015 and `smoke_pop_p95` <= 0.2 (camera shake off: references flipbook 0.4 % /
   0.0, fullvol 0.1 % / 0.0). Also run it over the whole of day-street and each close-up and record the numbers; a
   value above those thresholds there means: look at the pop frames, and a real twitch (smoke, not the fireball or a
   camera cut) fails the variant.
4. Frame-check every take (you judge the frames; extract stills and short crops with ffmpeg): no twitch, no one-frame
   haze flashes near the camera (street), no squares (block-shaped opaque patches, burning leaves, card edges), no white
   or lit band (beach/haze turning whitish, a bright stripe at the haze layer), no missing smoke (a strike with no cloud,
   dust or fire smoke, a hole or a straight cut edge in the raid's smoke), no crash or AIOOBE in take.log. Also note the
   look against REQUIREMENTS (blast cloud, light thin ground dust, ejecta, fire columns bent by wind, launch clouds,
   trails, water spray, haze) in one line each.
5. Push results per take to this branch: `media/smoke-<variant>-<sha>/` with `gate.json` (all jitter lines + fps from
   summary.json), `README.md` (pass/fail, each defect with time and view, frame-check lines), and at most 6 small JPEG
   frames (<= 300 KB each; the defects first). No video in git. Commit, push, and add one line to the mission's
   events.md (`<variant> <sha>: gate pass|fail, defects ...`), so the task owner and the lead see it on the PR.
6. A group's clip is composed only when all three of its variants have a `ready` head whose takes all passed steps 3-4.
   Compose with `tools/raid_compose.py` (title, part names "150-strike raid" / "one strike, close" and panel labels
   in Russian, translated from smoke-heads.md; extend it for two close-up scenes if a group lists two, as consecutive parts). Then send to Artem's
   phone by `tailscale file cp` exactly as the rig sent earlier clips (same device; find it in this machine's earlier rig
   deliveries or `tailscale status`), together with `G<n>-legend.txt`, in Russian, plain words, no jargon, at most 8
   lines: what each panel is (by technique in plain words: fullvol = volume smoke, flipbook = animated sprites, soft = soft puffs,
   ribbon = ribbons), live fps p50 / 1 % low per panel, that all three passed the twitch check, what to compare in this group,
   and what each panel still lacks (from the README defects or the head's known gaps listed in smoke-heads.md notes if any).
   Record the delivery in events.md (`G<n> sent`).
7. Wait for new heads: when no `ready` row is left to film and fewer than four clips are sent, start a systemd user unit
   that polls `git fetch` every 10 min and exits when the blob of `tools/missions/smoke-heads.md` on origin differs from
   the one you last read (`systemd-run --user --unit smoke-heads-wait ...`), write `smoke-heads-wait` to WAITING, and
   end the turn. A changed sha of an already filmed variant: film it again and recompose (and resend) the groups whose
   clips used the old head, with a legend line saying what changed.
8. DONE when G1-G4 are sent (report: clips, gate table, defects, fps per variant). A variant that keeps failing is the
   owner's problem: report it in events.md and keep waiting for its next head; never fix variant code yourself.

## Limits
- Never touch Artem's game, his Prism instance, his worlds or settings: the rig works on its own copies (rig root).
  GPU only through `tools/laptop_job.sh --gpu --wait`; full-pack jobs singly; temp on disk (`$TMPDIR` or `mod/run/`).
- No merges, no releases, nothing public. Clips go only to Artem's phone.
- Do not delete earlier takes or rig roots; move surplus aside.
