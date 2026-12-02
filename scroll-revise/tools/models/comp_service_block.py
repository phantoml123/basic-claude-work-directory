"""L4, service block (docs/planet/17-buildings-by-component.md).

A one-storey building in the main wing's language: a skirt of separate angled plates over a dark inner skirt,
with hipped corners; a lower service wall (pipe channel, vents, enclosures, hatches, cameras) with chamfered
corners carrying piers; a chamfered cornice; a flat roof behind a low parapet, with the roof kit (L3) on it;
floodlamps at the corners; an airlock (L5) on one face if asked.

`base()` builds the part up to the cornice on any chamfered rectangle, so taller buildings (the tower) can stand
on it.
"""
import math
import random

from mathutils import Vector

import real as R
import fittings as F
import comp_airlock
import comp_roof
import comp_wing_end as WE

FOOT = (-9.0, 9.0, -5.0, 5.0)
VIEWS = {
    "day": ((17.0, -17.0, 3.0), (0.0, 0.0, 2.6), 28, False),
    "night": ((17.0, -17.0, 3.0), (0.0, 0.0, 2.6), 28, True),
    "top": ((12.0, -12.0, 14.0), (0.0, 0.0, 5.0), 28, False),
}
TOP = 6.3        # top of the cornice


def plan(e, x0, x1, y0, y1, k):
    """A rectangle with 45-degree chamfered corners, grown outward by e (CCW from the front left)."""
    k = k + e * (2 - math.sqrt(2))
    x0, x1, y0, y1 = x0 - e, x1 + e, y0 - e, y1 + e
    return [(x0 + k, y0), (x1 - k, y0), (x1, y0 + k), (x1, y1 - k), (x1 - k, y1), (x0 + k, y1), (x0, y1 - k), (x0, y0 + k)]


def ring(e, z, rect, k):
    return [(x, y, z) for (x, y) in plan(e, *rect, k)]


def faces(rect, k):
    p = plan(0.0, *rect, k)
    out = []
    names = ("front", "c1", "right", "c2", "back", "c3", "left", "c4")
    for i in range(8):
        a, b = Vector((*p[i], 0.0)), Vector((*p[(i + 1) % 8], 0.0))
        u = (b - a).normalized()
        out.append((names[i], a, u, Vector((u.y, -u.x, 0.0)), (b - a).length))
    return out


def base(M, rect, k=0.8, airlock_face=None, seed=5, top_wall=5.86, lamps=True):
    """Skirt, lower walls with services, corner piers and cornice on a chamfered rectangle (x0, x1, y0, y1)."""
    sk = R.hull("skirt", ring(1.0, -0.3, rect, k) + ring(1.0, 0.06, rect, k) + ring(0.92, 0.16, rect, k) + ring(0.3, 1.38, rect, k) +
                ring(0.16, 1.6, rect, k) + ring(-0.3, 1.6, rect, k) + ring(-0.3, -0.3, rect, k), M["skirt"], bev=0.025, seg=3)
    R.hull("skirt_in", ring(0.86, -0.3, rect, k) + ring(0.86, 0.1, rect, k) + ring(0.14, 1.56, rect, k) + ring(-0.3, 1.56, rect, k) +
           ring(-0.3, -0.3, rect, k), M["dark"], bev=0.02, seg=2)
    rnd = random.Random(seed)
    for (nm, o, u, n, ln) in faces(rect, k):
        if ln < 2.0:
            continue
        S = R.empty(f"skf_{nm}", WE.face_matrix(o, u, n))
        m = max(1, round(ln / 2.6))
        for j in range(1, m):
            s = ln * j / m
            R.cutter("skirt_gap", f"gap{nm}{j}", [(x, y, z) for x in (s - 0.05, s + 0.05) for y in (-1.4, 0.05) for z in (-0.5, 1.75)], S)
    R.cut(sk, "skirt_gap")
    for (nm, o, u, n, ln) in faces(rect, k):
        with R.group(f"lw_{nm}", matrix=WE.face_matrix(o, u, n)):
            wall = R.box(f"lwall_{nm}", 0.0, ln, 0.0, 0.6, 1.6, top_wall, M["wall"], bev=0.02)
            R.cutter("wall_cut", "groove", [(x, y, z) for x in (-1, ln + 1) for y in (-0.1, 0.035) for z in (4.66, 4.70)])
            if ln < 2.0:
                WE.corner_pier(ln / 2, M)
            else:
                WE.channel(M, ln)
                avoid = (ln / 2 - 2.2, ln / 2 + 4.2) if nm == airlock_face else None
                WE.services(M, ln, avoid=avoid, rnd=rnd, flip=nm in ("back", "left"))
            R.cut(wall, "wall_cut")
        if nm == airlock_face:
            mid = o + u * ln / 2
            with R.group("airlock", matrix=WE.face_matrix(mid, u, n)):
                comp_airlock.build(M)
    R.hull("cornice", ring(0.0, 5.84, rect, k) + ring(0.14, 5.96, rect, k) + ring(0.14, 6.18, rect, k) + ring(0.02, 6.30, rect, k) +
           ring(-0.6, 6.30, rect, k) + ring(-0.6, 5.84, rect, k), M["dark"], bev=0.012, seg=2)
    if lamps:
        for (nm, o, u, n, ln) in faces(rect, k):
            if ln < 2.0:
                p = o + u * ln / 2 + n * 0.62
                F.floodlamp(f"cl{nm}", (p.x, p.y, 5.55), (n.x * 0.8, n.y * 0.8, -0.6), M, energy=900, size_deg=110)
                R.sweep(f"clb{nm}", R.chamfered_rect(0.07, 0.07, 0.012), (p.x - n.x * 0.62, p.y - n.y * 0.62, 5.72),
                        (p.x - n.x * 0.05, p.y - n.y * 0.05, 5.72), M["dark"], bev=0.004)
                R.cyl(f"clh{nm}", (p.x - n.x * 0.05, p.y - n.y * 0.05, 5.72), (p.x, p.y, 5.62), 0.025, M["dark"], verts=12)


def build(M, length=18.0, width=10.0, k=0.8, airlock="front", roof=True, seed=5):
    rect = (-length / 2, length / 2, -width / 2, width / 2)
    base(M, rect, k, airlock_face=airlock, seed=seed)
    # the roof: a deck inside a low parapet
    parapet(M, rect, k, TOP)
    if roof:
        with R.group("roofkit"):
            comp_roof.build(M, x0=rect[0] + 0.7, x1=rect[1] - 0.7, y0=rect[2] + 0.7, y1=rect[3] - 0.7, z=TOP + 0.04, seed=seed)


def parapet(M, rect, k, z, h=0.6):
    """A hollow parapet round a flat roof at z, with a dark coping."""
    p = R.hull("parapet", ring(-0.02, z - 0.02, rect, k) + ring(-0.02, z + h - 0.06, rect, k), M["pier"], bev=0.015, seg=2)
    c = R.hull("coping", ring(0.03, z + h - 0.06, rect, k) + ring(0.03, z + h + 0.05, rect, k), M["dark"], bev=0.01, seg=2)
    R.cutter("parapet_cut", "inner", ring(-0.3, z + 0.03, rect, k) + ring(-0.3, z + h + 0.5, rect, k))
    R.cut(p, "parapet_cut")
    R.cut(c, "parapet_cut")
