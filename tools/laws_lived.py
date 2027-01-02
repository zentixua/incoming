#!/usr/bin/env python3
"""Hours of a server that is lived in, with the engine of consequences on (mod/effects/src/lab, world/Lived): what is lost, what is there twice, what never ends, what grows.

  tools/laws_lived.py take                              builds, and puts the classes aside, so that runs go on while the sources change
  tools/laws_lived.py run <name> [--hours 8] [--without] [--way today] [--raid 5000] [--world <folder>] [--keep]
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
        args[1:1] = ["-Xmx2500m", f"-Dlab.lived={ticks}", f"-Dzentix.laws={str(not off and a.way != 'today').lower()}", f"-Dlab.lived.raid={a.raid}"]
        if a.way != "engine":
            args[1:1] = ["-Dlab.lived.mods=true", f"-Dzentix.law={'old' if a.way == 'today' else a.way}"]
        # what Gradle wrote into the file of arguments comes later and would win
        for x in list(args):
            if x.startswith("@") and "VmArgs" in x:
                own = at / "vm.txt"
                own.write_text("\n".join(l for l in pathlib.Path(x[1:]).read_text().splitlines() if not l.startswith(("-Dlab.lived", "-Dzentix.laws="))))
                args[args.index(x)] = "@" + str(own)
        began, size = time.time(), log.stat().st_size if log.exists() else 0
        with open(log, "ab") as out:
            p = subprocess.Popen(args, cwd=at, pass_fds=[lock.fileno()], stdout=out, stderr=subprocess.STDOUT)
            while (code := p.poll()) is None:
                time.sleep(2)
                # the game alone may never end its stop (ChunkMap.processUnloads spins on a chunk that is half made): then it is a cut
                if time.time() - log.stat().st_mtime > 90 and b"Saving worlds" in log.read_bytes()[-3000:]:
                    say(f"{a.name}: the game's own stop does not end, so it is cut")
                    p.kill()
        with open(log, "rb") as f:
            f.seek(size)
            new = f.read().decode(errors="replace")
        if "LIVED over" in new or (at / "stop").exists():
            break
        if "LIVED life" not in new or code not in (0, 137, -9):
            failed += 1
            say(f"{a.name}: a life ended with {code} after {time.time() - began:.0f} s")
            if failed > 2:
                break
    return judge(at)


def judge(at):
    """What is wrong, by name. What a life without the engine has left may lack what flew, and nothing may be there twice."""
    text = (at / "all.log").read_text(errors="replace")
    bad = []
    kinds = collections.defaultdict(lambda: collections.defaultdict(list))
    n = collections.Counter()
    for m in re.finditer(r"LIVED judge (plot=\d+ kind=(\d) dim=(\S+) life=(\d+) touched=(\w+) without=(\w+) cut=(\w+)(?: raid=(\w+))? tokens=(\d+)) wrong=\[(.*?)\] more=\[(.*?)\] left=(\d+) of (\d+) stands=(\d+) blocks=(.*)", text):
        what, kind, dim, life, touched, without, cut, raid, tokens, wrong, more, left, built, stands, blocks = m.groups()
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
        # what a player has built there and what he had of the same kind is no doubling
        if more:
            bad.append(f"blocks: {what}: {more}")
        if touched == without == (raid or "false") == "false":
            kinds[kind][cut == "true"].append((int(stands), int(left), int(built)))
    for k, c in sorted(kinds.items()):
        for cut, l in sorted(c.items()):
            stood, left = sorted(x[0] for x in l), sorted(x[1] for x in l)
            print(f"kind {k}{', over an end' if cut else ''}: {len(l)} houses of {l[0][2]} blocks; in place {stood[0]} to {stood[-1]}, middle {stood[len(l) // 2]}; there at all {left[0]} to {left[-1]}, middle {left[len(l) // 2]}")
    took = collections.defaultdict(list)
    for k, t in re.findall(r"LIVED answer kind=(\d) after \d+ ticks, (\d+) ms", text):
        took[k].append(int(t))
    for k, l in sorted(took.items()):
        l.sort()
        print(f"kind {k} answers {l[len(l) // 2]} ms after the flash in the middle, {l[len(l) * 9 // 10]} in nine of ten, {l[-1]} at most ({len(l)} times; asked: 500)")
    for m in re.finditer(r"LIVED (stuck: .{0,300}|the sum does not close.*)", text):
        bad.append(m.group(1))
    errors = collections.Counter(re.sub(r"[-\d]+", "#", m.group(1))[:220] for m in re.finditer(r"/(?:ERROR|FATAL)\] \[[^\]]*\]: (.*)", text))
    bad += [f"error x{c}: {e}" for e, c in errors.most_common(12)]
    for m in list(re.finditer(r"LIVED stat (.*)", text))[-1:]:
        print("last:", m.group(1))
    print(f"{n['houses']} houses ({n['cut']} over an end of the process, {n['touched']} touched meanwhile, {n['without']} played without the engine), {n['tokens']} kinds of things, "
          f"{text.count('LIVED life')} lives")
    for b in bad[:40]:
        print("WRONG", b)
    print("wrong:", len(bad))
    return 1 if bad or not n["houses"] else 0


p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
s = p.add_subparsers(dest="what", required=True)
s.add_parser("take")
r = s.add_parser("run")
r.add_argument("name")
r.add_argument("--hours", type=float, default=8)
r.add_argument("--seed", type=int, default=20270102)
r.add_argument("--without", action="store_true")
r.add_argument("--way", default="engine", help="engine: charges are given to it; today, new, core: bursts go off as those of the mods do, by that value of -Dzentix.law")
r.add_argument("--raid", type=int, default=0, help="the first house of a life, and now and then another, has so many blocks of TNT beside it")
r.add_argument("--world", help="begins with a copy of this world: most of the first minutes are land being made")
r.add_argument("--keep", action="store_true")
s.add_parser("judge").add_argument("name")
a = p.parse_args()
if a.what == "take":
    take()
else:
    sys.exit(run(a) if a.what == "run" else judge(RUNS / a.name))
