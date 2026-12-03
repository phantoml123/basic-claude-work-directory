"""Building 14, the Launch Complex, assembled from components (docs/planet/17-buildings-by-component.md).

    <venv>/bin/python tools/models/bld_launch_complex.py OUT_DIR [--quick] [--only day,night,arms,...]

The launch platform over its flame trench, the trench channel running out to the north; the taller LT-4 variant
(L20, scaled) on the hold-downs, its hatch toward the service tower and its crew access and umbilical arms;
propellant tanks (L9, insulated) behind a blast wall (L16), with lines to the platform; lamp masts (L7).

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
import comp_launch_platform as LP  # noqa: E402
import comp_service_tower as ST  # noqa: E402
import comp_rocket as RK  # noqa: E402
import comp_tank as TK  # noqa: E402
import comp_blast_wall as BW  # noqa: E402
import comp_lamp_mast as LM  # noqa: E402

SCALE = 1.3
TOWER_X = -8.6
TANKS = ((Vector((-27.0, -8.0, 0.0)), 3.6, 12.0), (Vector((-27.0, 8.0, 0.0)), 3.0, 10.0))


def complex_(M):
    rects = []
    with R.group("platform"):
        LP.build(M)
    rects.append(LP.FOOT())
    with R.group("rocket", matrix=R.place_matrix((0.0, 0.0, LP.DECK), -90.0, SCALE)):
        RK.build(M, umbilical=False)
    reach = abs(TOWER_X) - ST.HW - RK.RB * SCALE - 0.15
    with R.group("tower", loc=(TOWER_X, 0.0, LP.DECK)):
        ST.build(M, height=34.0, reach=reach, crew_z=14.2, umb=(5.5, 21.0))
    with R.group("wall", loc=(-17.0, 0.0, 0.0), rot=90.0):
        BW.build(M, units=8)
    rects.append((-18.0, -13.0, -13.0, 13.0))
    for k, (p, r, h) in enumerate(TANKS):
        with R.group(f"tank{k}", loc=tuple(p)):
            TK.build(M, r=r, h=h, insulated=True, ladder_angle=180.0)
        rects.append((p.x - r - 0.9, p.x + r + 0.9, p.y - r - 0.9, p.y + r + 0.9))
        y = p.y * 0.25
        R.tube(f"line{k}", [p + Vector((r + 0.3, 0, 1.0)), Vector((-21.0, p.y * 0.6, 1.0)), Vector((-21.0, y, 1.0)), Vector((-12.0, y, 1.0)),
                            Vector((-11.4, y, LP.DECK - 0.6)), Vector((-10.4, y, LP.DECK - 0.6))], 0.2, M["blanket"], bend=0.6)
        x = -20.0
        while x < -12.5:
            R.box(f"ls{k}{x:.0f}", x - 0.15, x + 0.15, y - 0.3, y + 0.3, 0.0, 0.8, M["truss"], bev=0.004)
            x += 2.5
    for k, (loc, rot) in enumerate((((16.0, -15.0), 135.0), ((16.0, 15.0), 45.0))):
        with R.group(f"mast{k}", loc=(loc[0], loc[1], 0.0), rot=rot):
            LM.build(M, height=16.0)
        rects.append((loc[0] - 2.0, loc[0] + 2.0, loc[1] - 2.0, loc[1] + 2.0))
    return rects


VIEWS = {
    "day": ((46.0, -50.0, 18.0), (-3.0, 0.0, 12.0), 26, False),
    "night": ((46.0, -50.0, 18.0), (-3.0, 0.0, 12.0), 26, True),
    "arms": ((6.0, -16.0, 22.0), (-5.0, 0.0, 19.0), 26, False),
    "trench": ((7.0, 32.0, 3.0), (0.0, 12.0, 2.0), 26, False),
}


def main():
    a = scene.args()
    R.reset()
    M = palette.materials()
    R.world_black()
    rects = complex_(M)
    pit = (-LP.HOLE - 0.6, LP.HOLE + 0.6, LP.W / 2 - 0.5, LP.W / 2 + 16.0, 1.2, 1)
    scene.stage(M, rects, extent=90.0, focus=(-40.0, 30.0, -30.0, 35.0), fine=0.15, coarse=0.8, rocks=2500, pits=[pit],
                tracks=[((LP.L / 2 - 3.0, -LP.W / 2 - 14.0), (LP.L / 2 - 3.0, -60.0))])
    scene.shoot(VIEWS, a)


if __name__ == "__main__":
    main()
