"""Mark how far each sun-tracking part can tilt, in place: sun_<name> becomes sun_<name>_t<degrees>.

Solar panels and mirror dishes turn to the Sun and tilt up to face it. A part pivots about its mount, so tilting it
too far would put its edge in the ground: this works out the most it can tilt beyond how it was modelled (keeping a
little clearance) and writes that into its name for the game (WorldRenderer) to read.

    python3 tools/models/fix_suns.py app/src/main/assets/game/models
"""
import math
import os
import re
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
from glbedit import Glb  # noqa: E402

CLEARANCE = 0.03


def fix(path):
    m = Glb(path)
    out = []
    for i, n in enumerate(m.g["nodes"]):
        name = n.get("name", "")
        if not name.startswith("sun_") or re.search(r"_t\d+$", name):
            continue
        pivot = m.world(i)
        # Everything under the pivot, in the pivot's own space.
        pts = []
        stack = list(n.get("children", []))
        while stack:
            c = stack.pop()
            stack += m.g["nodes"][c].get("children", [])
            if "mesh" in m.g["nodes"][c]:
                local = np.linalg.inv(pivot) @ m.world(c)
                for p in m.meshes[m.g["nodes"][c]["mesh"]]:
                    pts.append(p.attrs["POSITION"] @ local[:3, :3].T + local[:3, 3])
        if not pts:
            continue
        pts = np.concatenate(pts)
        best = 0
        for deg in range(0, 81):
            a = math.radians(deg)
            # A tilt about the pivot's X axis, leaning it further towards +Z (the way the parts are modelled to lean).
            y = pts[:, 1] * math.cos(a) - pts[:, 2] * math.sin(a)
            if pivot[1, 3] + y.min() < CLEARANCE:
                break
            best = deg
        n["name"] = f"{name}_t{best}"
        out.append(n["name"])
    if out:
        m.save(path)
    return out


if __name__ == "__main__":
    folder = sys.argv[1]
    for f in sorted(os.listdir(folder)):
        if f.startswith(("solar_", "concentrator_")) and f.endswith(".glb"):
            print(f, fix(os.path.join(folder, f)))
