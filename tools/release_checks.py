#!/usr/bin/env python3
"""Release preflight, store configuration and production jar checks (no game launch)."""
import argparse
import hashlib
import io
import os
from pathlib import Path
import re
import subprocess
import tomllib
import zipfile


ROOT = Path(__file__).resolve().parents[1]
CONTENTS = ROOT / "mod/src/main/resources/META-INF/CONTENTS.txt"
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


def bundled(jar, expected):
    """Exactly the expected jars lie inside, each with its license, and theirs in turn."""
    nested = [name for name in jar.namelist() if name.startswith("META-INF/jarjar/") and name.endswith(".jar")]
    if len(nested) != len(expected) or any(sum(library in name for name in nested) != 1 for library in expected):
        raise ValueError(f"Unexpected bundled libraries: {nested}")
    for library, inside in expected.items():
        name = next(name for name in nested if library in name)
        with zipfile.ZipFile(io.BytesIO(jar.read(name))) as inner:
            if "LICENSE" not in inner.namelist():
                raise ValueError(f"Missing license in {name}")
            bundled(inner, inside)


# What META-INF/CONTENTS.txt says the mod does not do: names from the constants of a class file
CLOSED = re.compile(rb"java/net/http/|java/net/(?:\w*Socket|\w*URLConnection|InetAddress)|java/nio/channels/(?:\w*SocketChannel|DatagramChannel)|net/minecraft/util/HttpUtil|java/lang/Process"
                    rb"|java/io/ObjectInputStream|sun/misc/Unsafe|java/lang/instrument/|javax/script/|java/util/Base64"
                    rb"|io/netty/bootstrap/|(?<![A-Za-z])(?:getenv|getContent|define(?:Hidden)?Class|openStream|openConnection)(?![A-Za-z])")
# Private members by reflection: only those of other mods, by the class that opens them, each named in CONTENTS.txt; the game's go through an access transformer
PRIVATE = re.compile(rb"[sS]etAccessible|ObfuscationReflectionHelper|privateLookupIn")
PRIVATE_OF_MODS = {
    "ua/zentix/scene/view/VoxyDepth": ("pipeline",),
    "ua/zentix/scene/sound/SoundFilters": ("directFilter0",),
    "ua/zentix/incoming/client/VoxyHold": ("submitGeometryResult", "submitChildChange"),
    "ua/zentix/incoming/client/replay/FinishedFrames": ("FREX",),
    "ua/zentix/incoming/compat/FlashbackReplay": ("extraDummyFrames", "processedSnapshot"),
}
# What reads a switch of the Java arguments (-D<name>): each switch of ours is named in CONTENTS.txt
SWITCHES = {("java/lang/System", "getProperty"), ("java/lang/Boolean", "getBoolean"), ("java/lang/Integer", "getInteger"), ("java/lang/Long", "getLong")}
OUR_SWITCH = re.compile(r"(?:incoming|matter|zentix)\.\w+(?:\.\w+)*")
# Who writes files, each told under "Files written" of CONTENTS.txt: settings and worlds of the old mod, the map's far terrain, a replay's temporary file, the physics library
WRITES = re.compile(rb"java/io/(?:File(?:OutputStream|Writer)|RandomAccessFile)|java/nio/channels/FileChannel|java/nio/file/Files|net/minecraft/nbt/NbtIo|com/mojang/blaze3d/platform/NativeImage|java/io/File")
WRITING = re.compile(r"write\w*|copy|move|create\w*|delete\w*|newOutputStream|newBufferedWriter|newByteChannel|renameTo|mkdirs?|open")
WRITERS = {"ua/zentix/incoming/legacy/OldNamespace", "ua/zentix/incoming/client/map/LssTerrain", "ua/zentix/incoming/client/replay/FarFile", "ua/zentix/destruction/run/Physics"}
# Asks whether a player's line has an address of a network, and opens nothing: the name of the address alone, there alone
ADDRESS, ADDRESS_ASKED = re.compile(rb"java/net/(?:Inet)?SocketAddress"), "ua/zentix/incoming/net/ChunkLine.class"
JOLT = "META-INF/jolt/"
NATIVE, PACKED = (".so", ".dll", ".dylib"), (".jar", ".zip", ".gz", ".7z", ".xz", ".tar", ".exe", ".bat", ".cmd", ".jnilib")


def constants(data):
    """The constants of a class file by number: text as str, a reference to others as (tag, numbers)."""
    sizes = {3: 4, 4: 4, 5: 8, 6: 8, 7: 2, 8: 2, 9: 4, 10: 4, 11: 4, 12: 4, 15: 3, 16: 2, 17: 4, 18: 4, 19: 2, 20: 2}
    out, at, n = {}, 10, 1
    while n < int.from_bytes(data[8:10]):
        tag = data[at]
        if tag == 1:
            size = int.from_bytes(data[at + 1:at + 3])
            out[n] = data[at + 3:at + 3 + size].decode("utf-8", "replace")
            at += 3 + size
        else:
            raw = data[at + 1:at + 1 + sizes[tag]]
            out[n] = (tag, int.from_bytes(raw[:2]), int.from_bytes(raw[2:4]))
            at += 1 + sizes[tag]
        n += 2 if tag in (5, 6) else 1
    return out


def calls(data, pool, wanted):
    """Where the class calls the methods {(owner, name)}: (place in the file, owner, name)."""
    for number, c in pool.items():
        if isinstance(c, tuple) and c[0] in (10, 11):
            method = pool[pool[c[1]][1]], pool[pool[c[2]][1]]
            if method in wanted:
                for op in (b"\xb6", b"\xb8"):  # invokevirtual, invokestatic
                    yield from ((m.start(), *method) for m in re.finditer(re.escape(op + number.to_bytes(2)), data))


def switches(data):
    """Names of our own switches a class reads; one whose name is not written beside its reading cannot be told and is an error."""
    if not any(name.encode() in data for _, name in SWITCHES):
        return set()
    pool, found = constants(data), set()
    names = {n: pool[c[1]] for n, c in pool.items() if isinstance(c, tuple) and c[0] == 8 and OUR_SWITCH.fullmatch(pool[c[1]])}
    for at, owner, name in calls(data, pool, SWITCHES):
        before = data[max(0, at - 40):at]  # the name, then a default worked out on the spot
        near = [(before.rfind(load), text) for n, text in names.items()
                for load in ([b"\x12" + bytes([n])] if n < 256 else []) + [b"\x13" + n.to_bytes(2)] if load in before]
        if near:
            found.add(max(near)[1])
        elif "os.name" not in pool.values():  # the system, asked for its native library
            raise ValueError(f"a switch without a plain name ({owner}.{name})")
    return found


def writes(name, data):
    """A class that writes files and does not stand in WRITERS."""
    if name.removesuffix(".class").partition("$")[0] in WRITERS or not WRITES.search(data):
        return
    pool = constants(data)
    for c in pool.values():
        if not isinstance(c, tuple) or c[0] != 10:
            continue
        owner, method = pool[pool[c[1]][1]], pool[pool[c[2]][1]]
        made = method == "<init>" and not owner.endswith(("/File", "/NativeImage"))  # these two are only names and pictures until written
        if WRITES.fullmatch(owner.encode()) and (made or WRITING.fullmatch(method)):
            raise ValueError(f"writes files ({owner}.{method}) and is not one of WRITERS")


def private_members(name, data, told):
    """A class opens those private members of other mods that stand here under its name and in CONTENTS.txt, and no more."""
    members = PRIVATE_OF_MODS.get(name.removesuffix(".class").partition("$")[0], ())
    pool = constants(data)
    opened = sum(1 for _ in calls(data, pool, {(owner, name) for name in ("setAccessible", "trySetAccessible") for owner in
                 ("java/lang/reflect/Field", "java/lang/reflect/Method", "java/lang/reflect/Constructor", "java/lang/reflect/AccessibleObject")}))
    here = [m for m in members if m in pool.values()]
    if not members or opened != len(here) or b"ObfuscationReflectionHelper" in data or b"privateLookupIn" in data:
        raise ValueError(f"{opened} private members opened, {len(here)} told here")
    untold = [m for m in here if not re.search(rf"\b{m}\b", told)]
    if untold:
        raise ValueError(f"private members not told in CONTENTS.txt: {untold}")


def open_contents(jar, where="", told=None):
    """The jar, with the jars inside it, holds what META-INF/CONTENTS.txt of Incoming says and no more. A jar without that text (the
    explosions and fires mods, over the same libraries) is held to Incoming's. Gives the switches it found."""
    found_switches = set()
    if told is None:
        told = jar.read("META-INF/CONTENTS.txt").decode() if "META-INF/CONTENTS.txt" in jar.namelist() else CONTENTS.read_text()
    for name in jar.namelist():
        low = name.lower()
        if name.startswith("META-INF/jarjar/") and low.endswith(".jar"):
            with zipfile.ZipFile(io.BytesIO(jar.read(name))) as inner:
                found_switches |= open_contents(inner, f"{where}{name}!", told)
        elif low.endswith(PACKED) or low.endswith(NATIVE) and not name.startswith(JOLT):
            raise ValueError(f"Not told in CONTENTS.txt: {where}{name}")
        elif low.endswith(".bin") and not re.search(rf"(?<!\S){re.escape(name)}(?!\S)", told):
            raise ValueError(f"Binary data not told in CONTENTS.txt: {where}{name}")
        elif re.search(r"ua/zentix/(lab|sandbox|hotswap|matter/lab)/", name):
            raise ValueError(f"Development class in production jar: {where}{name}")
        elif low.endswith(".class") and not name.startswith(JOLT):
            data = jar.read(name)
            if name == ADDRESS_ASKED:
                data = ADDRESS.sub(b"", data)
            found = CLOSED.search(data)
            if found:
                raise ValueError(f"CONTENTS.txt says the mod does not do it: {found[0].decode()} in {where}{name}")
            try:
                if PRIVATE.search(data):
                    private_members(name, data, told)
                writes(name, data)
                mine = switches(data)
                found_switches |= mine
                untold = [s for s in mine if not re.search(rf"(?<![\w.]){re.escape(s)}(?![\w]|\.\w)", told)]
                if untold:
                    raise ValueError(f"switches not told in CONTENTS.txt: {untold}")
            except ValueError as e:
                raise ValueError(f"{where}{name}: {e}") from None
    code = {name[len(JOLT):] for name in jar.namelist() if name.startswith(JOLT) and name.endswith((".class", *NATIVE))}
    if code:
        lines = [line.partition("  ") for line in jar.read(JOLT + "SHA256SUMS.txt").decode().splitlines() if not line.startswith("#")]
        summed = {file: total for total, _, file in lines}
        wrong = [file for file in sorted(code) if summed.get(file) != hashlib.sha256(jar.read(JOLT + file)).hexdigest()]
        if wrong:
            raise ValueError(f"Not as SHA256SUMS.txt says: {where}{JOLT} {wrong}")
    return found_switches


def check_jar(path, version=None):
    with zipfile.ZipFile(path) as jar:
        names = jar.namelist()
        bad = [name for name in names if name.endswith((".java", ".wav", ".flac", ".mp4", ".vdb", ".blend",
                                                       ".ttf", ".otf", ".log", ".py", ".sh"))
               or re.search(r"ua/zentix/incoming/(gametest|scenario|rig)/", name)]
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
        bundled(jar, {"zentix_matter": {}, "zentix_effects": {"sable-companion": {}}})
        gone = set(OUR_SWITCH.findall(jar.read("META-INF/CONTENTS.txt").decode())) - open_contents(jar)
        if gone:
            raise ValueError(f"CONTENTS.txt tells of switches the jar does not have: {sorted(gone)}")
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


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)
    jar = sub.add_parser("jar")
    jar.add_argument("path", type=Path)
    jar.add_argument("--version")
    config = sub.add_parser("stores")
    config.add_argument("step", choices=("draft", "submit", "release"))
    sub.add_parser("preflight")
    args = parser.parse_args()
    if args.command == "jar":
        check_jar(args.path, args.version)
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
    else:
        release_preflight()


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, KeyError, subprocess.CalledProcessError) as error:
        raise SystemExit(f"::error::{error}") from error
