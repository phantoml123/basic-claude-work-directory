"""Vent stack (docs/planet/17-buildings-by-component.md, Water Plant and Fuel Refinery).

A tall stack that vents what the refinery can't keep (and burns off nothing: there is no air to burn in): a tapered
steel stack in flanged sections on a base frame bolted to a printed plinth; two ring platforms with railings,
joined by a caged ladder; the vent line rising up the side on stand-offs; at the top a flare tip and a frosted
collar where the cold gas leaves; beacons at the top and the upper platform.

Local frame: the stack stands on the origin.
"""
import math

from mathutils import Vector

import real as R
import fittings as F


def FOOT(**_):
    return (-2.2, 2.2, -2.2, 2.2)


def VIEWS(h=24.0, **_):
    return {"day": ((9.0, -12.0, 3.0), (0.0, 0.0, h * 0.5), 24, False),
            "night": ((9.0, -12.0, 3.0), (0.0, 0.0, h * 0.5), 24, True),
            "top": ((4.0, -5.0, h + 2.0), (0.0, 0.0, h - 1.5), 28, False)}


def build(M, h=24.0):
    R.cyl("plinth", (0, 0, -0.3), (0, 0, 0.4), 1.9, M["printed"], verts=8, bev=0.03)
    for k in range(4):
        a = math.pi / 4 + k * math.pi / 2
        c = Vector((math.cos(a) * 1.2, math.sin(a) * 1.2, 0.4))
        R.hull(f"bleg{k}", [c + Vector((dx, dy, 0)) for dx in (-0.12, 0.12) for dy in (-0.12, 0.12)] +
               [Vector((math.cos(a) * 0.5 + dx, math.sin(a) * 0.5 + dy, 3.0)) for dx in (-0.1, 0.1) for dy in (-0.1, 0.1)], M["truss"], bev=0.01)
        R.box(f"bplate{k}", c.x - 0.25, c.x + 0.25, c.y - 0.25, c.y + 0.25, 0.4, 0.44, M["truss"], bev=0.004)
    R.cyl("base", (0, 0, 0.4), (0, 0, 3.2), 0.62, M["tank"], verts=32, bev=0.01)
    secs = [(3.2, 10.0, 0.55, 0.5), (10.0, 17.0, 0.5, 0.44), (17.0, h - 1.2, 0.44, 0.38)]
    for i, (z0, z1, r0, r1) in enumerate(secs):
        R.cyl(f"sec{i}", (0, 0, z0), (0, 0, z1), r0, M["tank"], verts=32, r1=r1)
        R.cyl(f"fl{i}", (0, 0, z0 - 0.06), (0, 0, z0 + 0.06), r0 + 0.1, M["dark"], verts=32, bev=0.006)
    R.cyl("collar", (0, 0, h - 1.2), (0, 0, h - 0.2), 0.42, M["frosted_tip"], verts=32, bev=0.01)
    R.cyl("tip", (0, 0, h - 0.2), (0, 0, h + 0.4), 0.3, M["dark"], verts=24, r1=0.36)
    for k in range(6):
        a = 2 * math.pi * k / 6
        R.box(f"wind{k}", -0.02, 0.02, 0.0, 0.25, h - 0.15, h + 0.35, M["truss"], bev=0.0).matrix_world = \
            R.frame_matrix(Vector((math.cos(a) * 0.34, math.sin(a) * 0.34, 0)), Vector((-math.sin(a), math.cos(a), 0)), Vector((math.cos(a), math.sin(a), 0)),
                           Vector((0, 0, 1)))
    for (z, r) in ((9.5, 0.51), (h - 2.0, 0.41)):
        F.ring_platform(f"pf{z:.0f}", (0.0, 0.0), r + 0.05, r + 1.05, 0.0, 2 * math.pi - 0.01, z, M)
    F.ladder("lad", (0.0, -0.95, 0.4), h - 2.0, (0, -1), M, cage=True)
    z = 4.0
    while z < h - 2.5:
        r = 0.55 - 0.17 * (z - 3.2) / (h - 4.4)
        for sx in (-0.22, 0.22):
            R.cyl(f"lso{z:.1f}{sx}", (sx, -0.95, z), (sx, -r, z), 0.015, M["truss"], verts=6)
        z += 2.4
    R.tube("vline", [Vector((0.9, 0.0, 0.5)), Vector((0.9, 0.0, h - 2.6)), Vector((0.45, 0.0, h - 2.2))], 0.1, M["steel"], bend=0.3)
    z = 2.0
    while z < h - 3.0:
        R.box(f"vso{z:.1f}", 0.4, 1.0, -0.06, 0.06, z - 0.04, z + 0.04, M["truss"], bev=0.004)
        z += 3.0
    F.beacon("bc_top", (0.0, 0.42, h + 0.0), M, size=1.4)
    F.beacon("bc_pf", (0.0, 1.5, 9.5), M, size=1.2)
