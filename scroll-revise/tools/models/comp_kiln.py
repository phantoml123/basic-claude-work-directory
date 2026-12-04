"""Rotary kiln (docs/planet/17-buildings-by-component.md, Smelter).

A long rotating kiln, falling gently toward its hot end: the shell in welded courses with dark bands, riding on
tyres over pairs of rollers in steel frames on printed piers; a girth gear near the middle, driven by a motor and
gearbox; at the high end the feed housing with its chute and a gas offtake duct to a filter box; at the low end the
firing hood, a heavy box with a grille that glows cool white where the charge is hottest, and a cooler beneath it
discharging onto the ground; access platforms with railings at the hood and the drive.

Local frame: the kiln's axis runs along x from the hood (x = 0, low) to the feed end (x = length, high).
"""
import math

from mathutils import Vector

import real as R
import fittings as F

RK = 1.6            # shell radius
SLOPE = math.radians(3.0)
Z0 = 3.4            # axis height at the hood end


def FOOT(length=22.0, **_):
    return (-4.5, length + 4.5, -3.5, 3.5)


def VIEWS(length=22.0, **_):
    return {"day": ((length * 0.75, -16.0, 6.0), (length * 0.45, 0.0, 3.5), 26, False),
            "night": ((length * 0.75, -16.0, 6.0), (length * 0.45, 0.0, 3.5), 26, True),
            "hood": ((5.5, -9.0, 3.0), (-1.0, 0.0, 3.0), 28, False)}


def axis(x, length):
    return Vector((x, 0.0, Z0 + x * math.tan(SLOPE)))


def build(M, length=22.0):
    d = Vector((math.cos(SLOPE), 0, math.sin(SLOPE)))
    R.cyl("shell", axis(0.0, length), axis(length, length), RK, M["tank"], verts=48)
    for k in range(1, int(length / 2.2)):
        x = k * 2.2
        R.cyl(f"band{k}", axis(x - 0.05, length), axis(x + 0.05, length), RK + 0.02, M["dark"], verts=48)
    stations = [length * f for f in (0.14, 0.42, 0.7, 0.93)]
    for j, x in enumerate(stations):
        c = axis(x, length)
        R.cyl(f"tyre{j}", c - d * 0.3, c + d * 0.3, RK + 0.25, M["machined"], verts=48, bev=0.01)
        R.box(f"pier{j}", x - 1.0, x + 1.0, -2.0, 2.0, -0.3, 0.9, M["printed"], bev=0.02)
        R.box(f"frame{j}", x - 0.8, x + 0.8, -1.9, 1.9, 0.9, c.z - RK - 0.55, M["truss"], bev=0.02)
        for sy in (-1, 1):
            a = math.radians(30.0) * sy
            p = c + Vector((0, math.sin(a) * (RK + 0.25 + 0.3), -math.cos(a) * (RK + 0.25 + 0.3)))
            R.cyl(f"roll{j}{sy}", p - d * 0.35, p + d * 0.35, 0.3, M["machined"], verts=24, bev=0.01)
            R.box(f"brg{j}{sy}", x - 0.6, x + 0.6, p.y - 0.2 + sy * 0.15, p.y + 0.2 + sy * 0.15, c.z - RK - 0.55, p.z - 0.05, M["dark"], bev=0.01)
    # girth gear and drive
    gx = length * 0.56
    g = axis(gx, length)
    R.cyl("girth", g - d * 0.18, g + d * 0.18, RK + 0.45, M["machined"], verts=64, bev=0.006)
    R.box("gguard", gx - 0.4, gx + 0.4, -RK - 0.8, -RK + 0.2, g.z - RK - 0.6, g.z + 0.3, M["armour"], bev=0.03)
    R.box("gbox", gx - 0.7, gx + 0.7, -RK - 2.4, -RK - 0.8, 0.9, 2.3, M["dark"], bev=0.03)
    R.cyl("gmot", (gx + 0.7, -RK - 1.6, 1.6), (gx + 2.0, -RK - 1.6, 1.6), 0.4, M["dark"], verts=24, bev=0.01)
    for k in range(7):
        x = gx + 0.85 + k * 0.15
        R.cyl(f"gmf{k}", (x, -RK - 1.6, 1.6), (x + 0.04, -RK - 1.6, 1.6), 0.46, M["fins_hs"], verts=24)
    R.box("gbase", gx - 0.9, gx + 2.2, -RK - 2.6, -RK - 0.6, -0.3, 0.9, M["printed"], bev=0.02)
    F.platform("gplat", gx - 1.6, gx + 1.6, -RK - 0.5, RK + 0.5, 1.2, M, legs=True)
    # feed end
    fe = axis(length, length)
    R.box("feedhouse", length - 0.3, length + 2.4, -RK - 0.5, RK + 0.5, fe.z - RK - 0.6, fe.z + RK + 1.4, M["armour"], bev=0.04)
    R.hull("feedchute", [Vector((length + 0.4 + dx, dy, fe.z + RK + 1.4 + dz)) for dx in (-0.3, 0.3) for dy in (-0.3, 0.3) for dz in (0.0, 1.8)],
           M["dark"], bev=0.01)
    R.tube("offtake", [Vector((length + 1.8, 0.0, fe.z + RK + 1.4)), Vector((length + 1.8, 0.0, fe.z + RK + 3.0)), Vector((length + 1.8, 3.6, fe.z + RK + 3.0)),
                       Vector((length + 1.8, 3.6, 3.4))], 0.45, M["tank"], bend=0.6)
    R.box("filter", length + 0.6, length + 3.0, 3.0, 5.0, -0.3, 3.4, M["armour"], bev=0.04)
    R.box("filterr", length + 0.5, length + 3.1, 2.9, 5.1, 3.4, 3.55, M["dark"], bev=0.02)
    for k in range(4):
        R.hull(f"fhop{k}", [Vector((length + 0.9 + k * 0.55 + dx, 4.0 + dy, z)) for dx in (-0.22, 0.22) for dy in (-0.8, 0.8) for z in (0.4,)] +
               [Vector((length + 0.9 + k * 0.55, 4.0, 0.0))], M["dark"], bev=0.0)
    # firing hood with the glowing grille, cooler below
    h0 = axis(0.0, length)
    R.box("hood", -3.2, 0.4, -RK - 0.9, RK + 0.9, 0.0, h0.z + RK + 1.6, M["armour"], bev=0.05)
    R.box("hoodr", -3.35, 0.55, -RK - 1.05, RK + 1.05, h0.z + RK + 1.6, h0.z + RK + 1.8, M["dark"], bev=0.02)
    R.cyl("seal", h0 - d * 0.0, h0 + d * 0.45, RK + 0.3, M["dark"], verts=48, bev=0.01)
    R.box("grframe", -1.85, -0.75, -RK - 0.95, -RK - 0.9, h0.z - 0.45, h0.z + 0.45, M["dark"], bev=0.01)
    R.box("grille", -1.72, -0.88, -RK - 0.96, -RK - 0.95, h0.z - 0.32, h0.z + 0.32, M["backlight"], bev=0.0)
    for k in range(4):
        x = -1.62 + k * 0.21
        R.box(f"grb{k}", x - 0.03, x + 0.03, -RK - 0.99, -RK - 0.94, h0.z - 0.36, h0.z + 0.36, M["dark"], bev=0.0)
    R.spot("glowlight", (-1.3, -RK - 1.2, h0.z), (0, -1, -0.4), 60, size_deg=120, blend=0.9, radius=0.3, colour=(0.8, 0.92, 1.0))
    R.box("cooler", -5.6, -3.2, -1.2, 1.2, 0.0, 1.8, M["armour"], bev=0.03)
    R.hull("cchute", [Vector((-5.6 + dx, dy, z)) for dx in (0.0, -0.9) for dy in (-0.6, 0.6) for z in (1.0, 0.5 if dx < 0 else 1.0)], M["dark"], bev=0.01)
    F.platform("hplat", -3.1, 0.3, RK + 0.9, RK + 2.0, 2.4, M, legs=True)
    F.railing("hprail", [(-3.1, RK + 1.95), (0.3, RK + 1.95)], 2.4, M)
    F.stair("hstair", (0.9, RK + 1.45, 2.4), (1, 0), 0.0, M, width=0.9)
    F.beacon("beacon", (-1.4, 0.0, h0.z + RK + 1.8), M, size=1.5)
