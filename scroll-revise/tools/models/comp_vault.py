"""Vault (docs/planet/17-buildings-by-component.md, Storage Silo and Vault).

A low armoured store for the valuable things (components, rare metals): a printed plinth; walls that batter back
like a bunker's, clad in heavy armour plates with flush seams, stiffened by buttress ribs; a thick roof slab with
a dark coping; lit slots along both long walls (a frosted strip glowing softly in a deep dark frame); the vehicle
door (L6) at one end and an armoured personnel door at the other; vents, an antenna and beacons on the roof.

Local frame: the vault runs along x, centred on the origin; the vehicle door faces +x.
"""
from mathutils import Vector

import real as R
import fittings as F
import comp_vehicle_door as VD

L, W, H = 22.0, 11.0, 4.6
BAT = 0.9           # how far the walls lean back over their height
ZP = 0.4


def FOOT(**_):
    return (-L / 2 - 1.5, L / 2 + 3.0, -W / 2 - 1.5, W / 2 + 1.5)


VIEWS = {
    "day": ((24.0, -22.0, 6.0), (0.0, 0.0, 2.2), 26, False),
    "night": ((24.0, -22.0, 6.0), (0.0, 0.0, 2.2), 26, True),
    "slots": ((4.0, -10.5, 2.2), (0.0, -5.0, 2.6), 28, False),
}


def build(M):
    hl, hw = L / 2, W / 2
    R.box("plinth", -hl - 0.8, hl + 0.8, -hw - 0.8, hw + 0.8, -0.3, ZP, M["printed"], bev=0.03)
    prof = [(-hw, ZP), (hw, ZP), (hw - BAT, ZP + H), (-hw + BAT, ZP + H)]
    R.extrude("body", prof, -hl, hl, M["armour"], bev=0.04)
    R.extrude("roof", [(-hw + BAT - 0.3, ZP + H), (hw - BAT + 0.3, ZP + H), (hw - BAT + 0.3, ZP + H + 0.45), (-hw + BAT - 0.3, ZP + H + 0.45)],
              -hl - 0.3, hl + 0.3, M["pier"], bev=0.03)
    R.extrude("coping", [(-hw + BAT - 0.35, ZP + H + 0.45), (hw - BAT + 0.35, ZP + H + 0.45), (hw - BAT + 0.35, ZP + H + 0.6),
                         (-hw + BAT - 0.35, ZP + H + 0.6)], -hl - 0.35, hl + 0.35, M["dark"], bev=0.02)
    # buttress ribs and lit slots on both long walls
    nb = 6
    for i in range(nb + 1):
        x = -hl + L * i / nb
        for sy in (-1, 1):
            R.extrude(f"rib{i}{sy}", [(sy * hw, ZP), (sy * (hw + 0.7), ZP), (sy * (hw - BAT + 0.2), ZP + H), (sy * (hw - BAT), ZP + H)],
                      x - 0.3, x + 0.3, M["pier"], bev=0.02)
    for i in range(nb):
        xc = -hl + L * (i + 0.5) / nb
        for sy in (-1, 1):
            zs = ZP + H * 0.62
            y = sy * (hw - BAT * 0.62)
            n = Vector((0, sy, BAT / H)).normalized()
            with R.group(f"slot{i}{sy}", matrix=R.frame_matrix(Vector((xc, y, zs)), Vector((1, 0, 0)), Vector((0, -sy * BAT / H, 1)).normalized(), n)):
                R.box(f"sfr{i}{sy}", -1.25, 1.25, -0.28, 0.28, -0.06, 0.06, M["dark"], bev=0.01)
                R.box(f"sbl{i}{sy}", -1.1, 1.1, -0.15, 0.15, 0.065, 0.075, M["backlight"], bev=0.0)
                R.box(f"sfg{i}{sy}", -1.1, 1.1, -0.15, 0.15, 0.08, 0.095, M["frost"], bev=0.0)
                for x in (-0.37, 0.37):
                    R.box(f"sm{i}{sy}{x}", x - 0.03, x + 0.03, -0.15, 0.15, 0.06, 0.1, M["dark"], bev=0.0)
    # vehicle door on +x, personnel door on -x
    with R.group("vdoor", matrix=R.frame_matrix(Vector((hl, 0, ZP)), Vector((0, 1, 0)), Vector((-1, 0, 0)), Vector((0, 0, 1)))):
        VD.build(M, w=5.0, h=3.8, z0=0.0, depth=0.9)
    with R.group("pdoor", matrix=R.frame_matrix(Vector((-hl, 2.5, ZP)), Vector((0, -1, 0)), Vector((1, 0, 0)), Vector((0, 0, 1)))):
        R.box("pdf", -0.8, 0.8, -0.6, 0.05, 0.0, 2.6, M["dark"], bev=0.02)
        R.box("pdl", -0.55, 0.55, -0.62, -0.56, 0.05, 2.3, M["armour"], bev=0.01)
        R.box("pds", -0.55, 0.55, -0.63, -0.6, 2.33, 2.37, M["strip"], bev=0.0)
        F.floodlamp("pdlamp", (0.0, -0.85, 2.85), (0, -0.5, -0.85), M, energy=300)
    # roof
    zr = ZP + H + 0.6
    for x in (-hl * 0.55, hl * 0.1):
        R.box(f"vent{x:.0f}", x - 0.8, x + 0.8, -0.6, 0.6, zr, zr + 0.7, M["dark"], bev=0.03)
    R.cyl("ant", (hl * 0.5, 1.5, zr), (hl * 0.5, 1.5, zr + 3.0), 0.03, M["steel"], verts=8)
    for x in (-hl + 0.5, hl - 0.5):
        F.beacon(f"bc{x:.0f}", (x, 0.0, zr), M, size=1.4)
