"""L9, vertical tank (docs/planet/17-buildings-by-component.md).

A domed cylinder held in a steel frame, on a skirt on a sintered plinth: welded shell courses (or a dark
insulating blanket held by straps), two ring girders tied by six columns with X-bracing in the lowest panel, a
caged ladder to a curved platform at the top, a manway and a relief valve on the dome, flanged nozzles with pipes
down to the ground, a level gauge standpipe, a floodlamp.

Local frame: the tank stands on the origin; z up.
"""
import math

from mathutils import Vector

import real as R
import fittings as F

Z0 = 1.6          # top of the skirt


def FOOT(r=3.0, **_):
    return (-r - 0.9, r + 0.9, -r - 0.9, r + 0.9)


def VIEWS(r=3.0, h=9.0, **_):
    c = (r * 4.2, -r * 4.8, 2.0)
    t = (0.0, 0.0, (Z0 + h) * 0.55)
    return {"day": (c, t, 28, False), "night": (c, t, 28, True),
            "top": ((r * 2.2, -r * 2.6, Z0 + h + 3.0), (0.0, 0.0, Z0 + h - 0.5), 30, False)}


def build(M, r=3.0, h=9.0, insulated=False, ladder_angle=0.0, nozzles=(200.0, 250.0)):
    zt = Z0 + h
    # plinth, base flange, anchor bolts
    R.cyl("plinth", (0, 0, -0.35), (0, 0, 0.22), r + 0.8, M["sinter"], verts=8, bev=0.04)
    skirt = R.lathe("skirt", [(0.0, 0.22), (r, 0.22), (r, Z0), (0.0, Z0)], M["skirt"], verts=64)
    R.lathe("baseflange", [(r - 0.05, 0.22), (r + 0.14, 0.22), (r + 0.14, 0.32), (r - 0.05, 0.32)], M["dark"], closed=True, verts=64)
    for i in range(24):
        a = 2 * math.pi * i / 24
        R.bolt(f"ab{i}", (math.cos(a) * (r + 0.07), math.sin(a) * (r + 0.07), 0.32), (0, 0, 1), M, size=0.02)
    # skirt access opening, facing the ladder side but offset
    ang = math.radians(ladder_angle + 55)
    d = Vector((math.cos(ang), math.sin(ang), 0))
    R.cutter("skirt_cut", "acc", [Vector((0, 0, z)) + d * rr + Vector((-d.y, d.x, 0)) * w for rr in (r - 0.3, r + 0.3)
                                  for w in (-0.45, 0.45) for z in (0.4, 1.4)])
    # shell
    if insulated:
        R.lathe("blanket", [(0.0, Z0), (r + 0.08, Z0), (r + 0.08, zt)] +
                [(math.cos(t) * (r + 0.08), zt + math.sin(t) * (r + 0.08) * 0.45) for t in [math.pi / 2 * i / 12 for i in range(1, 13)]],
                M["blanket"], verts=64)
        z = Z0 + 0.5
        while z < zt - 0.2:
            R.lathe(f"strap{z:.1f}", [(r + 0.07, z - 0.03), (r + 0.1, z - 0.03), (r + 0.1, z + 0.03), (r + 0.07, z + 0.03)],
                    M["steel"], closed=True, verts=64)
            z += 0.9
    else:
        n = max(2, round(h / 1.6))
        ch = h / n
        for i in range(n):
            R.lathe(f"course{i}", [(0.0, Z0 + i * ch), (r, Z0 + i * ch), (r, Z0 + (i + 1) * ch), (0.0, Z0 + (i + 1) * ch)],
                    M["tank"], verts=64, sharp=30)
        R.lathe("head", [(0.0, zt)] + [(math.cos(t) * r, zt + math.sin(t) * r * 0.45) for t in
                                       [math.pi / 2 * (1 - i / 16) for i in range(17)]][::-1][:-1] + [(r, zt)],
                M["tank"], verts=64)
    # ring girders and the frame
    hz = r * (0.45 if not insulated else 0.5)
    rings = (Z0 + h * 0.36, zt - 0.3)
    ro = r + (0.1 if insulated else 0.02)
    for k, z in enumerate(rings):
        R.lathe(f"girder{k}", [(ro, z - 0.2), (ro + 0.3, z - 0.2), (ro + 0.3, z + 0.2), (ro, z + 0.2)], M["truss"], closed=True, verts=64)
        R.lathe(f"girderlip{k}", [(ro + 0.3, z - 0.24), (ro + 0.34, z - 0.24), (ro + 0.34, z + 0.24), (ro + 0.3, z + 0.24)], M["truss"],
                closed=True, verts=64)
    cols = [math.radians(ladder_angle + 30 + 60 * i) for i in range(6)]
    rc = ro + 0.5
    for i, a in enumerate(cols):
        d = Vector((math.cos(a), math.sin(a), 0))
        p0, p1 = d * rc + Vector((0, 0, 0.22)), d * rc + Vector((0, 0, rings[1] + 0.3))
        R.sweep(f"col{i}", R.ibeam_section(0.26, 0.22, 0.03, 0.02), p0, p1, M["truss"], up=tuple(d), bev=0.004, seg=1)
        R.hull(f"colbp{i}", [p0 + d * dr + Vector((-d.y, d.x, 0)) * dt + Vector((0, 0, dz)) for dr in (-0.22, 0.22) for dt in (-0.22, 0.22)
                             for dz in (0.0, 0.04)], M["steel"], bev=0.004)
        for z in rings:
            R.hull(f"colk{i}{z:.1f}", [d * rr + Vector((-d.y, d.x, 0)) * t + Vector((0, 0, z + dz)) for rr in (ro + 0.3, rc)
                                       for t in (-0.1, 0.1) for dz in (-0.16, 0.16)], M["truss"], bev=0.004)
        # X-bracing rods in the lowest panel
        b = cols[(i + 1) % 6]
        e = Vector((math.cos(b), math.sin(b), 0))
        for (za, zb) in ((0.5, rings[0] - 0.3), (rings[0] - 0.3, 0.5)):
            R.cyl(f"xb{i}{za:.1f}", d * rc + Vector((0, 0, za)), e * rc + Vector((0, 0, zb)), 0.025, M["steel"], verts=8)
    R.cut(skirt, "skirt_cut")
    E = R.empty("accE", R.place_matrix((math.cos(ang) * (r - 0.16), math.sin(ang) * (r - 0.16), 0), math.degrees(ang) + 90))
    R.box("accdoor", -0.42, 0.42, -0.03, 0.03, 0.42, 1.38, M["dark"], E, bev=0.01)
    R.box("acchandle", 0.25, 0.29, -0.07, -0.03, 0.8, 1.0, M["steel"], E, bev=0.004)
    # ladder and top platform
    la = math.radians(ladder_angle)
    dl = Vector((math.cos(la), math.sin(la), 0))
    F.ladder("ladder", dl * (ro + 0.65) + Vector((0, 0, 0.22)), zt + 0.05, (dl.x, dl.y), M)
    F.ring_platform("top", (0, 0), r - 0.1, ro + 1.25, la - 0.55, la + 0.55, zt + 0.05, M)
    F.floodlamp("lamp", dl * (ro + 1.1) + Vector((0, 0, zt + 1.2)), (dl.x * 0.6, dl.y * 0.6, -0.8), M, energy=700)
    # dome fittings: manway and relief valve
    R.cyl("manway", (0, 0, zt + hz - 0.1), (0, 0, zt + hz + 0.35), 0.35, M["dark"], verts=28, bev=0.01)
    R.cyl("manwayf", (0, 0, zt + hz + 0.35), (0, 0, zt + hz + 0.42), 0.42, M["dark"], verts=28, bev=0.008)
    for i in range(12):
        a = 2 * math.pi * i / 12
        R.bolt(f"mwb{i}", (math.cos(a) * 0.38, math.sin(a) * 0.38, zt + hz + 0.42), (0, 0, 1), M, size=0.014)
    rv = Vector((math.cos(la + 2.4), math.sin(la + 2.4), 0)) * r * 0.5
    R.cyl("relief", rv + Vector((0, 0, zt + hz * 0.7)), rv + Vector((0, 0, zt + hz + 0.6)), 0.08, M["steel"], verts=16)
    R.cyl("reliefv", rv + Vector((0, 0, zt + hz + 0.6)), rv + Vector((0, 0, zt + hz + 0.85)), 0.14, M["dark"], verts=16, bev=0.01)
    # side nozzles with pipes down and out
    for k, ad in enumerate(nozzles):
        a = math.radians(ladder_angle + ad)
        dn = Vector((math.cos(a), math.sin(a), 0))
        zn = Z0 + 0.9 + k * 0.6
        p0 = dn * (r + 0.02) + Vector((0, 0, zn))
        p1 = dn * (r + 0.4) + Vector((0, 0, zn))
        R.cyl(f"nz{k}", p0 - dn * 0.1, p1, 0.11, M["steel"], verts=20)
        R.cyl(f"nzf{k}", p1, p1 + dn * 0.06, 0.2, M["dark"], verts=24, bev=0.006)
        R.tube(f"np{k}", [p1 + dn * 0.06, p1 + dn * 0.7, dn * (r + 0.76) + Vector((0, 0, 0.9)), dn * (r + 4.2) + Vector((0, 0, 0.9))],
               0.1, M["steel"], bend=0.35)
        R.box(f"nps{k}", *sorted(((dn * (r + 2.8)).x - 0.2, (dn * (r + 2.8)).x + 0.2)), *sorted(((dn * (r + 2.8)).y - 0.2,
              (dn * (r + 2.8)).y + 0.2)), -0.1, 0.78, M["truss"], bev=0.01)
    # level gauge standpipe
    ag = math.radians(ladder_angle - 70)
    dg = Vector((math.cos(ag), math.sin(ag), 0))
    for z in (Z0 + 0.6, zt - 0.6):
        R.cyl(f"lgc{z:.1f}", dg * (r + 0.02) + Vector((0, 0, z)), dg * (r + 0.3) + Vector((0, 0, z)), 0.04, M["steel"], verts=12)
    R.cyl("lgp", dg * (r + 0.3) + Vector((0, 0, Z0 + 0.4)), dg * (r + 0.3) + Vector((0, 0, zt - 0.4)), 0.06, M["steel"], verts=16)
    R.cyl("lgi", dg * (r + 0.3) + Vector((0, 0, Z0 + 2.0)), dg * (r + 0.3) + Vector((0, 0, Z0 + 2.0 + (h - 2.4) * 0.62)), 0.064,
          M["strip"], verts=16)
