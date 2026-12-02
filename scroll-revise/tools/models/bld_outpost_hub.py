"""Building 1, the Outpost Hub, assembled from components (docs/planet/17-buildings-by-component.md).

    <venv>/bin/python tools/models/bld_outpost_hub.py OUT_DIR [--quick] [--only day,night,close,...]

The main wing: eight wall bays (L1) along each long side, a wing end (L2) at each end, the roof kit (L3) on top.
Beside it the tower, the tank group, the small process plant, and the landing strip with its rocket.
"""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import bpy  # noqa: E402,F401

import real as R  # noqa: E402
import palette  # noqa: E402
import scene  # noqa: E402
import part_wall_bay as WB  # noqa: E402
import comp_wing_end  # noqa: E402
import comp_roof  # noqa: E402

BAYS = 8
HALF = 8.0              # the wing's faces are at y = -HALF and +HALF


def wing(M):
    WB.configure(BAYS)
    with R.group("wing_front", loc=(0.0, -HALF, 0.0)):
        WB.structure(M)
    with R.group("wing_back", loc=(0.0, HALF, 0.0), rot=180.0):
        WB.structure(M)
    with R.group("end_east", loc=(WB.X1, -HALF, 0.0)):
        comp_wing_end.build(M, depth=2 * HALF)
    with R.group("end_west", loc=(WB.X0, HALF, 0.0), rot=180.0):
        comp_wing_end.build(M, depth=2 * HALF, airlock=False)
    with R.group("roof"):
        comp_roof.build(M, x0=WB.X0, x1=WB.X1, y0=-HALF + WB.UP_Y + 1.2, y1=HALF - WB.UP_Y - 1.2, z=16.0)
    ew = comp_wing_end.W
    return [(WB.X0 - ew, WB.X1 + ew, -HALF - 1.0, HALF + 1.0)]


VIEWS = {
    "day": ((52.0, -58.0, 9.0), (2.0, 0.0, 7.0), 24, False),
    "night": ((52.0, -58.0, 9.0), (2.0, 0.0, 7.0), 24, True),
    "close": ((30.0, -22.0, 2.2), (18.0, -9.0, 5.0), 28, False),
}


def main():
    a = scene.args()
    R.reset()
    M = palette.materials()
    R.world_black()
    rects = wing(M)
    scene.stage(M, rects, extent=90.0, fine=0.12, coarse=0.6, rocks=3000,
                tracks=[((-60.0, -24.0), (80.0, -20.0))])
    scene.shoot(VIEWS, a)


if __name__ == "__main__":
    main()
