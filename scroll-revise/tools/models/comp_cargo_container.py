"""Cargo container (docs/planet/17-buildings-by-component.md, Hopper Port).

A standard cargo box for hopper flights: an armoured shell with ribbed sides, corner castings with twist-lock
holes, a hinged end door with latches, lifting lugs on top, and a small lit status strip.

Local frame: the box sits on z = 0, centred, its door toward +x.
"""
from mathutils import Vector

import real as R

L, W, H = 3.0, 2.0, 2.0


def FOOT(**_):
    return (-L / 2 - 0.3, L / 2 + 0.3, -W / 2 - 0.3, W / 2 + 0.3)


VIEWS = {"day": ((4.0, -4.5, 2.4), (0.0, 0.0, 1.0), 30, False)}


def build(M, z=0.0):
    hl, hw = L / 2, W / 2
    R.box("shell", -hl, hl, -hw, hw, z + 0.05, z + H - 0.05, M["armour"], bev=0.03)
    for i in range(7):
        x = -hl + 0.3 + i * (L - 0.6) / 6
        for sy in (-1, 1):
            a, b = sorted((sy * hw, sy * (hw + 0.05)))
            R.box(f"rib{i}{sy}", x - 0.05, x + 0.05, a, b, z + 0.15, z + H - 0.15, M["armour"], bev=0.01)
    for sx in (-1, 1):
        for sy in (-1, 1):
            for zz in (z, z + H - 0.18):
                R.box(f"cc{sx}{sy}{zz:.1f}", sx * hl - (0.18 if sx > 0 else 0), sx * hl + (0 if sx > 0 else 0.18), sy * hw - (0.18 if sy > 0 else 0),
                      sy * hw + (0 if sy > 0 else 0.18), zz, zz + 0.18, M["dark"], bev=0.01)
    R.box("door", hl, hl + 0.03, -hw + 0.15, hw - 0.15, z + 0.15, z + H - 0.15, M["armour"], bev=0.01)
    R.box("dseam", hl + 0.02, hl + 0.035, -0.01, 0.01, z + 0.15, z + H - 0.15, M["black"], bev=0.0)
    for y in (-0.45, 0.45):
        R.box(f"latch{y}", hl + 0.03, hl + 0.09, y - 0.04, y + 0.04, z + 0.4, z + H - 0.4, M["steel"], bev=0.006)
    R.box("strip", hl + 0.03, hl + 0.04, -hw + 0.25, -hw + 0.55, z + H - 0.32, z + H - 0.28, M["status"], bev=0.0)
    for x in (-hl + 0.4, hl - 0.4):
        R.hull(f"lug{x}", [Vector((x + dx, dy, z + H - 0.05 + dz)) for dx in (-0.03, 0.03) for (dy, dz) in ((-0.12, 0), (0.12, 0), (-0.05, 0.15), (0.05, 0.15))],
               M["truss"], bev=0.006)
