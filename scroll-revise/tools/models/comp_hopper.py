"""Hopper (docs/planet/17-buildings-by-component.md, Hopper Port).

A small cargo rocket for short hops between outposts: three engine bells under a skirt; two propellant spheres
held in a truss frame; a flat cargo deck on top with a container clamped to it; four splayed legs with pads and
dampers; a thrust frame, RCS pods at the deck's corners, lights and a status strip. Rockets, not spaceships.

Local frame: the hopper stands on the origin.
"""
import math

from mathutils import Vector

import real as R
import fittings as F
import comp_cargo_container as CC


def FOOT(**_):
    return (-4.5, 4.5, -4.5, 4.5)


VIEWS = {
    "day": ((8.5, -10.0, 3.0), (0.0, 0.0, 3.4), 28, False),
    "night": ((8.5, -10.0, 3.0), (0.0, 0.0, 3.4), 28, True),
}

RS = 1.7            # skirt radius
ZS = 1.6            # skirt bottom
ZT = 2.6            # thrust frame top


def build(M, cargo=True):
    # skirt and engines
    R.lathe("skirt", [(RS, ZS), (RS + 0.1, ZT), (0.0, ZT), (0.0, ZS)], M["rocket"], verts=48)
    R.lathe("skirtband", [(RS + 0.02, ZS), (RS + 0.06, ZS), (RS + 0.09, ZS + 0.2), (RS + 0.05, ZS + 0.2)], M["dark"], closed=True, verts=48)
    for k in range(3):
        a = 2 * math.pi * k / 3 + math.pi / 6
        c = Vector((math.cos(a) * 0.8, math.sin(a) * 0.8, ZS))
        prof = [(0.12, 0.25), (0.2, 0.0), (0.42, -0.85), (0.45, -0.88)]
        R.lathe(f"bell{k}", prof, M["nozzle"], centre=tuple(c), verts=28)
        R.cyl(f"cham{k}", c + Vector((0, 0, 0.2)), c + Vector((0, 0, 0.6)), 0.16, M["dark"], verts=16)
    # thrust frame and tank truss
    R.cyl("tframe", (0, 0, ZT), (0, 0, ZT + 0.2), RS + 0.05, M["truss"], verts=48, bev=0.01)
    zt = ZT + 0.2
    for k, x in enumerate((-0.95, 0.95)):
        R.sphere(f"tank{k}", 0.95, (x, 0.0, zt + 1.15), M["tank"], segs=32)
        R.cyl(f"tband{k}", (x, 0, zt + 1.12), (x, 0, zt + 1.18), 0.97, M["dark"], verts=32)
    for k in range(8):
        a = 2 * math.pi * k / 8
        p0 = Vector((math.cos(a) * (RS - 0.1), math.sin(a) * (RS - 0.1), zt))
        p1 = Vector((math.cos(a + math.pi / 8) * (RS - 0.1), math.sin(a + math.pi / 8) * (RS - 0.1), zt + 2.3))
        R.cyl(f"tr{k}", p0, p1, 0.05, M["galv"], verts=8)
        R.cyl(f"tv{k}", p0, Vector((p0.x, p0.y, zt + 2.3)), 0.06, M["truss"], verts=8)
    zd = zt + 2.3
    oct8 = [(2.0 * math.cos(math.pi / 8 + k * math.pi / 4), 2.0 * math.sin(math.pi / 8 + k * math.pi / 4)) for k in range(8)]
    R.extrude("deck", oct8, zd, zd + 0.25, M["armour"], axis="z", bev=0.02)
    R.extrude("deckband", [(x * 1.01, y * 1.01) for (x, y) in oct8], zd, zd + 0.08, M["dark"], axis="z", bev=0.005)
    if cargo:
        with R.group("box", loc=(0.0, 0.0, zd + 0.25)):
            CC.build(M)
        for (sx, sy) in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
            R.box(f"clamp{sx}{sy}", sx * 1.5 - 0.15, sx * 1.5 + 0.15, sy * 1.0 - 0.15, sy * 1.0 + 0.15, zd + 0.25, zd + 0.45, M["dark"], bev=0.01)
    # RCS pods and lights
    for k in range(4):
        a = math.pi / 4 + k * math.pi / 2
        p = Vector((math.cos(a) * 1.95, math.sin(a) * 1.95, zd + 0.12))
        R.box(f"rcs{k}", -0.12, 0.12, -0.12, 0.12, -0.15, 0.15, M["dark"], bev=0.02).location = p
        R.sphere(f"rl{k}", 0.03, p + Vector((0, 0, 0.16)), M["edge"], segs=10)
    # legs
    for k in range(4):
        a = k * math.pi / 2
        d = Vector((math.cos(a), math.sin(a), 0))
        top = d * (RS - 0.1) + Vector((0, 0, ZT - 0.2))
        foot = d * 3.6 + Vector((0, 0, 0.12))
        R.cyl(f"leg{k}", top, foot, 0.09, M["truss"], verts=12)
        R.cyl(f"damp{k}", d * (RS - 0.05) + Vector((0, 0, ZT + 0.6)), top + (foot - top) * 0.5, 0.06, M["chrome"], verts=10)
        R.cyl(f"pad{k}", foot - Vector((0, 0, 0.12)), foot, 0.4, M["dark"], verts=20, bev=0.02)
    R.box("strip", -0.4, 0.4, -RS - 0.12, -RS - 0.1, ZS + 0.45, ZS + 0.5, M["status"], bev=0.0)
