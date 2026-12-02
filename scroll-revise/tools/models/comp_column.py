"""L11, process column (docs/planet/17-buildings-by-component.md).

A tall slim column on a skirt and plinth, in welded courses with a domed top: curved platforms at intervals on
alternating sides, joined by caged ladders; a pipe riser on stand-off brackets from the base to the top, with a
bend over into the head; side nozzles; a davit arm at the top for lifting; a beacon.

Local frame: the column stands on the origin.
"""
import math

from mathutils import Vector

import real as R
import fittings as F


def FOOT(r=0.9, **_):
    return (-r - 1.4, r + 1.4, -r - 1.4, r + 1.4)


def VIEWS(r=0.9, h=18.0, **_):
    return {"day": ((9.0, -11.0, 2.0), (0.0, 0.0, h * 0.5), 26, False),
            "night": ((9.0, -11.0, 2.0), (0.0, 0.0, h * 0.5), 26, True),
            "top": ((4.0, -5.0, h + 1.0), (0.0, 0.0, h - 1.5), 30, False)}


def build(M, r=0.9, h=18.0, turn=0.0):
    z0 = 1.2
    zt = z0 + h
    t = math.radians(turn)
    R.cyl("plinth", (0, 0, -0.3), (0, 0, 0.2), r + 0.7, M["sinter"], verts=8, bev=0.03)
    R.lathe("skirt", [(0.0, 0.2), (r + 0.06, 0.2), (r, z0), (0.0, z0)], M["skirt"], verts=40)
    R.lathe("bflange", [(r, 0.2), (r + 0.16, 0.2), (r + 0.16, 0.28), (r, 0.28)], M["dark"], closed=True, verts=40)
    for i in range(12):
        a = 2 * math.pi * i / 12
        R.bolt(f"ab{i}", (math.cos(a) * (r + 0.1), math.sin(a) * (r + 0.1), 0.28), (0, 0, 1), M, size=0.018)
    n = max(3, round(h / 1.8))
    ch = h / n
    for i in range(n):
        R.lathe(f"course{i}", [(0.0, z0 + i * ch), (r, z0 + i * ch), (r, z0 + (i + 1) * ch), (0.0, z0 + (i + 1) * ch)], M["tank"],
                verts=40, sharp=30)
    R.lathe("head", [(r, zt)] + [(math.cos(a) * r, zt + math.sin(a) * r * 0.5) for a in [math.pi / 2 * i / 10 for i in range(1, 11)]],
            M["tank"], verts=40)
    # platforms on alternating sides, with ladders between
    levels = [z0 + h * f for f in (0.28, 0.56, 0.84)] + [zt + 0.1]
    prev = 0.2
    for k, z in enumerate(levels):
        a = t + (0.0 if k % 2 == 0 else math.pi * 0.9)
        F.ring_platform(f"pf{k}", (0, 0), r + 0.02, r + 1.15, a - 0.95, a + 0.95, z, M)
        al = a - 0.75
        dl = Vector((math.cos(al), math.sin(al), 0))
        F.ladder(f"ld{k}", dl * (r + 0.55) + Vector((0, 0, prev)), z, (dl.x, dl.y), M, cage=True)
        prev = z
    # pipe riser on stand-offs, bending over into the head
    ar = t + math.pi * 0.45
    dr = Vector((math.cos(ar), math.sin(ar), 0))
    R.tube("riser", [dr * (r + 0.4) + Vector((0, 0, 0.8)), dr * (r + 0.4) + Vector((0, 0, zt + 0.6)), dr * (r * 0.35) + Vector((0, 0, zt + 0.6)),
                     dr * (r * 0.35) + Vector((0, 0, zt + 0.2))], 0.11, M["steel"], bend=0.4)
    R.tube("riserin", [dr * (r + 0.4) + Vector((0, 0, 0.8)), dr * (r + 0.4) + Vector((0, 0, 0.5)), dr * (r + 2.6) + Vector((0, 0, 0.5))],
           0.11, M["steel"], bend=0.3)
    z = 2.0
    while z < zt:
        R.hull(f"rso{z:.1f}", [dr * rr + Vector((-dr.y, dr.x, 0)) * s + Vector((0, 0, z + dz)) for rr in (r - 0.02, r + 0.4)
                               for s in (-0.05, 0.05) for dz in (-0.04, 0.04)], M["dark"], bev=0.003)
        R.cyl(f"rcl{z:.1f}", dr * (r + 0.4) + Vector((0, 0, z - 0.05)), dr * (r + 0.4) + Vector((0, 0, z + 0.05)), 0.135, M["dark"], verts=16)
        z += 2.4
    # side nozzles with blind flanges
    for k, (ad, zn) in enumerate(((1.3, z0 + h * 0.4), (-1.9, z0 + h * 0.7), (2.4, z0 + 1.2))):
        dn = Vector((math.cos(t + ad), math.sin(t + ad), 0))
        p = dn * r + Vector((0, 0, zn))
        R.cyl(f"nz{k}", p - dn * 0.05, p + dn * 0.32, 0.09, M["steel"], verts=16)
        R.cyl(f"nzf{k}", p + dn * 0.32, p + dn * 0.38, 0.16, M["dark"], verts=20, bev=0.005)
    # davit at the top
    dd = Vector((math.cos(t + 2.0), math.sin(t + 2.0), 0))
    base = dd * (r + 0.15) + Vector((0, 0, zt - 0.3))
    R.cyl("davitp", base, base + Vector((0, 0, 2.2)), 0.07, M["truss"], verts=12)
    R.tube("davita", [base + Vector((0, 0, 2.2)), base + Vector((0, 0, 2.45)), base + dd * 1.4 + Vector((0, 0, 2.45))], 0.06, M["truss"], bend=0.25)
    R.cyl("davith", base + dd * 1.4 + Vector((0, 0, 2.4)), base + dd * 1.4 + Vector((0, 0, 2.0)), 0.015, M["steel"], verts=8)
    F.beacon("beacon", (0, 0, zt + r * 0.5), M)
