"""Gantry crane (docs/planet/17-buildings-by-component.md, Assembler).

An outdoor gantry crane over the assembler's laydown yard: on each rail (L19) an end truck with wheels and a
motor; two box legs per side, tapering, braced by a sill beam; a deep box girder across the top with a walkway
and railing; a trolley on it with a hoist drum, ropes and a hook block; a small cab under one end (dark glazing,
nothing inside); beacons and floodlamps.

Local frame: rails along x at y = +-span/2; the crane at x = 0; the hook hangs at y = hook.
"""
from mathutils import Vector

import real as R
import fittings as F
import comp_rail_track as RTK

RT = RTK.TOP
ZG = 12.0           # girder underside


def FOOT(span=18.0, **_):
    return (-3.0, 3.0, -span / 2 - 1.5, span / 2 + 1.5)


def VIEWS(span=18.0, **_):
    return {"day": ((16.0, -20.0, 6.0), (0.0, 0.0, 7.0), 26, False),
            "night": ((16.0, -20.0, 6.0), (0.0, 0.0, 7.0), 26, True)}


def build(M, span=18.0, hook=2.0, hook_z=4.0):
    hs = span / 2
    for sy in (-1, 1):
        y = sy * hs
        R.box(f"truck{sy}", -2.4, 2.4, y - 0.4, y + 0.4, RT + 0.2, RT + 1.0, M["armour"], bev=0.03)
        for x in (-1.7, 1.7):
            R.cyl(f"wh{sy}{x}", (x, y - 0.12, RT + 0.32), (x, y + 0.12, RT + 0.32), 0.32, M["dark"], verts=24, bev=0.01)
        R.cyl(f"mot{sy}", (0.0, y + sy * 0.45, RT + 0.6), (0.0, y + sy * 1.05, RT + 0.6), 0.2, M["dark"], verts=18, bev=0.01)
        for x0, x1 in ((-2.0, -0.6), (2.0, 0.6)):
            a, b = Vector((x0, y, RT + 1.0)), Vector((x1, y, ZG))
            d = (b - a).normalized()
            n = Vector((0, 1, 0)).cross(d).normalized()
            R.hull(f"leg{sy}{x0}", [p + n * dn + Vector((0, dy, 0)) for (p, w) in ((a, 0.3), (b, 0.2)) for dn in (-w, w) for dy in (-0.32, 0.32)], M["pier"],
                   bev=0.02)
        R.box(f"sill{sy}", -1.6, 1.6, y - 0.2, y + 0.2, RT + 4.0, RT + 4.4, M["truss"], bev=0.01)
        F.beacon(f"bc{sy}", (0.0, y, ZG + 2.0), M, size=1.4)
    R.box("girder", -0.75, 0.75, -hs - 1.2, hs + 1.2, ZG, ZG + 2.0, M["armour"], bev=0.04)
    for k in range(int(span / 1.5) + 2):
        y = -hs - 1.0 + k * 1.5
        R.box(f"gst{k}", 0.75, 0.78, y - 0.05, y + 0.05, ZG + 0.1, ZG + 1.9, M["dark"], bev=0.0)
    R.box("walk", 0.78, 1.6, -hs - 1.2, hs + 1.2, ZG - 0.05, ZG + 0.0, M["grate"], bev=0.003, seg=1)
    F.railing("wr", [(1.55, -hs - 1.1), (1.55, hs + 1.1)], ZG, M, spacing=1.8)
    for sx in (-1, 1):
        R.box(f"trail{sx}", sx * 0.6 - 0.06, sx * 0.6 + 0.06, -hs - 1.2, hs + 1.2, ZG + 2.0, ZG + 2.12, M["galv"], bev=0.006)
    # trolley and hoist
    ty = hook
    R.box("trolley", -1.0, 1.0, ty - 1.1, ty + 1.1, ZG + 2.12, ZG + 2.7, M["truss"], bev=0.02)
    R.box("thouse", -0.9, 0.9, ty + 0.1, ty + 1.05, ZG + 2.7, ZG + 3.8, M["armour"], bev=0.03)
    R.cyl("drum", (-0.8, ty - 0.55, ZG + 3.1), (0.8, ty - 0.55, ZG + 3.1), 0.38, M["dark"], verts=24, bev=0.01)
    for x in (-0.95, 0.95):
        R.box(f"drs{x}", x - 0.05, x + 0.05, ty - 0.95, ty - 0.15, ZG + 2.7, ZG + 3.5, M["truss"], bev=0.004)
    for x in (-1.05, 1.05):
        R.cyl(f"rope{x}", (x * 0.9, ty - 0.55, ZG + 2.7), (x * 0.3, ty, hook_z + 1.6), 0.018, M["steel"], verts=6)
    R.box("block", -0.45, 0.45, ty - 0.3, ty + 0.3, hook_z + 0.8, hook_z + 1.7, M["dark"], bev=0.03)
    R.box("blockstripe", -0.46, 0.46, ty - 0.31, ty + 0.31, hook_z + 1.25, hook_z + 1.35, M["marking"], bev=0.0)
    R.cyl("hookshank", (0, ty, hook_z + 0.8), (0, ty, hook_z + 0.5), 0.06, M["steel"], verts=10)
    R.tube("hook", [Vector((0, ty, hook_z + 0.5)), Vector((0, ty, hook_z + 0.1)), Vector((0, ty + 0.3, hook_z + 0.05)), Vector((0, ty + 0.35, hook_z + 0.35))],
           0.05, M["steel"], bend=0.15)
    # cab under the -y end
    R.box("cab", -1.0, 1.0, -hs + 0.6, -hs + 2.4, ZG - 2.4, ZG - 0.1, M["armour"], bev=0.04)
    R.box("cabglass", -1.02, 1.02, -hs + 0.8, -hs + 2.2, ZG - 1.9, ZG - 0.8, M["glass"], bev=0.0)
    R.box("cabdark", -0.95, 0.95, -hs + 0.85, -hs + 2.15, ZG - 1.85, ZG - 0.85, M["black"], bev=0.0)
    for y in (-hs * 0.4, hs * 0.4):
        F.floodlamp(f"fl{y:.0f}", (-0.9, y, ZG - 0.3), (-0.3, 0, -1), M, energy=1500, size_deg=90)
