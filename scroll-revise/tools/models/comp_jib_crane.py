"""Jib crane (docs/planet/17-buildings-by-component.md, Hopper Port).

A slewing jib crane for loading hoppers: a printed base, a steel column with a slewing ring, a box-girder jib with
a hoist trolley running under it, a counterweight on the short arm, a hook block on ropes, an operator's control
box and beacons.

Local frame: the column stands on the origin; the jib points toward azimuth `slew` (degrees).
"""
import math

from mathutils import Vector

import real as R
import fittings as F


def FOOT(**_):
    return (-2.0, 2.0, -2.0, 2.0)


def VIEWS(**_):
    return {"day": ((12.0, -14.0, 5.0), (2.0, 0.0, 5.5), 26, False)}


def build(M, height=9.0, reach=11.0, slew=0.0, hook_r=8.0, hook_z=3.0):
    R.cyl("base", (0, 0, -0.3), (0, 0, 0.6), 1.6, M["printed"], verts=8, bev=0.03)
    R.cyl("col", (0, 0, 0.6), (0, 0, height), 0.55, M["tank"], verts=28, bev=0.01)
    R.cyl("colfl", (0, 0, 0.6), (0, 0, 0.75), 0.8, M["dark"], verts=28, bev=0.01)
    for k in range(10):
        a = 2 * math.pi * k / 10
        R.bolt(f"cb{k}", (0.7 * math.cos(a), 0.7 * math.sin(a), 0.75), (0, 0, 1), M, size=0.03)
    R.cyl("slewring", (0, 0, height), (0, 0, height + 0.35), 0.75, M["dark"], verts=28, bev=0.01)
    a = math.radians(slew)
    d = Vector((math.cos(a), math.sin(a), 0))
    s = Vector((-d.y, d.x, 0))
    zj = height + 0.35
    pts = []
    for (p, w, h) in ((-d * 3.0, 0.4, 0.9), (d * reach, 0.25, 0.5)):
        for sg in (-1, 1):
            for z in (0.0, h):
                pts.append(p + s * (sg * w) + Vector((0, 0, zj + z)))
    R.hull("jib", pts, M["armour"], bev=0.03)
    R.hull("cwt", [-d * f + s * w + Vector((0, 0, zj + z)) for f in (2.0, 3.0) for w in (-0.6, 0.6) for z in (-0.9, 0.0)], M["dark"], bev=0.04)
    R.box("cab", -0.5, 0.5, -0.5, 0.5, 0.0, 0.9, M["armour"], bev=0.03).location = Vector((0, 0, zj + 0.9)) - d * 0.3
    t = d * hook_r + Vector((0, 0, zj - 0.25))
    R.box("trolley", -0.35, 0.35, -0.35, 0.35, -0.3, 0.0, M["dark"], bev=0.02).location = t
    for k in (-1, 1):
        R.cyl(f"rope{k}", t + s * (k * 0.15) - Vector((0, 0, 0.3)), t + s * (k * 0.1) + Vector((0, 0, hook_z - t.z + 0.9)), 0.012, M["steel"], verts=6)
    hb = Vector((t.x, t.y, hook_z))
    R.box("block", -0.25, 0.25, -0.18, 0.18, 0.3, 0.9, M["dark"], bev=0.02).location = hb
    R.box("blockm", -0.26, 0.26, -0.19, 0.19, 0.55, 0.62, M["marking"], bev=0.0).location = hb
    R.tube("hook", [hb + Vector((0, 0, 0.3)), hb + Vector((0, 0, 0.05)), hb + d * 0.2 + Vector((0, 0, 0.0)), hb + d * 0.25 + Vector((0, 0, 0.2))], 0.04, M["steel"],
           bend=0.1)
    F.beacon("bc", d * (reach - 0.2) + Vector((0, 0, zj + 0.5)), M, size=1.3)
    F.junction_box("ctl", 0.6, 1.0, 1.2, 1.8, 0.56, M, outward=1)
    F.floodlamp("lamp", d * (reach * 0.5) + Vector((0, 0, zj - 0.1)), (0, 0, -1), M, energy=900)
