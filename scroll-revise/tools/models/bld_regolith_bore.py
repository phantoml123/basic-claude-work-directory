"""Building 7, the Regolith Bore (and Ore Mine), assembled from components (docs/planet/17-buildings-by-component.md).

    <venv>/bin/python tools/models/bld_regolith_bore.py OUT_DIR [--quick] [--only day,night,pit,...]

A terraced pit cut into the ground between two rail tracks (L19). The gantry bridge travels on them, its
telescopic cutter mast working the pit floor; a chute drops what it cuts onto a covered belt (L13) along the
north rail, which climbs to the process plant. From the plant's outfeed a bucket elevator lifts the sorted
regolith into a silo (L12); a process column (L11) stands beside the plant. Two lamp masts (L7) light the pit.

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
import fittings as F  # noqa: E402
import comp_rail_track as RTK  # noqa: E402
import comp_gantry_bridge as GB  # noqa: E402
import comp_conveyor as CV  # noqa: E402
import comp_process_plant as PP  # noqa: E402
import comp_silo as SL  # noqa: E402
import comp_column as CO  # noqa: E402
import comp_lamp_mast as LM  # noqa: E402

SPAN = 22.0
RAIL_X0, RAIL_L = -16.0, 32.0
PIT = (-13.0, 13.0, -8.0, 8.0, 4.5, 3)
GANTRY_X = 3.0
BELT_Y = SPAN / 2 + 2.0
PLANT = Vector((48.0, BELT_Y, 0.0))
SILO = Vector((62.5, 6.5, 0.0))
ELEV = Vector((59.2, BELT_Y - 1.5, 0.0))


def bore(M):
    rects = []
    for sy in (-1, 1):
        with R.group(f"rail{sy}", loc=(RAIL_X0, sy * SPAN / 2, 0.0)):
            RTK.build(M, length=RAIL_L, conductor=sy)
        rects.append((RAIL_X0 - 1.0, RAIL_X0 + RAIL_L + 1.0, sy * SPAN / 2 - 1.3, sy * SPAN / 2 + 1.3))
    with R.group("gantry", loc=(GANTRY_X, 0.0, 0.0)):
        GB.build(M, span=SPAN, trolley=1.5, reach=-PIT[4] + 0.06)
    # chute from the gantry's north leg onto the belt
    hx, hy = GANTRY_X, SPAN / 2 + 0.55
    R.hull("ghop", [Vector((hx + sx * 0.7, hy + sy * 0.45, z)) for sx in (-1, 1) for sy in (-1, 1) for z in (GB.ZB - 0.4,)] +
           [Vector((hx + sx * 0.25, hy + sy * 0.2, GB.ZB - 1.6)) for sx in (-1, 1) for sy in (-1, 1)], M["tank"], bev=0.02)
    R.tube("gchute", [Vector((hx, hy, GB.ZB - 1.6)), Vector((hx, hy + 0.5, 3.0)), Vector((hx, BELT_Y - 0.2, 2.4))], 0.22, M["dark"], bend=0.6)
    R.tube("gsuck", [Vector((GANTRY_X - 0.8, 1.5 - 0.75, GB.ZB + GB.DEPTH + 1.0)), Vector((GANTRY_X - 0.8, 6.0, GB.ZB + GB.DEPTH + 1.0)),
                     Vector((GANTRY_X - 0.8, SPAN / 2 - 0.4, GB.ZB + GB.DEPTH + 0.6)), Vector((hx - 0.4, hy, GB.ZB - 0.3))], 0.17, M["rubber"], bend=0.8)
    # covered belt along the north rail, then up to the plant
    with R.group("belt", loc=(RAIL_X0, BELT_Y, 0.0)):
        CV.build(M, length=RAIL_L + 2.5, z0=0.9, z1=0.9, spacing=6.0, head=False)
    rects.append((RAIL_X0 - 0.8, RAIL_X0 + RAIL_L + 3.3, BELT_Y - 2.0, BELT_Y + 2.0))
    up_x0 = RAIL_X0 + RAIL_L + 2.6
    up_x1 = PLANT.x - PP.L / 2 - 1.4
    with R.group("incline", loc=(up_x0, BELT_Y, 0.0)):
        CV.build(M, length=up_x1 - up_x0, z0=0.9, z1=7.4, spacing=7.0, head=False)
    rects.append((up_x0 - 0.8, up_x1 + 0.8, BELT_Y - 2.0, BELT_Y + 2.0))
    R.box("transfer", up_x0 - 1.4, up_x0 + 0.4, BELT_Y - 1.2, BELT_Y + 1.2, 0.0, 3.2, M["armour"], bev=0.03)
    R.box("transferr", up_x0 - 1.5, up_x0 + 0.5, BELT_Y - 1.3, BELT_Y + 1.3, 3.2, 3.32, M["dark"], bev=0.01)
    # the process plant
    with R.group("plant", loc=tuple(PLANT)):
        PP.build(M)
    rects.append((PLANT.x - PP.L / 2 - 1.5, PLANT.x + PP.L / 2 + 3.5, PLANT.y - PP.D / 2 - 1.5, PLANT.y + PP.D / 2 + 1.0))
    # bucket elevator from the outfeed to the silo
    e = ELEV
    R.box("elev", e.x - 0.45, e.x + 0.45, e.y - 0.3, e.y + 0.3, 0.0, 19.0, M["armour"], bev=0.02)
    R.box("elevhead", e.x - 0.7, e.x + 0.7, e.y - 0.5, e.y + 0.5, 19.0, 20.0, M["armour"], bev=0.03)
    R.box("elevboot", e.x - 0.75, e.x + 0.75, e.y - 0.55, e.y + 0.55, 0.0, 1.0, M["dark"], bev=0.02)
    for z in [1.5 + 2.0 * k for k in range(9)]:
        R.box(f"elb{z}", e.x - 0.48, e.x + 0.48, e.y - 0.33, e.y + 0.33, z, z + 0.08, M["dark"], bev=0.004)
    F.ladder("elad", (e.x + 0.45 + 0.25, e.y, 0.05), 19.0, (1, 0), M, cage=True)
    R.cyl("elmot", (e.x - 0.7, e.y, 19.5), (e.x - 1.2, e.y, 19.5), 0.22, M["dark"], verts=18, bev=0.01)
    s_top = 5.5 + 1.6 + 8.0
    R.tube("elchute", [Vector((e.x + 0.3, e.y - 0.5, 19.4)), Vector((SILO.x - 0.3, SILO.y + 0.6, s_top + 2.0))], 0.16, M["tank"])
    with R.group("silo", loc=tuple(SILO)):
        SL.build(M)
    rects.append((SILO.x - 4.0, SILO.x + 4.0, SILO.y - 4.0, SILO.y + 4.0))
    rects.append((e.x - 1.2, e.x + 1.4, e.y - 1.0, e.y + 1.0))
    with R.group("column", loc=(PLANT.x + 4.0, PLANT.y + 9.0, 0.0)):
        CO.build(M, h=16.0, turn=200.0)
    rects.append((PLANT.x + 1.5, PLANT.x + 6.5, PLANT.y + 6.5, PLANT.y + 11.5))
    for k, (loc, rot) in enumerate((((-19.0, -12.5), 123.7), ((22.0, -12.5), -123.7))):
        with R.group(f"mast{k}", loc=(loc[0], loc[1], 0.0), rot=rot):
            LM.build(M, sides=(0,), tilt=30.0, energy=5000.0)
        rects.append((loc[0] - 2.0, loc[0] + 2.0, loc[1] - 2.0, loc[1] + 2.0))
    return rects


VIEWS = {
    "day": ((26.0, -30.0, 19.0), (3.0, 1.0, -1.5), 26, False),
    "night": ((44.0, -52.0, 24.0), (16.0, 2.0, 1.0), 26, True),
    "pit": ((13.5, -9.0, 1.6), (2.0, 1.5, -3.0), 24, False),
    "wide": ((44.0, -52.0, 24.0), (16.0, 2.0, 1.0), 26, False),
    "plant": ((54.0, -12.0, 4.0), (48.0, 10.0, 5.5), 26, False),
}


def main():
    a = scene.args()
    R.reset()
    M = palette.materials()
    R.world_black()
    rects = bore(M)
    scene.stage(M, rects, extent=100.0, focus=(-30.0, 75.0, -45.0, 35.0), fine=0.15, coarse=0.8, rocks=3500, pits=[PIT],
                tracks=[((-40.0, 18.0), (70.0, 18.5))])
    scene.shoot(VIEWS, a)


if __name__ == "__main__":
    main()
