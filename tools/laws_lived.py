#!/usr/bin/env python3
"""Hours of a server that is lived in, with the engine of consequences on (mod/effects/src/lab, world/Lived): what is lost, what is there twice, what never ends, what grows.

  tools/laws_lived.py take                              builds, and puts the classes aside, so that runs go on while the sources change
  tools/laws_lived.py run <name> [--hours 8] [--without] [--world <folder>] [--keep]
                                                        one world, life after life, each ended by a stop or a cut; several names may run at once (some 2.5 GB each)
  tools/laws_lived.py judge <name>                      the verdict on what it has logged so far

An hour is an hour of the server's time, 72,000 ticks: while nothing is under way they go by as fast as they can. --without: now and then a life without the engine. --keep: the world of the last run goes on.
Everything lands in mod/effects/run/lived/<name>: all.log, world. Ends with 1 if anything is wrong.
"""
import argparse
import collections
import fcntl
import os
import pathlib
import random
import re
import shutil
import subprocess
import sys
import time

MOD = pathlib.Path(__file__).resolve().parent.parent / "mod"
RUNS = MOD / "effects/run/lived"
PROPERTIES = """level-seed={seed}
spawn-monsters=false
spawn-animals=false
max-tick-time=-1
server-port=0
online-mode=false
view-distance=10
simulation-distance=8
"""


def prepare(at, seed):
    at.mkdir(parents=True, exist_ok=True)
    (at / "eula.txt").write_text("eula=true\n")
    (at / "server.properties").write_text(PROPERTIES.format(seed=seed))


def take():
    """The start as Gradle makes it, with every folder of ours in it copied: a run reads its classes as it goes, and compiling beside it would spoil it."""
    first = RUNS / "first"
    shutil.rmtree(first, ignore_errors=True)
    prepare(first, 1)
    env = dict(os.environ, LAB_LIVED="1", LAB_DIR=str(first))
    g = subprocess.Popen(["./gradlew", "--daemon", "-q", ":effects:runPartsCut"], cwd=MOD, env=env, stdout=open(first / "gradle.log", "wb"), stderr=subprocess.STDOUT)
    found = None
    while found is None:
        if g.poll() is not None:
            sys.exit("Gradle ended before the server began: " + str(first / "gradle.log"))
        for p in pathlib.Path("/proc").glob("[0-9]*"):
            try:
                if os.readlink(p / "cwd") == str(first):
                    line = (p / "cmdline").read_bytes().decode().split("\0")[:-1]
                    if any("BootstrapLauncher" in a or "devlaunch" in a for a in line):
                        found = line
            except OSError:
                pass
        time.sleep(.2)
    g.wait()
    line = found
    # whoever runs still reads the ones before
    for old in sorted(RUNS.glob("taken-*"))[:-3]:
        shutil.rmtree(old)
    TAKEN = RUNS / f"taken-{int(time.time())}"
    for project in [".", "laws", "effects", "matter", "sandbox"]:
        for part in ["classes", "resources", "moddev"]:
            if (MOD / project / "build" / part).exists():
                shutil.copytree(MOD / project / "build" / part, TAKEN / project / "build" / part, copy_function=os.link if part == "moddev" else shutil.copy2)
    moved = lambda s: s.replace(str(MOD) + "/", str(TAKEN) + "/")
    for f in (TAKEN / "effects/build/moddev").glob("partsCut*"):
        text = f.read_text()
        f.unlink()
        f.write_text(moved(text))
    (TAKEN / "line").write_text("\0".join(moved(a) for a in line))
    say("taken: " + subprocess.run(["git", "describe", "--always", "--dirty"], cwd=MOD, capture_output=True, text=True).stdout.strip())


def say(t):
    print(time.strftime("%H:%M:%S"), t, flush=True)


def run(a):
    at = RUNS / a.name
    RUNS.mkdir(parents=True, exist_ok=True)
    lock = open(RUNS / (a.name + ".lock"), "w")
    fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)  # a world somebody runs is not to be swept away
    if not a.keep:
        shutil.rmtree(at, ignore_errors=True)
    prepare(at, a.seed)
    if a.world:
        shutil.copytree(a.world, at / "world", dirs_exist_ok=True)
    TAKEN = max(RUNS.glob("taken-*"), default=None) or sys.exit("nothing is taken yet")
    ticks = int(a.hours * 72000)
    log = at / "all.log"
    line = (TAKEN / "line").read_text().split("\0")
    chance = random.Random(a.seed)
    failed = 0
    while True:
        off = a.without and chance.randrange(7) == 0 and (at / "lived.txt").exists()
        args = [x for x in line if not x.startswith("-Xm")]
        args[1:1] = ["-Xmx2500m", f"-Dlab.lived={ticks}", f"-Dzentix.laws={str(not off).lower()}"]
        # what Gradle wrote into the file of arguments comes later and would win
        for x in list(args):
            if x.startswith("@") and "VmArgs" in x:
                own = at / "vm.txt"
                own.write_text("\n".join(l for l in pathlib.Path(x[1:]).read_text().splitlines() if not l.startswith(("-Dlab.lived", "-Dzentix.laws="))))
                args[args.index(x)] = "@" + str(own)
        began, size = time.time(), log.stat().st_size if log.exists() else 0
        with open(log, "ab") as out:
            code = subprocess.run(args, cwd=at, pass_fds=[lock.fileno()], stdout=out, stderr=subprocess.STDOUT).returncode
        with open(log, "rb") as f:
            f.seek(size)
            new = f.read().decode(errors="replace")
        if "LIVED over" in new or (at / "stop").exists():
            break
        if "LIVED life" not in new or code not in (0, 137):
            failed += 1
            say(f"{a.name}: a life ended with {code} after {time.time() - began:.0f} s")
            if failed > 2:
                break
    return judge(at)


def judge(at):
    """What is wrong, by name. What a life without the engine has left may lack what flew, and nothing may be there twice."""
    text = (at / "all.log").read_text(errors="replace")
    bad = []
    kinds = collections.defaultdict(collections.Counter)
    n = collections.Counter()
    for m in re.finditer(r"LIVED judge (plot=\d+ kind=(\d) dim=(\S+) life=(\d+) touched=(\w+) without=(\w+) cut=(\w+) tokens=(\d+)) wrong=\[(.*?)\] stands=(\d+) (\w+) blocks=(.*)", text):
        what, kind, dim, life, touched, without, cut, tokens, wrong, stands, mark, blocks = m.groups()
        n["houses"] += 1
        n["tokens"] += int(tokens)
        n["cut"] += cut == "true"
        n["touched"] += touched == "true"
        n["without"] += without == "true"
        w = [x for x in wrong.split(", ") if x]
        if without == "true":
            w = [x for x in w if int(x.split("x")[1]) > 5]
        if w:
            bad.append(f"things: {what}: {w}")
        if touched == "false" and without == "false":
            kinds[kind][(stands, mark)] += 1
    for k, c in sorted(kinds.items()):
        most = c.most_common(1)[0]
        print(f"kind {k}: {sum(c.values())} houses, {most[1]} stand alike with {most[0][0]} blocks" + "".join(f"; {v} with {s}" for (s, _), v in c.most_common()[1:8]))
        n["unlike"] += sum(c.values()) - most[1]
    for m in re.finditer(r"LIVED (stuck: .{0,300}|the sum does not close.*)", text):
        bad.append(m.group(1))
    errors = collections.Counter(re.sub(r"[-\d]+", "#", m.group(1))[:220] for m in re.finditer(r"/(?:ERROR|FATAL)\] \[[^\]]*\]: (.*)", text))
    bad += [f"error x{c}: {e}" for e, c in errors.most_common(12)]
    for m in list(re.finditer(r"LIVED stat (.*)", text))[-1:]:
        print("last:", m.group(1))
    print(f"{n['houses']} houses ({n['cut']} over an end of the process, {n['touched']} touched meanwhile, {n['without']} played without the engine), {n['tokens']} kinds of things, {n['unlike']} houses unlike the rest, "
          f"{text.count('LIVED life')} lives")
    for b in bad[:40]:
        print("WRONG", b)
    print("wrong:", len(bad))
    return 1 if bad or n["unlike"] or not n["houses"] else 0


p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
s = p.add_subparsers(dest="what", required=True)
s.add_parser("take")
r = s.add_parser("run")
r.add_argument("name")
r.add_argument("--hours", type=float, default=8)
r.add_argument("--seed", type=int, default=20270102)
r.add_argument("--without", action="store_true")
r.add_argument("--world", help="begins with a copy of this world: most of the first minutes are land being made")
r.add_argument("--keep", action="store_true")
s.add_parser("judge").add_argument("name")
a = p.parse_args()
if a.what == "take":
    take()
else:
    sys.exit(run(a) if a.what == "run" else judge(RUNS / a.name))
