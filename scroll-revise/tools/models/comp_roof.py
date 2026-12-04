"""L3, roof kit (docs/planet/17-buildings-by-component.md).

What stands on a flat roof, laid out over a rectangle: a dark membrane deck with flush seams; air-handling units
on steel skids (louvred sides, access doors, fans under grilles on top, ducts into the roof); exhaust stacks with
flanges and deflector rings; small tilted radiator panels; a roof hatch housing; a grating walkway on pedestals
along the middle; cable trays on low stands; whip antennas.

    build(M, x0, x1, y0, y1, z)  # the roof's extent and height (local frame)
"""
import math
import random

from mathutils import Vector

import real as R
import fittings as F

FOOT = (-15.0, 15.0, -5.5, 5.5)
VIEWS = {
    "day": ((14.0, -15.0, 6.0), (2.0, 0.0, 0.8), 30, False),
    "night": ((14.0, -15.0, 6.0), (2.0, 0.0, 0.8), 30, True),
    "close": ((6.5, -5.2, 2.6), (2.2, 0.0, 1.0), 30, False),
}


def build(M, x0=-15.0, x1=15.0, y0=-5.4, y1=5.4, z=0.0, seed=3, deck=True):
    rnd = random.Random(seed)
    if deck:
        R.box("deck", x0, x1, y0, y1, z - 0.06, z + 0.04, M["roof"], bev=0.01)
    yc = (y0 + y1) / 2
    zt = z + 0.04
    # the walkway along the middle
    walk = (yc - 0.45, yc + 0.45)
    R.box("walk", x0 + 0.6, x1 - 0.6, walk[0], walk[1], zt + 0.14, zt + 0.18, M["grate"], bev=0.004, seg=1)
    x = x0 + 1.0
    while x < x1 - 0.8:
        for y in walk:
            R.cyl(f"wped{x:.1f}{y:.1f}", (x, y, zt), (x, y, zt + 0.14), 0.04, M["steel"], verts=10)
        x += 1.5
    # units along both sides of the walkway, spaced along the roof
    xs = []
    x = x0 + 2.5
    while x < x1 - 2.5:
        xs.append(x)
        x += rnd.uniform(6.0, 7.5)
    for i, xc in enumerate(xs):
        side = 1 if i % 2 == 0 else -1
        yu = yc + side * (0.45 + 0.4 + 1.1)
        if i % 3 != 2:
            ahu(f"ahu{i}", xc, yu, 3.8 + rnd.uniform(-0.4, 0.6), 2.2, 1.7, zt, M, fans=2 + (i % 2))
        else:
            radiators(f"rad{i}", xc, yu, zt, M, side)
        # across the walkway: stacks, or a hatch
        yo = yc - side * 2.0
        if i == 1:
            roof_hatch("hatch", xc, yo, zt, M, side)
        else:
            for k in range(1 + (i % 2)):
                stack(f"st{i}{k}", xc - 0.8 + k * 1.6, yo + rnd.uniform(-0.4, 0.4), zt, 2.2 + rnd.uniform(0, 1.3), M)
        # a cable tray from the unit to the roof edge
        tray(f"tr{i}", xc + 2.4, yu, y1 - 0.4 if side > 0 else y0 + 0.4, zt, M)
    # whip antennas near the ends
    for (x, y) in ((x0 + 1.2, y0 + 1.0), (x1 - 1.4, y1 - 1.2), (x1 - 1.0, y0 + 1.4)):
        R.box(f"antb{x:.0f}{y:.0f}", x - 0.15, x + 0.15, y - 0.15, y + 0.15, zt, zt + 0.12, M["dark"], bev=0.01)
        R.cyl(f"anta{x:.0f}{y:.0f}", (x, y, zt + 0.12), (x, y, zt + 0.5), 0.05, M["dark"], verts=12)
        R.cyl(f"antw{x:.0f}{y:.0f}", (x, y, zt + 0.5), (x, y, zt + 3.2), 0.012, M["steel"], verts=8, r1=0.005)


def ahu(name, xc, yc, L, Wd, H, z, M, fans=2):
    """An air-handling unit on a steel skid."""
    x0, x1, y0, y1 = xc - L / 2, xc + L / 2, yc - Wd / 2, yc + Wd / 2
    for y in (y0 + 0.3, y1 - 0.3):
        R.sweep(f"{name}sk{y:.1f}", R.ibeam_section(0.2, 0.16, 0.025, 0.015), (x0 - 0.15, y, z + 0.1), (x1 + 0.15, y, z + 0.1),
                M["truss"], up=(0, 0, 1), bev=0.003, seg=1)
    zb = z + 0.2
    body = R.box(f"{name}b", x0, x1, y0, y1, zb, zb + H, M["tank"], bev=0.03, seg=3)
    # louvred intakes on the long sides, access door outlines at one end
    for s, yf in ((-1, y0), (1, y1)):
        for k in range(2):
            lx = x0 + 0.45 + k * (L * 0.38)
            R.cutter(f"{name}_cut", f"{name}lc{s}{k}", [(x, y, zz) for x in (lx, lx + 0.9) for y in (yf - s * 0.2, yf - s * 0.1)
                                                        for zz in (zb + 0.4, zb + H - 0.35)])
            n = 9
            for j in range(n):
                zz = zb + 0.45 + j * (H - 0.85) / (n - 1)
                R.hull(f"{name}l{s}{k}{j}", [(x, yf - s * d, zz + dz) for x in (lx, lx + 0.9) for (d, dz) in ((0.09, 0.03), (0.0, -0.03))],
                       M["dark"], bev=0.002, seg=1)
            R.box(f"{name}lb{s}{k}", lx, lx + 0.9, *sorted((yf - s * 0.1, yf - s * 0.095)), zb + 0.4, zb + H - 0.35, M["black"], bev=0)
        dx = x1 - 0.95
        for nm, q in (("l", (dx, dx + 0.012, zb + 0.15, zb + H - 0.15)), ("r", (dx + 0.75, dx + 0.762, zb + 0.15, zb + H - 0.15)),
                      ("b", (dx, dx + 0.762, zb + 0.15, zb + 0.162)), ("t", (dx, dx + 0.762, zb + H - 0.162, zb + H - 0.15))):
            R.cutter(f"{name}_cut", f"{name}dc{s}{nm}", [(x, y, zz) for x in q[:2] for y in (yf - s * 0.2, yf + s * 0.012) for zz in q[2:]])
        R.box(f"{name}dh{s}", dx + 0.62, dx + 0.66, *sorted((yf + s * 0.0, yf + s * 0.05)), zb + 0.6, zb + 1.0, M["steel"], bev=0.004)
    R.cut(body, f"{name}_cut")
    # fans on top: shroud, guard spokes, hub
    zt = zb + H
    for k in range(fans):
        fx = x0 + L * (k + 0.5) / fans
        R.cyl(f"{name}fs{k}", (fx, yc, zt - 0.02), (fx, yc, zt + 0.32), 0.62, M["dark"], verts=40, bev=0.01)
        R.cyl(f"{name}fi{k}", (fx, yc, zt + 0.05), (fx, yc, zt + 0.33), 0.56, M["black"], verts=40)
        for j in range(8):
            a = math.pi * j / 8
            d = Vector((math.cos(a), math.sin(a), 0)) * 0.6
            R.cyl(f"{name}fg{k}{j}", (fx - d.x, yc - d.y, zt + 0.335), (fx + d.x, yc + d.y, zt + 0.335), 0.008, M["steel"], verts=6)
        for rr in (0.2, 0.4):
            ring = [(fx + rr * math.cos(t), yc + rr * math.sin(t), zt + 0.335) for t in [2 * math.pi * i / 24 for i in range(25)]]
            R.tube(f"{name}fr{k}{rr}", ring, 0.007, M["steel"], bend=0.01)
        R.cyl(f"{name}fh{k}", (fx, yc, zt + 0.25), (fx, yc, zt + 0.34), 0.09, M["dark"], verts=16)
    # a duct down into the roof at the near end
    R.rbox(f"{name}du", x0 - 0.7, x0 + 0.05, yc - 0.35, yc + 0.35, zb + 0.4, zb + 1.1, M["dark"], radius=0.04, seg=3)
    R.rbox(f"{name}dd", x0 - 0.7, x0 - 0.05, yc - 0.35, yc + 0.35, z - 0.05, zb + 1.1, M["dark"], radius=0.04, seg=3)
    R.box(f"{name}df", x0 - 0.78, x0 + 0.03, yc - 0.43, yc + 0.43, z, z + 0.08, M["dark"], bev=0.01)
    F.junction_box(f"{name}jb", xc - 0.3, xc + 0.1, zb + 0.5, zb + 0.9, y0, M, depth=0.14)


def stack(name, x, y, z, h, M):
    """An exhaust stack: base plate, flanged sections, stay brackets, a deflector ring at the top."""
    R.box(f"{name}bp", x - 0.35, x + 0.35, y - 0.35, y + 0.35, z, z + 0.04, M["steel"], bev=0.005)
    for (dx, dy) in ((-0.27, -0.27), (0.27, -0.27), (-0.27, 0.27), (0.27, 0.27)):
        R.bolt(f"{name}b{dx}{dy}", (x + dx, y + dy, z + 0.04), (0, 0, 1), M, size=0.016)
    R.cyl(f"{name}p", (x, y, z + 0.04), (x, y, z + h), 0.2, M["steel"], verts=28)
    zz = z + 0.6
    k = 0
    while zz < z + h - 0.3:
        R.cyl(f"{name}f{k}", (x, y, zz - 0.025), (x, y, zz + 0.025), 0.26, M["steel"], verts=28, bev=0.004)
        zz += 1.0
        k += 1
    for a in (0.0, 2.1, 4.2):
        d = Vector((math.cos(a), math.sin(a), 0))
        R.hull(f"{name}g{a}", [Vector((x, y, z + 0.04)) + d * 0.2 + t * 0.012 + Vector((0, 0, zz0)) for zz0 in (0.0, 0.5)
                               for t in (Vector((-d.y, d.x, 0)), Vector((d.y, -d.x, 0)))] +
               [Vector((x, y, z + 0.04)) + d * 0.34 + t * 0.012 for t in (Vector((-d.y, d.x, 0)), Vector((d.y, -d.x, 0)))],
               M["steel"], bev=0.002, seg=1)
    R.cyl(f"{name}d", (x, y, z + h + 0.12), (x, y, z + h + 0.2), 0.34, M["dark"], verts=28, bev=0.005)
    for a in (0.0, 2.1, 4.2):
        d = Vector((math.cos(a), math.sin(a), 0)) * 0.2
        R.cyl(f"{name}ds{a}", (x + d.x, y + d.y, z + h), (x + d.x, y + d.y, z + h + 0.12), 0.012, M["steel"], verts=6)
    R.cyl(f"{name}in", (x, y, z + h - 0.05), (x, y, z + h + 0.002), 0.17, M["black"], verts=24)


def radiators(name, xc, yc, z, M, side):
    """Three small radiator panels tilted toward the sky on a frame, with headers and flexible hoses."""
    for k in range(3):
        x = xc - 1.6 + k * 1.6
        L = R.empty(f"{name}L{k}", loc=(x, yc, z + 0.9))
        L.rotation_euler = (math.radians(-28 * side), 0, 0)
        R.box(f"{name}fr{k}", -0.7, 0.7, -0.9, 0.9, -0.05, 0.0, M["truss"], L, bev=0.006)
        n = 14
        for j in range(n):
            xx = -0.62 + j * 1.24 / (n - 1)
            R.box(f"{name}fn{k}{j}", xx - 0.03, xx + 0.03, -0.82, 0.82, 0.0, 0.02, M["radiator"], L, bev=0.002, seg=1)
        for s in (-1, 1):
            R.cyl(f"{name}hd{k}{s}", (-0.68, s * 0.86, 0.02), (0.68, s * 0.86, 0.02), 0.035, M["steel"], L, verts=12)
        for s in (-1, 1):
            R.box(f"{name}lg{k}{s}", x + s * 0.6 - 0.04, x + s * 0.6 + 0.04, yc - 0.04, yc + 0.04, z, z + 0.9, M["truss"], bev=0.004)
        R.tube(f"{name}hs{k}", [(x + 0.68, yc + 0.6 * side, z + 1.2), (x + 0.75, yc + 0.6 * side, z + 0.6), (x + 0.75, yc, z + 0.02)],
               0.025, M["rubber"], bend=0.2)


def roof_hatch(name, x, y, z, M, side):
    """The stair housing that opens onto the roof: a box with a sloped top, a door, a lamp."""
    s = -side
    h0, h1 = 2.5, 2.9
    pts = [(xx, yy, z) for xx in (x - 1.1, x + 1.1) for yy in (y - 1.0, y + 1.0)]
    pts += [(xx, y + s * 1.0, z + h1) for xx in (x - 1.1, x + 1.1)] + [(xx, y - s * 1.0, z + h0) for xx in (x - 1.1, x + 1.1)]
    hb = R.hull(name, pts, M["pier"], bev=0.02, seg=3)
    yf = y - s * 1.0
    R.cutter(f"{name}_cut", f"{name}dc", [(xx, yy, zz) for xx in (x - 0.45, x + 0.45) for yy in (yf - s * 0.3, yf + s * 0.12)
                                          for zz in (z + 0.08, z + 2.1)])
    R.cut(hb, f"{name}_cut")
    R.box(f"{name}dr", x - 0.45, x + 0.45, *sorted((yf + s * 0.06, yf + s * 0.1)), z + 0.08, z + 2.1, M["skirt"], bev=0.008)
    R.box(f"{name}hd", x + 0.28, x + 0.32, *sorted((yf + s * 0.0, yf + s * 0.06)), z + 0.95, z + 1.25, M["steel"], bev=0.004)
    R.rbox(f"{name}lp", x - 0.25, x + 0.25, *sorted((yf - s * 0.16, yf + s * 0.01)), z + 2.25, z + 2.37, M["dark"], radius=0.02, seg=3)
    R.box(f"{name}ll", x - 0.2, x + 0.2, *sorted((yf - s * 0.14, yf - s * 0.02)), z + 2.24, z + 2.25, M["led"], bev=0)
    R.spot(f"{name}L", (x, yf - s * 0.1, z + 2.2), (0, -s * 0.6, -1), 150, size_deg=120, blend=0.8)


def tray(name, x, ya, yb, z, M):
    """A cable tray on low stands, from (x, ya) to (x, yb)."""
    R.sweep(f"{name}t", [(-0.15, 0.0), (0.15, 0.0), (0.15, 0.1), (0.14, 0.1), (0.14, 0.01), (-0.14, 0.01), (-0.14, 0.1), (-0.15, 0.1)],
            (x, ya, z + 0.3), (x, yb, z + 0.3), M["dark"], up=(0, 0, 1), bev=0.002, seg=1)
    for k, dx in enumerate((-0.08, 0.0, 0.08)):
        R.cyl(f"{name}c{k}", (x + dx, ya, z + 0.33), (x + dx, yb, z + 0.33), 0.022, M["rubber"], verts=10)
    y0, y1 = sorted((ya, yb))
    y = y0 + 0.3
    while y < y1:
        R.box(f"{name}s{y:.1f}", x - 0.18, x + 0.18, y - 0.03, y + 0.03, z, z + 0.3, M["truss"], bev=0.004)
        y += 1.2
