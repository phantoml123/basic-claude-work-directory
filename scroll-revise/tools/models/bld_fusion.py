"""Building 6, the Fusion Reactor, assembled from components (docs/planet/17-buildings-by-component.md).

    <venv>/bin/python tools/models/bld_fusion.py OUT_DIR [--quick] [--only day,night,door,...]

The torus hall, with a berm (L15) round its north-western half; a pipe rack (L8) east to the power block (a long
L4) and on south to three rows of radiator wings (L14); lamp masts (L7) at two corners.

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
import comp_torus_hall as TH  # noqa: E402
import comp_berm as BM  # noqa: E402
import comp_service_block as SBK  # noqa: E402
import comp_pipe_rack as PR  # noqa: E402
import comp_radiator_wing as RW  # noqa: E402
import comp_lamp_mast as LM  # noqa: E402

BLOCK = Vector((35.0, -4.0, 0.0))
RADS = (Vector((27.0, -24.0, 0.0)), Vector((27.0, -31.0, 0.0)), Vector((27.0, -38.0, 0.0)))


def fusion(M):
    rects = []
    with R.group("hall"):
        TH.build(M)
    rects.append(TH.FOOT())
    with R.group("berm", rot=-22.5):
        BM.build(M, r=21.5, h=4.2, width=7.0, openings=(5, 6, 7, 0))
    rects.append((-30.0, 30.0, -10.0, 30.0))
    with R.group("block", loc=tuple(BLOCK)):
        SBK.build(M, length=20.0, width=9.0, airlock="front", seed=41)
    rects.append((BLOCK.x - 10.5, BLOCK.x + 10.5, BLOCK.y - 5.0, BLOCK.y + 5.0))
    with R.group("rack_e", loc=(18.2, -3.0, 0.0)):
        PR.build(M, length=6.6, spacing=3.3, ends=False)
    rects.append((17.5, 25.5, -5.0, -1.0))
    with R.group("rack_s", loc=(29.0, -9.0, 0.0), rot=-90.0):
        PR.build(M, length=13.0, spacing=4.3)
    rects.append((27.0, 31.0, -23.0, -8.5))
    for k, w in enumerate(RADS):
        with R.group(f"rad{k}", loc=tuple(w)):
            RW.build(M, panels=6, pw=2.4, ph=5.0, z0=1.2)
        rects.append((w.x - 1.0, w.x + RW.length(6, 2.4) + 0.5, w.y - 1.5, w.y + 2.0))
    for k, (loc, rot) in enumerate((((-24.0, -22.0), 150.0), ((22.0, 20.0), 230.0))):
        with R.group(f"mast{k}", loc=(loc[0], loc[1], 0.0), rot=rot):
            LM.build(M)
        rects.append((loc[0] - 2.0, loc[0] + 2.0, loc[1] - 2.0, loc[1] + 2.0))
    return rects


VIEWS = {
    "day": ((62.0, -66.0, 24.0), (10.0, -8.0, 4.0), 26, False),
    "night": ((62.0, -66.0, 24.0), (10.0, -8.0, 4.0), 26, True),
    "door": ((7.0, -27.0, 2.6), (2.5, -16.5, 3.2), 28, False),
    "rads": ((54.0, -44.0, 4.0), (34.0, -28.0, 3.5), 26, False),
}


def main():
    a = scene.args()
    R.reset()
    M = palette.materials()
    R.world_black()
    rects = fusion(M)
    scene.stage(M, rects, extent=100.0, focus=(-35.0, 60.0, -55.0, 35.0), fine=0.15, coarse=0.8, rocks=3000,
                tracks=[((3.5, -19.5), (10.0, -60.0))])
    scene.shoot(VIEWS, a)


if __name__ == "__main__":
    main()
