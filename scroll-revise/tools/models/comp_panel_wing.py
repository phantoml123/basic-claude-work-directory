"""Panel wing (docs/planet/17-buildings-by-component.md, Solar Array).

Tall vertical solar panels on a horizontal torque tube, the way polar arrays stand to catch a Sun that never rises
far: framed modules (cells under glass) in a grid either side of a central gap, on vertical rails clamped to the
tube; behind, a king-post truss at every other rail keeps the rails straight; dark backsheets with a junction box
on each module; the tube in flanged sections with a tilt drive at the hub; cables along the tube; red lights on
the wing tips.

Local frame: the tube runs along x through (0, 0, z); the panels face -y. The central gap (|x| < GAP) is where
the mast's head holds the tube.
"""
from mathutils import Vector

import real as R
import fittings as F

TUBE_R = 0.2
GAP = 1.0           # half-width of the central gap
MW, MH = 2.0, 1.0   # module width and height
Y_RAIL = -(TUBE_R + 0.14)


def FOOT(**_):
    return (-2.0, 2.0, -2.0, 2.0)


def VIEWS(z=0.0, span=8.0, up=6.0, **_):
    return {"day": ((16.0, -26.0, z + 2.0), (0.0, 0.0, z), 26, False),
            "night": ((16.0, -26.0, z + 2.0), (0.0, 0.0, z), 26, True),
            "back": ((14.0, 13.0, z - 2.0), (3.0, 0.0, z), 26, False),
            "close": ((3.6, -4.2, z + 1.4), (1.6, -0.3, z + 0.6), 28, False)}


def build(M, z=0.0, span=8.0, up=6.0, down=6.0):
    cols = int(round(span / MW))
    rows = [(-down + r * MH) for r in range(int(round((up + down) / MH)) + 1)]
    L = GAP + cols * MW + 0.15
    o = Vector((0.0, 0.0, z))
    # the torque tube in flanged sections, with end caps
    R.cyl("tube", o + Vector((-L, 0, 0)), o + Vector((L, 0, 0)), TUBE_R, M["truss"], verts=28)
    for x in (-GAP - 4.0, GAP + 4.0):
        for dx in (-0.025, 0.025):
            R.cyl(f"tfl{x}{dx}", o + Vector((x + dx - 0.02, 0, 0)), o + Vector((x + dx + 0.02, 0, 0)), TUBE_R + 0.09, M["dark"], verts=28,
                  bev=0.004)
    for s in (-1, 1):
        R.cyl(f"tcap{s}", o + Vector((s * L, 0, 0)), o + Vector((s * (L + 0.04), 0, 0)), TUBE_R + 0.03, M["dark"], verts=28, bev=0.006)
    # tilt drive at the hub
    R.cyl("tdrum", o + Vector((-0.34, 0, 0)), o + Vector((0.34, 0, 0)), 0.58, M["tank"], verts=40, bev=0.02)
    for dx in (-0.36, 0.36):
        R.cyl(f"tdr{dx}", o + Vector((dx - 0.03, 0, 0)), o + Vector((dx + 0.03, 0, 0)), 0.5, M["dark"], verts=40, bev=0.006)
    R.rbox("tgear", -0.22, 0.22, 0.25, 0.62, -0.95, -0.35, M["dark"], radius=0.03, seg=3).location = o
    R.cyl("tmotor", o + Vector((0.0, 0.43, -0.95)), o + Vector((0.0, 0.43, -1.5)), 0.15, M["dark"], verts=24, bev=0.01)
    for k in range(6):
        zz = z - 1.0 - k * 0.08
        R.cyl(f"tmf{k}", Vector((0.0, 0.43, zz)), Vector((0.0, 0.43, zz - 0.02)), 0.175, M["fins_hs"], verts=24)
    R.cyl("tmst", o + Vector((0.12, 0.25, -0.6)), o + Vector((0.12, 0.24, -0.6)), 0.014, M["status"], verts=10)
    for s in (-1, 1):
        xs = [s * (GAP + k * MW) for k in range(cols + 1)]
        x_in, x_out = xs[0], xs[-1]
        lo, hi = sorted((x_in, x_out))
        # rails, clamped to the tube
        for k, x in enumerate(xs):
            R.box(f"rail{s}{k}", x - 0.04, x + 0.04, Y_RAIL - 0.005, -TUBE_R + 0.02, z - down, z + up, M["galv"], bev=0.006)
            R.box(f"clamp{s}{k}", x - 0.06, x + 0.06, -TUBE_R - 0.03, TUBE_R + 0.05, z - TUBE_R - 0.05, z + TUBE_R + 0.05, M["truss"], bev=0.01)
            for zz in (z - TUBE_R - 0.03, z + TUBE_R + 0.03):
                R.cyl(f"cbolt{s}{k}{zz:.2f}", Vector((x, TUBE_R + 0.05, zz)), Vector((x, TUBE_R + 0.08, zz)), 0.022, M["steel"], verts=6)
        # king-post trusses behind every other rail
        for k in range(0, cols + 1, 2):
            x = xs[k]
            R.box(f"kp{s}{k}", x - 0.045, x + 0.045, TUBE_R - 0.02, 1.35, z - 0.06, z + 0.06, M["galv"], bev=0.006)
            for zz in (z + up - 0.25, z - down + 0.25):
                R.cyl(f"kt{s}{k}{zz:.1f}", Vector((x, 1.32, z)), Vector((x, Y_RAIL + 0.15, zz)), 0.024, M["galv"], verts=8)
            if k + 2 <= cols:
                R.cyl(f"kh{s}{k}", Vector((x, 1.3, z)), Vector((xs[k + 2], 1.3, z)), 0.03, M["galv"], verts=8)
        # modules: cells under glass on a backsheet, each with a junction box
        for c in range(cols):
            a, b = sorted((xs[c], xs[c + 1]))
            for r in range(len(rows) - 1):
                z0, z1 = z + rows[r], z + rows[r + 1]
                R.box(f"pv{s}{c}{r}", a + 0.012, b - 0.012, Y_RAIL - 0.041, Y_RAIL - 0.035, z0 + 0.012, z1 - 0.012, M["pv_cells"], bev=0.0)
                R.box(f"bs{s}{c}{r}", a + 0.012, b - 0.012, Y_RAIL - 0.035, Y_RAIL - 0.008, z0 + 0.012, z1 - 0.012, M["backsheet"], bev=0.003)
                xc = (a + b) / 2
                R.box(f"jb{s}{c}{r}", xc - 0.09, xc + 0.09, Y_RAIL - 0.008, Y_RAIL + 0.03, z1 - 0.24, z1 - 0.12, M["dark"], bev=0.006)
        # module frames, a little proud of the glass
        for r, zr in enumerate(rows):
            R.box(f"fh{s}{r}", lo - 0.015, hi + 0.015, Y_RAIL - 0.047, Y_RAIL - 0.03, z + zr - 0.016, z + zr + 0.016, M["truss"], bev=0.003, seg=1)
        for k, x in enumerate(xs):
            R.box(f"fv{s}{k}", x - 0.016, x + 0.016, Y_RAIL - 0.047, Y_RAIL - 0.03, z - down - 0.016, z + up + 0.016, M["truss"], bev=0.003, seg=1)
        # cables along the tube to the hub, and the tip lights
        R.tube(f"cab{s}", [Vector((x_out, 0.05, z - TUBE_R - 0.04)), Vector((s * 0.4, 0.05, z - TUBE_R - 0.04)),
                           Vector((s * 0.2, 0.3, z - 0.6))], 0.03, M["rubber"], bend=0.15)
        for k in range(1, cols + 1, 1):
            x = xs[k] - s * 0.06
            R.box(f"ccl{s}{k}", x - 0.03, x + 0.03, -0.02, 0.12, z - TUBE_R - 0.09, z - TUBE_R + 0.01, M["truss"], bev=0.004)
        F.beacon(f"tip{s}", Vector((x_out, Y_RAIL - 0.02, z + up + 0.02)), M, size=1.2)
