"""Capsule loader (docs/planet/17-buildings-by-component.md, Mass Driver).

The building at the foot of the mass driver where payload capsules are filled and set on the track: a long hall
in the house style (skirt, wall, cornice) with the track leaving through a lit portal in its east end; along its
south side a loading gantry over racks of capsules (bullet-shaped canisters with bands and a dark nose); a feed
hopper on the roof where bulk cargo comes in; beacons.

Local frame: the hall runs along x from -L to 0 (its east end, where the track leaves, at x = 0), centred on y = 0.
"""
import math

from mathutils import Vector

import real as R
import fittings as F

L, W, H = 26.0, 10.0, 7.5


def FOOT(**_):
    return (-L - 1.0, 1.0, -W / 2 - 7.5, W / 2 + 1.0)


VIEWS = {
    "day": ((12.0, -22.0, 7.0), (-12.0, 2.0, 3.5), 26, False),
    "night": ((12.0, -22.0, 7.0), (-12.0, 2.0, 3.5), 26, True),
}


def capsule(M, name, p, axis=Vector((1, 0, 0))):
    q = axis.normalized()
    R.cyl(name, p - q * 0.9, p + q * 0.7, 0.42, M["tank"], verts=24, bev=0.01)
    R.cyl(name + "n", p + q * 0.7, p + q * 1.2, 0.42, M["dark"], verts=24, r1=0.12)
    for t in (-0.5, 0.2):
        R.cyl(name + f"b{t}", p + q * (t - 0.04), p + q * (t + 0.04), 0.44, M["dark"], verts=24)


def build(M, track_z=3.2):
    hw = W / 2
    R.box("skirt", -L, 0.0, -hw - 0.5, hw + 0.5, 0.0, 1.5, M["skirt"], bev=0.02)
    R.box("hall", -L + 0.2, -0.2, -hw, hw, 1.5, H, M["wall"], bev=0.02)
    R.box("corn", -L, 0.0, -hw - 0.3, hw + 0.3, H, H + 0.4, M["dark"], bev=0.02)
    R.box("roof", -L + 0.4, -0.4, -hw + 0.4, hw - 0.4, H + 0.4, H + 0.6, M["roof"], bev=0.01)
    # lit portal where the track leaves
    R.box("portal", -0.25, 0.6, -2.4, 2.4, track_z - 2.0, track_z + 2.2, M["dark"], bev=0.03)
    R.box("portglow", 0.58, 0.62, -1.7, 1.7, track_z - 1.6, track_z + 1.7, M["backlight"], bev=0.0)
    R.box("portfrost", 0.62, 0.66, -1.7, 1.7, track_z - 1.6, track_z + 1.7, M["frost"], bev=0.0)
    R.box("portstrip", 0.6, 0.64, -2.2, 2.2, track_z + 1.95, track_z + 2.0, M["strip"], bev=0.0)
    # loading gantry over the capsule racks on the yard side (south, where the Sun reaches)
    def Y(v):
        return -v

    yr = hw + 3.5
    for x in (-L + 2.0, -L + 12.0, -2.0):
        for y in (hw + 0.6, hw + 6.4):
            R.box(f"gl{x:.0f}{y:.0f}", x - 0.2, x + 0.2, Y(y) - 0.2, Y(y) + 0.2, 0.0, 6.0, M["truss"], bev=0.01)
        R.box(f"gb{x:.0f}", x - 0.25, x + 0.25, Y(hw + 6.6), Y(hw + 0.4), 6.0, 6.5, M["truss"], bev=0.01)
    for y in (hw + 0.6, hw + 6.4):
        R.box(f"grun{y:.0f}", -L + 1.8, -1.8, Y(y) - 0.2, Y(y) + 0.2, 6.5, 6.9, M["truss"], bev=0.01)
    R.box("gtrolley", -9.0, -7.4, Y(hw + 6.6), Y(hw + 0.4), 6.9, 7.4, M["armour"], bev=0.02)
    R.cyl("grope", (-8.2, Y(yr), 6.9), (-8.2, Y(yr), 3.4), 0.02, M["steel"], verts=6)
    capsule(M, "hung", Vector((-8.2, Y(yr), 2.9)), Vector((1, 0, 0)))
    for i in range(4):
        x = -L + 3.5 + i * 2.8
        R.box(f"rack{i}", x - 1.3, x + 1.3, Y(hw + 5.6), Y(hw + 1.4), 0.0, 0.35, M["truss"], bev=0.01)
        for j in range(3):
            capsule(M, f"cap{i}{j}", Vector((x, Y(hw + 2.0 + j * 1.3), 0.8)), Vector((0, 1, 0)))
    R.box("yardpad", -L, 0.0, Y(hw + 7.0), Y(hw + 0.3), -0.3, 0.05, M["sinter"], bev=0.02)
    # feed hopper on the roof
    R.hull("hopper", [Vector((-L + 5.0 + sx * w, sy * w, z)) for (w, z) in ((1.6, H + 2.6), (0.4, H + 0.6)) for sx in (-1, 1) for sy in (-1, 1)], M["tank"],
           bev=0.02)
    R.box("hrim", -L + 3.3, -L + 6.7, -1.7, 1.7, H + 2.6, H + 2.75, M["truss"], bev=0.01)
    for x in (-L + 0.3, -0.3):
        F.beacon(f"bc{x:.0f}", (x, 0.0, H + 0.6), M, size=1.4)
    for x in (-L * 0.75, -L * 0.25):
        F.floodlamp(f"fl{x:.0f}", (x, -hw - 0.5, H - 0.2), (0, -0.7, -0.7), M, energy=900)
