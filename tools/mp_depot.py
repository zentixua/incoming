#!/usr/bin/env python3
"""What two players were told, saw and heard of three depots (tools/mp_scenario.sh depot), from the recordings of their clients: <near.json> <far.json>."""
import json
import re
import sys
from datetime import datetime

OFF = (1000, 2000, 5000)
SOUND = 343


def told(path):
    out = []
    for e in json.load(open(path))["recording"]["events"]:
        v = e["values"]
        if v["what"] in ("blast.shown", "blast.wave", "mp.tick"):
            at = datetime.fromisoformat(re.sub(r"(\.\d{6})\d*", r"\1", v["startTime"]))
            out.append((at.timestamp(), v["what"].split(".")[1], v["a"], v["b"], v["text"]))
    return sorted(out)


def depots(events):
    """Apart by the quiet between them: each begins with news after ten seconds without any."""
    out, last = [], None
    for e in events:
        if e[1] == "shown":
            if last is None or e[0] - last > 10:
                out.append([])
            last = e[0]
        if out:
            out[-1].append(e)
    return out


def main(near, far):
    bad = []
    near, far = depots(told(near)), depots(told(far))
    # before them one TNT alone, at which a client without a card stands for seconds
    if len(near) != len(OFF) + 1 or len(far) != len(OFF) + 1:
        sys.exit(f"blasts: {len(near)} near, {len(far)} far, not one and {len(OFF)} depots")
    for off, n, f in zip(OFF, near[1:], far[1:]):
        seen, heard = [e for e in f if e[1] == "shown"], [e for e in f if e[1] == "wave"]
        played = [e for e in heard if "too faint" not in e[4]]
        # by the client's ticks, as the sound goes: one without a card loses many, and its seconds say nothing
        late = sum(seen[0][0] < e[0] <= heard[0][0] for e in f if e[1] == "tick") / 20 if heard else float("nan")
        by = [e for e in n if e[1] == "shown"]
        print(f"{off} m: told {len(seen)} times of {sum(e[2] for e in seen):.0f} kg (beside it {len(by)} times of {sum(e[2] for e in by):.0f} kg); "
              f"heard {len(played)} of {len(heard)} beats, the first after {late:.1f} s, loudest at {max((e[3] for e in heard), default=0):.3f}")
        # the first at once, then two a second at most; a second over, for packets come in bursts to a slow client
        if not 1 <= len(seen) <= 4 + 2 * (by[-1][0] - by[0][0]) or len(by) < 3 * len(seen):
            bad.append(f"{off} m: told {len(seen)} times")
        if abs(sum(e[2] for e in seen) - sum(e[2] for e in by)) > 1:
            bad.append(f"{off} m: not the same kilograms")
        if not played or abs(late - off / SOUND) > .5:
            bad.append(f"{off} m: the sound after {late:.1f} s")
    sys.exit("\n".join(bad) or 0)


if __name__ == "__main__":
    main(*sys.argv[1:])
