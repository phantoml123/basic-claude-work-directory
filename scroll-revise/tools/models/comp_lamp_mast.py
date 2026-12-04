"""L7, lamp mast (docs/planet/17-buildings-by-component.md).

A tapered four-legged lattice mast of round tubes in bolted sections, on a steel base plate over a printed
footing. Warren bracing on each face, plan bracing every few panels. A caged ladder on the -y face on stand-offs
that lengthen as the mast narrows, through a notch in the top platform. The platform has a grating deck, a
railing and four corner posts carrying a ring of box beams; floodlamp pairs hang off the ring on yoke arms,
aimed out and down. A red beacon and a whip antenna on the posts, a conduit up one leg in clamps, and a control
cabinet under a sunshade at the foot.

Local frame: the mast stands on the origin; side 0 faces -y, 1 faces +x, 2 faces +y, 3 faces -x.
"""
import math

from mathutils import Vector

import real as R
import fittings as F

B0, B1 = 0.5, 0.25      # half-width of the lattice at the foot and the top
ZP = 0.39               # top of the base plate
PH = 1.2                # bracing panel height
DECK = 0.85             # half-width of the top platform
NOTCH = 0.32            # half-width of the ladder notch in the platform


def FOOT(**_):
    return (-1.3, 1.9, -1.3, 1.3)


EXTENT = 36.0


def VIEWS(height=14.0, **_):
    H = height
    return {"day": ((10.0, -14.0, 2.0), (0.0, 0.0, H * 0.58), 24, False),
            "night": ((10.0, -14.0, 2.0), (0.0, 0.0, H * 0.58), 24, True),
            "top": ((3.1, -3.9, H + 2.6), (0.0, 0.0, H + 1.2), 28, False),
            "base": ((2.7, -3.5, 1.5), (0.5, -0.1, 0.75), 28, False)}


SIDES = {0: Vector((0, -1, 0)), 1: Vector((1, 0, 0)), 2: Vector((0, 1, 0)), 3: Vector((-1, 0, 0))}


def build(M, height=14.0, sides=(0, 1, 3), tilt=40.0, energy=3000.0):
    H = height

    def w(z):
        return B0 + (B1 - B0) * (z - ZP) / (H - ZP)

    def corner(i, z):
        sx, sy = ((1, -1), (1, 1), (-1, 1), (-1, -1))[i]
        return Vector((sx * w(z), sy * w(z), z))

    # footing, base plate, leg shoes and anchor bolts
    R.cyl("footing", (0, 0, -0.3), (0, 0, 0.32), 1.0, M["printed"], verts=8, bev=0.03)
    R.box("plate", -0.72, 0.72, -0.72, 0.72, 0.32, ZP, M["truss"], bev=0.01)
    for i in range(4):
        c = corner(i, ZP)
        R.box(f"shoe{i}", c.x - 0.12, c.x + 0.12, c.y - 0.12, c.y + 0.12, ZP, ZP + 0.03, M["truss"], bev=0.006)
        for (ux, uy) in ((1, 0), (0, 1)):
            u = Vector((ux, uy, 0))
            sd = Vector((-uy, ux, 0)) * 0.006
            R.hull(f"gus{i}{ux}", [c + u * a + Vector((0, 0, z)) + sd * sg for (a, z) in ((-0.11, 0.03), (0.11, 0.03), (0.0, 0.32))
                                    for sg in (-1, 1)], M["truss"], bev=0.002)
        for dx in (-0.17, 0.17):
            for dy in (-0.17, 0.17):
                R.bolt(f"anc{i}{dx}{dy}", (c.x + dx, c.y + dy, ZP), (0, 0, 1), M, size=0.026)
    # legs in bolted sections
    z_joints = [ZP + k * 4.8 for k in range(1, 4) if ZP + k * 4.8 < H - 1.0]
    for i in range(4):
        R.cyl(f"leg{i}", corner(i, ZP), corner(i, H - 0.05), 0.05, M["galv"], verts=12)
        for zj in z_joints:
            c = corner(i, zj)
            R.cyl(f"fl{i}{zj:.1f}a", c - Vector((0, 0, 0.03)), c, 0.085, M["truss"], verts=16, bev=0.004)
            R.cyl(f"fl{i}{zj:.1f}b", c, c + Vector((0, 0, 0.03)), 0.085, M["truss"], verts=16, bev=0.004)
    # bracing: horizontals, warren diagonals on each face, plan bracing every third panel
    n = max(4, round((H - ZP) / PH))
    zs = [ZP + (H - 0.1 - ZP) * k / n for k in range(n + 1)]
    for k, z in enumerate(zs):
        for i in range(4):
            a, b = corner(i, z), corner((i + 1) % 4, z)
            if k > 0:
                R.cyl(f"h{k}{i}", a, b, 0.026, M["galv"], verts=8)
        if k % 3 == 0 and 0 < k < n:
            R.cyl(f"pb{k}", corner(0, z), corner(2, z), 0.022, M["galv"], verts=8)
        if k < n:
            z1 = zs[k + 1]
            for i in range(4):
                if k % 2 == 0:
                    a, b = corner(i, z), corner((i + 1) % 4, z1)
                else:
                    a, b = corner((i + 1) % 4, z), corner(i, z1)
                R.cyl(f"d{k}{i}", a, b, 0.021, M["galv"], verts=8)
    # gusset plates where the diagonals meet the legs (small, flat, on every second level)
    for k, z in enumerate(zs[1:-1], 1):
        if k % 2:
            continue
        for i in range(4):
            c = corner(i, z)
            out = Vector((c.x, c.y, 0)).normalized()
            R.box(f"gp{k}{i}", -0.07, 0.07, -0.07, 0.07, -0.006, 0.006, M["truss"], bev=0.002).matrix_world = \
                R.frame_matrix(c - out * 0.035, Vector((-out.y, out.x, 0)), Vector((0, 0, 1)), out)
    # ladder on the -y face, on stand-offs
    yl = -(B0 + 0.1)
    F.ladder("ladder", (0.0, yl, ZP), H, (0, -1), M, cage=True)
    z = 1.6
    while z < H - 0.6:
        for sx in (-0.22, 0.22):
            R.cyl(f"so{z:.1f}{sx}", (sx, yl, z), (sx, -w(z) + 0.02, z), 0.016, M["truss"], verts=8)
        z += 2.4
    # top platform with a notch for the ladder
    zd = H
    for (x0, x1, y0, y1) in ((-DECK, DECK, -0.5, DECK), (-DECK, -NOTCH, -DECK, -0.5), (NOTCH, DECK, -DECK, -0.5)):
        R.box(f"deck{x0}{y0}", x0, x1, y0, y1, zd - 0.04, zd, M["grate"], bev=0.003, seg=1)
    t = 0.07
    for (x0, x1, y0, y1) in ((-DECK, DECK, DECK - t, DECK), (-DECK, -DECK + t, -DECK, DECK), (DECK - t, DECK, -DECK, DECK),
                             (-DECK, -NOTCH, -DECK, -DECK + t), (NOTCH, DECK, -DECK, -DECK + t),
                             (-NOTCH - t, -NOTCH, -DECK, -0.5), (NOTCH, NOTCH + t, -DECK, -0.5), (-NOTCH, NOTCH, -0.5 - t, -0.5)):
        R.box(f"df{x0:.2f}{y0:.2f}", x0, x1, y0, y1, zd - 0.16, zd, M["truss"], bev=0.005, seg=1)
    for i in range(4):
        c = corner(i, H - 0.1)
        R.cyl(f"dk{i}", c, Vector((math.copysign(DECK - 0.1, c.x), math.copysign(DECK - 0.1, c.y), zd - 0.16)), 0.03, M["truss"], verts=8)
    e = DECK - 0.03
    F.railing("rail", [(-NOTCH, -e), (-e, -e), (-e, e), (e, e), (e, -e), (NOTCH, -e)], zd, M, spacing=0.85)
    # corner posts carrying the lamp ring
    zr = H + 1.9
    for (sx, sy) in ((1, -1), (1, 1), (-1, 1), (-1, -1)):
        x, y = sx * (DECK - 0.06), sy * (DECK - 0.06)
        R.box(f"post{sx}{sy}", x - 0.05, x + 0.05, y - 0.05, y + 0.05, zd, zr + 0.12, M["truss"], bev=0.008)
    for s, nrm in SIDES.items():
        tng = Vector((-nrm.y, nrm.x, 0))
        mid = nrm * (DECK - 0.06) + Vector((0, 0, zr))
        a, b = mid - tng * DECK, mid + tng * DECK
        R.hull(f"ring{s}", [p + nrm * dn + Vector((0, 0, dz)) for p in (a, b) for dn in (-0.05, 0.05) for dz in (-0.06, 0.06)],
               M["truss"], bev=0.008)
    # floodlamp pairs on yokes
    tl = math.radians(tilt)
    for s in sides:
        nrm = SIDES[s]
        tng = Vector((-nrm.y, nrm.x, 0))
        mid = nrm * (DECK - 0.06 + 0.05) + Vector((0, 0, zr))
        R.hull(f"ybar{s}", [mid + tng * dt + nrm * dn + Vector((0, 0, dz)) for dt in (-0.5, 0.5) for dn in (0.0, 0.07)
                            for dz in (-0.17, -0.11)], M["dark"], bev=0.004)
        aim = nrm * math.cos(tl) - Vector((0, 0, math.sin(tl)))
        for j, dt in enumerate((-0.27, 0.27)):
            lc = mid + tng * dt + nrm * 0.32 - Vector((0, 0, 0.3))
            arm0 = mid + tng * dt + nrm * 0.07 - Vector((0, 0, 0.14))
            R.cyl(f"yarm{s}{j}", arm0, lc - aim * 0.12, 0.022, M["dark"], verts=10)
            F.floodlamp(f"fl{s}{j}", lc, aim, M, energy=energy, size_deg=70)
            R.tube(f"lc{s}{j}", [mid + tng * dt * 0.5 + Vector((0, 0, -0.14)), lc - aim * 0.2 + Vector((0, 0, 0.12))], 0.01, M["rubber"])
    # beacon and whip antenna
    F.beacon("beacon", (DECK - 0.06, DECK - 0.06, zr + 0.12), M, size=1.6)
    x, y = -(DECK - 0.06), DECK - 0.06
    R.cyl("whipb", (x, y, zr + 0.12), (x, y, zr + 0.3), 0.03, M["dark"], verts=10)
    R.cyl("whip", (x, y, zr + 0.3), (x, y, zr + 1.9), 0.008, M["steel"], verts=6, r1=0.004)
    # junction box on the deck for the lamp feeds
    R.rbox("jb", -0.3, 0.3, 0.45, 0.62, zd, zd + 0.5, M["dark"], radius=0.02, seg=3)
    R.cyl("jbst", (0.2, 0.448, zd + 0.42), (0.2, 0.444, zd + 0.42), 0.008, M["status"], verts=10)
    R.tube("jbup", [(0.0, 0.54, zd + 0.5), (0.0, 0.54, zr - 0.2), (0.0, DECK - 0.06, zr - 0.2)], 0.02, M["dark"], bend=0.1)
    # conduit up the +x/-y leg in clamps, from the cabinet
    out = Vector((1, -1, 0)).normalized()
    pts = [corner(0, z) + out * 0.085 for z in (ZP + 0.35, H - 0.3)]
    cab = Vector((1.35, -0.4, 0.0))
    R.tube("cond", [cab + Vector((0, 0, 0.5)), cab + Vector((0, 0, 0.12)), Vector((0.62, -0.62, 0.12 + ZP)),
                    pts[0], pts[1], Vector((0.2, 0.3, zd + 0.06)), Vector((0.0, 0.5, zd + 0.06))], 0.028, M["dark"], bend=0.25)
    z = ZP + 1.0
    while z < H - 0.6:
        p = corner(0, z) + out * 0.04
        R.box(f"cc{z:.1f}", p.x - 0.05, p.x + 0.05, p.y - 0.05, p.y + 0.05, z - 0.025, z + 0.025, M["truss"], bev=0.004)
        z += 1.2
    # control cabinet under a sunshade
    for dx in (-0.22, 0.22):
        R.box(f"cpost{dx}", cab.x + dx - 0.035, cab.x + dx + 0.035, cab.y + 0.12, cab.y + 0.19, 0.0, 1.45, M["truss"], bev=0.005)
    R.box("cbase", cab.x - 0.5, cab.x + 0.5, cab.y - 0.25, cab.y + 0.35, -0.1, 0.06, M["printed"], bev=0.01)
    R.rbox("cab", cab.x - 0.32, cab.x + 0.32, cab.y - 0.16, cab.y + 0.12, 0.5, 1.28, M["dark"], radius=0.02, seg=3)
    R.rbox("cdoor", cab.x - 0.29, cab.x + 0.29, cab.y - 0.172, cab.y - 0.16, 0.53, 1.25, M["dark"], radius=0.006, seg=2)
    R.box("chandle", cab.x + 0.2, cab.x + 0.225, cab.y - 0.2, cab.y - 0.172, 0.82, 0.96, M["steel"], bev=0.004)
    R.cyl("cst", (cab.x - 0.2, cab.y - 0.172, 1.16), (cab.x - 0.2, cab.y - 0.178, 1.16), 0.01, M["status"], verts=10)
    for k in range(5):
        z = 0.62 + k * 0.035
        R.box(f"cvent{k}", cab.x - 0.18, cab.x + 0.05, cab.y - 0.176, cab.y - 0.172, z, z + 0.012, M["black"], bev=0.0)
    R.box("shade", cab.x - 0.45, cab.x + 0.45, cab.y - 0.32, cab.y + 0.25, 1.45, 1.49, M["truss"], bev=0.006)
    for dx in (-0.22, 0.22):
        R.box(f"sbr{dx}", cab.x + dx - 0.02, cab.x + dx + 0.02, cab.y - 0.3, cab.y + 0.19, 1.41, 1.45, M["truss"], bev=0.004)
