#!/usr/bin/env python3
"""Scene bench: Incoming version × shader packs, frame time and captures; look gate compares a same-session
pair against accepted (README.md).

  stand.py prepare <jar> [--size WxH]               jar, Sodium, Iris, packs, client script (no GPU)
  stand.py play <name> <jar> [--packs …] [--scenes …] clients by pack in sequence (inside tools/laptop_job.sh --gpu)
           [--against <accepted jar>]              … paired: accepted, candidate, accepted (A1, B, A2) per pack;
                                                    failed pack gets a second pair; verdict → verdict.json
  stand.py analyze <name>                           results.json from raw data (each A1/B/A2 for pairs)
  stand.py gate <name>                              rejudge raw pair data → verdict.json
  stand.py pr <number> [--post] [--against <base>]    PR: head CI jar paired against main, scene "100", verdict;
                                                    --post: "Стенд сцен" status and comment
  stand.py release <jar> [--post] [--rejudge]       release candidate against the performance target (target.json):
                                                    its packs and scenes, a failed pack captured once more, the last
                                                    run decides → target-verdict.json; --post: "Цель производительности"
                                                    status on the jar's commit (needs ci:<SHA>)

<jar>: release (v3.7.0), `ci:<branch or SHA>` (build run incoming-jar artifact), or jar path.
Packs: none (Iris without shader pack), complementary, photon; all three by default. Scenes: scenes.json IDs
(default all; pr uses "100", gated windows). Directories: mod/run/stand/{dl,game,out} in the main repo copy,
shared by all git worktrees (override with INCOMING_STAND_ROOT; INCOMING_ also reaches the laptop job).
Standard library only.
"""
import argparse
import hashlib
import itertools
import json
import os
import shutil
import signal
import subprocess
import sys
import time
import tomllib
import urllib.request
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
sys.path.insert(0, str(ROOT / "tools"))
sys.path.insert(0, str(HERE))
import client  # noqa: E402
import facing  # noqa: E402
import gate  # noqa: E402
import plan  # noqa: E402
import results  # noqa: E402
import target  # noqa: E402



def _main_checkout():
    """Main repo copy (for a git worktree, the one sharing .git); outside git, this tree."""
    try:
        common = subprocess.run(["git", "-C", str(HERE), "rev-parse", "--path-format=absolute", "--git-common-dir"],
                                capture_output=True, text=True, check=True).stdout.strip()
        return Path(common).parent
    except (OSError, subprocess.CalledProcessError):
        return ROOT


STAND = Path(os.environ.get("INCOMING_STAND_ROOT") or _main_checkout() / "mod" / "run" / "stand")
DL, GAME, OUT = STAND / "dl", STAND / "game", STAND / "out"
REPO, PACK_REPO = "zentixua/incoming", "zentixua/open-skies-friends"
# Bench pack → pw.toml in modpack pack/shaderpacks (None means Iris without shader pack)
PACKS = {"none": None, "complementary": "complementary-unbound", "photon": "photon-shader"}
MODS = ("sodium", "iris")
STATUS = "Стенд сцен"
# Commit status of a release candidate that held the performance target (tools/release_checks.py requires it)
TARGET_STATUS = "Цель производительности"
# PR look gate scenes: "100" windows (merge condition: frame time at 100 strikes)
GATE_SCENES = ["100"]
# Pairs per pack: second if first failed (gate.decide)
PAIR_TRIES = 2
DEFAULT_SIZE = "2560x1600"
UA = {"User-Agent": "zentixua/incoming stand (github.com/zentixua/incoming)"}


def log(*a):
    print(time.strftime("%H:%M:%S"), *a, flush=True)


def sha(path, algo="sha256"):
    h = hashlib.new(algo)
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def gh(*args, json_out=False) -> Any:
    r = subprocess.run(["gh", *args], capture_output=True, text=True)
    if r.returncode != 0:
        raise SystemExit(f"gh {' '.join(args)}: {r.stderr.strip()}")
    return json.loads(r.stdout) if json_out else r.stdout


# ---------------------------------------------------------------- modpack mods and packs

def pw_toml(kind, name):
    """open-skies-friends pack/<kind>/<name>.pw.toml (read through gh)."""
    import base64
    data = gh("api", f"repos/{PACK_REPO}/contents/pack/{kind}/{name}.pw.toml", "--jq", ".content")
    return tomllib.loads(base64.b64decode(data).decode())


def fetch_file(meta, into):
    """pw.toml file (url, sha512) into directory into; skip download if already present and matching."""
    into.mkdir(parents=True, exist_ok=True)
    path = into / meta["filename"]
    want = meta["download"]["hash"]
    if meta["download"]["hash-format"] != "sha512":
        raise SystemExit(f"{meta['filename']}: hash {meta['download']['hash-format']}, expected sha512")
    if path.exists() and sha(path, "sha512") == want:
        return path
    with urllib.request.urlopen(urllib.request.Request(meta["download"]["url"], headers=UA), timeout=120) as r:
        data = r.read()
    if hashlib.sha512(data).hexdigest() != want:
        raise SystemExit(f"{meta['filename']}: sha512 mismatch")
    tmp = path.with_suffix(path.suffix + ".tmp")
    tmp.write_bytes(data)
    tmp.replace(path)
    log(f"downloaded {meta['filename']} ({len(data) // 1024} KB)")
    return path


def fetch_pack(packs, offline=False):
    """Modpack Sodium, Iris and shader packs by pw.toml sha512: {name: (path, sha512)}. Save selections in
DL/pack-lock.json; offline mode (inside laptop job) reads it and verifies sha512 without network."""
    lock_file = DL / "pack-lock.json"
    lock = json.loads(lock_file.read_text()) if lock_file.exists() else {}
    out = {}
    for name in [*MODS, *(p for p in packs if PACKS[p])]:
        if offline:
            if name not in lock:
                raise SystemExit(f"{name}: missing from {lock_file} — run stand.py prepare first")
            path = DL / ("mods" if name in MODS else "shaderpacks") / lock[name]["filename"]
            if not path.exists() or sha(path, "sha512") != lock[name]["sha512"]:
                raise SystemExit(f"{path}: missing or sha512 mismatch — stand.py prepare")
            out[name] = (path, lock[name]["sha512"])
            continue
        meta = pw_toml("mods", name) if name in MODS else pw_toml("shaderpacks", PACKS[name])
        path = fetch_file(meta, DL / ("mods" if name in MODS else "shaderpacks"))
        out[name] = (path, meta["download"]["hash"])
        lock[name] = {"filename": path.name, "sha512": meta["download"]["hash"]}
    if not offline:
        lock_file.write_text(json.dumps(lock, indent=1))
    return out


# ---------------------------------------------------------------- jar Incoming

def resolve_jar(spec):
    """Release vX.Y.Z (GitHub), ci:<branch|SHA> (build incoming-jar artifact), or path → (path, label)."""
    p = Path(spec)
    if p.is_file():
        return p.resolve(), p.stem.removeprefix("incoming-")
    if spec.startswith("v"):
        d = DL / "jars" / spec
        jars = sorted(d.glob("incoming-*.jar")) if d.is_dir() else []
        if not jars:
            d.mkdir(parents=True, exist_ok=True)
            gh("release", "download", spec, "-R", REPO, "-p", "incoming-*.jar", "-D", str(d), "--clobber")
            jars = sorted(d.glob("incoming-*.jar"))
        if len(jars) != 1:
            raise SystemExit(f"{spec}: release has multiple jars: {jars}")
        return jars[0], spec
    if spec.startswith("ci:"):
        ref = spec[3:]
        # Branch resolves to current head; build run by SHA (pull_request for PR branches, push for main)
        head = ref if len(ref) >= 7 and all(c in "0123456789abcdef" for c in ref.lower()) \
            else gh("api", f"repos/{REPO}/commits/{ref}", "--jq", ".sha").strip()
        runs = gh("run", "list", "-R", REPO, "-w", "build", "--status", "success", "-L", "100", "--json",
                  "databaseId,headSha", json_out=True)
        run = next((r for r in runs if r["headSha"].startswith(head)), None)
        if not run:
            raise SystemExit(f"{spec}: no successful build run for {head[:12]} (jar is artifact incoming-jar)")
        d = DL / "jars" / f"ci-{run['headSha'][:12]}"
        jars = sorted(d.glob("incoming-*.jar")) if d.is_dir() else []
        if not jars:
            d.mkdir(parents=True, exist_ok=True)
            gh("run", "download", str(run["databaseId"]), "-R", REPO, "-n", "incoming-jar", "-D", str(d))
            jars = sorted(d.glob("incoming-*.jar"))
        if len(jars) != 1:
            raise SystemExit(f"{spec}: artifact has multiple jars: {jars}")
        return jars[0], f"{ref[:12]}@{run['headSha'][:8]}"
    raise SystemExit(f"unrecognized jar: {spec} (vX.Y.Z, ci:<branch|SHA> or path)")


# ---------------------------------------------------------------- bench version and context

def stand_hash():
    """Bench version: harness source/build (build.gradle including standLaunch preparation, settings.gradle,
mod Gradle and wrapper used to build it), scenes, plan, game directory and client launch (client.py:
game settings, environment, standLaunch script; nested_kwin.sh and its bus: client environment/display),
everything affecting the captured scene. Client Java and KWin go separately into context. Exclude
gpu_lease.sh, called by nested_kwin.sh before KWin (lease only, no client changes). Exclude parsing
(results.py, gate.py): verdicts reparse raw data (stand.py gate)."""
    h = hashlib.sha256()
    for f in stand_files():
        h.update(str(f.relative_to(ROOT)).encode())
        h.update(f.read_bytes())
    return h.hexdigest()


def stand_files():
    """Bench version files (stand_hash), in order."""
    files = [*(HERE / "src" / "main").rglob("*"), HERE / "build.gradle", HERE / "gradle.properties", HERE / "settings.gradle",
             HERE / "scenes.json", HERE / "plan.py", HERE / "client.py",
             ROOT / "mod" / "gradlew", ROOT / "mod" / "gradle" / "wrapper" / "gradle-wrapper.properties",
             ROOT / "mod" / "gradle" / "wrapper" / "gradle-wrapper.jar", ROOT / "tools" / "nested_kwin.sh",
             ROOT / "tools" / "nested_kwin_bus.conf"]
    return sorted(f for f in files if f.is_file())


def gpu_info():
    try:
        r = subprocess.run(["nvidia-smi", "--query-gpu=name,driver_version", "--format=csv,noheader"], capture_output=True, text=True, timeout=10)
        name, driver = [s.strip() for s in r.stdout.strip().splitlines()[0].split(",")]
        return name, driver
    except (OSError, IndexError, ValueError, subprocess.SubprocessError):
        return "unknown", "unknown"


# A run on a lost GPU measures nothing and, on a laptop whose dGPU drives the panel, a new client there ends in a frozen
# screen (gpu_lost in tools/gpu_lease.sh). Exit code of a bench stopped for it, as laptop_job.sh refuses a --gpu job.
GPU_LOST = 69


def gpu_lost():
    """Reason when the NVIDIA driver lost the card (nvidia-smi fails or hangs), else None; as gpu_lost in
gpu_lease.sh: no nvidia-smi or no GPU bound to the driver is not lost."""
    gpus = Path(os.environ.get("INCOMING_NV_GPUS", "/proc/driver/nvidia/gpus"))
    if not gpus.is_dir() or not any(gpus.iterdir()):
        return None
    try:
        r = subprocess.run(["nvidia-smi", "--query-gpu=name", "--format=csv,noheader"], capture_output=True, timeout=20)
    except FileNotFoundError:
        return None
    except (OSError, subprocess.SubprocessError) as e:
        return f"GPU lost: nvidia-smi {type(e).__name__}"
    return f"GPU lost: nvidia-smi exit {r.returncode}" if r.returncode else None


def kwin_version():
    """Version of the compositor hosting the client (system package updates automatically)."""
    try:
        return subprocess.run(["kwin_wayland", "--version"], capture_output=True, text=True, timeout=20).stdout.strip() or "unknown"
    except (OSError, subprocess.SubprocessError):
        return "unknown"


def context(packs, scenes_sel, size, files):
    """Everything beyond the jar affecting measurements: bench, packs/mods (sha512), scenes, GPU/driver, window,
client Java (launch script already prepared), KWin, power profile."""
    name, driver = gpu_info()
    return {"stand": stand_hash(), "mods": {m: files[m][1] for m in MODS},
            "packs": {p: files[p][1] if PACKS[p] else "none" for p in packs}, "scenes": scenes_sel or "all",
            "gpu": name, "driver": driver, "size": size, "java": client.java_of(SCRIPT), "kwin": kwin_version(),
            "power": client.power_profile()}


# ---------------------------------------------------------------- client

SCRIPT = HERE / "build" / "launch" / "client.sh"


def cmd_prepare(a):
    jar, label = resolve_jar(a.jar)
    fetch_pack(a.packs)
    script = client.launch_script(GAME, a.size)
    log(f"client script {script}")
    # Last line is for run.sh: what to pass to play
    print(f"JAR\t{jar}\t{a.label or label}")


def jar_info(jar, label, spec):
    return {"label": label, "file": jar.name, "sha256": sha(jar), "spec": spec}


def shoot(out, pack, jar, files, scenes_sel, size, log_name, quiet=True):
    """One client: jar version × pack → raw data in out/<pack>; return (exit code, GPU minutes). quiet waits
for quiet before the client (client.run)."""
    lost = gpu_lost()
    if lost:
        log(f"{log_name}: {lost}; bench stopped, Artem reboots the laptop")
        return GPU_LOST, 0.0
    p = client.prepare_game(GAME, jar, files[pack][0] if PACKS[pack] else None, [files[m][0] for m in MODS], scenes_sel)
    t0 = time.time()
    log(f"{log_name}: pack {pack}, {len(p['steps'])} steps")
    out.mkdir(parents=True, exist_ok=True)
    with open(out / f"client-{pack}.out", "w") as logf:
        code = client.run(GAME, SCRIPT, size, p["limit_s"], logf, log, quiet)
    dst = out / pack
    if dst.exists():
        shutil.rmtree(dst)
    if (GAME / "stand-out").exists():
        shutil.copytree(GAME / "stand-out", dst)
    dst.mkdir(exist_ok=True)
    for f in ("logs/latest.log", "stand-plan.json"):
        if (GAME / f).exists():
            shutil.copy2(GAME / f, dst / Path(f).name)
    if (GAME / "crash-reports").exists():
        shutil.copytree(GAME / "crash-reports", dst / "crash-reports")
    (GAME / "audio.wav").unlink(missing_ok=True)
    took = (time.time() - t0) / 60
    log(f"{log_name}: pack {pack} — exit {code}, {took:.1f} min")
    return code, took


def add_pack(out, meta, pack, code, took, files):
    """Pack entry in run meta.json (written after every pack so interrupted runs can parse available data)."""
    meta["packs"][pack] = {"exit": code, "gpu_minutes": round(took, 2), "file": files[pack][0].name if PACKS[pack] else None}
    out.mkdir(parents=True, exist_ok=True)
    (out / "meta.json").write_text(json.dumps(meta, indent=1, ensure_ascii=False))


def run_meta(name, info, ctx):
    return {"name": name, "label": info["label"], "jar": info, "context": ctx,
            "started": datetime.now(timezone.utc).isoformat(timespec="seconds"), "packs": {}}


def cmd_play(a):
    jar = Path(a.jar).resolve()
    files = fetch_pack(a.packs, offline=True)
    if not SCRIPT.exists():
        raise SystemExit("no build/launch/client.sh — run stand.py prepare first")
    out = OUT / a.name
    if out.exists():
        shutil.rmtree(out)
    out.mkdir(parents=True)
    ctx = context(a.packs, a.scenes, a.size, files)
    cand = jar_info(jar, a.label or jar.stem.removeprefix("incoming-"), a.spec or a.jar)
    if a.against:
        return play_pair(a, out, jar, cand, files, ctx)
    meta = run_meta(a.name, cand, ctx)
    worst = 0
    for pack in a.packs:
        code, took = shoot(out, pack, jar, files, a.scenes, a.size, a.name)
        add_pack(out, meta, pack, code, took, files)
        if code in (75, GPU_LOST):
            return code
        worst = worst or code
    analyze(out)
    log(f"{a.name}: results in {out}")
    return 1 if worst else 0


# Pair roles: accepted, candidate, accepted; second pair adds a suffix
ROLES = ("A1", "B", "A2")


def role_dir(out, role, attempt):
    return out / (role if attempt == 1 else f"{role}-{attempt}")


def play_pair(a, out, jar, cand, files, ctx):
    """Pair: warm GPU with accepted version on the first pack, then consecutive A1/B/A2 for each pack; failed
pack (gate.compare_pack: metric failure or invalid run) immediately gets the next pair (--tries). Output: verdict.json (judge_pair)."""
    base_jar = Path(a.against).resolve()
    base = jar_info(base_jar, a.against_label or base_jar.stem.removeprefix("incoming-"), a.against_spec or a.against)
    jars = {"A1": (base_jar, base), "B": (jar, cand), "A2": (base_jar, base)}
    pair = {"name": a.name, "cand": cand, "base": base, "context": ctx, "packs": a.packs,
            "started": datetime.now(timezone.utc).isoformat(timespec="seconds")}
    (out / "pair.json").write_text(json.dumps(pair, indent=1, ensure_ascii=False))
    metas = {}
    # Warm-up: a cold GPU in the first run would clock higher than hot A2 (85–88 °C in windows), causing pair
    # difference from heating rather than noise; exclude warm-up from verdict
    if not a.no_warmup and a.packs:
        code, _ = shoot(out / "warmup", a.packs[0], base_jar, files, a.scenes, a.size, f"{a.name} warm-up")
        if code in (75, GPU_LOST):
            return code
    for pack in a.packs:
        for attempt in range(1, a.tries + 1):
            for role in ROLES:
                d = role_dir(out, role, attempt)
                j, info = jars[role]
                meta = metas.setdefault(d.name, run_meta(f"{a.name}/{d.name}", info, ctx))
                # Wait for quiet before every slot: a heavy job that starts during the pair lands on one slot, and the
                # A1/B/A2 bracket cannot cancel it
                code, took = shoot(d, pack, j, files, a.scenes, a.size, f"{a.name} {d.name}", quiet=True)
                add_pack(d, meta, pack, code, took, files)
                if code in (75, GPU_LOST):
                    return code
            rs = [analyze(role_dir(out, r, attempt), write=False)["packs"][pack] for r in ROLES]
            v = gate.compare_pack(pack, rs[1], [rs[0], rs[2]])
            log(f"{a.name}: pack {pack}, pair {attempt} — {v['state']}" + "".join(f"\n  {x}" for x in v["fails"]))
            if v["state"] == gate.PASS:
                break
    for d in sorted(metas):
        analyze(out / d)
    v = judge_pair(out)
    log(f"{a.name}: {v['state']}; results in {out}")
    return 0 if v["pass"] else 1


def analyze(out, write=True):
    """Run results.json from raw data: pack metrics + meta. Verdicts (gate, pr, report.py) always reparse raw
data (write=False): current parser metrics, not capture-time parser metrics."""
    out = Path(out)
    meta = json.loads((out / "meta.json").read_text())
    scenes = plan.load()
    only = None if meta["context"]["scenes"] == "all" else meta["context"]["scenes"]
    res = {k: meta[k] for k in ("name", "label", "jar", "context", "started")}
    res["packs"] = {}
    for pack, info in meta["packs"].items():
        d = out / pack
        if not (d / "frames.csv").exists() or not (d / "events.jsonl").exists():
            res["packs"][pack] = {"windows": {}, "checks": [f"no client data (exit {info['exit']})"], "meta": {}, "load": []}
            continue
        r = results.analyze(d, scenes, only, meta["context"].get("power"))
        r["meta"]["exit"] = info["exit"]
        r["meta"]["gpu_minutes"] = info["gpu_minutes"]
        # Shader pack actually enabled by Iris (otherwise "under pack" frames would lack it)
        got = str(r["meta"]["once"].get("net.irisshaders.iris.Iris#getCurrentPackName"))
        want = info.get("file")
        if want and want not in got:
            r["checks"].append(f"in-game shader pack is {got}, not {want}")
        if not want and ".zip" in got:
            r["checks"].append(f"pack none, but Iris enabled {got}")
        # Iris keeps the pack name even if its pipeline failed and vanilla renders (shader error): only the
        # pipeline proves activity (isPackInUseQuick: IrisRenderingPipeline, verified on Iris 1.8.14)
        live = str(r["meta"]["once"].get("net.irisshaders.iris.Iris#isPackInUseQuick"))
        if want and live != "true":
            r["checks"].append(f"shader pack {want} is not rendering (Iris pipeline is {'vanilla' if live == 'false' else live})")
        w, h = meta["context"]["size"].split("x")
        gl = r["meta"].get("gl") or {}
        if gl and (gl.get("width") != int(w) or gl.get("height") != int(h)):
            # Fill scales with frame area: a wrong-size capture cannot be compared with accepted
            r["checks"].append(f"frame {gl.get('width')}×{gl.get('height')} instead of {w}×{h}")
        res["packs"][pack] = r
    if write:
        (out / "results.json").write_text(json.dumps(res, indent=1, ensure_ascii=False))
        for pack, r in res["packs"].items():
            bad = r["checks"]
            log(f"{out.name} {pack}: {'valid' if not bad else 'INVALID: ' + '; '.join(bad)}")
    return res


def is_pair(out):
    return (Path(out) / "pair.json").exists()


def pair_runs(out):
    """Raw pair runs: {role directory: results} (A1, B, A2, plus second pair where captured)."""
    out = Path(out)
    return {d.name: analyze(d, write=False) for d in sorted(out.iterdir()) if d.is_dir() and (d / "meta.json").exists() and d.name != "warmup"}


def judge_pair(out, write=True):
    """Rejudge raw pair data: for each pack, pairs in order until first pass (second where captured),
gate.decide; → verdict.json. Incomplete/interrupted pairs fail as "not captured"."""
    out = Path(out)
    info = json.loads((out / "pair.json").read_text())
    runs = pair_runs(out)
    packs = {}
    for pack in info["packs"]:
        tries = []
        # All captured pairs (--tries), through the first pass
        for attempt in itertools.count(1):
            names = [role_dir(out, r, attempt).name for r in ROLES]
            got = [runs.get(n, {}).get("packs", {}).get(pack) for n in names]
            if all(g is None for g in got):
                break
            if any(g is None for g in got):
                tries.append({"state": gate.FAIL, "fails": [f"{pack}: pair {attempt} not fully captured ({', '.join(n for n, g in zip(names, got) if g is None)})"],
                              "rows": [], "notes": []})
                break
            tries.append(gate.compare_pack(pack, got[1], [got[0], got[2]]))
            # As in play_pair, packs passing a pair are not captured again; ignore pairs captured under old rules
            if tries[-1]["state"] == gate.PASS:
                break
        packs[pack] = gate.decide(tries) if tries else {"state": gate.FAIL, "fails": [f"{pack}: pair not captured"], "rows": [],
                                                        "notes": [], "tries": 0, "earlier": []}
    v = gate.summary(packs)
    v["cand"], v["base"] = info["cand"], info["base"]
    if write:
        (out / "verdict.json").write_text(json.dumps(v, indent=1, ensure_ascii=False))
    return v


def cmd_analyze(a):
    out = OUT / a.name
    if is_pair(out):
        for d in pair_runs(out):
            analyze(out / d)
    else:
        analyze(out)


def cmd_gate(a):
    out = OUT / a.name
    if not is_pair(out):
        raise SystemExit(f"{out}: not a pair (stand.py play … --against <accepted>)")
    v = judge_pair(out)
    log(f"{a.name}: {v['cand']['label']} versus {v['base']['label']}: {STATE_WORD[v['state']]}")
    for f in v["fails"]:
        log("  " + f)
    for n in v["notes"]:
        log("  (" + n + ")")
    return 0 if v["pass"] else 1


STATE_WORD = {gate.PASS: "PASS", gate.FAIL: "FAIL"}


def main_base():
    """PR baseline is `main` (CLAUDE.md, "Visuals and sound"): newest main head with successful build (push)
and a jar (incoming-jar artifact), ci:<SHA>. Tools/docs/*.md-only changes pass build without building
the mod or a jar; those heads cannot be baselines, so use the previous one."""
    runs = gh("run", "list", "-R", REPO, "-w", "build", "-b", "main", "-e", "push", "--status", "success", "-L", "30",
              "--json", "databaseId,headSha", json_out=True)
    for r in runs:
        names = gh("api", f"repos/{REPO}/actions/runs/{r['databaseId']}/artifacts", "--jq",
                   ".artifacts[] | select(.expired | not) | .name").split()
        if "incoming-jar" in names:
            return f"ci:{r['headSha']}", f"main@{r['headSha'][:8]}"
    raise SystemExit("no successful main build with jar (incoming-jar) — no PR baseline")


# ---------------------------------------------------------------- PR

def pr_paths(records):
    """PR file paths from API (pulls/<n>/files): new path and old path on rename; moving out of player-visible
code/resources is also a visible change."""
    out = []
    for r in records:
        out.append(r["filename"])
        if r.get("previous_filename"):
            out.append(r["previous_filename"])
    return out


def cmd_pr(a):
    """PR with visuals: head CI jar paired against main (scene "100"; --against overrides base); --post adds
"Стенд сцен" status and comment."""
    pr = gh("pr", "view", str(a.number), "-R", REPO, "--json", "headRefOid,url,number", json_out=True)
    head = pr["headRefOid"]
    files = gh("api", "--paginate", f"repos/{REPO}/pulls/{a.number}/files", "--jq", ".[] | {filename, previous_filename}")
    hit = facing.player_facing(pr_paths(json.loads(line) for line in files.splitlines() if line.strip()))
    if not hit and not a.force:
        log(f"PR {a.number} does not change what players see: bench not needed")
        if a.post:
            post_status(head, "success", "Bench not needed: PR does not change what players see", None)
        return 0
    base, version = (a.against, a.against) if a.against else main_base()
    name = f"pr{a.number}-{head[:8]}"
    scenes = a.scenes if a.scenes is not None else GATE_SCENES
    full = "--post requires all packs, scene \"100\" and default window; subsets run without --post"

    def partial(packs, sel, size):
        # Extra scenes (single strike etc.) do not affect verdict: only "100" windows are judged
        has = sel == "all" or set(GATE_SCENES) <= set(sel)
        return packs != list(PACKS) or not has or size != DEFAULT_SIZE

    if a.post and partial(a.packs, scenes, a.size):
        # Merge status only for the full look gate: a pack subset could miss regressions in omitted packs
        raise SystemExit(full)
    out = OUT / name
    if a.rejudge:
        # Pair for this head already captured: rejudge raw data (parser changes need no recapture)
        if not is_pair(out):
            raise SystemExit(f"{out}: no pair for this head — capture without --rejudge")
        info = json.loads((out / "pair.json").read_text())
        ctx = info["context"]
        # Completeness refers to the captured pair, not this command
        if a.post and partial(info["packs"], ctx["scenes"], ctx["size"]):
            raise SystemExit(f"{full} (captured pair: {','.join(info['packs'])}, scenes {ctx['scenes']}, {ctx['size']})")
        code = 0
    else:
        if a.post:
            post_status(head, "pending", f"Bench running: paired against {version}", None)
        code = subprocess.run([str(HERE / "run.sh"), name, f"ci:{head}", "--against", base, "--packs", ",".join(a.packs), "--size", a.size,
                               "--label", f"PR {a.number}", "--against-label", version, "--scenes", ",".join(scenes)]).returncode
    if not is_pair(out) or code not in (0, 1):
        if a.post:
            post_status(head, "error", f"Bench did not capture a pair (code {code})", None)
        return code or 1
    v = judge_pair(out)
    version = v["base"].get("label") or version
    # Report follows the same path (judge_pair), with the same verdict
    subprocess.run(["uv", "run", str(HERE / "report.py"), name])
    log(f"PR {a.number}: {STATE_WORD[v['state']]}; report {out / 'report.md'}")
    if a.post:
        body = (out / "comment.md").read_text() if (out / "comment.md").exists() else "\n".join(v["fails"])
        comment = gh("api", f"repos/{REPO}/issues/{a.number}/comments", "-f", f"body={body}", "--jq", ".html_url").strip()
        if v["state"] == gate.PASS:
            state, desc = "success", f"Frame time at 100 strikes no worse than {version}"
        else:
            state, desc = "failure", f"Worse than {version}: " + v["fails"][0]
        post_status(head, state, desc[:140], comment)
    return 0 if v["pass"] else 1


def release_runs(name):
    """Captured runs of a release check in capture order: <name>, then <name>-2 (failed packs captured again)."""
    return [analyze(OUT / n, write=False) for n in (name, f"{name}-2") if (OUT / n / "meta.json").exists()]


def cmd_release(a):
    """Release candidate against the performance target: its packs and scenes (target.json), a failed pack captured once
more (the second capture decides), target-verdict.json and a table; --post sets the "Цель производительности" status."""
    tg = target.load()
    if a.post and not a.jar.startswith("ci:"):
        raise SystemExit("--post needs ci:<SHA>: the status goes on the commit the jar was built from")
    sha_ = None
    if a.jar.startswith("ci:"):
        sha_ = gh("api", f"repos/{REPO}/commits/{a.jar[3:]}", "--jq", ".sha").strip() if a.post else a.jar[3:]
    name = a.name or f"release-{(sha_ or Path(a.jar).stem)[:12]}"
    # Warm-up first: the session's first strike compiles shaders (scene `first`); the target measures no window there
    packs, scenes = target.packs_of(tg), ["first"] + [s for s in target.scenes_of(tg) if s != "first"]
    if a.post:
        # A stopped unit (TERM) must reach the handler below too: Python's default TERM raises nothing
        signal.signal(signal.SIGTERM, lambda *_: sys.exit(143))
        post_status(sha_, "pending", f"Performance target {tg['version']} running", None, TARGET_STATUS)
    try:
        return release_judge(a, tg, sha_, name, packs, scenes)
    except BaseException as e:
        # Never leave the status pending: a reader would take it for a run in progress
        if a.post:
            post_status(sha_, "error", f"Performance target not judged: {e}"[:140], None, TARGET_STATUS)
        raise


def release_judge(a, tg, sha_, name, packs, scenes):
    if not a.rejudge:
        # Captures left by an earlier run of the same name would decide instead of this one (run.sh exits 1 also when
        # preparation fails, leaving <name> untouched)
        for n in (name, f"{name}-2"):
            shutil.rmtree(OUT / n, ignore_errors=True)
        code = subprocess.run([str(HERE / "run.sh"), name, a.jar, "--packs", ",".join(packs), "--scenes", ",".join(scenes),
                               "--size", DEFAULT_SIZE, "--label", a.label or a.jar]).returncode
        if code not in (0, 1):
            if a.post:
                post_status(sha_, "error", f"Performance target not captured (code {code})", None, TARGET_STATUS)
            return code
        v = target.judge(tg, release_runs(name))
        again = [p for p, pv in v["packs"].items() if pv["state"] == target.FAIL]
        if again:
            log(f"{name}: {', '.join(again)} missed the target, captured once more")
            code = subprocess.run([str(HERE / "run.sh"), f"{name}-2", a.jar, "--packs", ",".join(again), "--scenes", ",".join(scenes),
                                   "--size", DEFAULT_SIZE, "--label", a.label or a.jar]).returncode
            if code not in (0, 1):
                if a.post:
                    post_status(sha_, "error", f"Performance target: second capture failed (code {code})", None, TARGET_STATUS)
                return code
    runs = release_runs(name)
    if not runs:
        raise SystemExit(f"{OUT / name}: nothing captured")
    v = target.judge(tg, runs)
    v["jar"] = runs[0]["jar"]
    out = OUT / name
    (out / "target-verdict.json").write_text(json.dumps(v, indent=1, ensure_ascii=False))
    (out / "target.md").write_text(target.table(v) + "\n")
    log(f"{name}: performance target {tg['version']}: {STATE_WORD[v['state']]}")
    for f in v["fails"]:
        log("  " + f)
    if a.post:
        desc = (f"Holds performance target {tg['version']}" if v["pass"] else "Misses: " + v["fails"][0])
        post_status(sha_, "success" if v["pass"] else "failure", desc, None, TARGET_STATUS)
    return 0 if v["pass"] else 1


def post_status(sha_, state, desc, url, context=STATUS):
    args = ["api", f"repos/{REPO}/statuses/{sha_}", "-f", f"state={state}", "-f", f"context={context}", "-f", f"description={desc[:140]}"]
    if url:
        args += ["-f", f"target_url={url}"]
    gh(*args)


def positive(text):
    n = int(text)
    if n < 1:
        raise argparse.ArgumentTypeError("at least 1")
    return n


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)

    def common(p):
        p.add_argument("--packs", default=",".join(PACKS), type=lambda s: [x for x in s.split(",") if x])
        p.add_argument("--scenes", default=None, type=lambda s: None if s == "all" else s.split(","))
        p.add_argument("--size", default=DEFAULT_SIZE)
        p.add_argument("--label", help="version label in report")

    p = sub.add_parser("prepare"); p.add_argument("jar"); common(p); p.set_defaults(fn=cmd_prepare)
    p = sub.add_parser("play"); p.add_argument("name"); p.add_argument("jar"); p.add_argument("--spec")
    p.add_argument("--against", help="accepted jar: capture A1/B/A2 pair for every pack")
    p.add_argument("--against-label"); p.add_argument("--against-spec")
    p.add_argument("--no-warmup", action="store_true", help="skip GPU warm-up before pair")
    p.add_argument("--tries", type=positive, default=PAIR_TRIES, help="pairs per pack until pass (1 disables repeat, for acceptance)")
    common(p); p.set_defaults(fn=cmd_play)
    p = sub.add_parser("analyze"); p.add_argument("name"); p.set_defaults(fn=cmd_analyze)
    p = sub.add_parser("gate"); p.add_argument("name"); p.set_defaults(fn=cmd_gate)
    p = sub.add_parser("pr"); p.add_argument("number", type=int); p.add_argument("--post", action="store_true")
    p.add_argument("--force", action="store_true")
    p.add_argument("--rejudge", action="store_true", help="do not capture: rejudge the already captured pair for this head")
    p.add_argument("--against", help="baseline instead of main: release (v3.7.0), ci:<branch|SHA> or path")
    common(p); p.set_defaults(fn=cmd_pr)
    p = sub.add_parser("release"); p.add_argument("jar"); p.add_argument("--name"); p.add_argument("--label")
    p.add_argument("--post", action="store_true"); p.add_argument("--rejudge", action="store_true", help="do not capture: judge the captured runs")
    p.set_defaults(fn=cmd_release)
    a = ap.parse_args()
    for pk in getattr(a, "packs", []) or []:
        if pk not in PACKS:
            raise SystemExit(f"no pack {pk}: {', '.join(PACKS)}")
    sys.exit(a.fn(a) or 0)


if __name__ == "__main__":
    main()
