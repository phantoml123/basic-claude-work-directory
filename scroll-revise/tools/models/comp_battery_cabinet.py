"""Battery cabinet (docs/planet/17-buildings-by-component.md, Battery).

An armoured outdoor battery cabinet on a steel skid. In vacuum, air vents and fans would do nothing, so the heat
goes out through a coolant loop: a manifold along the back and a radiator deck of dark fins on the roof. The front
has door pairs in flush frames with hinges, handles, a status light per bay and a kick plate; the body is clad in
bolted armour panels against micrometeoroids, with flush seams. One end carries a gland plate where the power
cables leave, down to a cable run; pressure-relief caps and lifting lugs on the roof.

Local frame: the cabinet runs along x, centred on the origin; its doors face -y; the ground is z = 0.
"""
import math

from mathutils import Vector

import real as R

L, D = 6.0, 1.8
Z0, Z1 = 0.38, 2.9          # body bottom and roof
K = 0.1                     # vertical edge chamfer


def FOOT(**_):
    return (-L / 2 - 0.9, L / 2 + 0.9, -D / 2 - 0.6, D / 2 + 0.6)


VIEWS = {
    "day": ((6.5, -8.0, 2.4), (0.0, 0.0, 1.5), 28, False),
    "night": ((6.5, -8.0, 2.4), (0.0, 0.0, 1.5), 28, True),
    "close": ((4.4, -2.8, 1.7), (2.6, -0.6, 1.4), 30, False),
    "top": ((-5.0, 4.5, 5.2), (-0.5, 0.2, 2.6), 28, False),
}


def build(M, bays=4, glands="+x"):
    hx, hy = L / 2, D / 2
    # skid: two I-beams on four printed pads
    for y in (-hy + 0.3, hy - 0.3):
        R.sweep(f"skid{y}", R.ibeam_section(0.26, 0.18, 0.02, 0.012), Vector((-hx - 0.2, y, 0.16)), Vector((hx + 0.2, y, 0.16)), M["truss"],
                bev=0.004, seg=1)
        for x in (-hx + 0.4, hx - 0.4):
            R.box(f"pad{x}{y}", x - 0.32, x + 0.32, y - 0.32, y + 0.32, -0.15, 0.0, M["printed"], bev=0.012)
            R.box(f"foot{x}{y}", x - 0.2, x + 0.2, y - 0.2, y + 0.2, 0.0, 0.03, M["truss"], bev=0.004)
    for x in (-hx + 0.1, 0.0, hx - 0.1):
        R.box(f"cross{x}", x - 0.06, x + 0.06, -hy + 0.25, hy - 0.25, 0.25, Z0, M["truss"], bev=0.004)
    # body: a box with chamfered vertical edges, armour clad
    ring = [(-hx + K, -hy), (hx - K, -hy), (hx, -hy + K), (hx, hy - K), (hx - K, hy), (-hx + K, hy), (-hx, hy - K), (-hx, -hy + K)]
    R.extrude("body", ring, Z0, Z1, M["armour"], axis="z", bev=0.02)
    R.extrude("roof", [(x * 0.995, y * 0.99) for (x, y) in ring], Z1, Z1 + 0.06, M["dark"], axis="z", bev=0.01)
    R.box("kick", -hx + K, hx - K, -hy - 0.012, -hy + 0.01, Z0, Z0 + 0.22, M["dark"], bev=0.004)
    # door pairs
    bw = (L - 0.5) / bays
    for b in range(bays):
        x0 = -hx + 0.25 + b * bw
        for j in range(2):
            a, c = x0 + 0.06 + j * (bw - 0.12) / 2, x0 + 0.06 + (j + 1) * (bw - 0.12) / 2
            zz0, zz1 = Z0 + 0.3, Z1 - 0.2
            for (u0, u1, v0, v1) in ((a, c, zz0, zz0 + 0.014), (a, c, zz1 - 0.014, zz1), (a, a + 0.014, zz0, zz1), (c - 0.014, c, zz0, zz1)):
                R.box(f"dl{b}{j}{u0:.2f}{v0:.2f}", u0, u1, -hy - 0.004, -hy + 0.002, v0, v1, M["black"], bev=0.0)
            hx_ = c - 0.09 if j == 0 else a + 0.09
            R.box(f"dh{b}{j}", hx_ - 0.018, hx_ + 0.018, -hy - 0.045, -hy, Z0 + 1.0, Z0 + 1.32, M["steel"], bev=0.006)
            R.box(f"dhp{b}{j}", hx_ - 0.035, hx_ + 0.035, -hy - 0.012, -hy, Z0 + 0.96, Z0 + 1.36, M["dark"], bev=0.004)
            xh = a + 0.03 if j == 0 else c - 0.03
            for zh in (zz0 + 0.25, (zz0 + zz1) / 2, zz1 - 0.25):
                R.cyl(f"hg{b}{j}{zh:.2f}", Vector((xh, -hy - 0.02, zh - 0.07)), Vector((xh, -hy - 0.02, zh + 0.07)), 0.018, M["steel"], verts=10)
        R.box(f"st{b}", x0 + bw / 2 - 0.12, x0 + bw / 2 + 0.12, -hy - 0.008, -hy, Z1 - 0.13, Z1 - 0.1, M["status"], bev=0.0)
    # armour bolts along the back panels
    for b in range(bays * 2 + 1):
        x = -hx + 0.25 + b * (L - 0.5) / (bays * 2)
        for z in (Z0 + 0.15, (Z0 + Z1) / 2, Z1 - 0.15):
            R.bolt(f"ab{b}{z:.2f}", (x, hy, z), (0, 1, 0), M, size=0.02)
    # coolant manifold along the back
    for k, (z, r) in enumerate(((Z0 + 0.55, 0.07), (Z0 + 0.85, 0.07))):
        R.tube(f"man{k}", [Vector((-hx + 0.4, hy + 0.16, z)), Vector((hx - 0.2, hy + 0.16, z)), Vector((hx + 0.35, hy + 0.16, z)),
                           Vector((hx + 0.35, hy + 0.16, 0.3 + k * 0.2)), Vector((hx + 0.35, hy + 0.7, 0.3 + k * 0.2))],
               r, M["blanket"], bend=0.2)
        for x in (-hx + 0.6, -1.0, 1.0, hx - 0.6):
            R.box(f"mb{k}{x}", x - 0.04, x + 0.04, hy, hy + 0.24, z - 0.1, z - 0.06, M["truss"], bev=0.004)
    # radiator deck on the roof: rows of dark fins on headers
    for i in range(14):
        x = -hx + 0.45 + i * (L - 0.9) / 13
        R.box(f"fin{i}", x - 0.012, x + 0.012, -hy + 0.25, hy - 0.25, Z1 + 0.06, Z1 + 0.42, M["radiator"], bev=0.003, seg=1)
    for y in (-hy + 0.3, hy - 0.3):
        R.cyl(f"hdr{y}", Vector((-hx + 0.35, y, Z1 + 0.13)), Vector((hx - 0.35, y, Z1 + 0.13)), 0.045, M["steel"], verts=12)
    for x in (-hx + 0.3, hx - 0.3):
        R.box(f"fend{x}", x - 0.03, x + 0.03, -hy + 0.2, hy - 0.2, Z1 + 0.06, Z1 + 0.46, M["truss"], bev=0.004)
    # relief caps and lifting lugs
    for x in (-1.6, 1.6):
        R.cyl(f"rc{x}", Vector((x, -hy + 0.14, Z1 + 0.06)), Vector((x, -hy + 0.14, Z1 + 0.16)), 0.07, M["dark"], verts=16, bev=0.006)
        R.cyl(f"rct{x}", Vector((x, -hy + 0.14, Z1 + 0.16)), Vector((x, -hy + 0.14, Z1 + 0.19)), 0.09, M["dark"], verts=16, bev=0.006)
    for sx in (-1, 1):
        for sy in (-1, 1):
            p = Vector((sx * (hx - 0.12), sy * (hy - 0.1), Z1 + 0.06))
            R.hull(f"lug{sx}{sy}", [p + Vector((dx, dy, dz)) for dx in (-0.02, 0.02) for (dy, dz) in ((-0.07, 0), (0.07, 0), (-0.03, 0.12), (0.03, 0.12))],
                   M["truss"], bev=0.004)
    # gland plate and cables at one end
    sx = 1 if glands == "+x" else -1
    gx = sx * hx
    R.box("gplate", gx - 0.01 if sx > 0 else gx - 0.03, gx + 0.03 if sx > 0 else gx + 0.01, -0.45, 0.25, Z0 + 0.25, Z0 + 0.85, M["dark"], bev=0.006)
    for k, y in enumerate((-0.3, -0.12, 0.06)):
        p = Vector((gx + sx * 0.03, y, Z0 + 0.5))
        R.cyl(f"gl{k}", p, p + Vector((sx * 0.08, 0, 0)), 0.05, M["steel"], verts=6)
        R.tube(f"gc{k}", [p + Vector((sx * 0.08, 0, 0)), p + Vector((sx * 0.3, 0, -0.05)), Vector((gx + sx * 0.4, y, 0.3)),
                          Vector((gx + sx * 0.45, y, -0.1))], 0.035, M["rubber"], bend=0.15)
    R.sphere("gst", 0.02, Vector((gx + sx * 0.03, 0.18, Z0 + 0.78)), M["status"], segs=10)
