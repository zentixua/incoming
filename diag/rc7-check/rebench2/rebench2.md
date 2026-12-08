# Incoming 3.15.0: frame-cost re-bench of #907's review head e6891c50f

08.12.2026, laptop (RTX 4060). Follow-up to `rebench.md` (6ad030cf3) and `report.md` (rc.7). Nothing merged, no PR
opened, no code changed, no server touched. Artem's game, instances and settings untouched. GPU lease released by the
bench, no sandbox running.

## Summary

| Item | Verdict |
|---|---|
| Gate, valid runs (B-2 = #907 against A1 and A2-2 = 85f50b20d) | **Every gated metric passes.** Render-thread CPU p95 outside camera +5 % (against A1 +15 %); rc.7 was +35..54 %. GPU p50 +3..+13 %, the same as rc.7 (+4..+13 %) and 6ad030cf3 (+5..+10 %) |
| GPU side (the open question) | #907 leaves the GPU the same as rc.7. The +10 % over 85f50b20d is in the same parts in rc.7, 6ad030cf3 and e6891c50f. The effects quads pass grows by +0.3..0.5 ms. Most of the growth is the pall pass's ray march: +0.5 ms outside, +1.3 ms inside, +4.7 ms at the impact window (not gated) |
| Look flags | None (`verdict.json` notes empty) |
| Bench formal state | "fail", only because three of six runs are invalid (the lost-Shahed defect from `rebench.md`, on both jars). This time each jar has a valid run: A1 and A2-2 for the base, B-2 for #907 |

**Verdict:** e6891c50f holds 6ad030cf3's result. The CPU regression stays fixed, every gated metric passes against
both valid baselines, and there are no look flags. The GPU is +3..+13 % in the gated windows, inside the 25 % gate. The
same growth was in rc.7 before #907, so it comes from the changes #907 sits on (main 85f50b20d..92bfd8d73: #901-#906),
not from #907's review fixes.

## 1. Run

`tools/stand/run.sh rc7fix2 ci:e6891c50f --against ci:85f50b20d --packs none --scenes 100`, worktree from `origin/main`
92bfd8d73. Settings as before: 2560x1600, no shader pack, warm-up, then A1/B/A2 in one GPU session plus the bench's own
retry of the pair (A1-2/B-2/A2-2). That retry is the second try: each jar has a valid run, so I did not start the
bench a second time.

- Candidate: CI `incoming-jar` of #907's run 48018641525 (all checks green, Итог success). It is the PR merge of
  e6891c50f into 92bfd8d73, `incoming-3.14.3-dev+472021bac9.jar`, sha256 `5e45691f…4470fa`.
- Base: `incoming-3.14.3-dev+e5f2ca33ca.jar` (85f50b20d), sha256 `dc21c731…07abc`.
- Results: `/mnt/data/projects/incoming/mod/run/stand/out/rc7fix2/`. Log: `incoming-wt-rc7fix2/mod/run/rc7fix2/bench.log`.

### Validity

| Run | Jar | Hits at salvo 100 | State |
|---|---|---|---|
| A1 | base | 100 | valid |
| B | #907 | 99 | invalid |
| A2 | base | 98 | invalid |
| A1-2 | base | 97 | invalid |
| B-2 | #907 | 100 | valid |
| A2-2 | base | 100 | valid |

The defect is the one in `rebench.md`. In each invalid run, exactly as many Shaheds as are missing leave the loaded
chunks (`leave … DISCARDED`) 3-6 times and are never seen to land: A1-2 3 (`84616791…`, `b0ed06f7…`, `210d3102…`),
A2 2 (`39c4b332…`, `3cea9f14…`), B 1 (`639e7510…`). The salvo then waits its timeout, and the later windows are measured
about 250 s late, after the smoke has gone (GPU p50 0.7-4.5 ms). It hits both jars, so #907 does not cause it. It
stays on the next-update list.

The bench's own gate on pair 2 used bases A1-2 (invalid) and A2-2, and took the larger of the two, that is A2-2. The
table below compares B-2 with both valid baselines.

## 2. Gate (B-2 against A1 and A2-2), beside rc.7 and 6ad030cf3

| Window | Metric | rc.7: A1 → B / A1-2 → B-2 | 6ad030cf3: A1-2 → B-2 | e6891c50f: A1 / A2-2 → B-2 | e6891c50f change | Gate (25 %) |
|---|---|---|---|---|---|---|
| 100/outside | render-thread CPU p95, ms | 3.95 → 6.09 (+54 %) / 4.11 → 5.55 (+35 %) | 4.23 → 4.36 (+3 %) | 3.85 / 4.22 → 4.42 | +15 % / **+5 %** | pass |
| 100/outside | GPU p50, ms | 11.91 → 12.83 (+8 %) / 11.79 → 13.34 (+13 %) | 11.91 → 12.62 (+6 %) | 11.53 / 11.83 → 13.03 | +13 % / **+10 %** | pass |
| 100/edge | GPU p50, ms | 18.34 → 19.47 / 18.84 → 19.63 | 18.92 → 20.81 (+10 %) | 18.05 / 18.88 → 19.41 | +8 % / **+3 %** | pass |
| 100/edge | thread p95, ms | 4.18 → 4.86 / 4.23 → 4.78 | 4.14 → 4.20 (+2 %) | 3.93 / 4.86 → 4.49 | +14 % / **-8 %** | pass |
| 100/inside | GPU p50, ms | 19.26 → 21.28 / 18.97 → 21.28 | 20.18 → 21.14 (+5 %) | 19.67 / 18.92 → 21.24 | **+8 %** / +12 % | pass |
| 100/inside | thread p95, ms | 5.62 → 5.33 / 4.69 → 5.26 | 5.69 → 4.84 (-15 %) | 4.43 / 4.41 → 4.77 | **+8 %** / +8 % | pass |
| 100-hit (not gated) | GPU p50, ms | 23.56 → 28.16 / 23.90 → 26.34 | 22.76 → 25.43 | 23.60 / 23.49 → 28.10 | +19 % / +20 % | - |
| 100-hit (not gated) | thread p95, ms | 25.18 → 37.28 / 26.87 → 34.11 | 33.61 → 25.68 | 24.80 / 31.01 → 29.06 | +17 % / -6 % | - |

Bold: the change against the base the gate takes (the larger valid baseline). Against A1 alone every gated metric is
still under 25 % (largest +15 %). The two valid baselines differ by up to 24 % in the same window (edge thread p95
3.93 / 4.86), so the bench's single-pair noise is of the size of the changes here.

## 3. GPU side

GPU per pass from `FxLayer.describeTiming` (mean over each window), and pall pass parts from `PallPass.describe`.
Base = mean of A1 and A2-2.

| Window | Layer quads | Ribbon pieces | Smoke quads half / full res | Quads pass GPU, ms | Pall pass GPU, ms | of it: rays, ms | Frame GPU p50, ms |
|---|---|---|---|---|---|---|---|
| 100/outside | 810 → 1430 (1.8x) | 553 → 1040 | 456 / 524 → 461 / 1261 | 0.61 → 1.10 | 9.72 → 10.60 | 5.47 → 6.05 | 11.68 → 13.03 |
| 100/edge | 205 → 344 | 92 → 145 | 38 / 177 → 81 / 275 | 0.16 → 0.16 | 16.60 → 17.05 | 7.88 → 9.05 | 18.47 → 19.41 |
| 100/inside | 573 → 1461 (2.5x) | 508 → 892 | 476 / 249 → 1016 / 946 | 0.83 → 1.11 | 16.14 → 18.10 | 7.64 → 8.90 | 19.30 → 21.24 |
| 100-hit | 5250 → 10097 (1.9x) | 4468 → 5449 | 1771 / 4299 → 3878 / 7723 | 0.76 → 0.79 | 20.69 → 26.12 | 12.91 → 17.63 | 23.55 → 28.10 |

Pall pass parts across all three benches (GPU / near volume / rays / composites, ms):

| Run | 100/outside | 100/edge | 100/inside | 100-hit |
|---|---|---|---|---|
| rc.7 A1-2 (base) | 9.33 / 1.19 / 5.24 / 1.48 | 16.60 / 5.62 / 7.64 / 1.71 | 16.08 / 5.34 / 7.52 / 1.70 | 20.35 / 4.05 / 12.81 / 1.55 |
| rc.7 B-2 (92bfd8d73) | 10.06 / 1.27 / 5.76 / 1.56 | 16.86 / 4.93 / 8.59 / 1.73 | 17.78 / 5.52 / 8.90 / 1.76 | 21.95 / 3.58 / 14.84 / 1.51 |
| 6ad030cf3 A1-2 (base) | 9.92 / 1.30 / 5.64 / 1.51 | 17.08 / 5.54 / 8.16 / 1.75 | 17.23 / 5.63 / 8.37 / 1.75 | 18.55 / 3.76 / 11.30 / 1.53 |
| 6ad030cf3 B-2 | 10.08 / 1.35 / 5.75 / 1.51 | 18.18 / 5.91 / 8.88 / 1.75 | 17.63 / 5.81 / 8.55 / 1.73 | 21.77 / 4.18 / 14.05 / 1.57 |
| e6891c50f A1 (base) | 9.45 / 1.30 / 5.31 / 1.44 | 16.38 / 5.48 / 7.68 / 1.66 | 16.25 / 5.26 / 7.87 / 1.68 | 21.50 / 4.30 / 13.48 / 1.66 |
| e6891c50f A2-2 (base) | 9.90 / 1.30 / 5.62 / 1.53 | 16.67 / 5.26 / 8.08 / 1.71 | 15.83 / 5.27 / 7.40 / 1.71 | 19.60 / 3.73 / 12.34 / 1.55 |
| e6891c50f B-2 | 10.56 / 1.35 / 6.05 / 1.60 | 16.96 / 4.52 / 9.05 / 1.77 | 18.02 / 5.73 / 8.90 / 1.78 | 25.95 / 4.56 / 17.63 / 1.58 |

What the numbers say:

- **The quads ratio is unchanged from 6ad030cf3:** layer quads 1.8x outside, 2.5x inside, 1.9x at impact; full-resolution
  smoke quads 2.4x outside and 3.8x inside. rc.7 had the same ratios (outside 782 → 1485).
- **The quads pass itself costs +0.3..0.5 ms** outside and inside, and nothing at the edge and impact windows.
  That is 3-4 % of the frame. rc.7 had +0.17..0.33 ms.
- **The rest of the GPU growth is the pall pass's ray march:** +0.6 ms outside, +1.2 inside, +1.2 at the edge, +4.7 at
  impact. Near volume and composites barely move. Every candidate run grows its rays, rc.7 included (+0.2..+2.1 ms against
  its own base), so the source is in 92bfd8d73's changes that #907 sits on. The rays grow in every window, outside
  the cloud too, and together with the smoke-quad count. That points to #901's doubled trail smoke, but it is not
  proven. This bench cannot separate #901 from #902-#906: that needs a pair against a jar of 92bfd8d73 minus #901.
- **Frame GPU p50 against rc.7:** outside 12.83 / 13.34 (rc.7) and 13.03 (#907). Inside 21.28 / 21.28 against 21.24.
  #907 neither adds nor removes GPU time.
- **The impact window (not gated) is +19..20 % on the GPU** in this session; rc.7 had +10..20 %, 6ad030cf3 +12 %.
  It is the noisiest window: the same base jar runs 18.55-21.50 ms of pall pass across the sessions. Its growth is
  again the rays (12.9 → 17.6 ms).

## 4. Look flags

None: `verdict.json` `notes` is empty in both pairs.

## Open / next update

- Bench validity: lost Shaheds leave the loaded chunks and never land (3 of 6 runs here, 4 of 6 on 6ad030cf3). Both jars.
- GPU +10 % over 85f50b20d, from the pall rays and the doubled trail smoke quads. Inside the gate. If it should be
  attributed, run one pair `--against` a build of 92bfd8d73 with #901 reverted.

## Files (branch `diag/rc7-check`, folder `diag/rc7-check/rebench2/`)

- `rebench2.md`: this report.
- `bench/`: `verdict.json`, `pair.json`, and `meta.json` plus `results.json` for each run (no raw captures).
- `tools/table.py <out dir> <run>...`: per-run gate numbers and FX probe fields, as in the tables above.
