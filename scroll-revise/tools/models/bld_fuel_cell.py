"""Building 4, the Fuel Cell, assembled from components (docs/planet/17-buildings-by-component.md).

    <venv>/bin/python tools/models/bld_fuel_cell.py OUT_DIR [--quick] [--only day,night,close,...]

The stack house (a long service block, L4) with five stack housings standing in a row in front of it, each fed by
insulated hydrogen and oxygen drops from two headers on T-posts above the row. The headers join a pipe rack (L8)
from the tank pair (L9, insulated: hydrogen the larger). A coolant header behind the housings runs to a small
radiator wing (L14).

Plan: x east, y north; the housings' covers face -y.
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
import comp_fc_stack as FC  # noqa: E402
import comp_service_block as SBK  # noqa: E402
import comp_pipe_rack as PR  # noqa: E402
import comp_tank as TK  # noqa: E402
import comp_radiator_wing as RW  # noqa: E402

HOUSE = Vector((0.0, 6.0, 0.0))
HOUSE_W = 9.0
ROW_Y = -1.2
STACKS = [-8.0, -4.0, 0.0, 4.0, 8.0]
HZ = 4.75                     # header height
H2 = Vector((-28.0, -6.5, 0.0))
O2 = Vector((-27.0, 5.0, 0.0))
RACK = Vector((-21.5, -0.47, 0.0))
RAD = Vector((14.0, -4.5, 0.0))


def fuel_cell(M):
    rects = []
    with R.group("house", loc=tuple(HOUSE)):
        SBK.build(M, length=24.0, width=HOUSE_W, airlock="front", seed=23)
    rects.append((HOUSE.x - 12.5, HOUSE.x + 12.5, HOUSE.y - HOUSE_W / 2 - 0.5, HOUSE.y + HOUSE_W / 2 + 0.5))
    face = HOUSE.y - HOUSE_W / 2
    for k, x in enumerate(STACKS):
        with R.group(f"stack{k}", loc=(x, ROW_Y, 0.0)):
            FC.build(M, header_z=HZ, duct_y=face - ROW_Y)
    rects.append((STACKS[0] - 1.6, STACKS[-1] + 2.2, ROW_Y - 1.4, face))
    # hydrogen and oxygen headers on T-posts, from the rack's end along the row
    ys = (ROW_Y - 0.25, ROW_Y + 0.25)
    x0, x1 = RACK.x + 10.0, STACKS[-1] + 0.9
    for k, (y, r) in enumerate(zip(ys, (0.12, 0.1))):
        R.cyl(f"hdr{k}", Vector((x0 - 0.6, y, HZ)), Vector((x1, y, HZ)), r + 0.06, M["blanket"], verts=20)
        R.cyl(f"hcap{k}", Vector((x1, y, HZ)), Vector((x1 + 0.06, y, HZ)), r + 0.08, M["dark"], verts=20, bev=0.005)
        x = x0 + 0.4
        while x < x1:
            R.cyl(f"hb{k}{x:.1f}", Vector((x - 0.025, y, HZ)), Vector((x + 0.025, y, HZ)), r + 0.075, M["steel"], verts=20)
            x += 0.9
    for x in [STACKS[0] - 2.0] + [s + 2.0 for s in STACKS]:
        R.sweep(f"tp{x}", R.ibeam_section(0.2, 0.16, 0.016, 0.01), Vector((x, ROW_Y, 0.05)), Vector((x, ROW_Y, HZ - 0.25)), M["truss"], up=(1, 0, 0),
                bev=0.004, seg=1)
        R.box(f"tpa{x}", x - 0.08, x + 0.08, ROW_Y - 0.6, ROW_Y + 0.6, HZ - 0.33, HZ - 0.2, M["truss"], bev=0.005)
        R.box(f"tpb{x}", x - 0.22, x + 0.22, ROW_Y - 0.22, ROW_Y + 0.22, 0.0, 0.05, M["truss"], bev=0.005)
        R.box(f"tpp{x}", x - 0.35, x + 0.35, ROW_Y - 0.35, ROW_Y + 0.35, -0.2, 0.0, M["printed"], bev=0.01)
        for y in ys:
            R.box(f"tps{x}{y}", x - 0.1, x + 0.1, y - 0.04, y + 0.04, HZ - 0.2, HZ - 0.12, M["dark"], bev=0.003)
    # the rack from the tanks
    with R.group("rack", loc=tuple(RACK)):
        PR.build(M, length=10.0, spacing=5.0)
    rects.append((RACK.x - 1.0, RACK.x + 11.0, RACK.y - 2.0, RACK.y + 2.0))
    # the tank pair, and lines up to the rack
    with R.group("tank_h2", loc=tuple(H2)):
        TK.build(M, r=3.2, h=10.0, insulated=True, ladder_angle=150.0)
    with R.group("tank_o2", loc=tuple(O2)):
        TK.build(M, r=2.4, h=8.0, insulated=True, ladder_angle=200.0)
    rects += [(H2.x - 4.1, H2.x + 4.1, H2.y - 4.1, H2.y + 4.1), (O2.x - 3.3, O2.x + 3.3, O2.y - 3.3, O2.y + 3.3)]
    for k, (t, r, y) in enumerate(((H2, 3.2, RACK.y - 1.0), (O2, 2.4, RACK.y - 0.45))):
        side = Vector((1.0, (y - t.y) * 0.15, 0.0)).normalized()
        a = t + side * (r + 0.25) + Vector((0, 0, 1.4))
        R.tube(f"tl{k}", [a - side * 0.3, a + side * 0.6, Vector((a.x + 0.9, y, 1.4)), Vector((RACK.x - 0.9, y, 1.4)),
                          Vector((RACK.x - 0.9, y, HZ - 0.08)), Vector((RACK.x - 0.5, y, HZ - 0.08))], 0.16 if k == 0 else 0.13, M["blanket"], bend=0.4)
        R.box(f"tls{k}", RACK.x - 1.05, RACK.x - 0.75, y - 0.15, y + 0.15, 0.0, 1.2, M["truss"], bev=0.004)
    # coolant header behind the housings, to the radiator
    yc = (ROW_Y + FC.D / 2 + face) / 2
    for j, z in enumerate((0.25, 0.45)):
        R.tube(f"ch{j}", [Vector((STACKS[0] - 1.2, yc + j * 0.18, z)), Vector((RAD.x - 1.0, yc + j * 0.18, z)), Vector((RAD.x - 0.6 - j * 0.25, RAD.y - 1.2, 0.35)),
                          Vector((RAD.x - 0.35 - j * 0.25, RAD.y - 1.2, 0.35))], 0.07, M["blanket"], bend=0.5)
        for x in STACKS:
            a = Vector((x + FC.W / 2 + 0.75, ROW_Y + 0.2 - j * 0.4, 0.15 + j * 0.12))
            R.tube(f"cs{j}{x}", [a, a + Vector((0.2, 0, 0)), Vector((a.x + 0.2, yc + j * 0.18, z))], 0.05, M["blanket"], bend=0.12)
    with R.group("radiator", loc=tuple(RAD)):
        RW.build(M, panels=2, feed=True)
    rects.append((RAD.x - 1.0, RAD.x + RW.length(2) + 0.5, RAD.y - 1.5, RAD.y + 2.0))
    return rects


VIEWS = {
    "day": ((26.0, -28.0, 8.0), (-4.0, 0.0, 3.0), 26, False),
    "night": ((26.0, -28.0, 8.0), (-4.0, 0.0, 3.0), 26, True),
    "close": ((4.5, -7.0, 2.4), (0.0, -1.2, 2.4), 28, False),
    "tanks": ((-10.0, -24.0, 4.0), (-24.0, 0.0, 5.0), 28, False),
}


def main():
    a = scene.args()
    R.reset()
    M = palette.materials()
    R.world_black()
    rects = fuel_cell(M)
    scene.stage(M, rects, extent=70.0, focus=(-40.0, 35.0, -35.0, 20.0), fine=0.15, coarse=0.8, rocks=2500,
                tracks=[((-45.0, -14.0), (40.0, -10.0))])
    scene.shoot(VIEWS, a)


if __name__ == "__main__":
    main()
