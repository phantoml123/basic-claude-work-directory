"""L8, pipe rack (docs/planet/17-buildings-by-component.md).

Steel portal frames every few metres along a straight run, carrying pipes on the lower beam and a cable tray on
the upper one: I-beam columns on base plates and sintered pads, cross beams with gussets, longitudinal ties,
knee braces, pipe shoes and U-bolts, insulated and bare pipes of different sizes, cables in the tray.

Local frame: the rack runs along x from 0 to `length`, centred on y = 0.
"""
import math

from mathutils import Vector

import real as R
import fittings as F


def FOOT(length=24.0, **_):
    return (-1.0, length + 1.0, -2.0, 2.0)


def VIEWS(length=24.0, **_):
    return {"day": ((length * 0.75, -9.0, 1.8), (length * 0.4, 0.0, 3.4), 28, False),
            "night": ((length * 0.75, -9.0, 1.8), (length * 0.4, 0.0, 3.4), 28, True),
            "close": ((4.5, -3.2, 3.6), (2.0, 0.0, 4.2), 32, False)}


PIPES = [(-1.0, 0.16, "blanket"), (-0.45, 0.12, "steel"), (0.0, 0.09, "steel"), (0.4, 0.07, "steel"), (0.75, 0.05, "steel")]


def build(M, length=24.0, spacing=6.0, h=4.4, w=2.6, ends=True, pipes=None):
    n = max(1, round(length / spacing))
    xs = [length * i / n for i in range(n + 1)]
    zb, zt = h, h + 1.6           # pipe beam and tray beam
    for i, x in enumerate(xs):
        for s in (-1, 1):
            y = s * w / 2
            R.box(f"pad{i}{s}", x - 0.45, x + 0.45, y - 0.45, y + 0.45, -0.3, 0.12, M["sinter"], bev=0.02)
            R.box(f"bp{i}{s}", x - 0.3, x + 0.3, y - 0.3, y + 0.3, 0.12, 0.16, M["steel"], bev=0.004)
            for (dx, dy) in ((-0.22, -0.22), (0.22, -0.22), (-0.22, 0.22), (0.22, 0.22)):
                R.bolt(f"bb{i}{s}{dx}{dy}", (x + dx, y + dy, 0.16), (0, 0, 1), M, size=0.016)
            R.sweep(f"col{i}{s}", R.ibeam_section(0.28, 0.24, 0.03, 0.02), (x, y, 0.16), (x, y, zt + 0.15), M["truss"], up=(1, 0, 0),
                    bev=0.004, seg=1)
            # knee braces under the beams
            for z in (zb, zt):
                R.sweep(f"kn{i}{s}{z}", [(-0.05, -0.04), (0.05, -0.04), (0.05, 0.04), (-0.05, 0.04)], (x, y - s * 0.12, z - 0.7),
                        (x, y - s * 0.7, z - 0.16), M["truss"], up=(1, 0, 0), bev=0.003, seg=1)
        for z in (zb, zt):
            R.sweep(f"beam{i}{z}", R.ibeam_section(0.3, 0.22, 0.03, 0.02), (x, -w / 2 - 0.15, z), (x, w / 2 + 0.15, z), M["truss"],
                    up=(0, 0, 1), bev=0.004, seg=1)
    # longitudinal ties at both levels and diagonal bracing in the end bays
    for s in (-1, 1):
        for z in (zb, zt):
            R.sweep(f"tie{s}{z}", R.ibeam_section(0.2, 0.14, 0.02, 0.015), (0, s * w / 2, z + 0.25), (length, s * w / 2, z + 0.25),
                    M["truss"], up=(0, 0, 1), bev=0.003, seg=1)
        for (xa, xb) in ((xs[0], xs[1]), (xs[-2], xs[-1])):
            R.cyl(f"xb{s}{xa}", (xa, s * w / 2, 0.4), (xb, s * w / 2, zb - 0.3), 0.03, M["steel"], verts=8)
            R.cyl(f"xc{s}{xa}", (xb, s * w / 2, 0.4), (xa, s * w / 2, zb - 0.3), 0.03, M["steel"], verts=8)
    # pipes on shoes
    for (y, r, mat) in (pipes or PIPES):
        z = zb + 0.15 + r + (0.06 if mat == "blanket" else 0.0)
        R.cyl(f"pipe{y}", (-0.6, y, z), (length + 0.6, y, z), r + (0.06 if mat == "blanket" else 0.0), M[mat], verts=24)
        if mat == "blanket":
            x = 0.4
            while x < length:
                R.cyl(f"band{y}{x:.1f}", (x - 0.025, y, z), (x + 0.025, y, z), r + 0.07, M["steel"], verts=24)
                x += 0.9
        for i, x in enumerate(xs):
            R.box(f"shoe{y}{i}", x - 0.12, x + 0.12, y - 0.04, y + 0.04, zb + 0.15, z - r * 0.7, M["dark"], bev=0.003)
            R.tube(f"ub{y}{i}", [(x, y - r - 0.02, zb + 0.15), (x, y - r - 0.02, z), (x, y, z + r + 0.07), (x, y + r + 0.02, z),
                                 (x, y + r + 0.02, zb + 0.15)], 0.008, M["steel"], bend=r * 0.9)
        # a flange pair half way along each span
        for i in range(n):
            xm = (xs[i] + xs[i + 1]) / 2 + (0.6 if i % 2 else -0.4)
            R.cyl(f"fl{y}{i}", (xm - 0.04, y, z), (xm + 0.04, y, z), r + 0.07 + (0.06 if mat == "blanket" else 0.0), M["dark"], verts=24,
                  bev=0.004)
    # cable tray on the upper beam
    R.sweep("tray", [(-0.4, 0.0), (0.4, 0.0), (0.4, 0.14), (0.38, 0.14), (0.38, 0.02), (-0.38, 0.02), (-0.38, 0.14), (-0.4, 0.14)],
            (-0.3, 0.0, zt + 0.15), (length + 0.3, 0.0, zt + 0.15), M["dark"], up=(0, 0, 1), bev=0.002, seg=1)
    for k in range(7):
        y = -0.3 + k * 0.1
        R.cyl(f"cab{k}", (-0.3, y, zt + 0.2), (length + 0.3, y, zt + 0.2), 0.028, M["rubber"], verts=10)
    # a floodlamp on every other column
    for i, x in enumerate(xs):
        if i % 2 == 1:
            F.floodlamp(f"lp{i}", (x, -w / 2 - 0.35, zt - 0.2), (0, -0.5, -0.85), M, energy=500)
