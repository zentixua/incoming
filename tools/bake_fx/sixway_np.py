"""Six-way light maps of a whole simulation frame without Blender: numpy ray marching on the voxel grid.

  blender --background --factory-startup --python tools/bake_fx/sixway_np.py -- <out folder> --vdb <folder> --kind <name>
          --frames a,b,… [--tau T] [--albedo W] [--g G] [--size N]

Writes <out>/<kind>/<side>_<frame>.npy (RGBA float32, the same layout as bake.py clubs-vdb renders) and meta.json, so
pack_plume.py (or pack.py) reads them like a Cycles bake. Why not Cycles: one 192-pixel six-light frame took 8 min on a
shared 4-core cloud host; this takes seconds. The six lights are axis-aligned, so the light's transmittance to every
voxel is one cumulative sum along an axis; the view is orthographic along +y (side view), right = +x, up = +z, as in
bake.py. Light: single scattering with the Henyey–Greenstein phase plus the octave approximation of multiple scattering
(Wrenninge, Kulla, Lundqvist 2013, "Oz: the great and volumetric", SIGGRAPH talk; Hillaire 2016 Frostbite course):
octave i scatters a^i of the light with phase g·c^i and sees the extinction b^i, a = b = c = 0.5, four octaves.
Albedo 0.55 and asymmetry 0.55 as bake.py (soot/dust between). Every frame has one optical depth: the median projected
optical depth over the silhouette is --tau (bake.py: 12); opacity and colour belong to the mod.
"""
import glob, json, math, os, re, sys
import numpy as np

argv = sys.argv[sys.argv.index("--") + 1:]
OUT = os.path.abspath(argv[0])
arg = lambda k, d=None: argv[argv.index(k) + 1] if k in argv else d
SRC, KIND = arg("--vdb"), arg("--kind", "plume")
PICKS = [int(x) for x in arg("--frames").split(",")]
TAU, ALBEDO, G = float(arg("--tau", 12)), float(arg("--albedo", 0.55)), float(arg("--g", 0.55))
SIZE = int(arg("--size", 256))
OCTAVES, A, B, C = 4, 0.3, 0.5, 0.5
# light travels along these directions (bake.py LIGHTS): "right" comes from +x and travels −x
LIGHTS = {"right": (-1, 0, 0), "left": (1, 0, 0), "top": (0, 0, -1), "bottom": (0, 0, 1), "front": (0, 1, 0), "back": (0, -1, 0)}
VIEW = np.array([0, -1, 0])  # toward the camera (camera on −y looking +y)


def hg(g, cos):
    return (1 - g * g) / (4 * math.pi * (1 + g * g - 2 * g * cos) ** 1.5)


def optical_to(sig, d):
    """Optical depth from the light's entry side to each voxel centre along direction d (axis-aligned)."""
    ax = int(np.nonzero(d)[0][0])
    s = sig if d[ax] > 0 else np.flip(sig, ax)
    t = np.cumsum(s, axis=ax) - 0.5 * s
    return t if d[ax] > 0 else np.flip(t, ax)


def main():
    import openvdb
    files = sorted(glob.glob(os.path.join(SRC, "*.vdb")), key=lambda f: int(re.findall(r"(\d+)\.vdb$", f)[0]))
    os.makedirs(os.path.join(OUT, KIND), exist_ok=True)
    # one box over all picks: frames keep the simulation's own scale and place (the packer crops per frame)
    boxes = {}
    for i in PICKS:
        d = openvdb.read(files[i - 1], "density")
        a, b = d.evalActiveVoxelBoundingBox()
        arr = np.zeros((b[0] - a[0] + 1, b[1] - a[1] + 1, b[2] - a[2] + 1), np.float32)
        d.copyToArray(arr, ijk=a)
        boxes[i] = (np.array(a), arr)
    lo = np.min([a for a, _ in boxes.values()], 0)
    hi = np.max([a + np.array(r.shape) for a, r in boxes.values()], 0)
    meta_frames = []
    for i in PICKS:
        a, arr = boxes[i]
        full = np.zeros(hi - lo, np.float32)
        o = a - lo
        full[o[0]:o[0] + arr.shape[0], o[1]:o[1] + arr.shape[1], o[2]:o[2] + arr.shape[2]] = np.maximum(arr, 0)
        proj = full.sum(axis=1)
        sil = proj > 0.05 * proj.max()
        k = TAU / float(np.median(proj[sil]))
        sig = full * k
        view_tau = optical_to(sig, np.array([0, 1, 0]))  # camera side is −y: light reaching the eye crosses the voxels in front
        tview = np.exp(-view_tau)
        alpha = 1 - np.exp(-sig.sum(axis=1))
        for name, dl in LIGHTS.items():
            dl = np.array(dl, float)
            tl = optical_to(sig, dl.astype(int))
            # scattering toward the eye: light direction dl, view direction VIEW; scattering angle cos = dl·VIEW
            cos = float(np.dot(dl, VIEW))
            src = np.zeros_like(sig)
            for n in range(OCTAVES):
                src += (A ** n) * hg(G * C ** n, cos) * np.exp(-(B ** n) * tl)
            rad = (ALBEDO * sig * src * tview).sum(axis=1) * 4 * math.pi  # sun of strength π in bake.py: white Lambert wall = 1
            rad = rad * 0.25  # π·(1/4π)·4π scale matches Cycles' sun of strength π on a unit albedo (checked against bake_t)
            img = np.stack([rad, rad, rad, alpha], -1)  # x, z
            img = np.transpose(img, (1, 0, 2))[::-1]  # rows = z from the top, columns = x
            np.save(os.path.join(OUT, KIND, f"{name}_{i:03d}.npy"), img.astype(np.float32))
        meta_frames.append(round(k, 5))
        print("sixway frame", i, "sigma", round(k, 4), "shape", full.shape, flush=True)
    with open(os.path.join(OUT, KIND, "meta.json"), "w") as f:
        json.dump({"source": SRC, "picks": PICKS, "scale": [1.0] * len(PICKS), "tau": TAU, "view": "side", "mirror": False, "round": False,
                   "wedge": 0.0, "albedo": ALBEDO, "g": G, "renderer": "sixway_np", "box_lo": lo.tolist(), "box_hi": hi.tolist(),
                   "sigma": meta_frames}, f)


main()
