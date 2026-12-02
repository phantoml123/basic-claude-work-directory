"""Building part 1 for approval: one wall bay of a main building (docs/planet/14-art-direction.md).

A bay is the 5 m slice that repeats along a building's front. It follows the section of the user's main reference
(an Elite Dangerous surface base), from the ground up:
- a dark skirt sloping out into the ground, with a diagonal support strut and a damper at each bay line, bolted to
  a footing in the regolith;
- the lower wall, mid grey with flush seams, carrying a run of pipes on standoffs, a louvred vent, an access hatch,
  an enclosure with a status light, a bulkhead lamp, a camera and a cable tray;
- a chamfered cornice, then a sloped band with two window dormers per bay, dark ribs between them;
- a set-back level: a dark recessed wall with small windows behind a Warren truss of I-beams, with gusset plates
  and bolts at its joints and a pair of floodlamps at each post;
- the lighter upper block overhanging the truss, with a row of small windows and downlights in its soffit.
The windows glow softly (no modelled interiors). Mid and dark greys; nothing white; no text.

Several bays stand side by side so the middle ones are seen in place, on lunar ground with fine grain, small
craters, rocks and rover tracks, under a low Sun as at the south pole.

    <venv>/bin/python tools/models/part_wall_bay.py OUT_DIR [--quick] [--only main,night,strut,top]
"""
import argparse
import math
import os
import random
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import bpy  # noqa: E402
from mathutils import Vector, noise  # noqa: E402

import real as R  # noqa: E402

BAY = 5.0
BAYS = [-20.0, -15.0, -10.0, -5.0, 0.0, 5.0, 10.0]
X0, X1 = BAYS[0] - BAY / 2, BAYS[-1] + BAY / 2
LINES = [x - BAY / 2 for x in BAYS] + [X1]          # bay lines (struts, truss posts)

WALL_Z0, WALL_Z1 = 1.6, 5.86                         # lower wall
SLOPE_A, SLOPE_B = Vector((0, 0.05, 6.30)), Vector((0, 2.2, 9.0))   # the sloped band, bottom and top
DECK = 9.0
TRUSS_Y, CHORD_LO, CHORD_HI = 2.45, 9.32, 12.15
SET_Y = 3.2                                          # face of the set-back wall
UP_Y, UP_Z = 1.4, 12.5                               # face and underside of the upper block
CH_Z, CH_D = 2.34, 0.13                              # top and depth of the pipe channel at the foot of the wall
PIER_Y = -0.24                                       # face of the piers on the bay lines
STRIP = (13.12, 14.08)                               # the recessed window strip on the upper block
PIPES = ((1.98, 0.05, 0.035), (2.17, 0.032, 0.05))    # (height, radius, y) of the two pipes in the channel
TRAY_Y = -0.42                                       # the cable tray, clear of the piers


def materials():
    g = dict(ground=0.0)
    return {
        "wall": R.paint("wall", "#5d6064", rough=0.55, seam=(1.25, 0.78), **g),
        "pier": R.paint("pier", "#505357", rough=0.5, chip="#7d8186", **g),
        "slope": R.paint("slope", "#63666a", rough=0.5, seam=(1.25, 0.9), **g),
        "dormer": R.paint("dormer", "#55585c", rough=0.5, **g),
        "skirt": R.paint("skirt", "#3c3f42", rough=0.6, seam=(1.25, 0.8), chip="#6d7176", **g),
        "dark": R.paint("dark", "#26292c", rough=0.45, chip="#7a7f84", chip_metal=0.9, mottle=0.03, **g),
        "recess_wall": R.paint("recess_wall", "#2a2d30", rough=0.6, seam=(1.25, 0.875), **g),
        "upper": R.paint("upper", "#686b6f", rough=0.5, seam=(1.25, 0.62), **g),
        "truss": R.paint("truss", "#404346", rough=0.45, chip="#8a9095", chip_metal=0.9, metal=0.2, **g),
        "grate": R.plain("grate", "#26282a", rough=0.6, metal=0.5, bump=0.3),
        "steel": R.steel(),
        "alu": R.plain("alu", "#c9ccce", rough=0.18, metal=1.0),
        "chrome": R.plain("chrome", "#d8dadc", rough=0.08, metal=1.0),
        "fins_hs": R.plain("fins_hs", "#3a3d41", rough=0.4, metal=0.8),
        "sinter": R.sinter(colour="#4f4b47"),
        "regolith": R.regolith(colour="#4e4e50"),
        "rock": R.rock(colour="#58575a"),
        "glass": R.glass(),
        "frost": R.glass("frost", tint=(0.55, 0.68, 0.66, 1.0), rough=0.35),
        "backlight": R.emitter("backlight", (0.55, 1.0, 0.9, 1.0), day=0.25, night=2.2, base="#0a0d0c"),
        "rubber": R.plain("rubber", "#121314", rough=0.75),
        "black": R.plain("black", "#121314", rough=0.8),
        "led": R.emitter("led", (1.0, 0.96, 0.9, 1.0), day=0.0, night=40.0, base="#d6d6d0"),
        "red": R.emitter("red", (1.0, 0.08, 0.05, 1.0), day=1.5, night=12.0, base="#5a0f0c"),
        "status": R.emitter("status", (0.2, 1.0, 0.75, 1.0), day=2.0, night=3.0, base="#0c2a20"),
        "downlight": R.emitter("downlight", (1.0, 0.96, 0.9, 1.0), day=0.0, night=25.0, base="#d8d8d4"),
    }


# ---------------------------------------------------------------------------------------------------- the main masses
def masses(M):
    ext = dict(bev=0.02, seg=2)
    # the skirt: separate angled plates, two to a bay, over a darker inner skirt that shows in the gaps
    R.extrude("skirt_in", [(-0.86, -0.3), (-0.86, 0.1), (-0.14, WALL_Z0 - 0.04), (0.3, WALL_Z0 - 0.04), (0.3, -0.3)], X0, X1,
              M["dark"], **ext)
    for x0 in [x for xf in LINES[:-1] for x in (xf, xf + BAY / 2)]:
        R.extrude(f"skirt{x0}", [(-1.0, -0.3), (-1.0, 0.06), (-0.92, 0.16), (-0.3, 1.38), (-0.16, WALL_Z0), (0.3, WALL_Z0),
                                 (0.3, -0.3)], x0 + 0.05, x0 + BAY / 2 - 0.05, M["skirt"], bev=0.025, seg=3)
    wall = R.extrude("wall", [(0.0, WALL_Z0), (0.0, WALL_Z1), (0.6, WALL_Z1), (0.6, WALL_Z0)], X0, X1, M["wall"], **ext)
    # a recessed channel along the foot of the wall for the pipes, and a shadow-line groove near the top
    R.cutter("wall_cut", "channel", [(x, y, z) for x in (X0 - 1, X1 + 1) for y in (-0.1, CH_D) for z in (WALL_Z0 - 0.1, CH_Z)])
    R.cutter("wall_cut", "groove", [(x, y, z) for x in (X0 - 1, X1 + 1) for y in (-0.1, 0.035) for z in (4.66, 4.70)])
    R.box("channel_back", X0, X1, CH_D - 0.012, CH_D - 0.004, WALL_Z0, CH_Z, M["dark"], bev=0)
    R.cut(wall, "wall_cut")
    for xf in LINES:
        pier(xf, M)
    R.extrude("cornice", [(0.0, 5.84), (-0.14, 5.96), (-0.14, 6.18), (-0.02, 6.30), (0.45, 6.30), (0.45, 5.84)], X0, X1, M["dark"],
              bev=0.012, seg=2)
    slope = R.extrude("slope", [(SLOPE_A.y, SLOPE_A.z), (SLOPE_B.y, SLOPE_B.z), (3.4, DECK), (3.4, SLOPE_A.z)], X0, X1, M["slope"], **ext)
    R.cut(slope, "dormer_cut")
    # the set-back level: deck, toe plate, recessed wall
    R.box("deck", X0, X1, SLOPE_B.y - 0.05, SET_Y + 0.05, DECK - 0.02, DECK + 0.1, M["grate"], bev=0.01)
    R.box("toe", X0, X1, SLOPE_B.y - 0.05, SLOPE_B.y - 0.03, DECK + 0.1, DECK + 0.25, M["dark"], bev=0.004)
    setb = R.box("setback", X0, X1, SET_Y, SET_Y + 0.6, DECK, UP_Z, M["recess_wall"], bev=0.01)
    R.cut(setb, "set_cut")
    # the upper block, overhanging the truss: a stepped crown, and a recessed window strip along its face
    up = R.extrude("upper", [(UP_Y, UP_Z), (UP_Y, 14.7), (UP_Y + 0.35, 15.05), (UP_Y + 0.35, 15.35), (UP_Y + 1.2, 16.0),
                             (8.0, 16.0), (8.0, UP_Z)], X0, X1, M["upper"], **ext)
    R.cutter("upper_cut", "strip", [(x, y, z) for x in (X0 - 1, X1 + 1) for y in (UP_Y - 0.1, UP_Y + 0.1) for z in STRIP])
    R.cut(up, "upper_cut")
    R.box("drip", X0, X1, UP_Y - 0.06, UP_Y + 0.08, UP_Z - 0.08, UP_Z + 0.04, M["dark"], bev=0.008)
    R.box("crown_drip", X0, X1, UP_Y + 0.29, UP_Y + 0.4, 15.33, 15.4, M["dark"], bev=0.006)
    # dark ribs on the bay lines, crossing the window strip, their tops sloping back under the crown
    sec = ((-0.17, UP_Y + 0.12), (0.17, UP_Y + 0.12), (-0.17, UP_Y - 0.09), (0.17, UP_Y - 0.09), (-0.12, UP_Y - 0.14),
           (0.12, UP_Y - 0.14))
    tops = (14.8, 14.8, 14.62, 14.62, 14.58, 14.58)
    for xf in LINES:
        R.hull(f"urib{xf}", [(xf + x, y, UP_Z - 0.1) for (x, y) in sec] + [(xf + x, y, z) for (x, y), z in zip(sec, tops)],
               M["dark"], bev=0.012, seg=2)


def pier(xf, M):
    """A pier on a bay line: a chamfered column standing on the skirt, its top sloping back under the cornice.
    The struts bolt to it and the pipes pass through it."""
    prof = [(-0.35, CH_D), (-0.35, -0.15), (-0.26, PIER_Y), (0.26, PIER_Y), (0.35, -0.15), (0.35, CH_D)]
    pts = [(xf + x, y, z) for (x, y) in prof for z in (1.42, 5.45)]
    pts += [(xf + x, y, 5.84) for (x, y) in ((-0.35, CH_D), (0.35, CH_D), (-0.35, -0.03), (0.35, -0.03))]
    p = R.hull(f"pier{xf}", pts, M["pier"], bev=0.02, seg=3)
    # a groove part way up, in line with the wall's
    R.cutter("pier_cut", f"piergr{xf}", [(xf + x, y, z) for x in (-0.5, 0.5) for y in (PIER_Y - 0.1, PIER_Y + 0.035) for z in (4.66, 4.70)])
    R.cut(p, "pier_cut")
    # collars where the pipes pass through
    for (z, r, y) in PIPES:
        for s in (-1, 1):
            R.cyl(f"pcol{xf}{s}{z}", (xf + s * 0.35, y, z), (xf + s * 0.40, y, z), r + 0.022, M["dark"], verts=20, bev=0.004)


# ---------------------------------------------------------------------------------------------------- dormers
def dormer(xd, M):
    """A window dormer standing out of the sloped band: its face leans back less than the band, its cheeks slope,
    and a three-pane window sits deep in it."""
    w, wf = 0.82, 0.7      # half-widths where the cheeks meet the band, and at the face: the cheeks slope in
    back = [(0.12, 6.36), (SLOPE_B.y + 0.05, DECK + 0.02)]
    face = [(0.15, 6.42), (0.75, 8.7)]
    pts = [(x, y, z) for x in (xd - w, xd + w) for (y, z) in back] + [(x, y, z) for x in (xd - wf, xd + wf) for (y, z) in face]
    pts += [(x, 1.35, 8.86) for x in (xd - wf + 0.05, xd + wf - 0.05)]     # the roof rises a little to a ridge
    d = R.hull(f"dormer{xd}", pts, M["dormer"], bev=0.03, seg=3)
    R.cut(d, "dormer_cut")
    # a hood over the window: a thin dark plate leaning out from the top of the face
    R.hull(f"dhood{xd}", [(x, y, z) for x in (xd - wf - 0.03, xd + wf + 0.03) for (y, z) in
                          ((0.72, 8.72), (0.78, 8.70), (0.52, 8.62), (0.48, 8.66))], M["dark"], bev=0.004, seg=1)
    a, b = Vector((xd, 0.15, 6.42)), Vector((xd, 0.75, 8.7))
    v = (b - a).normalized()
    n = Vector((0, -v.z, v.y))
    S = R.empty(f"dface{xd}", R.frame_matrix(a, Vector((1, 0, 0)), v, n))
    ww, s0, s1 = 0.56, 0.22, 2.13
    R.cutter("dormer_cut", f"dcut{xd}", [(x, s, m) for x in (-ww, ww) for s in (s0, s1) for m in (0.1, -0.5)], S)
    # a dark surround on the face
    for nm, q in (("l", (-ww - 0.07, -ww, s0 - 0.07, s1 + 0.07)), ("r", (ww, ww + 0.07, s0 - 0.07, s1 + 0.07)),
                  ("b", (-ww, ww, s0 - 0.07, s0)), ("t", (-ww, ww, s1, s1 + 0.07))):
        R.box(f"dsur{nm}{xd}", q[0], q[1], q[2], q[3], -0.01, 0.012, M["dark"], S, bev=0.004)
    # frame, mullions and a transom set back in the opening
    fw, m0, m1 = 0.05, -0.10, -0.22
    for nm, q in (("l", (-ww, -ww + fw, s0, s1)), ("r", (ww - fw, ww, s0, s1)), ("b", (-ww, ww, s0, s0 + fw)), ("t", (-ww, ww, s1 - fw, s1))):
        R.box(f"dfr{nm}{xd}", q[0], q[1], q[2], q[3], m1, m0, M["dark"], S, bev=0.005)
    for u in (-0.187, 0.187):
        R.box(f"dmu{u}{xd}", u - 0.02, u + 0.02, s0 + fw, s1 - fw, m1 + 0.02, m0 - 0.01, M["dark"], S, bev=0.004)
    R.box(f"dtr{xd}", -ww + fw, ww - fw, 1.53, 1.57, m1 + 0.02, m0 - 0.01, M["dark"], S, bev=0.004)
    R.box(f"dgl{xd}", -ww + 0.02, ww - 0.02, s0 + 0.02, s1 - 0.02, -0.165, -0.155, M["glass"], S, bev=0)
    R.box(f"dfro{xd}", -ww, ww, s0, s1, -0.31, -0.30, M["frost"], S, bev=0)
    R.box(f"dbl{xd}", -ww - 0.05, ww + 0.05, s0 - 0.05, s1 + 0.05, -0.42, -0.41, M["backlight"], S, bev=0)


def rib(x, M):
    """A dark rib on the sloped band between dormers."""
    nrm = Vector((0, -(SLOPE_B.z - SLOPE_A.z), SLOPE_B.y - SLOPE_A.y)).normalized()
    a = Vector((x, SLOPE_A.y, SLOPE_A.z)) + nrm * 0.07
    b = Vector((x, SLOPE_B.y, SLOPE_B.z)) + nrm * 0.07
    R.sweep(f"rib{x}", R.chamfered_rect(0.24, 0.16, 0.04), a, b, M["dark"], up=nrm, bev=0.008)


# ---------------------------------------------------------------------------------------------------- strut and damper
def strut(xf, M):
    """A diagonal support strut: a clevis on a bolted wall plate, a chamfered box-section member, a clevis on a
    bolted pad on a footing in the regolith; a damper beside it."""
    py = PIER_Y - 0.04
    top, foot = Vector((xf, py - 0.26, 3.30)), Vector((xf, -2.40, 0.34))
    R.box(f"stwp{xf}", xf - 0.3, xf + 0.3, py, PIER_Y, 2.90, 3.95, M["dark"], bev=0.008)
    for (dx, z) in ((-0.22, 3.02), (0.22, 3.02), (-0.22, 3.83), (0.22, 3.83), (-0.22, 3.42), (0.22, 3.42)):
        R.bolt(f"stwb{xf}{dx}{z}", (xf + dx, py, z), (0, -1, 0), M, size=0.022)
    for s in (-1, 1):
        R.hull(f"stcl{xf}{s}", [(xf + s * 0.17 + d, y, z) for d in (-0.025, 0.025) for (y, z) in
                                ((py, 3.05), (py, 3.6), (py - 0.38, 3.45), (py - 0.38, 3.15))], M["dark"], bev=0.006)
        R.hull(f"stfc{xf}{s}", [(xf + s * 0.17 + d, y, z) for d in (-0.025, 0.025) for (y, z) in
                                ((-2.62, 0.08), (-2.18, 0.08), (-2.30, 0.48), (-2.52, 0.48))], M["dark"], bev=0.006)
    for (p, nm) in ((top, "t"), (foot, "f")):
        R.cyl(f"stpin{nm}{xf}", (xf - 0.23, p.y, p.z), (xf + 0.23, p.y, p.z), 0.045, M["steel"], verts=20)
        for s in (-1, 1):
            R.cyl(f"stpn{nm}{xf}{s}", (xf + s * 0.23, p.y, p.z), (xf + s * 0.25, p.y, p.z), 0.06, M["steel"], verts=6, bev=0.003)
    R.sweep(f"strut{xf}", R.chamfered_rect(0.3, 0.42, 0.07), top + (foot - top).normalized() * 0.05,
            foot - (foot - top).normalized() * 0.05, M["truss"], up=(1, 0, 0), bev=0.012)
    # footing and pad
    R.box(f"stft{xf}", xf - 0.65, xf + 0.65, -3.05, -1.75, -0.3, 0.06, M["sinter"], bev=0.03)
    R.box(f"stpad{xf}", xf - 0.42, xf + 0.42, -2.82, -1.98, 0.06, 0.1, M["steel"], bev=0.006)
    for dx in (-0.33, 0.33):
        for y in (-2.73, -2.07):
            R.bolt(f"stpb{xf}{dx}{y}", (xf + dx, y, 0.1), (0, 0, 1), M, size=0.024)
    # damper: cylinder, polished rod, eyes on small brackets
    d0, d1 = Vector((xf + 0.52, -0.12, 2.70)), Vector((xf + 0.52, -1.88, 0.30))
    mid = d0 + (d1 - d0) * 0.55
    R.cyl(f"dmpc{xf}", d0, mid, 0.075, M["dark"], verts=20, bev=0.006)
    R.cyl(f"dmpr{xf}", mid, d1, 0.035, M["chrome"], verts=16)
    R.cyl(f"dmps{xf}", mid, mid + (d1 - d0).normalized() * 0.03, 0.05, M["rubber"], verts=16)
    for (p, nm) in ((d0, "a"), (d1, "b")):
        R.cyl(f"dmpe{nm}{xf}", (p.x - 0.05, p.y, p.z), (p.x + 0.05, p.y, p.z), 0.055, M["steel"], verts=16, bev=0.004)
    R.box(f"dmpwb{xf}", xf + 0.40, xf + 0.64, -0.06, 0.0, 2.55, 2.85, M["dark"], bev=0.005)
    R.box(f"dmpfb{xf}", xf + 0.42, xf + 0.62, -2.0, -1.76, 0.06, 0.3, M["dark"], bev=0.005)


# ---------------------------------------------------------------------------------------------------- the lower wall's services
def pipes(M):
    """A run of two pipes along the lower wall on standoffs, and a cable tray under the cornice."""
    for (z, r, y) in PIPES:
        R.cyl(f"pipe{z}", (X0, y, z), (X1, y, z), r, M["steel"], verts=20)
    for xc in BAYS:
        for x in (xc - 1.75, xc + 0.25, xc + 1.75):
            R.box(f"pso{x}", x - 0.03, x + 0.03, 0.04, CH_D, 1.86, 2.28, M["dark"], bev=0.004)
            for (z, r, y) in PIPES:
                R.cyl(f"psb{x}{z}", (x - 0.05, y, z), (x + 0.05, y, z), r + 0.013, M["dark"], verts=16)
    # cable tray: an open channel on triangular brackets
    R.sweep("tray", [(-0.09, -0.04), (0.09, -0.04), (0.09, 0.05), (0.08, 0.05), (0.08, -0.03), (-0.08, -0.03), (-0.08, 0.05),
                     (-0.09, 0.05)], (X0, TRAY_Y, 5.35), (X1, TRAY_Y, 5.35), M["dark"], up=(0, 0, 1), bev=0.003, seg=1)
    for k, yy in enumerate((TRAY_Y + 0.03, TRAY_Y, TRAY_Y - 0.03)):
        R.cyl(f"cable{k}", (X0, yy, 5.34), (X1, yy, 5.34), 0.016, M["rubber"], verts=10)
    for x, y0 in [(xf, PIER_Y) for xf in LINES] + [(xc, 0.0) for xc in BAYS]:
        R.hull(f"trb{x}", [(x + d, y, z) for d in (-0.02, 0.02) for (y, z) in ((y0, 5.12), (y0, 5.31), (TRAY_Y - 0.1, 5.31))],
               M["dark"], bev=0.003)


def vent(xc, x, M):
    v0, v1, w = 2.62, 3.08, 0.38
    R.cutter("wall_cut", f"vcut{xc}", [(xx, y, z) for xx in (x - w, x + w) for y in (-0.1, 0.1) for z in (v0, v1)])
    R.box(f"vback{xc}", x - w, x + w, 0.095, 0.1, v0, v1, M["black"], bev=0)
    for nm, q in (("l", (x - w - 0.05, x - w, v0 - 0.05, v1 + 0.05)), ("r", (x + w, x + w + 0.05, v0 - 0.05, v1 + 0.05)),
                  ("b", (x - w, x + w, v0 - 0.05, v0)), ("t", (x - w, x + w, v1, v1 + 0.05))):
        R.box(f"vf{nm}{xc}", q[0], q[1], -0.018, 0.01, q[2], q[3], M["dark"], bev=0.004)
    for k in range(5):
        z = v0 + 0.06 + k * 0.085
        R.hull(f"vl{k}{xc}", [(xx, y, z + dz) for xx in (x - w, x + w) for (y, dz) in ((0.09, 0.035), (0.082, 0.043), (0.0, -0.035), (0.008, -0.027))],
               M["dark"], bev=0.002, seg=1)
    for (xx, z) in ((x - w - 0.025, v0 - 0.025), (x + w + 0.025, v0 - 0.025), (x - w - 0.025, v1 + 0.025), (x + w + 0.025, v1 + 0.025)):
        R.cyl(f"vs{xx}{z}", (xx, -0.018, z), (xx, -0.026, z), 0.009, M["steel"], verts=12)


def hatch(xc, x0, x1, z0, z1, M):
    """An access hatch: a cut-in outline, hinges, a handle, a small lamp over it."""
    g = 0.012
    for nm, q in (("l", (x0 - g, x0, z0 - g, z1 + g)), ("r", (x1, x1 + g, z0 - g, z1 + g)), ("b", (x0, x1, z0 - g, z0)), ("t", (x0, x1, z1, z1 + g))):
        R.cutter("wall_cut", f"hc{nm}{xc}", [(x, y, z) for x in (q[0], q[1]) for y in (-0.1, 0.018) for z in (q[2], q[3])])
    for z in (z0 + 0.25, (z0 + z1) / 2, z1 - 0.25):
        R.cyl(f"hh{z}{xc}", (x0 - 0.03, -0.03, z - 0.09), (x0 - 0.03, -0.03, z + 0.09), 0.028, M["dark"], verts=16, bev=0.003)
    hx = x1 - 0.14
    for z in ((z0 + z1) / 2 - 0.15, (z0 + z1) / 2 + 0.15):
        R.cyl(f"hp{z}{xc}", (hx, 0.0, z), (hx, -0.06, z), 0.014, M["steel"], verts=10)
    R.cyl(f"hr{xc}", (hx, -0.06, (z0 + z1) / 2 - 0.17), (hx, -0.06, (z0 + z1) / 2 + 0.17), 0.016, M["steel"], verts=12)
    # bulkhead lamp above
    R.rbox(f"hl{xc}", (x0 + x1) / 2 - 0.18, (x0 + x1) / 2 + 0.18, -0.12, 0.0, z1 + 0.18, z1 + 0.34, M["dark"], radius=0.03, seg=3)
    R.box(f"hll{xc}", (x0 + x1) / 2 - 0.14, (x0 + x1) / 2 + 0.14, -0.10, -0.05, z1 + 0.165, z1 + 0.18, M["led"], bev=0)
    R.spot(f"hlight{xc}", ((x0 + x1) / 2, -0.08, z1 + 0.15), (0, -0.4, -1), 60, size_deg=120, blend=0.8, radius=0.06)


def enclosure(xc, x, M):
    R.rbox(f"en{xc}", x - 0.2, x + 0.2, -0.2, 0.0, 3.3, 3.8, M["dark"], radius=0.015, seg=3)
    R.rbox(f"enl{xc}", x - 0.18, x + 0.18, -0.215, -0.2, 3.32, 3.78, M["dark"], radius=0.008, seg=2)
    for (dx, z) in ((-0.155, 3.345), (0.155, 3.345), (-0.155, 3.755), (0.155, 3.755)):
        R.cyl(f"ens{xc}{dx}{z}", (x + dx, -0.215, z), (x + dx, -0.222, z), 0.008, M["steel"], verts=12)
    R.cyl(f"enled{xc}", (x + 0.12, -0.215, 3.72), (x + 0.12, -0.222, 3.72), 0.007, M["status"], verts=12)
    R.tube(f"enc{xc}", [(x, -0.1, 3.3), (x, -0.1, 2.55), (x, 0.02, 2.3)], 0.02, M["steel"], bend=0.1)


def camera_mount(xc, x, M):
    R.box(f"cmb{xc}", x - 0.07, x + 0.07, -0.02, 0.0, 4.9, 5.08, M["dark"], bev=0.004)
    R.cyl(f"cma{xc}", (x, -0.02, 4.99), (x, -0.32, 4.99), 0.02, M["steel"], verts=12)
    R.rbox(f"cmh{xc}", x - 0.07, x + 0.07, -0.55, -0.3, 4.92, 5.06, M["dark"], radius=0.02, seg=3)
    R.cyl(f"cml{xc}", (x, -0.55, 4.99), (x, -0.56, 4.99), 0.035, M["glass"], verts=20)
    R.cyl(f"cmr{xc}", (x + 0.05, -0.551, 5.04), (x + 0.05, -0.556, 5.04), 0.006, M["red"], verts=8)


def lower_wall(M):
    rnd = random.Random(5)
    for i, xc in enumerate(BAYS):
        vent(xc, xc - 1.3, M)
        enclosure(xc, xc - 0.15, M)
        if i % 2 == 0:
            hatch(xc, xc + 0.45, xc + 1.55, 2.45, 4.55, M)
        else:
            vent(xc + 0.01, xc + 1.0, M)
        if rnd.random() < 0.6:
            camera_mount(xc, xc - BAY / 2 + 0.7, M)


# ---------------------------------------------------------------------------------------------------- the truss band
def member(name, p0, p1, M, h=0.22, w=0.2):
    R.sweep(name, R.ibeam_section(w, h, 0.03, 0.02), p0, p1, M["truss"], up=(0, 1, 0), bev=0.004, seg=1)


def gusset(name, x, z, M, size=0.46):
    c = size / 2
    y = TRUSS_Y - 0.11
    pts = [(x + dx, yy, z + dz) for yy in (y - 0.018, y) for (dx, dz) in ((-c, -c * 0.4), (-c * 0.4, -c), (c * 0.4, -c), (c, -c * 0.4),
                                                                          (c, c * 0.4), (c * 0.4, c), (-c * 0.4, c), (-c, c * 0.4))]
    R.hull(name, pts, M["truss"], bev=0.004, seg=1)
    for (dx, dz) in ((-0.12, -0.12), (0.12, -0.12), (-0.12, 0.12), (0.12, 0.12)):
        R.bolt(f"{name}b{dx}{dz}", (x + dx, y - 0.018, z + dz), (0, -1, 0), M, size=0.018)


def lamps(xf, M):
    """A pair of floodlamps hung from the truss's top chord, aimed down and out."""
    L = R.empty(f"lp{xf}", loc=(xf, TRUSS_Y - 0.14, CHORD_HI - 0.05))
    R.box(f"lpb{xf}", -0.5, 0.5, -0.04, 0.0, -0.06, 0.06, M["dark"], L, bev=0.005)
    for s in (-1, 1):
        H = R.empty(f"lph{xf}{s}", parent=L, loc=(s * 0.26, -0.2, -0.12))
        H.rotation_euler = (math.radians(42), 0, 0)
        R.box(f"lpa{xf}{s}", s * 0.26 - 0.02, s * 0.26 + 0.02, -0.2, -0.03, -0.1, -0.02, M["dark"], L, bev=0.004)
        R.rbox(f"lpc{xf}{s}", -0.2, 0.2, -0.07, 0.07, -0.13, 0.13, M["dark"], H, radius=0.025, seg=3)
        R.box(f"lpl{xf}{s}", -0.17, 0.17, -0.078, -0.07, -0.1, 0.1, M["alu"], H, bev=0)
        for i in range(4):
            for j in range(2):
                R.sphere(f"lpd{xf}{s}{i}{j}", 0.016, (-0.12 + i * 0.08, -0.078, -0.04 + j * 0.08), M["led"], H, segs=10)
        R.box(f"lpg{xf}{s}", -0.175, 0.175, -0.088, -0.082, -0.105, 0.105, M["glass"], H, bev=0)
        for k in range(7):
            x = -0.18 + k * 0.06
            R.box(f"lphs{xf}{s}{k}", x - 0.004, x + 0.004, 0.07, 0.13, -0.11, 0.11, M["fins_hs"], H, bev=0.001, seg=1)
    R.spot(f"lplight{xf}", (0, -0.35, -0.25), (0, -0.75, -0.66), 1100, size_deg=105, blend=0.6, radius=0.15, parent=L)


def truss(M):
    """A Warren truss of I-beams in front of the set-back wall, with gussets at the joints and floodlamp pairs."""
    member("chord_lo", (X0, TRUSS_Y, CHORD_LO), (X1, TRUSS_Y, CHORD_LO), M, h=0.22, w=0.24)
    member("chord_hi", (X0, TRUSS_Y, CHORD_HI), (X1, TRUSS_Y, CHORD_HI), M, h=0.22, w=0.24)
    for xf in LINES:
        member(f"post{xf}", (xf, TRUSS_Y, CHORD_LO), (xf, TRUSS_Y, CHORD_HI), M, w=0.2)
        gusset(f"gl{xf}", xf, CHORD_LO, M)
        gusset(f"gh{xf}", xf, CHORD_HI, M)
        R.box(f"tbp{xf}", xf - 0.2, xf + 0.2, TRUSS_Y - 0.2, TRUSS_Y + 0.2, DECK + 0.1, CHORD_LO - 0.12, M["dark"], bev=0.006)
        lamps(xf, M)
    for xc in BAYS:
        member(f"dg1{xc}", (xc - BAY / 2, TRUSS_Y, CHORD_LO), (xc, TRUSS_Y, CHORD_HI), M, w=0.16)
        member(f"dg2{xc}", (xc, TRUSS_Y, CHORD_HI), (xc + BAY / 2, TRUSS_Y, CHORD_LO), M, w=0.16)
        gusset(f"gm{xc}", xc, CHORD_HI, M)
        R.cyl(f"tie{xc}", (xc, TRUSS_Y + 0.12, CHORD_HI - 0.3), (xc, SET_Y, CHORD_HI - 0.3), 0.03, M["steel"], verts=12)


def setback_windows(M):
    for xc in BAYS:
        for xw in (xc - 1.2, xc + 1.2):
            for dx in (-0.27, 0.27):
                x = xw + dx
                R.cutter("set_cut", f"sw{x}", [(xx, y, z) for xx in (x - 0.21, x + 0.21) for y in (SET_Y - 0.1, SET_Y + 0.3) for z in (10.1, 10.85)])
                for nm, q in (("l", (x - 0.21, x - 0.17, 10.1, 10.85)), ("r", (x + 0.17, x + 0.21, 10.1, 10.85)),
                              ("b", (x - 0.21, x + 0.21, 10.1, 10.14)), ("t", (x - 0.21, x + 0.21, 10.81, 10.85))):
                    R.box(f"swf{nm}{x}", q[0], q[1], SET_Y + 0.06, SET_Y + 0.12, q[2], q[3], M["dark"], bev=0.003)
                R.box(f"swg{x}", x - 0.19, x + 0.19, SET_Y + 0.09, SET_Y + 0.1, 10.12, 10.83, M["glass"], bev=0)
                R.box(f"swb{x}", x - 0.25, x + 0.25, SET_Y + 0.25, SET_Y + 0.26, 10.0, 10.95, M["backlight"], bev=0)
        R.box(f"sduct{xc}", xc + 2.0, xc + 2.3, SET_Y - 0.25, SET_Y, DECK + 0.1, UP_Z, M["dark"], bev=0.01)
    R.cyl("spipe", (X0, SET_Y - 0.12, 9.55), (X1, SET_Y - 0.12, 9.55), 0.06, M["steel"], verts=16)


def upper_details(M):
    for xc in BAYS:
        for k in range(4):
            x = xc - 1.8 + k * 1.2
            R.cutter("upper_cut", f"uc{x}", [(xx, y, z) for xx in (x - 0.25, x + 0.25) for y in (UP_Y, UP_Y + 0.45) for z in (13.3, 13.9)])
            for nm, q in (("l", (x - 0.25, x - 0.21, 13.3, 13.9)), ("r", (x + 0.21, x + 0.25, 13.3, 13.9)),
                          ("b", (x - 0.25, x + 0.25, 13.3, 13.34)), ("t", (x - 0.25, x + 0.25, 13.86, 13.9))):
                R.box(f"uf{nm}{x}", q[0], q[1], UP_Y + 0.16, UP_Y + 0.22, q[2], q[3], M["dark"], bev=0.003)
            R.box(f"ug{x}", x - 0.23, x + 0.23, UP_Y + 0.19, UP_Y + 0.2, 13.32, 13.88, M["glass"], bev=0)
            R.box(f"ub{x}", x - 0.3, x + 0.3, UP_Y + 0.38, UP_Y + 0.39, 13.2, 14.0, M["backlight"], bev=0)
        for xd in (xc - 1.25, xc + 1.25):
            R.cyl(f"dl{xd}", (xd, UP_Y + 0.5, UP_Z + 0.01), (xd, UP_Y + 0.5, UP_Z - 0.04), 0.08, M["dark"], verts=24, bev=0.004)
            R.cyl(f"dlg{xd}", (xd, UP_Y + 0.5, UP_Z - 0.038), (xd, UP_Y + 0.5, UP_Z - 0.042), 0.06, M["downlight"], verts=24)


# ---------------------------------------------------------------------------------------------------- ground
CRATERS = [(-6.0, -15.0, 1.6, 0.25), (3.0, -19.5, 0.9, 0.14), (-12.0, -9.0, 0.6, 0.09), (9.5, -7.0, 0.5, 0.07),
           (-2.0, -11.6, 0.35, 0.05), (14.0, -17.0, 2.4, 0.35), (-18.0, -19.0, 1.2, 0.2), (6.5, -25.0, 3.0, 0.4),
           (-25.0, -12.0, 1.8, 0.3), (1.0, -5.0, 0.25, 0.04)]
EDGE = -1.0


def track_centre(x):
    return -8.0 + 0.5 * math.sin(x / 16.0 + 0.4)


def track(x, y):
    dz, dist = 0.0, 0.0
    for off in (-1.1, 1.1):
        d = abs(y - (track_centre(x) + off))
        w = 0.17
        if d < w:
            tread = 0.75 + 0.25 * math.cos((x + 0.6 * (y - track_centre(x) - off)) * 2 * math.pi / 0.22)
            dz -= 0.035 * (1 - (d / w) ** 4) * tread
        elif d < w + 0.14:
            dz += 0.012 * math.sin(math.pi * (d - w) / 0.14)
        if d < w + 0.12:
            dist = max(dist, 1.0 - max(0.0, d - w) / 0.12)
    return dz, dist


def height(x, y):
    d = EDGE - y
    if d < -0.25:
        return -0.2
    base = (0.22 * noise.fractal(Vector((x / 14, y / 14, 0.3)), 1.0, 2.0, 4) +
            0.05 * noise.fractal(Vector((x / 3, y / 3, 1.7)), 1.0, 2.0, 3) +
            0.014 * noise.fractal(Vector((x / 0.5, y / 0.5, 3.1)), 1.0, 2.0, 2) +
            0.006 * noise.noise(Vector((x / 0.13, y / 0.13, 5.3))))
    t = min(1.0, max(0.0, d / 7.0))
    z = base * (0.35 + 0.65 * t * t * (3 - 2 * t))
    # regolith drifted against the skirt, and levelled round each strut's footing
    if d < 1.2:
        z += 0.2 * max(0.0, 1 - max(d, 0) / 1.2) ** 1.6 * (0.75 + 0.25 * noise.noise(Vector((x * 1.5, 0.5, 0))))
    for xf in LINES:
        q = math.hypot(x - xf, y + 2.4)
        if q < 1.3:
            k = max(0.0, 1 - q / 1.3)
            z = z * (1 - k) + (0.02 + 0.05 * k) * k
    z += track(x, y)[0]
    for (cx, cy, r, dep) in CRATERS:
        q = math.hypot(x - cx, y - cy) / r
        if q < 1.0:
            z -= dep * (1 - q * q)
        elif q < 1.5:
            z += 0.18 * dep * math.sin(math.pi * (q - 1.0) / 0.5)
    return z


def ground(M):
    def axis(a0, a1, b0, b1, fine, coarse):
        xs, x = [], a0
        while x < a1:
            xs.append(x)
            x += fine if b0 <= x <= b1 else coarse
        return xs + [a1]

    xs = axis(-120.0, 60.0, -16.0, 16.0, 0.05, 0.4)
    ys = axis(-90.0, 6.0, -22.0, EDGE + 0.4, 0.05, 0.4)
    me = bpy.data.meshes.new("ground")
    verts = [(x, y, height(x, y)) for y in ys for x in xs]
    nx = len(xs)
    me.from_pydata(verts, [], [(j * nx + i, j * nx + i + 1, (j + 1) * nx + i + 1, (j + 1) * nx + i)
                               for j in range(len(ys) - 1) for i in range(nx - 1)])
    for p in me.polygons:
        p.use_smooth = True
    at = me.attributes.new("disturb", "FLOAT", "POINT")
    at.data.foreach_set("value", [track(v[0], v[1])[1] if v[1] < EDGE else 0.0 for v in verts])
    me.materials.append(M["regolith"])
    R.link(bpy.data.objects.new("ground", me))

    def avoid(x, y):
        if y > EDGE - 0.4:
            return True
        if any(math.hypot(x - xf, y + 2.4) < 0.9 for xf in LINES):
            return True
        return abs(y - track_centre(x) - 1.1) < 0.35 or abs(y - track_centre(x) + 1.1) < 0.35

    R.rocks(height, 4000, (-14.0, 16.0, -22.0, EDGE), avoid, M, seed=4, max_size=0.3)
    R.rocks(height, 300, (-60.0, 40.0, -80.0, -22.0), avoid, M, seed=9, max_size=0.9)


# ---------------------------------------------------------------------------------------------------- scene
SHOTS = {
    # name: (camera, target, lens, night)
    "main": ((9.0, -17.0, 1.7), (-2.5, 1.0, 6.2), 30, False),
    "night": ((9.0, -17.0, 1.7), (-2.5, 1.0, 6.2), 30, True),
    "strut": ((2.6, -7.0, 1.5), (-1.3, -0.6, 2.0), 32, False),
    "top": ((1.8, -6.2, 1.7), (-0.6, 2.0, 9.2), 30, False),
}


def build():
    R.reset()
    M = materials()
    R.world_black()
    masses(M)
    for xc in BAYS:
        dormer(xc - 1.25, M)
        dormer(xc + 1.25, M)
        rib(xc, M)
    for xf in LINES:
        rib(xf, M)
        strut(xf, M)
    pipes(M)
    lower_wall(M)
    truss(M)
    setback_windows(M)
    upper_details(M)
    ground(M)
    R.sun(11.0, -35.0, strength=6.0)
    es = R.sun(4.0, 150.0, strength=0.05, name="earthshine", colour=(0.75, 0.85, 1.0), angle=2.0)
    es["night"] = True
    R.post(bloom=0.45)
    return M


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("out")
    ap.add_argument("--quick", action="store_true")
    ap.add_argument("--only", default=",".join(SHOTS))
    ap.add_argument("--samples", type=int, default=160)
    ap.add_argument("--res", default="1280x800")
    args = ap.parse_args(sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:])
    os.makedirs(args.out, exist_ok=True)
    res = tuple(int(v) for v in args.res.split("x"))
    samples = 32 if args.quick else args.samples
    build()
    for name in args.only.split(","):
        loc, tgt, lens, night = SHOTS[name]
        cam = R.camera(loc, tgt, lens, name=f"cam_{name}")
        R.render(os.path.join(args.out, f"{name}.png"), cam, res, samples, night=night, exposure=1.5 if night else 0.2)
        print("rendered", name, flush=True)


if __name__ == "__main__":
    main()
