"""Torus hall (docs/planet/17-buildings-by-component.md, Fusion Reactor).

The low ring building round a fusion machine: a printed annular plinth; the ring itself with a leaning outer wall
and a rounded roof, in seamed panels; sixteen magnet bays marked by D-shaped ribs that wrap over the ring like the
coils inside it, each with a dark coil case and bolt rows; a frosted slot glowing softly between each pair of ribs;
a service hatch on each bay's roof and beacons on every fourth rib. In the middle, the solenoid drum rises above
the ring with a domed top and a bolted crown, tied to the ring by four enclosed bridges. A vestibule on the
south carries a segmented vehicle door with lamps and a lit seal.

Local frame: centred on the origin; rib i stands at angle i * 22.5 degrees; the vestibule faces -y.
"""
import math

from mathutils import Vector

import real as R
import fittings as F

R_IN, R_OUT = 8.0, 16.0
ZB = 0.5            # top of the plinth
H = 6.5             # ring height
RD = 5.0            # solenoid drum radius
ZD = 12.0           # drum eaves
N = 16


def FOOT(**_):
    e = R_OUT + 2.0
    return (-e, e, -e - 1.0, e)


VIEWS = {
    "day": ((40.0, -46.0, 15.0), (0.0, 0.0, 4.0), 26, False),
    "night": ((40.0, -46.0, 15.0), (0.0, 0.0, 4.0), 26, True),
    "door": ((7.0, -27.0, 2.6), (2.5, -16.5, 3.2), 28, False),
    "top": ((16.0, -20.0, 22.0), (0.0, -2.0, 7.0), 28, False),
}


def ring_profile():
    pts = [(R_IN, ZB), (R_OUT, ZB), (R_OUT - 0.5, 4.5)]
    for k in range(1, 9):
        a = math.pi / 2 * k / 8
        pts.append((R_OUT - 0.5 - 2.2 * math.sin(a), 4.5 + 1.8 * (1 - math.cos(a)) * 1.0 + 0.2 * math.sin(a)))
    pts += [(R_IN + 1.6, H), (R_IN + 0.4, H - 0.4), (R_IN, H - 1.2)]
    return pts


def d_profile(grow=0.45):
    """The rib's outline in (r, z): the ring's section grown outward."""
    pts = [(R_IN - grow, ZB), (R_OUT + grow + 0.1, ZB), (R_OUT + grow - 0.45, 4.6)]
    for k in range(1, 9):
        a = math.pi / 2 * k / 8
        pts.append((R_OUT + grow - 0.45 - 2.6 * math.sin(a), 4.6 + (1.9 + grow) * (1 - math.cos(a)) + 0.3 * math.sin(a)))
    pts += [(R_IN + 1.4, H + grow + 0.1), (R_IN + 0.1 - grow * 0.3, H - 0.3), (R_IN - grow, H - 1.2)]
    return pts


def wall_frame(ang, z):
    """A frame on the outer wall at angle `ang` and height z: x along the wall, y up the lean, z outward."""
    n = Vector((math.cos(ang), math.sin(ang), 0))
    t = Vector((-n.y, n.x, 0))
    r = R_OUT - 0.5 * (z - ZB) / (4.5 - ZB)
    up = (Vector((0, 0, 1)) - n * 0.125).normalized()
    out = (n + Vector((0, 0, 0.125))).normalized()
    return R.frame_matrix(n * r + Vector((0, 0, z)), t, up, out)


def build(M, door_bay=12):
    # plinth and courtyard floor
    R.lathe("plinth", [(RD - 0.2, -0.3), (R_OUT + 1.4, -0.3), (R_OUT + 1.4, ZB - 0.08), (R_OUT + 1.3, ZB), (RD - 0.2, ZB)], M["printed"], verts=96,
            closed=True)
    # the ring
    R.lathe("ring", ring_profile(), M["upper"], verts=128, closed=True, sharp=25)
    R.lathe("skirt", [(R_OUT - 0.02, ZB), (R_OUT + 0.12, ZB), (R_OUT + 0.02, 1.7), (R_OUT - 0.16, 1.7)], M["skirt"], verts=128, closed=True)
    R.lathe("innerband", [(R_IN - 0.1, ZB), (R_IN + 0.02, ZB), (R_IN + 0.02, 1.4), (R_IN - 0.1, 1.4)], M["dark"], verts=96, closed=True)
    # magnet ribs
    dp = d_profile()
    for i in range(N):
        a = 2 * math.pi * i / N
        n = Vector((math.cos(a), math.sin(a), 0))
        t = Vector((-n.y, n.x, 0))
        with R.group(f"rib{i}", matrix=R.frame_matrix(Vector((0, 0, 0)), t, n, Vector((0, 0, 1)))):
            R.extrude(f"rb{i}", dp, -0.65, 0.65, M["pier"], bev=0.04)
            case = d_profile(0.62)
            R.extrude(f"rc{i}", case[1:-1], -0.32, 0.32, M["dark"], bev=0.02)
            for k in range(6):
                z = 0.9 + k * 0.62
                for x in (-0.5, 0.5):
                    R.bolt(f"rbb{i}{k}{x}", (x, R_OUT + 0.55 - 0.45 * (z - ZB) / 4.1 + 0.0, z), (0, 1, 0), M, size=0.03)
            if i % 4 == 2:
                top = max(dp, key=lambda p: p[1])
                F.beacon(f"bc{i}", (0.0, top[0], top[1] + 0.02), M, size=1.6)
        # a glowing slot between this rib and the next, and a roof hatch
        if i != door_bay:
            am = a + math.pi / N
            with R.group(f"slot{i}", matrix=wall_frame(am, 2.9)):
                R.box(f"sf{i}", -0.36, 0.36, -1.35, 1.35, -0.05, 0.05, M["dark"], bev=0.01)
                R.box(f"sbl{i}", -0.26, 0.26, -1.25, 1.25, 0.055, 0.065, M["backlight"], bev=0.0)
                R.box(f"sfr{i}", -0.26, 0.26, -1.25, 1.25, 0.07, 0.085, M["frost"], bev=0.0)
                for y in (-0.42, 0.42):
                    R.box(f"smul{i}{y}", -0.26, 0.26, y - 0.025, y + 0.025, 0.05, 0.09, M["dark"], bev=0.0)
        am = a + math.pi / N
        nm = Vector((math.cos(am), math.sin(am), 0))
        tm = Vector((-nm.y, nm.x, 0))
        c = nm * (R_IN + 4.0) + Vector((0, 0, H - 0.05))
        R.hull(f"hatch{i}", [c + tm * s + nm * d + Vector((0, 0, z)) for s in (-0.7, 0.7) for d in (-0.55, 0.55) for z in (0.0, 0.32)], M["dark"],
               bev=0.03)
        R.cyl(f"hv{i}", c + nm * 1.4 + Vector((0, 0, -0.1)), c + nm * 1.4 + Vector((0, 0, 0.55)), 0.14, M["tank"], verts=14, bev=0.01)
    # the solenoid drum, domed, with a bolted crown and stacks
    R.lathe("drum", [(0.0, ZB), (RD, ZB), (RD, ZD)] + [(RD * math.cos(a), ZD + 2.2 * math.sin(a)) for a in [math.pi / 2 * k / 10 for k in range(1, 11)]],
            M["tank"], verts=72, sharp=30)
    for z in (2.0, 5.5, 9.0):
        R.lathe(f"dband{z}", [(RD - 0.02, z), (RD + 0.08, z), (RD + 0.08, z + 0.3), (RD - 0.02, z + 0.3)], M["dark"], verts=72, closed=True)
    R.cyl("crown", (0, 0, ZD + 1.9), (0, 0, ZD + 2.6), 1.6, M["dark"], verts=40, bev=0.02)
    for k in range(16):
        a = 2 * math.pi * k / 16
        R.bolt(f"cbt{k}", (1.35 * math.cos(a), 1.35 * math.sin(a), ZD + 2.6), (0, 0, 1), M, size=0.035)
    F.beacon("dbeacon", (0.0, 0.0, ZD + 2.6), M, size=2.0)
    # bridges from the drum to the ring
    for k in range(4):
        a = math.pi / 2 * k + math.pi / N * 0.5 + math.pi / 4
        n = Vector((math.cos(a), math.sin(a), 0))
        t = Vector((-n.y, n.x, 0))
        p0, p1 = n * (RD - 0.3), n * (R_IN + 0.3)
        R.hull(f"br{k}", [p + t * s + Vector((0, 0, z)) for p in (p0, p1) for s in (-1.1, 1.1) for z in (3.6, 5.6)], M["wall"], bev=0.03)
        R.hull(f"brr{k}", [p + t * s + Vector((0, 0, z)) for p in (p0, p1) for s in (-1.2, 1.2) for z in (5.6, 5.8)], M["dark"], bev=0.01)
        for s in (-1, 1):
            R.hull(f"brw{k}{s}", [p + t * (s * 1.11) + Vector((0, 0, z)) for p in (p0 + n * 0.6, p1 - n * 0.6) for z in (4.2, 4.6)], M["backlight"], bev=0.0)
    # vestibule and vehicle door on the south
    am = 2 * math.pi * door_bay / N + math.pi / N
    nm = Vector((math.cos(am), math.sin(am), 0))
    tm = Vector((-nm.y, nm.x, 0))
    with R.group("vest", matrix=R.frame_matrix(nm * (R_OUT - 0.6), tm, nm, Vector((0, 0, 1)))):
        R.box("vbody", -3.0, 3.0, 0.0, 2.4, ZB, 5.6, M["armour"], bev=0.04)
        R.box("vroof", -3.15, 3.15, -0.1, 2.55, 5.6, 5.8, M["dark"], bev=0.02)
        R.box("vframe", -2.55, 2.55, 2.38, 2.48, ZB, 5.0, M["dark"], bev=0.01)
        for k in range(6):
            z0 = ZB + 0.08 + k * 0.72
            R.box(f"vdoor{k}", -2.3, 2.3, 2.4, 2.52, z0, z0 + 0.68, M["armour"], bev=0.012)
            R.box(f"vdg{k}", -2.3, 2.3, 2.5, 2.53, z0 + 0.68, z0 + 0.72, M["black"], bev=0.0)
        for x in (-2.45, 2.45):
            R.box(f"vrail{x}", x - 0.08, x + 0.08, 2.4, 2.62, ZB, 5.0, M["truss"], bev=0.006)
        R.box("vseal", -2.3, 2.3, 2.5, 2.53, 4.48, 4.52, M["strip"], bev=0.0)
        for x in (-2.6, 2.6):
            F.floodlamp(f"vl{x}", (x, 2.85, 5.35), (0, 0.6, -0.8), M, energy=500)
            R.box(f"vlb{x}", x - 0.05, x + 0.05, 2.45, 2.85, 5.3, 5.4, M["dark"], bev=0.004)
        F.junction_box("vjb", 2.7, 2.95, 1.4, 1.9, 2.4, M, outward=1)
        R.box("vapron", -3.4, 3.4, 2.4, 5.0, ZB - 0.45, ZB - 0.3, M["sinter"], bev=0.02)
