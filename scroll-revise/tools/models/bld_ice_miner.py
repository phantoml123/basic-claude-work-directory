"""Building 8, the Ice Miner, assembled from components (docs/planet/17-buildings-by-component.md).

    <venv>/bin/python tools/models/bld_ice_miner.py OUT_DIR [--quick] [--only day,night,skirt,...]

The dome sealed onto the icy floor; its two insulated vapour lines rise onto a pipe rack (L8) and run east to a
pair of insulated cold-trap tanks (L9) where the water freezes out; a control house (L4) by the vestibule; two
lamp masts (L7).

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
import comp_ice_dome as ID  # noqa: E402
import comp_pipe_rack as PR  # noqa: E402
import comp_tank as TK  # noqa: E402
import comp_service_block as SBK  # noqa: E402
import comp_lamp_mast as LM  # noqa: E402

RACK_X = ID.RB + 4.0
RACK_L = 10.0
TANKS = (Vector((RACK_X + RACK_L + 4.0, -3.4, 0.0)), Vector((RACK_X + RACK_L + 4.0, 3.4, 0.0)))
HOUSE = Vector((-2.0, -24.0, 0.0))
PIPES = [(-0.45, 0.16, "blanket"), (0.45, 0.16, "blanket"), (0.0, 0.05, "steel")]


def ice_miner(M):
    rects = []
    with R.group("dome"):
        ID.build(M)
    rects.append(ID.FOOT())
    zp = 4.4 + 0.15 + 0.16 + 0.06
    for dy in (-0.45, 0.45):
        x0 = ID.RB + 2.6
        R.tube(f"rise{dy}", [Vector((x0, dy, 1.6)), Vector((x0 + 0.5, dy, 1.6)), Vector((x0 + 0.5, dy, zp)), Vector((RACK_X - 0.6, dy, zp))], 0.22, M["blanket"],
               bend=0.4)
        R.box(f"rs{dy}", x0 + 0.3, x0 + 0.7, dy - 0.2, dy + 0.2, 0.0, 1.38, M["truss"], bev=0.005)
    with R.group("rack", loc=(RACK_X, 0.0, 0.0)):
        PR.build(M, length=RACK_L, spacing=5.0, pipes=PIPES)
    rects.append((RACK_X - 1.0, RACK_X + RACK_L + 1.0, -2.0, 2.0))
    for k, t in enumerate(TANKS):
        with R.group(f"trap{k}", loc=tuple(t)):
            TK.build(M, r=2.4, h=7.0, insulated=True, ladder_angle=0.0 if k else 0.0)
        rects.append((t.x - 3.3, t.x + 3.3, t.y - 3.3, t.y + 3.3))
        dy = (-0.45, 0.45)[k]
        R.tube(f"drop{k}", [Vector((RACK_X + RACK_L + 0.6, dy, zp)), Vector((RACK_X + RACK_L + 1.2, dy, zp)), Vector((t.x - 2.0, t.y * 0.55, zp - 0.5)),
                            Vector((t.x - 2.0, t.y * 0.75, 1.62 + 7.0 * 0.8))], 0.22, M["blanket"], bend=0.6)
    with R.group("house", loc=tuple(HOUSE)):
        SBK.build(M, length=12.0, width=7.0, airlock="front", seed=53)
    rects.append((HOUSE.x - 6.5, HOUSE.x + 6.5, HOUSE.y - 4.0, HOUSE.y + 4.0))
    for k, (loc, rot) in enumerate((((-19.0, -14.0), 125.0), ((19.0, 15.0), -55.0))):
        with R.group(f"mast{k}", loc=(loc[0], loc[1], 0.0), rot=rot):
            LM.build(M, sides=(0, 1, 3))
        rects.append((loc[0] - 2.0, loc[0] + 2.0, loc[1] - 2.0, loc[1] + 2.0))
    return rects


VIEWS = {
    "day": ((36.0, -42.0, 13.0), (7.0, -2.0, 3.0), 26, False),
    "night": ((36.0, -42.0, 13.0), (7.0, -2.0, 3.0), 26, True),
    "skirt": ((6.5, -17.5, 1.6), (2.5, -11.0, 1.6), 28, False),
    "traps": ((36.0, -12.0, 4.0), (24.0, 0.0, 4.0), 26, False),
}


def main():
    a = scene.args()
    R.reset()
    M = palette.materials()
    R.world_black()
    rects = ice_miner(M)
    scene.stage(M, rects, extent=80.0, focus=(-30.0, 45.0, -45.0, 30.0), fine=0.15, coarse=0.8, rocks=3000,
                tracks=[((-2.0, -60.0), (-2.0, -28.0)), ((-2.0, -20.5), (0.0, -16.0))])
    scene.shoot(VIEWS, a)


if __name__ == "__main__":
    main()
