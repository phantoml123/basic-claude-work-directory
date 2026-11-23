"""Take the square foundation slabs off the older models (buildings stand straight on the ground, no slabs), in place.

These five were built before the round, slab-less look and can't be rebuilt here without Blender, so the exported
files are edited instead: the slab, and the hazard stripes, lamps and bolts along its edges, are cut out, and the
building is lowered by the slab's height so it stands where the slab's top was.

    python3 tools/models/fix_slabs.py app/src/main/assets/game/models
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
from glbedit import Glb, pieces  # noqa: E402

SLAB_TOP = 0.07
#: How high the slab's trim (stripes, lamps, bolts) stands above it.
TRIM = 0.035
#: How far in from the slab's edge its trim goes.
EDGE = 0.085
#: Small flat things lying on the slab (painted lines and lettering, lamp bases, frost patches): no taller than this
#: above it and no wider than FLAT_SIZE.
FLAT = 0.022
FLAT_SIZE = 0.25
TYPES = ("cryo_vault", "defence", "flux_tap", "ring_station", "shipyard")


def fix(path):
    m = Glb(path)
    # The slab's size: everything's footprint (the slab is the widest thing at ground level).
    lo, hi = np.full(2, 1e9), np.full(2, -1e9)
    for i, w in m.mesh_nodes():
        for p in m.meshes[m.g["nodes"][i]["mesh"]]:
            v = p.attrs["POSITION"] @ w[:3, :3].T + w[:3, 3]
            low = v[v[:, 1] <= SLAB_TOP + 1e-3]
            if len(low):
                lo = np.minimum(lo, low[:, [0, 2]].min(0))
                hi = np.maximum(hi, low[:, [0, 2]].max(0))
    half = np.maximum(np.abs(lo), np.abs(hi))
    cut = 0
    for i, w in m.mesh_nodes():
        for k, p in enumerate(m.meshes[m.g["nodes"][i]["mesh"]]):
            v = p.attrs["POSITION"] @ w[:3, :3].T + w[:3, 3]
            t = v[p.tris]  # (n, 3, 3)
            top = t[:, :, 1].max(1)
            c = t.mean(1)
            near_edge = (np.abs(c[:, 0]) > half[0] - EDGE) | (np.abs(c[:, 2]) > half[1] - EDGE)
            slab = top <= SLAB_TOP + 5e-4
            trim = (top <= SLAB_TOP + TRIM) & near_edge
            drop = slab | trim
            # Whole small pieces lying flat on the slab.
            lab = pieces(v, p.tris)
            for piece in np.unique(lab[~drop]):
                sel = lab == piece
                pts = v[p.tris[sel].ravel()]
                size = (pts.max(0) - pts.min(0))[[0, 2]].max()
                if pts[:, 1].max() <= SLAB_TOP + FLAT and size <= FLAT_SIZE:
                    drop |= sel
            cut += int(drop.sum())
            m.meshes[m.g["nodes"][i]["mesh"]][k] = p.keep(~drop)
    # Lower everything onto the ground.
    for r in m.roots():
        for c in m.g["nodes"][r].get("children", []):
            m.translate(c, (0, -SLAB_TOP, 0))
    # Nodes left with nothing in them (the slab itself) go.
    m.save(path)
    return cut, half


if __name__ == "__main__":
    folder = sys.argv[1]
    for name in sorted(os.listdir(folder)):
        if name.endswith(".glb") and name.rsplit("_", 1)[0] in TYPES:
            cut, half = fix(os.path.join(folder, name))
            print(f"{name}: slab {2 * half[0]:.2f} x {2 * half[1]:.2f}, {cut} triangles cut")
