#!/usr/bin/env python3
"""Borders of the libraries (mod/matter, mod/effects) that the compiler cannot hold (docs/design/modules.md):
no word of a weapon, the nuke or Incoming in what ships, only `scene` creates the volume engine, outside its
`client` packages a part names nothing of the client, and nobody else uses the inside of `base`.

  python3 tools/check_libraries.py [repository]
"""
from pathlib import Path
import re
import sys

WORDS = re.compile(r"incoming|shahed|lancet|missile|icbm|warhead|nuke|nuclear|weapon|strike|rocket", re.I)
# "incoming" the ordinary word stays forbidden too: "arriving" says the same and needs no judgement here
# Old names of the engine's system properties, read until its own neutral ones land (matter.md, Boundary)
OLD = re.compile(r"incoming\.matter\.\w+")
ENGINE = re.compile(r"\bnew Matter\(")
CLIENT = re.compile(r"\b(ua\.zentix\.(scene|matter)|net\.minecraft\.client|com\.mojang\.blaze3d)\.")
INSIDE = re.compile(r"\bua\.zentix\.base\.inside\.")
BOTH_SIDES = ("mod/effects/src/base", "mod/effects/src/destruction", "mod/effects/src/fire", "mod/effects/src/blast")
SHIPPED = ("mod/matter/src/main", "mod/effects/src/main", "mod/effects/src/base", "mod/effects/src/scene",
           "mod/effects/src/destruction", "mod/effects/src/fire", "mod/effects/src/blast")
TEXT = {".java", ".json", ".toml", ".cfg", ".mcmeta", ".glsl", ".csh", ".vsh", ".fsh", ".properties"}


def problems(root):
    found = []
    for folder in SHIPPED:
        for path in sorted((root / folder).rglob("*")):
            if path.suffix not in TEXT:
                continue
            name = path.relative_to(root).as_posix()
            for number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
                word = WORDS.search(OLD.sub("", line))
                if word:
                    found.append(f"{name}:{number}: \"{word.group()}\": a library knows no weapon and no mod that uses it")
                if folder in BOTH_SIDES and path.suffix != ".cfg" and "/client/" not in name and CLIENT.search(line):
                    found.append(f"{name}:{number}: only the client half may use this: a package `client` of the part")
                if ENGINE.search(line) and not folder.endswith(("/scene", "matter/src/main")):
                    found.append(f"{name}:{number}: only scene creates Matter; give it the source instead")
    for folder in (*SHIPPED, "mod/src/main"):
        for path in sorted((root / folder).rglob("*.java")) if folder != "mod/effects/src/base" else ():
            for number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
                if INSIDE.search(line):
                    found.append(f"{path.relative_to(root).as_posix()}:{number}: the inside of base is its own; use ua.zentix.base.api")
    return found


if __name__ == "__main__":
    root = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).resolve().parent.parent
    missing = [folder for folder in SHIPPED if not (root / folder).is_dir()]
    found = [f"{folder}: no such folder; correct SHIPPED" for folder in missing] + problems(root)
    print("\n".join(found) or "Library borders: PASS")
    sys.exit(bool(found))
