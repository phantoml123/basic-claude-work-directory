"""Slewing base (docs/planet/17-buildings-by-component.md, Solar Array).

The heavy drum that turns a solar mast to follow the Sun round the sky: a printed octagonal footing; a fixed ring
bolted down on a flange; the slewing ring's gear teeth showing between the fixed ring and the drum; two drive
motors on gearboxes beside the gear, their pinions meshing with it; the turning drum in welded courses with a
flush access hatch, vents and a status light, a deck plate on top for the mast; a junction box on a post and a
heavy cable that loops round the drum before it enters, so the drum can turn.

Local frame: the drum's axis is the z axis; the ground is z = 0; the mast stands on z = Z_TOP.
"""
import math

from mathutils import Vector

import real as R
import fittings as F

R_DRUM = 1.5
Z_RING = 0.75       # top of the fixed ring
Z_GEAR = 0.95       # top of the gear ring
Z_TOP = 2.2


def pol(r, a, z):
    return Vector((r * math.cos(a), r * math.sin(a), z))


def FOOT(**_):
    return (-3.0, 3.4, -3.0, 3.0)


VIEWS = {
    "day": ((6.5, -7.5, 2.4), (0.0, 0.0, 1.1), 28, False),
    "night": ((6.5, -7.5, 2.4), (0.0, 0.0, 1.1), 28, True),
    "close": ((3.6, -2.2, 1.3), (1.6, -0.6, 0.85), 30, False),
}


def build(M, turn=0.0):
    t = math.radians(turn)
    # footing and the fixed ring on its flange
    R.cyl("footing", (0, 0, -0.4), (0, 0, 0.45), 2.85, M["printed"], verts=8, bev=0.04)
    R.lathe("flange", [(1.5, 0.45), (2.1, 0.45), (2.1, 0.53), (1.5, 0.53)], M["dark"], closed=True, verts=72)
    R.lathe("fixed", [(1.52, 0.53), (1.84, 0.53), (1.84, Z_RING - 0.03), (1.81, Z_RING), (1.52, Z_RING)], M["truss"], closed=True, verts=72)
    for i in range(36):
        a = 2 * math.pi * (i + 0.5) / 36
        R.bolt(f"fb{i}", pol(1.98, a, 0.53), (0, 0, 1), M, size=0.024)
    # the gear ring, its teeth outward
    R.lathe("gear", [(1.5, Z_RING), (1.66, Z_RING), (1.66, Z_GEAR), (1.5, Z_GEAR)], M["galv"], closed=True, verts=96)
    n = 96
    for i in range(n):
        a = 2 * math.pi * i / n
        d = Vector((math.cos(a), math.sin(a), 0))
        pts = []
        for (r, w) in ((1.65, 0.034), (1.725, 0.014)):
            for sg in (-1, 1):
                for zz in (Z_RING + 0.02, Z_GEAR - 0.02):
                    pts.append(d * r + Vector((-d.y, d.x, 0)) * (w * sg) + Vector((0, 0, zz)))
        R.hull(f"tooth{i}", pts, M["galv"], bev=0.0)
    # two drives beside the gear, on the fixed flange
    for j, a in enumerate((math.radians(-35.0), math.radians(145.0))):
        d = Vector((math.cos(a), math.sin(a), 0))
        s = Vector((-d.y, d.x, 0))
        p = d * 1.86
        R.cyl(f"pin{j}", p + Vector((0, 0, Z_RING)), p + Vector((0, 0, Z_GEAR)), 0.13, M["galv"], verts=20)
        g = d * 2.02
        R.hull(f"gbx{j}", [g + d * dd + s * ss + Vector((0, 0, zz)) for dd in (-0.2, 0.2) for ss in (-0.24, 0.24) for zz in (0.53, 0.98)],
               M["dark"], bev=0.025)
        R.cyl(f"gtop{j}", p + Vector((0, 0, Z_GEAR)), p + Vector((0, 0, 1.02)), 0.15, M["dark"], verts=20, bev=0.005)
        R.cyl(f"mot{j}", g + Vector((0, 0, 0.98)), g + Vector((0, 0, 1.55)), 0.17, M["dark"], verts=24, bev=0.01)
        for k in range(7):
            zz = 1.06 + k * 0.065
            R.cyl(f"mf{j}{k}", g + Vector((0, 0, zz)), g + Vector((0, 0, zz + 0.018)), 0.195, M["fins_hs"], verts=24)
        R.cyl(f"mcap{j}", g + Vector((0, 0, 1.55)), g + Vector((0, 0, 1.6)), 0.12, M["truss"], verts=20, bev=0.01)
        R.tube(f"mcab{j}", [g + Vector((0, 0, 1.3)) + s * 0.17, g + s * 0.3 + Vector((0, 0, 1.2)), g + s * 0.3 + Vector((0, 0, 0.8)),
                            g + s * 0.245 + Vector((0, 0, 0.72))], 0.022, M["rubber"], bend=0.08)
        R.box(f"mcg{j}", -0.04, 0.04, -0.04, 0.04, -0.04, 0.04, M["dark"], bev=0.006).location = g + s * 0.25 + Vector((0, 0, 0.72))
    # the turning drum
    with R.group("drum", rot=turn):
        R.lathe("drum_skin", [(0.0, Z_GEAR), (R_DRUM, Z_GEAR), (R_DRUM, Z_TOP - 0.12), (R_DRUM - 0.12, Z_TOP), (0.0, Z_TOP)], M["tank"], verts=72,
                sharp=30)
        R.lathe("drum_band", [(R_DRUM, Z_GEAR + 0.02), (R_DRUM + 0.03, Z_GEAR + 0.02), (R_DRUM + 0.03, Z_GEAR + 0.14), (R_DRUM, Z_GEAR + 0.14)], M["dark"],
                closed=True, verts=72)
        R.cyl("deck", (0, 0, Z_TOP - 0.01), (0, 0, Z_TOP + 0.05), R_DRUM - 0.18, M["dark"], verts=48, bev=0.006)
        # a flush hatch, vents and a status light, facing -y
        a = -math.pi / 2
        for k, (a0, a1, z0, z1) in enumerate(((a - 0.27, a + 0.27, Z_GEAR + 0.25, Z_GEAR + 0.27), (a - 0.27, a + 0.27, Z_TOP - 0.3, Z_TOP - 0.28))):
            R.lathe(f"hl{k}", [(R_DRUM - 0.004, z0), (R_DRUM + 0.004, z0), (R_DRUM + 0.004, z1), (R_DRUM - 0.004, z1)], M["black"], closed=True,
                    verts=12, a0=a0, a1=a1)
        for k, aa in enumerate((a - 0.27, a + 0.27)):
            p0, p1 = pol(R_DRUM + 0.004, aa, Z_GEAR + 0.25), pol(R_DRUM + 0.004, aa, Z_TOP - 0.28)
            R.cyl(f"hv{k}", p0, p1, 0.01, M["black"], verts=6)
        hp = pol(R_DRUM + 0.02, a + 0.2, Z_GEAR + 0.65)
        R.box("hh", hp.x - 0.02, hp.x + 0.02, hp.y - 0.03, hp.y + 0.01, hp.z - 0.1, hp.z + 0.1, M["steel"], bev=0.006)
        R.sphere("dstat", 0.03, pol(R_DRUM, a - 0.5, Z_TOP - 0.45), M["status"], segs=12)
        gl = pol(R_DRUM, math.radians(30.0), Z_GEAR + 0.45)
        R.cyl("gland", gl, gl + Vector((gl.x, gl.y, 0)).normalized() * 0.12, 0.08, M["dark"], verts=16, bev=0.006)
    # junction box on a post, and the cable loop round the drum
    jp = pol(2.45, math.radians(55.0), 0.45)
    R.box("jpost", jp.x - 0.05, jp.x + 0.05, jp.y - 0.05, jp.y + 0.05, 0.45, 1.45, M["truss"], bev=0.006)
    R.rbox("jbox", jp.x - 0.22, jp.x + 0.22, jp.y - 0.12, jp.y + 0.12, 1.0, 1.55, M["dark"], radius=0.02, seg=3)
    R.cyl("jst", Vector((jp.x + 0.1, jp.y - 0.12, 1.45)), Vector((jp.x + 0.1, jp.y - 0.126, 1.45)), 0.01, M["status"], verts=10)
    tr = math.radians(turn)
    ent = pol(R_DRUM + 0.12, math.radians(30.0) + tr, Z_GEAR + 0.45)
    loop = [Vector((jp.x, jp.y, 1.0)), Vector((jp.x, jp.y, 0.72))]
    for k in range(9):
        aa = math.radians(55.0) + (math.radians(30.0) + tr - math.radians(55.0) - 2 * math.pi * 0.35) * k / 8
        loop.append(pol(2.42, aa, 0.6))
    loop += [pol(1.9, math.radians(30.0) + tr, 0.9), ent]
    R.tube("loop", loop, 0.055, M["rubber"], bend=0.35)
    R.tube("jdown", [Vector((jp.x + 0.12, jp.y, 1.0)), Vector((jp.x + 0.12, jp.y, 0.3)), Vector((jp.x + 0.6, jp.y + 0.4, 0.3))], 0.04, M["dark"], bend=0.15)
