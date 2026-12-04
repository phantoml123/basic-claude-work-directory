"""Scan drone (docs/planet/17-buildings-by-component.md, Survey Hangar).

A small survey hopper (with no air to fly in, it hops on little rockets): an octagonal body with a dark band; two
propellant spheres on top; four thruster pods on outriggers with their nozzles pointing down; four short legs with
pads; under the body a radar panel and a sensor turret with a lit lens; an antenna and a status light.

Local frame: the drone stands on the origin; size about 2.4 m across.
"""
import math

from mathutils import Vector

import real as R


def FOOT(**_):
    return (-1.6, 1.6, -1.6, 1.6)


VIEWS = {
    "day": ((3.6, -4.2, 1.8), (0.0, 0.0, 0.8), 30, False),
    "night": ((3.6, -4.2, 1.8), (0.0, 0.0, 0.8), 30, True),
}


def build(M, s=1.0):
    zb = 0.7 * s
    oct8 = [(0.8 * s * math.cos(math.pi / 8 + k * math.pi / 4), 0.8 * s * math.sin(math.pi / 8 + k * math.pi / 4)) for k in range(8)]
    R.extrude("body", oct8, zb, zb + 0.55 * s, M["armour"], axis="z", bev=0.03)
    R.extrude("band", [(x * 1.02, y * 1.02) for (x, y) in oct8], zb + 0.18 * s, zb + 0.3 * s, M["dark"], axis="z", bev=0.01)
    for k, x in enumerate((-0.32, 0.32)):
        R.sphere(f"ptank{k}", 0.3 * s, (x * s, 0.0, zb + 0.75 * s), M["tank"], segs=24)
        R.cyl(f"ptr{k}", (x * s, 0.0, zb + 0.5 * s), (x * s, 0.0, zb + 0.58 * s), 0.22 * s, M["truss"], verts=16)
    for k in range(4):
        a = math.pi / 4 + k * math.pi / 2
        d = Vector((math.cos(a), math.sin(a), 0))
        p = d * 1.05 * s + Vector((0, 0, zb + 0.35 * s))
        R.cyl(f"out{k}", d * 0.7 * s + Vector((0, 0, zb + 0.35 * s)), p, 0.05 * s, M["truss"], verts=10)
        R.box(f"pod{k}", -0.14 * s, 0.14 * s, -0.14 * s, 0.14 * s, -0.12 * s, 0.12 * s, M["dark"], bev=0.02).location = p
        R.cyl(f"noz{k}", p - Vector((0, 0, 0.12 * s)), p - Vector((0, 0, 0.3 * s)), 0.05 * s, M["nozzle"], verts=16, r1=0.1 * s)
        f = d * 1.15 * s
        R.cyl(f"leg{k}", d * 0.62 * s + Vector((0, 0, zb + 0.05 * s)), f + Vector((0, 0, 0.08 * s)), 0.035 * s, M["truss"], verts=10)
        R.cyl(f"pad{k}", f, f + Vector((0, 0, 0.06 * s)), 0.15 * s, M["dark"], verts=16, bev=0.01)
    R.box("radar", -0.55 * s, 0.55 * s, -0.4 * s, 0.4 * s, zb - 0.06 * s, zb, M["radiator"], bev=0.01)
    R.cyl("turret", (0.0, -0.45 * s, zb), (0.0, -0.45 * s, zb - 0.22 * s), 0.14 * s, M["dark"], verts=18, bev=0.01)
    R.sphere("lens", 0.07 * s, (0.0, -0.45 * s, zb - 0.22 * s), M["glow"], segs=14)
    R.cyl("ant", (0.55 * s, 0.3 * s, zb + 0.55 * s), (0.55 * s, 0.3 * s, zb + 1.15 * s), 0.012 * s, M["steel"], verts=6)
    R.sphere("stat", 0.03 * s, (0.0, 0.74 * s, zb + 0.42 * s), M["status"], segs=10)
