"""Process plant (docs/planet/17-buildings-by-component.md, Regolith Bore and Ore Mine).

An open-fronted steel building where cut regolith is sorted: I-beam columns on printed pads in three bays, beams at
two floor levels and the roof; the back and sides clad, the top of the front closed by a fascia, the rest of the
front open on the machinery: a feed hopper at the top where the conveyor comes in, a vibrating screen on springs
with its motor, two product hoppers with gate valves and chutes onto an outfeed belt; grating floors with
railings, a stair, downlights under the beams.

Local frame: the plant stands on x = -L/2..L/2, y = -D/2..D/2 with its open front toward -y; the feed comes in
through the west (-x) wall at the top.
"""
from mathutils import Vector

import real as R
import fittings as F

L, D, H = 15.0, 8.0, 10.0
FLOORS = (4.0, 7.0)


def FOOT(**_):
    return (-L / 2 - 0.8, L / 2 + 0.8, -D / 2 - 1.5, D / 2 + 0.8)


VIEWS = {
    "day": ((13.0, -19.0, 5.0), (0.0, 0.0, 4.5), 26, False),
    "night": ((13.0, -19.0, 5.0), (0.0, 0.0, 4.5), 26, True),
    "inside": ((3.0, -9.0, 4.6), (-1.5, 0.0, 4.8), 26, False),
}


def hopper(name, cx, cy, z_top, z_bot, top, bot, M):
    pts = [Vector((cx + sx * top, cy + sy * top, z_top)) for sx in (-1, 1) for sy in (-1, 1)]
    pts += [Vector((cx + sx * bot, cy + sy * bot, z_bot)) for sx in (-1, 1) for sy in (-1, 1)]
    R.hull(name, pts, M["tank"], bev=0.02)
    R.box(name + "rim", cx - top - 0.06, cx + top + 0.06, cy - top - 0.06, cy + top + 0.06, z_top, z_top + 0.12, M["truss"], bev=0.008)
    R.box(name + "gate", cx - bot - 0.06, cx + bot + 0.06, cy - bot - 0.06, cy + bot + 0.06, z_bot - 0.35, z_bot, M["dark"], bev=0.01)
    R.cyl(name + "act", (cx + bot + 0.06, cy, z_bot - 0.18), (cx + bot + 0.7, cy, z_bot - 0.18), 0.06, M["steel"], verts=12)


def build(M):
    hx, hy = L / 2, D / 2
    xs = [-hx, -hx / 3, hx / 3, hx]
    ys = [-hy, hy]
    sec = R.ibeam_section(0.35, 0.25, 0.022, 0.014)
    for x in xs:
        for y in ys:
            R.sweep(f"col{x:.1f}{y}", sec, Vector((x, y, 0.05)), Vector((x, y, H)), M["truss"], up=(1, 0, 0), bev=0.004, seg=1)
            R.box(f"bp{x:.1f}{y}", x - 0.3, x + 0.3, y - 0.3, y + 0.3, 0.0, 0.05, M["truss"], bev=0.005)
            R.box(f"pd{x:.1f}{y}", x - 0.45, x + 0.45, y - 0.45, y + 0.45, -0.3, 0.0, M["printed"], bev=0.012)
    for z in FLOORS + (H,):
        for x in xs:
            R.sweep(f"bx{x:.1f}{z}", sec, Vector((x, -hy, z)), Vector((x, hy, z)), M["truss"], bev=0.004, seg=1)
        for y in ys:
            R.sweep(f"by{y}{z}", sec, Vector((-hx, y, z)), Vector((hx, y, z)), M["truss"], bev=0.004, seg=1)
    # cladding: back, sides, roof, front fascia
    R.box("back", -hx, hx, hy + 0.18, hy + 0.3, 0.0, H + 0.2, M["wall"], bev=0.01)
    for sx in (-1, 1):
        R.box(f"side{sx}", sx * hx + (0.18 if sx > 0 else -0.3), sx * hx + (0.3 if sx > 0 else -0.18), -hy, hy + 0.3, 0.0, H + 0.2, M["wall"], bev=0.01)
    R.box("roof", -hx - 0.4, hx + 0.4, -hy - 0.4, hy + 0.5, H + 0.2, H + 0.45, M["roof"], bev=0.02)
    R.box("fascia", -hx - 0.3, hx + 0.3, -hy - 0.3, -hy - 0.18, H - 1.6, H + 0.2, M["upper"], bev=0.01)
    R.box("skirt", -hx - 0.3, hx + 0.3, -hy - 0.3, -hy - 0.18, 0.0, 0.5, M["skirt"], bev=0.01)
    # feed opening in the west wall, with its hood
    R.box("feedhood", -hx - 1.3, -hx - 0.3, -0.8, 0.8, H - 2.4, H - 0.9, M["armour"], bev=0.03)
    # floors
    for z in FLOORS:
        R.box(f"floor{z}", -hx + 0.2, hx - 0.2, -hy + 0.2, hy - 0.2, z + 0.12, z + 0.16, M["grate"], bev=0.003, seg=1)
        F.railing(f"fr{z}", [(-hx + 0.25, -hy + 0.25), (hx - 0.25, -hy + 0.25)], z + 0.16, M, spacing=1.25)
    # machinery
    hopper("feed", -hx + 2.4, 0.3, H - 0.8, FLOORS[1] + 0.9, 1.6, 0.35, M)
    # vibrating screen on springs over the second floor
    scr = [Vector((x, y, z)) for (x, z) in ((-hx + 1.6, 6.5), (hx - 5.5, 5.8)) for y in (-1.0, 1.4) for dz in (0.0,)]
    R.hull("screen", [p + Vector((0, 0, dz)) for p in scr for dz in (0.0, 0.55)], M["armour"], bev=0.03)
    R.hull("screenlip", [p + Vector((0, 0, dz)) for p in scr for dz in (0.5, 0.62)], M["dark"], bev=0.01)
    for (x, z) in ((-hx + 2.0, 6.45), (hx - 6.0, 5.8)):
        for y in (-0.9, 1.3):
            R.cyl(f"spr{x:.1f}{y}", (x, y, FLOORS[0] + 0.16), (x, y, z), 0.09, M["dark"], verts=12)
            R.cyl(f"sprc{x:.1f}{y}", (x, y, z - 0.55), (x, y, z - 0.05), 0.14, M["steel"], verts=14)
    R.cyl("smot", (hx - 6.8, -1.3, 6.3), (hx - 6.8, -2.0, 6.3), 0.24, M["dark"], verts=20, bev=0.01)
    for k, cx in enumerate((-hx + 3.2, hx - 4.2)):
        hopper(f"prod{k}", cx, 0.4, FLOORS[0] - 0.1, 1.9, 1.3, 0.3, M)
        for sx in (-1, 1):
            for sy in (-1, 1):
                R.box(f"hl{k}{sx}{sy}", cx + sx * 1.2 - 0.07, cx + sx * 1.2 + 0.07, 0.4 + sy * 1.2 - 0.07, 0.4 + sy * 1.2 + 0.07, 0.05, FLOORS[0] - 0.1,
                      M["truss"], bev=0.005)
        R.hull(f"chute{k}", [Vector((cx + sx * 0.3, 0.4 + sy * 0.3, 1.55)) for sx in (-1, 1) for sy in (-1, 1)] +
               [Vector((cx + sx * 0.4, -1.5 + sy * 0.3, 1.15)) for sx in (-1, 1) for sy in (-1, 1)], M["dark"], bev=0.01)
    # outfeed belt along the front, out through the east wall
    R.box("belt_frame", -hx + 1.0, hx + 3.0, -1.95, -1.05, 0.55, 0.8, M["truss"], bev=0.006)
    R.box("belt", -hx + 1.0, hx + 3.0, -1.9, -1.1, 0.8, 0.86, M["rubber"], bev=0.004)
    for x in [-hx + 1.5 + 1.5 * i for i in range(int((L + 1.5) / 1.5))]:
        R.box(f"bleg{x:.1f}", x - 0.04, x + 0.04, -1.9, -1.1, 0.0, 0.55, M["truss"], bev=0.004)
    # stair to the first floor
    F.stair("stair", (hx - 1.0, hy - 1.0, FLOORS[0] + 0.16), (0, -1), 0.0, M, width=0.9)
    # downlights
    for x in (-hx * 2 / 3, 0.0, hx * 2 / 3):
        for z in FLOORS + (H,):
            R.cyl(f"dl{x:.1f}{z}", (x, -hy + 1.0, z - 0.18), (x, -hy + 1.0, z - 0.26), 0.16, M["downlight"], verts=16)
            R.spot(f"dls{x:.1f}{z}", (x, -hy + 1.0, z - 0.3), (0, 0, -1), 300, size_deg=120, blend=0.7, radius=0.1)
