"""Building 11, the Water Plant and Fuel Refinery, assembled from components (docs/planet/17-buildings-by-component.md).

    <venv>/bin/python tools/models/bld_water_plant.py OUT_DIR [--quick] [--only day,night,tanks,...]

The process building (L4) where ice melt is cleaned and split; a pipe rack (L8) along its north side to a farm of
vertical tanks (L9: water bare, oxygen and hydrogen insulated) and east to a farm of horizontal tanks (L10) with
their level gauges; two distillation columns (L11) on the west; the vent stack; lamp masts (L7).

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
import comp_service_block as SBK  # noqa: E402
import comp_pipe_rack as PR  # noqa: E402
import comp_tank as TK  # noqa: E402
import comp_htank as HT  # noqa: E402
import comp_column as CO  # noqa: E402
import comp_vent_stack as VS  # noqa: E402
import comp_lamp_mast as LM  # noqa: E402


def plant(M):
    rects = []
    with R.group("process"):
        SBK.build(M, length=18.0, width=9.0, airlock="front", seed=81)
    rects.append((-9.5, 9.5, -5.0, 5.0))
    with R.group("rack", loc=(-14.0, 8.0, 0.0)):
        PR.build(M, length=36.0, spacing=6.0)
    rects.append((-15.0, 23.0, 6.0, 10.0))
    for k, (x, r, h, ins) in enumerate(((-8.0, 3.0, 9.0, False), (0.0, 3.0, 9.0, True), (8.5, 3.4, 10.0, True))):
        with R.group(f"vt{k}", loc=(x, 15.5, 0.0)):
            TK.build(M, r=r, h=h, insulated=ins, ladder_angle=270.0)
        rects.append((x - r - 0.9, x + r + 0.9, 15.5 - r - 0.9, 15.5 + r + 0.9))
    for k, x in enumerate((15.0, 19.5, 24.0, 28.5)):
        with R.group(f"ht{k}", loc=(x, -2.0, 0.0), rot=90.0):
            HT.build(M, r=1.6, length=9.0, insulated=(k % 2 == 1), walkway=(k == 1))
        rects.append((x - 2.4, x + 2.4, -8.0, 4.0))
    for k, (y, h, r) in enumerate(((-2.5, 18.0, 0.9), (3.0, 14.0, 0.75))):
        with R.group(f"col{k}", loc=(-14.0, y, 0.0)):
            CO.build(M, r=r, h=h, turn=90.0 + k * 120.0)
        rects.append((-16.5, -11.5, y - 2.5, y + 2.5))
    with R.group("stack", loc=(-21.0, 13.0, 0.0)):
        VS.build(M)
    rects.append((-23.5, -18.5, 10.5, 15.5))
    for k, (loc, rot) in enumerate((((-6.0, -14.0), 160.0), ((32.0, 8.0), -120.0))):
        with R.group(f"mast{k}", loc=(loc[0], loc[1], 0.0), rot=rot):
            LM.build(M)
        rects.append((loc[0] - 2.0, loc[0] + 2.0, loc[1] - 2.0, loc[1] + 2.0))
    return rects


VIEWS = {
    "day": ((46.0, -46.0, 17.0), (4.0, 4.0, 4.0), 26, False),
    "night": ((46.0, -46.0, 17.0), (4.0, 4.0, 4.0), 26, True),
    "tanks": ((34.0, -16.0, 4.0), (21.0, -2.0, 2.5), 26, False),
    "stack": ((-34.0, -6.0, 5.0), (-19.0, 8.0, 11.0), 26, False),
}


def main():
    a = scene.args()
    R.reset()
    M = palette.materials()
    R.world_black()
    rects = plant(M)
    scene.stage(M, rects, extent=80.0, focus=(-35.0, 45.0, -30.0, 30.0), fine=0.15, coarse=0.8, rocks=2500,
                tracks=[((-45.0, -10.0), (50.0, -11.0))])
    scene.shoot(VIEWS, a)


if __name__ == "__main__":
    main()
