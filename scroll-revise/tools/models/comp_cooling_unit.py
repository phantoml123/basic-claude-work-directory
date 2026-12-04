"""Cooling unit (docs/planet/17-buildings-by-component.md, Battery).

The pump skid of a coolant loop (no fans: in vacuum they would cool nothing; the heat goes to radiator wings,
L14): a steel skid frame on printed pads; two pump sets (motor, coupling guard, pump casing) side by side; a
horizontal heat-exchanger shell on saddles; a small vertical expansion tank; insulated supply and return lines
with valves and handwheels; a control box on a stand with a status light.

Local frame: the skid runs along x, centred on the origin; the ground is z = 0; the lines leave toward +x.
"""
import math

from mathutils import Vector

import real as R

L, W = 3.6, 2.0


def FOOT(**_):
    return (-L / 2 - 0.6, L / 2 + 1.4, -W / 2 - 0.6, W / 2 + 0.6)


VIEWS = {
    "day": ((4.5, -5.0, 2.2), (0.2, 0.0, 0.8), 28, False),
    "night": ((4.5, -5.0, 2.2), (0.2, 0.0, 0.8), 28, True),
    "close": ((1.8, -2.4, 1.3), (-0.4, 0.0, 0.7), 30, False),
}


def build(M):
    hx, hy = L / 2, W / 2
    # skid
    for y in (-hy + 0.08, hy - 0.08):
        R.sweep(f"sk{y}", R.ibeam_section(0.2, 0.12, 0.014, 0.009), Vector((-hx, y, 0.15)), Vector((hx, y, 0.15)), M["truss"], bev=0.004, seg=1)
    for x in (-hx + 0.06, -0.4, 0.8, hx - 0.06):
        R.box(f"skx{x}", x - 0.05, x + 0.05, -hy + 0.08, hy - 0.08, 0.1, 0.25, M["truss"], bev=0.004)
    R.box("deck", -hx + 0.1, hx - 0.1, -hy + 0.1, hy - 0.1, 0.25, 0.27, M["grate"], bev=0.003, seg=1)
    for x in (-hx + 0.3, hx - 0.3):
        for y in (-hy + 0.1, hy - 0.1):
            R.box(f"pad{x}{y}", x - 0.3, x + 0.3, y - 0.3, y + 0.3, -0.15, 0.05, M["printed"], bev=0.01)
    # two pump sets
    for j, y in enumerate((-0.45, 0.45)):
        R.box(f"pb{j}", -1.65, -0.15, y - 0.25, y + 0.25, 0.27, 0.35, M["truss"], bev=0.006)
        R.cyl(f"mot{j}", Vector((-1.6, y, 0.62)), Vector((-0.95, y, 0.62)), 0.22, M["dark"], verts=24, bev=0.01)
        for k in range(8):
            x = -1.55 + k * 0.075
            R.cyl(f"mf{j}{k}", Vector((x, y, 0.62)), Vector((x + 0.02, y, 0.62)), 0.25, M["fins_hs"], verts=24)
        R.box(f"mft{j}", -1.45, -1.1, y - 0.18, y + 0.18, 0.35, 0.42, M["dark"], bev=0.006)
        R.rbox(f"mtb{j}", -1.3, -1.1, y - 0.12, y + 0.12, 0.84, 0.98, M["dark"], radius=0.012, seg=2)
        R.box(f"cg{j}", -0.95, -0.65, y - 0.14, y + 0.14, 0.45, 0.78, M["dark"], bev=0.01)
        R.cyl(f"pc{j}", Vector((-0.65, y, 0.62)), Vector((-0.35, y, 0.62)), 0.26, M["tank"], verts=28, bev=0.012)
        R.cyl(f"pin{j}", Vector((-0.35, y, 0.62)), Vector((-0.1, y, 0.62)), 0.09, M["steel"], verts=16)
        R.cyl(f"pout{j}", Vector((-0.5, y, 0.88)), Vector((-0.5, y, 1.25)), 0.075, M["steel"], verts=16)
        for (p, d) in ((Vector((-0.1, y, 0.62)), Vector((1, 0, 0))), (Vector((-0.5, y, 1.25)), Vector((0, 0, 1)))):
            R.cyl(f"pfl{j}{p.z:.1f}", p - d * 0.02, p + d * 0.02, 0.14, M["dark"], verts=16, bev=0.004)
        R.tube(f"pdis{j}", [Vector((-0.5, y, 1.27)), Vector((-0.5, y, 1.45)), Vector((0.2, y * 0.3, 1.45)), Vector((0.35, y * 0.2, 1.2))], 0.075, M["steel"],
               bend=0.15)
        R.tube(f"psuc{j}", [Vector((-0.08, y, 0.62)), Vector((0.25, y, 0.62)), Vector((0.25, y * 0.4, 0.62)), Vector((0.45, y * 0.4, 0.62))], 0.08, M["steel"],
               bend=0.12)
    # heat exchanger shell on saddles
    R.cyl("hx", Vector((0.3, 0, 0.95)), Vector((1.55, 0, 0.95)), 0.42, M["tank"], verts=32)
    for x in (0.3, 1.55):
        R.lathe(f"hxe{x}", [(0.42, 0.0), (0.36, 0.12 if x > 1 else -0.12), (0.0, 0.16 if x > 1 else -0.16)], M["tank"], centre=(0, 0, 0), verts=32).matrix_world = \
            R.frame_matrix(Vector((x, 0, 0.95)), Vector((0, 1, 0)), Vector((0, 0, 1)), Vector((1, 0, 0)))
    for x in (0.55, 1.3):
        R.hull(f"sad{x}", [Vector((x + dx, y, z)) for dx in (-0.06, 0.06) for (y, z) in ((-0.38, 0.27), (0.38, 0.27), (-0.3, 0.68), (0.3, 0.68))],
               M["truss"], bev=0.004)
    for x in (0.7, 1.15):
        R.cyl(f"hxb{x}", Vector((x - 0.02, 0, 0.95)), Vector((x + 0.02, 0, 0.95)), 0.44, M["dark"], verts=32)
    # expansion tank
    R.cyl("xt", Vector((-1.4, 0.0, 1.1)), Vector((-1.4, 0.0, 1.7)), 0.2, M["tank"], verts=24, bev=0.02)
    R.sphere("xtt", 0.2, Vector((-1.4, 0.0, 1.7)), M["tank"], segs=24, half=True)
    for a in (0, 2.1, 4.2):
        R.cyl(f"xl{a}", Vector((-1.4 + 0.18 * math.cos(a), 0.18 * math.sin(a), 0.27)), Vector((-1.4 + 0.18 * math.cos(a), 0.18 * math.sin(a), 1.12)), 0.02,
              M["truss"], verts=8)
    R.tube("xpipe", [Vector((-1.4, 0.0, 1.1)), Vector((-1.4, 0.0, 1.0)), Vector((-0.75, 0.0, 1.0)), Vector((-0.75, 0.0, 0.66))], 0.03, M["steel"], bend=0.1)
    # insulated lines out to +x, with valves
    for k, (y, z) in enumerate(((-0.55, 1.2), (0.55, 0.6))):
        start = Vector((1.55, 0.0, 0.95)) if k == 0 else Vector((0.45, 0.16, 0.62))
        R.tube(f"line{k}", [start + Vector((0.1, 0, 0)), Vector((1.75, y * 0.4, 0.95 if k == 0 else 0.6)), Vector((hx + 0.2, y, z)),
                            Vector((hx + 1.3, y, z))], 0.09, M["blanket"], bend=0.2)
        v = Vector((hx + 0.6, y, z))
        R.cyl(f"vb{k}", v - Vector((0.09, 0, 0)), v + Vector((0.09, 0, 0)), 0.13, M["dark"], verts=16, bev=0.01)
        R.cyl(f"vs{k}", v, v + Vector((0, 0, 0.3)), 0.022, M["steel"], verts=8)
        R.cyl(f"vh{k}", v + Vector((0, 0, 0.3)), v + Vector((0, 0, 0.33)), 0.14, M["dark"], verts=20, bev=0.006)
    # control box on a stand
    R.box("cbs", -hx - 0.35, -hx - 0.29, -0.05, 0.05, 0.0, 1.2, M["truss"], bev=0.004)
    R.rbox("cb", -hx - 0.5, -hx - 0.14, -0.3, 0.3, 0.9, 1.5, M["dark"], radius=0.015, seg=2)
    R.cyl("cbst", Vector((-hx - 0.5, 0.2, 1.4)), Vector((-hx - 0.506, 0.2, 1.4)), 0.012, M["status"], verts=10)
    R.tube("cbc", [Vector((-hx - 0.3, 0.2, 0.9)), Vector((-hx - 0.3, 0.2, 0.45)), Vector((-1.5, 0.45, 0.45)), Vector((-1.2, 0.45, 0.88))], 0.02, M["rubber"],
           bend=0.1)
