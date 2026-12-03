"""Opening hangar (docs/planet/17-buildings-by-component.md, Survey Hangar).

A hangar for survey drones whose roof opens like a pair of doors: a skirt and walls in the house style, with a
cornice; two roof leaves, each a ribbed armoured panel hinged along a long wall's top, standing open on hydraulic
rams; inside (seen only from above, through the open roof) a printed floor with drone pads marked by flush lines
and edge lights, a gantry rail along one side, downlights; an airlock on one end; beacons on the leaves' tips.

Local frame: the hangar runs along x, centred on the origin; its leaves hinge along y = -W/2 and +W/2.
"""
import math

from mathutils import Matrix, Vector

import real as R
import fittings as F
import comp_airlock

L, W, H = 24.0, 15.0, 7.0
OPEN = 150.0        # how far the leaves stand open (degrees): folded back outward like a clamshell, the bay clear


def FOOT(**_):
    return (-L / 2 - 2.5, L / 2 + 1.0, -W / 2 - 1.5, W / 2 + 1.5)


VIEWS = {
    "day": ((24.0, -28.0, 16.0), (0.0, 0.0, 4.0), 26, False),
    "night": ((24.0, -28.0, 16.0), (0.0, 0.0, 4.0), 26, True),
    "top": ((6.0, -10.0, 22.0), (0.0, 0.0, 1.0), 28, False),
}


def build(M, pads=3):
    hl, hw = L / 2, W / 2
    # walls: outer skin, inner dark face, cornice
    for sy in (-1, 1):
        a, b = sorted((sy * hw, sy * (hw - 0.6)))
        R.box(f"lwall{sy}", -hl, hl, a, b, 0.0, H, M["wall"], bev=0.02)
        a, b = sorted((sy * (hw + 0.5), sy * hw))
        R.box(f"skirt{sy}", -hl, hl, a, b, 0.0, 1.5, M["skirt"], bev=0.02)
        a, b = sorted((sy * (hw + 0.2), sy * (hw - 0.7)))
        R.box(f"corn{sy}", -hl - 0.2, hl + 0.2, a, b, H, H + 0.35, M["dark"], bev=0.02)
    for sx in (-1, 1):
        a, b = sorted((sx * hl, sx * (hl - 0.6)))
        R.box(f"ewall{sx}", a, b, -hw, hw, 0.0, H, M["wall"], bev=0.02)
        a, b = sorted((sx * (hl + 0.2), sx * (hl - 0.7)))
        R.box(f"ecorn{sx}", a, b, -hw - 0.2, hw + 0.2, H, H + 0.35, M["dark"], bev=0.02)
    # floor, pads, rail, lights
    R.box("floor", -hl + 0.6, hl - 0.6, -hw + 0.6, hw - 0.6, 0.0, 0.15, M["sinter"], bev=0.01)
    for k in range(pads):
        x = -hl + L * (k + 0.5) / pads
        R.box(f"pad{k}", x - 2.6, x + 2.6, -2.6, 2.6, 0.15, 0.22, M["apron"], bev=0.01)
        for (a, b, c, d) in ((x - 2.5, x + 2.5, -2.5, -2.38), (x - 2.5, x + 2.5, 2.38, 2.5), (x - 2.5, x - 2.38, -2.5, 2.5), (x + 2.38, x + 2.5, -2.5, 2.5)):
            R.box(f"pm{k}{a:.1f}{c:.1f}", a, b, c, d, 0.22, 0.224, M["apron_mark"], bev=0.0)
        for (dx, dy) in ((-2.3, -2.3), (2.3, -2.3), (-2.3, 2.3), (2.3, 2.3)):
            R.cyl(f"pl{k}{dx}{dy}", (x + dx, dy, 0.22), (x + dx, dy, 0.25), 0.06, M["edge"], verts=12)
    R.box("grail", -hl + 0.6, hl - 0.6, hw - 1.4, hw - 1.2, 5.6, 5.8, M["truss"], bev=0.006)
    for x in (-hl * 0.66, 0.0, hl * 0.66):
        R.spot(f"dl{x:.0f}", (x, hw - 1.3, 5.5), (0, -0.4, -1), 700, size_deg=110, blend=0.7, radius=0.2)
        R.cyl(f"dlb{x:.0f}", (x, hw - 1.3, 5.6), (x, hw - 1.3, 5.45), 0.18, M["downlight"], verts=16)
    # roof leaves on hinges, open on rams
    lw = hw - 0.2            # leaf width (each spans half the roof)
    for sy in (-1, 1):
        hinge = Vector((0.0, sy * (hw - 0.25), H + 0.35))
        ang = math.radians(OPEN)
        across = Vector((0.0, -sy * math.cos(ang), math.sin(ang)))    # from the hinge toward the leaf's free edge
        u = Vector((-sy, 0.0, 0.0))
        normal = u.cross(across)
        frame = R.frame_matrix(hinge, u, across, normal)
        with R.group(f"leaf{sy}", matrix=frame):
            R.box(f"lf{sy}", -hl - 0.2, hl + 0.2, 0.0, lw, 0.0, 0.35, M["armour"], bev=0.03)
            for i in range(9):
                x = -hl + L * i / 8
                R.box(f"lr{sy}{i}", x - 0.15, x + 0.15, 0.1, lw - 0.1, 0.35, 0.65, M["pier"], bev=0.01)
            R.box(f"ledge{sy}", -hl - 0.2, hl + 0.2, lw - 0.3, lw, -0.15, 0.65, M["dark"], bev=0.02)
            for x in (-hl - 0.1, hl + 0.1):
                F.beacon(f"lbc{sy}{x:.0f}", (x, lw - 0.15, 0.65), M, size=1.2)
        for x in (-hl * 0.5, hl * 0.5):
            base = Vector((x, sy * (hw + 0.85), H - 2.4))
            a, b = sorted((sy * hw, sy * (hw + 1.0)))
            R.box(f"rbr{sy}{x:.0f}", x - 0.25, x + 0.25, a, b, H - 2.75, H - 2.25, M["truss"], bev=0.01)
            tip = hinge + across * (lw * 0.45)
            R.cyl(f"ram{sy}{x:.0f}", base, base + (tip - base) * 0.55, 0.12, M["dark"], verts=16, bev=0.01)
            R.cyl(f"rod{sy}{x:.0f}", base + (tip - base) * 0.55, tip, 0.06, M["chrome"], verts=12)
        for x in [-hl + L * i / 6 for i in range(7)]:
            R.cyl(f"hg{sy}{x:.0f}", (x - 0.25, hinge.y, hinge.z), (x + 0.25, hinge.y, hinge.z), 0.14, M["steel"], verts=14)
    # airlock on the -x end
    with R.group("airlock", matrix=R.frame_matrix(Vector((-hl, -2.5, 0.0)), Vector((0, -1, 0)), Vector((1, 0, 0)), Vector((0, 0, 1)))):
        comp_airlock.build(M, fl=1.6)
