"""Track pylon (docs/planet/17-buildings-by-component.md, Mass Driver).

A pylon carrying the mass driver's track girder: a printed footing, two tapering box legs that lean in, a tie
beam, and a cap beam with bearing pads under the girder.

Local frame: the pylon stands on the origin, the track running along x; the girder's underside is at z = top.
"""
from mathutils import Vector

import real as R


def FOOT(**_):
    return (-1.6, 1.6, -3.0, 3.0)


def VIEWS(top=6.0, **_):
    return {"day": ((6.0, -8.0, 2.0), (0.0, 0.0, top * 0.5), 28, False)}


def build(M, top=6.0):
    R.box("footing", -1.4, 1.4, -2.8, 2.8, -0.4, 0.4, M["printed"], bev=0.03)
    for sy in (-1, 1):
        a = Vector((0, sy * 2.1, 0.4))
        b = Vector((0, sy * 1.0, top - 0.6))
        R.hull(f"leg{sy}", [p + Vector((dx, dy, 0)) for (p, w) in ((a, 0.5), (b, 0.35)) for dx in (-w, w) for dy in (-0.3, 0.3)], M["pier"], bev=0.03)
    R.box("tie", -0.25, 0.25, -1.6, 1.6, top * 0.45, top * 0.45 + 0.35, M["truss"], bev=0.02)
    R.box("cap", -0.7, 0.7, -1.6, 1.6, top - 0.6, top - 0.15, M["truss"], bev=0.03)
    for sy in (-1, 1):
        R.box(f"brg{sy}", -0.35, 0.35, sy * 0.55 - 0.25, sy * 0.55 + 0.25, top - 0.15, top, M["dark"], bev=0.01)
