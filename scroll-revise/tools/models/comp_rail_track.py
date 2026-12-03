"""L19, rail track (docs/planet/17-buildings-by-component.md).

The runway a gantry travels on: a steel box girder on printed pedestals every few metres, with a crane rail held
down by clips along its top, a conductor rail on insulator brackets down one side (the gantry's power), bolted
sole plates on each pedestal, and at both ends a stop with a dark buffer.

Local frame: the track runs along x from 0 to `length` at y = 0; the rail head's top is at z = TOP.
"""
from mathutils import Vector

import real as R

TOP = 1.25
GW, GH = 0.5, 0.55       # girder width and depth


def FOOT(length=30.0, **_):
    return (-1.0, length + 1.0, -1.0, 1.0)


def VIEWS(length=30.0, **_):
    return {"day": ((length * 0.25, -5.0, 1.8), (length * 0.45, 0.0, 0.9), 28, False),
            "close": ((1.8, -2.0, 1.7), (-0.2, 0.0, 1.0), 30, False)}


def build(M, length=30.0, spacing=3.0, conductor=-1):
    zg1 = TOP - 0.16          # girder top
    zg0 = zg1 - GH
    n = max(1, round(length / spacing))
    xs = [length * i / n for i in range(n + 1)]
    for i, x in enumerate(xs):
        R.box(f"ped{i}", x - 0.45, x + 0.45, -0.55, 0.55, -0.35, zg0 - 0.04, M["printed"], bev=0.02)
        R.box(f"sole{i}", x - 0.35, x + 0.35, -0.4, 0.4, zg0 - 0.04, zg0, M["truss"], bev=0.004)
        for dx in (-0.27, 0.27):
            for dy in (-0.32, 0.32):
                R.bolt(f"sb{i}{dx}{dy}", (x + dx, dy, zg0), (0, 0, 1), M, size=0.022)
    R.box("girder", -0.3, length + 0.3, -GW / 2, GW / 2, zg0, zg1, M["truss"], bev=0.01)
    for i in range(int(length / 1.5) + 1):
        x = i * 1.5
        for sg in (-1, 1):
            R.box(f"stf{i}{sg}", x - 0.01, x + 0.01, sg * GW / 2 - 0.004 * sg, sg * (GW / 2 + 0.012), zg0 + 0.03, zg1 - 0.03, M["truss"], bev=0.0)
    # the rail: base, web and head, held by clips
    R.box("rbase", -0.3, length + 0.3, -0.09, 0.09, zg1, zg1 + 0.025, M["steel"], bev=0.004)
    R.box("rweb", -0.3, length + 0.3, -0.025, 0.025, zg1 + 0.025, TOP - 0.045, M["steel"], bev=0.004)
    R.box("rhead", -0.3, length + 0.3, -0.05, 0.05, TOP - 0.045, TOP, M["galv"], bev=0.012)
    for i in range(int(length / 0.75) + 1):
        x = i * 0.75
        for sg in (-1, 1):
            R.box(f"clip{i}{sg}", x - 0.05, x + 0.05, sg * 0.08 - 0.03, sg * 0.08 + 0.03, zg1, zg1 + 0.045, M["dark"], bev=0.004)
    # conductor rail on insulators down one side
    yc = conductor * (GW / 2 + 0.22)
    zc = zg0 + 0.2
    R.box("cond", -0.2, length + 0.2, yc - 0.03, yc + 0.03, zc - 0.05, zc + 0.05, M["galv"], bev=0.006)
    for i in range(int(length / 2.0) + 1):
        x = i * 2.0
        R.box(f"cbr{i}", x - 0.03, x + 0.03, min(yc, conductor * GW / 2), max(yc, conductor * GW / 2), zc - 0.12, zc - 0.08, M["truss"], bev=0.003)
        R.cyl(f"ins{i}", (x, yc, zc - 0.12), (x, yc, zc - 0.05), 0.035, M["black"], verts=10)
    # end stops with buffers
    for (x, sg) in ((-0.3, -1), (length + 0.3, 1)):
        R.box(f"stop{x:.0f}", min(x, x + sg * 0.35), max(x, x + sg * 0.35), -0.32, 0.32, zg0, TOP + 0.45, M["truss"], bev=0.01)
        R.cyl(f"buf{x:.0f}", (x - sg * 0.0, 0, TOP + 0.18), (x - sg * 0.3, 0, TOP + 0.18), 0.14, M["rubber"], verts=16, bev=0.02)
        R.box(f"stopb{x:.0f}", min(x, x + sg * 0.6), max(x, x + sg * 0.6), -0.5, 0.5, -0.35, zg0, M["printed"], bev=0.02)
