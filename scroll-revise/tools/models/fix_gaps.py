"""Close the gap under turning parts that hang in the air: a dish or vane on a spin_ pivot whose lowest point by its axis
is above the top of what's under it gets a stem down to it (on the pivot, so it turns with the part).

    python3 tools/models/fix_gaps.py app/src/main/assets/game/models [--check]
"""
import glob
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
from glbedit import Glb, Prim  # noqa: E402
from solar_struts import cylinder  # noqa: E402

GAP = 0.01
AXIS = 0.03


def fix(path, check=False):
    m = Glb(path)
    nodes = m.g["nodes"]
    par = m.parents()
    names = {n.get("name", ""): i for i, n in enumerate(nodes)}
    done = []
    for name, sp in names.items():
        # (The Assembler's gantry stands on posts at its ends: its tool hangs over the turntable on purpose.)
        if not name.startswith("spin_") or "gantry" in name or f"stem_{name}" in names:
            continue

        def under(i):
            while True:
                if i == sp:
                    return True
                if i not in par:
                    return False
                i = par[i]

        part, rest = [], []
        for i, w in m.mesh_nodes():
            v = np.concatenate([p.attrs["POSITION"] for p in m.meshes[nodes[i]["mesh"]]]) @ w[:3, :3].T + w[:3, 3]
            (part if under(i) else rest).append(v)
        if not part or not rest:
            continue
        part, rest = np.concatenate(part), np.concatenate(rest)
        c = m.world(sp)[:3, 3]
        on_axis = part[np.hypot(part[:, 0] - c[0], part[:, 2] - c[2]) < AXIS]
        bottom = on_axis[:, 1].min() if len(on_axis) else part[:, 1].min()
        below = rest[(np.hypot(rest[:, 0] - c[0], rest[:, 2] - c[2]) < AXIS) & (rest[:, 1] < bottom + 0.002)]
        if not len(below):
            continue
        top = below[:, 1].max()
        gap = bottom - top
        if gap <= GAP:
            continue
        done.append(f"{name}: {gap * 100:.1f} cm")
        if check:
            continue
        inv = np.linalg.inv(m.world(sp))
        a = inv[:3, :3] @ np.array([c[0], top - 0.004, c[2]]) + inv[:3, 3]
        b = inv[:3, :3] @ np.array([c[0], bottom + 0.008, c[2]]) + inv[:3, 3]
        pos, nrm, tris = cylinder(a, b, r=0.011)
        metal = next((i for i, mt in enumerate(m.g["materials"]) if mt.get("name") == "sb_metal"), 0)
        node = m.add_node(f"stem_{name}", sp)
        m.add_mesh(node, [Prim(metal, {"POSITION": pos, "NORMAL": nrm}, tris)])
    if done and not check:
        m.save(path)
    return done


if __name__ == "__main__":
    check = "--check" in sys.argv
    for f in sorted(glob.glob(os.path.join(sys.argv[1], "*.glb"))):
        got = fix(f, check)
        if got:
            print(os.path.basename(f), got)
