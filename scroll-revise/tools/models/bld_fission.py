"""Building 5, the Fission Reactor, assembled from components (docs/planet/17-buildings-by-component.md).

    <venv>/bin/python tools/models/bld_fission.py OUT_DIR [--quick] [--only day,night,close,...]

The octagonal core building inside a berm (L15) that shields the rest of the base, with openings to the east for
the coolant loops and to the south for the road to the plug door. Two insulated loops run east on printed
saddles into the turbine hall (a long L4); behind it, a pipe rack (L8) feeds two rows of large radiator wings
(L14). A lamp mast (L7) by the road.

Plan: x east, y north.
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
import comp_core_building as CB  # noqa: E402
import comp_berm as BM  # noqa: E402
import comp_service_block as SBK  # noqa: E402
import comp_pipe_rack as PR  # noqa: E402
import comp_radiator_wing as RW  # noqa: E402
import comp_lamp_mast as LM  # noqa: E402

BERM_R = 11.5
HALL = Vector((32.0, 0.0, 0.0))
HALL_L, HALL_W = 26.0, 10.0
RADS = (Vector((29.5, 14.0, 0.0)), Vector((29.5, 21.0, 0.0)))


def fission(M):
    rects = []
    with R.group("core"):
        CB.build(M, loops=(0,), door=6)
    with R.group("berm", rot=-22.5):
        BM.build(M, r=BERM_R, h=4.6, width=8.0, openings=(0, 6))
    e = BERM_R + 9.0
    rects.append((-e, e, -e, e))
    # coolant loops on saddles from the core's east face to the hall
    x_hall = HALL.x - HALL_L / 2
    for k, y in enumerate((-1.4, 1.4)):
        a = Vector((CB.R0 - CB.BATTER * 0.25 + 1.6, y, CB.ZP + 2.6))
        R.tube(f"loop{k}", [a, a + Vector((1.2, 0, 0)), Vector((a.x + 2.2, y, 1.1)), Vector((x_hall - 0.6, y, 1.1)), Vector((x_hall + 0.1, y, 1.1))],
               0.36, M["blanket"], bend=0.9)
        x = a.x + 3.4
        while x < x_hall - 1.0:
            R.extrude(f"sad{k}{x:.1f}", [(y - 0.55, 0.0), (y + 0.55, 0.0), (y + 0.4, 0.7), (y - 0.4, 0.7)], x - 0.2, x + 0.2, M["printed"], bev=0.01)
            R.box(f"sadp{k}{x:.1f}", x - 0.22, x + 0.22, y - 0.42, y + 0.42, 0.68, 0.74, M["truss"], bev=0.004)
            R.tube(f"strap{k}{x:.1f}", [Vector((x, y - 0.4, 0.74)), Vector((x, y - 0.4, 1.1)), Vector((x, y, 1.48)), Vector((x, y + 0.4, 1.1)),
                                         Vector((x, y + 0.4, 0.74))], 0.015, M["steel"], bend=0.35)
            x += 2.6
        for xx in (a.x + 6.0, x_hall - 3.0):
            R.cyl(f"lfl{k}{xx:.1f}", Vector((xx - 0.05, y, 1.1)), Vector((xx + 0.05, y, 1.1)), 0.46, M["dark"], verts=28, bev=0.006)
    # the turbine hall
    with R.group("hall", loc=tuple(HALL)):
        SBK.build(M, length=HALL_L, width=HALL_W, airlock="front", seed=31)
    rects.append((HALL.x - HALL_L / 2 - 0.6, HALL.x + HALL_L / 2 + 0.6, HALL.y - HALL_W / 2 - 0.6, HALL.y + HALL_W / 2 + 0.6))
    # rack north from the hall to the radiators
    with R.group("rack", loc=(HALL.x - 6.0, HALL.y + HALL_W / 2 + 0.4, 0.0), rot=90.0):
        PR.build(M, length=16.0, spacing=5.3)
    rects.append((HALL.x - 8.0, HALL.x - 4.0, HALL.y + HALL_W / 2, HALL.y + HALL_W / 2 + 17.0))
    for k, w in enumerate(RADS):
        with R.group(f"rad{k}", loc=tuple(w)):
            RW.build(M, panels=6, pw=2.4, ph=5.0, z0=1.2)
        rects.append((w.x - 1.0, w.x + RW.length(6, 2.4) + 0.5, w.y - 1.5, w.y + 2.0))
    with R.group("mast", loc=(7.0, -24.0, 0.0), rot=200.0):
        LM.build(M)
    rects.append((5.0, 9.5, -26.0, -22.0))
    return rects


VIEWS = {
    "day": ((60.0, -60.0, 22.0), (16.0, 4.0, 4.0), 26, False),
    "night": ((60.0, -60.0, 22.0), (16.0, 4.0, 4.0), 26, True),
    "door": ((5.0, -30.0, 3.0), (0.0, -8.0, 4.5), 26, False),
    "loops": ((16.0, -12.0, 3.0), (9.0, 0.0, 3.0), 26, False),
}


def main():
    a = scene.args()
    R.reset()
    M = palette.materials()
    R.world_black()
    rects = fission(M)
    scene.stage(M, rects, extent=90.0, focus=(-30.0, 60.0, -50.0, 35.0), fine=0.15, coarse=0.8, rocks=3000,
                tracks=[((0.0, -70.0), (0.0, -9.5))])
    scene.shoot(VIEWS, a)


if __name__ == "__main__":
    main()
