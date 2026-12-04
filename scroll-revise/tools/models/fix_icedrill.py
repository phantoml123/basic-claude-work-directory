"""Give the Ice Miner's heated drill a borehole to go down into.

The drill head (motor, heater coil and core, on bob_drill) plunges as it works, and the coil went straight down
through the solid deck. This puts a dark borehole in the deck under it, with a metal collar round the rim, so the coil
slides down into the hole. (The deck stays as it was: the hole is a dark disc a hair above it, which hides the coil
below the deck from above, and the collar hides the join.)

    python3 tools/models/fix_icedrill.py app/src/main/assets/game/models
"""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
from glbedit import Glb, Prim  # noqa: E402

SIDES = 40


def disc(r, y, material):
    pos = [[0, y, 0]] + [[r * math.cos(2 * math.pi * k / SIDES), y, r * math.sin(2 * math.pi * k / SIDES)] for k in range(SIDES)]
    tris = [[0, 1 + (k + 1) % SIDES, 1 + k] for k in range(SIDES)]
    return Prim(material, {"POSITION": np.array(pos, np.float32), "NORMAL": np.tile([0, 1, 0], (len(pos), 1)).astype(np.float32)},
                np.array(tris, np.int64))


def collar(r0, r1, y0, y1, material):
    """A flat ring wall: inner and outer sides, and a top."""
    pos, nrm, tris = [], [], []

    def ring(r, y, n):
        out = []
        for k in range(SIDES + 1):
            a = 2 * math.pi * k / SIDES
            pos.append([r * math.cos(a), y, r * math.sin(a)])
            nrm.append(n(a))
            out.append(len(pos) - 1)
        return out

    def band(a, b, flip):
        for k in range(SIDES):
            t1 = [a[k], b[k], b[k + 1]]
            t2 = [a[k], b[k + 1], a[k + 1]]
            for t in (t1, t2):
                tris.append([t[0], t[2], t[1]] if flip else t)

    out_dir = lambda a: [math.cos(a), 0, math.sin(a)]  # noqa: E731
    in_dir = lambda a: [-math.cos(a), 0, -math.sin(a)]  # noqa: E731
    up = lambda a: [0, 1, 0]  # noqa: E731
    band(ring(r1, y0, out_dir), ring(r1, y1, out_dir), True)
    band(ring(r0, y0, in_dir), ring(r0, y1, in_dir), False)
    band(ring(r0, y1, up), ring(r1, y1, up), True)
    return Prim(material, {"POSITION": np.array(pos, np.float32), "NORMAL": np.array(nrm, np.float32)}, np.array(tris, np.int64))


def fix(path):
    m = Glb(path)
    nodes = m.g["nodes"]
    names = {n.get("name", ""): i for i, n in enumerate(nodes)}
    if "borehole" in names:
        return "already done"
    pv = names["bob_drill"]
    par = m.parents()
    c = m.world(pv)[:3, 3]

    def under(i):
        while True:
            if i == pv:
                return True
            if i not in par:
                return False
            i = par[i]

    moving = np.concatenate([np.concatenate([p.attrs["POSITION"] for p in m.meshes[nodes[i]["mesh"]]]) @ w[:3, :3].T + w[:3, 3]
                             for i, w in m.mesh_nodes() if under(i)])
    bottom = moving[:, 1].min()
    low = moving[moving[:, 1] < bottom + 0.03]
    radius = np.hypot(low[:, 0] - c[0], low[:, 2] - c[2]).max()
    # The deck's top round the drill: the highest static surface straight down at the rim of the hole-to-be (rays cast
    # at a ring of points, so big triangles spanning the deck are measured where they are, not by their middles).
    hole = radius + 0.008
    tris = []
    for i, w in m.mesh_nodes():
        if under(i):
            continue
        for p in m.meshes[nodes[i]["mesh"]]:
            v = p.attrs["POSITION"] @ w[:3, :3].T + w[:3, 3]
            tris.append(v[p.tris])
    tris = np.concatenate(tris)
    a, b, cc = tris[:, 0], tris[:, 1], tris[:, 2]
    det = (b[:, 2] - cc[:, 2]) * (a[:, 0] - cc[:, 0]) + (cc[:, 0] - b[:, 0]) * (a[:, 2] - cc[:, 2])
    ok = np.abs(det) > 1e-12
    deck = -1.0
    for k in range(12):
        x = c[0] + (hole + 0.006) * math.cos(2 * math.pi * k / 12)
        z = c[2] + (hole + 0.006) * math.sin(2 * math.pi * k / 12)
        l1 = ((b[:, 2] - cc[:, 2]) * (x - cc[:, 0]) + (cc[:, 0] - b[:, 0]) * (z - cc[:, 2])) / np.where(ok, det, 1)
        l2 = ((cc[:, 2] - a[:, 2]) * (x - cc[:, 0]) + (a[:, 0] - cc[:, 0]) * (z - cc[:, 2])) / np.where(ok, det, 1)
        l3 = 1 - l1 - l2
        hit = ok & (l1 >= -1e-9) & (l2 >= -1e-9) & (l3 >= -1e-9)
        y = l1 * a[:, 1] + l2 * b[:, 1] + l3 * cc[:, 1]
        y = y[hit & (y < bottom + 0.06)]
        if len(y):
            deck = max(deck, float(y.max()))
    dark = next(i for i, mt in enumerate(m.g["materials"]) if mt.get("name", "").endswith("_dark"))
    metal = next(i for i, mt in enumerate(m.g["materials"]) if mt.get("name") in ("sb_metal", "sb_gunmetal"))
    root = m.roots()[0]
    rw = m.world(root)
    node = m.add_node("borehole", root, translation=(np.linalg.inv(rw) @ np.r_[c[0], 0, c[2], 1])[:3].tolist())
    m.add_mesh(node, [disc(hole, deck + 0.0015, dark), collar(hole, hole + 0.013, deck, deck + 0.012, metal)])
    m.save(path)
    return f"hole radius {hole:.3f} at deck {deck:.3f} (coil foot {bottom:.3f})"


if __name__ == "__main__":
    folder = sys.argv[1]
    for lv in (1, 2, 3, 4):
        print(f"ice_miner_{lv}:", fix(os.path.join(folder, f"ice_miner_{lv}.glb")))
