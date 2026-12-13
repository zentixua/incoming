# /// script
# requires-python = ">=3.10"
# ///
"""Play the probe's fixed scenes (scenes.json) in the running sandbox and file the takes for the metrics.

  uv run tools/smoke_probe/run.py <label> [--scenes missile,gradcap] [--takes near,m90] [--heavy] [--dry]

The sandbox must already run in the tree under test (tools/sandbox.sh start; for the probe the client JVM gets
-Dincoming.smokeProbe=true through JAVA_TOOL_OPTIONS, see README.md). Each take: `turn 0`, `zoom` (the take's, else the scene's), `rejoin off`, `dig off`, the
scene's setup commands, the take's own `turn`/`rejoin`, then `tools/sandbox.sh shot` with the camera and frames
(`dense: [from, to, step]` expands to frames every step seconds). Output: mod/run/smoke_probe/<label>/<scene>/<take>/
(frames, capture.json) and run.jsonl (one line per take: command, seconds, result). Scenes marked heavy (nuclear)
run only with --heavy; dense clip takes (`clip`) only with --clips (restart the sandbox between nuclear takes: INCOMING_SOFT_HEAP=4g, client-runs skill).
"""

from __future__ import annotations

import argparse
import json
import shutil
import subprocess
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SANDBOX = ROOT / "tools" / "sandbox.sh"
OUT_FX = ROOT / "mod" / "run" / "sandbox" / "fx" / "out"


def fx(*commands: str) -> None:
    r = subprocess.run([str(SANDBOX), "fx", *commands], capture_output=True, text=True)
    if r.returncode != 0 or "error" in r.stdout:
        raise RuntimeError(f"fx {commands}: {r.stdout}{r.stderr}")


def frames_of(take: dict) -> list[float]:
    """Frame seconds of a take: `dense` [from, to, step] and `at`, both when given."""
    out = set(take.get("at", []))
    if "dense" in take:
        a, b, s = take["dense"]
        n = int(round((b - a) / s))
        out |= {round(a + i * s, 3) for i in range(n + 1)}
    return sorted(out)


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("label")
    ap.add_argument("--scenes")
    ap.add_argument("--takes")
    ap.add_argument("--heavy", action="store_true")
    ap.add_argument("--dry", action="store_true")
    ap.add_argument("--clips", action="store_true", help="play only the dense clip takes")
    a = ap.parse_args(argv)
    spec = json.loads((Path(__file__).parent / "scenes.json").read_text())
    want = set(a.scenes.split(",")) if a.scenes else None
    want_takes = set(a.takes.split(",")) if a.takes else None
    base = ROOT / "mod" / "run" / "smoke_probe" / a.label
    base.mkdir(parents=True, exist_ok=True)
    log = base / "run.jsonl"
    for name, scene in spec["scenes"].items():
        if want and name not in want:
            continue
        if scene.get("heavy") and not a.heavy and not want:
            continue
        for tname, take in scene["takes"].items():
            if want_takes and tname not in want_takes:
                continue
            if bool(take.get("clip")) != a.clips:
                continue
            effect = take.get("effect", scene["effect"])
            at = ",".join(f"{s:g}" for s in frames_of(take))
            shot = f"sp_{name}_{tname}".replace("-", "_")
            pre = ["turn 0", f"zoom {take.get('zoom', scene.get('zoom', 1))}", "rejoin off", "dig off", *scene.get("setup", [])]
            if "turn" in take:
                pre.append(f"turn {take['turn']}")
            if "rejoin" in take:
                pre.append(f"rejoin {take['rejoin']}")
            cmd = [str(SANDBOX), "shot", shot, effect, "--at", at, "--wav", "0", "--cam", take["cam"], "--no-swap"]
            print(f"{name}/{tname}: {' ; '.join(pre)} ; {effect} @ {at} cam {take['cam']}", flush=True)
            if a.dry:
                continue
            t0 = time.time()
            ok, out = True, ""
            try:
                fx(*pre)
                r = subprocess.run(cmd, capture_output=True, text=True)
                out = (r.stdout + r.stderr)[-2000:]
                ok = r.returncode == 0
            except RuntimeError as e:
                ok, out = False, str(e)
            dest = base / name / tname
            if (OUT_FX / shot).is_dir():
                if dest.exists():
                    shutil.rmtree(dest)
                dest.parent.mkdir(parents=True, exist_ok=True)
                shutil.copytree(OUT_FX / shot, dest)
            rec = {"start": time.strftime("%H:%M:%S", time.localtime(t0)), "end": time.strftime("%H:%M:%S"), "scene": name, "take": tname, "pre": pre, "effect": effect, "cam": take["cam"], "at": at, "ok": ok,
                   "seconds": round(time.time() - t0, 1), "tail": out[-400:]}
            with open(log, "a") as f:
                f.write(json.dumps(rec) + "\n")
            print(f"  -> {'ok' if ok else 'FAILED'} in {rec['seconds']} s", flush=True)
    fx("turn 0", "zoom 1", "rejoin off", "dig off")
    return 0


if __name__ == "__main__":
    sys.exit(main())
