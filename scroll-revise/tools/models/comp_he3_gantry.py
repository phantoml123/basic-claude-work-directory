"""Helium-3 processing gantry (docs/planet/17-buildings-by-component.md, Helium-3 Extractor).

A gantry that crawls along two rails (L19) over the maria, skimming the top of the regolith, heating it to drive
off its trapped gases and putting it back behind: end trucks with wheels and motors; a portal on each side
carrying a deck; at the front a bucket wheel on a boom that scoops the surface and drops onto an inclined
elevator; on the deck the heated drum, a long cylinder on tyre rollers, its ends hooded and glowing cool white
through grilles; a gas hood and insulated line to a collection tank and compressor; a radiator wing for the
compressor's heat; at the back the spoil chute, a wide flared duct that lays the spent regolith down in a ridge;
a hose reel that pays out the gas and power hose into a trough along the rail; lamps and beacons.

Local frame: the rails run along x at y = -span/2 and +span/2; the gantry travels toward +x (its front).
"""
import math

from mathutils import Vector

import real as R
import fittings as F
import comp_rail_track as RTK

RT = RTK.TOP
DZ = 6.2            # deck underside


def FOOT(span=14.0, **_):
    return (-6.0, 7.0, -span / 2 - 1.5, span / 2 + 1.5)


def VIEWS(span=14.0, **_):
    return {"day": ((17.0, -19.0, 7.0), (0.0, 0.0, 4.5), 26, False),
            "night": ((17.0, -19.0, 7.0), (0.0, 0.0, 4.5), 26, True),
            "front": ((11.0, -4.0, 2.4), (4.0, 0.0, 2.6), 26, False),
            "back": ((-12.0, -10.0, 4.0), (-3.5, 0.0, 3.5), 26, False)}


def build(M, span=14.0):
    hs = span / 2
    for sy in (-1, 1):
        y = sy * hs
        R.box(f"truck{sy}", -2.6, 2.6, y - 0.45, y + 0.45, RT + 0.25, RT + 1.1, M["armour"], bev=0.03)
        for x in (-1.9, -0.6, 0.6, 1.9):
            R.cyl(f"wh{sy}{x}", (x, y - 0.12, RT + 0.36), (x, y + 0.12, RT + 0.36), 0.36, M["dark"], verts=24, bev=0.01)
        for x in (-1.25, 1.25):
            R.cyl(f"mot{sy}{x}", (x, y + sy * 0.5, RT + 0.65), (x, y + sy * 1.1, RT + 0.65), 0.2, M["dark"], verts=18, bev=0.01)
        # portal legs
        for x in (-2.2, 2.2):
            R.box(f"leg{sy}{x}", x - 0.3, x + 0.3, y - 0.35, y + 0.35, RT + 1.1, DZ, M["pier"], bev=0.02)
        R.box(f"ltie{sy}", -2.2, 2.2, y - 0.2, y + 0.2, RT + 2.8, RT + 3.1, M["truss"], bev=0.01)
        R.cyl(f"lx{sy}", (-2.0, y, RT + 3.1), (2.0, y, DZ - 0.3), 0.07, M["galv"], verts=10)
        F.beacon(f"bc{sy}", (2.6, y, DZ + 0.75), M, size=1.4)
    # deck: two box girders across and a plate
    for x in (-2.2, 2.2):
        R.box(f"gird{x}", x - 0.35, x + 0.35, -hs - 0.5, hs + 0.5, DZ, DZ + 0.7, M["truss"], bev=0.02)
    R.box("deck", -2.8, 2.8, -hs - 0.5, hs + 0.5, DZ + 0.7, DZ + 0.78, M["grate"], bev=0.005, seg=1)
    F.railing("drail", [(-2.75, -hs - 0.45), (2.75, -hs - 0.45)], DZ + 0.78, M, spacing=1.4)
    F.railing("drail2", [(-2.75, hs + 0.45), (2.75, hs + 0.45)], DZ + 0.78, M, spacing=1.4)
    # the heated drum along y on tyre rollers
    zd = DZ + 0.78 + 1.6
    yl = hs - 0.8
    R.cyl("drum", (0.0, -yl, zd), (0.0, yl, zd), 1.25, M["tank"], verts=40, bev=0.02)
    for y in (-yl * 0.55, yl * 0.55):
        R.cyl(f"tyre{y:.1f}", (0.0, y - 0.18, zd), (0.0, y + 0.18, zd), 1.42, M["dark"], verts=40, bev=0.01)
        for x in (-0.95, 0.95):
            R.cyl(f"roll{y:.1f}{x}", (x, y - 0.16, DZ + 1.15), (x, y + 0.16, DZ + 1.15), 0.32, M["machined"], verts=20)
            R.box(f"rollb{y:.1f}{x}", x - 0.3, x + 0.3, y - 0.3, y + 0.3, DZ + 0.78, DZ + 0.95, M["truss"], bev=0.008)
    R.cyl("ring_gear", (0.0, -0.15, zd), (0.0, 0.15, zd), 1.5, M["galv"], verts=48)
    R.box("drive", 1.2, 2.2, -0.5, 0.5, DZ + 0.78, DZ + 1.7, M["dark"], bev=0.02)
    for k in range(6):
        y = -yl + 0.9 + k * (2 * yl - 1.8) / 5
        R.cyl(f"heat{k}", (0.0, y - 0.04, zd), (0.0, y + 0.04, zd), 1.28, M["dark"], verts=40)
    for sy in (-1, 1):
        y = sy * (yl + 0.25)
        R.box(f"hood{sy}", -1.6, 1.6, min(y, y + sy * 1.1), max(y, y + sy * 1.1), DZ + 0.78, zd + 1.6, M["armour"], bev=0.04)
        yf = y + sy * 1.11
        R.box(f"gframe{sy}", -0.75, 0.75, min(yf, yf + sy * 0.05), max(yf, yf + sy * 0.05), zd - 0.6, zd + 0.6, M["dark"], bev=0.01)
        R.box(f"grille{sy}", -0.6, 0.6, min(yf, yf + sy * 0.06), max(yf, yf + sy * 0.06), zd - 0.45, zd + 0.45, M["backlight"], bev=0.0)
        for k in range(5):
            x = -0.48 + 0.24 * k
            R.box(f"gb{sy}{k}", x - 0.035, x + 0.035, min(yf, yf + sy * 0.09), max(yf, yf + sy * 0.09), zd - 0.5, zd + 0.5, M["dark"], bev=0.0)
        R.spot(f"hl{sy}", (0.0, yf + sy * 0.15, zd), (0, sy * 0.6, -0.8), 80, size_deg=120, blend=0.9, radius=0.4, colour=(0.8, 0.92, 1.0))
    # bucket wheel at the front on a boom, and the elevator up to the drum's feed
    wx = 4.9
    R.box("boom", 2.6, wx + 0.3, -0.35, 0.35, 2.6, 3.3, M["pier"], bev=0.02)
    R.cyl("wheel", (wx, -0.55, 2.2), (wx, 0.55, 2.2), 2.0, M["dark"], verts=40, bev=0.02)
    R.cyl("hub", (wx, -0.7, 2.2), (wx, 0.7, 2.2), 0.45, M["truss"], verts=24, bev=0.01)
    for k in range(12):
        a = 2 * math.pi * k / 12
        c = Vector((wx + math.cos(a) * 2.05, 0.0, 2.2 + math.sin(a) * 2.05))
        tang = Vector((-math.sin(a), 0, math.cos(a)))
        out = Vector((math.cos(a), 0, math.sin(a)))
        R.hull(f"bucket{k}", [c + out * o + tang * t + Vector((0, y, 0)) for o in (-0.15, 0.35) for t in (-0.3, 0.3 if o < 0 else 0.05)
                              for y in (-0.6, 0.6)], M["machined"], bev=0.01)
    R.hull("elev", [Vector((x, y, z)) for (x, z) in ((wx - 1.8, 2.8), (wx - 1.2, 2.8), (1.4, zd + 1.2), (0.8, zd + 1.2)) for y in (-0.45, 0.45)],
           M["armour"], bev=0.03)
    R.hull("feed", [Vector((x, y, z)) for (x, z) in ((1.4, zd + 1.2), (0.8, zd + 1.2), (0.6, zd + 0.6), (1.2, zd + 0.6)) for y in (-yl - 0.4, -yl + 0.6)],
           M["dark"], bev=0.02)
    # gas hood, line, tank and compressor
    R.cyl("gtank", (-1.9, hs - 2.6, DZ + 1.6), (-1.9, hs - 0.9, DZ + 1.6), 0.75, M["tank"], verts=28, bev=0.02)
    for y in (hs - 2.6, hs - 0.9):
        R.sphere(f"gte{y:.1f}", 0.75, (-1.9, y, DZ + 1.6), M["tank"], segs=24)
    R.box("comp", -2.5, -1.3, -hs + 0.6, -hs + 2.4, DZ + 0.78, DZ + 2.0, M["dark"], bev=0.03)
    R.tube("gline", [Vector((0.0, yl - 0.3, zd + 1.25)), Vector((0.0, yl - 0.3, zd + 1.9)), Vector((-1.9, yl - 0.3, zd + 1.9)),
                     Vector((-1.9, hs - 1.75, DZ + 2.35))], 0.1, M["blanket"], bend=0.4)
    # radiator wing for the compressor, standing on the deck
    for k in range(10):
        y = -hs + 2.8 + k * 0.32
        R.box(f"rad{k}", -2.7, -1.4, y - 0.015, y + 0.015, DZ + 2.2, DZ + 3.6, M["radiator"], bev=0.002)
    R.cyl("radh", (-2.05, -hs + 2.7, DZ + 3.65), (-2.05, -hs + 6.0, DZ + 3.65), 0.05, M["steel"], verts=10)
    # spoil chute at the back
    R.hull("spoil", [Vector((x, y, z)) for (x, z, w) in ((-1.4, DZ + 0.2, 1.0), (-3.6, 1.2, 2.6)) for y in (-w, w)] +
           [Vector((x, y, z)) for (x, z, w) in ((-0.8, DZ + 0.2, 1.0), (-3.0, 0.9, 2.6)) for y in (-w, w)], M["armour"], bev=0.03)
    R.hull("spoillip", [Vector((x, y, z)) for (x, z) in ((-3.65, 1.25), (-3.0, 0.85), (-3.75, 0.95), (-3.1, 0.6)) for y in (-2.65, 2.65)], M["dark"], bev=0.01)
    R.box("spoilsup", -2.6, -2.2, -0.2, 0.2, DZ - 2.4, DZ, M["truss"], bev=0.01)
    # hose reel on the -y side
    R.cyl("reel", (-1.2, -hs - 0.6, DZ - 1.1), (-1.2, -hs - 1.4, DZ - 1.1), 1.0, M["dark"], verts=32, bev=0.02)
    for y in (-hs - 0.58, -hs - 1.42):
        R.cyl(f"reelf{y:.1f}", (-1.2, y - 0.02, DZ - 1.1), (-1.2, y + 0.02, DZ - 1.1), 1.15, M["truss"], verts=32, bev=0.006)
    R.tube("hose", [Vector((-1.2, -hs - 1.0, DZ - 2.1)), Vector((-1.6, -hs - 1.0, RT + 0.3)), Vector((-4.5, -hs - 1.0, 0.25)), Vector((-12.0, -hs - 1.0, 0.25))],
           0.08, M["rubber"], bend=1.0)
    # lamps
    for (x, y, aim) in ((2.6, -hs + 0.5, (0.7, 0.3, -0.6)), (2.6, hs - 0.5, (0.7, -0.3, -0.6)), (-2.6, 0.0, (-0.7, 0, -0.7))):
        F.floodlamp(f"lamp{x}{y}", (x + (0.25 if x > 0 else -0.25), y, DZ + 0.35), aim, M, energy=1100)
