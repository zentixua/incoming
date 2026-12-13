# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy", "pillow"]
# ///
"""Gate metrics of the smoke and dust matter probe (README.md here): every number the gate table holds, from sandbox takes
(frames named `<take>_<age>s.png`, `capture.json`) and client logs. Luma is Rec. 709 of the 8-bit sRGB frame (0-255).
Regions and bands are fractions of the frame (x0,y0,x1,y1 / y0,y1). Each command prints one result line and, with
--json FILE, appends the same result as a JSON line (the gate table reads those). Exit 1 when a gated number fails.

  pair A.png B.png [--region R]
        Two frames of the same camera and effect second (a turn, seek or join take against its live take, or two live
        takes for the noise floor): share of pixels whose luma differs by more than 8 levels, mean |Δ| and p99 |Δ|.
  flicker TAKE_DIR [--band y0,y1] [--region R] [--since S] [--until S]
        Static camera: for every pair of frames exactly 1 s apart (ages from file names, ±0.05 s), the share of pixels
        whose luma changes by more than 8 levels; median over pairs for the whole frame and for the far band (default
        rows 0.30-0.50: the distant smoke above the horizon of a level camera; scenes state their own). Gate: far band
        < 0.5 % (07.12 baseline: whole 1.4 %, far band 3.9-4.8 %).
  converge TURN_DIR STATIC_DIR --stop S [--region R]
        180° turn take against a take whose camera stood at the final yaw throughout, same effect seconds: the pair
        numbers at S+0.1, S+0.25, S+0.5, S+1 s, and the noise floor from two frames of the static take 0.05 s apart is not
        used (smoke moves): the gate is the share at S+0.25 s ≤ max(0.5 %, 2 × the share at S+1 s).
  same LIVE_DIR OTHER_DIR --at S [--region R]
        Seek / late join: the other take (`rejoin seek|join`) against the live take at the effect second S (rejoin second +
        0.5 s); gate: share > 8 levels ≤ max(0.5 %, 2 × the live-vs-live floor given by --floor).
  gradcap FRAME SKY --ref REF.json [--zoom K] [--main MAIN_FRAME] [--frame-height H]
        Far gate: the Grad cap at 20 s from 500 m. Opacity profile o = |frame − sky| / |sat − sky| (sat: the cap's most
        opaque luma, 95th percentile of |Δ|) through the frame centre, where the camera aims at the cap centre; FWHM in px
        against the exact closed form's opacity FWHM (REF, px of a 70° vertical view at H rows × zoom), the vertical one as
        the full FWHM through the centre column (twice the upper half-width as a diagnostic). With MAIN (the 3.15.2 frame of
        the same instant, the picture reference): widths and density (integrated |Δ| over the upper half of the cap box)
        against it, exact ratios reported beside. Gate: within ±10 % of MAIN; without MAIN, of exact.
  handoff TAKE_DIR --box R [--window A,B] [--since S] [--until S]
        Column optical depth through the young-to-puff handover: per frame the box's integrated contrast against the
        first frame's sky rows (top 5 % of the box) as a column-depth proxy. Two numbers: the largest frame-to-frame step
        relative to the local trend (median of the five neighbouring steps), and the level jump across the handover
        window A..B s (default: the middle third of the take): straight lines fitted to the frames before A and after B,
        compared at the window's middle, relative to the line before. A crossfade spreads a level change over many small
        steps, so the step alone passes a doubled cloud; the jump does not. Gate: both within ±5 %.
  wall SMOKE.png CLEAN.png --region R
        Indoor visibility: the room's far wall seen through the room, smoke take against the same camera without the
        strike: relative luma change |C − C0| / C0 bounds the visibility drop; τ = −ln(1 − drop). Gate: τ < 0.02.
  boxmodel [--volume 280] [--area 4] [--wind 6.6] [--height 3.5] [--alpha 0.15] [--coef 0.025]
        Box-model reference of the open-door room: single-opening wind-driven exchange Q = max(coef · A · U, 0.05 · A)
        (Warren & Parkins 1985, coef 0.025; the floor as the probe's design states it), U the wind at the room's height
        from the 10 m wind by the neutral (class D) power profile u ∝ z^0.15 (util/Wind, util/Stability); indoor
        C(t)/C_out = 1 − exp(−t Q / V) under a steady outdoor level; prints Q and t½ = ln 2 · V / Q. The sandbox house:
        V 280 m³, door 4 m², room mid-height 3.5 m, standard air 6.6 m/s at 10 m.
  fill ROOM_DIR OUT_DIR --room R --out R [--clean-room PNG --clean-out PNG] --half T
        Open-door fill: indoor contrast relative to the outdoor contrast at the doorway over the take's frames, the first
        second where it reaches 0.5, against the box-model t½ (T). Gate: within ±25 % of T (the box model's exchange
        coefficient is itself a ±25 % engineering number).
  decay TAKE_DIR CLEAN.png --region R [--floor 0.1] [--after 5]
        Crater dust life: |Δ| against the clean frame (the take's last frame, minutes later) in the region per frame; the
        peak from `after` seconds on (the fireball and flash before it are not dust); the seconds where it falls below
        half and below `floor` of that peak for good. The claim to check: "crater dust gone in 15-30 s".
  switch TAKE_DIR --box R [--log LOG --from HH:MM:SS --until HH:MM:SS] [--window A,B] [--after 8]
        Distance switch (grid near, froxels far, the same puffs): a take where the wind carries one cloud across the
        grid's reach. The column level per frame as `handoff` measures it; the crossing window is where the probe's own
        `nearShare` (log lines in the take's time span, effect age `t=`) falls from 0.9 to 0.1 of its peak, or --window.
        Frames from `after` s (the fireball's own growth before it is not a switch). Gate: worst off-trend step and the
        level jump across the window each within ±5 %. Without a crossing (3.15.2,
        no probe lines) only the step is reported.
  proportions TAKE_DIR --dist D --cam-height E --look L --tnt W [--zoom K] [--ref footage.json]
        The cloud's silhouette against its footage numbers (reference/footage.json, each number with its source): pixels
        whose contrast against their row's median is at least 0.05 (the visible-edge contrast of the life law), the run
        of such pixels through the strike's column traced up from the ground; rows and widths to metres from the camera
        (eye E m over the ground at D m from the strike, looking at L m over it; 70° vertical view × zoom). Per frame:
        top height (the 0.05 edge), and widths as the full width at half the row's peak contrast (a faint wide haze would
        stretch an edge width): widest row above 0.2 of the top, stem ratio (width at 0.1 of the top over the widest),
        skirt radius (half the width 2 m over the ground). Gates where footage numbers exist: stem ratio and skirt radius at their ages; the rest shown.
  life TAKE_DIR --tnt W [--ref footage.json] [--min-px 20]
        Visible life: the last frame that still holds the cloud (at least min-px pixels at contrast ≥ 0.05 against their
        row's median in the frame's middle 40 % of columns, above the horizon) and the first frame without it, against the footage's
        a·W^⅓ range. Take it with the wind along the view (the cloud stays in frame while it drifts).
  sweep PATH=VALUE ... [--by dist|zoom] [--limit 0.02]
        One method across distance or zoom: one frame per take, the same strike at the same age from distances (or
        binocular zooms) given as VALUE. Per frame the cloud's integrated contrast against its rows' medians, scaled by
        distance² (or divided by zoom²) so a cloud drawn by one method gives a smooth curve in log value against log
        VALUE; the worst residual of a point against the line through its two neighbours. Gate: ≤ limit (2 %).
  structure FRAME [--main MAIN_FRAME]
        Old smoke's structure: inside the cloud's silhouette (sky rows, its largest connected part, eroded 3 px), the high-pass energy (mean |L − 5 px
        box blur|), and the silhouette's roughness perimeter² / (4π·area) (1 for a circle, about 1.1 for an ellipse) and
        aspect (width / height); when the cloud fills the view (old smoke from 90 m), the high-pass energy over the frame's
        sky part, no silhouette. Gate with MAIN: high-pass energy and roughness at least main's.
  sync LIVE.png OTHER.png
        Absolute sync (seek, late join, fast-forward against live): mean |Δ| over the frame ≤ 4 levels, and the column
        optical depth (Σ −ln(1 − contrast) over each column's sky rows) RMS relative difference ≤ 5 % over the columns that
        hold the cloud (column depth ≥ 10 % of the largest).
  wallpile WALL_DIR FREE_DIR --region R --clean-wall PNG --clean-free PNG
        Piling at an upwind wall: |Δ| in the air just upwind of the wall (region) against the same region and camera with
        no house, per common second from 2 s; the largest ratio. Gate: ≤ 1.5.
  pit TAKE_DIR CLEAN.png --pit R --rim R --dug S
        Pit dug at S under ground dust, camera looking into it: per frame the pit's |Δ| over the rim's (ground beside it,
        the same outdoor dust above). Gates: right after S the excess (pit − rim) / rim ≤ 0.1 (nothing appears at once);
        it rises later (filling). The largest excess is shown (never above outdoor needs the layer's thickness).
  ratio A_DIR B_DIR --region R --clean-a PNG --clean-b PNG
        The same dust in two sceneries (a street against open ground): mean over common seconds of |Δ|a / |Δ|b in the
        region. Gate: within ±10 %.
  edge A.png B.png
        Young cap edge: the 10-90 % width of the contrast profile across the cap's widest row (both sides averaged), A
        over B. Gate: ≤ 1.5 (P1 against P2's ledger for the same strike).
  cost LOG [--from HH:MM:SS] [--until HH:MM:SS]
        The core's `[smoke-probe]` stats line (once a second): mean / p95 / max of every field, and the gate limits for the
        GPU numbers. On llvmpipe GPU times are not frame costs: the line says so when the log shows the CPU renderer.
"""

from __future__ import annotations

import argparse
import json
import math
import re
import sys
from pathlib import Path

import numpy as np
from PIL import Image

AGE = re.compile(r"_([-+]?\d+(?:\.\d+)?)s\.png$")
LEVELS = 8
GATE = {
    "flicker_far": 0.005,
    "turn_floor": 0.005,
    "same_floor": 0.005,
    "gradcap": 0.10,
    "handoff": 0.05,
    "wall_tau": 0.02,
    "fill": 0.25,
}
COST_LIMITS = {"one_strike_ms": 2.0, "raid_inside_ms": 10.0, "mt_20km_ms": 6.0, "idle_ms": 0.3, "haze_ms": 2.0,
               "cpu_ms": 1.0, "vram_mb": 200}


def luma(path: Path) -> np.ndarray:
    a = np.asarray(Image.open(path).convert("RGB"), dtype=np.float32)
    return a[..., 0] * 0.2126 + a[..., 1] * 0.7152 + a[..., 2] * 0.0722


def fractions(text: str | None, n: int):
    if text is None:
        return None
    v = tuple(float(x) for x in text.split(","))
    if len(v) != n:
        raise SystemExit(f"need {n} comma-separated fractions: {text}")
    return v


def crop(a: np.ndarray, region) -> np.ndarray:
    if region is None:
        return a
    h, w = a.shape[:2]
    x0, y0, x1, y1 = region
    return a[int(y0 * h):max(int(y1 * h), int(y0 * h) + 1), int(x0 * w):max(int(x1 * w), int(x0 * w) + 1)]


def band(a: np.ndarray, rows) -> np.ndarray:
    h = a.shape[0]
    return a[int(rows[0] * h):max(int(rows[1] * h), int(rows[0] * h) + 1)]


def frames(take: Path) -> list[tuple[float, Path]]:
    out = []
    for p in take.glob("*.png"):
        m = AGE.search(p.name)
        if m:
            out.append((float(m.group(1)), p))
    if not out:
        raise SystemExit(f"no <take>_<age>s.png frames in {take}")
    return sorted(out)


def at(take: Path, second: float, tol: float = 0.06) -> Path:
    best = min(frames(take), key=lambda f: abs(f[0] - second))
    if abs(best[0] - second) > tol:
        raise SystemExit(f"{take}: no frame within {tol} s of {second} s (nearest {best[0]} s)")
    return best[1]


def diff_numbers(a: np.ndarray, b: np.ndarray) -> dict:
    d = np.abs(a - b)
    return {"share_gt8": float((d > LEVELS).mean()), "mean_abs": float(d.mean()), "p99_abs": float(np.percentile(d, 99))}


class Out:
    def __init__(self, path: str | None):
        self.path = path
        self.failed = False

    def emit(self, kind: str, result: dict, passed: bool | None = None, text: str = "") -> None:
        result = {"metric": kind, **result}
        if passed is not None:
            result["pass"] = bool(passed)
            self.failed |= not passed
        print(f"{kind}: {text or json.dumps(result, default=float)}" + ("" if passed is None else (" PASS" if passed else " FAIL")))
        if self.path:
            with open(self.path, "a") as f:
                f.write(json.dumps(result, default=float) + "\n")


def cmd_pair(a, out: Out):
    r = diff_numbers(crop(luma(Path(a.a)), fractions(a.region, 4)), crop(luma(Path(a.b)), fractions(a.region, 4)))
    out.emit("pair", {"a": a.a, "b": a.b, **r}, None,
             f"share>8 {r['share_gt8'] * 100:.2f} %, mean |d| {r['mean_abs']:.2f}, p99 {r['p99_abs']:.1f}")


def cmd_flicker(a, out: Out):
    fr = [f for f in frames(Path(a.take)) if (a.since is None or f[0] >= a.since - 1e-6) and (a.until is None or f[0] <= a.until + 1e-6)]
    region, rows = fractions(a.region, 4), fractions(a.band, 2)
    whole, far = [], []
    for t, p in fr:
        q = [f for f in fr if abs(f[0] - (t + 1.0)) <= 0.05]
        if not q:
            continue
        x, y = crop(luma(p), region), crop(luma(q[0][1]), region)
        d = np.abs(x - y) > LEVELS
        whole.append(float(d.mean()))
        far.append(float(band(d, rows).mean()))
    if not whole:
        raise SystemExit("flicker needs frames 1 s apart")
    r = {"take": a.take, "pairs": len(whole), "band": rows, "whole": float(np.median(whole)), "far": float(np.median(far))}
    out.emit("flicker", r, r["far"] < GATE["flicker_far"],
             f"{len(whole)} pairs: whole {r['whole'] * 100:.2f} %, far band {r['far'] * 100:.2f} % (gate < 0.5 %)")


def cmd_converge(a, out: Out):
    region = fractions(a.region, 4)
    res = {}
    for dt in (0.1, 0.25, 0.5, 1.0):
        s = a.stop + dt
        res[str(dt)] = diff_numbers(crop(luma(at(Path(a.turn), s)), region), crop(luma(at(Path(a.static), s)), region))
    limit = max(GATE["turn_floor"], 2 * res["1.0"]["share_gt8"])
    ok = res["0.25"]["share_gt8"] <= limit
    out.emit("converge", {"turn": a.turn, "static": a.static, "stop": a.stop, "after": res, "limit": limit}, ok,
             ", ".join(f"+{k} s {v['share_gt8'] * 100:.2f} %" for k, v in res.items()) + f" (gate +0.25 s <= {limit * 100:.2f} %)")


def cmd_same(a, out: Out):
    region = fractions(a.region, 4)
    r = diff_numbers(crop(luma(at(Path(a.live), a.at)), region), crop(luma(at(Path(a.other), a.at)), region))
    limit = max(GATE["same_floor"], 2 * (a.floor or 0))
    out.emit("same", {"live": a.live, "other": a.other, "at": a.at, **r, "limit": limit}, r["share_gt8"] <= limit,
             f"at {a.at} s share>8 {r['share_gt8'] * 100:.2f} %, mean |d| {r['mean_abs']:.2f} (gate <= {limit * 100:.2f} %)")


def fwhm_px(v: np.ndarray) -> float:
    h = 0.5 * float(v.max())
    if h <= 0:
        return float("nan")
    idx = np.nonzero(v >= h)[0]
    i, j = int(idx[0]), int(idx[-1])
    left = i - (v[i] - h) / (v[i] - v[i - 1]) if i > 0 and v[i] != v[i - 1] else float(i)
    right = j + (v[j] - h) / (v[j] - v[j + 1]) if j + 1 < len(v) and v[j] != v[j + 1] else float(j)
    return float(right - left)


def cap_profiles(frame: np.ndarray, sky: np.ndarray):
    d = np.abs(frame - sky)
    d = np.where(d > 2.0, d, 0.0)  # below 2 levels: render noise, not cap
    if d.max() <= 0:
        return None
    # normalised by the cap's own peak (box-smoothed against single-pixel noise), not a percentile: a clipped top would
    # put "half maximum" at half the clip level and widen every width by a frame-dependent amount
    sm = gaussian_box(d)
    cy, cx = np.unravel_index(np.argmax(sm), d.shape)
    o = np.clip(d / max(float(sm[cy, cx]), 1e-6), 0, 1)
    return o, d, int(cy), int(cx)


def gaussian_box(o: np.ndarray, r: int = 3) -> np.ndarray:
    # box blur to find the cap's centre robustly (no scipy needed)
    k = np.ones(2 * r + 1) / (2 * r + 1)
    t = np.apply_along_axis(lambda v: np.convolve(v, k, mode="same"), 0, o)
    return np.apply_along_axis(lambda v: np.convolve(v, k, mode="same"), 1, t)


def cmd_gradcap(a, out: Out):
    ref = json.loads(Path(a.ref).read_text())
    rows = a.frame_height
    px_per_rad = rows / 2 / math.tan(math.radians(35)) * a.zoom
    exact = {"horizontal": ref["horizontal"]["fwhm_opacity_rad"] * px_per_rad, "vertical": ref["vertical"]["fwhm_opacity_rad"] * px_per_rad}
    sky = luma(Path(a.sky))

    def measure(path):
        f = luma(Path(path))
        if f.shape[0] != rows:
            raise SystemExit(f"{path}: {f.shape[0]} rows, --frame-height {rows}")
        p = cap_profiles(f, sky)
        if p is None:
            raise SystemExit(f"{path}: no cap against the sky frame")
        o, d, _, _ = p
        # the camera looks at the reference's cap centre (scenes.json: look height = centre height), so the profiles
        # go through the frame centre. Vertical: the full FWHM through the centre column, like the reference's full
        # FWHM (the core's diagnosis on #959: twice the upper half-width read 0.854 of the full width on the exact
        # reference); twice the upper half-width stays as a diagnostic
        cy, cx = o.shape[0] // 2, o.shape[1] // 2
        wh = fwhm_px(o[cy, :])
        col = o[:, cx]
        lo = max(cy - 3, 0)
        pk = lo + int(np.argmax(col[lo:cy + 4]))
        peak = float(col[pk])
        cut = []

        def edge(step):
            i = pk
            while 0 < i < len(col) - 1 and col[i] >= 0.5 * peak:
                i += step
            if col[i] >= 0.5 * peak:
                cut.append(step)  # still above half at the frame edge: the width is a lower bound
            j = i - step
            frac = (col[j] - 0.5 * peak) / max(col[j] - col[i], 1e-9) if j != i else 0.0
            return abs(j - cy) + frac

        up, down = edge(-1), edge(1)
        wv, wv_upper2 = up + down, 2 * up
        hb, wb = int(1.5 * max(exact["vertical"], 4)), int(1.5 * max(exact["horizontal"], 4))
        box = d[max(cy - hb, 0):cy, max(cx - wb, 0):cx + wb]
        return {"fwhm_h_px": wh, "fwhm_v_px": wv, "fwhm_v_upper2_px": wv_upper2, "integral_upper": float(box.sum()), "centre": [cx, cy], "peak_opacity_rel": peak,
                "v_cut_by_frame": bool(cut)}

    m = measure(a.frame)
    r = {"frame": a.frame, "exact_fwhm_h_px": exact["horizontal"], "exact_fwhm_v_px": exact["vertical"], **m,
         "width_ratio_h": m["fwhm_h_px"] / exact["horizontal"], "width_ratio_v": m["fwhm_v_px"] / exact["vertical"]}
    # without a 3.15.2 frame (the baseline itself): judged against the exact closed form
    ok = abs(r["width_ratio_h"] - 1) <= GATE["gradcap"] and abs(r["width_ratio_v"] - 1) <= GATE["gradcap"]
    text = f"width h x{r['width_ratio_h']:.3f} v x{r['width_ratio_v']:.3f} of exact ({exact['horizontal']:.1f} / {exact['vertical']:.1f} px)"
    if a.main:
        # the picture reference is the 3.15.2 young cloud's frame of the same instant (lead, #958); exact is reported
        mm = measure(a.main)
        r["main"] = mm
        r["density_ratio"] = m["integral_upper"] / max(mm["integral_upper"], 1e-9)
        r["vs_main_h"] = m["fwhm_h_px"] / max(mm["fwhm_h_px"], 1e-9)
        r["vs_main_v"] = m["fwhm_v_px"] / max(mm["fwhm_v_px"], 1e-9)
        r["main_width_ratio_h"] = mm["fwhm_h_px"] / exact["horizontal"]
        r["main_width_ratio_v"] = mm["fwhm_v_px"] / exact["vertical"]
        ok = all(abs(r[k] - 1) <= GATE["gradcap"] for k in ("vs_main_h", "vs_main_v", "density_ratio"))
        text = (f"width h x{r['vs_main_h']:.3f} v x{r['vs_main_v']:.3f}, density x{r['density_ratio']:.3f} of 3.15.2; "
                + text + f" (3.15.2: h x{r['main_width_ratio_h']:.3f} v x{r['main_width_ratio_v']:.3f} of exact)")
    out.emit("gradcap", r, ok, text + " (gate +-10 %)")


def column_series(fr, box) -> list[tuple[float, float]]:
    first = crop(luma(fr[0][1]), box)
    sky = float(np.median(first[: max(1, first.shape[0] // 20)]))
    return [(t, float(np.abs(crop(luma(p), box) - sky).sum())) for t, p in fr]


def level_steps(series, window):
    """Worst off-trend step and the level jump across a window (cmd_handoff's doc)."""
    # an llvmpipe stall repeats a frame exactly (two file ages, one picture): drop the repeat, else the next step
    # carries two intervals of change and reads as a step
    series = [x for i, x in enumerate(series) if i == 0 or x[1] != series[i - 1][1]]
    v = np.array([s for _, s in series])
    steps = np.diff(v)
    worst, worst_t = 0.0, None
    for i, s in enumerate(steps):
        nb = steps[max(0, i - 2):i + 3]
        trend = float(np.median(np.delete(nb, min(i, 2)))) if len(nb) > 1 else 0.0
        rel = abs(s - trend) / max(v[i], 1e-9)
        if rel > worst:
            worst, worst_t = rel, series[i + 1][0]
    ts = np.array([t for t, _ in series])
    jump = None
    if window is not None:
        wa, wb = window
        pre, post = ts < wa, ts > wb
        if pre.sum() >= 2 and post.sum() >= 2:
            mid = (wa + wb) / 2
            lo = np.polyval(np.polyfit(ts[pre], v[pre], 1), mid)
            hi = np.polyval(np.polyfit(ts[post], v[post], 1), mid)
            jump = float((hi - lo) / max(abs(lo), 1e-9))
    return worst, worst_t, jump


def cmd_handoff(a, out: Out):
    fr = [f for f in frames(Path(a.take)) if (a.since is None or f[0] >= a.since - 1e-6) and (a.until is None or f[0] <= a.until + 1e-6)]
    series = column_series(fr, fractions(a.box, 4))
    ts = [t for t, _ in series]
    if a.window:
        wa, wb = fractions(a.window, 2)
    else:
        wa, wb = ts[0] + (ts[-1] - ts[0]) / 3, ts[0] + 2 * (ts[-1] - ts[0]) / 3
    worst, worst_t, jump = level_steps(series, (wa, wb))
    ok = worst <= GATE["handoff"] and (jump is None or abs(jump) <= GATE["handoff"])
    out.emit("handoff", {"take": a.take, "frames": len(series), "worst_step": worst, "at": worst_t, "jump": jump,
                         "window": [float(wa), float(wb)], "series": [[t, s] for t, s in series]}, ok,
             f"{len(series)} frames, worst off-trend step {worst * 100:.1f} % at {worst_t} s, level jump across "
             f"{wa:.1f}-{wb:.1f} s {'-' if jump is None else f'{jump * 100:+.1f} %'} (gate +-5 % each)")


def probe_rows(log: str, since: str | None, until: str | None) -> list[dict]:
    rows = []
    for line in Path(log).read_text(errors="replace").splitlines():
        m = STATS.search(line)
        if not m:
            continue
        tm = TIME.search(line)
        if tm and ((since and tm.group(1) < since) or (until and tm.group(1) > until)):
            continue
        row = {}
        for kv in m.group(1).replace("(", " ").replace(")", " ").split():
            k, _, v = kv.partition("=")
            try:
                row[k] = float(v)
            except ValueError:
                pass
        rows.append(row)
    return rows


def crossing(rows: list[dict]):
    """Effect ages where the probe's nearShare falls from 0.9 to 0.1 of its peak: the cloud leaving the grid."""
    pts = [(r["t"], r["nearShare"]) for r in rows if "t" in r and r.get("nearShare", -1) >= 0]
    if not pts:
        return None
    peak = max(v for _, v in pts)
    if peak <= 0:
        return None
    a = next((i for i, (_, v) in enumerate(pts) if v >= 0.9 * peak), None)
    if a is None:
        return None
    b = next((i for i in range(a, len(pts)) if pts[i][1] < 0.9 * peak), None)
    if b is None:
        return None
    c = next((i for i in range(b, len(pts)) if pts[i][1] < 0.1 * peak), None)
    if c is None:
        return None
    return pts[b - 1][0], pts[c][0]


def cmd_switch(a, out: Out):
    fr = [f for f in frames(Path(a.take)) if a.after is None or f[0] >= a.after - 1e-6]
    series = column_series(fr, fractions(a.box, 4))
    window = fractions(a.window, 2) if a.window else None
    if window is None and a.log:
        window = crossing(probe_rows(a.log, a.since, a.until))
    worst, worst_t, jump = level_steps(series, window)
    ok = worst <= GATE["handoff"] and (window is None or (jump is not None and abs(jump) <= GATE["handoff"]))
    out.emit("switch", {"take": a.take, "frames": len(series), "worst_step": worst, "at": worst_t, "jump": jump,
                        "window": None if window is None else [float(window[0]), float(window[1])],
                        "series": [[t, s] for t, s in series]}, ok,
             f"{len(series)} frames, worst off-trend step {worst * 100:.1f} % at {worst_t} s; grid to froxels "
             + ("not crossed (no probe nearShare fall)" if window is None else
                f"{window[0]:.1f}-{window[1]:.1f} s, level jump {'-' if jump is None else f'{jump * 100:+.1f} %'}") + " (gate +-5 % each)")


SKIRT_ROW_M = 2.0  # the skirt is measured 2 m over the ground: within its 4·W^1/3 top for every weapon, rows off the horizon
VISIBLE = 0.05  # contrast of the visible edge (CloudModel life law: end at contrast 0.05)


def contrast(path: Path) -> np.ndarray:
    """Contrast of every pixel against its row's median luma (the row's sky or ground)."""
    f = luma(path)
    med = np.median(f, axis=1, keepdims=True)
    return np.abs(f - med) / np.maximum(med, 1.0)


def horizon(path: Path) -> int:
    """First row from the top whose median pixel is greener than blue: where the ground begins (flat sandbox ground)."""
    a = np.asarray(Image.open(path).convert("RGB"), dtype=np.float32)
    g = np.median(a[..., 1] - a[..., 2], axis=1)
    rows = np.flatnonzero(g > 0)
    return int(rows[0]) if rows.size else a.shape[0]


def silhouette(path: Path) -> np.ndarray:
    """Visible-matter mask: contrast against the row's median luma at least VISIBLE, closed over 3 px gaps."""
    m = contrast(path) >= VISIBLE
    k = np.ones(7)
    closed = np.apply_along_axis(lambda r: np.convolve(r, k, mode="same") > 0, 1, m.astype(float))
    return closed


def runs(row: np.ndarray, near: float):
    """The run of True through the column nearest `near` (or None): (left, right)."""
    idx = np.flatnonzero(row)
    if idx.size == 0:
        return None
    c = int(idx[np.argmin(np.abs(idx - near))])
    if abs(c - near) > row.size * 0.05 and not row[int(near)]:
        return None
    lft, rgt = c, c
    while lft > 0 and row[lft - 1]:
        lft -= 1
    while rgt < row.size - 1 and row[rgt + 1]:
        rgt += 1
    return lft, rgt


def trace(mask: np.ndarray, start_row: int):
    """Runs from the ground row upward, each through the previous run's centre: {row: (left, right)}."""
    h, w = mask.shape
    centre, out, gap = w / 2, {}, 0
    for r in range(min(start_row, h - 1), -1, -1):
        rr = runs(mask[r], centre)
        if rr is None:
            gap += 1
            if out and gap > 4:  # a thin see-through row (skirt top, stem) is not the cloud's end
                break
            continue
        gap = 0
        out[r] = rr
        centre = (rr[0] + rr[1]) / 2
    return out


class Camera:
    def __init__(self, rows: int, dist: float, eye: float, look: float, zoom: float, horizon_row: int | None = None):
        self.rows, self.dist, self.eye = rows, dist, eye
        self.f = rows / 2 / math.tan(math.radians(35)) * zoom
        # pitch from the frame's own horizon when it shows one (camera shake and lean move the view by a few rows);
        # otherwise from where the camera was told to look
        self.pitch = math.atan2(look - eye, dist) if horizon_row is None or horizon_row >= rows else math.atan2(horizon_row - rows / 2, self.f)

    def height(self, row: float) -> float:
        dy = self.rows / 2 - row
        return self.eye + self.dist * math.tan(self.pitch + math.atan2(dy, self.f))

    def row(self, height: float) -> float:
        return self.rows / 2 - self.f * math.tan(math.atan2(height - self.eye, self.dist) - self.pitch)

    def metres(self, px: float) -> float:
        return px * self.dist / self.f


def load_ref(path: str | None) -> dict:
    return json.loads(Path(path or Path(__file__).with_name("reference") / "footage.json").read_text())


def cmd_proportions(a, out: Out):
    ref = load_ref(a.ref)
    w3 = a.tnt ** (1 / 3)
    per = []
    fr = frames(Path(a.take))
    # the take's horizon: the median over its frames (the camera stands still; early frames can lack the far ground
    # while llvmpipe still builds its chunks, which moves a frame's own green edge down)
    hz = int(np.median([horizon(p) for _, p in fr])) if fr else 0
    for t, p in fr:
        c = contrast(p)
        m = silhouette(p)
        m[hz:] = False  # ground texture is not smoke: the silhouette is the sky's part (flat ground)
        cam = Camera(m.shape[0], a.dist, a.cam_height, a.look, a.zoom, hz)
        rr = trace(m, min(int(round(cam.row(0.5))), hz - 1))
        if not rr:
            per.append({"t": t, "seen": False})
            continue
        top_row = min(rr)
        top = cam.height(top_row)

        def fwhm(r):
            # the body's width in a row: full width at half the row's peak contrast within the traced run, so a faint
            # wide haze (wave layer, aerial perspective) does not stretch it the way the 0.05 edge does
            if r not in rr:
                return None
            lft, rgt = rr[r]
            row = c[r, lft:rgt + 1]
            idx = np.flatnonzero(row >= row.max() / 2)
            return cam.metres(idx[-1] - idx[0] + 1)

        widths = {r: fwhm(r) for r in rr}
        # the widest row of the cloud above its low dust (from 0.2 of the top), as footage measures the cap
        upper = [w for r, w in widths.items() if cam.height(r) >= 0.2 * top]
        widest = max(upper) if upper else max(widths.values())
        stem = widths.get(int(round(cam.row(0.1 * top))))
        r1 = int(round(cam.row(SKIRT_ROW_M)))
        skirt = widths.get(r1)
        low = rr.get(r1)
        per.append({"t": t, "seen": True, "top_m": top, "widest_m": widest,
                    "stem_ratio": None if stem is None else stem / widest,
                    "low_edge_width_m": None if low is None else cam.metres(low[1] - low[0] + 1),
                    "skirt_radius_m": None if skirt is None else skirt / 2,
                    "skirt_radius_w3": None if skirt is None else skirt / 2 / w3,
                    "top_clipped": top_row == 0})
    checks = []
    for g in ref.get("gates", []):
        row = min((r for r in per if r.get("seen")), key=lambda r: abs(r["t"] - g["t"]), default=None)
        if row is None or abs(row["t"] - g["t"]) > 0.6:
            checks.append({**g, "value": None, "pass": None})
            continue
        v = row.get(g["field"])
        ok = None if v is None else g["lo"] <= v <= g["hi"]
        checks.append({**g, "value": v, "pass": ok})
    judged = [c["pass"] for c in checks if c["pass"] is not None]
    ok = all(judged) if judged else None
    def show(c):
        v = "-" if c["value"] is None else f"{c['value']:.2f}"
        return f"{c['field']} at {c['t']:g} s {v} [{c['lo']:g}-{c['hi']:g}]"

    out.emit("proportions", {"take": a.take, "tnt_kg": a.tnt, "frames": per, "checks": checks}, ok,
             "; ".join(show(c) for c in checks) or "no footage gates")


def cmd_life(a, out: Out):
    ref = load_ref(a.ref)["life"]
    w3 = a.tnt ** (1 / 3)
    last_seen, first_gone, series = None, None, []
    for t, p in frames(Path(a.take)):
        m = silhouette(p)
        w, hz = m.shape[1], horizon(p)
        # sky rows of the middle band (the cloud recedes along the view; ground texture is not smoke)
        px = int(m[:max(hz - 1, 0), int(0.3 * w):int(0.7 * w)].sum())
        series.append([t, px])
        if px >= a.min_px:
            last_seen, first_gone = t, None
        elif first_gone is None and last_seen is not None:
            first_gone = t
    lo, hi = ref["lo"] * w3, ref["hi"] * w3
    # pass: still seen at lo (or later) and gone by hi; a take that ends before hi with the cloud still seen is a lower bound
    ended_seen = first_gone is None and bool(series) and last_seen == series[-1][0]
    if last_seen is None or (ended_seen and last_seen < lo):
        ok = None  # never seen, or the take ended before the footage's earliest end with the cloud still there
    else:
        # seen at the footage's earliest end and gone by its latest; still seen past the latest fails
        if ended_seen:
            ok = False if last_seen > hi + 1e-6 else None  # still there at the take's end: past the latest end fails
        else:
            ok = last_seen >= lo - 1e-6 and first_gone <= hi + 1e-6
    out.emit("life", {"take": a.take, "tnt_kg": a.tnt, "last_seen_s": last_seen, "first_gone_s": first_gone,
                      "footage_s": [lo, hi], "source": ref["source"], "series": series}, ok,
             f"seen to {last_seen} s, gone at {first_gone} s; footage {lo:.0f}-{hi:.0f} s ({ref['lo']:g}-{ref['hi']:g}·W^1/3, W {a.tnt:g} kg)")


def cmd_wall(a, out: Out):
    region = fractions(a.region, 4)
    c, c0 = crop(luma(Path(a.smoke)), region), crop(luma(Path(a.clean)), region)
    drop = float(abs(c.mean() - c0.mean()) / max(c0.mean(), 1e-6))
    tau = -math.log(max(1 - drop, 1e-9))
    out.emit("wall", {"smoke": a.smoke, "clean": a.clean, "drop": drop, "tau": tau}, tau < GATE["wall_tau"],
             f"visibility change {drop * 100:.2f} %, tau {tau:.4f} (gate < 0.02)")


def box_model(volume: float, area: float, wind10: float, height: float, alpha: float, coef: float) -> tuple[float, float, float]:
    u = wind10 * (max(height, 1.0) / 10.0) ** alpha
    q = max(coef * area * u, 0.05 * area)
    return u, q, math.log(2) * volume / q


def cmd_boxmodel(a, out: Out):
    u, q, half = box_model(a.volume, a.area, a.wind, a.height, a.alpha, a.coef)
    out.emit("boxmodel", {"volume_m3": a.volume, "area_m2": a.area, "wind10_ms": a.wind, "u_room_ms": u, "coef": a.coef, "q_m3s": q,
                          "t_half_s": half}, None, f"U {u:.2f} m/s, Q {q:.3f} m3/s, t_half {half:.0f} s ({half / 60:.1f} min)")


def cmd_fill(a, out: Out):
    room, outside = fractions(a.room, 4), fractions(a.out, 4)
    cr = crop(luma(Path(a.clean_room)), room) if a.clean_room else None
    co = crop(luma(Path(a.clean_out)), outside) if a.clean_out else None
    fo = dict(frames(Path(a.out_take)))
    pairs = []
    for t, p in frames(Path(a.room_take)):
        q = min(fo, key=lambda s: abs(s - t))
        if abs(q - t) > 0.06:
            continue
        r = crop(luma(p), room)
        o = crop(luma(fo[q]), outside)
        dr = float(np.abs(r - cr).mean()) if cr is not None else 0.0
        do = float(np.abs(o - co).mean()) if co is not None else 1.0
        pairs.append((t, dr, do))
    # the ratio means something only while the outdoor smoke is there: before it reaches the door (flash, noise over
    # a near-zero outdoor level) and after the wind has carried it off, a small denominator fakes "half filled"
    floor = 0.1 * max((do for _, _, do in pairs), default=0.0)
    series, reached = [], None
    for t, dr, do in pairs:
        ratio = dr / max(do, 1e-6)
        series.append([t, ratio, do >= floor])
        if reached is None and do >= floor and ratio >= 0.5:
            reached = t
    ok = reached is not None and abs(reached - a.half) <= GATE["fill"] * a.half
    out.emit("fill", {"half_s": reached, "box_model_half_s": a.half, "series": series}, ok,
             f"half the outdoor level at {reached} s, box model {a.half:.0f} s (gate +-25 %)")


def cmd_decay(a, out: Out):
    region = fractions(a.region, 4)
    clean = crop(luma(Path(a.clean)), region)
    series = [(t, float(np.abs(crop(luma(p), region) - clean).mean())) for t, p in frames(Path(a.take))]
    peak = max(s for t, s in series if t >= a.after)

    def below(f):
        for i, (t, _) in enumerate(series):
            if t >= a.after and all(x < f * peak for _, x in series[i:]):
                return t
        return None

    half, gone = below(0.5), below(a.floor)
    out.emit("decay", {"take": a.take, "peak": peak, "after": a.after, "half_s": half, "gone_s": gone, "floor": a.floor, "series": series},
             None, f"peak |d| {peak:.1f} from {a.after:g} s; below half from {half} s, below {a.floor * 100:.0f} % from {gone} s on")


STATS = re.compile(r"\[smoke-probe\] (.*)$")
NEAR_M = 90.0
TIME = re.compile(r"^\[(?:\d\d[A-Za-z]{3}\d{4} )?(\d\d:\d\d:\d\d)")


def cmd_cost(a, out: Out):
    text = Path(a.log).read_text(errors="replace")
    cpu_renderer = "renderer: CPU" in text or "llvmpipe" in text
    rows = probe_rows(a.log, a.since, a.until)
    if not rows:
        raise SystemExit("no [smoke-probe] stats lines")
    keys = sorted({k for r in rows for k in r})
    summary = {}
    for k in keys:
        # nearShare is -1 until the probe's reductions have run: not a measured share
        v = np.array([r[k] for r in rows if k in r and not (k in ("nearShare", "gridShare") and r[k] < 0)])
        if v.size == 0:
            continue
        summary[k] = {"mean": float(v.mean()), "p95": float(np.percentile(v, 95)), "max": float(v.max())}
    # share in grid while smoke is near the eye: rows whose nearest drawn puff (dMin) is within the near class, 90 m;
    # afterwards the wind has carried the smoke beyond the grid's reach and the share measures the wind, not the grid
    near = np.array([r["nearShare"] for r in rows if r.get("nearShare", -1) >= 0 and r.get("dMin", float("inf")) <= NEAR_M])
    if near.size:
        summary["nearShareNear"] = {"mean": float(near.mean()), "p95": float(np.percentile(near, 95)), "max": float(near.max()),
                                    "lines": int(near.size)}
    gpu = sum(summary.get(k, {}).get("p95", 0) for k in ("clipmapFillMs", "froxelMs", "marchMs", "hazeMs"))
    r = {"log": a.log, "lines": len(rows), "fields": summary, "gpu_p95_ms": gpu, "cpu_renderer": cpu_renderer}
    text = (f"{len(rows)} lines, GPU p95 sum {gpu:.2f} ms, nearShare mean {summary.get('nearShare', {}).get('mean', float('nan')):.3f}, "
            f"cpu {summary.get('cpuMs', {}).get('p95', float('nan')):.2f} ms p95, upload {summary.get('uploadKB', {}).get('p95', float('nan')):.0f} KB p95, "
            f"vram {summary.get('vramMB', {}).get('max', float('nan')):.0f} MB")
    if cpu_renderer:
        text += " (llvmpipe: not a frame cost)"
    out.emit("cost", r, None, text)


def box_blur(a: np.ndarray, r: int) -> np.ndarray:
    k = np.ones(2 * r + 1) / (2 * r + 1)
    t = np.apply_along_axis(lambda v: np.convolve(v, k, mode="same"), 0, a)
    return np.apply_along_axis(lambda v: np.convolve(v, k, mode="same"), 1, t)


def sky_mask(path: Path) -> np.ndarray:
    m = silhouette(path)
    m[max(horizon(path) - 1, 0):] = False
    return m


def cloud_level(path: Path) -> float:
    f = luma(path)
    med = np.median(f, axis=1, keepdims=True)
    m = sky_mask(path)
    return float((np.abs(f - med) * m).sum())


def cmd_sweep(a, out: Out):
    pts = []
    for item in a.items:
        path, _, val = item.rpartition("=")
        p = Path(path)
        if p.is_dir():
            fr = frames(p)
            if not fr:
                continue
            p = fr[0][1]
        v = float(val)
        lv = cloud_level(p)
        scaled = lv * v * v if a.by == "dist" else lv / (v * v)
        pts.append((v, scaled, str(p)))
    pts.sort()
    x = np.log([p[0] for p in pts])
    y = np.log([max(p[1], 1e-9) for p in pts])
    worst, at = 0.0, None
    for i in range(1, len(pts) - 1):
        yi = y[i - 1] + (y[i + 1] - y[i - 1]) * (x[i] - x[i - 1]) / (x[i + 1] - x[i - 1])
        r = abs(math.exp(y[i] - yi) - 1)
        if r > worst:
            worst, at = r, pts[i][0]
    ok = worst <= a.limit if len(pts) >= 3 else None
    out.emit("sweep", {"by": a.by, "points": [[p[0], p[1]] for p in pts], "worst": worst, "at": at, "limit": a.limit}, ok,
             f"{len(pts)} {a.by} points, worst residual {worst * 100:.1f} % at {at} (gate {a.limit * 100:.0f} %)")


def largest_component(m: np.ndarray) -> np.ndarray:
    """The largest 4-connected part of a mask (the cloud, without separate wisps or a distant plume)."""
    h, w = m.shape
    lab = np.zeros((h, w), np.int32)
    best, best_n, n = 0, 0, 0
    for y0, x0 in zip(*np.nonzero(m)):
        if lab[y0, x0]:
            continue
        n += 1
        stack, size = [(y0, x0)], 0
        lab[y0, x0] = n
        while stack:
            y, x = stack.pop()
            size += 1
            for yy, xx in ((y - 1, x), (y + 1, x), (y, x - 1), (y, x + 1)):
                if 0 <= yy < h and 0 <= xx < w and m[yy, xx] and not lab[yy, xx]:
                    lab[yy, xx] = n
                    stack.append((yy, xx))
        if size > best_n:
            best, best_n = n, size
    return lab == best if best else m


def structure_numbers(path: Path) -> dict:
    f = luma(path)
    rgb = np.asarray(Image.open(path).convert("RGB"), dtype=np.float32)
    hz = max(horizon(path) - 1, 1)
    grey = (rgb[:hz, :, 2] - rgb[:hz, :, 0]) < 20  # not sky-blue: cloud
    if grey.mean() > 0.5:
        # the eye is in or right at the cloud (old smoke from 90 m fills the view): no silhouette, the structure is the
        # high-pass energy over the whole sky part of the frame
        return {"area_px": int(grey.sum()), "filled": True, "high_pass": float(np.abs(f - box_blur(f, 5))[:hz].mean())}
    m = largest_component(sky_mask(path))
    area = int(m.sum())
    if area < 50:
        return {"area_px": area}
    inner = box_blur(m.astype(float), 3) > 0.999  # eroded 3 px: the edge is not structure
    hp = float(np.abs(f - box_blur(f, 5))[inner].mean()) if inner.any() else 0.0
    edge = m & ~(np.roll(m, 1, 0) & np.roll(m, -1, 0) & np.roll(m, 1, 1) & np.roll(m, -1, 1))
    per = int(edge.sum())
    ys, xs = np.nonzero(m)
    return {"area_px": area, "high_pass": hp, "roughness": per * per / (4 * math.pi * area),
            "aspect": float((xs.max() - xs.min() + 1) / (ys.max() - ys.min() + 1))}


def cmd_structure(a, out: Out):
    r = structure_numbers(Path(a.frame))
    ok = None
    if a.main:
        mn = structure_numbers(Path(a.main))
        r["main"] = mn
        if "high_pass" in r and "high_pass" in mn:
            r["high_pass_vs_main"] = r["high_pass"] / max(mn["high_pass"], 1e-9)
            if "roughness" in r and "roughness" in mn:
                r["roughness_vs_main"] = r["roughness"] / max(mn["roughness"], 1e-9)
            ok = r["high_pass_vs_main"] >= 1 and r.get("roughness_vs_main", 1) >= 1
    out.emit("structure", {"frame": a.frame, **r}, ok,
             f"high-pass {r.get('high_pass', float('nan')):.2f}, roughness {r.get('roughness', float('nan')):.2f}, aspect "
             f"{r.get('aspect', float('nan')):.2f}" + (" (view filled by the cloud)" if r.get("filled") else "")
             + (f"; × main high-pass {r['high_pass_vs_main']:.2f}, roughness {r.get('roughness_vs_main', float('nan')):.2f}" if "high_pass_vs_main" in r else ""))


def column_depth(path: Path) -> np.ndarray:
    c = np.clip(contrast(path), 0, 0.99)
    c[max(horizon(path) - 1, 0):] = 0
    return (-np.log1p(-c)).sum(axis=0)


def cmd_sync(a, out: Out):
    la, lb = luma(Path(a.live)), luma(Path(a.other))
    mean = float(np.abs(la - lb).mean())
    ca, cb = column_depth(Path(a.live)), column_depth(Path(a.other))
    keep = ca >= 0.1 * ca.max() if ca.max() > 0 else np.zeros_like(ca, bool)
    rms = float(np.sqrt(np.mean(((cb[keep] - ca[keep]) / ca[keep]) ** 2))) if keep.any() else None
    ok = mean <= 4 and (rms is None or rms <= 0.05)
    out.emit("sync", {"live": a.live, "other": a.other, "mean_abs": mean, "column_tau_rms": rms, "columns": int(keep.sum())}, ok,
             f"mean |d| {mean:.2f} levels (gate 4), column depth RMS {'-' if rms is None else f'{rms * 100:.1f} %'} over {int(keep.sum())} columns (gate 5 %)")


def region_series(take: Path, clean: Path, region) -> dict[float, float]:
    c = crop(luma(clean), region)
    return {round(t, 2): float(np.abs(crop(luma(p), region) - c).mean()) for t, p in frames(take)}


def cmd_wallpile(a, out: Out):
    reg = fractions(a.region, 4)
    w, f = region_series(Path(a.wall), Path(a.clean_wall), reg), region_series(Path(a.free), Path(a.clean_free), reg)
    ratios = [[t, w[t] / max(f[t], 1e-6)] for t in sorted(set(w) & set(f)) if t >= 2 and f[t] > 1.0]
    worst = max((r for _, r in ratios), default=None)
    ok = None if worst is None else worst <= 1.5
    out.emit("wallpile", {"ratios": ratios, "worst": worst}, ok,
             f"upwind wall / free stream: largest {'-' if worst is None else f'{worst:.2f}'} over {len(ratios)} seconds (gate 1.5)")


def cmd_pit(a, out: Out):
    clean = luma(Path(a.clean))
    pr, rr = fractions(a.pit, 4), fractions(a.rim, 4)
    series = []
    for t, p in frames(Path(a.take)):
        f = luma(p)
        dp = float(np.abs(crop(f, pr) - crop(clean, pr)).mean())
        dr = float(np.abs(crop(f, rr) - crop(clean, rr)).mean())
        series.append([t, dp, dr, (dp - dr) / max(dr, 1e-6)])
    after = [s for s in series if s[0] > a.dug + 1e-6]
    first = after[0][3] if after else None
    peak = max((s[3] for s in after), default=None)
    ok = None
    dusty = any(s[2] >= 0.5 for s in after)  # no dust over the rim either: nothing to fill the pit with
    if first is not None and dusty:
        ok = first <= 0.1 and peak > first + 0.05
    out.emit("pit", {"series": series, "first_excess": first, "peak_excess": peak, "dug": a.dug, "dusty": dusty}, ok,
             ("no dust over the ground beside the pit after the dig; " if after and not dusty else "") + f"excess right after {a.dug:g} s {'-' if first is None else f'{first:+.2f}'} (gate ≤ 0.1), largest later "
             f"{'-' if peak is None else f'{peak:+.2f}'} (must rise)")


def cmd_ratio(a, out: Out):
    reg = fractions(a.region, 4)
    sa, sb = region_series(Path(a.a), Path(a.clean_a), reg), region_series(Path(a.b), Path(a.clean_b), reg)
    rs = [sa[t] / sb[t] for t in sorted(set(sa) & set(sb)) if sb[t] > 1.0]
    mean = float(np.mean(rs)) if rs else None
    ok = None if mean is None else abs(mean - 1) <= 0.10
    out.emit("ratio", {"mean": mean, "seconds": len(rs)}, ok, f"street / open {'-' if mean is None else f'{mean:.3f}'} over {len(rs)} seconds (gate ±10 %)")


def edge_width(path: Path) -> float | None:
    c = contrast(path)
    m = sky_mask(path)
    c = np.where(m, c, 0)
    if not m.any():
        return None
    rows = c.sum(axis=1)
    r = int(np.argmax(rows))
    prof = c[r]
    peak = prof.max()
    if peak <= 0:
        return None
    centre = int(np.argmax(prof))
    widths = []
    for step in (-1, 1):
        i = centre
        while 0 < i < len(prof) - 1 and prof[i] >= 0.1 * peak:
            i += step
        j = centre
        while 0 < j < len(prof) - 1 and prof[j] >= 0.9 * peak:
            j += step
        widths.append(abs(i - j))
    return float(np.mean(widths))


def cmd_edge(a, out: Out):
    ea, eb = edge_width(Path(a.a)), edge_width(Path(a.b))
    ratio = None if not ea or not eb else ea / eb
    ok = None if ratio is None else ratio <= 1.5
    out.emit("edge", {"a_px": ea, "b_px": eb, "ratio": ratio}, ok, f"10-90 % edge {ea} px against {eb} px: × {'-' if ratio is None else f'{ratio:.2f}'} (gate 1.5)")



def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--json")
    sub = ap.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("pair"); p.add_argument("a"); p.add_argument("b"); p.add_argument("--region")
    p = sub.add_parser("flicker"); p.add_argument("take"); p.add_argument("--band", default="0.30,0.50"); p.add_argument("--region")
    p.add_argument("--since", type=float); p.add_argument("--until", type=float)
    p = sub.add_parser("converge"); p.add_argument("turn"); p.add_argument("static"); p.add_argument("--stop", type=float, required=True); p.add_argument("--region")
    p = sub.add_parser("same"); p.add_argument("live"); p.add_argument("other"); p.add_argument("--at", type=float, required=True)
    p.add_argument("--floor", type=float); p.add_argument("--region")
    p = sub.add_parser("gradcap"); p.add_argument("frame"); p.add_argument("sky"); p.add_argument("--ref", required=True)
    p.add_argument("--zoom", type=float, default=1); p.add_argument("--main"); p.add_argument("--frame-height", type=int, default=720)
    p = sub.add_parser("handoff"); p.add_argument("take"); p.add_argument("--box", required=True); p.add_argument("--window")
    p.add_argument("--since", type=float); p.add_argument("--until", type=float)
    p = sub.add_parser("wall"); p.add_argument("smoke"); p.add_argument("clean"); p.add_argument("--region", required=True)
    p = sub.add_parser("boxmodel"); p.add_argument("--volume", type=float, default=280); p.add_argument("--area", type=float, default=4)
    p.add_argument("--wind", type=float, default=6.6); p.add_argument("--coef", type=float, default=0.025)
    p.add_argument("--height", type=float, default=3.5); p.add_argument("--alpha", type=float, default=0.15)
    p = sub.add_parser("fill"); p.add_argument("room_take"); p.add_argument("out_take"); p.add_argument("--room", required=True)
    p.add_argument("--out", required=True); p.add_argument("--clean-room"); p.add_argument("--clean-out"); p.add_argument("--half", type=float, required=True)
    p = sub.add_parser("decay"); p.add_argument("take"); p.add_argument("clean"); p.add_argument("--region", required=True)
    p.add_argument("--floor", type=float, default=0.1); p.add_argument("--after", type=float, default=5)
    p = sub.add_parser("switch"); p.add_argument("take"); p.add_argument("--box", required=True); p.add_argument("--window")
    p.add_argument("--after", type=float, default=8.0)
    p.add_argument("--log"); p.add_argument("--from", dest="since"); p.add_argument("--until")
    p = sub.add_parser("proportions"); p.add_argument("take"); p.add_argument("--dist", type=float, required=True)
    p.add_argument("--cam-height", type=float, default=1.6); p.add_argument("--look", type=float, required=True)
    p.add_argument("--tnt", type=float, required=True); p.add_argument("--zoom", type=float, default=1); p.add_argument("--ref")
    p = sub.add_parser("life"); p.add_argument("take"); p.add_argument("--tnt", type=float, required=True); p.add_argument("--ref")
    p.add_argument("--min-px", type=int, default=20)
    p = sub.add_parser("sweep"); p.add_argument("items", nargs="+"); p.add_argument("--by", choices=["dist", "zoom"], default="dist")
    p.add_argument("--limit", type=float, default=0.02)
    p = sub.add_parser("structure"); p.add_argument("frame"); p.add_argument("--main")
    p = sub.add_parser("sync"); p.add_argument("live"); p.add_argument("other")
    p = sub.add_parser("wallpile"); p.add_argument("wall"); p.add_argument("free"); p.add_argument("--region", required=True)
    p.add_argument("--clean-wall", required=True); p.add_argument("--clean-free", required=True)
    p = sub.add_parser("pit"); p.add_argument("take"); p.add_argument("clean"); p.add_argument("--pit", required=True)
    p.add_argument("--rim", required=True); p.add_argument("--dug", type=float, required=True)
    p = sub.add_parser("ratio"); p.add_argument("a"); p.add_argument("b"); p.add_argument("--region", required=True)
    p.add_argument("--clean-a", required=True); p.add_argument("--clean-b", required=True)
    p = sub.add_parser("edge"); p.add_argument("a"); p.add_argument("b")
    p = sub.add_parser("cost"); p.add_argument("log"); p.add_argument("--from", dest="since"); p.add_argument("--until")
    a = ap.parse_args(argv)
    out = Out(a.json)
    {"pair": cmd_pair, "flicker": cmd_flicker, "converge": cmd_converge, "same": cmd_same, "gradcap": cmd_gradcap,
     "handoff": cmd_handoff, "wall": cmd_wall, "boxmodel": cmd_boxmodel, "fill": cmd_fill, "decay": cmd_decay,
     "switch": cmd_switch, "proportions": cmd_proportions, "life": cmd_life, "sweep": cmd_sweep,
     "structure": cmd_structure, "sync": cmd_sync, "wallpile": cmd_wallpile, "pit": cmd_pit, "ratio": cmd_ratio, "edge": cmd_edge,
     "cost": cmd_cost}[a.cmd](a, out)
    return 1 if out.failed else 0


if __name__ == "__main__":
    sys.exit(main())
