"""Coil segment (docs/planet/17-buildings-by-component.md, Mass Driver).

One ring coil of the mass driver's track: a thick ring case round the guideway, dark, with cooling fins on its
rim, a feed box on its side where the power comes in through a cable from the track's tray, clamped to the track
girder by two feet.

Local frame: the guideway's axis runs along x through (0, 0, 0); the coil is centred on x = 0.
"""
import math

from mathutils import Vector

import real as R

RO, RI = 1.45, 0.85


def FOOT(**_):
    return (-1.0, 1.0, -1.8, 1.8)


VIEWS = {"day": ((3.5, -4.0, 1.5), (0.0, 0.0, 0.0), 30, False)}


def build(M, n=0, w=0.55):
    prof = [(RI, -w / 2), (RO, -w / 2), (RO, w / 2), (RI, w / 2)]
    o = R.lathe(f"coil{n}", prof, M["dark"], closed=True, verts=24)
    o.matrix_world = R.frame_matrix(Vector((0, 0, 0)), Vector((0, 1, 0)), Vector((0, 0, 1)), Vector((1, 0, 0)))
    for k in range(8):
        a = 2 * math.pi * k / 8 + math.pi / 8
        d = Vector((0, math.cos(a), math.sin(a)))
        R.hull(f"fin{n}{k}", [d * r + Vector((x, 0, 0)) + Vector((0, -d.z, d.y)) * t for r in (RO - 0.05, RO + 0.14) for x in (-w / 2 + 0.03, w / 2 - 0.03)
                              for t in (-0.03, 0.03)], M["fins_hs"], bev=0.0)
    R.box(f"feed{n}", -0.2, 0.2, RO - 0.1, RO + 0.35, -0.3, 0.3, M["armour"], bev=0.02)
    R.tube(f"fc{n}", [Vector((0.0, RO + 0.35, -0.2)), Vector((0.0, RO + 0.55, -0.6)), Vector((0.0, RO + 0.55, -1.2))], 0.05, M["rubber"], bend=0.2)
    for sy in (-1, 1):
        R.box(f"foot{n}{sy}", -0.22, 0.22, sy * 0.75 - 0.15, sy * 0.75 + 0.15, -RO - 0.2, -RI * 0.8, M["truss"], bev=0.01)
