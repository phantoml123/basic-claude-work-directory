"""Launch platform (docs/planet/17-buildings-by-component.md, Launch Complex).

A rectangular printed platform over a flame trench: printed walls in layers with a chamfered deck edge; the deck in
sintered slabs scorched round the opening; a square flame hole with a steel collar; four hold-down clamps round it;
a deflector wedge in the trench below, its faces steel-lined; the trench running out under one side; edge lights;
a stair and a vehicle ramp; umbilical plates and cable pits on the deck.

Local frame: the flame hole is centred on the origin; the deck top is at z = DECK; the trench runs out toward +y.
"""
from mathutils import Vector

import real as R
import fittings as F

L, W = 22.0, 18.0
DECK = 4.0
HOLE = 3.2          # half-width of the flame hole


def FOOT(**_):
    return (-L / 2 - 1.5, L / 2 + 1.5, -W / 2 - 6.0, W / 2 + 1.0)


VIEWS = {
    "day": ((28.0, -30.0, 12.0), (0.0, 0.0, 2.0), 26, False),
    "night": ((28.0, -30.0, 12.0), (0.0, 0.0, 2.0), 26, True),
    "trench": ((6.0, W / 2 + 14.0, 2.0), (0.0, W / 2 - 2.0, 1.0), 26, False),
}


def build(M):
    hl, hw = L / 2, W / 2
    # walls around three sides and the trench sides
    ring = [(-hl, -hw), (hl, -hw), (hl, hw), (HOLE + 0.6, hw), (HOLE + 0.6, -HOLE - 0.6), (-HOLE - 0.6, -HOLE - 0.6), (-HOLE - 0.6, hw), (-hl, hw)]
    R.extrude("mass", ring, -0.4, DECK - 0.3, M["printed"], axis="z", bev=0.03)
    # the deck slabs, the hole collar, the clamps
    n = 0
    for x0 in [-hl + 3.0 * i for i in range(int(L / 3.0))]:
        for y0 in [-hw + 3.0 * j for j in range(int(W / 3.0))]:
            cx, cy = x0 + 1.5, y0 + 1.5
            if abs(cx) < HOLE + 0.6 and abs(cy) < HOLE + 0.6:
                continue
            R.box(f"slab{n}", x0 + 0.02, x0 + 2.98, y0 + 0.02, y0 + 2.98, DECK - 0.3, DECK, M["apron"], bev=0.02)
            n += 1
    h0, h1 = HOLE, HOLE + 0.6
    for (a, b, c, d) in ((-h1, h1, -h1, -h0), (-h1, h1, h0, h1), (-h1, -h0, -h0, h0), (h0, h1, -h0, h0)):
        R.box(f"collar{a:.1f}{c:.1f}", a, b, c, d, DECK - 0.4, DECK + 0.08, M["steel"], bev=0.01)
    for y in (h1 + 1.5, h1 + 4.5):
        R.box(f"tbeam{y:.1f}", -h1 - 0.3, h1 + 0.3, y - 0.25, y + 0.25, DECK - 1.1, DECK - 0.3, M["truss"], bev=0.01)
    for (sx, sy) in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
        p = Vector((sx * (HOLE + 1.4), sy * (HOLE + 1.4) if sy < 0 else HOLE + 1.4, DECK))
        R.box(f"clamp{sx}{sy}", p.x - 0.5, p.x + 0.5, p.y - 0.5, p.y + 0.5, DECK, DECK + 0.9, M["dark"], bev=0.04)
        R.hull(f"clampj{sx}{sy}", [Vector((p.x - sx * dx, p.y - sy * dy, DECK + z)) for dx in (0.3, 0.9) for dy in (0.3, 0.9) for z in (0.7, 1.0)],
               M["steel"], bev=0.02)
    # trench: a deflector wedge below the hole, lined with steel
    R.hull("wedge", [Vector((x, y, z)) for x in (-HOLE - 0.4, HOLE + 0.4) for (y, z) in ((-HOLE - 0.5, -0.4), (-HOLE - 0.5, DECK - 1.6), (HOLE + 3.0, -0.4))],
           M["printed"], bev=0.03)
    R.hull("liner", [Vector((x, y, z)) for x in (-HOLE - 0.3, HOLE + 0.3) for (y, z) in ((-HOLE - 0.45, DECK - 1.55), (HOLE + 2.95, -0.35))] +
           [Vector((x, y, z)) for x in (-HOLE - 0.3, HOLE + 0.3) for (y, z) in ((-HOLE - 0.4, DECK - 1.65), (HOLE + 2.9, -0.45))], M["nozzle"], bev=0.01)
    # edge lights, stair, ramp, umbilical plates
    for i in range(int(L / 2.0) + 1):
        x = -hl + 0.3 + i * (L - 0.6) / int(L / 2.0)
        for y in (-hw + 0.3, hw - 0.3):
            R.cyl(f"el{i}{y:.0f}", (x, y, DECK), (x, y, DECK + 0.05), 0.07, M["edge"], verts=12)
    F.stair("stair", (hl - 1.2, -hw - 0.05, DECK), (0, -1), 0.0, M, width=1.2)
    R.hull("ramp", [Vector((x, y, z)) for x in (-hl + 1.0, -hl + 5.0) for (y, z) in ((-hw, DECK - 0.02), (-hw - 14.0, 0.0), (-hw - 14.0, -0.4), (-hw, -0.4))],
           M["sinter"], bev=0.03)
    for (x, y) in ((HOLE + 3.0, -2.0), (HOLE + 3.0, 1.0)):
        R.box(f"up{x}{y}", x - 0.6, x + 0.6, y - 0.6, y + 0.6, DECK, DECK + 0.08, M["truss"], bev=0.01)
        for (dx, dy) in ((-0.45, -0.45), (0.45, -0.45), (-0.45, 0.45), (0.45, 0.45)):
            R.bolt(f"upb{x}{y}{dx}{dy}", (x + dx, y + dy, DECK + 0.08), (0, 0, 1), M, size=0.03)
