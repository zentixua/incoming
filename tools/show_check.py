#!/usr/bin/env python3
"""Headless check of a raid rig scene's strike commands: a dedicated server (no window, no GPU) on a copy of the rig's
template world runs the scene's datapack and reports what the mod made of it: orders accepted, where each launcher stood,
each projectile's track over the loaded areas, impacts and interceptions, with their seconds after the first launch.

  tools/show_check.py --root R --scene show-shahed [--tree T] [--seconds S]

R is the raid rig root (its template/ is read only: the world is reflinked into R/show-check/<scene>/world, a directory
this tool owns and replaces). T is the source tree whose mod is checked (default this one: build it first); the server is
`./gradlew rigLaunch -PrigRun=runServer` of that tree (rigs.md: Gradle prepares, the server runs from its script),
loopback only, run as a laptop_job.sh job (no GPU). No player is online, so the areas a take's player would hold (its
stations) and the cameras' areas are force-loaded instead; a projectile outside them flies outside the world, as in a
take beyond the player's chunks. Output in R/show-check/<scene>/: facts.json (orders, launchers, tracks summary, impacts,
interceptions, errors), track.csv (second, type, x, y, z every half second), server.log.
"""
import argparse
import csv
import json
import os
import re
import secrets
import shutil
import socket
import struct
import subprocess
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import paths  # noqa: E402

TOOLS = os.path.dirname(os.path.abspath(__file__))
TRACKED = ("drone", "loiter", "cruise_missile", "rocket", "bomber", "bunker_buster", "interceptor", "launcher", "wreck")
WORLD_PARTS = ("region", "entities", "poi", "data", "level.dat", "serverconfig")


class Rcon:
    """Minimal Source RCON client (the vanilla server's protocol)."""

    def __init__(self, port, password):
        self.s = socket.create_connection(("127.0.0.1", port), timeout=30)
        self.n = 0
        if self._send(3, password) is None:
            raise RuntimeError("RCON login refused")

    def _send(self, kind, body):
        self.n += 1
        data = struct.pack("<ii", self.n, kind) + body.encode() + b"\0\0"
        self.s.sendall(struct.pack("<i", len(data)) + data)
        size = struct.unpack("<i", self._read(4))[0]
        rid, _ = struct.unpack("<ii", self._read(8))
        payload = self._read(size - 8)[:-2]
        return None if rid == -1 else payload.decode("utf-8", "replace")

    def _read(self, n):
        out = b""
        while len(out) < n:
            chunk = self.s.recv(n - len(out))
            if not chunk:
                raise ConnectionError("RCON closed")
            out += chunk
        return out

    def cmd(self, c):
        return self._send(2, c)


def free_port():
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]


def chunk_rects(areas):
    """Force-load rectangles (x0, z0, x1, z1) of at most 256 chunks each for the areas [(x, z, radius)]."""
    out = []
    for x, z, r in areas:
        x0, x1, z0, z1 = int(x - r), int(x + r), int(z - r), int(z + r)
        step = 16 * 15  # 15 x 15 chunks = 225 per command
        for a in range(x0, x1 + 1, step):
            for b in range(z0, z1 + 1, step):
                out.append((a, b, min(a + step - 1, x1), min(b + step - 1, z1)))
    return out


def prepare(root, scene, tree, extra_config):
    import raid_rig
    base = os.path.join(root, "show-check")
    d = os.path.join(base, scene)
    srv = os.path.join(base, "srv")
    template = os.path.join(root, "template", "saves", "world")
    if os.path.exists(d):
        shutil.rmtree(d)  # this tool's own copy of the previous check of the scene
    os.makedirs(os.path.join(d, "world"))
    for part in WORLD_PARTS:
        src = os.path.join(template, part)
        if os.path.exists(src):
            subprocess.run(["cp", "-a", "--reflink=auto", src, os.path.join(d, "world", part)], check=True)
    raid_rig.select(scene)
    raid_rig.datapack(os.path.join(d, "world"))
    raid_rig.scene_config(os.path.join(d, "world"), extra_config)
    os.makedirs(srv, exist_ok=True)
    script = os.path.join(tree, "mod", "build", "rig", "show-check.sh")
    subprocess.run([os.path.join(tree, "mod", "gradlew"), "-p", os.path.join(tree, "mod"), "--daemon", "rigLaunch", "-PrigRun=runServer",
                    "-PrigOut=show-check", f"-PserverDir={srv}", "-q", "--console=plain"], check=True, env=raid_rig.java_env())
    port, rport, pw = free_port(), free_port(), secrets.token_hex(12)
    props = {"level-name": os.path.relpath(os.path.join(d, "world"), srv), "server-ip": "127.0.0.1", "server-port": port,
             "online-mode": "false", "enable-rcon": "true", "rcon.port": rport, "rcon.password": pw, "view-distance": 4,
             "simulation-distance": 4, "spawn-protection": 0, "max-tick-time": -1, "enable-query": "false",
             "motd": "show check", "level-type": "minecraft:normal", "sync-chunk-writes": "false"}
    with open(os.path.join(srv, "server.properties"), "w") as f:
        f.write("".join(f"{k}={v}\n" for k, v in props.items()))
    with open(os.path.join(srv, "eula.txt"), "w") as f:
        f.write("eula=true\n")
    subprocess.run([sys.executable, os.path.join(TOOLS, "rig_config.py"), srv], check=True)
    return d, srv, script, rport, pw


def run(a):
    import raid_rig
    d, srv, script, rport, pw = prepare(a.root, a.scene, a.tree, dict(p.split("=", 1) for p in a.config))
    show = raid_rig.SCENE
    log_file = os.path.join(srv, "logs", "latest.log")
    if os.path.exists(log_file):
        os.remove(log_file)
    seconds = a.seconds or raid_rig.check_seconds()
    job = subprocess.Popen([os.path.join(TOOLS, "laptop_job.sh"), f"show-check-{a.scene}", "--", "env", "JAVA_TOOL_OPTIONS=-Xmx6g", script])
    rows, facts = [], {"scene": a.scene, "orders": [], "errors": []}
    try:
        t0 = time.time()
        while not (os.path.exists(log_file) and re.search(r"\]: Done \(", open(log_file, errors="replace").read())):
            if job.poll() is not None or time.time() - t0 > 900:
                sys.exit(f"server did not start: {log_file}")
            time.sleep(2)
        r = Rcon(rport, pw)
        for c in ["gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false",
                  "weather clear", f"time set {raid_rig.DAY}"]:
            r.cmd(c)
        areas = raid_rig.check_areas()
        for x0, z0, x1, z1 in chunk_rects(areas):
            r.cmd(f"forceload add {x0} {z0} {x1} {z1}")
        # force-loading only queues tickets (rigs.md): wait until every area's centre is loaded
        for x, z, _ in areas:
            for _ in range(600):
                if "passed" in (r.cmd(f"execute if loaded {int(x)} 64 {int(z)}") or "").lower():
                    break
                time.sleep(1)
            else:
                facts["errors"].append(f"area at {x:.0f} {z:.0f} never loaded")
        time.sleep(20)  # entities and block entities of the forced chunks
        g0 = int(re.search(r"(\d+)", r.cmd("time query gametime")).group(1))
        r.cmd("function raidrig:start")
        lead = raid_rig.show_lead_ticks()
        end = time.time() + seconds + lead / 20
        while time.time() < end:
            g = int(re.search(r"(\d+)", r.cmd("time query gametime")).group(1))
            s = (g - g0 - lead) / 20
            for kind in TRACKED:
                out = r.cmd(f"execute as @e[type=incoming:{kind}] run data get entity @s Pos") or ""
                for m in re.finditer(r"\[(-?[\d.]+)d, (-?[\d.]+)d, (-?[\d.]+)d\]", out):
                    rows.append((round(s, 2), kind, *(round(float(v), 1) for v in m.groups())))
            time.sleep(0.5)
        r.cmd("stop")
    finally:
        try:
            job.wait(180)
        except subprocess.TimeoutExpired:
            job.terminate()
            job.wait(60)
    shutil.copy2(log_file, os.path.join(d, "server.log"))
    with open(os.path.join(d, "track.csv"), "w", newline="") as f:
        csv.writer(f).writerows([("s", "type", "x", "y", "z")] + rows)
    text = open(log_file, errors="replace").read()
    facts["orders"] = re.findall(r"Incoming/\]: (Strike: .*)", text)
    facts["projectile_lines"] = re.findall(r"Incoming/\]: (Projectiles: .*)", text)
    facts["impact_lines"] = re.findall(r"Incoming/\]: ((?:Impacts|Strike summary|Impact series summary) .*)", text)
    facts["errors"] = [ln for ln in text.splitlines() if re.search(r"/(ERROR)\]", ln) or "Exception" in ln][:40]
    facts["refused"] = re.findall(r"(?:Unknown or incomplete command|Incorrect argument|incoming\.[a-z_.]*error[^\n]*)", text)
    facts["tracks"] = summarize(rows)
    json.dump(facts, open(os.path.join(d, "facts.json"), "w"), indent=1)
    print(json.dumps({k: v for k, v in facts.items() if k != "tracks"}, indent=1))
    for k, v in facts["tracks"].items():
        print(k, v)


def summarize(rows):
    """Per type: first and last sample (second, position) and the lowest point; launchers: where they stood."""
    out = {}
    for s, kind, x, y, z in rows:
        t = out.setdefault(kind, {"first": (s, x, y, z), "last": (s, x, y, z), "samples": 0})
        t["last"] = (s, x, y, z)
        t["samples"] += 1
    return out


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--root", required=True)
    ap.add_argument("--scene", required=True)
    ap.add_argument("--tree", default=paths.ROOT, help="source tree whose mod the server runs (default: this one)")
    ap.add_argument("--seconds", type=float, default=0, help="seconds to watch after the first launch (default: the scene's check time)")
    ap.add_argument("--config", action="append", default=[], metavar="KEY=VALUE", help="extra incoming-server.toml value, repeatable")
    a = ap.parse_args()
    a.root = os.path.abspath(a.root)
    run(a)


if __name__ == "__main__":
    main()
