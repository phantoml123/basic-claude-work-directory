"""L12, silo (docs/planet/17-buildings-by-component.md).

A storage silo for granular stuff (regolith, ore, sintered feed): a welded cylinder with stiffening rings and a
low cone roof, on a ring girder and four legs braced with X-bracing; a cone bottom with an outlet gate and its
actuator; a caged ladder up one leg and the shell to a walkway round the roof with a railing; a conveyor head
house on the roof where the feed comes in; a level gauge strip; a beacon.

Local frame: the silo stands on the origin; the ground is z = 0.
"""
import math

from mathutils import Vector

import real as R
import fittings as F


def FOOT(r=2.6, **_):
    return (-r - 1.2, r + 1.2, -r - 1.2, r + 1.2)


def VIEWS(r=2.6, h=8.0, leg=5.5, **_):
    t = (0.0, 0.0, (leg + h) * 0.55)
    return {"day": ((r * 5.0, -r * 6.0, 4.0), t, 26, False),
            "night": ((r * 5.0, -r * 6.0, 4.0), t, 26, True),
            "top": ((r * 2.2, -r * 2.6, leg + h + 4.0), (0.0, 0.0, leg + h + 0.6), 30, False)}


def build(M, r=2.6, h=8.0, leg=5.5, head=True):
    zc = leg + 1.6          # where the cone meets the cylinder
    zt = zc + h
    # legs on pads, ring girder, bracing
    lr = r * 0.85
    corners = [Vector((lr * math.cos(a), lr * math.sin(a), 0)) for a in (math.pi / 4, 3 * math.pi / 4, 5 * math.pi / 4, 7 * math.pi / 4)]
    for i, c in enumerate(corners):
        R.box(f"pad{i}", c.x - 0.5, c.x + 0.5, c.y - 0.5, c.y + 0.5, -0.3, 0.1, M["printed"], bev=0.015)
        R.box(f"bp{i}", c.x - 0.32, c.x + 0.32, c.y - 0.32, c.y + 0.32, 0.1, 0.14, M["truss"], bev=0.005)
        R.sweep(f"leg{i}", R.ibeam_section(0.32, 0.28, 0.022, 0.014), c + Vector((0, 0, 0.14)), c + Vector((0, 0, zc + 0.2)), M["truss"],
                up=(c.x, c.y, 0), bev=0.004, seg=1)
        nxt = corners[(i + 1) % 4]
        for (za, zb) in ((0.4, leg - 0.4),):
            R.cyl(f"xa{i}", c + Vector((0, 0, za)), nxt + Vector((0, 0, zb)), 0.045, M["galv"], verts=8)
            R.cyl(f"xb{i}", nxt + Vector((0, 0, za)), c + Vector((0, 0, zb)), 0.045, M["galv"], verts=8)
        R.cyl(f"hz{i}", c + Vector((0, 0, leg)), nxt + Vector((0, 0, leg)), 0.08, M["truss"], verts=10)
    R.lathe("ringg", [(r - 0.25, zc - 0.25), (r + 0.12, zc - 0.25), (r + 0.12, zc + 0.15), (r - 0.25, zc + 0.15)], M["truss"], closed=True, verts=64)
    # cone, shell, roof
    R.lathe("cone", [(0.3, leg), (r, zc), (r, zc + 0.01), (0.0, zc + 0.01), (0.0, leg)], M["tank"], verts=64, sharp=30)
    R.lathe("shell", [(r, zc), (r, zt), (0.0, zt), (0.0, zc)], M["tank"], verts=64, sharp=30)
    for z in [zc + h * k / 4 for k in range(1, 4)]:
        R.lathe(f"sr{z:.1f}", [(r - 0.01, z - 0.06), (r + 0.06, z - 0.06), (r + 0.06, z + 0.06), (r - 0.01, z + 0.06)], M["dark"], closed=True, verts=64)
    R.lathe("roof", [(r + 0.05, zt), (0.6, zt + 0.9), (0.0, zt + 0.9)], M["roof"], verts=64)
    # outlet gate
    R.box("gate", -0.42, 0.42, -0.42, 0.42, leg - 0.45, leg, M["dark"], bev=0.02)
    R.cyl("gact", (0.42, 0.0, leg - 0.22), (1.3, 0.0, leg - 0.22), 0.07, M["steel"], verts=12)
    R.cyl("gcyl", (1.3, 0.0, leg - 0.22), (1.75, 0.0, leg - 0.22), 0.11, M["dark"], verts=14, bev=0.006)
    R.box("spout", -0.3, 0.3, -0.3, 0.3, leg - 1.0, leg - 0.45, M["tank"], bev=0.01)
    # walkway round the roof
    F.ring_platform("walk", (0.0, 0.0), r + 0.05, r + 0.95, 0.0, 2 * math.pi - 0.01, zt + 0.02, M)
    # ladder up the -y side
    F.ladder("lad", (0.0, -(r + 0.45), 0.15), zt + 0.02, (0, -1), M, cage=True)
    for z in [1.5 + 2.2 * k for k in range(int((zt - 1.5) / 2.2))]:
        if z > zc:
            for sx in (-0.22, 0.22):
                R.cyl(f"lso{z:.1f}{sx}", (sx, -(r + 0.45), z), (sx, -r, z), 0.015, M["truss"], verts=6)
    # level gauge strip and status
    g = Vector((r + 0.04, 0, 0))
    R.box("gauge", g.x - 0.02, g.x + 0.03, -0.06, 0.06, zc + 0.5, zt - 0.5, M["dark"], bev=0.004)
    R.box("gaugel", g.x + 0.03, g.x + 0.035, -0.035, 0.035, zc + 0.6, zc + 0.6 + (h - 1.2) * 0.6, M["status"], bev=0.0)
    # conveyor head house on the roof
    if head:
        R.box("head", -0.9, 0.9, -0.7, 0.7, zt + 0.6, zt + 2.2, M["armour"], bev=0.03)
        R.box("headr", -1.0, 1.0, -0.8, 0.8, zt + 2.2, zt + 2.32, M["dark"], bev=0.01)
        F.beacon("beacon", (0.0, 0.0, zt + 2.32), M, size=1.4)
