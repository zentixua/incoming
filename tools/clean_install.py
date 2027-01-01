#!/usr/bin/env python3
"""Smoke-test the built jar in fresh production NeoForge directories, without optional mods.

Server: python3 tools/clean_install.py mod/build/libs/incoming-<version>.jar
Server + client: the same command with --client, in the cloud (software rendering only).
With the mods of the world's explosions and fires: --beside <jar> <jar>, then two clients, and what the two mods change
is done before them. The last of them carries the libraries one version newer than Incoming's: the loader must take
those for all. --sodium, with --client: the client has the Sodium the mod is made for beside it, and none of our hooks into
it may be refused. --world-of <released jar>: the world is first made and struck with that Incoming alone.
All files and logs are retained under mod/run/clean-install-*. No launcher instance is read.
"""
import argparse
import io
import json
import os
from pathlib import Path
import re
import shutil
import signal
import socket
import subprocess
import tempfile
import time
import zipfile
from urllib.request import urlopen

from release_checks import ROOT, check_jar, open_contents, properties


def wait_for(process, log, pattern, timeout, other=None):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if process.poll() is not None:
            raise RuntimeError(f"Process exited with {process.returncode} before {pattern}; see {log}")
        if other is not None and other.poll() is not None:
            raise RuntimeError(f"Client exited with {other.returncode}; see the client's log beside {log.parent.parent}")
        if log.exists() and re.search(pattern, log.read_text(errors="replace")):
            return
        time.sleep(1)
    raise RuntimeError(f"Timed out waiting for {pattern}; see {log}")


def terminate(process):
    if process is not None:
        try:
            os.killpg(process.pid, signal.SIGTERM)
            process.wait(timeout=20)
        except ProcessLookupError:
            pass
        except subprocess.TimeoutExpired:
            os.killpg(process.pid, signal.SIGKILL)
            process.wait(timeout=10)


def software():
    cloud = os.environ.get("GITHUB_ACTIONS") == "true" or os.environ.get("CLAUDE_CODE_REMOTE") == "true"
    return cloud and os.environ.get("LIBGL_ALWAYS_SOFTWARE") == "true"


def make_server(work, neo, java):
    server = work / "server"
    server.mkdir()
    url = f"https://maven.neoforged.net/releases/net/neoforged/neoforge/{neo}/neoforge-{neo}-installer.jar"
    installer = work / "installer.jar"
    with urlopen(url, timeout=60) as response, installer.open("wb") as output:
        shutil.copyfileobj(response, output)
    with (work / "installer.log").open("w") as log:
        subprocess.run([java, "-jar", str(installer), "--installServer"], cwd=server,
                       stdout=log, stderr=subprocess.STDOUT, check=True, timeout=600)
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        port = sock.getsockname()[1]
    (server / "eula.txt").write_text("eula=true\n")
    (server / "user_jvm_args.txt").write_text("-Xms512m\n-Xmx3G\n-XX:ActiveProcessorCount=2\n")
    (server / "server.properties").write_text(
        f"server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nview-distance=2\n"
        "simulation-distance=2\nlevel-type=minecraft:flat\ngenerate-structures=false\n"
        "spawn-protection=0\ngenerator-settings=" + json.dumps({"biome": "minecraft:plains", "layers": [
            {"height": 1, "block": "minecraft:bedrock"}, {"height": 2, "block": "minecraft:dirt"},
            {"height": 1, "block": "minecraft:grass_block"}]}) + "\n")
    config = server / "config"
    config.mkdir(exist_ok=True)
    (config / "neoforge-server.toml").write_text("advertiseDedicatedServerToLan=false\n")
    return server, port


def install(jars, game):
    mods = game / "mods"
    shutil.rmtree(mods, ignore_errors=True)
    mods.mkdir(parents=True)
    for jar in jars:
        shutil.copy2(jar, mods / jar.name)


def rewrite(data, change):
    """A copy of this jar, every entry passed through change(name, bytes), which gives its new name and bytes."""
    out = io.BytesIO()
    with zipfile.ZipFile(io.BytesIO(data)) as old, zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as new:
        for name in old.namelist():
            new.writestr(*change(name, old.read(name)))
    return out.getvalue()


def with_newer_libraries(jar, version, into):
    """This mod as a later release would carry it: the same libraries, the last number of their version one higher."""
    major, minor, patch = version.split(".")
    later = f"{major}.{minor}.{int(patch) + 1}"

    def library(name, data):
        if name == "META-INF/neoforge.mods.toml":
            changed = data.replace(f'version = "{version}"'.encode(), f'version = "{later}"'.encode(), 1)
            if changed == data:
                raise ValueError(f"No version {version} in {name}")
            return name, changed
        return name, data

    def mod(name, data):
        if name == "META-INF/jarjar/metadata.json":
            listed = json.loads(data)
            for entry in listed["jars"]:
                if entry["identifier"]["group"] == "ua.zentix":
                    entry["version"] = {"range": f"[{later},)", "artifactVersion": later}
                    entry["path"] = entry["path"].replace(version, later)
            return name, json.dumps(listed)
        if name.startswith("META-INF/jarjar/ua.zentix.") and name.endswith(".jar"):
            return name.replace(version, later), rewrite(data, library)
        return name, data

    into.mkdir()
    newer = into / jar.name
    newer.write_bytes(rewrite(jar.read_bytes(), mod))
    return newer, later


class Server:
    """A production server with these jars; its console takes commands."""

    def __init__(self, work, server, jars, env, name="server"):
        install(jars, server)
        self.log = server / "logs/latest.log"
        self.log.unlink(missing_ok=True)
        with (work / f"{name}.log").open("w") as log:
            self.process = subprocess.Popen(["bash", "run.sh", "nogui"], cwd=server, stdin=subprocess.PIPE,
                                            stdout=log, stderr=subprocess.STDOUT, text=True, env=env, start_new_session=True)

    def ready(self):
        self.wait(r'Done \([0-9.,]+s\)!', 240)

    def wait(self, pattern, timeout, client=None):
        wait_for(self.process, self.log, pattern, timeout, client)

    def say(self, *commands):
        for command in commands:
            self.process.stdin.write(command + "\n")
        self.process.stdin.flush()

    def until(self, condition, said, timeout):
        """Asks the game until `execute if <condition>` holds."""
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            if self.process.poll() is not None:
                raise RuntimeError(f"Server exited before: {said}; see {self.log}")
            self.say(f"execute if {condition} run say {said}")
            time.sleep(1)
            if f"[Server] {said}" in self.log.read_text(errors="replace"):
                return
        raise RuntimeError(f"Never so: {said}; see {self.log}")

    def stop(self):
        self.say("stop")
        if self.process.wait(timeout=60) != 0:
            raise RuntimeError("Production server failed during shutdown")


def pinned_sodium(work, version):
    """The Sodium of gradle.properties, as the build takes it."""
    jar = work / f"sodium-{version}.jar"
    with urlopen(f"https://api.modrinth.com/maven/maven/modrinth/sodium/{version}/sodium-{version}.jar", timeout=60) as got:
        jar.write_bytes(got.read())
    return jar


def hooks_are_on(log):
    """Hooks that do not fit turn themselves off with one line (base/api/Hooks): from the built jar that would take the ruins built ahead from everybody."""
    text = log.read_text(errors="replace")
    if not re.search(r"\bsodium\b", text, re.IGNORECASE):
        raise RuntimeError(f"No Sodium in the client; see {log}")
    if off := re.search(r".*is not one these hooks were made for.*", text):
        raise RuntimeError(f"Our hooks are off with the Sodium they are made for: {off[0]}")


def start_client(work, name, jars, port, neo, java, server="127.0.0.1"):
    """PortableMC installs the production loader and libraries; it adds no test mods or dev classpath."""
    client = work / name
    install(jars, client)
    # The first-run accessibility screen otherwise blocks Quick Play before it connects.
    (client / "options.txt").write_text("onboardAccessibility:false\nskipMultiplayerWarning:true\npauseOnLostFocus:false\nrenderDistance:4\n")
    command = ["xvfb-run", "-a", "uv", "run", "--with", "portablemc[certifi]==4.4.1", "python", str(ROOT / "tools/portablemc_run.py"),
               "--main-dir", str(work / "launcher"), "--work-dir", str(client), "start",
               "--jvm", java, "--jvm-args=-Xms512m -Xmx3G -XX:ActiveProcessorCount=2",
               "--username", name, "--resolution", "640x480", "--server", server,
               "--server-port", str(port), f"neoforge:{neo}"]
    with (work / f"{name}.log").open("w") as log:
        return subprocess.Popen(command, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)


# the flat world of make_server: bedrock at -64, grass at -61, feet at -60
def old_world(server):
    """What Incoming leaves in a world: a struck place, a launcher, saved data."""
    server.say("forceload add -64 -64 64 64", "setblock 6 -60 -20 incoming:fixed_launcher",
               "fill 20 -60 20 26 -56 26 minecraft:oak_planks hollow", "incoming salvo missile 2 0 at 23 -60 23 from -60 -60")
    server.until("block 23 -56 23 minecraft:air", "the old Incoming has struck", 120)
    time.sleep(5)


def two_mods(server, clients):
    """TNT goes off by the world's laws in a house, a fire takes wool by ours; the clients see it and stay."""
    server.say("forceload add -64 -64 64 64", "gamerule doFireTick true",
               "fill -20 -60 20 -14 -56 26 minecraft:oak_planks hollow", "summon minecraft:tnt -17 -59 23 {fuse:40}",
               "fill -20 -60 -20 -16 -57 -16 minecraft:white_wool", "setblock -18 -56 -18 minecraft:fire",
               "tp @a -6 -60 0 90 0")
    server.until("block -17 -60 23 minecraft:air", "the charge broke the floor", 60)
    # ours burns the top of the pile away; wool, because boards may stay as char
    server.until("block -18 -57 -18 minecraft:air", "the wool has burnt", 180)
    for client in clients:
        if client.poll() is not None:
            raise RuntimeError(f"Client exited with {client.returncode}")
    server.until("entity One", "One is here", 10)
    server.until("entity Two", "Two is here", 10)


def smoke(jar, client=False, beside=(), world_of=None, sodium=False):
    if sodium and not client:
        raise ValueError("--sodium is a check of the client: add --client")
    if client and not software():
        raise ValueError("Client smoke runs only in the cloud with LIBGL_ALWAYS_SOFTWARE=true")
    props = properties()
    check_jar(jar, props["mod_version"])
    for other in beside:
        with zipfile.ZipFile(other) as opened:
            open_contents(opened)
    java = str(Path(os.environ["JAVA_HOME"]) / "bin/java") if os.environ.get("JAVA_HOME") else "java"
    launch_env = os.environ.copy()
    if Path(java).is_absolute():
        launch_env["PATH"] = str(Path(java).parent) + os.pathsep + launch_env.get("PATH", "")
    run = ROOT / "mod/run"
    run.mkdir(exist_ok=True)
    work = Path(tempfile.mkdtemp(prefix="clean-install-", dir=run))
    print(f"Clean installation logs: {work}", flush=True)
    neo = props["neo_version"]
    directory, port = make_server(work, neo, java)
    jars, later = [jar, *beside], None
    if beside:
        jars[-1], later = with_newer_libraries(jars[-1], props["libraries_version"], work / "newer")
    server, clients = None, []
    try:
        if world_of:
            server = Server(work, directory, [world_of], launch_env, "server-before")
            server.ready()
            old_world(server)
            server.stop()
            shutil.copy2(server.log, work / "game-before.log")
            print(f"World made by {world_of.name}", flush=True)
        server = Server(work, directory, jars, launch_env)
        server.ready()
        print("Clean production server: ready", flush=True)
        if later:
            listed = (directory / "logs/debug.log").read_text(errors="replace")
            for library in ("zentix_effects", "zentix_matter"):
                if not re.search(rf"\s{re.escape(later)} \({library}\)", listed):
                    raise RuntimeError(f"{library} {later} of {jars[-1].name} was not the one loaded")
            print(f"Libraries of two versions: {later} loaded for all", flush=True)
        if world_of:
            server.until("block 6 -60 -20 incoming:fixed_launcher", "the launcher of the old world stands", 30)
            server.until("block 23 -56 23 minecraft:air", "its struck house is as it was", 10)
            print("Old world: opened", flush=True)
        if client:
            theirs = [*jars, pinned_sodium(work, props["sodium_version"])] if sodium else jars
            for name in ("One", "Two") if beside else ("SmokeTest",):
                print(f"Preparing and starting the clean production client {name}", flush=True)
                clients.append(start_client(work, name, theirs, port, neo, java))
                server.wait(rf"{name} joined the game", 600, clients[-1])
            print("Clean production client: joined the clean server " + ("with Sodium" if sodium else "without optional mods"), flush=True)
            if sodium:
                hooks_are_on(work / "SmokeTest" / "logs/latest.log" if not beside else work / "One" / "logs/latest.log")
                print("Hooks into Sodium: none refused", flush=True)
            if beside:
                two_mods(server, clients)
                print("The world's explosions and fires: PASS before two clients", flush=True)
            while clients:
                terminate(clients.pop())
        server.stop()
        print(f"Clean production server: PASS (startup and clean shutdown, only {', '.join(j.name for j in jars)})", flush=True)
    finally:
        for process in clients:
            terminate(process)
        terminate(server and server.process)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path)
    parser.add_argument("--client", action="store_true")
    parser.add_argument("--beside", type=Path, nargs="+", default=[])
    parser.add_argument("--world-of", type=Path)
    parser.add_argument("--sodium", action="store_true")
    args = parser.parse_args()
    smoke(args.jar.resolve(), args.client, [jar.resolve() for jar in args.beside], args.world_of and args.world_of.resolve(), args.sodium)
