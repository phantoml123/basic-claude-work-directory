"""Hold the Solar Array's panels on: struts from the mount on its head out to each panel's hub, behind the panels.

From level 2 the array is a cluster of hexagonal panels round the mount, and seen from above (as the game shows it)
nothing joins them to the mast: they look as if they float. This adds a strut behind each outer panel, from the mount
to the middle of the panel's back, on the part that turns and tilts towards the Sun, so the struts move with the panels.

    python3 tools/models/solar_struts.py app/src/main/assets/game/models
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
from glbedit import Glb, Prim  # noqa: E402

RADIUS = 0.009
SIDES = 8


def cylinder(a, b, r=RADIUS, sides=SIDES):
    """A closed tube from a to b: positions, normals, triangles."""
    axis = b - a
    length = np.linalg.norm(axis)
    z = axis / length
    x = np.cross(z, [0, 1, 0] if abs(z[1]) < 0.9 else [1, 0, 0])
    x /= np.linalg.norm(x)
    y = np.cross(z, x)
    pos, nrm, tris = [], [], []
    for k in range(sides):
        ang = 2 * np.pi * k / sides
        d = np.cos(ang) * x + np.sin(ang) * y
        pos += [a + d * r, b + d * r]
        nrm += [d, d]
    for k in range(sides):
        i, j = 2 * k, 2 * ((k + 1) % sides)
        tris += [[i, j, i + 1], [i + 1, j, j + 1]]
    # End caps.
    for end, sign in ((a, -1), (b, 1)):
        c = len(pos)
        pos.append(end)
        nrm.append(z * sign)
        ring = []
        for k in range(sides):
            ang = 2 * np.pi * k / sides
            pos.append(end + (np.cos(ang) * x + np.sin(ang) * y) * r)
            nrm.append(z * sign)
            ring.append(len(pos) - 1)
        for k in range(sides):
            t = [c, ring[k], ring[(k + 1) % sides]]
            tris.append(t if sign > 0 else [t[0], t[2], t[1]])
    return np.array(pos, np.float32), np.array(nrm, np.float32), np.array(tris, np.int64)


def fix(path):
    m = Glb(path)
    nodes = m.g["nodes"]
    names = {n.get("name", ""): i for i, n in enumerate(nodes)}
    if "struts" in names:
        return "already done"
    sun = next(i for n, i in names.items() if n.startswith("sun_"))
    panels = names.get("panels", sun)
    inv = np.linalg.inv(m.world(panels))

    def local_points(node):
        w = inv @ m.world(node)
        return np.concatenate([p.attrs["POSITION"] @ w[:3, :3].T + w[:3, 3] for p in m.meshes[nodes[node]["mesh"]]])

    mount = local_points(names["mount"]).mean(0)
    hexes = sorted({n.split("_")[0] for n in names if n.startswith("hex") and n.endswith("_glass")})
    if len(hexes) < 2:
        return "one panel: nothing to do"
    metal = next(i for i, mt in enumerate(m.g["materials"]) if mt.get("name") == "sb_gunmetal")
    pos, nrm, tris = [], [], []
    for h in hexes:
        glass = local_points(names[h + "_glass"])
        c = glass.mean(0)
        if np.linalg.norm(c - mount) < 0.06:
            continue  # the panel on the mount itself
        # The panel's plane, and which side is its back (where its ribs are).
        _, _, vt = np.linalg.svd(glass - c)
        normal = vt[2]
        ribs = [names[k] for k in names if k.startswith(h + "_rib") and "mesh" in nodes[names[k]]]
        back_ref = np.concatenate([local_points(r) for r in ribs]).mean(0) if ribs else mount
        if (back_ref - c) @ normal > 0:
            normal = -normal
        back = -normal
        a = mount + back * 0.02
        b = c + back * 0.022
        p, n, t = cylinder(a, b)
        tris.append(t + sum(len(q) for q in pos))
        pos.append(p)
        nrm.append(n)
    node = m.add_node("struts", panels)
    m.add_mesh(node, [Prim(metal, {"POSITION": np.concatenate(pos), "NORMAL": np.concatenate(nrm)}, np.concatenate(tris))])
    m.save(path)
    return f"{len(pos)} struts"


if __name__ == "__main__":
    folder = sys.argv[1]
    for lv in (1, 2, 3, 4):
        print(f"solar_{lv}:", fix(os.path.join(folder, f"solar_{lv}.glb")))
