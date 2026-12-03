"""Service tower (docs/planet/17-buildings-by-component.md, Launch Complex).

The lattice tower beside a rocket on its platform: a square tower of galvanised tubes (heavier than a lamp mast,
of constant width) on a printed base; platforms at every level with railings; a lift shaft in a cage up one face;
swing arms reaching to the rocket: an enclosed crew access arm (a dark tube with lit slots) to the hatch, and two
umbilical arms carrying hoses; a hammerhead crane jib on top; beacons.

Local frame: the tower stands on the origin; the rocket is toward +x at distance `reach`.
"""
import math

from mathutils import Vector

import real as R
import fittings as F
import comp_solar_mast as SM

HW = 2.0            # half-width


def FOOT(**_):
    return (-3.0, 3.0, -3.0, 3.0)


def VIEWS(height=34.0, **_):
    return {"day": ((22.0, -26.0, 8.0), (4.0, 0.0, height * 0.5), 24, False),
            "night": ((22.0, -26.0, 8.0), (4.0, 0.0, height * 0.5), 24, True),
            "arms": ((10.0, -10.0, 20.0), (5.0, 0.0, 18.0), 28, False)}


def arm(M, name, z, reach, w, kind):
    """A swing arm from the tower's +x face toward the rocket."""
    x0, x1 = HW, HW + reach
    for sy in (-1, 1):
        R.box(f"{name}c{sy}", x0, x1, sy * w - 0.08, sy * w + 0.08, z - 0.08, z + 0.08, M["truss"], bev=0.006)
        R.box(f"{name}t{sy}", x0, x1 - 0.4, sy * w - 0.06, sy * w + 0.06, z + 1.1, z + 1.22, M["truss"], bev=0.006)
        n = int(reach / 1.2)
        for i in range(n + 1):
            x = x0 + (x1 - 0.4 - x0) * i / n
            R.cyl(f"{name}v{sy}{i}", (x, sy * w, z), (x, sy * w, z + 1.16), 0.035, M["galv"], verts=8)
            if i < n:
                x2 = x0 + (x1 - 0.4 - x0) * (i + 1) / n
                R.cyl(f"{name}d{sy}{i}", (x, sy * w, z + (0.0 if i % 2 else 1.16)), (x2, sy * w, z + (1.16 if i % 2 else 0.0)), 0.03, M["galv"], verts=8)
    R.box(f"{name}hinge", x0 - 0.3, x0 + 0.3, -w - 0.2, w + 0.2, z - 0.4, z + 1.5, M["dark"], bev=0.02)
    if kind == "crew":
        R.box(f"{name}tube", x0 + 0.2, x1 - 0.2, -w + 0.12, w - 0.12, z + 0.1, z + 2.1, M["armour"], bev=0.06)
        for i in range(int(reach / 1.5)):
            x = x0 + 0.9 + i * 1.5
            for sy in (-1, 1):
                R.box(f"{name}sl{i}{sy}", x - 0.35, x + 0.35, sy * (w - 0.11) - 0.01, sy * (w - 0.11) + 0.01, z + 1.0, z + 1.4, M["backlight"], bev=0.0)
        R.box(f"{name}seal", x1 - 0.3, x1, -w + 0.05, w - 0.05, z, z + 2.2, M["rubber"], bev=0.03)
    else:
        for k, dy in enumerate((-0.25, 0.1, 0.4)):
            R.tube(f"{name}hose{k}", [Vector((x0, dy, z + 0.7)), Vector((x1 - 1.0, dy, z + 0.7)), Vector((x1 - 0.2, dy * 0.5, z + 0.2)),
                                      Vector((x1 + 0.1, dy * 0.4, z - 0.4))], 0.07 if k == 0 else 0.05, M["rubber"] if k else M["blanket"], bend=0.5)
        R.box(f"{name}plate", x1 - 0.1, x1 + 0.25, -0.5, 0.5, z - 0.8, z - 0.2, M["truss"], bev=0.02)


def build(M, height=34.0, reach=5.2, crew_z=20.0, umb=(10.0, 26.0)):
    R.box("base", -HW - 1.0, HW + 1.0, -HW - 1.0, HW + 1.0, -0.4, 0.6, M["printed"], bev=0.03)
    w, corner = SM.lattice(M, "t", height, HW, HW, r_leg=0.1, z0=0.6, panel=2.4)
    # platforms at every second panel
    z = 0.6 + 4.8
    k = 0
    while z < height - 1.0:
        R.box(f"pl{k}", -HW, HW, -HW, HW, z - 0.04, z, M["grate"], bev=0.003, seg=1)
        F.railing(f"pr{k}", [(-HW + 0.05, -HW + 0.05), (HW - 0.05, -HW + 0.05)], z, M, spacing=1.3)
        z += 4.8
        k += 1
    R.box("top", -HW - 0.4, HW + 0.4, -HW - 0.4, HW + 0.4, height, height + 0.3, M["truss"], bev=0.02)
    # lift shaft up the -x face
    for sy in (-1, 1):
        R.box(f"lrail{sy}", -HW - 1.6, -HW - 1.5, sy * 0.8 - 0.05, sy * 0.8 + 0.05, 0.6, height, M["galv"], bev=0.004)
        R.box(f"lrail2{sy}", -HW - 0.2, -HW - 0.1, sy * 0.8 - 0.05, sy * 0.8 + 0.05, 0.6, height, M["galv"], bev=0.004)
    for k in range(int(height / 1.2)):
        z = 0.6 + k * 1.2
        R.box(f"lh{k}", -HW - 1.6, -HW - 0.1, -0.85, 0.85, z, z + 0.05, M["galv"], bev=0.0)
    R.box("car", -HW - 1.5, -HW - 0.2, -0.75, 0.75, 12.0, 14.4, M["armour"], bev=0.03)
    R.box("carwin", -HW - 1.52, -HW - 1.5, -0.5, 0.5, 13.2, 14.0, M["backlight"], bev=0.0)
    R.box("lifthead", -HW - 1.7, -HW, -1.0, 1.0, height + 0.3, height + 1.3, M["armour"], bev=0.03)
    # swing arms
    arm(M, "crew", crew_z, reach, 0.9, "crew")
    for k, z in enumerate(umb):
        arm(M, f"umb{k}", z, reach - 0.4, 0.6, "umb")
    # hammerhead jib
    R.box("jib", -HW - 2.0, HW + 7.0, -0.4, 0.4, height + 1.3, height + 2.1, M["pier"], bev=0.02)
    R.box("cwt", -HW - 2.0, -HW - 0.4, -0.7, 0.7, height + 0.4, height + 1.3, M["dark"], bev=0.03)
    R.cyl("jibhook", (HW + 6.0, 0, height + 1.3), (HW + 6.0, 0, height - 3.0), 0.02, M["steel"], verts=6)
    R.box("jibblock", HW + 5.8, HW + 6.2, -0.2, 0.2, height - 3.5, height - 3.0, M["dark"], bev=0.02)
    for (x, y) in ((HW + 6.8, 0.0), (-HW - 1.8, 0.0)):
        F.beacon(f"bc{x:.0f}", (x, y, height + 2.1), M, size=1.6)
    for z in (8.0, 18.0, 28.0):
        F.floodlamp(f"fl{z:.0f}", (HW + 0.3, -HW - 0.3, z), (0.6, 0.5, -0.6), M, energy=1600)
