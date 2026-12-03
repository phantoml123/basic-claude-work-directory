"""Building 15, the Survey Hangar, assembled from components (docs/planet/17-buildings-by-component.md).

    <venv>/bin/python tools/models/bld_survey_hangar.py OUT_DIR [--quick] [--only day,night,top,...]

The opening hangar with its roof leaves standing open and scan drones on their pads inside (one more parked on
the apron outside); an antenna farm of three masts (L18) that talks to the drones and the satellites; a control
block (L4); a lamp mast (L7).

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
import comp_opening_hangar as OH  # noqa: E402
import comp_scan_drone as SD  # noqa: E402
import comp_antenna_mast as AM  # noqa: E402
import comp_service_block as SBK  # noqa: E402
import comp_lamp_mast as LM  # noqa: E402


def survey(M):
    rects = []
    with R.group("hangar"):
        OH.build(M, pads=3)
    rects.append(OH.FOOT())
    for k in range(3):
        x = -OH.L / 2 + OH.L * (k + 0.5) / 3
        if k == 1:
            continue
        with R.group(f"drone{k}", loc=(x, 0.0, 0.22), rot=20.0 + k * 35.0):
            SD.build(M)
    R.box("apron", OH.L / 2 + 0.2, OH.L / 2 + 9.0, -5.0, 5.0, -0.3, 0.12, M["apron"], bev=0.03)
    with R.group("drone_out", loc=(OH.L / 2 + 4.5, 0.0, 0.12), rot=-30.0):
        SD.build(M)
    rects.append((OH.L / 2, OH.L / 2 + 9.5, -5.5, 5.5))
    for k, (loc, az, el, h) in enumerate((((-8.0, 18.0), -40.0, 35.0, 13.0), ((0.0, 20.0), 10.0, 55.0, 11.0), ((8.0, 18.0), 140.0, 25.0, 14.0))):
        with R.group(f"ant{k}", loc=(loc[0], loc[1], 0.0)):
            AM.build(M, height=h, az=az, el=el)
        rects.append((loc[0] - 1.8, loc[0] + 2.4, loc[1] - 1.8, loc[1] + 1.8))
    with R.group("control", loc=(-OH.L / 2 - 12.0, 2.0, 0.0)):
        SBK.build(M, length=12.0, width=7.0, airlock="front", seed=101)
    rects.append((-OH.L / 2 - 18.5, -OH.L / 2 - 5.5, -2.0, 6.0))
    with R.group("mast", loc=(OH.L / 2 + 8.0, -10.0, 0.0), rot=-150.0):
        LM.build(M)
    rects.append((OH.L / 2 + 6.0, OH.L / 2 + 10.0, -12.0, -8.0))
    return rects


VIEWS = {
    "day": ((30.0, -34.0, 18.0), (0.0, 2.0, 3.0), 26, False),
    "night": ((30.0, -34.0, 18.0), (0.0, 2.0, 3.0), 26, True),
    "top": ((8.0, -12.0, 24.0), (0.0, 0.0, 0.5), 28, False),
    "antennas": ((-14.0, 36.0, 4.0), (0.0, 18.0, 8.0), 26, False),
}


def main():
    a = scene.args()
    R.reset()
    M = palette.materials()
    R.world_black()
    rects = survey(M)
    scene.stage(M, rects, extent=80.0, focus=(-35.0, 35.0, -25.0, 30.0), fine=0.15, coarse=0.8, rocks=2500,
                tracks=[((OH.L / 2 + 9.0, 0.0), (60.0, 2.0)), ((-OH.L / 2 - 2.5, -2.5), (-OH.L / 2 - 6.0, -1.0))])
    scene.shoot(VIEWS, a)


if __name__ == "__main__":
    main()
