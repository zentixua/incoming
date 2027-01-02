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


JOLT = "META-INF/jolt/"
NATIVE = (".so", ".dll", ".dylib")
KINDS = (".class", ".json", ".png", ".ogg", ".obj", ".mtl", ".fsh", ".vsh", ".csh", ".glsl", ".txt", ".toml", ".cfg", ".MF", ".mcmeta")
MOD, LIBRARY = "ua/zentix/incoming/", "ua/zentix/"
# META-INF/CONTENTS.txt says the mod does none of this; what is gone stays gone
NEVER = re.compile(r"java/net/(?!InetSocketAddress\b|URL\b|URLClassLoader\b|URI\b|MalformedURLException\b)|java/net/URL\.(open|getContent)|java/nio/channels/(\w*Socket|Datagram)"
                   r"|io/netty/bootstrap/|io/netty/channel/(socket|epoll|kqueue)/|net/minecraft/network/Connection\.connect|org/apache/http/|javax/net/|net/minecraft/util/HttpUtil"
                   r"|java/lang/Process|net/minecraft/Util\$OS\.open|oshi/|java/lang/Runtime\.(exec|load|loadLibrary|addShutdownHook|halt|exit)\b"
                   r"|java/lang/System\.(loadLibrary|exit|getenv|getProperties|setProperty|setProperties)\b"
                   r"|java/lang/StackWalker|java/lang/Thread\.get(AllStackTraces|StackTrace)\b|[\w/$]+\.getStackTrace\b|java/lang/management/ThreadInfo|java/lang/management/ThreadMXBean\.(dumpAllThreads|getThreadInfo)"
                   r"|.*/proc\b|org/lwjgl/glfw/GLFW\.n?glfw(Get(Key|MouseButton)|Set(Key|Char|MouseButton)\w*Callback)\b"
                   r"|java/lang/(Boolean\.getBoolean|Integer\.getInteger|Long\.getLong)\b"
                   r"|(sun|jdk/internal)/misc/|java/lang/instrument/|javax/script/|java/io/ObjectInputStream|java/util/Base64"
                   r"|java/security/|javax/crypto/|java/awt/|[\w/$]+\.(defineClass|defineHiddenClass|privateLookupIn)\b|.*ObfuscationReflectionHelper"
                   r"|net/minecraft/client/User\.|net/minecraft/client/KeyboardHandler\.[gs]etClipboard")
# It says only these classes do this, each named there
ONLY = {
    "writes files": (re.compile(r"java/nio/file/Files\.(new(Output|Byte|BufferedWriter)|write|move|copy|delete|create)"
                                r"|java/io/(FileOutputStream|FileWriter|PrintWriter|PrintStream|RandomAccessFile)\.|java/nio/channels/FileChannel\.(open|write)"
                                r"|java/io/File\.(delete|renameTo|mkdir|createNewFile|createTempFile)|org/apache/commons/io/|com/google/common/io/Files\.(write|copy|move|touch|create|as\w*Sink)|net/minecraft/nbt/NbtIo\.write|[\w/$]+NativeImage\.write"),
                     {MOD + "client/map/LssTerrain", MOD + "client/replay/FarFile", MOD + "legacy/OldNamespace", LIBRARY + "destruction/run/Physics"}),
    "loads native code": (re.compile(r"java/lang/System\.load$"), {LIBRARY + "destruction/jolt/Solids"}),
    "asks Java for a property": (re.compile(r"java/lang/System\.getProperty$"), {LIBRARY + "destruction/run/Physics"}),
    "names an address": (re.compile(r"java/net/"), {MOD + "net/ChunkLine", LIBRARY + "destruction/run/Physics", LIBRARY + "destruction/run/Physics$Apart"}),
    "opens private members": (re.compile(r"[\w/$]+\.(setAccessible|trySetAccessible)$"),
                              {MOD + "client/VoxyHold$Calls", MOD + "client/replay/FinishedFrames", MOD + "compat/FlashbackReplay",
                               LIBRARY + "scene/view/VoxyDepth", LIBRARY + "scene/sound/SoundFilters$Spr"}),
    "finds classes by name": (re.compile(r"java/lang/Class\.forName$|[\w/$]*ClassLoader\.loadClass$"),
                              {MOD + "client/VoxyHold$Calls", MOD + "client/VoxyIngest", MOD + "client/map/VoxyCells", MOD + "client/map/VoxyTerrain$Access",
                               MOD + "client/replay/VoxyWorld", MOD + "client/replay/FinishedFrames", MOD + "compat/FlashbackReplay",
                               MOD + "client/StrikeWarm", MOD + "nuclear/world/FlashRehearsal",
                               LIBRARY + "scene/view/VoxyDepth", LIBRARY + "scene/view/DynamicLights", LIBRARY + "scene/sound/SoundFilters$Spr",
                               LIBRARY + "scene/sound/SoundPhysicsRates", LIBRARY + "destruction/client/compat/Balloons",
                               LIBRARY + "destruction/run/Physics", LIBRARY + "destruction/run/Physics$Apart"}),
    "asks whether a key is down": (re.compile(r"com/mojang/blaze3d/platform/InputConstants\.isKeyDown$"), {MOD + "client/screen/MapScreen"}),
    "stands in the network pipeline": (re.compile(r"io/netty/channel/ChannelPipeline\.(add|replace)"), {MOD + "net/ChunkLine"}),
    "asks Java's management interface": (re.compile(r"java/lang/management/ManagementFactory\."),
                                         {MOD + "client/ClientLodBatches", MOD + "nuclear/world/HeapWatch", MOD + "nuclear/world/RuinWorkers",
                                          MOD + "work/ChunkLoadPace", LIBRARY + "base/inside/TickTrace$Counters"}),
}
# Private members by reflection: only those of other mods, by the class that opens them, each named in CONTENTS.txt; the game's go through an access transformer
PRIVATE_OF_MODS = {
    "ua/zentix/scene/view/VoxyDepth": ("pipeline",),
    "ua/zentix/scene/sound/SoundFilters$Spr": ("directFilter0",),
    "ua/zentix/incoming/client/VoxyHold$Calls": ("submitGeometryResult", "submitChildChange"),
    "ua/zentix/incoming/client/replay/FinishedFrames": ("FREX",),
    "ua/zentix/incoming/compat/FlashbackReplay": ("extraDummyFrames", "processedSnapshot"),
}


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
            if tag not in sizes:
                raise ValueError(f"Not a class file: constant of kind {tag}")
            raw = data[at + 1:at + 1 + sizes[tag]]
            out[n] = (tag, int.from_bytes(raw[:2]), int.from_bytes(raw[2:4]))
            at += 1 + sizes[tag]
        n += 2 if tag in (5, 6) else 1  # a long or a double takes two places
    return out


def used(pool):
    """Members a class refers to ("java/lang/System.exit"), and its texts and the classes it names."""
    refs = [c for c in pool.values() if isinstance(c, tuple)]
    members = {f"{pool[pool[c[1]][1]]}.{pool[pool[c[2]][1]]}" for c in refs if c[0] in (9, 10, 11)}
    return members, {pool[c[1]] for c in refs if c[0] in (7, 8)}


def opened(data, pool):
    """How many times the class opens a closed member."""
    wanted = {"setAccessible", "trySetAccessible"}
    numbers = [n for n, c in pool.items() if isinstance(c, tuple) and c[0] == 10 and pool[pool[c[2]][1]] in wanted]
    return sum(len(re.findall(re.escape(b"\xb6" + n.to_bytes(2)), data)) for n in numbers)


def look(name, data, told, done):
    """A class does what CONTENTS.txt says and no more; whoever does what only some may is noted in {done}."""
    pool = constants(data)
    members, texts = used(pool)
    for what in sorted(members | texts):
        if NEVER.match(what):
            raise ValueError(f"CONTENTS.txt says the mod does not do it: {what}")
        for doing, (rule, _) in ONLY.items():
            if rule.match(what):
                done[doing].add(name)
    if name in ONLY["asks Java for a property"][1] and any(re.match(r"(java|os|user|jdk|sun|file|incoming|matter|zentix)\.\w", t) and t not in ("os.name", "os.arch") for t in texts):
        raise ValueError("asks for more than the name of the system and its processor")
    private = PRIVATE_OF_MODS.get(name, ())
    here = [m for m in private if m in pool.values()]
    if opened(data, pool) != len(here):
        raise ValueError(f"{opened(data, pool)} private members opened, {len(here)} told here")
    untold = [m for m in here if not re.search(rf"\b{m}\b", told)]
    if untold:
        raise ValueError(f"private members not told in CONTENTS.txt: {untold}")


def walk(jar, told, done, where=""):
    """Every file of the jar and of the jars inside it."""
    companion = "sable-companion" in where  # somebody else's, unchanged
    for name in jar.namelist():
        if name.endswith("/"):
            continue
        if name.startswith("META-INF/jarjar/") and name.endswith(".jar"):
            with zipfile.ZipFile(io.BytesIO(jar.read(name))) as inner:
                walk(inner, told, done, f"{where}{name}!")
        elif name.startswith(JOLT):
            if not name.endswith((".class", ".txt", *NATIVE)):
                raise ValueError(f"A kind of file CONTENTS.txt does not tell of: {where}{name}")
        elif not name.endswith(KINDS) and name != "LICENSE" and not (companion and name.startswith("META-INF/services/")):
            raise ValueError(f"A kind of file CONTENTS.txt does not tell of: {where}{name}")
        elif re.search(r"ua/zentix/(lab|sandbox|hotswap|matter/lab)/", name):
            raise ValueError(f"Development class in production jar: {where}{name}")
        elif name.endswith(".class"):
            if not companion and not name.startswith(LIBRARY):
                raise ValueError(f"A class of somebody else: {where}{name}")
            try:
                look(name.removesuffix(".class"), jar.read(name), told, done)
            except ValueError as e:
                raise ValueError(f"{e} in {where}{name}") from None
    code = {name[len(JOLT):] for name in jar.namelist() if name.startswith(JOLT) and name.endswith((".class", *NATIVE))}
    if code:
        lines = [line.partition("  ") for line in jar.read(JOLT + "SHA256SUMS.txt").decode().splitlines() if not line.startswith("#")]
        summed = {file: total for total, _, file in lines}
        wrong = [file for file in sorted(code) if summed.get(file) != hashlib.sha256(jar.read(JOLT + file)).hexdigest()]
        if wrong:
            raise ValueError(f"Not as SHA256SUMS.txt says: {where}{JOLT} {wrong}")


def open_contents(jar):
    """The jar, with the jars inside it, holds what META-INF/CONTENTS.txt of Incoming says and no more. A jar without that text (the
    explosions and fires mods, over the same libraries) is held to Incoming's, and need not do all of it."""
    whole = "META-INF/CONTENTS.txt" in jar.namelist()
    told = jar.read("META-INF/CONTENTS.txt").decode() if whole else CONTENTS.read_text()
    done = {what: set() for what in ONLY}
    walk(jar, told, done)
    for what, (_, may) in ONLY.items():
        more, less = sorted(done[what] - may), sorted(may - done[what]) if whole else []
        if more or less:
            raise ValueError(f"CONTENTS.txt and the jar differ in what {what}: in the jar only {more}, in the text only {less}")
        untold = [name for name in may if not re.search(rf"\b{name.rpartition('/')[2].partition('$')[0]}\b", told)]
        if untold:
            raise ValueError(f"CONTENTS.txt does not name what {what}: {untold}")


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
    else:
        release_preflight()


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, KeyError, subprocess.CalledProcessError) as error:
        raise SystemExit(f"::error::{error}") from error
