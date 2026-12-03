"""L10, horizontal tank (docs/planet/17-buildings-by-component.md).

A pressure tank lying on its side: a cylinder in welded courses with domed ends, on two steel saddles bolted to
printed plinths; a manway on top with its bolted cover; nozzles with blind flanges; a level gauge (a glass tube in
a frame along one end, lit); a relief valve; a short walkway with a ladder along the top. Bare or insulated.

Local frame: the tank's axis runs along x, centred on the origin; the ground is z = 0.
"""
import math

from mathutils import Vector

import real as R
import fittings as F


def FOOT(r=1.6, length=9.0, **_):
    return (-length / 2 - r * 0.6 - 0.5, length / 2 + r * 0.6 + 0.5, -r - 0.8, r + 0.8)


def VIEWS(r=1.6, length=9.0, **_):
    return {"day": ((length * 0.8, -length * 0.9, 3.0), (0.0, 0.0, r + 0.6), 28, False),
            "night": ((length * 0.8, -length * 0.9, 3.0), (0.0, 0.0, r + 0.6), 28, True)}


def build(M, r=1.6, length=9.0, insulated=False, walkway=True):
    zc = r + 0.9
    mat = M["blanket"] if insulated else M["tank"]
    hl = length / 2
    R.cyl("shell", (-hl, 0, zc), (hl, 0, zc), r, mat, verts=40)
    for sx in (-1, 1):
        prof = [(r, 0.0)] + [(r * math.cos(a), sx * r * 0.45 * math.sin(a)) for a in [math.pi / 2 * k / 10 for k in range(1, 11)]]
        o = R.lathe(f"head{sx}", prof + [(0.0, 0.0)], mat, verts=40)
        o.matrix_world = R.frame_matrix(Vector((sx * hl, 0, zc)), Vector((0, 1, 0)), Vector((0, 0, 1)), Vector((1, 0, 0)))
    if not insulated:
        for k in range(1, int(length / 1.8)):
            x = -hl + k * 1.8
            R.cyl(f"seam{k}", (x - 0.01, 0, zc), (x + 0.01, 0, zc), r + 0.004, M["dark"], verts=40)
    else:
        for k in range(1, int(length / 0.9)):
            x = -hl + k * 0.9
            R.cyl(f"strap{k}", (x - 0.025, 0, zc), (x + 0.025, 0, zc), r + 0.012, M["steel"], verts=40)
    for x in (-hl * 0.6, hl * 0.6):
        R.box(f"plinth{x:.1f}", x - 0.45, x + 0.45, -r * 0.8, r * 0.8, -0.3, 0.25, M["printed"], bev=0.015)
        R.hull(f"saddle{x:.1f}", [Vector((x + dx, y, z)) for dx in (-0.14, 0.14) for (y, z) in ((-r * 0.75, 0.25), (r * 0.75, 0.25), (-r * 0.7, zc - r * 0.55),
                                                                                         (r * 0.7, zc - r * 0.55))], M["truss"], bev=0.01)
        for y in (-r * 0.55, r * 0.55):
            R.bolt(f"sb{x:.1f}{y:.1f}", (x, y, 0.25), (0, 0, 1), M, size=0.03)
    # manway and relief valve on top
    R.cyl("manway", (0.0, 0.0, zc + r - 0.1), (0.0, 0.0, zc + r + 0.3), 0.32, M["steel"], verts=24)
    R.cyl("mancover", (0.0, 0.0, zc + r + 0.3), (0.0, 0.0, zc + r + 0.38), 0.42, M["dark"], verts=24, bev=0.006)
    for k in range(12):
        a = 2 * math.pi * k / 12
        R.bolt(f"mb{k}", (0.37 * math.cos(a), 0.37 * math.sin(a), zc + r + 0.38), (0, 0, 1), M, size=0.018)
    R.cyl("relief", (hl * 0.4, 0.0, zc + r - 0.1), (hl * 0.4, 0.0, zc + r + 0.5), 0.07, M["steel"], verts=14)
    R.cyl("reliefb", (hl * 0.4, 0.0, zc + r + 0.5), (hl * 0.4, 0.0, zc + r + 0.75), 0.12, M["dark"], verts=14, bev=0.01)
    # nozzles on the side
    for k, x in enumerate((-hl * 0.75, -hl * 0.3, hl * 0.2)):
        p = Vector((x, -r, zc - r * 0.4 + k * 0.2))
        R.cyl(f"nz{k}", p + Vector((0, 0.1, 0)), p + Vector((0, -0.35, 0)), 0.08, M["steel"], verts=14)
        R.cyl(f"nzf{k}", p + Vector((0, -0.35, 0)), p + Vector((0, -0.4, 0)), 0.15, M["dark"], verts=16, bev=0.004)
    # level gauge at the +x end
    gx = hl + r * 0.45 + 0.15
    R.box("gframe", gx - 0.05, gx + 0.05, -0.1, 0.1, zc - r + 0.2, zc + r - 0.2, M["truss"], bev=0.004)
    R.cyl("gtube", (gx + 0.06, 0, zc - r + 0.3), (gx + 0.06, 0, zc + r - 0.3), 0.025, M["glass"], verts=10)
    R.cyl("glevel", (gx + 0.06, 0, zc - r + 0.3), (gx + 0.06, 0, zc + r * 0.2), 0.018, M["status"], verts=10)
    for z in (zc - r + 0.25, zc + r - 0.25):
        R.tube(f"gpipe{z:.1f}", [Vector((gx + 0.06, 0, z)), Vector((hl + 0.1, 0, z))], 0.025, M["steel"])
    # walkway along the top
    if walkway:
        F.platform("walk", -hl * 0.5, hl * 0.3, r * 0.35, r * 0.35 + 0.8, zc + r + 0.05, M)
        F.railing("wrail", [(-hl * 0.5, r * 0.35 + 0.75), (hl * 0.3, r * 0.35 + 0.75)], zc + r + 0.05, M, spacing=1.2)
        F.ladder("wlad", (-hl * 0.5 - 0.35, r * 0.75, 0.25), zc + r + 0.05, (-1, 0), M, cage=False)
