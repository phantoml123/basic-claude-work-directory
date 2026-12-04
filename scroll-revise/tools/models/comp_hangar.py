"""Assembly hangar (docs/planet/17-buildings-by-component.md, Assembler).

A large hall under a barrel vault: a skirt of angled plates; low side walls carrying the vault; the vault clad in
seamed panels with a dark arched rib outside every bay, bolted to shoes at the eaves; a row of frosted lights glowing
in the vault's flanks (no interiors seen); end walls of panels behind a frame of piers, the front one carrying the
vehicle door (L6) and a personnel airlock; a ridge walkway with railings, vents and beacons.

Local frame: the hall runs along x from -length/2 to length/2, centred on y = 0; its front (door) end faces -x.
"""
import math

from mathutils import Vector

import real as R
import fittings as F
import comp_vehicle_door as VD

W = 22.0            # width
ZW = 5.0            # top of the side walls (vault springing)
RISE = 9.5          # vault rise above the springing


def FOOT(length=36.0, **_):
    return (-length / 2 - 3.5, length / 2 + 1.0, -W / 2 - 1.5, W / 2 + 1.5)


def VIEWS(length=36.0, **_):
    return {"day": ((length * 0.2 - 24.0, -34.0, 9.0), (0.0, 0.0, 6.5), 26, False),
            "night": ((length * 0.2 - 24.0, -34.0, 9.0), (0.0, 0.0, 6.5), 26, True),
            "door": ((-length / 2 - 16.0, -9.0, 3.0), (-length / 2, 0.0, 4.5), 26, False)}


def vault(t, grow=0.0):
    """(y, z) on the vault at t = 0 (south springing) .. 1 (north springing): an elliptical arch."""
    a = math.pi * t
    return (-(W / 2 + grow) * math.cos(a), ZW + (RISE + grow) * math.sin(a))


def strip(t0, t1, g0, g1, n=6):
    """A strip of the vault between t0 and t1, from grow g0 to g1, as a (y, z) polygon."""
    outer = [vault(t0 + (t1 - t0) * k / n, g1) for k in range(n + 1)]
    inner = [vault(t0 + (t1 - t0) * k / n, g0) for k in range(n + 1)]
    return outer + inner[::-1]


def vault_z(y):
    c = max(-1.0, min(1.0, y / (W / 2)))
    return ZW + RISE * math.sqrt(1 - c * c)


def build(M, length=36.0, bay=4.0):
    hl = length / 2
    # skirt and side walls
    for sy in (-1, 1):
        a, b = sorted((sy * (W / 2 + 0.6), sy * W / 2))
        R.box(f"skirt{sy}", -hl, hl, a, b, 0.0, 1.4, M["skirt"], bev=0.02)
        a, b = sorted((sy * W / 2, sy * (W / 2 - 0.5)))
        R.box(f"wall{sy}", -hl, hl, a, b, 1.4, ZW, M["wall"], bev=0.02)
    # vault shell
    R.extrude("vault", strip(0.0, 1.0, -0.4, 0.0, n=40), -hl, hl, M["upper"], bev=0.02)
    # ribs outside every bay, on shoes at the eaves
    nb = int(length / bay)
    for i in range(nb + 1):
        x = -hl + length * i / nb
        R.extrude(f"rib{i}", strip(0.0, 1.0, 0.0, 0.45, n=40), x - 0.22, x + 0.22, M["pier"], bev=0.02)
        for sy in (-1, 1):
            a, b = sorted((sy * (W / 2 - 0.3), sy * (W / 2 + 0.75)))
            R.box(f"shoe{i}{sy}", x - 0.4, x + 0.4, a, b, ZW - 0.6, ZW + 0.2, M["dark"], bev=0.02)
    # frosted light strips in the vault's flanks
    for i in range(nb):
        xc = -hl + length * (i + 0.5) / nb
        for (t0, t1) in ((0.17, 0.27), (0.73, 0.83)):
            R.extrude(f"winf{i}{t0}", strip(t0 - 0.008, t1 + 0.008, -0.05, 0.035), xc - 1.4, xc + 1.4, M["dark"], bev=0.004)
            R.extrude(f"winb{i}{t0}", strip(t0, t1, 0.035, 0.045), xc - 1.3, xc + 1.3, M["backlight"], bev=0.0)
            R.extrude(f"wing{i}{t0}", strip(t0, t1, 0.045, 0.06), xc - 1.3, xc + 1.3, M["frost"], bev=0.0)
            for dx in (-0.45, 0.45):
                R.extrude(f"winm{i}{t0}{dx}", strip(t0, t1, 0.045, 0.075), xc + dx - 0.04, xc + dx + 0.04, M["dark"], bev=0.0)
    # end walls with piers
    poly = strip(0.0, 1.0, -0.4, -0.4, n=40)[:41] + [(W / 2, 0.0), (-W / 2, 0.0)]
    for sx in (-1, 1):
        x = sx * hl
        a, b = sorted((x, x - sx * 0.4))
        R.extrude(f"end{sx}", poly, a, b, M["wall"], bev=0.02)
        for k, y in enumerate((-W / 2 + 0.4, -W / 4, W / 4, W / 2 - 0.4)):
            a, b = sorted((x - sx * 0.05, x + sx * 0.45))
            R.box(f"pier{sx}{k}", a, b, y - 0.35, y + 0.35, 0.0, vault_z(y) - 0.35, M["pier"], bev=0.02)
    # vehicle door on the front (-x) end
    with R.group("vdoor", matrix=R.frame_matrix(Vector((-hl, 0.0, 0.0)), Vector((0, 1, 0)), Vector((1, 0, 0)), Vector((0, 0, 1)))):
        VD.build(M, w=9.0, h=8.0, z0=0.0, depth=1.0)
    # ridge walkway, vents, beacons
    zr = ZW + RISE + 0.45
    R.box("ridge", -hl, hl, -0.5, 0.5, zr - 0.05, zr + 0.08, M["grate"], bev=0.004, seg=1)
    F.railing("rr1", [(-hl + 0.5, -0.45), (hl - 0.5, -0.45)], zr + 0.08, M, spacing=2.0)
    F.railing("rr2", [(-hl + 0.5, 0.45), (hl - 0.5, 0.45)], zr + 0.08, M, spacing=2.0)
    for x in (-hl * 0.6, -hl * 0.2, hl * 0.2, hl * 0.6):
        for sy in (-1, 1):
            y = sy * W * 0.18
            z = vault_z(y)
            R.cyl(f"vent{x:.0f}{sy}", (x, y, z - 0.3), (x, y, z + 0.9), 0.35, M["tank"], verts=18, bev=0.01)
            R.cyl(f"ventc{x:.0f}{sy}", (x, y, z + 0.9), (x, y, z + 1.05), 0.45, M["dark"], verts=18, bev=0.01)
    for x in (-hl + 0.3, hl - 0.3):
        R.cyl(f"bcp{x:.0f}", (x, 0.0, zr + 0.08), (x, 0.0, zr + 0.65), 0.05, M["truss"], verts=10)
        F.beacon(f"bc{x:.0f}", (x, 0.0, zr + 0.65), M, size=1.6)
