"""L5, airlock and stairs (docs/planet/17-buildings-by-component.md).

A personnel airlock standing out of a wall: a chamfered vestibule on two posts over the skirt, a sliding door pair
in a dark frame with narrow frosted lights, a lamp and a status strip over it, a control box beside it; a grating
landing in front with railings, and a steel stair down to a sintered pad.

Local frame: the wall face is y = 0, outward is -y, the door is centred on x = 0, the floor at z = fl.
"""
import math

from mathutils import Vector

import real as R
import fittings as F

FOOT = (-2.0, 5.0, -3.3, 0.5)
VIEWS = {
    "day": ((6.5, -8.0, 1.7), (0.4, -1.2, 1.9), 30, False),
    "night": ((6.5, -8.0, 1.7), (0.4, -1.2, 1.9), 30, True),
    "door": ((1.6, -4.6, 2.6), (0.0, -1.6, 2.6), 32, False),
}


def build(M, fl=1.6, stair=True):
    hw, dep, ht = 1.3, 1.7, 3.0           # vestibule half-width, depth, height
    c = 0.16
    pts = []
    for (x, y) in ((-hw, 0.1), (hw, 0.1), (-hw, -dep + c), (hw, -dep + c), (-hw + c, -dep), (hw - c, -dep)):
        pts += [(x, y, fl - 0.05), (x, y, fl + ht - (0.25 if y < -dep + 0.2 else 0.0))]
    pts += [(x, -dep + 0.3, fl + ht) for x in (-hw + 0.05, hw - 0.05)]
    v = R.hull("vestibule", pts, M["pier"], bev=0.02, seg=3)
    # the door opening, cut through the front
    dw, dh = 0.55, 2.15
    R.cutter("door_cut", "opening", [(x, y, z) for x in (-dw, dw) for y in (-dep - 0.3, -dep + 0.2) for z in (fl + 0.05, fl + dh)])
    # a shallow flush panel line round the door, and a vent recess on the side
    for nm, q in (("l", (-dw - 0.2, -dw - 0.18)), ("r", (dw + 0.18, dw + 0.2))):
        R.cutter("door_cut", f"seam{nm}", [(x, y, z) for x in q for y in (-dep - 0.1, -dep + 0.012) for z in (fl, fl + dh + 0.2)])
    R.cutter("door_cut", "seamt", [(x, y, z) for x in (-dw - 0.2, dw + 0.2) for y in (-dep - 0.1, -dep + 0.012)
                                   for z in (fl + dh + 0.18, fl + dh + 0.2)])
    R.cutter("door_cut", "ventcut", [(x, y, z) for x in (hw - 0.1, hw + 0.2) for y in (-1.3, -0.5) for z in (fl + 1.8, fl + 2.3)])
    R.cut(v, "door_cut")
    # door frame lining the opening
    y0, y1 = -dep - 0.005, -dep + 0.2
    for nm, q in (("l", (-dw, -dw + 0.07, fl + 0.05, fl + dh)), ("r", (dw - 0.07, dw, fl + 0.05, fl + dh)),
                  ("t", (-dw, dw, fl + dh - 0.07, fl + dh)), ("b", (-dw, dw, fl + 0.05, fl + 0.09))):
        R.box(f"frame{nm}", q[0], q[1], y0, y1, q[2], q[3], M["dark"], bev=0.006)
    # the sliding leaves, meeting in the middle, each with a narrow frosted light
    for s in (-1, 1):
        xa, xb = sorted((s * 0.004, s * (dw - 0.07)))
        leaf = R.box(f"leaf{s}", xa, xb, -dep + 0.1, -dep + 0.14, fl + 0.09, fl + dh - 0.07, M["skirt"], bev=0.008)
        R.cutter(f"leaf{s}_cut", "win", [(x, y, z) for x in (s * 0.17, s * 0.29) for y in (-dep, -dep + 0.2) for z in (fl + 1.15, fl + 1.95)])
        R.cut(leaf, f"leaf{s}_cut")
        R.box(f"lfrost{s}", min(s * 0.17, s * 0.29), max(s * 0.17, s * 0.29), -dep + 0.118, -dep + 0.122, fl + 1.15, fl + 1.95,
              M["frost"], bev=0)
        R.box(f"lglow{s}", min(s * 0.14, s * 0.32), max(s * 0.14, s * 0.32), -dep + 0.17, -dep + 0.175, fl + 1.1, fl + 2.0,
              M["backlight"], bev=0)
        # a recessed pull and a kick plate
        R.box(f"lpull{s}", min(s * 0.05, s * 0.08), max(s * 0.05, s * 0.08), -dep + 0.085, -dep + 0.1, fl + 0.9, fl + 1.3,
              M["dark"], bev=0.004)
        R.box(f"lkick{s}", xa + 0.02, xb - 0.02, -dep + 0.088, -dep + 0.1, fl + 0.12, fl + 0.4, M["fins_hs"], bev=0.003)
    R.box("sealglow", -dw + 0.07, dw - 0.07, -dep + 0.13, -dep + 0.16, fl + dh - 0.075, fl + dh - 0.07, M["strip"], bev=0)
    # lamp hood over the door, with its light
    R.rbox("lamp", -0.35, 0.35, -dep - 0.22, -dep + 0.01, fl + dh + 0.32, fl + dh + 0.47, M["dark"], radius=0.03, seg=3)
    R.box("lampled", -0.3, 0.3, -dep - 0.2, -dep - 0.06, fl + dh + 0.305, fl + dh + 0.32, M["led"], bev=0)
    R.spot("doorlight", (0, -dep - 0.15, fl + dh + 0.28), (0, -0.55, -1), 320, size_deg=130, blend=0.8, radius=0.08)
    # status strips either side of the door, and the control box
    for s in (-1, 1):
        R.box(f"stat{s}", s * (dw + 0.27) - 0.012, s * (dw + 0.27) + 0.012, -dep - 0.012, -dep + 0.01, fl + 0.4, fl + 1.9,
              M["strip"], bev=0.003)
    F.junction_box("ctrl", dw + 0.38, dw + 0.66, fl + 1.05, fl + 1.5, -dep, M, depth=0.1)
    # side vent
    for k in range(5):
        z = fl + 1.85 + k * 0.09
        R.hull(f"louv{k}", [(x, y, z + dz) for (x, dz) in ((hw - 0.08, 0.035), (hw - 0.0, -0.035)) for y in (-1.28, -0.52)],
               M["dark"], bev=0.002, seg=1)
    R.box("ventback", hw - 0.1, hw - 0.09, -1.3, -0.5, fl + 1.8, fl + 2.3, M["black"], bev=0)
    # services into the wall: a conduit from the control box, a pipe from the vestibule roof
    R.tube("conduit", [(dw + 0.52, -dep - 0.03, fl + 1.05), (dw + 0.52, -dep - 0.03, fl + 0.3), (hw - c + 0.06, -dep - 0.03, fl + 0.3),
                       (hw + 0.03, -dep + c - 0.04, fl + 0.3), (hw + 0.03, -0.05, fl + 0.3)], 0.02, M["steel"], bend=0.06)
    for k, y in enumerate((-1.1, -0.5)):
        R.box(f"clip{k}", hw - 0.01, hw + 0.06, y - 0.025, y + 0.025, fl + 0.26, fl + 0.34, M["dark"], bev=0.004)
    R.tube("roofpipe", [(-0.6, -0.9, fl + ht), (-0.6, -0.9, fl + ht + 0.25), (-0.6, -0.05, fl + ht + 0.25)], 0.05, M["steel"], bend=0.15)
    R.cyl("roofpipeflange", (-0.6, -0.9, fl + ht - 0.01), (-0.6, -0.9, fl + ht + 0.03), 0.09, M["dark"], verts=20)
    # posts under the front corners
    for s in (-1, 1):
        x = s * (hw - 0.25)
        R.box(f"post{s}", x - 0.09, x + 0.09, -dep + 0.06, -dep + 0.24, -0.1, fl - 0.05, M["truss"], bev=0.01)
        R.box(f"postpad{s}", x - 0.2, x + 0.2, -dep - 0.05, -dep + 0.35, -0.15, 0.06, M["sinter"], bev=0.015)
        R.hull(f"postbr{s}", [(x + d, y, z) for d in (-0.02, 0.02) for (y, z) in ((-dep + 0.24, fl - 0.6), (-dep + 0.24, fl - 0.05),
                                                                                  (-dep + 0.7, fl - 0.05))], M["truss"], bev=0.003)
    if not stair:
        return
    # landing and stair
    ly0 = -dep - 1.35
    F.platform("landing", -hw - 0.1, hw + 0.3, ly0, -dep, fl, M, legs=True)
    F.railing("lrail", [(hw + 0.3, ly0 + 0.03), (-hw - 0.07, ly0 + 0.03), (-hw - 0.07, -dep - 0.02)], fl, M)
    bottom = F.stair("stair", (hw + 0.3, (ly0 - dep) / 2, fl), (1, 0), 0.0, M, width=1.0, rails=(True, True))
    R.box("stairpad", bottom.x - 0.2, bottom.x + 1.0, ly0 - 0.15, -dep + 0.15, -0.2, 0.04, M["sinter"], bev=0.02)


def backdrop(M):
    """A plain stretch of wall and skirt behind the airlock, for the preview only."""
    R.extrude("bd_skirt", [(-1.0, -0.3), (-1.0, 0.06), (-0.92, 0.16), (-0.3, 1.38), (-0.16, 1.6), (0.3, 1.6), (0.3, -0.3)],
              -7, 7, M["skirt"], bev=0.02, seg=2)
    R.extrude("bd_wall", [(0.0, 1.6), (0.0, 5.86), (0.6, 5.86), (0.6, 1.6)], -7, 7, M["wall"], bev=0.02, seg=2)
    R.extrude("bd_cornice", [(0.0, 5.84), (-0.14, 5.96), (-0.14, 6.18), (-0.02, 6.30), (0.45, 6.30), (0.45, 5.84)], -7, 7,
              M["dark"], bev=0.012, seg=2)
