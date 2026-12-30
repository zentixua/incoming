#!/usr/bin/env python3
"""What each size of the window made anew, from a log of tools/gl_calls/run.sh: table.py <log> [--all]

A picture belongs to the size W x H of the frame when it is W/k x H/k (or k times as wide) for a small k; the rest is counted as "other". --all lists every picture of every size.
"""
import collections
import sys

FORMATS = {0x8814: "RGBA32F", 0x881A: "RGBA16F", 0x805B: "RGBA16", 0x8230: "RG32F", 0x822F: "RG16F", 0x8058: "RGBA8", 0x1908: "RGBA", 0x8C3A: "R11G11B10F", 0x8229: "R8", 0x822E: "R32F",
           0x8CAC: "D32F", 0x1902: "DEPTH", 0x81A5: "D16", 0x81A6: "D24", 0x88F0: "D24S8", 0x8CAD: "D32FS8"}

MADE = ("image2", "image3", "storage2", "storage3", "renderbuffer")


def read(path):
    began, rows = 0.0, []
    for line in open(path):
        f = line.split()
        if line.startswith("# began at"):
            began = float(f[3])
        elif len(f) == 5:
            rows.append((float(f[0]), f[1], f[2], int(f[3]), float(f[4])))
    return began, rows


def main(argv):
    began, rows = read(argv[0])
    blocks, size = [], None
    for t, call, what, size_bytes, ms in rows:
        if call in MADE:
            form, dims = what.split(":")
            w, h, d = map(int, dims.split("x"))
            # the game's own frame is made first at every size, its depth before its colour
            if call == "image2" and int(form, 16) in (0x1902, 0x8CAD) and size_bytes and (w, h) != size and (w > 640 or size is None):
                size = (w, h)
                blocks.append((t, size, [], []))
            if blocks and size_bytes:
                blocks[-1][2].append((call, FORMATS.get(int(form, 16), form), w, h, d, size_bytes))
        if blocks and (call == "link" or call not in MADE or ms >= 20):
            blocks[-1][3].append((t, call, what, ms))
    for t, (w, h), made, calls in blocks:
        total = sum(m[5] for m in made)
        links = sum(c[1] == "link" for c in calls)
        print(f"{t:9.3f} s  {w}x{h}: {len(made)} pictures, {total / 2**20:.1f} MB ({total / (w * h):.0f} bytes a pixel of the frame), {links} programs linked, {sum(c[3] for c in calls if c[1] != 'link'):.0f} ms in slow calls")
        if "--all" in argv:
            for (call, form, a, b, d, size_bytes), n in collections.Counter(made).items():
                print(f"             {n} x {call:12} {form:11} {a}x{b}x{d}  {size_bytes / 2**20:.2f} MB  {a / w:.3f} of the width")
        slow = collections.defaultdict(list)
        for _, call, what, ms in calls:
            if call != "link" or ms >= 20:
                slow[call].append(ms)
        for call, of in sorted(slow.items(), key=lambda s: -sum(s[1])):
            print(f"             {call}: {len(of)} times, {sum(of):.0f} ms, longest {max(of):.0f} ms")


if __name__ == "__main__":
    main(sys.argv[1:]) if len(sys.argv) > 1 else print(__doc__)
