"""Lattice mast for a solar wing (docs/planet/17-buildings-by-component.md, Solar Array).

A heavy four-legged lattice of galvanised tubes in bolted sections, tapering up from a base plate that bolts to
the slewing base's deck. At the head, a box-beam frame carries two cheek plates with pillow-block bearings that
hold the wing's torque tube (the tilt drive sits between them). Behind the head, away from the panels, a grating
platform with railings, reached by a caged ladder up the back face. Conduit up a back leg, a beacon on a spike.

Local frame: the base plate's underside is z = 0; the torque tube's axis is along x at z = HEAD + TUBE_Z; the
panels face -y, so everything that serves the mast is on +y.
"""
import math

from mathutils import Vector

import real as R
import fittings as F

B0, B1 = 0.82, 0.5      # half-widths at the foot and the head
TUBE_Z = 1.75           # the tube's axis above the head frame (the tilt drive's motor hangs below it)
CHEEK_X = 0.72


def FOOT(**_):
    return (-1.3, 1.3, -1.3, 2.2)


EXTENT = 30.0


def VIEWS(height=7.2, **_):
    H = height
    return {"day": ((7.5, -9.0, 2.0), (0.0, 0.0, H * 0.55), 26, False),
            "night": ((7.5, -9.0, 2.0), (0.0, 0.0, H * 0.55), 26, True),
            "head": ((3.4, 3.8, H + 1.6), (0.0, 0.4, H + 0.3), 28, False)}


def lattice(M, name, H, b0, b1, r_leg=0.07, z0=0.05, panel=1.2):
    """A tapered square lattice from z0 to H: legs in sections, horizontals, warren diagonals, plan bracing."""
    def w(z):
        return b0 + (b1 - b0) * (z - z0) / (H - z0)

    def corner(i, z):
        sx, sy = ((1, -1), (1, 1), (-1, 1), (-1, -1))[i]
        return Vector((sx * w(z), sy * w(z), z))

    for i in range(4):
        R.cyl(f"{name}leg{i}", corner(i, z0), corner(i, H), r_leg, M["galv"], verts=14)
        zj = z0 + 3.6
        while zj < H - 1.0:
            c = corner(i, zj)
            for dz in (-0.03, 0.0):
                R.cyl(f"{name}fl{i}{zj:.1f}{dz}", c + Vector((0, 0, dz)), c + Vector((0, 0, dz + 0.03)), r_leg + 0.045, M["truss"], verts=16,
                      bev=0.004)
            zj += 3.6
    n = max(3, round((H - z0) / panel))
    zs = [z0 + (H - z0) * k / n for k in range(n + 1)]
    for k, z in enumerate(zs):
        if k > 0:
            for i in range(4):
                R.cyl(f"{name}h{k}{i}", corner(i, z), corner((i + 1) % 4, z), r_leg * 0.45, M["galv"], verts=8)
        if 0 < k < n and k % 2 == 0:
            R.cyl(f"{name}pb{k}", corner(0, z), corner(2, z), r_leg * 0.38, M["galv"], verts=8)
            R.cyl(f"{name}pc{k}", corner(1, z), corner(3, z), r_leg * 0.38, M["galv"], verts=8)
        if k < n:
            for i in range(4):
                a, b = (corner(i, z), corner((i + 1) % 4, zs[k + 1])) if k % 2 == 0 else (corner((i + 1) % 4, z), corner(i, zs[k + 1]))
                R.cyl(f"{name}d{k}{i}", a, b, r_leg * 0.38, M["galv"], verts=8)
    return w, corner


def build(M, height=7.2):
    H = height
    # base plate with leg shoes and bolts
    R.box("plate", -1.05, 1.05, -1.05, 1.05, 0.0, 0.05, M["truss"], bev=0.01)
    w, corner = lattice(M, "m", H, B0, B1)
    for i in range(4):
        c = corner(i, 0.05)
        R.box(f"shoe{i}", c.x - 0.13, c.x + 0.13, c.y - 0.13, c.y + 0.13, 0.05, 0.09, M["truss"], bev=0.006)
        for dx in (-0.1, 0.1):
            for dy in (-0.1, 0.1):
                R.bolt(f"pb{i}{dx}{dy}", (c.x + dx, c.y + dy, 0.09), (0, 0, 1), M, size=0.022)
    # head frame
    for (a, b) in (((-1, -1), (1, -1)), ((1, -1), (1, 1)), ((1, 1), (-1, 1)), ((-1, 1), (-1, -1))):
        pa = Vector((a[0] * (B1 + 0.06), a[1] * (B1 + 0.06), H))
        pb = Vector((b[0] * (B1 + 0.06), b[1] * (B1 + 0.06), H))
        d = (pb - pa).normalized()
        s = Vector((-d.y, d.x, 0)) * 0.08
        R.hull(f"hf{a}{b}", [p + s * k + Vector((0, 0, zz)) for p in (pa, pb) for k in (-1, 1) for zz in (-0.08, 0.1)], M["truss"], bev=0.008)
    # cheek plates with pillow blocks round the tube
    zt = H + TUBE_Z
    for sx in (-1, 1):
        x = sx * CHEEK_X
        for sy in (-1, 1):
            a, b = Vector((x, sy * (B1 + 0.02), H + 0.1)), Vector((x, sy * 0.16, zt - 0.36))
            d = (b - a).normalized()
            n = Vector((1, 0, 0)).cross(d).normalized()
            R.hull(f"strut{sx}{sy}", [p + Vector((dx, 0, 0)) + n * dn for p in (a, b) for dx in (-0.07, 0.07) for dn in (-0.07, 0.07)], M["truss"], bev=0.008)
        zm = (H + 0.1 + zt - 0.36) / 2
        R.box(f"tie{sx}", x - 0.05, x + 0.05, -(B1 + 0.02 + 0.16) / 2, (B1 + 0.02 + 0.16) / 2, zm - 0.05, zm + 0.05, M["truss"], bev=0.005)
        R.box(f"ped{sx}", x - 0.18, x + 0.18, -0.46, 0.46, zt - 0.42, zt - 0.36, M["truss"], bev=0.006)
        R.cyl(f"pbh{sx}", Vector((x - 0.13, 0, zt)), Vector((x + 0.13, 0, zt)), 0.33, M["dark"], verts=32, bev=0.01)
        R.box(f"pbb{sx}", x - 0.15, x + 0.15, -0.42, 0.42, zt - 0.36, zt - 0.2, M["dark"], bev=0.01)
        for y in (-0.33, 0.33):
            R.bolt(f"pbbt{sx}{y}", (x, y, zt - 0.2), (0, 0, 1), M, size=0.03)
        R.cyl(f"grease{sx}", Vector((x, 0, zt + 0.33)), Vector((x, 0, zt + 0.42)), 0.018, M["steel"], verts=8)
        # gussets between the cheek and the head frame
        R.hull(f"cg{sx}", [Vector((x - sx * dx, y, z)) for dx in (0.03, 0.35) for y in (-0.012, 0.012) for z in (H + 0.1, H + 0.1 + (0.35 - dx) * 1.2)],
               M["truss"], bev=0.003)
    # platform behind the head, ladder up the back face
    py0, py1 = B1 + 0.2, B1 + 1.55
    zp = H - 0.25
    F.platform("pl", -0.9, 0.9, py0, py1, zp, M)
    for sx in (-1, 1):
        R.cyl(f"plb{sx}", Vector((sx * 0.8, py1 - 0.1, zp - 0.16)), Vector((sx * B1 * 0.95, B1, zp - 1.4)), 0.035, M["truss"], verts=8)
        R.box(f"plj{sx}", sx * 0.8 - 0.05, sx * 0.8 + 0.05, py0 - 0.3, py0 + 0.05, zp - 0.2, zp - 0.12, M["truss"], bev=0.004)
    F.railing("plr", [(-0.86, py0 + 0.05), (-0.86, py1 - 0.04), (-0.25, py1 - 0.04)], zp, M, spacing=0.8)
    F.railing("plr2", [(0.25, py1 - 0.04), (0.86, py1 - 0.04), (0.86, py0 + 0.05)], zp, M, spacing=0.8)
    yl = B0 + 0.12
    F.ladder("ladder", (0.0, yl, 0.05), zp, (0, 1), M, cage=True)
    z = 1.4
    while z < zp - 0.4:
        for sx in (-0.22, 0.22):
            R.cyl(f"lso{z:.1f}{sx}", Vector((sx, yl, z)), Vector((sx, w(z) - 0.02, z)), 0.016, M["truss"], verts=8)
        z += 2.0
    # conduit up the back-left leg, beacon on a spike
    out = Vector((-1, 1, 0)).normalized()
    c0, c1 = corner(2, 0.3), corner(2, H - 0.3)
    R.tube("cond", [c0 + out * 0.1 + Vector((0, 0, -0.2)), c0 + out * 0.1, c1 + out * 0.1, Vector((-0.3, 0.45, H + 0.2)), Vector((-0.1, 0.43, zt - 1.56))],
           0.03, M["dark"], bend=0.2)
    z = 1.0
    while z < H - 0.5:
        c = corner(2, z) + out * 0.05
        R.box(f"cc{z:.1f}", c.x - 0.05, c.x + 0.05, c.y - 0.05, c.y + 0.05, z - 0.025, z + 0.025, M["truss"], bev=0.004)
        z += 1.2
    F.floodlamp("baselamp", (0.75, py1 - 0.15, zp - 0.3), (0.25, 0.35, -1.0), M, energy=1200, size_deg=80)
    R.box("baselampb", 0.7, 0.8, py1 - 0.2, py1 - 0.05, zp - 0.25, zp - 0.16, M["dark"], bev=0.004)
    sp = Vector((-(B1 + 0.06), B1 + 0.06, H + 0.1))
    R.cyl("spike", sp, sp + Vector((0, 0, TUBE_Z + 0.9)), 0.035, M["truss"], verts=10)
    F.beacon("beacon", sp + Vector((0, 0, TUBE_Z + 0.9)), M, size=1.3)
