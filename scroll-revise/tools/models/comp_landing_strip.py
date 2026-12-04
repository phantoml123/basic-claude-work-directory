"""The Outpost Hub's landing strip (docs/planet/17-buildings-by-component.md).

A rectangle of sintered slabs, ground flat and laid with sealed expansion joints, standing a hand's width proud of
the regolith. Exhaust has scorched the middle in rays and swept it clean of dust. Flush markings: corner brackets
round the touchdown square and a line inside each long edge. Inset edge lights all round. A covered cable trench
runs from the rocket's umbilical box to a service point at the apron's edge, behind two bollards. On the hub's
side a blast wall (L16) with its ends turned in, and behind it two lamp masts (L7) aiming over the wall. The LT-4
(L20) stands on the touchdown point.

Local frame: the touchdown point is the origin; the hub is toward +y.
"""
import math

from mathutils import Vector

import real as R
import comp_blast_wall as BW
import comp_lamp_mast as LM
import comp_rocket as RK

SLAB = 6.0
JOINT = 0.05
TOP = 0.14          # the apron's top above the ground
WALL_GAP = 3.0      # from the apron's +y edge to the blast wall's face
MAST_BACK = 7.5     # from the apron's +y edge to the lamp masts


def size(nx=6, ny=4):
    return nx * SLAB, ny * SLAB


def FOOT(nx=6, ny=4, **_):
    L, W = size(nx, ny)
    return (-L / 2 - 1.5, L / 2 + 1.5, -W / 2 - 1.5, W / 2 + MAST_BACK + 1.5)


EXTENT = 70.0


def VIEWS(nx=6, ny=4, **_):
    L, W = size(nx, ny)
    return {"day": ((L * 0.95, -W * 1.25, 10.0), (0.0, 2.0, 3.5), 26, False),
            "night": ((L * 0.95, -W * 1.25, 10.0), (0.0, 2.0, 3.5), 26, True),
            "close": ((9.5, -9.2, 1.5), (4.6, -3.2, 0.9), 26, False),
            "wall": ((-15.0, -5.0, 1.8), (-9.0, W / 2 + 3.0, 3.6), 24, False)}


def build(M, nx=6, ny=4, rocket=True, wall=True, masts=True):
    L, W = size(nx, ny)
    x0, y0 = -L / 2, -W / 2
    # slabs and their sealed joints
    for i in range(nx):
        for j in range(ny):
            a, b = x0 + i * SLAB, y0 + j * SLAB
            R.box(f"slab{i}{j}", a + JOINT / 2, a + SLAB - JOINT / 2, b + JOINT / 2, b + SLAB - JOINT / 2, -0.3, TOP, M["apron"], bev=0.03)
    for i in range(1, nx):
        x = x0 + i * SLAB
        R.box(f"jx{i}", x - JOINT / 2 - 0.005, x + JOINT / 2 + 0.005, y0, -y0, TOP - 0.035, TOP - 0.02, M["rubber"], bev=0.0)
    for j in range(1, ny):
        y = y0 + j * SLAB
        R.box(f"jy{j}", x0, -x0, y - JOINT / 2 - 0.005, y + JOINT / 2 + 0.005, TOP - 0.035, TOP - 0.02, M["rubber"], bev=0.0)
    # flush markings
    zm0, zm1 = TOP - 0.002, TOP + 0.003
    mk = M["apron_mark"]
    s, arm, wd = 7.5, 3.0, 0.32
    for sx in (-1, 1):
        for sy in (-1, 1):
            cx, cy = sx * s, sy * s
            cx0 = cx + sx * wd / 2
            R.box(f"mka{sx}{sy}", min(cx0, cx - sx * arm), max(cx0, cx - sx * arm), cy - wd / 2, cy + wd / 2, zm0, zm1, mk, bev=0.0)
            cy1 = cy - sy * wd / 2
            R.box(f"mkb{sx}{sy}", cx - wd / 2, cx + wd / 2, min(cy1, cy - sy * arm), max(cy1, cy - sy * arm), zm0, zm1, mk, bev=0.0)
    for sy in (-1, 1):
        y = sy * (W / 2 - 0.9)
        R.box(f"mkl{sy}", x0 + 0.9, -x0 - 0.9, y - 0.1, y + 0.1, zm0, zm1, mk, bev=0.0)
    for sx in (-1, 1):
        x = sx * (L / 2 - 0.9)
        R.box(f"mke{sx}", x - 0.1, x + 0.1, y0 + 0.9, -y0 - 0.9, zm0, zm1, mk, bev=0.0)
    # inset edge lights every 3 m
    pts = []
    for k in range(int(L / 3) + 1):
        pts += [(x0 + k * 3.0, y0 + 0.35), (x0 + k * 3.0, -y0 - 0.35)]
    for k in range(1, int(W / 3)):
        pts += [(x0 + 0.35, y0 + k * 3.0), (-x0 - 0.35, y0 + k * 3.0)]
    for n, (x, y) in enumerate(pts):
        x = max(x0 + 0.35, min(-x0 - 0.35, x))
        R.cyl(f"elr{n}", (x, y, TOP - 0.01), (x, y, TOP + 0.012), 0.13, M["steel"], verts=20, bev=0.004)
        R.cyl(f"ell{n}", (x, y, TOP + 0.012), (x, y, TOP + 0.03), 0.075, M["edge"], verts=20, r1=0.06)
        for q in range(3):
            a = q * 2 * math.pi / 3 + 0.4
            R.cyl(f"els{n}{q}", (x + math.cos(a) * 0.105, y + math.sin(a) * 0.105, TOP + 0.012),
                  (x + math.cos(a) * 0.105, y + math.sin(a) * 0.105, TOP + 0.018), 0.012, M["dark"], verts=6)
    # the rocket, its umbilical box on the apron, and a covered trench to a service point at the +x edge
    if rocket:
        with R.group("rocket", loc=(0.0, 0.0, TOP)):
            RK.build(M)
    a = RK.HATCH + 1.3
    g = Vector((4.2 * math.cos(a), 4.2 * math.sin(a), 0.0))
    xs, xe = g.x + 0.45, -x0 - 1.6
    n = max(1, round((xe - xs) / 1.5))
    for k in range(n):
        u0 = xs + (xe - xs) * k / n + 0.012
        u1 = xs + (xe - xs) * (k + 1) / n - 0.012
        R.box(f"tc{k}", u0, u1, g.y - 0.35, g.y + 0.35, TOP - 0.004, TOP + 0.01, M["truss"], bev=0.004, seg=1)
        for dy in (-0.22, 0.22):
            R.cyl(f"tch{k}{dy}", ((u0 + u1) / 2, g.y + dy, TOP + 0.009), ((u0 + u1) / 2, g.y + dy, TOP + 0.0115), 0.03, M["black"], verts=12)
    R.box("tframe0", xs - 0.04, xe + 0.04, g.y - 0.41, g.y - 0.35, TOP - 0.006, TOP + 0.006, M["steel"], bev=0.002, seg=1)
    R.box("tframe1", xs - 0.04, xe + 0.04, g.y + 0.35, g.y + 0.41, TOP - 0.006, TOP + 0.006, M["steel"], bev=0.002, seg=1)
    sp = Vector((xe + 0.6, g.y, TOP))
    R.rbox("svc", sp.x - 0.4, sp.x + 0.4, sp.y - 0.45, sp.y + 0.45, sp.z, sp.z + 1.05, M["dark"], radius=0.03, seg=3)
    R.rbox("svcd", sp.x - 0.412, sp.x - 0.4, sp.y - 0.4, sp.y + 0.4, sp.z + 0.06, sp.z + 0.98, M["dark"], radius=0.006, seg=2)
    R.box("svch", sp.x - 0.44, sp.x - 0.412, sp.y + 0.28, sp.y + 0.31, sp.z + 0.45, sp.z + 0.62, M["steel"], bev=0.004)
    R.cyl("svcs", (sp.x - 0.412, sp.y - 0.3, sp.z + 0.88), (sp.x - 0.418, sp.y - 0.3, sp.z + 0.88), 0.012, M["status"], verts=10)
    R.box("svcl", sp.x - 0.46, sp.x + 0.46, sp.y - 0.5, sp.y + 0.5, sp.z + 1.05, sp.z + 1.09, M["truss"], bev=0.006)
    for dy in (-0.75, 0.75):
        R.cyl(f"bol{dy}", (sp.x - 0.9, sp.y + dy, TOP), (sp.x - 0.9, sp.y + dy, TOP + 0.95), 0.1, M["dark"], verts=16, bev=0.01)
        R.cyl(f"bolb{dy}", (sp.x - 0.9, sp.y + dy, TOP + 0.75), (sp.x - 0.9, sp.y + dy, TOP + 0.82), 0.103, M["marking"], verts=16)
    # the blast wall on the hub side, and the lamp masts behind it
    if wall:
        units = int(L / BW.U) + 2
        with R.group("blast_wall", loc=(0.0, -y0 + WALL_GAP, 0.0)):
            BW.build(M, units=units)
    if masts:
        for sx in (-1, 1):
            with R.group(f"mast{sx}", loc=(sx * (L / 2 - 5.0), -y0 + MAST_BACK, 0.0), rot=sx * -12.0):
                LM.build(M, height=15.0, sides=(0,), tilt=34.0, energy=5000.0)


def backdrop(M):
    pass
