"""Building 17, the Mass Driver, assembled from components (docs/planet/17-buildings-by-component.md).

    <venv>/bin/python tools/models/bld_mass_driver.py OUT_DIR [--quick] [--only day,night,coils,...]

The capsule loader at the foot; from its lit portal the track climbs a gentle slope east: a box girder on pylons,
guide rails through a long run of ring coils, a cable tray along the girder fed by power buildings (L4) beside
the track, with their radiator wings (L14). At the far end the track ends in a muzzle frame.

Plan: x east, y north. This is the first stage of the great project; later stages lengthen the track.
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
import fittings as F  # noqa: E402
import comp_coil_segment as CS  # noqa: E402
import comp_track_pylon as TP  # noqa: E402
import comp_capsule_loader as CL  # noqa: E402
import comp_service_block as SBK  # noqa: E402
import comp_radiator_wing as RW  # noqa: E402
import comp_cable_run as CR  # noqa: E402

TRACK_Z = 3.2
SLOPE = math.radians(3.0)
LEN = 110.0
PITCH = 1.6


def gz(x):
    return TRACK_Z + x * math.tan(SLOPE)


def frame_at(x, dz=0.0):
    u = Vector((math.cos(SLOPE), 0, math.sin(SLOPE)))
    n = Vector((-math.sin(SLOPE), 0, math.cos(SLOPE)))
    return R.frame_matrix(Vector((x, 0.0, gz(x) + dz)), u, Vector((0, 1, 0)), n)


def driver(M):
    rects = []
    with R.group("loader"):
        CL.build(M, track_z=TRACK_Z)
    rects.append(CL.FOOT())
    u = Vector((math.cos(SLOPE), 0, math.sin(SLOPE)))
    a = Vector((0.4, 0.0, gz(0.4)))
    b = Vector((LEN, 0.0, gz(LEN)))
    gt = -CS.RO - 0.2           # girder top relative to the guideway
    # girder, rails, tray along the slope
    with R.group("girder", matrix=frame_at(0.0)):
        L = LEN / math.cos(SLOPE)
        R.box("gird", 0.4, L, -0.85, 0.85, gt - 0.95, gt, M["truss"], bev=0.02)
        for i in range(int(L / 3.0)):
            x = 1.0 + i * 3.0
            for sy in (-1, 1):
                a_, b_ = sorted((sy * 0.85, sy * 0.88))
                R.box(f"gst{i}{sy}", x - 0.05, x + 0.05, a_, b_, gt - 0.9, gt - 0.05, M["dark"], bev=0.0)
        for sy in (-1, 1):
            R.box(f"rail{sy}", 0.4, L, sy * 0.35 - 0.06, sy * 0.35 + 0.06, -CS.RI + 0.05, -CS.RI + 0.2, M["galv"], bev=0.01)
            R.box(f"rsup{sy}", 0.4, L, sy * 0.35 - 0.04, sy * 0.35 + 0.04, gt, -CS.RI + 0.05, M["truss"], bev=0.0)
        R.box("tray", 0.4, L, CS.RO + 0.4, CS.RO + 0.75, -1.3, -1.2, M["truss"], bev=0.004)
        R.box("trayl", 0.4, L, CS.RO + 0.4, CS.RO + 0.42, -1.3, -1.12, M["truss"], bev=0.0)
        for i in range(int(L / 2.0)):
            x = 1.0 + i * 2.0
            R.box(f"trb{i}", x - 0.03, x + 0.03, 0.85, CS.RO + 0.75, -1.32, -1.26, M["truss"], bev=0.0)
        n = 0
        x = 1.5
        while x < L - 0.5:
            with R.group(f"c{n}", loc=(x, 0.0, 0.0)):
                CS.build(M, n=n)
            n += 1
            x += PITCH
        R.box("muzzle", L - 0.2, L + 0.6, -2.0, 2.0, gt - 1.0, CS.RO + 0.6, M["pier"], bev=0.04)
        R.box("muzzleo", L + 0.6, L + 0.62, -1.0, 1.0, -0.9, 0.9, M["black"], bev=0.0)
        F.beacon("mbc", (L + 0.2, 0.0, CS.RO + 0.6), M, size=1.8)
    # pylons
    for k in range(1, int(LEN / 12.0) + 1):
        x = k * 12.0
        top = gz(x) + gt - 0.95
        with R.group(f"pylon{k}", loc=(x, 0.0, 0.0)):
            TP.build(M, top=top)
        rects.append((x - 1.6, x + 1.6, -3.0, 3.0))
    # power buildings and radiators, cables to the tray
    for k, x in enumerate((30.0, 70.0)):
        with R.group(f"power{k}", loc=(x, -16.0, 0.0)):
            SBK.build(M, length=14.0, width=8.0, airlock="front", seed=121 + k)
        rects.append((x - 7.5, x + 7.5, -20.5, -11.5))
        with R.group(f"rad{k}", loc=(x - 6.0, -28.0, 0.0)):
            RW.build(M, panels=4, pw=2.4, ph=4.0)
        rects.append((x - 7.0, x + 6.0, -30.0, -25.5))
        with R.group(f"run{k}", loc=(0, 0, 0)):
            CR.build(M, pts=[(x, -11.5), (x, -3.5)], name=f"r{k}")
        R.tube(f"rise{k}", [Vector((x, -3.0, 0.4)), Vector((x, -2.6, gz(x) - 1.3)), Vector((x, CS.RO + 0.55, gz(x) - 1.25))], 0.07, M["rubber"], bend=0.4)
    return rects


VIEWS = {
    "day": ((64.0, -62.0, 16.0), (40.0, 0.0, 4.0), 26, False),
    "night": ((64.0, -62.0, 16.0), (40.0, 0.0, 4.0), 26, True),
    "coils": ((15.0, -7.5, 5.5), (7.0, 0.0, 4.2), 26, False),
    "loader": ((10.0, -30.0, 7.0), (-12.0, -6.0, 3.0), 26, False),
    "track": ((92.0, 26.0, 13.0), (48.0, 0.0, 5.5), 26, False),
}


def main():
    a = scene.args()
    R.reset()
    M = palette.materials()
    R.world_black()
    rects = driver(M)
    scene.stage(M, rects, extent=120.0, focus=(-35.0, 120.0, -40.0, 20.0), fine=0.18, coarse=0.9, rocks=3000,
                tracks=[((-60.0, -8.0), (120.0, -8.0))])
    scene.shoot(VIEWS, a)


if __name__ == "__main__":
    main()
