"""L18, antenna mast (docs/planet/17-buildings-by-component.md).

A communications mast: a slim lattice on a printed footing, a dish on an elevation-over-azimuth mount at the top
with its feed on struts, two whip antennas and a beacon on outriggers, a cable run down one leg into an equipment
box at the foot.

Local frame: the mast stands on the origin; the dish looks toward azimuth `az` and elevation `el` (degrees).
"""
import math

from mathutils import Vector

import real as R
import fittings as F
import comp_solar_mast as SM


def FOOT(**_):
    return (-1.6, 2.2, -1.6, 1.6)


def VIEWS(height=12.0, **_):
    return {"day": ((8.0, -10.0, 3.0), (0.0, 0.0, height * 0.6), 26, False),
            "night": ((8.0, -10.0, 3.0), (0.0, 0.0, height * 0.6), 26, True)}


def build(M, height=12.0, dish=2.6, az=-40.0, el=25.0):
    R.cyl("foot", (0, 0, -0.3), (0, 0, 0.35), 1.2, M["printed"], verts=8, bev=0.03)
    w, corner = SM.lattice(M, "a", height, 0.45, 0.28, r_leg=0.045, z0=0.35, panel=1.1)
    R.box("cap", -0.4, 0.4, -0.4, 0.4, height, height + 0.15, M["truss"], bev=0.01)
    # az/el mount and dish
    R.cyl("azdrum", (0, 0, height + 0.15), (0, 0, height + 0.6), 0.3, M["dark"], verts=24, bev=0.01)
    a, e = math.radians(az), math.radians(el)
    look = Vector((math.cos(a) * math.cos(e), math.sin(a) * math.cos(e), math.sin(e)))
    c = Vector((0, 0, height + 1.1)) + look * 0.5
    R.box("yoke", -0.08, 0.08, -0.35, 0.35, height + 0.6, height + 1.2, M["truss"], bev=0.01)
    prof = [(0.0, 0.0)] + [(dish / 2 * k / 12, (dish / 2 * k / 12) ** 2 / (4 * dish * 0.38)) for k in range(1, 13)]
    shell = R.lathe("dish", prof + [(dish / 2, prof[-1][1] - 0.04), (0.0, -0.04)], M["upper"], verts=48)
    shell.matrix_world = R.frame_matrix(c, look.cross(Vector((0, 0, 1))).normalized(), look.cross(look.cross(Vector((0, 0, 1)))).normalized() * -1, look)
    f = c + look * dish * 0.38
    for k in range(3):
        t = k * 2 * math.pi / 3
        side = look.cross(Vector((0, 0, 1))).normalized()
        up = side.cross(look).normalized()
        q = c + (side * math.cos(t) + up * math.sin(t)) * dish * 0.42 + look * prof[-1][1] * 0.8
        R.cyl(f"strut{k}", q, f, 0.015, M["truss"], verts=6)
    R.cyl("feed", f - look * 0.1, f + look * 0.12, 0.08, M["dark"], verts=14)
    # whips and beacon on outriggers
    for k, (dx, dy) in enumerate(((0.9, 0.0), (-0.9, 0.0))):
        p = Vector((dx, dy, height - 0.6))
        R.cyl(f"orig{k}", Vector((0, 0, height - 0.6)), p, 0.03, M["truss"], verts=8)
        R.cyl(f"whip{k}", p, p + Vector((0, 0, 2.2)), 0.008, M["steel"], verts=6, r1=0.004)
    F.beacon("beacon", (0.0, 0.6, height + 0.15), M, size=1.2)
    # equipment box and cable
    R.rbox("ebox", 0.9, 1.8, -0.4, 0.4, 0.0, 1.2, M["dark"], radius=0.02, seg=3)
    R.cyl("est", (1.35, -0.41, 1.05), (1.35, -0.416, 1.05), 0.012, M["status"], verts=10)
    cn = corner(0, height - 0.4)
    R.tube("cable", [Vector((cn.x + 0.06, cn.y - 0.06, height - 0.4)), Vector((0.5, -0.5, 0.6)), Vector((0.95, -0.2, 0.6))], 0.025, M["rubber"], bend=0.3)
