#!/usr/bin/env python3
"""Release preflight, store configuration and production jar checks (no game launch)."""
import argparse
import io
import json
import os
from pathlib import Path
import re
import struct
import subprocess
import tomllib
import zipfile


ROOT = Path(__file__).resolve().parents[1]
SEMVER = re.compile(r"(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)"
                    r"(?:-(?P<pre>[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?"
                    r"(?:\+[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?")


def valid_version(version):
    match = SEMVER.fullmatch(version)
    return bool(match and all(not (part.isdigit() and len(part) > 1 and part.startswith("0"))
                              for part in (match["pre"] or "").split(".")))


def properties(root=ROOT):
    return dict(line.split("=", 1) for line in (root / "mod/gradle.properties").read_text().splitlines()
                if "=" in line and not line.lstrip().startswith("#"))


def constants(data):
    """Members a class file refers to ("java/lang/System.exit") and its texts, from its constant pool."""
    pool, at, index, count = {}, 10, 1, struct.unpack_from(">H", data, 8)[0]
    sizes = {3: 5, 4: 5, 5: 9, 6: 9, 7: 3, 8: 3, 9: 5, 10: 5, 11: 5, 12: 5, 15: 4, 16: 3, 17: 5, 18: 5, 19: 3, 20: 3}
    while index < count:
        tag = data[at]
        if tag == 1:
            size = struct.unpack_from(">H", data, at + 1)[0]
            pool[index] = tag, data[at + 3:at + 3 + size].decode("utf-8", "replace")
            at += 3 + size
        else:
            if tag not in sizes:
                raise ValueError(f"Not a class file: constant of kind {tag}")
            pool[index] = (tag, *struct.unpack_from(">HH" if sizes[tag] == 5 else ">H", data, at + 1))
            at += sizes[tag]
        index += 2 if tag in (5, 6) else 1  # a long or a double takes two places
    members = {f"{pool[pool[entry[1]][1]][1]}.{pool[pool[entry[2]][1]][1]}" for entry in pool.values() if entry[0] in (9, 10, 11)}
    return members, {pool[entry[1]][1] for entry in pool.values() if entry[0] in (7, 8)}


OURS = "ua/zentix/incoming/"
# META-INF/CONTENTS.txt says the mod does none of this
NEVER = re.compile(r"java/net/|java/nio/channels/\w*Socket|io/netty/bootstrap/|javax/net/"
                   r"|java/lang/Process|java/lang/Runtime\.(exec|load|loadLibrary|addShutdownHook|halt|exit)\b"
                   r"|java/lang/System\.(load|loadLibrary|exit|getenv|getProperty|getProperties|setProperty)\b"
                   r"|java/lang/StackWalker|java/lang/Thread\.get(AllStackTraces|StackTrace)\b|/proc/|org/lwjgl/glfw/GLFW\.glfwGet(Key|MouseButton)\b"
                   r"|java/lang/(Boolean\.getBoolean|Integer\.getInteger|Long\.getLong)\b"
                   r"|(sun|jdk/internal)/misc/|java/lang/instrument/|javax/script/|java/io/ObjectInputStream|java/util/Base64"
                   r"|java/security/|javax/crypto/|java/awt/|[\w/$]+\.(defineClass|defineHiddenClass|privateLookupIn)\b"
                   r"|net/minecraft/client/User\.|net/minecraft/client/KeyboardHandler\.[gs]etClipboard")
# It says only these classes do this
ONLY = {
    "writes files": (re.compile(r"java/nio/file/Files\.(new(Output|Byte)|write|move|copy|delete|create)"
                                r"|java/io/(FileOutputStream|FileWriter|PrintWriter|PrintStream|RandomAccessFile|File)\.|java/nio/channels/FileChannel"
                                r"|[\w/$]+NativeImage\.write"),
                     {"client/map/LssTerrain", "legacy/OldNamespace"}),
    "opens private members": (re.compile(r"[\w/$]+\.(setAccessible|trySetAccessible|getDeclared\w+)$"),
                              {"client/render/VoxyDepth", "client/sound/SoundFilters$Spr"}),
    "finds classes by name": (re.compile(r"java/lang/Class\.forName$|[\w/$]*ClassLoader\.loadClass$"),
                              {"client/VoxyIngest", "client/map/VoxyTerrain$Access", "client/render/VoxyDepth", "compat/FlashbackReplay",
                               "client/sound/SoundFilters$Spr", "compat/DynamicLights"}),
    "asks whether a key is down": (re.compile(r"com/mojang/blaze3d/platform/InputConstants\.isKeyDown$"), {"client/screen/NuclearReviewScreen"}),
    "stands in the network pipeline": (re.compile(r"io/netty/channel/ChannelPipeline\.(add|replace)"), {"compat/ReplayMaterialDelivery"}),
    "asks Java's management interface": (re.compile(r"java/lang/management/ManagementFactory\."),
                                         {"nuclear/world/HeapWatch", "nuclear/world/RuinWorkers", "work/ChunkLoadPace"}),
}
KINDS = (".class", ".json", ".png", ".ogg", ".obj", ".mtl", ".fsh", ".vsh", ".glsl", ".txt", ".toml", ".cfg", ".MF")
KNOWN = {"LICENSE"}


def open_contents(jar):
    """The jar holds what META-INF/CONTENTS.txt says and no more."""
    contents = jar.read("META-INF/CONTENTS.txt").decode()
    done = {what: set() for what in ONLY}
    for name in jar.namelist():
        if name.endswith("/") or name.startswith("META-INF/jarjar/"):
            continue
        if name not in KNOWN and not name.endswith(KINDS):
            raise ValueError(f"A kind of file CONTENTS.txt does not tell of: {name}")
        if not name.endswith(".class"):
            continue
        if not name.startswith(OURS):
            raise ValueError(f"A class of somebody else: {name}")
        members, texts = constants(jar.read(name))
        for used in sorted(members | texts):
            if NEVER.match(used):
                raise ValueError(f"CONTENTS.txt says the mod does not do it: {used} in {name}")
            for what, (rule, _) in ONLY.items():
                if rule.match(used):
                    done[what].add(name[len(OURS):-len(".class")])
    for what, (_, told) in ONLY.items():
        if done[what] != told:
            raise ValueError(f"CONTENTS.txt and the jar differ in what {what}: in the jar only {sorted(done[what] - told)}, "
                             f"in the text only {sorted(told - done[what])}")
        untold = [name for name in told if name.partition("$")[0].rpartition("/")[2] not in contents and what != "writes files"]
        if untold:
            raise ValueError(f"CONTENTS.txt does not name what {what}: {untold}")
    mixins = [json.loads(jar.read(name)) for name in jar.namelist() if name.endswith(".mixins.json")]
    if sum(len(config.get("mixins", [])) + len(config.get("client", [])) for config in mixins) != 4 or "Four, each with its reason" not in contents:
        raise ValueError("CONTENTS.txt says four mixins")


def manifest(jar, version):
    """META-INF/MANIFEST.MF tells the version, the source and the commit."""
    lines = dict(line.split(": ", 1) for line in jar.read("META-INF/MANIFEST.MF").decode().replace("\r\n ", "").splitlines() if ": " in line)
    if lines.get("Implementation-Version") != version or lines.get("Implementation-URL") != "https://github.com/zentixua/incoming" \
            or not lines.get("Implementation-Vendor"):
        raise ValueError(f"Unexpected manifest: {lines}")
    if not re.fullmatch(r"[0-9a-f]{40}", lines.get("Source-Commit", "")):
        raise ValueError("The manifest does not name the commit")


def check_commit(path, commit):
    """The jar about to be released names the released commit, as META-INF/CONTENTS.txt promises."""
    with zipfile.ZipFile(path) as jar:
        text = jar.read("META-INF/MANIFEST.MF").decode().replace("\r\n ", "").splitlines()
    if f"Source-Commit: {commit}" not in text:
        raise ValueError(f"The jar was not built from {commit}: {[line for line in text if line.startswith('Source-Commit')]}")
    print(f"Jar commit: PASS ({commit})")


def check_jar(path, version=None):
    with zipfile.ZipFile(path) as jar:
        names = jar.namelist()
        bad = [name for name in names if name.endswith((".java", ".wav", ".flac", ".mp4", ".vdb", ".blend",
                                                       ".ttf", ".otf", ".log", ".py", ".sh"))
               or re.search(r"ua/zentix/incoming/(gametest|scenario|rig|stress)/", name)]
        if bad:
            raise ValueError(f"Development or source files in production jar: {bad}")
        for name in ("LICENSE", "META-INF/LICENSE-FastNoiseLite.txt", "META-INF/ASSET-NOTICES.txt", "META-INF/CONTENTS.txt",
                     "incoming.png", "assets/incoming/sounds/credits.txt"):
            if name not in names:
                raise ValueError(f"Missing jar resource: {name}")
        metadata = tomllib.loads(jar.read("META-INF/neoforge.mods.toml").decode())
        mod = next(mod for mod in metadata["mods"] if mod["modId"] == "incoming")
        # A dev or test build carries its commit as build metadata (build.gradle): X.Y.Z-dev+<sha>
        if version and mod["version"] != version and not mod["version"].startswith(version + "+"):
            raise ValueError(f"Jar version {mod['version']} does not match {version}")
        if metadata["license"] != "GPL-3.0-only":
            raise ValueError("Unexpected mod license")
        credits = jar.read("assets/incoming/sounds/credits.txt").decode()
        for line in credits.splitlines():
            if "https://freesound.org/s/" in line and "https://creativecommons.org/" not in line:
                raise ValueError(f"Missing direct sound license URI: {line}")
        nested = [name for name in names if name.startswith("META-INF/jarjar/") and name.endswith(".jar")]
        if len(nested) != 1 or "sable-companion" not in nested[0]:
            raise ValueError(f"Unexpected bundled libraries: {nested}")
        with zipfile.ZipFile(io.BytesIO(jar.read(nested[0]))) as companion:
            if "LICENSE" not in companion.namelist():
                raise ValueError("Missing sable-companion license")
        open_contents(jar)
        manifest(jar, mod["version"])
    print(f"Production jar contents and metadata: PASS ({Path(path).name})")


def store_config(step, env=os.environ):
    modrinth = bool(env.get("MODRINTH_TOKEN"))
    if step == "draft":
        # The draft step only writes the private Modrinth page; CurseForge is never contacted.
        if not modrinth:
            raise ValueError("The draft step requires MODRINTH_TOKEN")
        return True, False
    cf = [bool(env.get(key)) for key in ("CURSEFORGE_TOKEN", "CURSEFORGE_ID", "CURSEFORGE_API_KEY")]
    if cf[1] and not all(cf):
        raise ValueError("CurseForge is partially configured: set CURSEFORGE_TOKEN, CURSEFORGE_ID and "
                         "CURSEFORGE_API_KEY (read API key for duplicate checks), or unset CURSEFORGE_ID")
    if all(cf) and not re.fullmatch(r"[1-9][0-9]*", env["CURSEFORGE_ID"]):
        raise ValueError("CURSEFORGE_ID must be a positive numeric project ID")
    if not modrinth and not all(cf):
        raise ValueError("No store is configured")
    return modrinth, all(cf)


def git(*args, root=ROOT):
    return subprocess.check_output(["git", "-C", str(root), *args], text=True).strip()


def release_preflight(root=ROOT):
    version = properties(root)["mod_version"]
    if not valid_version(version):
        raise ValueError(f"mod_version is not SemVer: {version}")
    if SEMVER.fullmatch(version)["pre"]:
        raise ValueError(f"mod_version {version} is a test build (pre-release label): a release is X.Y.Z")
    notes = root / f"docs/releases/{version}.md"
    text = notes.read_text()
    if not re.search(r"[A-Za-z]{3}", text) or not re.search(r"[А-Яа-яЁё]", text):
        raise ValueError(f"Release notes must contain English and Russian: {notes}")
    tags = git("ls-remote", "--tags", "origin", f"refs/tags/v{version}", root=root)
    if tags:
        raise ValueError(f"Release tag v{version} already exists; choose a new mod_version")
    print(f"Release preflight: PASS (v{version})")


def version_label(root=ROOT):
    """Between releases main carries X.Y.Z-dev: a plain X.Y.Z whose tag exists names that release only while the mod's
    sources equal it, or a later build would join as the release (NeoForge compares versions as strings)."""
    version = properties(root)["mod_version"]
    if SEMVER.fullmatch(version) and SEMVER.fullmatch(version)["pre"]:
        print(f"Version label: PASS ({version}, a dev or test build)")
        return
    if not git("ls-remote", "--tags", "origin", f"refs/tags/v{version}", root=root):
        print(f"Version label: PASS ({version}, not released yet)")
        return
    subprocess.run(["git", "-C", str(root), "fetch", "--no-tags", "--depth=1", "origin", f"refs/tags/v{version}"],
                   check=True, capture_output=True)
    changed = git("diff", "--name-only", "FETCH_HEAD", "HEAD", "--", "mod/src/main", root=root)
    if changed:
        raise ValueError(f"mod_version={version} is released (v{version}), but the mod's sources changed since: move "
                         f"mod_version to the next X.Y.Z-dev ({len(changed.splitlines())} files differ)")
    print(f"Version label: PASS ({version} is the release v{version})")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)
    jar = sub.add_parser("jar")
    jar.add_argument("path", type=Path)
    jar.add_argument("--version")
    commit = sub.add_parser("commit")
    commit.add_argument("path", type=Path)
    commit.add_argument("sha")
    config = sub.add_parser("stores")
    config.add_argument("step", choices=("draft", "submit", "release"))
    sub.add_parser("preflight")
    sub.add_parser("version-label")
    args = parser.parse_args()
    if args.command == "jar":
        check_jar(args.path, args.version)
    elif args.command == "commit":
        check_commit(args.path, args.sha)
    elif args.command == "stores":
        modrinth, curseforge = store_config(args.step)
        for name, enabled in (("Modrinth", modrinth), ("CurseForge", curseforge)):
            print(f"{name}: {'configured' if enabled else 'disabled'}")
        if args.step == "draft":
            print("CurseForge is skipped in draft mode; only the private Modrinth page is updated.")
        elif not curseforge:
            warning = "CurseForge is disabled: CURSEFORGE_ID is not set. Modrinth publishing can continue."
            print(f"::warning::{warning}")
            if os.environ.get("GITHUB_STEP_SUMMARY"):
                with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as output:
                    output.write(f"\n**Warning:** {warning}\n")
    elif args.command == "version-label":
        version_label()
    else:
        release_preflight()


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, KeyError, subprocess.CalledProcessError) as error:
        raise SystemExit(f"::error::{error}") from error
