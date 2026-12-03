"""Building 1, the Outpost Hub, assembled from components (docs/planet/17-buildings-by-component.md).

    <venv>/bin/python tools/models/bld_outpost_hub.py OUT_DIR [--quick] [--only day,night,close,...]

The main wing: eight wall bays (L1) along each long side, a wing end (L2) at each end, the roof kit (L3) on top.
Behind its west half the tower; behind its east half the small process plant (a service block, L4, with two
process columns, L11, and a pipe rack, L8, to the wing); a rack east from the columns to the tank group (three
L9). To the south-east the landing strip, its blast wall facing the hub, with the LT-4 on it. Lamp masts (L7)
light the wing's front.

Plan: x east, y north; the wing is centred on the origin with its front face toward -y.
"""
import math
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
import comp_tower  # noqa: E402
import comp_service_block  # noqa: E402
import comp_column  # noqa: E402
import comp_pipe_rack  # noqa: E402
import comp_tank  # noqa: E402
import comp_lamp_mast  # noqa: E402
import comp_landing_strip  # noqa: E402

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


def footprint(foot, loc, rot):
    """A component's footprint (x0, x1, y0, y1) placed at loc, turned rot degrees: its bounding rectangle."""
    x0, x1, y0, y1 = foot
    c, s = math.cos(math.radians(rot)), math.sin(math.radians(rot))
    pts = [(loc[0] + x * c - y * s, loc[1] + x * s + y * c) for x in (x0, x1) for y in (y0, y1)]
    return (min(p[0] for p in pts), max(p[0] for p in pts), min(p[1] for p in pts), max(p[1] for p in pts))


def place(rects, name, mod, loc, rot=0.0, **opts):
    with R.group(name, loc=(loc[0], loc[1], 0.0), rot=rot):
        mod.build(M_, **opts)
    foot = mod.FOOT(**opts) if callable(mod.FOOT) else mod.FOOT
    rects.append(footprint(foot, loc, rot))


M_ = None
STRIP = (36.0, -48.0)       # the landing strip's touchdown point


def hub(M):
    global M_
    M_ = M
    rects = wing(M)
    place(rects, "tower", comp_tower, (-11.0, 21.0))
    place(rects, "plant", comp_service_block, (11.0, 22.0), airlock="front", seed=11)
    place(rects, "column_a", comp_column, (24.0, 18.5), h=18.0, turn=200.0)
    place(rects, "column_b", comp_column, (24.5, 25.0), r=0.75, h=14.0, turn=40.0)
    place(rects, "rack_wing", comp_pipe_rack, (14.0, 9.2), rot=90.0, length=7.0, spacing=3.5, ends=False)
    place(rects, "rack_tanks", comp_pipe_rack, (27.0, 21.8), length=18.0)
    place(rects, "tank_a", comp_tank, (50.0, 16.5), ladder_angle=200.0)
    place(rects, "tank_b", comp_tank, (50.5, 26.0), insulated=True, ladder_angle=160.0)
    place(rects, "tank_c", comp_tank, (57.5, 21.0), r=2.4, h=7.0, ladder_angle=10.0)
    place(rects, "mast_w", comp_lamp_mast, (-35.0, -15.5), rot=200.0)
    place(rects, "mast_e", comp_lamp_mast, (33.0, -15.0), rot=160.0)
    place(rects, "strip", comp_landing_strip, STRIP)
    return rects


VIEWS = {
    "day": ((58.0, -122.0, 34.0), (12.0, -10.0, 5.0), 30, False),
    "night": ((58.0, -122.0, 34.0), (12.0, -10.0, 5.0), 30, True),
    "close": ((30.0, -22.0, 2.2), (18.0, -9.0, 5.0), 28, False),
    "strip": ((66.0, -72.0, 3.5), (30.0, -30.0, 8.0), 26, False),
    "west": ((-62.0, -48.0, 6.0), (-6.0, 6.0, 10.0), 28, False),
}


def main():
    a = scene.args()
    R.reset()
    M = palette.materials()
    R.world_black()
    rects = hub(M)
    tracks = [((29.5, -7.0), (62.0, -24.0)), ((62.0, -24.0), (62.0, -50.0)), ((62.0, -50.0), (55.0, -48.6)),
              ((-62.0, -25.0), (29.5, -7.0)), ((62.0, -24.0), (60.0, 12.0))]
    scene.stage(M, rects, extent=120.0, focus=(-45.0, 66.0, -64.0, 34.0), fine=0.15, coarse=0.8, rocks=5000, tracks=tracks)
    scene.shoot(VIEWS, a)


if __name__ == "__main__":
    main()
