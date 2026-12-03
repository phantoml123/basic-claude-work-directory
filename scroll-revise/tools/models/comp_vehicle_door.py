"""L6, vehicle door (docs/planet/17-buildings-by-component.md).

A tall segmented door in a heavy frame: the jambs and head stand proud of the wall as a dark portal; the door
leaf is a stack of horizontal armoured segments with dark joints; guide rails up both sides; a lit strip at the
head seal and down both jamb seals; two lamps on brackets above; a control box and a bollard either side.

Local frame: the wall face is y = 0 and the door faces -y; the opening is centred on x = 0 from z = z0.
"""
from mathutils import Vector

import real as R
import fittings as F


def FOOT(w=6.0, **_):
    return (-w / 2 - 1.5, w / 2 + 1.5, -2.5, 0.5)


def VIEWS(w=6.0, h=6.5, **_):
    return {"day": ((w * 0.9, -w * 1.5, 2.5), (0.0, 0.0, h * 0.5), 28, False),
            "night": ((w * 0.9, -w * 1.5, 2.5), (0.0, 0.0, h * 0.5), 28, True)}


def build(M, w=6.0, h=6.5, z0=0.0, depth=0.9):
    hw = w / 2
    # portal frame
    for sx in (-1, 1):
        R.box(f"jamb{sx}", sx * hw + (0.0 if sx > 0 else -0.55), sx * hw + (0.55 if sx > 0 else 0.0), -depth, 0.05, z0, z0 + h + 0.7, M["dark"], bev=0.03)
        R.box(f"rail{sx}", sx * (hw - 0.12) - 0.08, sx * (hw - 0.12) + 0.08, -depth + 0.2, -depth + 0.4, z0, z0 + h, M["truss"], bev=0.008)
        R.box(f"seal{sx}", sx * hw - 0.02 if sx > 0 else sx * hw - 0.0, sx * hw + 0.0 if sx > 0 else sx * hw + 0.02, -depth - 0.005, -depth + 0.2,
              z0 + 0.1, z0 + h - 0.1, M["strip"], bev=0.0)
    R.box("head", -hw - 0.55, hw + 0.55, -depth, 0.05, z0 + h, z0 + h + 0.7, M["dark"], bev=0.03)
    R.box("hseal", -hw + 0.1, hw - 0.1, -depth - 0.005, -depth + 0.2, z0 + h - 0.03, z0 + h, M["strip"], bev=0.0)
    # door leaf in segments
    n = max(4, int(h / 0.75))
    sh = h / n
    for k in range(n):
        zz = z0 + k * sh
        R.box(f"seg{k}", -hw + 0.05, hw - 0.05, -depth + 0.4, -depth + 0.55, zz + 0.02, zz + sh - 0.02, M["armour"], bev=0.015)
        R.box(f"segj{k}", -hw + 0.05, hw - 0.05, -depth + 0.42, -depth + 0.44, zz + sh - 0.03, zz + sh + 0.01, M["black"], bev=0.0)
        for x in (-hw * 0.6, 0.0, hw * 0.6):
            R.box(f"segr{k}{x:.1f}", x - 0.06, x + 0.06, -depth + 0.37, -depth + 0.4, zz + 0.1, zz + sh - 0.1, M["dark"], bev=0.004)
    # lamps, control box, bollards
    for sx in (-1, 1):
        F.floodlamp(f"lamp{sx}", (sx * (hw + 0.3), -depth - 0.45, z0 + h + 0.9), (0, -0.5, -0.85), M, energy=700)
        R.box(f"lampb{sx}", sx * (hw + 0.3) - 0.05, sx * (hw + 0.3) + 0.05, -depth - 0.35, -depth, z0 + h + 0.8, z0 + h + 0.95, M["dark"], bev=0.004)
        R.cyl(f"boll{sx}", (sx * (hw + 0.9), -depth - 0.9, z0), (sx * (hw + 0.9), -depth - 0.9, z0 + 1.0), 0.12, M["dark"], verts=16, bev=0.01)
        R.cyl(f"bollb{sx}", (sx * (hw + 0.9), -depth - 0.9, z0 + 0.75), (sx * (hw + 0.9), -depth - 0.9, z0 + 0.85), 0.123, M["marking"], verts=16)
    F.junction_box("ctrl", hw + 0.6, hw + 1.0, z0 + 1.2, z0 + 1.8, -0.0, M, outward=-1)
