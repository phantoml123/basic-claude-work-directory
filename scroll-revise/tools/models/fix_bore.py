"""Make the Regolith Bore's auger a real auger: two solid helical blades fixed to the shaft, running up to the housing.

The flights were two coils of separate beads standing about a centimetre off the shaft, with loose ends below the
housing: as the bore spun they read as springs floating round it, not part of the drill. This replaces them (on every
level) with two continuous blades swept along the same helices, welded into the shaft and ending flush under the
housing with a closed end, and runs the shaft up into the drill head, so the turning part is joined to the drill all
the way up. (The game no longer plunges the bore as it turns: see WorldRenderer.)

    python3 tools/models/fix_bore.py app/src/main/assets/game/models
"""
import math
import os
import re
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
from glbedit import Glb, Prim  # noqa: E402

R_IN = 0.044      # inside the shaft (radius 0.05), so the blade is fixed into it
R_OUT = 0.09
THICK = 0.011
STEPS_PER_TURN = 48


def blade(theta0, y0, y1, dtheta_dy, steps):
    """A helical blade from height y0 to y1 (angle theta0 at y0, turning dtheta_dy per unit height): flat-shaded."""
    pos, nrm, tris = [], [], []

    def corner(t, r, top):
        y = y0 + (y1 - y0) * t
        a = theta0 + dtheta_dy * (y - y0)
        return np.array([r * math.cos(a), y + (THICK / 2 if top else -THICK / 2), r * math.sin(a)])

    def quad(a, b, c, d):
        # Both sides of the face, each with its own normal: the game culls back faces, so whichever side is towards the
        # camera is drawn, lit the right way.
        for tri in ((a, b, c), (a, c, d)):
            n = np.cross(tri[1] - tri[0], tri[2] - tri[0])
            ln = np.linalg.norm(n)
            if ln < 1e-12:
                continue
            for order, sign in (((0, 1, 2), 1), ((0, 2, 1), -1)):
                base = len(pos)
                pos.extend(tri[o] for o in order)
                nrm.extend([sign * n / ln] * 3)
                tris.append([base, base + 1, base + 2])

    for k in range(steps):
        t0, t1 = k / steps, (k + 1) / steps
        ib0, ob0, it0, ot0 = corner(t0, R_IN, False), corner(t0, R_OUT, False), corner(t0, R_IN, True), corner(t0, R_OUT, True)
        ib1, ob1, it1, ot1 = corner(t1, R_IN, False), corner(t1, R_OUT, False), corner(t1, R_IN, True), corner(t1, R_OUT, True)
        quad(it0, ot0, ot1, it1)      # top face
        quad(ib0, ib1, ob1, ob0)      # bottom face
        quad(ob0, ob1, ot1, ot0)      # outer edge
        quad(ib0, it0, it1, ib1)      # inner edge (inside the shaft)
    for t, flip in ((0.0, True), (1.0, False)):
        ib, ob, it, ot = corner(t, R_IN, False), corner(t, R_OUT, False), corner(t, R_IN, True), corner(t, R_OUT, True)
        if flip:
            quad(ib, ob, ot, it)
        else:
            quad(ib, it, ot, ob)
    p = np.array(pos, np.float32)
    n = np.array(nrm, np.float32)
    return p, n, np.array(tris, np.int64)


def fix(path):
    m = Glb(path)
    nodes = m.g["nodes"]
    names = {n.get("name", ""): i for i, n in enumerate(nodes)}
    if "flight" in names:
        return "already done"
    sp = names["spin_bore"]
    spw = m.world(sp)
    inv = np.linalg.inv(spw)
    par = m.parents()

    def under(i):
        while i in par:
            i = par[i]
            if i == sp:
                return True
        return False

    # The old flights: each helix's beads, to fit the new blades to, then dropped.
    helices = {}
    material = None
    for nm, i in names.items():
        mm = re.match(r"flute(\d+)_(\d+)$", nm)
        if not mm or "mesh" not in nodes[i]:
            continue
        w = m.world(i)
        for p in m.meshes[nodes[i]["mesh"]]:
            v = p.attrs["POSITION"] @ w[:3, :3].T + w[:3, 3]
            c = v.mean(0)
            helices.setdefault(int(mm.group(1)), []).append((int(mm.group(2)), math.atan2(c[2], c[0]), c[1]))
            material = p.material
            p.tris = p.tris[:0]
    shaft_top = None
    for nm, i in names.items():
        if nm.startswith("shaft") and "mesh" in nodes[i]:
            w = m.world(i)
            shaft_top = max(float((p.attrs["POSITION"] @ w[:3, :3].T + w[:3, 3])[:, 1].max()) for p in m.meshes[nodes[i]["mesh"]])
            shaft = i
    # What's above the auger on its axis: the housing's bottom (where the blades stop) and the head's plate (where the
    # shaft goes up to).
    housing_bottom, head_bottom = None, None
    for i, w in m.mesh_nodes():
        if under(i) or i == sp:
            continue
        for p in m.meshes[nodes[i]["mesh"]]:
            v = p.attrs["POSITION"] @ w[:3, :3].T + w[:3, 3]
            r = np.hypot(v[:, 0] - spw[0, 3], v[:, 2] - spw[2, 3])
            ring = v[(r < R_OUT + 0.01) & (r > 0.055) & (v[:, 1] > shaft_top - 0.05)]
            if len(ring):
                housing_bottom = min(housing_bottom or 9, float(ring[:, 1].min()))
            core = v[(r < 0.04) & (v[:, 1] > shaft_top - 0.01)]
            if len(core):
                head_bottom = min(head_bottom or 9, float(core[:, 1].min()))
    top = (housing_bottom or shaft_top) - 0.004
    # The shaft, up into the head (or as it was if there's nothing above it).
    if head_bottom is not None and head_bottom > shaft_top:
        w = m.world(shaft)
        winv = np.linalg.inv(w)
        for p in m.meshes[nodes[shaft]["mesh"]]:
            v = p.attrs["POSITION"] @ w[:3, :3].T + w[:3, 3]
            v[v[:, 1] > shaft_top - 1e-4, 1] = head_bottom + 0.002
            p.attrs["POSITION"] = (v @ winv[:3, :3].T + winv[:3, 3]).astype(np.float32)
    pos, nrm, tris = [], [], []
    for h, beads in sorted(helices.items()):
        beads.sort()
        ang = np.unwrap([b[1] for b in beads])
        ys = np.array([b[2] for b in beads])
        k, a0 = np.polyfit(ys, ang, 1)
        bottom = spw[1, 3]
        theta0 = a0 + k * bottom
        steps = max(8, int(abs(k * (top - bottom)) / (2 * math.pi) * STEPS_PER_TURN))
        p, n, t = blade(theta0, bottom + THICK / 2, top - THICK / 2, k, steps)
        # Into the pivot's frame.
        p = (np.c_[p, np.ones(len(p))] @ inv.T)[:, :3]
        n = n @ inv[:3, :3].T
        tris.append(t + sum(len(q) for q in pos))
        pos.append(p.astype(np.float32))
        nrm.append(n.astype(np.float32))
    node = m.add_node("flight", sp)
    m.add_mesh(node, [Prim(material, {"POSITION": np.concatenate(pos), "NORMAL": np.concatenate(nrm)}, np.concatenate(tris))])
    m.save(path)
    return f"{len(helices)} blades from {spw[1, 3]:.3f} to {top:.3f}; shaft up to {head_bottom}"


if __name__ == "__main__":
    folder = sys.argv[1]
    for lv in (1, 2, 3, 4):
        print(f"drill_{lv}:", fix(os.path.join(folder, f"drill_{lv}.glb")))
