# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy", "pillow"]
# ///
"""Gate table of the smoke probe: runs metrics.py over the takes of a label (run.py) and of the baseline label, writes
mod/run/smoke_probe/<label>/gates.jsonl and gates.md (a Markdown table: gate, probe number, 3.15.2 number, pass/fail).

  uv run tools/smoke_probe/gates.py <label> [--base main] [--log mod/run/sandbox/logs/latest.log]

A gate whose takes are missing is listed as "not run". Cost and share in grid come from the `[smoke-probe]` lines of the
sandbox log during each take (run.jsonl start/end); the baseline has no such lines.
"""

from __future__ import annotations

import argparse
import json
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
HERE = Path(__file__).parent
METRICS = [sys.executable, str(HERE / "metrics.py")]

# regions of the fixed cameras (fractions of the 1280 x 720 frame), chosen once on the 3.15.2 frames
ROOM_WALL = "0.47,0.33,0.70,0.39"     # far wall band under the ceiling, across the 9 m room (room camera)
ROOM_DOOR = "0.49,0.47,0.555,0.58"    # the doorway: the outdoor level seen through the opening
# near takes for the share-in-grid gate: take -> what the camera is
NEAR_TAKES = {"missile/in": "inside the dust, 3 m", "missile/near": "25 m", "missile/m90": "90 m", "crater/near": "B-2 crater, 30 m",
              "raid/in": "raid, 40 m inside", "house-open/near": "Shahed-136 at the house, 25 m", "missile/clip-near": "clip, 25 m",
              "crater/clip-dust": "clip, beside the crater, 6 m"}
PIT = "0.46,0.42,0.54,0.52"        # into the pit (pit camera: 30 m east, 6 m up, looking down 47°)
PIT_RIM = "0.64,0.42,0.72,0.52"    # the ground beside the pit at the same distance, under the same outdoor dust
WALL_UPWIND = "0.535,0.49,0.565,0.552"  # air 0-2.5 m upwind of the house's west wall, 1-5 m up (wall camera, 40 m south; from its clean frame)
STREET = "0.46,0.45,0.54,0.55"     # down the street between the blocks toward the point (street camera, 60 m east)
SWITCH_BOX = "0.02,0.02,0.98,0.98"  # the drifting cloud anywhere in frame
HANDOFF_BOX = "0.30,0.05,0.70,0.80"   # the missile cloud from 90 m (handoff take)
LATE_BOX = "0.38,0.15,0.62,0.75"      # the missile cloud at 56-70 s from 600 m (late take, light air)
CRATER = "0.35,0.33,0.65,0.55"        # the crater and the air just above it (30 m camera; the 90 m camera frames it alike)


def take(label: str, scene: str, name: str) -> Path:
    return ROOT / "mod" / "run" / "smoke_probe" / label / scene / name


def frame(d: Path, second: float) -> Path | None:
    if not d.is_dir():
        return None
    best = None
    for p in d.glob("*.png"):
        try:
            t = float(p.stem.rsplit("_", 1)[1].rstrip("s"))
        except (IndexError, ValueError):
            continue
        if abs(t - second) <= 0.06 and (best is None or abs(t - second) < best[0]):
            best = (abs(t - second), p)
    return best[1] if best else None


def run(args: list[str], out: Path) -> dict | None:
    before = out.read_text().count("\n") if out.exists() else 0
    r = subprocess.run(METRICS + ["--json", str(out)] + args, capture_output=True, text=True)
    lines = out.read_text().splitlines() if out.exists() else []
    if len(lines) <= before:
        return {"error": (r.stdout + r.stderr).strip()[-300:]}
    return json.loads(lines[-1])


def per_label(label: str, out: Path, log: Path | None) -> dict:
    res: dict[str, dict | None] = {}
    ref = HERE / "reference" / "grad_cap_20s_500m.json"
    cap, sky = frame(take(label, "gradcap", "cap"), 20), frame(take(label, "gradcap", "sky"), 1)
    base_cap = frame(take("main", "gradcap", "cap"), 20)
    if cap and sky:
        a = ["gradcap", str(cap), str(sky), "--ref", str(ref), "--zoom", "4"]
        if base_cap and label != "main":
            a += ["--main", str(base_cap)]
        res["far"] = run(a, out)
    for sc in ("missile", "raid"):
        d = take(label, sc, "flicker")
        if d.is_dir():
            res[f"flicker {sc}"] = run(["flicker", str(d)], out)
    d = take(label, "late", "handover")
    if d.is_dir():
        res["flicker late"] = run(["flicker", str(d), "--since", "66"], out)
    t, s = take(label, "missile", "turn"), take(label, "missile", "turn-static")
    if t.is_dir() and s.is_dir():
        res["turn"] = run(["converge", str(t), str(s), "--stop", "10.5"], out)
    live, live2 = take(label, "crater", "live"), take(label, "crater", "live2")
    floor = []
    if live.is_dir() and live2.is_dir():
        res["live floor"] = run(["same", str(live), str(live2), "--at", "20.5"], out)
        if res["live floor"] and "error" not in res["live floor"]:
            floor = ["--floor", str(res["live floor"]["share_gt8"])]
    for k in ("seek", "join"):
        d = take(label, "crater", k)
        if d.is_dir() and live.is_dir():
            res[k] = run(["same", str(live), str(d), "--at", "20.5", *floor], out)
    # the handover at 90 m: 2-4.5 s on the revised core (seed at 2 s, resolvability); the fireball's own growth moves the
    # level there too, so the gate is the probe's jump minus 3.15.2's on the same take (main())
    d = take(label, "missile", "handoff")
    if d.is_dir():
        res["handoff"] = run(["handoff", str(d), "--box", HANDOFF_BOX, "--window", "2,4.5", "--until", "7"], out)
    # continuity long after: 60-65 s from 600 m (light air); both versions should read ~0
    d = take(label, "late", "handover")
    if d.is_dir():
        res["handoff late"] = run(["handoff", str(d), "--box", LATE_BOX, "--window", "60,65", "--until", "70"], out)
    for v in ("door", "glass"):
        clean = frame(take(label, f"house-{v}", "clean"), 1)
        for sec in (15, 60, 120):
            sm = frame(take(label, f"house-{v}", "room"), sec)
            if clean and sm:
                res[f"wall {v} {sec}s"] = run(["wall", str(sm), str(clean), "--region", ROOM_WALL], out)
    room = take(label, "house-open", "room")
    clean = frame(take(label, "house-open", "clean"), 1)
    if room.is_dir() and clean:
        half = run(["boxmodel"], out)
        if "error" not in half:
            res["fill"] = run(["fill", str(room), str(room), "--room", ROOM_WALL, "--out", ROOM_DOOR, "--clean-room", str(clean),
                               "--clean-out", str(clean), "--half", str(half["t_half_s"])], out)
    for k in ("near", "m90"):
        d = take(label, "crater", k)
        last = frame(d, 300)
        if d.is_dir() and last:
            res[f"crater dust {k}"] = run(["decay", str(d), str(last), "--region", CRATER], out)
    # round 3: the look against footage numbers (reference/footage.json) and the distance switch
    d = take(label, "footage", "measure")
    if d.is_dir():
        res["proportions"] = run(["proportions", str(d), "--dist", "400", "--cam-height", "1.6", "--look", "80", "--zoom", "2",
                                  "--tnt", "150"], out)
    d = take(label, "footage-life", "life")
    if d.is_dir():
        res["life"] = run(["life", str(d), "--tnt", "6.4"], out)
    # smoke-options §9 common gates
    pts = [f"{f}={v}" for v in (10, 20, 40, 80, 160, 320, 640, 1280, 2560, 5000) if (f := frame(take(label, "sweep", f"d{v}"), 20))]
    if len(pts) >= 3:
        res["sweep dist"] = run(["sweep", *pts, "--by", "dist"], out)
    pts = [f"{f}={z}" for z in (1, 1.5, 2, 3, 4, 6, 8) if (f := frame(take(label, "zoom", f"z{str(z).replace('.', '_')}"), 20))]
    if len(pts) >= 3:
        res["sweep zoom"] = run(["sweep", *pts, "--by", "zoom"], out)
    for k, t, sec in (("old m90 60", "m90-60", 60), ("old m90 120", "m90-120", 120), ("old km1 60", "km1", 60), ("old km1 120", "km1", 120)):
        f = frame(take(label, "oldsmoke", t), sec)
        if f:
            a = ["structure", str(f)]
            mf = frame(take("main", "oldsmoke", t), sec)
            if mf and label != "main":
                a += ["--main", str(mf)]
            res[k] = run(a, out)
    for k, t, sec in (("sync seek", "seek", 20.5), ("sync join", "join", 20.5), ("sync seek 120", "seek-late", 120.5),
                      ("sync join 120", "join-late", 120.5), ("sync floor", "live2", 20.5)):
        lf, of = frame(take(label, "sync", "live"), sec), frame(take(label, "sync", t), sec)
        if lf and of:
            res[k] = run(["sync", str(lf), str(of)], out)
    d, c = take(label, "pit", "into"), frame(take(label, "pit", "clean"), 25)
    if d.is_dir() and c:
        res["pit"] = run(["pit", str(d), str(c), "--pit", PIT, "--rim", PIT_RIM, "--dug", "20"], out)
    w, f = take(label, "wall", "pile"), take(label, "wall-free", "pile")
    cw, cf = frame(take(label, "wall", "clean"), 1), frame(take(label, "wall-free", "clean"), 1)
    if w.is_dir() and f.is_dir() and cw and cf:
        res["wallpile"] = run(["wallpile", str(w), str(f), "--region", WALL_UPWIND, "--clean-wall", str(cw), "--clean-free", str(cf)], out)
    sa, sb = take(label, "street", "along"), take(label, "street-open", "along")
    ca, cb = frame(take(label, "street", "clean"), 1), frame(take(label, "street-open", "clean"), 1)
    if sa.is_dir() and sb.is_dir() and ca and cb:
        res["street"] = run(["ratio", str(sa), str(sb), "--region", STREET, "--clean-a", str(ca), "--clean-b", str(cb)], out)
    runs = ROOT / "mod" / "run" / "smoke_probe" / label / "run.jsonl"
    spans = {}
    if runs.exists():
        for line in runs.read_text().splitlines():
            r = json.loads(line)
            if "start" in r:
                spans[f"{r['scene']}/{r['take']}"] = (r["start"], r["end"])
    for t in ("out", "far"):
        d = take(label, "switch", t)
        if d.is_dir():
            a = ["switch", str(d), "--box", SWITCH_BOX]
            if log and log.exists() and f"switch/{t}" in spans:
                a += ["--log", str(log), "--from", spans[f"switch/{t}"][0], "--until", spans[f"switch/{t}"][1]]
            res[f"switch {t}"] = run(a, out)
    if log and log.exists() and runs.exists():
        for line in runs.read_text().splitlines():
            r = json.loads(line)
            if "start" not in r:
                continue
            c = run(["cost", str(log), "--from", r["start"], "--until", r["end"]], out)
            if c and "error" not in c:
                res[f"cost {r['scene']}/{r['take']}"] = c
    return res


def cell(r: dict | None, key: str, fmt: str = "{:.3f}") -> str:
    if not r:
        return "not run"
    if "error" in r:
        return "error"
    v = r
    for k in key.split("|"):
        v = v.get(k) if isinstance(v, dict) else None
    if v is None:
        return "-"
    try:
        return fmt.format(v)
    except (ValueError, TypeError):
        return str(v)


SHOW = [
    ("far", "Grad cap at 20 s from 500 m, width h / v and density × the 3.15.2 frame (full FWHM; × exact beside): shown", "vs_main_h", "-"),
    ("switch out", "Distance switch, cloud drifting out of the grid from 40 m: level jump across the nearShare fall", "jump", "±0.05"),
    ("switch out", "Distance switch from 40 m: worst off-trend step", "worst_step", "≤ 0.05"),
    ("switch far", "Distance switch, cloud top leaving the 256 m reach from 150 m: level jump", "jump", "±0.05"),
    ("switch far", "Distance switch from 150 m: worst off-trend step", "worst_step", "≤ 0.05"),
    ("life", "Visible life, Grad rocket 6.4 kg (last frame seen, s)", "last_seen_s", "footage 104-221 s"),
    ("flicker missile", "Flicker, missile 300 m, far band", "far", "< 0.005"),
    ("flicker raid", "Flicker, raid 1 km outside, far band", "far", "< 0.005"),
    ("flicker late", "Flicker, missile cloud after the handover (66-70 s, 600 m), far band", "far", "< 0.005"),
    ("turn", "180° turn: share > 8 levels at +0.25 s", "after|0.25|share_gt8", "≤ max(0.005, 2× +1 s)"),
    ("live floor", "Live = live again at +0.5 s (floor of the next two)", "share_gt8", "-"),
    ("seek", "Seek = live at +0.5 s (share > 8)", "share_gt8", "≤ max(0.005, 2× floor)"),
    ("join", "Late join = live at +0.5 s (share > 8)", "share_gt8", "≤ max(0.005, 2× floor)"),
    ("handoff", "Handoff at 90 m (2-4.5 s): column level jump, probe minus 3.15.2", "jump", "±0.05 vs 3.15.2"),
    ("handoff", "Handoff at 90 m (2-4.5 s): worst off-trend step", "worst_step", "≤ 0.05"),
    ("handoff late", "Continuity at 60-65 s, 600 m: column level jump", "jump", "±0.05"),
    ("sweep dist", "One method: distance sweep 10 m-5 km at 20 s, worst residual", "worst", "≤ 0.02"),
    ("sweep zoom", "One method: binocular zoom sweep ×1-×8 at 20 s, worst residual", "worst", "≤ 0.02"),
    ("old m90 60", "Old smoke at 60 s from 90 m: high-pass × 3.15.2", "high_pass_vs_main", "≥ 1"),
    ("old m90 60", "Old smoke at 60 s from 90 m: roughness × 3.15.2 (aspect beside)", "roughness_vs_main", "≥ 1"),
    ("old m90 120", "Old smoke at 120 s from 90 m: high-pass × 3.15.2", "high_pass_vs_main", "≥ 1"),
    ("old m90 120", "Old smoke at 120 s from 90 m: roughness × 3.15.2", "roughness_vs_main", "≥ 1"),
    ("old km1 60", "Old smoke at 60 s from 1 km: high-pass × 3.15.2", "high_pass_vs_main", "≥ 1"),
    ("old km1 60", "Old smoke at 60 s from 1 km: roughness × 3.15.2", "roughness_vs_main", "≥ 1"),
    ("old km1 120", "Old smoke at 120 s from 1 km: high-pass × 3.15.2", "high_pass_vs_main", "≥ 1"),
    ("old km1 120", "Old smoke at 120 s from 1 km: roughness × 3.15.2", "roughness_vs_main", "≥ 1"),
    ("sync floor", "Sync floor: live = live again (fresh place) at 20.5 s, mean abs difference", "mean_abs", "-"),
    ("sync seek", "Seek at 20 s = live at 20.5 s: mean abs difference (levels)", "mean_abs", "≤ 4"),
    ("sync seek", "Seek at 20 s: column depth RMS", "column_tau_rms", "≤ 0.05"),
    ("sync join", "Late join / fast-forward at 20 s: mean abs difference", "mean_abs", "≤ 4"),
    ("sync join", "Late join / fast-forward at 20 s: column depth RMS", "column_tau_rms", "≤ 0.05"),
    ("sync seek 120", "Seek at 120 s: mean abs difference", "mean_abs", "≤ 4"),
    ("sync join 120", "Late join / fast-forward at 120 s: mean abs difference", "mean_abs", "≤ 4"),
    ("sync join 120", "Late join / fast-forward at 120 s: column depth RMS", "column_tau_rms", "≤ 0.05"),
    ("pit", "Pit dug at 20 s under ground dust: excess right after (nothing at once)", "first_excess", "≤ 0.1, then rises"),
    ("pit", "Pit: largest excess later (filling)", "peak_excess", "> first"),
    ("wallpile", "Upwind wall: density at the face × free stream (largest)", "worst", "≤ 1.5"),
    ("street", "Town street: dust × the same dust over open ground", "mean", "±10 %"),
    ("wall door 60s", "Closed door: indoor τ at 60 s", "tau", "< 0.02"),
    ("wall glass 60s", "Glass: indoor τ at 60 s", "tau", "< 0.02"),
    ("fill", "Open door: half outdoor level (s)", "half_s", "box model ±25 %"),
    ("crater dust near", "Crater dust below 10 % of peak (s), 30 m", "gone_s", "claim 15-30 s"),
    ("crater dust m90", "Crater dust below 10 % of peak (s), 90 m", "gone_s", "claim 15-30 s"),
]


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("label")
    ap.add_argument("--base", default="main")
    ap.add_argument("--peer", help="another probe's label: P1's young cap edge against it (P2)")
    ap.add_argument("--log", default=str(ROOT / "mod" / "run" / "sandbox" / "logs" / "latest.log"))
    a = ap.parse_args(argv)
    d = ROOT / "mod" / "run" / "smoke_probe" / a.label
    out = d / "gates.jsonl"
    if out.exists():
        out.unlink()
    res = per_label(a.label, out, Path(a.log))
    base = per_label(a.base, d / f"gates-{a.base}.jsonl", None) if a.base != a.label else {}
    md = [f"| Gate | {a.label} | {a.base} | limit | pass |", "|---|---|---|---|---|"]
    # share in grid (design gate >= 0.5): every near take, the mean of the probe's measured nearShare over the lines
    # where smoke is within 90 m of the eye (metrics.py cost: nearShareNear); the whole-take mean beside
    for t in NEAR_TAKES:
        c = res.get(f"cost {t}")
        f = c["fields"] if c and "error" not in c else {}
        v = f.get("nearShareNear", {}).get("mean")
        whole = f.get("nearShare", {}).get("mean")
        shown = "not measured" if v is None else f"{v:.3f} (take {whole:.3f})" if whole is not None else f"{v:.3f}"
        md.append(f"| Share in grid, {t} ({NEAR_TAKES[t]}) | {shown} | - | ≥ 0.5 | "
                  f"{'-' if v is None else ('pass' if v >= 0.5 else 'FAIL')} |")
    for key, title, field, limit in SHOW:
        r, b = res.get(key), base.get(key)
        val = cell(r, field)
        if key == "far" and r and "error" not in r:
            val = (f"{cell(r, 'vs_main_h')} / {cell(r, 'vs_main_v')}, {cell(r, 'density_ratio')} "
                   f"(exact {cell(r, 'width_ratio_h')} / {cell(r, 'width_ratio_v')})")
        bval = cell(b, field)
        if key == "far" and b and "error" not in b:
            bval = f"exact {cell(b, 'width_ratio_h')} / {cell(b, 'width_ratio_v')}"
        ok = "-" if not r or "pass" not in r or limit == "-" else ("pass" if r["pass"] else "FAIL")
        if key.startswith("switch") and field == "jump" and r and "error" not in r and r.get(field) is None:
            ok = "not crossed" if r.get("window") is None else "-"
        if (key.startswith("handoff") or key.startswith("switch")) and r and "error" not in r and r.get(field) is not None:
            v = r[field]
            if key == "handoff" and field == "jump":
                v = v - b[field] if b and "error" not in b and b.get(field) is not None else None
            ok = "-" if v is None else ("pass" if abs(v) <= 0.05 else "FAIL")
        if key in ("seek", "join") and ok == "pass":
            fl = (res.get("live floor") or {}).get("share_gt8")
            if fl is not None and fl > 0.05:
                ok = f"weak (floor {fl:.3f}: only a defect larger than that shows)"
        if key.startswith("sync") and key != "sync floor" and ok in ("pass", "FAIL"):
            fm = (res.get("sync floor") or {}).get("mean_abs")
            if fm is not None and fm > 4:
                ok = f"not judged (two live strikes already differ by {fm:.1f})"
        md.append(f"| {title} | {val} | {bval} | {limit} | {ok} |")
    # footage proportions (reference/footage.json): one row per gate, 3.15.2 beside (shown)
    pr, pb = res.get("proportions"), base.get("proportions")
    if pr and "error" not in pr:
        bchecks = {(c["field"], c["t"]): c for c in (pb or {}).get("checks", [])} if pb and "error" not in pb else {}
        for c in pr["checks"]:
            v = "-" if c["value"] is None else f"{c['value']:.2f}"
            bc = bchecks.get((c["field"], c["t"]))
            bv = "-" if not bc or bc["value"] is None else f"{bc['value']:.2f}"
            ok = "-" if c["pass"] is None else ("pass" if c["pass"] else "FAIL")
            md.append(f"| Footage: {c['field']} at {c['t']:g} s | {v} | {bv} | {c['lo']:g}-{c['hi']:g} | {ok} |")
        for f in pr["frames"]:
            if f.get("seen"):
                md.append(f"| Shown: {f['t']:g} s top / widest (m) | {f['top_m']:.0f} / {f['widest_m']:.0f} | - | - | - |")
    near_shares = [(k, v["fields"].get("nearShare", {}).get("mean")) for k, v in res.items() if k.startswith("cost ")]
    if near_shares:
        md += ["", "| Take | nearShare ≤90 m | nearShare mean | gridShare mean | GPU p95 ms (sum) | cpu p95 ms | upload p95 KB | VRAM MB |", "|---|---|---|---|---|---|---|---|"]
        for k, v in res.items():
            if not k.startswith("cost "):
                continue
            f = v["fields"]
            g = lambda n, s="p95": f.get(n, {}).get(s, float("nan"))
            md.append(f"| {k[5:]} | {g('nearShareNear', 'mean'):.3f} | {g('nearShare', 'mean'):.3f} | {g('gridShare', 'mean'):.3f} | {v['gpu_p95_ms']:.2f} | {g('cpuMs'):.2f} | {g('uploadKB'):.0f} | {g('vramMB', 'max'):.0f} |")
        if any(v.get("cpu_renderer") for k, v in res.items() if k.startswith("cost ")):
            md.append("\nGPU times above are llvmpipe (CPU renderer): not frame costs.")
        # every counter the probe's stats line carries (smoke-options §9: cells, puffs, samples per ray, reads per sample,
        # bytes per frame, CPU render and worker, VRAM), p95 per take, whatever names each probe gives them
        skip = {"t", "nearShare", "gridShare", "nearShareNear"}
        names = sorted({n for k, v in res.items() if k.startswith("cost ") for n in v["fields"]} - skip)
        if names:
            md += ["", "| Take | " + " | ".join(f"{n} p95" for n in names) + " |", "|---|" + "---|" * len(names)]
            for k, v in res.items():
                if k.startswith("cost "):
                    f = v["fields"]
                    md.append(f"| {k[5:]} | " + " | ".join(f"{f[n]['p95']:.3g}" if n in f else "-" for n in names) + " |")
    if a.peer:
        # P1 against P2 (smoke-options §9, P1 kill gate 1): the young cap's 10-90 % edge at 2/5/10/20 s, same strike and camera
        md += ["", f"| Young cap edge, {a.label} × {a.peer} (footage m500) | ratio | limit | pass |", "|---|---|---|---|"]
        for sec in (2, 5, 10, 20):
            fa, fb = frame(take(a.label, "footage", "m500"), sec), frame(take(a.peer, "footage", "m500"), sec)
            r = run(["edge", str(fa), str(fb)], out) if fa and fb else None
            ok = "-" if not r or "pass" not in r else ("pass" if r["pass"] else "FAIL")
            md.append(f"| {sec} s | {cell(r, 'ratio')} | ≤ 1.5 | {ok} |")
    (d / "gates.md").write_text("\n".join(md) + "\n")
    print("\n".join(md))
    return 0


if __name__ == "__main__":
    sys.exit(main())
