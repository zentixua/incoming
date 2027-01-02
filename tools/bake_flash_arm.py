#!/usr/bin/env python3
"""Bakes the motion of an arm raised against a nuclear flash from motion capture into one small resource of the mod.

Source: 100STYLE (Ian Mason, Sebastian Starke, Taku Komura; https://doi.org/10.5281/zenodo.8127870, CC BY 4.0), styles ShieldedRight and ShieldedLeft, cut
into <take>_raise.bvh (from 1 s before the wrist reaches the face to 6 s after): branch claude/project-thread-8pt1sw, docs/mocap-trial. The way down is not taken: the
actor lowers a shield at once, and nobody does so before a light (EyeShieldTakes).

    uv run --with numpy tools/bake_flash_arm.py <folder of the cut takes> mod/src/main/resources/assets/incoming/motion/flash_arm.json

What is changed: lightly smoothed, 30 frames a second; elbow and fingertips as the eyes have them (x right, y up, z back), twice as far off and as large, a take
turned by one constant so that the forearm lies before the middle of the view (an actor's head is bowed, a player's view is not); of the body the angles only.
Read by client/nuclear/EyeShieldTakes.java, which has the channels.
"""
import json
import os
import sys

import numpy as np

ONE = 4096  # the whole numbers of the file for 1
CHANNELS = "elbow x, y, z; fingertips x, y, z; the thumb's way x, y, z; bow, aside, tilt, lean, raised; the hand's sway x, y, z; the free arm's swing, spread"
RIGHT, LEFT = ("ShieldedRight_ID", "ShieldedRight_FW", "ShieldedRight_SW", "ShieldedRight_BR"), ("ShieldedLeft_SR", "ShieldedLeft_BW")
FPS, AWAY = 30, 2.0


def load(path):
    """Joint names, their places (frames, joints, 3) and turns, seconds a frame."""
    lines = open(path).read().split("\n")
    names, parent, offset, channels, stack, i, cur = [], [], [], [], [], 0, 0
    while not lines[i].startswith("MOTION"):
        t = lines[i].split()
        if t and t[0] in ("ROOT", "JOINT", "End"):
            names.append(t[1] if t[0] != "End" else names[stack[-1]] + "_e")
            parent.append(stack[-1] if stack else -1)
            channels.append([])
            offset.append(None)
            cur = len(names) - 1
        elif t and t[0] == "{":
            stack.append(cur)
        elif t and t[0] == "}":
            stack.pop()
        elif t and t[0] == "OFFSET":
            offset[cur] = [float(x) for x in t[1:]]
        elif t and t[0] == "CHANNELS":
            channels[cur] = t[2:]
        i += 1
    motion = np.array([[float(x) for x in l.split()] for l in lines[i + 3:] if l.strip()])
    n, k, places, turns = len(motion), 0, [], []
    for j in range(len(names)):
        turn, at = np.tile(np.eye(3), (n, 1, 1)), np.tile(np.array(offset[j]), (n, 1))
        for c in channels[j]:
            v, axis = motion[:, k], "XYZ".index(c[0])
            k += 1
            if c.endswith("position"):
                at[:, axis] = v
                continue
            v, one, b, e = np.radians(v), np.tile(np.eye(3), (n, 1, 1)), (axis + 1) % 3, (axis + 2) % 3
            one[:, b, b] = one[:, e, e] = np.cos(v)
            one[:, b, e], one[:, e, b] = -np.sin(v), np.sin(v)
            turn = turn @ one
        p = parent[j]
        turns.append(turn if p < 0 else turns[p] @ turn)
        places.append(at if p < 0 else places[p] + np.einsum("nij,nj->ni", turns[p], at))
    return names, np.stack(places, 1), np.stack(turns, 1), float(lines[i + 2].split()[-1])


def smooth(v, sd=1.5):
    k = np.exp(-0.5 * (np.arange(-5, 6) / sd) ** 2)
    k /= k.sum()
    padded = np.pad(v, ((5, 5), (0, 0)), mode="edge")
    return np.stack([np.convolve(padded[:, c], k, "valid") for c in range(v.shape[1])], 1)


def unit(v):
    return v / np.linalg.norm(v, axis=-1, keepdims=True)


def segment(path, side, held):
    """Channels of a recording; {@code held}: its frames where the arm is before the face."""
    names, at, turn, dt = load(path)
    of = names.index
    other = "Left" if side == "Right" else "Right"
    head = turn[:, of("Head")]
    eyes = (at[:, of("Head")] + at[:, of("Head_e")]) / 2
    seen = lambda v: np.einsum("nji,nj->ni", head, v) * np.array([-1, 1, -1])  # x to the person's left, z ahead -> x right, z back
    elbow, tip, wrist = (seen(at[:, of(side + j)] - eyes) for j in ("Elbow", "Wrist_e", "Wrist"))
    palm = seen(turn[:, of(side + "Wrist")] @ np.array([0, 0, 1.0]))
    # one constant turn: a third of the way from the fingertips to the elbow comes before the middle of the view
    q = (tip + 0.35 * (elbow - tip))[held].mean(0)
    yaw = np.arctan2(q[0], -q[2])
    c, s = np.cos(yaw), np.sin(yaw)
    ry = np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
    q = ry @ q
    pitch = -np.arctan2(q[1], -q[2])
    c, s = np.cos(pitch), np.sin(pitch)
    r = np.array([[1, 0, 0], [0, c, -s], [0, s, c]]) @ ry
    e, t, p = (v @ r.T for v in (elbow, tip, palm))
    # the body, in the frame of its hips
    ahead = turn[:, 0] @ np.array([0, 0, 1.0])
    ahead[:, 1] = 0
    ahead = unit(ahead)
    left = np.cross(np.array([0, 1.0, 0]), ahead)
    face, crown = head @ np.array([0, 0, 1.0]), head @ np.array([0, 1.0, 0])
    dot = lambda a, b: (a * b).sum(1)
    bow = -np.arcsin(np.clip(face[:, 1], -1, 1))
    aside = np.arctan2(dot(face, left), dot(face, ahead))
    level = unit(np.cross(np.array([0, 1.0, 0]), face))
    tilt = np.arcsin(np.clip(dot(crown, level), -1, 1))
    back = at[:, of("Neck")] - at[:, 0]
    lean = np.arctan2(dot(back, ahead), back[:, 1])
    free = unit(at[:, of(other + "Elbow")] - at[:, of(other + "Shoulder")])
    swing, spread = np.arctan2(dot(free, ahead), -free[:, 1]), np.arcsin(np.clip(np.abs(dot(free, left)), -1, 1))
    far = np.linalg.norm(wrist, axis=1)
    rest, near = far.max(), far[held].mean()
    raised = (rest - far) / (rest - near)
    sway = tip - tip[held].mean(0)
    rows = np.concatenate([e * AWAY / 100, t * AWAY / 100, p, np.stack([bow, aside, tilt, lean, raised], 1), sway / 100, np.stack([swing, spread], 1)], 1)
    return smooth(rows)[::round(1 / FPS / dt)]


def main():
    folder, out = sys.argv[1:]
    os.makedirs(os.path.dirname(out), exist_ok=True)
    takes = []
    for name in RIGHT + LEFT:
        side = "Right" if "Right" in name else "Left"
        up = segment(f"{folder}/{name}_raise.bvh", side, slice(120, 360))
        rows = np.clip(np.round(up * ONE), -32767, 32767).astype(int).tolist()
        takes.append('  {"left": %s, "frames": [\n%s]}' % (str(side == "Left").lower(), ",\n".join("   " + json.dumps(r, separators=(",", ":")) for r in rows)))
        m = up[60:].mean(0)
        print(name, "elbow", m[:3].round(2), "tip", m[3:6].round(2), "bow aside tilt lean", np.degrees(m[9:13]).round(0), "raised at .5 .8 1 1.3 s", up[[15, 24, 30, 39], 13].round(2), "free", np.degrees(m[17:]).round(0))
    with open(out, "w") as f:
        f.write('{\n "channels": %s,\n "one": %d,\n "takes": [\n%s\n ]\n}\n' % (json.dumps(CHANNELS), ONE, ",\n".join(takes)))


main()
