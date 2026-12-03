"""Building 9, the Helium-3 Extractor, assembled from components (docs/planet/17-buildings-by-component.md).

    <venv>/bin/python tools/models/bld_he3_extractor.py OUT_DIR [--quick] [--only day,night,front,...]

The processing gantry on two long rails (L19) across the mare: ahead of it the undisturbed surface, behind it a
scraped strip with the spoil laid back in a ridge. The gas and power hose runs back in a trough along the south
rail to the gas plant (an L4 block) at the rails' west end. Lamp masts (L7) at the ends.

Plan: x east, y north; the gantry travels east.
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
import comp_rail_track as RTK  # noqa: E402
import comp_he3_gantry as HG  # noqa: E402
import comp_service_block as SBK  # noqa: E402
import comp_lamp_mast as LM  # noqa: E402

SPAN = 14.0
RAIL_X0, RAIL_L = -36.0, 60.0
GX = 4.0
PLANT = Vector((-46.0, -2.0, 0.0))


def he3(M):
    rects = []
    for sy in (-1, 1):
        with R.group(f"rail{sy}", loc=(RAIL_X0, sy * SPAN / 2, 0.0)):
            RTK.build(M, length=RAIL_L, conductor=sy)
        rects.append((RAIL_X0 - 1.0, RAIL_X0 + RAIL_L + 1.0, sy * SPAN / 2 - 1.3, sy * SPAN / 2 + 1.3))
    with R.group("gantry", loc=(GX, 0.0, 0.0)):
        HG.build(M, span=SPAN)
    # hose trough along the south rail, from the gantry back to the plant
    yt = -SPAN / 2 - 1.0
    R.box("trough", RAIL_X0 - 3.0, GX - 8.0, yt - 0.3, yt + 0.3, -0.05, 0.18, M["printed"], bev=0.01)
    R.box("troughin", RAIL_X0 - 3.0, GX - 8.0, yt - 0.2, yt + 0.2, 0.12, 0.19, M["dark"], bev=0.0)
    R.cyl("trhose", Vector((RAIL_X0 - 3.0, yt, 0.2)), Vector((GX - 8.0, yt, 0.2)), 0.08, M["rubber"], verts=12)
    with R.group("plant", loc=tuple(PLANT)):
        SBK.build(M, length=14.0, width=9.0, airlock="front", seed=61)
    rects.append((PLANT.x - 7.5, PLANT.x + 7.5, PLANT.y - 5.0, PLANT.y + 5.0))
    R.tube("trrise", [Vector((RAIL_X0 - 3.0, yt, 0.2)), Vector((PLANT.x + 7.6, yt, 0.2)), Vector((PLANT.x + 7.6, yt, 2.2)),
                      Vector((PLANT.x + 7.0, yt, 2.2))], 0.08, M["rubber"], bend=0.3)
    for k, (loc, rot) in enumerate((((RAIL_X0 + RAIL_L + 3.0, -11.0), -60.0), ((RAIL_X0 + 6.0, 11.0), 130.0))):
        with R.group(f"mast{k}", loc=(loc[0], loc[1], 0.0), rot=rot):
            LM.build(M)
        rects.append((loc[0] - 2.0, loc[0] + 2.0, loc[1] - 2.0, loc[1] + 2.0))
    return rects


VIEWS = {
    "day": ((30.0, -34.0, 12.0), (-2.0, 0.0, 3.0), 26, False),
    "night": ((30.0, -34.0, 12.0), (-2.0, 0.0, 3.0), 26, True),
    "front": ((GX + 11.0, -4.0, 2.4), (GX + 4.0, 0.0, 2.6), 26, False),
    "back": ((GX - 14.0, -9.0, 4.0), (GX - 4.0, 0.0, 2.5), 26, False),
}


def main():
    a = scene.args()
    R.reset()
    M = palette.materials()
    R.world_black()
    rects = he3(M)
    scrape = ((RAIL_X0 + 2.0, 0.0), (GX + 4.0, 0.0), 0.35, 9.0)
    ridge = ((RAIL_X0 + 2.0, 0.0), (GX - 3.2, 0.0), 0.55, 2.4)
    scene.stage(M, rects, extent=100.0, focus=(-60.0, 40.0, -30.0, 30.0), fine=0.15, coarse=0.8, rocks=3000,
                scrapes=[scrape], ridges=[ridge], tracks=[((-80.0, -16.0), (40.0, -14.0))])
    scene.shoot(VIEWS, a)


if __name__ == "__main__":
    main()
