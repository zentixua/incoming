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
CLOSED = re.compile(rb"java/net/http/|java/net/(?:\w*Socket|\w*URLConnection|InetAddress)|java/nio/channels/\w*SocketChannel|java/lang/Process"
                    rb"|java/io/ObjectInputStream|sun/misc/Unsafe|java/lang/instrument/|javax/script/|java/util/Base64"
                    rb"|io/netty/bootstrap/|(?<![A-Za-z])(?:define(?:Hidden)?Class|openStream|openConnection)(?![A-Za-z])")
# Private fields by reflection: only those two of other mods; the game's go through an access transformer
PRIVATE = re.compile(rb"setAccessible|ObfuscationReflectionHelper|privateLookupIn")
PRIVATE_OF_MODS = re.compile(r"ua/zentix/scene/(view/VoxyDepth|sound/SoundFilters)(\$\w+)?\.class")
JOLT = "META-INF/jolt/"
NATIVE, PACKED = (".so", ".dll", ".dylib"), (".jar", ".zip", ".gz", ".7z", ".xz", ".tar", ".exe", ".bat", ".cmd", ".jnilib")


def open_contents(jar, where=""):
    """The jar, with the jars inside it, holds what META-INF/CONTENTS.txt of Incoming says and no more."""
    for name in jar.namelist():
        low = name.lower()
        if name.startswith("META-INF/jarjar/") and low.endswith(".jar"):
            with zipfile.ZipFile(io.BytesIO(jar.read(name))) as inner:
                open_contents(inner, f"{where}{name}!")
        elif low.endswith(PACKED) or low.endswith(NATIVE) and not name.startswith(JOLT):
            raise ValueError(f"Not told in CONTENTS.txt: {where}{name}")
        elif re.search(r"ua/zentix/(lab|sandbox|hotswap|matter/lab)/", name):
            raise ValueError(f"Development class in production jar: {where}{name}")
        elif low.endswith(".class") and not name.startswith(JOLT):
            data = jar.read(name)
            found = CLOSED.search(data) or not PRIVATE_OF_MODS.fullmatch(name) and PRIVATE.search(data)
            if found:
                raise ValueError(f"CONTENTS.txt says the mod does not do it: {found[0].decode()} in {where}{name}")
    code = {name[len(JOLT):] for name in jar.namelist() if name.startswith(JOLT) and name.endswith((".class", *NATIVE))}
    if code:
        lines = [line.partition("  ") for line in jar.read(JOLT + "SHA256SUMS.txt").decode().splitlines() if not line.startswith("#")]
        summed = {file: total for total, _, file in lines}
        wrong = [file for file in sorted(code) if summed.get(file) != hashlib.sha256(jar.read(JOLT + file)).hexdigest()]
        if wrong:
            raise ValueError(f"Not as SHA256SUMS.txt says: {where}{JOLT} {wrong}")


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
        bundled(jar, {"zentix_matter": {}, "zentix_effects": {"sable-companion": {}}})
        open_contents(jar)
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
    changed = git("diff", "--name-only", "FETCH_HEAD", "HEAD", "--", "mod/src/main", "mod/matter/src/main", *(f"mod/effects/src/{part}" for part in ("main", "base", "scene", "destruction", "fire", "blast")), root=root)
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
    config = sub.add_parser("stores")
    config.add_argument("step", choices=("draft", "submit", "release"))
    sub.add_parser("preflight")
    sub.add_parser("version-label")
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
    elif args.command == "version-label":
        version_label()
    else:
        release_preflight()


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, KeyError, subprocess.CalledProcessError) as error:
        raise SystemExit(f"::error::{error}") from error
