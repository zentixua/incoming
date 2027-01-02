#!/usr/bin/env python3
"""accept.py : is the nuclear cloud ready to hand over? Every aspect must be passed on ONE version: change any file of it and every pass falls.
  accept.py version FILE...            what the version is made of
  accept.py pass|fail ASPECT EVIDENCE [note]   evidence: an existing film, picture or table, looked at by someone who did not make it
  accept.py                            the state; exit 0 only when our stage is passed on this very version"""
import sys, os, json, hashlib
HERE = os.path.dirname(os.path.abspath(__file__)); DB = os.environ.get("ACCEPT_DB", os.path.join(HERE, "accept.json"))
A = {"motion": "at true speed beside several real films: nothing turns as one piece, jumps, shrinks or pours",
     "shape": "cap, stem, skirt and ground dust from 1 s to the end, three starts; the first seconds better than in the game now",
     "yields": "1, 15, 100 kt and 1 Mt, ground and air, all eight",
     "handbook": "sizes, heights and the end of the glow against Glasstone, real seconds",
     "fire": "glow, its cooling, light on the smoke, smoke's colour",
     "late": "150 s to 20 min: wind and a tornado, spreading, fading, no handoff seen",
     "sides": "from every side, from below, near and far, from inside",
     "light": "noon, low sun, night, rain",
     "laws": "hills, wind, a second burst beside: each acts by the one air, no script; the prepared part gives way to it",
     "kin": "the same smoke as the mod's ordinary blasts, one sees one mod",
     "cost": "ms on a middle card, memory and file size, smoothness",
     "world": "in Minecraft: land, hills, water, haze and distance agree with the cloud",
     "shaders": "without shaders, with Sodium, with Iris and Photon",
     "speed": "frame time before and after on one machine, long frames, a weaker card, memory and file size",
     "robust": "a second burst beside, leaving and returning, a late joiner, pause, F3+T",
     "rest": "the neighbours unbroken: flash, wave, ruins, fallout, ordinary strikes; build and GameTest green",
     "design": "a fresh session has read the design for the port",
     "review": "a fresh session has read the code and its serious findings are mended"}
GAME = ("world", "shaders", "speed", "robust", "rest", "review")       # checked by whoever puts it into the game
def load():
    return json.load(open(DB)) if os.path.exists(DB) else {"files": [], "marks": {}}
def version(d):
    h = hashlib.sha256()
    for f in sorted(d["files"]): h.update(f.encode() + b"\0" + (open(f, "rb").read() if os.path.exists(f) else b"missing"))
    return h.hexdigest()[:12] if d["files"] else None
def main(a):
    d = load()
    if a and a[0] == "version":
        bad = [f for f in a[1:] if not os.path.isfile(f)]
        if bad or not a[1:]: sys.exit(f"no such file: {bad}")
        d["files"] = [os.path.abspath(f) for f in a[1:]]
    elif a:
        if a[0] not in ("pass", "fail") or len(a) < 3 or a[1] not in A: sys.exit(__doc__)
        if not version(d): sys.exit("name the version first")
        if not os.path.isfile(a[2]) or not os.path.getsize(a[2]): sys.exit(f"no evidence at {a[2]}")
        d["marks"][a[1]] = dict(ok=a[0] == "pass", version=version(d), evidence=os.path.abspath(a[2]), note=" ".join(a[3:]))
    if a: json.dump(d, open(DB, "w"), indent=1)
    v = version(d); n = {False: 0, True: 0}; print("version", v or "not named")
    for k, t in A.items():
        m = d["marks"].get(k); s = "not checked" if not m else "AGAIN, the version changed" if m["version"] != v else "passed" if m["ok"] else "FAILED"
        if s == "passed" and not os.path.isfile(m["evidence"]): s = "AGAIN, the evidence is gone"
        n[k in GAME] += s == "passed"; print(f"{'game' if k in GAME else 'ours'} {k:9} {s:27} {t}")
    o = len(A) - len(GAME); print(f"our stage {n[False]} of {o}: " + ("READY to show" if n[False] == o else "NOT ready"))
    print(f"in the game {n[True]} of {len(GAME)}: " + ("READY" if n[True] == len(GAME) and n[False] == o else "NOT ready")); return n[False] != o
sys.exit(main(sys.argv[1:]))
