"""Building 10, the Smelter, assembled from components (docs/planet/17-buildings-by-component.md).

    <venv>/bin/python tools/models/bld_smelter.py OUT_DIR [--quick] [--only day,night,hood,...]

The rotary kiln falling toward its firing hood; ore comes in along a covered conveyor (L13) to the feed end; the
control and casting house (L4) beside the hood; a radiator wing (L14) for the cooling water; slag tipped from the
cooler builds into heaps behind.

Plan: x east, y north; the kiln's hood is at its west end.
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
import comp_kiln as KN  # noqa: E402
import comp_conveyor as CV  # noqa: E402
import comp_service_block as SBK  # noqa: E402
import comp_radiator_wing as RW  # noqa: E402
import comp_lamp_mast as LM  # noqa: E402

KL = 22.0
HOUSE = Vector((-6.0, 13.0, 0.0))
RAD = Vector((6.0, 10.0, 0.0))


def smelter(M):
    rects = []
    with R.group("kiln"):
        KN.build(M, length=KL)
    rects.append(KN.FOOT(length=KL))
    fe = KN.axis(KL, KL)
    top = fe.z + KN.RK + 3.2
    with R.group("feed", loc=(KL + 0.4 + 18.0, 0.0, 0.0), rot=180.0):
        CV.build(M, length=17.5, z0=1.0, z1=top - 1.4, spacing=7.0, head=False)
    rects.append((KL + 0.4, KL + 19.0, -2.0, 2.0))
    with R.group("house", loc=tuple(HOUSE)):
        SBK.build(M, length=16.0, width=9.0, airlock="front", seed=71)
    rects.append((HOUSE.x - 8.5, HOUSE.x + 8.5, HOUSE.y - 5.0, HOUSE.y + 5.0))
    with R.group("rad", loc=tuple(RAD)):
        RW.build(M, panels=4, pw=2.2, ph=3.6)
    rects.append((RAD.x - 1.0, RAD.x + RW.length(4) + 0.5, RAD.y - 1.5, RAD.y + 2.0))
    for k, (loc, rot) in enumerate((((-14.0, -8.0), 140.0), ((KL + 4.0, -9.0), -40.0))):
        with R.group(f"mast{k}", loc=(loc[0], loc[1], 0.0), rot=rot):
            LM.build(M)
        rects.append((loc[0] - 2.0, loc[0] + 2.0, loc[1] - 2.0, loc[1] + 2.0))
    return rects


HEAPS = [(-12.0, -1.0, 4.5, -2.2), (-16.5, 3.5, 3.5, -1.6), (-11.0, 5.0, 2.8, -1.1), (-17.0, -4.5, 3.0, -1.3)]

VIEWS = {
    "day": ((36.0, -36.0, 12.0), (8.0, 0.0, 3.0), 26, False),
    "night": ((36.0, -36.0, 12.0), (8.0, 0.0, 3.0), 26, True),
    "hood": ((5.5, -10.0, 3.0), (-2.0, 0.0, 3.2), 26, False),
    "heaps": ((2.0, -17.0, 4.5), (-13.0, 1.0, 1.2), 26, False),
}


def main():
    a = scene.args()
    R.reset()
    M = palette.materials()
    R.world_black()
    rects = smelter(M)
    scene.stage(M, rects, extent=80.0, focus=(-35.0, 50.0, -30.0, 25.0), fine=0.15, coarse=0.8, rocks=2500, craters=HEAPS,
                tracks=[((-40.0, -22.0), (50.0, -22.0)), ((-20.0, -22.0), (-8.0, -3.0)), ((-6.0, 8.5), (-6.0, 4.0))])
    scene.shoot(VIEWS, a)


if __name__ == "__main__":
    main()
