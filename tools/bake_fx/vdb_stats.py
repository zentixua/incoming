"""Flame statistics of OpenVDB frames for bake.py flame-vdb, outside Blender when its build has no openvdb module.

    python3 tools/bake_fx/vdb_stats.py <frame.vdb> … → JSON on stdout: flame bounding box (voxels, flame > 0.05) over all
    frames, and the flame field's burning values (every one above 0.05) for the temperature scale.

Needs OpenVDB's Python module (openvdb, or a distribution's pyopenvdb) and numpy. Loading the system OpenVDB inside a
distribution's Blender beside its own copy crashes Blender, so bake.py runs this in its own process."""
import json
import sys

import numpy as np

try:
    import openvdb
except ImportError:
    import pyopenvdb as openvdb


def stats(files, field="flames", level=0.05):
    lo, hi, burning = [1 << 30] * 3, [-(1 << 30)] * 3, []
    for f in files:
        g = openvdb.read(f, field)
        if g.activeVoxelCount() == 0:
            continue
        a, b = g.evalActiveVoxelBoundingBox()
        arr = np.zeros((b[0] - a[0] + 1, b[1] - a[1] + 1, b[2] - a[2] + 1), np.float32)
        g.copyToArray(arr, ijk=a)
        burning.append(arr[arr > level])
        idx = np.argwhere(arr > level)
        if idx.size:
            lo = [min(lo[i], int(idx[:, i].min()) + a[i]) for i in range(3)]
            hi = [max(hi[i], int(idx[:, i].max()) + a[i]) for i in range(3)]
    values = np.concatenate(burning) if burning else np.zeros(1, np.float32)
    return {"lo": lo, "hi": hi, "percentiles": {str(p): float(np.percentile(values, p)) for p in range(50, 100)}}


if __name__ == "__main__":
    json.dump(stats(sys.argv[1:]), sys.stdout)
