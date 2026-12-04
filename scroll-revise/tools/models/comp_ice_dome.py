"""Ice Miner dome (docs/planet/17-buildings-by-component.md, Ice Miner).

A dome sealed onto an icy crater floor: inside, heaters warm the frozen regolith and the water vapour is drawn
off to cold traps. A printed anchor ring with a bolted clamp band holds the skirt down; the skirt and the dome's
lower courses are rimed with frost from the cold ground; sixteen arch ribs (box sections) spring from shoes on the
ring and meet a crown ring at the top, tied by two hoop girders; the shell between them is an insulated skin in
seamed gores; a cupola on the crown takes the vapour off through two insulated lines that run down the dome on
stand-offs; a vestibule with a door on one side; floodlamps on the ring; a beacon on the cupola.

Local frame: the dome is centred on the origin; the vestibule faces -y; the vapour lines come down on +x.
"""
import math

from mathutils import Vector

import real as R
import fittings as F

RB = 12.0           # base radius (skirt)
ZS = 2.2            # top of the skirt
HD = 7.2            # dome rise above the skirt
NR = 16


def FOOT(**_):
    e = RB + 2.5
    return (-e, e, -e - 2.5, e)


VIEWS = {
    "day": ((26.0, -30.0, 7.0), (0.0, 0.0, 4.0), 26, False),
    "night": ((26.0, -30.0, 7.0), (0.0, 0.0, 4.0), 26, True),
    "skirt": ((6.5, -17.5, 1.6), (2.5, -11.0, 1.6), 28, False),
    "crown": ((8.0, -9.0, 14.5), (0.0, 0.0, 9.4), 28, False),
}


def dome_pt(t, grow=0.0):
    """Point on the dome's profile (r, z) at t = 0 (skirt top) .. 1 (apex)."""
    a = t * math.pi / 2
    r = (RB - 0.6) * math.cos(a) + grow * math.cos(a)
    z = ZS + HD * math.sin(a) + grow * math.sin(a)
    return r, z


def build(M, vestibule=True):
    # anchor ring
    R.lathe("ring", [(RB - 0.6, -0.3), (RB + 1.3, -0.3), (RB + 1.3, 0.75), (RB + 1.1, 0.95), (RB - 0.6, 0.95)], M["frosted_ring"], verts=128, closed=True)
    R.lathe("clamp", [(RB - 0.02, 0.95), (RB + 0.35, 0.95), (RB + 0.35, 1.15), (RB - 0.02, 1.15)], M["dark"], closed=True, verts=128)
    for i in range(64):
        a = 2 * math.pi * (i + 0.5) / 64
        R.bolt(f"cb{i}", (math.cos(a) * (RB + 0.2), math.sin(a) * (RB + 0.2), 1.15), (0, 0, 1), M, size=0.03)
    # skirt and shell
    R.lathe("skirt", [(RB, 1.15), (RB - 0.6, ZS), (0.0, ZS), (0.0, 1.15)], M["frosted"], verts=128, sharp=30)
    prof = [dome_pt(k / 24) for k in range(25)]
    R.lathe("shell", [(r, z) for (r, z) in prof] + [(0.0, ZS)], M["blanket"], verts=128, sharp=20)
    R.lathe("shellfrost", [(r + 0.01, z) for (r, z) in prof[:6]] + [(prof[5][0] - 0.02, prof[5][1])], M["frosted"], verts=128, sharp=20)
    # ribs, hoops and crown
    for i in range(NR):
        a = 2 * math.pi * i / NR
        n = Vector((math.cos(a), math.sin(a), 0))
        t = Vector((-n.y, n.x, 0))
        with R.group(f"rib{i}", matrix=R.frame_matrix(Vector((0, 0, 0)), t, n, Vector((0, 0, 1)))):
            outer = [dome_pt(k / 16, 0.32) for k in range(16)]
            inner = [dome_pt(k / 16, 0.02) for k in range(16)]
            outer = [(RB + 0.05, 1.15)] + outer
            inner = [(RB - 0.35, 1.15)] + inner
            R.extrude(f"rb{i}", outer + inner[::-1], -0.16, 0.16, M["truss"], bev=0.012)
            R.box(f"shoe{i}", -0.4, 0.4, RB - 0.5, RB + 0.5, 0.95, 1.4, M["dark"], bev=0.02)
            for dx in (-0.28, 0.28):
                R.bolt(f"sb{i}{dx}", (dx, RB + 0.3, 1.4), (0, 0, 1), M, size=0.03)
    for (tt, nm) in ((0.34, "hoop1"), (0.68, "hoop2")):
        r, z = dome_pt(tt, 0.34)
        R.lathe(nm, [(r - 0.05, z - 0.14), (r + 0.12, z - 0.14), (r + 0.12, z + 0.14), (r - 0.05, z + 0.14)], M["truss"], closed=True, verts=96)
    rc, zc = dome_pt(0.93, 0.3)
    R.lathe("crown", [(rc + 0.2, zc - 0.25), (rc + 0.2, zc + 0.3), (0.0, zc + 0.3), (0.0, zc - 0.25)], M["truss"], verts=48)
    # cupola
    zc2 = zc + 0.3
    R.cyl("cupola", (0, 0, zc2), (0, 0, zc2 + 1.4), 1.3, M["armour"], verts=40, bev=0.03)
    R.cyl("cupcap", (0, 0, zc2 + 1.4), (0, 0, zc2 + 1.55), 1.45, M["dark"], verts=40, bev=0.02)
    for k in range(10):
        a = 2 * math.pi * k / 10
        R.box(f"cupr{k}", -0.05, 0.05, -0.05, 0.05, 0, 1, M["dark"], bev=0.0).matrix_world = \
            R.frame_matrix(Vector((math.cos(a) * 1.32, math.sin(a) * 1.32, zc2 + 0.2)), Vector((-math.sin(a), math.cos(a), 0)),
                           Vector((math.cos(a), math.sin(a), 0)), Vector((0, 0, 1.2)))
    F.beacon("beacon", (0, 0, zc2 + 1.55), M, size=1.8)
    # vapour lines down the +x side on stand-offs
    for k, dy in enumerate((-0.45, 0.45)):
        pts = [Vector((1.3, dy, zc2 + 0.8)), Vector((1.9, dy, zc2 + 0.8))]
        for j in range(1, 9):
            r, z = dome_pt(0.92 - j * 0.105, 0.95)
            pts.append(Vector((r, dy, z)))
        pts += [Vector((RB + 1.6, dy, 1.6)), Vector((RB + 2.6, dy, 1.6))]
        R.tube(f"vl{k}", pts, 0.16, M["blanket"], bend=1.2)
    for j in range(2, 9, 2):
        r, z = dome_pt(0.92 - j * 0.105, 0.33)
        r2, z2 = dome_pt(0.92 - j * 0.105, 0.95)
        R.box(f"vso{j}", r - 0.06, r2 + 0.06, -0.65, 0.65, z - 0.06, z + 0.06, M["truss"], bev=0.004)
    # vestibule on -y
    if vestibule:
        with R.group("vest", matrix=R.frame_matrix(Vector((0, -(RB - 1.2), 0)), Vector((1, 0, 0)), Vector((0, -1, 0)), Vector((0, 0, 1)))):
            R.box("vb", -2.2, 2.2, 0.0, 3.6, 0.95, 4.4, M["armour"], bev=0.04)
            R.box("vr", -2.35, 2.35, -0.1, 3.75, 4.4, 4.58, M["dark"], bev=0.02)
            R.box("vdf", -1.25, 1.25, 3.58, 3.66, 0.95, 3.6, M["dark"], bev=0.01)
            R.box("vd", -1.05, 1.05, 3.62, 3.7, 1.0, 3.45, M["armour"], bev=0.01)
            R.box("vds", -0.005, 0.005, 3.69, 3.71, 1.0, 3.45, M["black"], bev=0.0)
            R.box("vstrip", -1.05, 1.05, 3.68, 3.71, 3.5, 3.54, M["strip"], bev=0.0)
            F.floodlamp("vlamp", (0.0, 3.95, 4.2), (0, 0.6, -0.8), M, energy=450)
            R.box("vapron", -2.6, 2.6, 3.6, 6.0, -0.2, 0.95, M["printed"], bev=0.02)
            F.junction_box("vjb", 1.4, 1.8, 1.8, 2.4, 3.6, M, outward=1)
    # floodlamps on the ring
    for k in range(4):
        a = math.pi / 4 + k * math.pi / 2
        p = Vector((math.cos(a) * (RB + 1.0), math.sin(a) * (RB + 1.0), 0.95))
        R.cyl(f"lp{k}", p, p + Vector((0, 0, 2.8)), 0.06, M["truss"], verts=10)
        out = Vector((math.cos(a), math.sin(a), 0))
        F.floodlamp(f"fl{k}", p + Vector((0, 0, 2.9)) + out * 0.15, out * 0.7 + Vector((0, 0, -0.7)), M, energy=900)
