"""Building 2, the Solar Array, assembled from components (docs/planet/17-buildings-by-component.md).

    <venv>/bin/python tools/models/bld_solar_array.py OUT_DIR [--quick] [--only day,night,close,...]

Two trackers in a row across the Sun's direction, so neither shades the other. Each is a slewing base turning a
lattice mast that holds a panel wing up to the low Sun. Cable runs (L17) from each base meet at a combiner box,
and one run leaves toward the nearest building.

Plan: x east, y north. The scene's Sun shines from azimuth SUN_AZ (degrees from +x toward +y).
"""
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import bpy  # noqa: E402,F401
from mathutils import Vector  # noqa: E402

import real as R  # noqa: E402
import palette  # noqa: E402
import scene  # noqa: E402
import comp_slew_base as SB  # noqa: E402
import comp_solar_mast as SM  # noqa: E402
import comp_panel_wing as PW  # noqa: E402
import comp_cable_run as CR  # noqa: E402

SUN_AZ = -35.0
MAST_H = 7.2
SPACING = 22.0


def tracker(M, name, at, face):
    """A tracker at plan point `at`, its panels facing azimuth `face`."""
    rot = face + 90.0
    with R.group(f"{name}_base", loc=(at[0], at[1], 0.0)):
        SB.build(M, turn=rot)
    with R.group(f"{name}_mast", loc=(at[0], at[1], SB.Z_TOP + 0.05), rot=rot):
        SM.build(M, height=MAST_H)
    with R.group(f"{name}_wing", loc=(at[0], at[1], SB.Z_TOP + 0.05 + MAST_H + SM.TUBE_Z), rot=rot):
        PW.build(M)
    jb = Vector((at[0], at[1], 0.0)) + Vector((math.cos(math.radians(55.0)), math.sin(math.radians(55.0)), 0.0)) * 3.05
    return (at[0] - 3.2, at[0] + 3.4, at[1] - 3.2, at[1] + 3.2), jb


def array(M):
    across = math.radians(SUN_AZ + 90.0)
    u = Vector((math.cos(across), math.sin(across), 0.0))
    rects, boxes = [], []
    for k, sg in enumerate((-1, 1)):
        p = u * (sg * SPACING / 2)
        rect, jb = tracker(M, f"tr{k}", (p.x, p.y), SUN_AZ)
        rects.append(rect)
        boxes.append(jb)
    # combiner box behind the row, cable runs to it, and one run away
    back = Vector((math.cos(math.radians(SUN_AZ + 180.0)), math.sin(math.radians(SUN_AZ + 180.0)), 0.0))
    cb = back * 9.0
    with R.group("combiner", loc=(cb.x, cb.y, 0.0), rot=SUN_AZ + 90.0):
        combiner(M)
    rects.append((cb.x - 1.5, cb.x + 1.5, cb.y - 1.5, cb.y + 1.5))
    for k, jb in enumerate(boxes):
        turn = jb + back * 4.5
        end = cb + u * ((k * 2 - 1) * 0.9)
        with R.group(f"run{k}"):
            CR.build(M, pts=[(jb.x, jb.y), (turn.x, turn.y), (end.x, end.y)], name=f"r{k}", ends=(True, False))
    out = cb + back * 26.0
    with R.group("run_out"):
        CR.build(M, pts=[(cb.x + back.x * 0.9, cb.y + back.y * 0.9), (out.x, out.y)], name="ro", ends=(True, False))
    return rects


def combiner(M):
    """A combiner box: a cabinet on a printed pad under a sunshade, with a status light and a vent."""
    R.box("cpad", -1.1, 1.1, -0.8, 0.8, -0.2, 0.18, M["printed"], bev=0.02)
    R.rbox("cab", -0.75, 0.75, -0.35, 0.35, 0.18, 1.6, M["dark"], radius=0.03, seg=3)
    for x0, x1 in ((-0.72, -0.02), (0.02, 0.72)):
        R.rbox(f"cd{x0}", x0, x1, -0.362, -0.35, 0.24, 1.54, M["dark"], radius=0.006, seg=2)
        R.box(f"ch{x0}", (x0 + x1) / 2 + (0.28 if x0 < 0 else -0.28) - 0.012, (x0 + x1) / 2 + (0.28 if x0 < 0 else -0.28) + 0.012, -0.39, -0.362,
              0.8, 0.98, M["steel"], bev=0.004)
    for k in range(6):
        z = 0.4 + k * 0.035
        R.box(f"cv{k}", -0.6, -0.15, -0.366, -0.362, z, z + 0.012, M["black"], bev=0.0)
    R.cyl("cst", (0.55, -0.362, 1.45), (0.55, -0.37, 1.45), 0.012, M["status"], verts=10)
    for sx in (-0.9, 0.9):
        R.box(f"sp{sx}", sx - 0.04, sx + 0.04, 0.3, 0.38, 0.18, 1.95, M["truss"], bev=0.005)
    R.box("shade", -1.05, 1.05, -0.6, 0.5, 1.95, 2.0, M["truss"], bev=0.006)


VIEWS = {
    "day": ((34.0, -44.0, 6.5), (0.0, 0.0, 8.5), 26, False),
    "night": ((34.0, -44.0, 6.5), (0.0, 0.0, 8.5), 26, True),
    "close": ((2.5, -16.5, 2.2), (-6.0, -8.0, 4.0), 26, False),
    "high": ((40.0, 22.0, 26.0), (0.0, 0.0, 6.0), 26, False),
}


def main():
    a = scene.args()
    R.reset()
    M = palette.materials()
    R.world_black()
    rects = array(M)
    scene.stage(M, rects, extent=80.0, focus=(-40.0, 45.0, -55.0, 40.0), fine=0.15, coarse=0.8, rocks=3000)
    scene.shoot(VIEWS, a)


if __name__ == "__main__":
    main()
