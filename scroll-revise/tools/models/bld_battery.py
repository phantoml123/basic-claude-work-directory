"""Building 3, the Battery, assembled from components (docs/planet/17-buildings-by-component.md).

    <venv>/bin/python tools/models/bld_battery.py OUT_DIR [--quick] [--only day,night,close,...]

A row of four armoured battery cabinets under a canopy; behind them coolant headers run to a pump skid, and from
it to two radiator wings (L14) standing on edge. A control room (L4) at the row's west end; a cable run (L17)
along the front to it, and one leaving toward the nearest building.

Plan: x east, y north; the cabinets' doors face -y.
"""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import bpy  # noqa: E402,F401
from mathutils import Vector  # noqa: E402

import real as R  # noqa: E402
import palette  # noqa: E402
import scene  # noqa: E402
import comp_battery_cabinet as BC  # noqa: E402
import comp_cabinet_canopy as CC  # noqa: E402
import comp_cooling_unit as CU  # noqa: E402
import comp_radiator_wing as RW  # noqa: E402
import comp_service_block as SBK  # noqa: E402
import comp_cable_run as CR  # noqa: E402

ROW = 26.0
BAYS = 4
COOL = Vector((18.0, 0.6, 0.0))
WINGS = (Vector((22.5, -3.2, 0.0)), Vector((22.5, 3.0, 0.0)))
ROOM = Vector((-21.5, -0.5, 0.0))


def battery(M):
    rects = []
    bw = ROW / BAYS
    xs = [-ROW / 2 + bw * (k + 0.5) for k in range(BAYS)]
    for k, x in enumerate(xs):
        with R.group(f"cab{k}", loc=(x, 0.0, 0.0)):
            BC.build(M)
    with R.group("canopy"):
        CC.build(M, length=ROW, bays=BAYS, drops=[(x + BC.L / 2 + 0.12, BC.Z0 + 0.85) for x in xs])
    rects.append(CC.FOOT(length=ROW))
    # coolant headers behind the row, from each cabinet's manifold to the pump skid
    yh = BC.D / 2 + 0.7
    cols = [-ROW / 2 + bw * k for k in range(BAYS + 1)]
    for j, z in enumerate((0.3, 0.5)):
        R.tube(f"hdr{j}", [Vector((xs[0] + BC.L / 2 + 0.35, yh, z)), Vector((COOL.x - 2.4, yh, z)), Vector((COOL.x - 2.2, COOL.y + 0.3 - j * 0.6, z + 0.3)),
                           Vector((COOL.x - 1.7, COOL.y + 0.3 - j * 0.6, 0.62))], 0.1, M["blanket"], bend=0.4)
    x = xs[0] + BC.L / 2 + 1.2
    while x < COOL.x - 2.6:
        if all(abs(x - c) > 0.6 for c in cols):
            R.box(f"hs{x:.1f}", x - 0.05, x + 0.05, yh - 0.14, yh + 0.14, 0.0, 0.2, M["truss"], bev=0.004)
            R.box(f"hsb{x:.1f}", x - 0.06, x + 0.06, yh - 0.16, yh + 0.16, 0.38, 0.4, M["truss"], bev=0.003)
        x += 2.5
    with R.group("cooling", loc=tuple(COOL)):
        CU.build(M)
    rects.append((COOL.x - 2.4, COOL.x + 3.2, COOL.y - 1.6, COOL.y + 1.6))
    for k, w in enumerate(WINGS):
        with R.group(f"rad{k}", loc=tuple(w)):
            RW.build(M, panels=4)
        rects.append((w.x - 0.5, w.x + RW.length(4) + 0.5, w.y - 0.8, w.y + 2.0))
    # lines from the skid to the wings' feeds
    for k, w in enumerate(WINGS):
        for j, (y, z) in enumerate(((-0.55, 1.2), (0.55, 0.6))):
            a = COOL + Vector((CU.L / 2 + 1.3, y, z))
            b = w + Vector((-0.35 - j * 0.25, -1.2, 0.35))
            R.tube(f"wl{k}{j}", [a, a + Vector((0.4, 0, 0)), Vector((a.x + 0.6, (a.y + b.y) / 2 + (k - 0.5) * 0.3, 0.35 + j * 0.2)),
                                 Vector((b.x, b.y - 0.3, 0.35 + j * 0.2)), b], 0.08, M["blanket"], bend=0.3)
    # the control room
    with R.group("room", loc=tuple(ROOM)):
        SBK.build(M, length=10.0, width=7.0, airlock="front", seed=17)
    rects.append((ROOM.x - 5.5, ROOM.x + 5.5, ROOM.y - 4.0, ROOM.y + 4.0))
    # cable runs: along the front to the room, and away to the west
    yf = -CC.HW - 1.2
    with R.group("run_front"):
        CR.build(M, pts=[(xs[-1] + 2.5, yf), (ROOM.x + 6.0, yf), (ROOM.x + 6.0, ROOM.y - 2.0)], name="rf")
    with R.group("run_out"):
        CR.build(M, pts=[(ROOM.x - 5.6, ROOM.y + 1.5), (ROOM.x - 30.0, ROOM.y + 1.5)], name="ro", ends=(True, False))
    return rects


VIEWS = {
    "day": ((32.0, -34.0, 10.0), (2.0, 0.0, 2.0), 26, False),
    "night": ((32.0, -34.0, 10.0), (2.0, 0.0, 2.0), 26, True),
    "close": ((7.0, -5.2, 1.7), (0.5, 0.0, 2.0), 26, False),
    "cooling": ((33.0, -12.0, 3.0), (22.0, 0.0, 1.8), 26, False),
}


def main():
    a = scene.args()
    R.reset()
    M = palette.materials()
    R.world_black()
    rects = battery(M)
    scene.stage(M, rects, extent=70.0, focus=(-40.0, 45.0, -40.0, 20.0), fine=0.15, coarse=0.8, rocks=2500,
                tracks=[((-50.0, -9.0), (40.0, -7.5))])
    scene.shoot(VIEWS, a)


if __name__ == "__main__":
    main()
