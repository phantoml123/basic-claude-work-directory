"""L13, covered conveyor (docs/planet/17-buildings-by-component.md).

A belt in a truss gallery under a curved cover, on trestles: two side trusses (chords, verticals and diagonals), a
walkway beside the belt, the belt on troughing idlers just visible at the open ends, the cover a run of dark
curved sheets with joint straps, and A-frame trestles on printed pads every few metres (taller as the gallery
climbs). A head pulley housing at the top end.

Local frame: the gallery runs along x from (0, 0, z0) to (length, 0, z1); z0 and z1 are its floor heights.
"""
import math

from mathutils import Vector

import real as R

W = 1.5         # gallery width
TD = 1.2        # truss depth


def FOOT(length=20.0, **_):
    return (-0.8, length + 0.8, -1.4, 1.4)


def VIEWS(length=20.0, z0=1.0, z1=7.0, **_):
    return {"day": ((length * 0.55, -14.0, 4.0), (length * 0.5, 0.0, (z0 + z1) / 2), 26, False),
            "end": ((length + 3.5, -3.0, z1 + 0.6), (length - 1.0, 0.0, z1 + 0.6), 28, False)}


def build(M, length=20.0, z0=1.0, z1=7.0, spacing=8.0, head=True):
    a, b = Vector((0, 0, z0)), Vector((length, 0, z1))
    d = (b - a).normalized()

    def at(s, y, dz=0.0):
        p = a + (b - a) * s
        return Vector((p.x, y, p.z + dz))

    n = max(2, int(length / 1.6))
    for sy in (-1, 1):
        y = sy * W / 2
        for (dz, nm) in ((0.0, "bot"), (TD, "top")):
            R.hull(f"{nm}{sy}", [at(s, y + t, dz + u) for s in (0.0, 1.0) for t in (-0.06, 0.06) for u in (-0.08, 0.08)], M["truss"], bev=0.006)
        for i in range(n + 1):
            s = i / n
            R.hull(f"vert{sy}{i}", [at(s, y + t, u) + d * v for t in (-0.04, 0.04) for u in (0.0, TD) for v in (-0.04, 0.04)], M["truss"], bev=0.004)
            if i < n:
                p, q = (at(s, y, 0.0), at((i + 1) / n, y, TD)) if i % 2 == 0 else (at(s, y, TD), at((i + 1) / n, y, 0.0))
                R.cyl(f"diag{sy}{i}", p, q, 0.03, M["galv"], verts=8)
    # floor, belt and walkway
    R.hull("floor", [at(s, y, u) for s in (0.0, 1.0) for y in (-W / 2, W / 2) for u in (-0.04, 0.0)], M["grate"], bev=0.003, seg=1)
    R.hull("belt", [at(s, y, u) for s in (0.0, 1.0) for y in (-0.55, 0.15) for u in (0.42, 0.46)], M["rubber"], bev=0.003, seg=1)
    for i in range(int(length / 1.2) + 1):
        s = i * 1.2 / length
        R.hull(f"idl{i}", [at(s, y, u) + d * v for y in (-0.6, 0.2) for u in (0.3, 0.4) for v in (-0.03, 0.03)], M["dark"], bev=0.002)
    # cover: curved sheets
    m = int(length / 1.5)
    for i in range(m):
        s0, s1 = i / m, (i + 1) / m - 0.004
        pts = []
        for k in range(9):
            ang = math.pi * k / 8
            y = -math.cos(ang) * (W / 2 + 0.08)
            u = TD + 0.05 + math.sin(ang) * 0.55
            for s in (s0, s1):
                pts.append(at(s, y, u))
                pts.append(at(s, y * 0.97, u - 0.03))
        R.hull(f"cov{i}", pts, M["roof"], bev=0.004, seg=1)
        R.hull(f"strap{i}", [at(s1, -math.cos(math.pi * k / 8) * (W / 2 + 0.1), TD + 0.05 + math.sin(math.pi * k / 8) * 0.57) + d * v
                             for k in range(9) for v in (-0.02, 0.02)], M["dark"], bev=0.002)
    # trestles
    nt = max(1, int(length / spacing))
    for j in range(nt + 1):
        s = min(0.98, max(0.02, j / nt))
        p = at(s, 0.0, 0.0)
        h = p.z - 0.05
        if h < 0.6:
            continue
        for sy in (-1, 1):
            R.cyl(f"tl{j}{sy}", Vector((p.x, sy * (W / 2 + 0.6 + h * 0.08), 0.1)), Vector((p.x, sy * W / 2, h)), 0.09, M["truss"], verts=10)
            R.box(f"tp{j}{sy}", p.x - 0.35, p.x + 0.35, sy * (W / 2 + 0.6 + h * 0.08) - 0.35, sy * (W / 2 + 0.6 + h * 0.08) + 0.35, -0.2, 0.1,
                  M["printed"], bev=0.01)
        R.box(f"tx{j}", p.x - 0.08, p.x + 0.08, -W / 2 - 0.1, W / 2 + 0.1, h - 0.1, h, M["truss"], bev=0.004)
        if h > 3.0:
            R.cyl(f"tbx{j}", Vector((p.x, -(W / 2 + 0.5), 0.6)), Vector((p.x, W / 2 + 0.05, h * 0.7)), 0.04, M["galv"], verts=8)
    if head:
        e = at(1.0, 0.0, 0.0)
        R.box("headhouse", e.x - 0.2, e.x + 1.6, -W / 2 - 0.25, W / 2 + 0.25, e.z - 0.4, e.z + TD + 0.9, M["armour"], bev=0.03)
        R.cyl("headmot", Vector((e.x + 0.8, W / 2 + 0.25, e.z + 0.6)), Vector((e.x + 0.8, W / 2 + 0.8, e.z + 0.6)), 0.2, M["dark"], verts=18, bev=0.01)
