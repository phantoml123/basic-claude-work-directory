"""Gantry bridge (docs/planet/17-buildings-by-component.md, Regolith Bore and Ore Mine).

A travelling bridge over a cut pit: an end truck on each rail (L19), with flanged wheels, drive motors, buffers
and a current collector on the conductor rail; an A-frame leg on each truck; two Warren truss girders spanning
the pit, with a walkway and railing along the outside of one; a trolley running on the top chords, carrying a
machinery house with a radiator panel and a hoist drum, from which the cutter mast hangs through the gap between
the girders; a festoon of cable loops along the other girder; floodlamps under the bridge and beacons on top.

Local frame: the rails run along x at y = -span/2 and +span/2 (rail top at RT); the bridge is at x = 0.
"""
import math

from mathutils import Vector

import real as R
import fittings as F
import comp_rail_track as RTK
import comp_cutter_mast as CM

RT = RTK.TOP
ZB = 7.2            # bottom chord
DEPTH = 1.8         # truss depth
GX = 0.95           # girder planes at x = +-GX


def FOOT(span=20.0, **_):
    return (-3.0, 3.0, -span / 2 - 1.2, span / 2 + 1.2)


def VIEWS(span=20.0, **_):
    return {"day": ((16.0, -20.0, 6.0), (0.0, 0.0, 4.5), 26, False),
            "night": ((16.0, -20.0, 6.0), (0.0, 0.0, 4.5), 26, True),
            "truck": ((4.5, -span / 2 - 4.0, 2.2), (0.0, -span / 2, 2.0), 28, False),
            "trolley": ((5.0, 4.0, ZB + DEPTH + 3.0), (0.0, 1.5, ZB + DEPTH + 0.8), 28, False)}


def chord(name, y0, y1, x, z, M, w=0.3):
    R.box(name, x - w / 2, x + w / 2, y0, y1, z - w / 2, z + w / 2, M["truss"], bev=0.01)


def build(M, span=20.0, trolley=1.5, reach=-4.0, mast=True):
    hs = span / 2
    zt = ZB + DEPTH
    for sy in (-1, 1):
        y = sy * hs
        # end truck
        R.box(f"truck{sy}", -2.1, 2.1, y - 0.4, y + 0.4, RT + 0.25, RT + 1.05, M["armour"], bev=0.03)
        for x in (-1.45, 1.45):
            R.cyl(f"wh{sy}{x}", (x, y - 0.12, RT + 0.36), (x, y + 0.12, RT + 0.36), 0.36, M["dark"], verts=28, bev=0.01)
            for dy in (-0.07, 0.07):
                R.cyl(f"whf{sy}{x}{dy}", (x, y + dy - 0.015, RT + 0.36), (x, y + dy + 0.015, RT + 0.36), 0.4, M["steel"], verts=28)
            R.cyl(f"mot{sy}{x}", (x, y + sy * 0.45, RT + 0.6), (x, y + sy * 1.05, RT + 0.6), 0.2, M["dark"], verts=20, bev=0.01)
            for k in range(5):
                yy = y + sy * (0.5 + k * 0.1)
                R.cyl(f"mf{sy}{x}{k}", (x, yy, RT + 0.6), (x, yy + sy * 0.025, RT + 0.6), 0.23, M["fins_hs"], verts=20)
        for x in (-2.1, 2.1):
            R.cyl(f"tb{sy}{x}", (x, y, RT + 0.6), (x + math.copysign(0.3, x), y, RT + 0.6), 0.12, M["rubber"], verts=14, bev=0.01)
        cy = y + sy * (RTK.GW / 2 + 0.22)
        R.box(f"coll{sy}", 0.4, 0.5, min(y, cy), max(y, cy), RT + 0.15, RT + 0.3, M["truss"], bev=0.004)
        R.box(f"shoe{sy}", 0.3, 0.6, cy - 0.04, cy + 0.04, RTK.TOP - 0.16 - RTK.GH + 0.25, RT + 0.15, M["dark"], bev=0.004)
        # A-frame leg
        for x0, x1 in ((-1.9, -GX), (1.9, GX)):
            a, b = Vector((x0, y, RT + 1.05)), Vector((x1, y, ZB - 0.15))
            d = (b - a).normalized()
            n = Vector((0, 1, 0)).cross(d).normalized()
            R.hull(f"leg{sy}{x0}", [p + n * dn + Vector((0, dy, 0)) for p in (a, b) for dn in (-0.2, 0.2) for dy in (-0.25, 0.25)], M["pier"], bev=0.02)
        R.box(f"legtie{sy}", -1.4, 1.4, y - 0.15, y + 0.15, RT + 3.2, RT + 3.5, M["truss"], bev=0.01)
        R.box(f"legcap{sy}", -GX - 0.3, GX + 0.3, y - 0.45, y + 0.45, ZB - 0.3, ZB + 0.15, M["truss"], bev=0.02)
        F.beacon(f"bcn{sy}", (GX, y, zt + 0.2), M, size=1.4)
    # truss girders
    y0, y1 = -hs - 0.6, hs + 0.6
    n = max(4, round(span / 2.5))
    ys = [y0 + (y1 - y0) * i / n for i in range(n + 1)]
    for gx in (-GX, GX):
        chord(f"bc{gx}", y0, y1, gx, ZB, M)
        chord(f"tc{gx}", y0, y1, gx, zt, M)
        for i, y in enumerate(ys):
            R.box(f"v{gx}{i}", gx - 0.1, gx + 0.1, y - 0.1, y + 0.1, ZB, zt, M["truss"], bev=0.006)
            if i < n:
                a, b = (Vector((gx, y, ZB)), Vector((gx, ys[i + 1], zt))) if i % 2 == 0 else (Vector((gx, y, zt)), Vector((gx, ys[i + 1], ZB)))
                R.cyl(f"dg{gx}{i}", a, b, 0.07, M["galv"], verts=10)
        R.box(f"trail{gx}", gx - 0.06, gx + 0.06, y0, y1, zt + 0.15, zt + 0.25, M["galv"], bev=0.006)
    for y in (y0 + 0.2, y1 - 0.2):
        R.box(f"xt{y:.1f}", -GX, GX, y - 0.12, y + 0.12, zt - 0.12, zt + 0.12, M["truss"], bev=0.008)
        R.box(f"xb{y:.1f}", -GX, GX, y - 0.12, y + 0.12, ZB - 0.12, ZB + 0.12, M["truss"], bev=0.008)
    # walkway outside the +x girder
    wx0, wx1 = GX + 0.18, GX + 1.0
    R.box("walk", wx0, wx1, y0, y1, ZB - 0.2, ZB - 0.16, M["grate"], bev=0.003, seg=1)
    for i, y in enumerate(ys):
        R.box(f"wbr{i}", GX, wx1, y - 0.05, y + 0.05, ZB - 0.3, ZB - 0.2, M["truss"], bev=0.004)
    F.railing("wrail", [(wx1 - 0.04, y0), (wx1 - 0.04, y1)], ZB - 0.16, M, spacing=1.6)
    # festoon along the -x girder
    fx = -GX - 0.4
    R.cyl("mess", (fx, y0, zt - 0.1), (fx, y1, zt - 0.1), 0.012, M["steel"], verts=6)
    nf = int((y1 - y0) / 1.6)
    for i in range(nf):
        ya, yb = y0 + i * (y1 - y0) / nf + 0.2, y0 + (i + 1) * (y1 - y0) / nf - 0.2
        R.box(f"fc{i}", fx - 0.06, fx + 0.06, ya - 0.06, ya + 0.06, zt - 0.2, zt - 0.05, M["dark"], bev=0.006)
        R.tube(f"fl{i}", [Vector((fx, ya, zt - 0.2)), Vector((fx, ya + 0.2, zt - 0.85)), Vector((fx, yb - 0.2, zt - 0.85)), Vector((fx, yb, zt - 0.2))],
               0.035, M["rubber"], bend=0.25)
    for gx in (-GX, -GX - 0.2):
        R.box(f"fbr{gx}", min(gx, fx), max(gx, fx) + 0.06, y0 + 0.1, y0 + 0.2, zt - 0.15, zt - 0.05, M["truss"], bev=0.003)
    # floodlamps under the bridge
    for y in (-hs * 0.55, -hs * 0.15, hs * 0.25, hs * 0.65):
        F.floodlamp(f"bl{y:.1f}", (GX + 0.05, y, ZB - 0.35), (0.25, 0, -1), M, energy=1400, size_deg=95)
    # trolley on the top chords
    ty = trolley
    R.box("tframe", -GX - 0.35, GX + 0.35, ty - 1.5, ty + 1.5, zt + 0.32, zt + 0.72, M["truss"], bev=0.02)
    for gx in (-GX, GX):
        for y in (ty - 1.1, ty + 1.1):
            R.cyl(f"tw{gx}{y:.1f}", (gx - 0.08, y, zt + 0.42), (gx + 0.08, y, zt + 0.42), 0.17, M["dark"], verts=20, bev=0.006)
    R.box("thouse", -GX - 0.2, GX + 0.2, ty + 0.05, ty + 1.45, zt + 0.72, zt + 2.5, M["armour"], bev=0.04)
    R.box("throof", -GX - 0.3, GX + 0.3, ty - 0.05, ty + 1.55, zt + 2.5, zt + 2.62, M["dark"], bev=0.02)
    for k in range(9):
        x = -GX + 2 * GX * k / 8
        R.box(f"trad{k}", x - 0.012, x + 0.012, ty + 1.46, ty + 1.62, zt + 0.95, zt + 2.3, M["radiator"], bev=0.002)
    R.cyl("hoist", (-GX + 0.05, ty - 0.75, zt + 1.15), (GX - 0.05, ty - 0.75, zt + 1.15), 0.4, M["dark"], verts=28, bev=0.01)
    for x in (-GX - 0.05, GX + 0.05):
        R.box(f"hst{x}", x - 0.06, x + 0.06, ty - 1.05, ty - 0.45, zt + 0.72, zt + 1.6, M["truss"], bev=0.006)
    R.box("tstrip", -GX - 0.21, GX + 0.21, ty + 0.04, ty + 0.06, zt + 2.3, zt + 2.34, M["strip"], bev=0.0)
    if mast:
        with R.group("mast", loc=(0.0, ty - 0.75 + 0.0, 0.0)):
            CM.build(M, top=zt + 0.72, foot=reach)
