#!/usr/bin/env python3
"""Mods left out of every game copy launched for frames, takes and clips: they change nothing on screen or in sound
and can block a headless start, or take a device of the computer from its owner. Matched by mod id read from the jar, never by file name; only copies are pruned,
never the player's instance (tools/paths.py MC).

Python: headless_mods.prune(mods_dir) -> removed file names; shell: python3 tools/headless_mods.py <mods dir>...
Add a mod only when verified screen- and sound-neutral and able to block a start (account, update or telemetry
only) or to take a device; when unsure, keep the mod."""
import json
import os
import sys
import tomllib
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import paths  # noqa: E402

# mod id -> why it is left out
EXCLUDED = {
    "essential": "Essential: the update and login prompt blocks a headless start",
    "essential-loader": "Essential loader: the update prompt blocks a headless start",
    "voicechat": "Simple Voice Chat: opens the microphone past alsoft.conf, with disabled=true too, and other programs lose it",
}


def mod_ids(jar):
    """Mod ids a jar declares: NeoForge/Forge mods.toml, or Fabric fabric.mod.json (Sinytra Connector packs)."""
    ids = set()
    try:
        with zipfile.ZipFile(jar) as z:
            for name in ("META-INF/neoforge.mods.toml", "META-INF/mods.toml"):
                if name in z.namelist():
                    data = tomllib.loads(z.read(name).decode("utf-8", "replace"))
                    ids.update(str(m["modId"]) for m in data.get("mods", []) if "modId" in m)
            if "fabric.mod.json" in z.namelist():
                ids.add(str(json.loads(z.read("fabric.mod.json").decode("utf-8", "replace")).get("id", "")))
    except (OSError, zipfile.BadZipFile, tomllib.TOMLDecodeError, ValueError, AttributeError) as e:
        print(f"headless_mods: {os.path.basename(jar)} unreadable, kept ({e})", file=sys.stderr)
    return ids


def prune(mods_dir):
    """Delete excluded mods from a copy's mods/; return the removed file names."""
    if os.path.realpath(mods_dir) == os.path.realpath(paths.MODS):
        raise ValueError(f"{mods_dir} is the player's own mods folder: only copies are pruned")
    removed = []
    for name in sorted(os.listdir(mods_dir)):
        path = os.path.join(mods_dir, name)
        hit = sorted(mod_ids(path) & EXCLUDED.keys()) if name.endswith(".jar") and os.path.isfile(path) else []
        if hit:  # a jar bundling several mods goes whole when any id is excluded
            os.remove(path)
            removed.append(name)
            print(f"headless_mods: left out of the copy: {name} ({EXCLUDED[hit[0]]})")
    return removed


if __name__ == "__main__":
    if len(sys.argv) < 2:
        sys.exit("usage: headless_mods.py <mods dir>...")
    for d in sys.argv[1:]:
        prune(d)
