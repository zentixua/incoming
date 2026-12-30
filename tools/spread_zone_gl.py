# /// script
# dependencies = ["pyopengl", "numpy"]
# ///
"""The zone in the sight: the shipped spread_zone shader on Mesa llvmpipe over a made-up land, no game, display or GPU.

    uv run tools/spread_zone_gl.py

A land of boxes is seen by rays, its distances and firm tops go to the shader as the game gives them (SceneDepth, SpreadGround). Checked: the zone on bare
ground is the circle, near and at 3 km; crowns, a pole and a wire leave it that circle to the pixel; so does a window
before the eye; a house bears it on its walls.
Exit 1 on a failed check."""
import sys

import numpy as np

from see_through_gl import FAILED, bind, check, context, link, loc, quad, read, target, texture
from OpenGL import GL as g

W, H, MAP = 640, 400, 192
RADIUS, EDGE = 30.0, 1.0


def look(eye, at, fov):
    """Projection and view as the game has them: right-handed, -z ahead, depth in clip space -1..1."""
    f = np.subtract(at, eye).astype(float)
    f /= np.linalg.norm(f)
    r = np.cross(f, [0, 1, 0])
    r /= np.linalg.norm(r)
    view = np.eye(4)
    view[:3, :3] = [r, np.cross(r, f), -f]
    t, near, far = 1 / np.tan(np.radians(fov) / 2), 0.05, 4000.0
    proj = np.array([[t * H / W, 0, 0, 0], [0, t, 0, 0], [0, 0, (far + near) / (near - far), 2 * far * near / (near - far)], [0, 0, -1, 0]])
    return proj, view


def seen(eye, view, proj, boxes):
    """Distance along the view's axis to the ground at height 0 and to the boxes, a pixel each."""
    x, y = np.meshgrid((np.arange(W) + .5) / W * 2 - 1, (np.arange(H) + .5) / H * 2 - 1)
    ways = np.stack([x / proj[0, 0], y / proj[1, 1], -np.ones_like(x)], -1) @ view[:3, :3]
    with np.errstate(divide="ignore", invalid="ignore"):
        dist = np.where(ways[..., 1] < 0, -eye[1] / ways[..., 1], 1e9)
        for lo, hi in boxes:
            a, b = (np.array(lo) - eye) / ways, (np.array(hi) - eye) / ways
            enter, leave = np.minimum(a, b).max(-1), np.maximum(a, b).min(-1)
            dist = np.where((enter < leave) & (enter > 0) & (enter < dist), enter, dist)
    return dist.astype(np.float32), ways


def zone(program, eye, proj, view, dist, tops, pane=None):
    program_map = np.zeros((MAP, MAP), dtype=np.float32) if tops is None else tops
    coarse = program_map.reshape(MAP // 8, 8, MAP // 8, 8).max((1, 3))
    target(W, H, [(g.GL_RGBA32F, g.GL_RGBA)])
    g.glClearColor(0, 0, 0, 0)
    g.glClear(g.GL_COLOR_BUFFER_BIT)
    g.glUseProgram(program)
    bind(program, 0, texture(g.GL_RG32F, g.GL_RG, W, H, np.stack([dist, dist if pane is None else pane], -1)))
    bind(program, 1, texture(g.GL_R32F, g.GL_RED, MAP, MAP, program_map))
    bind(program, 2, texture(g.GL_R32F, g.GL_RED, MAP // 8, MAP // 8, coarse))
    g.glUniformMatrix4fv(loc(program, "InvProj"), 1, True, np.linalg.inv(proj).astype(np.float32))
    g.glUniformMatrix4fv(loc(program, "InvView"), 1, True, np.linalg.inv(view).astype(np.float32))
    g.glUniform4f(loc(program, "Zone"), -eye[0], -eye[2], RADIUS, EDGE)
    g.glUniform4f(loc(program, "Ground"), -MAP / 2 - eye[0], eye[1], -MAP / 2 - eye[2], 0 if tops is None else MAP)
    g.glUniform1f(loc(program, "Clouds"), 1e6)
    g.glUniform1f(loc(program, "Shown"), 1)
    g.glUniform4f(loc(program, "Tint"), 1, 0, 0, .36)
    g.glUniform4f(loc(program, "Edge"), 0, 1, 0, 1)
    quad(program)
    return read(W, H)


def main():
    context()
    program = link("spread_zone")
    rng = np.random.default_rng(3)
    crowns = [((x, 4, z), (x + 5, 9, z + 5)) for x, z in rng.integers(-60, 56, (90, 2))]
    thin = [((-41, 0, 3), (-40, 12, 4)), ((9, 0, 3), (10, 12, 4)), ((-60, 11, 3), (60, 12, 4))]
    house = [((-12, 0, -8), (2, 14, 6))]
    bare = np.zeros((MAP, MAP), dtype=np.float32)
    eye, fov = np.array([0, 110, 150.]), 40
    proj, view = look(eye, (0, 0, 0), fov)

    ground, ways = seen(eye, view, proj, [])
    place = eye + ways * ground[..., None]
    circle = np.hypot(place[..., 0], place[..., 2]) <= RADIUS
    plain = zone(program, eye, proj, view, ground, bare)
    line = plain[..., 1] > .5
    check(((plain[..., 3] > .05) == circle)[~(plain[..., 1:].max(-1) > .5) | line].mean() > .995, "bare ground: the zone is the circle")
    rows = line.any(1)
    check(rows[np.flatnonzero(rows)[0]:np.flatnonzero(rows)[-1]].all(), "bare ground: the edge has no gap")

    wood, _ = seen(eye, view, proj, crowns + thin)
    over = zone(program, eye, proj, view, wood, bare)
    things = wood < ground - .01
    same = np.abs(over - plain).max(-1) < .05
    check(same.mean() > .999, f"crowns, poles and wires leave the zone as it was ({100 * same.mean():.2f}% of the frame)")
    without = np.abs(zone(program, eye, proj, view, wood, None) - plain).max(-1) < .05
    lost = 1 - without[things & circle].mean()
    check(lost > .1, f"without the map of the ground they do not: the check sees the fault ({100 * lost:.0f}% of what they cover)")

    behind = zone(program, eye, proj, view, ground, bare, np.full_like(ground, 2))
    check(np.abs(behind - plain).max() < .05, "through a window before the eye the zone is the same")
    roofed = bare.copy()
    roofed[MAP // 2 + 60:MAP // 2 + 80, MAP // 2 - 10:MAP // 2 + 10] = 112
    inside = np.array([0, 110, 70.])
    p2, v2 = look(inside, (0, 0, 0), fov)
    open_, _ = seen(inside, v2, p2, [])
    through = zone(program, inside, p2, v2, open_, roofed, np.full_like(open_, 2))
    check(np.abs(through - zone(program, inside, p2, v2, open_, bare)).max() < .05, "and from a house that stands on the map itself")
    leaf = [((-2, 100, 60), (2, 104, 64))]
    crown, _ = seen(inside, v2, p2, leaf)
    check((np.abs(zone(program, inside, p2, v2, crown, bare) - zone(program, inside, p2, v2, open_, bare)).max(-1) < .05).mean() > .999, "a crown right before the eye keeps the edge")

    ridge, _ = seen(eye, view, proj, [((-30, 4, -RADIUS + 8), (30, 34, -RADIUS + 12))])
    unread = bare.copy()
    unread[:int(MAP // 2 - RADIUS) - 8] = -32768
    full, half = (zone(program, eye, proj, view, ridge, tops) for tops in (bare, unread))
    check(np.abs(full - half).max(-1)[ridge < ground - .01].max() < .05, "crowns with unread land behind them bear no second edge")

    built = bare.copy()
    built[MAP // 2 - 8:MAP // 2 + 6, MAP // 2 - 12:MAP // 2 + 2] = 14
    dist, _ = seen(eye, view, proj, house)
    on = zone(program, eye, proj, view, dist, built)
    walls = dist < ground - .01
    at = eye + ways * dist[..., None]
    inside = np.hypot(at[..., 0], at[..., 2]) < RADIUS - 2
    check((on[walls & inside][:, 0] > .05).mean() > .999, "a house inside bears the tint on its walls and roof")

    eye = np.array([0, 160, 3000.])
    proj, view = look(eye, (0, 0, 0), 3)
    far, ways = seen(eye, view, proj, [])
    place = eye + ways * far[..., None]
    circle = np.hypot(place[..., 0], place[..., 2]) <= RADIUS
    line = zone(program, eye, proj, view, far, None)[..., 1] > .5
    ys, xs = np.nonzero(circle)
    ly, lx = np.nonzero(line)
    check(abs(np.ptp(xs) - np.ptp(lx)) <= 5 and abs(np.ptp(ys) - np.ptp(ly)) <= 5, f"3 km off: the edge bounds the circle, {np.ptp(lx)}x{np.ptp(ly)} px")
    sys.exit(1 if FAILED else 0)


if __name__ == "__main__":
    main()
