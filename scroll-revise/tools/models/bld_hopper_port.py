"""Building 16, the Hopper Port, assembled from components (docs/planet/17-buildings-by-component.md).

    <venv>/bin/python tools/models/bld_hopper_port.py OUT_DIR [--quick] [--only day,night,crane,...]

The landing strip (from the Outpost Hub: apron, markings, edge lights, blast wall L16 and lamp masts) with a cargo
hopper on it instead of the lander; beside the apron a jib crane swinging a container toward it and a stack of
containers waiting; a control block (L4).

Plan: x east, y north; the strip's hub side is +y.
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
import comp_landing_strip as LS  # noqa: E402
import comp_hopper as HP  # noqa: E402
import comp_jib_crane as JC  # noqa: E402
import comp_cargo_container as CC  # noqa: E402
import comp_service_block as SBK  # noqa: E402


def port(M):
    rects = []
    with R.group("strip"):
        LS.build(M, nx=5, ny=4, rocket=False)
    rects.append(LS.FOOT(nx=5, ny=4))
    with R.group("hopper", loc=(-1.5, -1.0, LS.TOP), rot=15.0):
        HP.build(M)
    L, W = LS.size(5, 4)
    cx, cy = -L / 2 - 4.5, -3.0
    with R.group("crane", loc=(cx, cy, 0.0)):
        JC.build(M, slew=20.0, hook_r=7.5, hook_z=3.4)
    rects.append((cx - 2.0, cx + 2.0, cy - 2.0, cy + 2.0))
    with R.group("swung", loc=(cx + 7.5 * 0.94, cy + 7.5 * 0.34, 1.35)):
        CC.build(M)
    R.box("yard", cx - 11.0, cx - 2.5, cy - 9.0, cy + 6.0, -0.3, 0.1, M["sinter"], bev=0.03)
    for k, (x, y, z, r) in enumerate(((cx - 5.0, cy - 6.0, 0.1, 0.0), (cx - 5.0, cy - 3.6, 0.1, 0.0), (cx - 5.0, cy - 4.8, 2.1, 0.0),
                                      (cx - 8.5, cy - 6.0, 0.1, 90.0), (cx - 8.5, cy + 3.0, 0.1, 10.0))):
        with R.group(f"cont{k}", loc=(x, y, z), rot=r):
            CC.build(M)
    rects.append((cx - 11.5, cx - 2.0, cy - 9.5, cy + 6.5))
    with R.group("control", loc=(cx - 6.0, W / 2 + 8.0, 0.0)):
        SBK.build(M, length=10.0, width=7.0, airlock="front", seed=111)
    rects.append((cx - 11.5, cx - 0.5, W / 2 + 4.0, W / 2 + 12.0))
    return rects


VIEWS = {
    "day": ((30.0, -34.0, 12.0), (-6.0, 1.0, 3.0), 26, False),
    "night": ((30.0, -34.0, 12.0), (-6.0, 1.0, 3.0), 26, True),
    "crane": ((-8.0, -22.0, 4.0), (-17.0, -2.0, 4.0), 26, False),
    "hopper": ((9.0, -12.0, 2.5), (-1.5, -1.0, 3.6), 26, False),
}


def main():
    a = scene.args()
    R.reset()
    M = palette.materials()
    R.world_black()
    rects = port(M)
    scene.stage(M, rects, extent=80.0, focus=(-40.0, 30.0, -30.0, 30.0), fine=0.15, coarse=0.8, rocks=2500,
                tracks=[((-60.0, -14.0), (40.0, -16.0)), ((-25.0, -14.0), (-22.0, -8.0))])
    scene.shoot(VIEWS, a)


if __name__ == "__main__":
    main()
