"""Building 12, the Assembler, assembled from components (docs/planet/17-buildings-by-component.md).

    <venv>/bin/python tools/models/bld_assembler.py OUT_DIR [--quick] [--only day,night,yard,...]

The assembly hangar, its vehicle door (L6, lit) facing west onto a printed apron; south of it the laydown yard
under a gantry crane on two rails (L19), with a robot arm on its pedestal and parts waiting: a tank shell section
in cradles, a stack of panels, crates; a control block (L4) at the east end; lamp masts (L7).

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
import comp_hangar as HG  # noqa: E402
import comp_rail_track as RTK  # noqa: E402
import comp_goliath_crane as GC  # noqa: E402
import comp_robot_arm as RA  # noqa: E402
import comp_service_block as SBK  # noqa: E402
import comp_lamp_mast as LM  # noqa: E402

HL = 36.0
SPAN = 18.0
YARD_Y = -HG.W / 2 - 5.0 - SPAN / 2       # centre line of the yard


def assembler(M):
    rects = []
    with R.group("hangar"):
        HG.build(M, length=HL)
    rects.append(HG.FOOT(length=HL))
    R.box("apron", -HL / 2 - 14.0, -HL / 2 - 0.5, -8.0, 8.0, -0.3, 0.12, M["sinter"], bev=0.03)
    for sy in (-1, 1):
        with R.group(f"rail{sy}", loc=(-22.0, YARD_Y + sy * SPAN / 2, 0.0)):
            RTK.build(M, length=44.0, conductor=sy)
        rects.append((-23.0, 23.0, YARD_Y + sy * SPAN / 2 - 1.3, YARD_Y + sy * SPAN / 2 + 1.3))
    with R.group("crane", loc=(3.0, YARD_Y, 0.0)):
        GC.build(M, span=SPAN, hook=1.5, hook_z=3.6)
    # parts in the yard
    y = YARD_Y
    for x in (-1.0, 3.0):
        R.extrude(f"cradle{x}", [(-1.6, 0.0), (1.6, 0.0), (1.6, 0.6), (1.0, 1.1), (-1.0, 1.1), (-1.6, 0.6)], x - 0.25, x + 0.25, M["truss"], bev=0.01) \
            .location = (0, y + 4.0, 0)
    R.cyl("shellsec", Vector((-2.4, y + 4.0, 2.25)), Vector((4.4, y + 4.0, 2.25)), 1.9, M["tank"], verts=48)
    R.cyl("shellsec_in", Vector((-2.45, y + 4.0, 2.25)), Vector((4.45, y + 4.0, 2.25)), 1.82, M["dark"], verts=48)
    for x in (-2.4, 4.4):
        R.cyl(f"ssring{x}", Vector((x - 0.06, y + 4.0, 2.25)), Vector((x + 0.06, y + 4.0, 2.25)), 1.98, M["truss"], verts=48)
    for k in range(6):
        R.box(f"panel{k}", 6.0, 10.0, y - 6.0, y - 3.6, 0.15 + k * 0.14, 0.27 + k * 0.14, M["armour"], bev=0.01)
    for (x, yy, h) in ((12.0, y + 2.0, 1.4), (13.6, y + 2.0, 1.4), (12.8, y + 2.0, 2.8), (12.0, y - 2.5, 1.2)):
        R.rbox(f"crate{x}{yy:.0f}{h}", x - 0.75, x + 0.75, yy - 0.75, yy + 0.75, h - 1.4 if h > 1.4 else 0.0, h, M["armour"], radius=0.04, seg=3)
    R.box("yardpad", -20.0, 20.0, YARD_Y - SPAN / 2 + 1.5, YARD_Y + SPAN / 2 - 1.5, -0.3, 0.1, M["sinter"], bev=0.03)
    with R.group("arm", loc=(-10.0, YARD_Y + 1.0, 0.1)):
        RA.build(M, turn=-15.0)
    with R.group("control", loc=(HL / 2 + 8.0, 4.0, 0.0)):
        SBK.build(M, length=10.0, width=7.0, airlock="front", seed=91)
    rects.append((HL / 2 + 2.5, HL / 2 + 13.5, 0.0, 8.0))
    for k, (loc, rot) in enumerate((((-HL / 2 - 12.0, -10.0), 100.0), ((24.0, YARD_Y - 12.0), -140.0))):
        with R.group(f"mast{k}", loc=(loc[0], loc[1], 0.0), rot=rot):
            LM.build(M)
        rects.append((loc[0] - 2.0, loc[0] + 2.0, loc[1] - 2.0, loc[1] + 2.0))
    rects.append((-HL / 2 - 14.5, -HL / 2, -8.5, 8.5))
    rects.append((-20.5, 20.5, YARD_Y - SPAN / 2, YARD_Y + SPAN / 2))
    return rects


VIEWS = {
    "day": ((-48.0, -66.0, 22.0), (-2.0, -12.0, 5.0), 26, False),
    "night": ((-48.0, -66.0, 22.0), (-2.0, -12.0, 5.0), 26, True),
    "door": ((-HL / 2 - 20.0, -10.0, 3.5), (-HL / 2, 0.0, 5.0), 26, False),
    "yard": ((-6.0, YARD_Y - 16.0, 4.0), (2.0, YARD_Y + 2.0, 4.0), 26, False),
}


def main():
    a = scene.args()
    R.reset()
    M = palette.materials()
    R.world_black()
    rects = assembler(M)
    scene.stage(M, rects, extent=90.0, focus=(-45.0, 40.0, -50.0, 25.0), fine=0.15, coarse=0.8, rocks=2500,
                tracks=[((-70.0, 0.0), (-HL / 2 - 14.0, 0.0)), ((-HL / 2 - 10.0, -4.0), (-20.0, YARD_Y))])
    scene.shoot(VIEWS, a)


if __name__ == "__main__":
    main()
