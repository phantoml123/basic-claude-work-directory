"""Cutter mast (docs/planet/17-buildings-by-component.md, Regolith Bore and Ore Mine).

A telescopic mast hanging from a gantry trolley into a pit: three nested square sections (each with guide rollers
at its lip and a wear band), hydraulic hoses looping down the side, a suction hose to carry the cut regolith up,
and at the foot an enclosed cutter head: a shroud round a horizontal cutter drum, ribbed, with a skirt of dark
curtain strips and a slot of cool white light where it works the ground.

Local frame: the mast hangs on the z axis from z = top down to z = foot (the shroud's skirt).
"""
from mathutils import Vector

import real as R

SECTIONS = (0.62, 0.49, 0.37)     # half-widths, outer to inner


def FOOT(**_):
    return (-2.0, 2.0, -2.0, 2.0)


def VIEWS(top=12.0, foot=0.2, **_):
    return {"day": ((6.0, -8.0, 4.0), (0.0, 0.0, (top + foot) / 2), 26, False),
            "night": ((6.0, -8.0, 4.0), (0.0, 0.0, (top + foot) / 2), 26, True),
            "head": ((3.2, -3.6, foot + 1.6), (0.0, 0.0, foot + 0.8), 30, False)}


def build(M, top=12.0, foot=0.2):
    head_h = 1.5
    z_head = foot + head_h          # top of the head
    span = top - z_head
    lengths = (span * 0.42, span * 0.4, span * 0.36)
    z = top + 0.4
    for k, (hw, ln) in enumerate(zip(SECTIONS, lengths)):
        z0 = z - ln - (0.0 if k < 2 else 0.0)
        if k == 2:
            z0 = z_head - 0.1
        R.box(f"sec{k}", -hw, hw, -hw, hw, z0, z, M["tank"] if k == 1 else M["truss"], bev=0.03)
        R.box(f"wear{k}", -hw - 0.02, hw + 0.02, -hw - 0.02, hw + 0.02, z0 + 0.05, z0 + 0.3, M["dark"], bev=0.01)
        if k < 2:
            for sx in (-1, 1):
                for sy in (-1, 1):
                    R.cyl(f"rol{k}{sx}{sy}", (sx * (hw - 0.05), sy * (hw + 0.07), z0 + 0.15), (sx * (hw - 0.25), sy * (hw + 0.07), z0 + 0.15),
                          0.06, M["steel"], verts=12)
        for j in range(int(ln / 1.2)):
            zz = z - 0.6 - j * 1.2
            R.box(f"rib{k}{j}", -hw - 0.012, hw + 0.012, -hw - 0.012, hw + 0.012, zz - 0.03, zz + 0.03, M["dark"], bev=0.004)
        z = z0 + 0.7
    # hoses down the +x side, suction hose down the -x side
    for k, dy in enumerate((-0.18, 0.0)):
        R.tube(f"hyd{k}", [Vector((0.7, dy, top + 0.2)), Vector((1.15 + 0.15 * k, dy, top - 1.5)), Vector((1.15 + 0.15 * k, dy, (top + z_head) / 2)),
                           Vector((0.55, dy, z_head + 0.6)), Vector((0.42, dy, z_head + 0.2))], 0.03, M["rubber"], bend=0.6)
    R.tube("suction", [Vector((-0.8, 0.0, top + 0.3)), Vector((-1.25, 0.0, top - 1.5)), Vector((-1.25, 0.0, z_head + 2.0)),
                       Vector((-1.0, 0.0, z_head + 0.4))], 0.17, M["rubber"], bend=0.7)
    for zz in [z_head + 2.5 + i * 2.2 for i in range(int((top - z_head - 3.0) / 2.2))]:
        R.box(f"sclamp{zz:.1f}", -1.35, -0.6, -0.08, 0.08, zz - 0.05, zz + 0.05, M["truss"], bev=0.004)
    # the cutter head
    hz0 = foot
    R.box("hplate", -0.95, 0.95, -0.85, 0.85, z_head - 0.18, z_head, M["truss"], bev=0.02)
    R.hull("shroud", [Vector((x, y, z)) for x in (-1.25, 1.25) for (y, z) in ((-1.05, hz0 + 0.18), (1.05, hz0 + 0.18), (-0.8, z_head - 0.18), (0.8, z_head - 0.18))],
           M["armour"], bev=0.06)
    for x in (-1.05, -0.35, 0.35, 1.05):
        R.hull(f"srib{x}", [Vector((xx, y, z)) for xx in (x - 0.05, x + 0.05) for (y, z) in ((-1.1, hz0 + 0.18), (1.1, hz0 + 0.18), (-0.85, z_head - 0.2),
                                                                                          (0.85, z_head - 0.2))], M["dark"], bev=0.01)
    R.cyl("drumcap", Vector((-1.3, 0, hz0 + 0.65)), Vector((1.3, 0, hz0 + 0.65)), 0.42, M["dark"], verts=28, bev=0.02)
    R.box("glow", -1.15, 1.15, -0.95, 0.95, hz0 + 0.1, hz0 + 0.18, M["glow"], bev=0.0)
    for i in range(18):
        x = -1.2 + 2.4 * i / 17
        for sy in (-1, 1):
            R.box(f"cur{i}{sy}", x - 0.055, x + 0.055, sy * 1.08 - 0.01, sy * 1.08 + 0.01, hz0, hz0 + 0.22, M["rubber"], bev=0.0)
    for i in range(9):
        y = -0.95 + 1.9 * i / 8
        for sx in (-1, 1):
            R.box(f"cue{i}{sx}", sx * 1.28 - 0.01, sx * 1.28 + 0.01, y - 0.09, y + 0.09, hz0, hz0 + 0.22, M["rubber"], bev=0.0)
    R.spot("hlight", (0, 0, hz0 + 0.12), (0, 0, -1), 300, size_deg=150, blend=0.9, radius=0.6, colour=(0.8, 0.92, 1.0))
