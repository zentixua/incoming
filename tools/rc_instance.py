#!/usr/bin/env python3
"""A release candidate for the host goes into its own Prism instance, never into his playing one.

    python3 tools/rc_instance.py <incoming-<version>.jar>    create or refresh instance Open-Skies-RC with this jar
    python3 tools/rc_instance.py --check                       the playing instance still updates itself from the pack

The playing instance (tools/paths.py MC) keeps its pack auto-update (packwiz-installer pre-launch command): this tool
reads it and never writes there. The test instance is a copy of its settings, keys, servers, shader packs and mods
(no worlds, logs, LOD caches or pack state) with the candidate jar; its pre-launch command runs rc-guard, which stops
the launch once the friends' pack carries the candidate's version or a later one, so a test build is never played after
its release. Prism shows the new instance after its next start or a refresh of the instance list.
"""
import argparse
import configparser
import datetime
import io
import os
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import paths  # noqa: E402

TEST_INSTANCE = "Open-Skies-RC"
GUARD_SRC = Path(paths.ROOT) / "tools" / "rc_guard" / "RcGuard.java"
GUARD_JAR = "rc-guard.jar"
# Not copied into the test instance: worlds (a candidate must not write the host's saves), logs, recordings, LOD and map
# caches (large, rebuilt), and packwiz-installer state (the test instance has no pack auto-update)
SKIP = {"saves", "logs", "crash-reports", "screenshots", "flashback", "replay_recordings", "incoming-backup", ".voxy",
        "voxy", "Distant_Horizons_server_data", ".cache", "packwiz.json", "XaeroWorldMap", "XaeroWaypoints",
        "journeymap", "debug", "downloads"}


def playing_instance():
    return Path(paths.MC).resolve().parent


def auto_updates(instance):
    """The instance's pre-launch command runs packwiz-installer (its pack auto-update)."""
    cfg = instance / "instance.cfg"
    return cfg.is_file() and re.search(r"(?m)^PreLaunchCommand=.*packwiz-installer", cfg.read_text(errors="replace")) is not None


def jar_version(jar):
    with zipfile.ZipFile(jar) as z:
        toml = z.read("META-INF/neoforge.mods.toml").decode()
    m = re.search(r'(?ms)modId\s*=\s*"incoming".*?^version\s*=\s*"([^"]+)"', toml)
    if not m:
        raise SystemExit(f"{jar}: no Incoming version in neoforge.mods.toml")
    return m.group(1)


def ini_value(s):
    """An instance.cfg value as Prism writes it (QSettings INI): backslash-escape \\ and "."""
    return s.replace("\\", "\\\\").replace('"', '\\"')


def write_cfg(src, dst, version):
    """Copy instance.cfg line by line (Prism's own format), with the test name and the guard as pre-launch command."""
    lines = src.read_text(errors="replace").splitlines() if src.is_file() else ["[General]"]
    keep = [l for l in lines if not re.match(r"(name|PreLaunchCommand|OverrideCommands|notes)=", l)]
    if not any(l.strip() == "[General]" for l in keep):
        keep.insert(0, "[General]")
    at = next(i for i, l in enumerate(keep) if l.strip() == "[General]") + 1
    keep[at:at] = [
        f"name={ini_value(f'Open Skies RC {version} (test)')}",
        f"notes={ini_value('Test build of Incoming ' + version + '. Stops by itself once the pack has this version: then play Open Skies.')}",
        "OverrideCommands=true",
        f"PreLaunchCommand={ini_value(chr(34) + '$INST_JAVA' + chr(34) + f' -jar {GUARD_JAR} {version}')}",
    ]
    dst.write_text("\n".join(keep) + "\n")


def build_guard(out, javac=None):
    javac = javac or next((str(p) for p in (Path(paths.JAVA) / "bin" / "javac",) if p.exists()), None) or shutil.which("javac")
    if not javac:
        raise SystemExit("javac not found (JDK 21: tools/paths.py JAVA)")
    with tempfile.TemporaryDirectory() as tmp:
        subprocess.run([javac, "--release", "17", "-d", tmp, str(GUARD_SRC)], check=True)
        buf = io.BytesIO()
        with zipfile.ZipFile(buf, "w") as z:
            z.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\nMain-Class: RcGuard\n")
            for f in Path(tmp).glob("*.class"):
                z.write(f, f.name)
        out.write_bytes(buf.getvalue())


def make(jar, prism_instances=None, main=None, name=TEST_INSTANCE, javac=None):
    jar = Path(jar).resolve()
    if not re.fullmatch(r"incoming-.+\.jar", jar.name) or not jar.is_file():
        raise SystemExit(f"{jar}: an incoming-<version>.jar is needed")
    main = Path(main or playing_instance()).resolve()
    target = (Path(prism_instances) if prism_instances else main.parent) / name
    if target.resolve() == main:
        raise SystemExit(f"{target} is the playing instance: a candidate never goes there")
    version = jar_version(jar)
    mc_src, mc = main / "minecraft", target / "minecraft"
    fresh = not target.exists()
    if fresh:
        mc.mkdir(parents=True)
        for f in ("mmc-pack.json", "icon.png"):
            if (main / f).is_file():
                shutil.copy2(main / f, target / f)
        if (main / "patches").is_dir():
            shutil.copytree(main / "patches", target / "patches")
        if mc_src.is_dir():
            for entry in mc_src.iterdir():
                if entry.name in SKIP:
                    continue
                if entry.is_dir():
                    shutil.copytree(entry, mc / entry.name, symlinks=True)
                else:
                    shutil.copy2(entry, mc / entry.name)
    write_cfg(main / "instance.cfg", target / "instance.cfg", version)
    mods = mc / "mods"
    mods.mkdir(parents=True, exist_ok=True)
    aside = mc / "incoming-backup" / datetime.datetime.now().strftime("%Y-%m-%d_%H%M%S")
    for old in list(mods.glob("incoming-*.jar")) + list(mods.glob("airstrike-*.jar")):
        aside.mkdir(parents=True, exist_ok=True)
        shutil.move(str(old), aside / old.name)
    shutil.copy2(jar, mods / jar.name)
    build_guard(mc / GUARD_JAR, javac)
    if not auto_updates(main):
        print(f"warning: the playing instance {main.name} has no pack auto-update; restoring it takes the host's word",
              file=sys.stderr)
    print(f"{'created' if fresh else 'refreshed'} {target.name}: Incoming {version} ({jar.name}); "
          f"the playing instance {main.name} untouched")
    return target


def main():
    ap = argparse.ArgumentParser(description=(__doc__ or "").splitlines()[0])
    ap.add_argument("jar", nargs="?")
    ap.add_argument("--check", action="store_true", help="exit 1 unless the playing instance updates from the pack")
    a = ap.parse_args()
    if a.check:
        ok = auto_updates(playing_instance())
        print(f"{playing_instance().name}: pack auto-update {'on' if ok else 'OFF'}")
        sys.exit(0 if ok else 1)
    if not a.jar:
        ap.error("a jar or --check")
    make(a.jar)


if __name__ == "__main__":
    main()
