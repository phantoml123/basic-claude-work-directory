"""L14, radiator wing (docs/planet/17-buildings-by-component.md).

Heat leaves a lunar plant only by radiating it away, so coolant runs through rows of tall dark panels that stand
on edge (seeing cold sky on both faces, not the hot ground): each panel a thin slab in an edge frame with coolant
tubes running up both faces; panels hinged to I-beam posts between them; a supply header along the top and a
return header along the bottom with flexible hoses looping across each hinge; diagonal braces to the ground;
insulated feed and return lines down at one end.

Local frame: the wing runs along x from 0; the panels stand in the x-z plane at y = 0; the braces lean to +y.
"""
import math

from mathutils import Vector

import real as R

GAP = 0.3           # between a panel and the next post


def length(panels=4, pw=2.2):
    return panels * (pw + GAP) + GAP


def FOOT(panels=4, pw=2.2, **_):
    return (-0.5, length(panels, pw) + 0.5, -0.8, 2.0)


def VIEWS(panels=4, pw=2.2, ph=3.2, **_):
    Lw = length(panels, pw)
    return {"day": ((Lw * 0.9, -7.5, 2.0), (Lw * 0.45, 0.0, 2.4), 28, False),
            "night": ((Lw * 0.9, -7.5, 2.0), (Lw * 0.45, 0.0, 2.4), 28, True),
            "close": ((pw + 1.6, -2.4, 1.2), (pw + GAP / 2, 0.0, 1.3), 30, False)}


def build(M, panels=4, pw=2.2, ph=3.2, z0=0.9, feed=True):
    Lw = length(panels, pw)
    zt = z0 + ph
    posts = [k * (pw + GAP) + GAP / 2 for k in range(panels + 1)]
    # posts with base plates on pads, braces leaning back
    for k, x in enumerate(posts):
        R.sweep(f"post{k}", R.ibeam_section(0.2, 0.16, 0.016, 0.01), Vector((x, 0, 0.05)), Vector((x, 0, zt + 0.25)), M["truss"],
                up=(1, 0, 0), bev=0.004, seg=1)
        R.box(f"bp{k}", x - 0.2, x + 0.2, -0.2, 0.2, 0.0, 0.05, M["truss"], bev=0.005)
        R.box(f"pad{k}", x - 0.32, x + 0.32, -0.32, 0.32, -0.2, 0.0, M["printed"], bev=0.012)
        for dx in (-0.13, 0.13):
            for dy in (-0.13, 0.13):
                R.bolt(f"pb{k}{dx}{dy}", (x + dx, dy, 0.05), (0, 0, 1), M, size=0.018)
        if k % 2 == 0:
            R.cyl(f"br{k}", Vector((x, 0.1, zt - 0.6)), Vector((x, 1.6, 0.12)), 0.05, M["galv"], verts=10)
            R.box(f"brp{k}", x - 0.15, x + 0.15, 1.45, 1.8, -0.15, 0.06, M["printed"], bev=0.01)
        R.box(f"cap{k}", x - 0.1, x + 0.1, -0.1, 0.1, zt + 0.25, zt + 0.28, M["truss"], bev=0.004)
    # panels, hinged between posts
    for p in range(panels):
        a, b = posts[p] + GAP / 2, posts[p + 1] - GAP / 2
        R.box(f"panel{p}", a, b, -0.02, 0.02, z0, zt, M["radiator"], bev=0.004, seg=1)
        for (u0, u1, v0, v1) in ((a - 0.03, b + 0.03, z0 - 0.04, z0), (a - 0.03, b + 0.03, zt, zt + 0.04), (a - 0.03, a, z0, zt), (b, b + 0.03, z0, zt)):
            R.box(f"pf{p}{u0:.2f}{v0:.2f}", u0, u1, -0.03, 0.03, v0, v1, M["truss"], bev=0.004, seg=1)
        n = int((b - a) / 0.16)
        for i in range(n):
            x = a + (b - a) * (i + 0.5) / n
            for sg in (-1, 1):
                R.cyl(f"tb{p}{i}{sg}", Vector((x, sg * 0.024, z0 + 0.02)), Vector((x, sg * 0.024, zt - 0.02)), 0.011, M["fins_hs"], verts=6)
        # hinges to the posts on both sides
        for (xh, sg) in ((a - 0.06, -1), (b + 0.06, 1)):
            for zh in (z0 + 0.4, (z0 + zt) / 2, zt - 0.4):
                R.cyl(f"hg{p}{xh:.2f}{zh:.2f}", Vector((xh, 0, zh - 0.08)), Vector((xh, 0, zh + 0.08)), 0.035, M["steel"], verts=12)
                R.box(f"hl{p}{xh:.2f}{zh:.2f}", min(xh, xh - sg * 0.09), max(xh, xh - sg * 0.09), -0.012, 0.012, zh - 0.06, zh + 0.06, M["truss"], bev=0.003)
        # header stubs on each panel
        for (z, nm) in ((zt + 0.12, "s"), (z0 - 0.12, "r")):
            R.cyl(f"h{nm}{p}", Vector((a + 0.1, 0, z)), Vector((b - 0.1, 0, z)), 0.05, M["steel"], verts=14)
            for xx in (a + 0.1, b - 0.1):
                R.cyl(f"hf{nm}{p}{xx:.2f}", Vector((xx - 0.015, 0, z)), Vector((xx + 0.015, 0, z)), 0.075, M["dark"], verts=14)
            for xx in (a + 0.4, b - 0.4):
                R.cyl(f"hd{nm}{p}{xx:.2f}", Vector((xx, 0, z)), Vector((xx, 0, zt if nm == "s" else z0)), 0.025, M["steel"], verts=8)
    # flexible hoses across each hinge
    for k in range(1, panels):
        x = posts[k]
        for (z, dz) in ((zt + 0.12, 0.3), (z0 - 0.12, -0.25)):
            R.tube(f"flex{k}{z:.1f}", [Vector((x - GAP / 2 - 0.1, 0, z)), Vector((x - 0.12, -0.12, z + dz)), Vector((x + 0.12, -0.12, z + dz)),
                                       Vector((x + GAP / 2 + 0.1, 0, z))], 0.04, M["rubber"], bend=0.12)
    # insulated feed and return at the start
    if feed:
        x0 = posts[0] + GAP / 2 + 0.1
        for k, z in enumerate((zt + 0.12, z0 - 0.12)):
            R.tube(f"feed{k}", [Vector((x0, 0, z)), Vector((-0.35 - k * 0.25, -0.2, z)), Vector((-0.35 - k * 0.25, -0.2, 0.35)),
                                Vector((-0.35 - k * 0.25, -1.2, 0.35))], 0.07, M["blanket"], bend=0.25)
            R.box(f"fs{k}", -0.45 - k * 0.25, -0.25 - k * 0.25, -1.0, -0.8, 0.0, 0.3, M["truss"], bev=0.004)
