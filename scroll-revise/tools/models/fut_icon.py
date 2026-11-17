"""Buildings with one big signature part each: what a building does should read at a glance, even small on a phone
(Star Birds' Kurzgesagt-like look: bold simple shapes, strong colour, little clutter). These replace the first new-style
versions of the same buildings (registered later, so they win).

Each building is mostly its signature part (a giant battery cell, an ice pile, a pouring crucible, a big robot arm with
gears), in its own strong colours, on a simple chunky base; levels add more and bigger of the signature part."""
import math

import kit
from kit import box, cyl, sphere, dome, torus, pipe, empty, lamp
from futuristic import building, capsule, R

kit.PALETTE.update({
    "ice": ("#bfe9ff", 0.0, 0.18, 0),
    "ice_deep": ("#7cc8f2", 0.0, 0.2, 0),
    "water": ("#2f8fe8", 0.1, 0.08, 0),
    "molten": ("#ff7a2e", 0.0, 0.35, 0),
    "brick": ("#e8574a", 0.0, 0.45, 0),
    "rock": ("#8a8f99", 0.0, 0.9, 0),
    "carbon": ("#2b2f38", 0.0, 0.7, 0),
    "gear": ("#c9d2e0", 0.55, 0.3, 0),
    "charge": ("#7ee081", 0.0, 0.35, 0),
    "mint": ("#4fd1b5", 0.0, 0.35, 0),
    "sun": ("#ffc93c", 0.0, 0.32, 0),
    "steam": ("#f4f6fa", 0.0, 0.6, 0),
})

GROUND = 0.0


# ---------------------------------------------------------------------------------------------
# Shared parts: a simple base, gears, steam, crystals

def base_disc(p, r, accent, root, h=0.07):
    """A chunky round base: a dark rim under a coloured band and a pale top."""
    cyl(f"{p}base", r, h * 0.55, (0, 0, h * 0.275), mat="navy", bevel=0.03, verts=64, parent=root)
    cyl(f"{p}band", r * 0.97, h * 0.3, (0, 0, h * 0.62), mat=accent, bevel=0.02, verts=64, parent=root)
    cyl(f"{p}top", r * 0.9, h * 0.2, (0, 0, h * 0.82), mat="shell", bevel=0.015, verts=64, parent=root)
    return h * 0.92


def gear(name, r, teeth, t, loc, root, mat="gear", rot=(0, 0, 0), hub="navy"):
    """A cog: a disc with square teeth round it and a dark hub."""
    g = empty(f"{name}_g", (0, 0, 0), parent=root)
    cyl(f"{name}_disc", r, t, (0, 0, 0), mat=mat, bevel=t * 0.3, verts=40, parent=g)
    for k in range(teeth):
        a = 2 * math.pi * k / teeth
        box(f"{name}_tooth{k}", (r * 0.3, r * 0.22, t), (math.cos(a) * r * 1.08, math.sin(a) * r * 1.08, 0), mat=mat, bevel=t * 0.25,
            rot=(0, 0, a), parent=g)
    cyl(f"{name}_hub", r * 0.35, t * 1.3, (0, 0, 0), mat=hub, bevel=t * 0.3, verts=24, parent=g)
    g.location = loc
    g.rotation_euler = rot
    return g


def steam(name, loc, size, root):
    """A puff of steam: a little cluster of soft white balls."""
    x, y, z = loc
    for k, (dx, dy, dz, s) in enumerate(((0, 0, 0, 1.0), (0.6, 0.2, 0.3, 0.75), (-0.5, 0.3, 0.45, 0.7), (0.1, -0.2, 0.8, 0.6))):
        sphere(f"{name}{k}", size * s, (x + dx * size, y + dy * size, z + dz * size), mat="steam", parent=root, segments=16)


def crystal(name, loc, r, h, root, mat="ice", tilt=(0, 0)):
    """A hexagonal crystal: a six-sided prism with a pointed tip."""
    g = empty(f"{name}_c", (0, 0, 0), parent=root)
    cyl(f"{name}_prism", r, h, (0, 0, h / 2), mat=mat, bevel=0.004, verts=6, parent=g)
    cyl(f"{name}_tip", r, r * 1.4, (0, 0, h + r * 0.7), mat=mat, bevel=0.0, verts=6, parent=g, r2=0.0)
    g.location = loc
    g.rotation_euler = (tilt[0], tilt[1], 0)
    return g


def ingots(name, x, y, n, root, z0, mat="gear", rot=0.0):
    """Bars stacked crosswise in layers."""
    c, s = math.cos(rot), math.sin(rot)
    for k in range(n):
        layer, i = divmod(k, 3)
        t = (i - 1) * 0.045
        a = rot + (math.pi / 2 if layer % 2 else 0)
        ca, sa = math.cos(a), math.sin(a)
        box(f"{name}{k}", (0.11, 0.038, 0.032), (x - sa * t, y + ca * t, z0 + 0.018 + layer * 0.034), mat=mat, bevel=0.008,
            rot=(0, 0, a), parent=root)


# ---------------------------------------------------------------------------------------------
# Battery Bank: giant battery cells, each with a + terminal and a charge meter

def battery_cell(name, x, y, r, h, root, z0, charge=3):
    """A big upright battery: a yellow body, a white cap with a terminal nub, and a charge meter of green bars."""
    cyl(f"{name}_body", r, h * 0.8, (x, y, z0 + h * 0.4), mat="sun", bevel=r * 0.25, verts=40, parent=root)
    cyl(f"{name}_cap", r * 0.98, h * 0.2, (x, y, z0 + h * 0.9), mat="shell", bevel=r * 0.2, verts=40, parent=root)
    cyl(f"{name}_nub", r * 0.35, h * 0.1, (x, y, z0 + h + h * 0.04), mat="navy", bevel=r * 0.1, verts=24, parent=root)
    # The meter: a dark window on the side facing the camera (-y), with green bars in it.
    box(f"{name}_meter", (r * 0.9, 0.02, h * 0.55), (x, y - r * 0.97, z0 + h * 0.42), mat="navy", bevel=0.01, parent=root)
    for k in range(4):
        box(f"{name}_bar{k}", (r * 0.66, 0.024, h * 0.09), (x, y - r * 0.99, z0 + h * (0.2 + 0.12 * k)),
            mat="charge" if k < charge else "shell_shade", bevel=0.006, parent=root)
    # A "+" on the cap.
    box(f"{name}_plus_h", (r * 0.36, 0.02, r * 0.1), (x, y - r * 0.95, z0 + h * 0.9), mat="navy", bevel=0.004, parent=root)
    box(f"{name}_plus_v", (r * 0.1, 0.02, r * 0.36), (x, y - r * 0.95, z0 + h * 0.9), mat="navy", bevel=0.004, parent=root)


@building("battery", ("circle", 0.5))
def battery(root, lv):
    z0 = base_disc("b_", 0.46, "acc_power", root)
    layouts = {
        1: [(0.0, 0.02, 0.2, 0.42)],
        2: [(-0.15, 0.04, 0.15, 0.44), (0.15, 0.04, 0.15, 0.44)],
        3: [(-0.15, 0.13, 0.13, 0.46), (0.15, 0.13, 0.13, 0.46), (-0.15, -0.13, 0.13, 0.4), (0.15, -0.13, 0.13, 0.4)],
        4: [(0.0, 0.0, 0.16, 0.62)] + [(math.cos(a) * 0.3, math.sin(a) * 0.3, 0.1, 0.38) for a in
                                        (R(90 + 72 * k) for k in range(5))],
    }
    for i, (x, y, r, h) in enumerate(layouts[lv]):
        battery_cell(f"cell{i}", x, y, r, h, root, z0, charge=min(4, lv + 1))
    if lv >= 2:
        # Thick cables joining the terminals.
        cells = layouts[lv]
        for i in range(len(cells) - 1):
            (x0, y0, _, h0), (x1, y1, _, h1) = cells[i], cells[i + 1]
            kit.cable(f"link{i}", (x0, y0, z0 + h0 + 0.05), (x1, y1, z0 + h1 + 0.05), sag=0.03, r=0.014, segments=6, mat="navy", parent=root)
    if lv == 4:
        # Lightning-rod insulators on the big middle cell.
        for k in range(3):
            torus(f"insulator{k}", 0.06 - 0.012 * k, 0.014, (0, 0, z0 + 0.72 + 0.045 * k), mat="shell", parent=root)
        pipe("rod", (0, 0, z0 + 0.66), (0, 0, z0 + 0.9), r=0.012, mat="steel", parent=root)


# ---------------------------------------------------------------------------------------------
# Ice Miner: a frosty drill rig over a heap of big ice crystals

@building("ice_miner", ("circle", 0.55))
def ice_miner(root, lv):
    z0 = base_disc("b_", 0.5, "acc_extract", root)
    # The ice heap: big pale-blue crystals, more and bigger each level.
    n = (0, 5, 7, 9, 12)[lv]
    hx, hy = (-0.16, -0.1) if lv < 3 else (0.0, -0.22)
    for k in range(n):
        a = 2.4 * k
        d = 0.04 + 0.05 * math.sqrt(k)
        h = 0.2 + 0.05 * lv - 0.012 * k
        crystal(f"ice{k}", (hx + math.cos(a) * d, hy + math.sin(a) * d, z0), 0.035 + 0.004 * lv, h, root,
                mat="ice" if k % 3 else "ice_deep", tilt=(math.sin(a) * 0.35, math.cos(a) * 0.35))
    # The drill rig: an orange tower with a blue heated drill bit going into the ground.
    tx, ty = (0.18, 0.12) if lv < 3 else (0.0, 0.16)
    th = (0, 0.42, 0.5, 0.58, 0.7)[lv]
    box("tower", (0.14, 0.14, th), (tx, ty, z0 + th / 2), mat="acc_extract", bevel=0.04, parent=root)
    box("tower_top", (0.2, 0.2, 0.08), (tx, ty, z0 + th + 0.04), mat="shell", bevel=0.03, parent=root)
    box("window", (0.08, 0.02, 0.05), (tx, ty - 0.071, z0 + th * 0.7), mat="glass_dark", bevel=0.01, parent=root)
    spin = empty("spin_bit", (tx, ty - 0.17, z0), parent=root)
    cyl("bit_shaft", 0.025, th * 0.6, (tx, ty - 0.17, z0 + th * 0.3), mat="steel", bevel=0.006, verts=16, parent=spin)
    cyl("bit", 0.07, 0.14, (tx, ty - 0.17, z0 + 0.06), mat="ice_deep", bevel=0.01, verts=6, parent=spin, r2=0.02)
    box("arm", (0.04, 0.17, 0.04), (tx, ty - 0.09, z0 + th * 0.6), mat="shell", bevel=0.012, parent=root)
    if lv >= 2:
        # A melt tank: a big blue-capped drum, steaming.
        cyl("melt", 0.1, 0.22, (-tx, ty + 0.12, z0 + 0.11), mat="shell", bevel=0.03, verts=32, parent=root)
        dome("melt_cap", 0.1, (-tx, ty + 0.12, z0 + 0.22), mat="water", height=0.6, parent=root)
        steam("melt_steam", (-tx, ty + 0.12, z0 + 0.34), 0.04 + 0.01 * lv, root)
    if lv >= 3:
        # A second rig on the other side.
        box("tower2", (0.12, 0.12, th * 0.8), (-0.3, -0.1, z0 + th * 0.4), mat="acc_extract", bevel=0.035, parent=root)
        box("tower2_top", (0.17, 0.17, 0.07), (-0.3, -0.1, z0 + th * 0.8 + 0.035), mat="shell", bevel=0.025, parent=root)
        cyl("bit2", 0.06, 0.12, (-0.3, -0.24, z0 + 0.05), mat="ice_deep", bevel=0.01, verts=6, parent=root, r2=0.02)
        box("arm2", (0.035, 0.14, 0.035), (-0.3, -0.17, z0 + th * 0.5), mat="shell", bevel=0.01, parent=root)
    if lv == 4:
        # The final level: one giant crystal crowning the heap.
        crystal("king", (0.0, -0.22, z0), 0.07, 0.42, root, mat="ice_deep")


# ---------------------------------------------------------------------------------------------
# Smelter: a brick-red furnace with a tall chimney, a crucible pouring molten metal, ingots stacked

def crucible(name, x, y, r, z, root, tilt=R(35), face=0.0):
    """A tilted bucket of molten metal on a cradle, pouring into a mould below."""
    g = empty(f"{name}_tilt", (0, 0, 0), parent=root)
    cyl(f"{name}_pot", r, r * 1.3, (0, 0, 0), mat="navy", bevel=r * 0.2, verts=32, parent=g, r2=r * 1.15)
    cyl(f"{name}_metal", r * 1.05, 0.02, (0, 0, r * 0.62), mat="molten", bevel=0.0, verts=32, parent=g)
    box(f"{name}_lip", (r * 0.5, r * 0.4, r * 0.25), (r * 1.1, 0, r * 0.55), mat="navy", bevel=0.01, parent=g)
    g.location = (x, y, z)
    g.rotation_euler = (0, tilt, face)
    for sy in (-1, 1):
        box(f"{name}_cradle{sy}", (0.04, 0.03, z), (x, y + sy * (r + 0.03), z / 2), mat="shell", bevel=0.01, parent=root)


@building("smelter", ("circle", 0.6))
def smelter(root, lv):
    z0 = base_disc("b_", 0.55, "acc_store", root)
    # The furnace: a big rounded brick-red block with a dark mouth and a white roof.
    fw = (0, 0.36, 0.42, 0.46, 0.5)[lv]
    fh = (0, 0.28, 0.32, 0.36, 0.4)[lv]
    fx, fy = -0.06, 0.12
    box("furnace", (fw, 0.3, fh), (fx, fy, z0 + fh / 2), mat="brick", bevel=0.06, parent=root)
    box("roof", (fw + 0.04, 0.34, 0.06), (fx, fy, z0 + fh + 0.02), mat="shell", bevel=0.03, parent=root)
    box("mouth", (fw * 0.45, 0.02, fh * 0.35), (fx, fy - 0.15, z0 + fh * 0.32), mat="molten", bevel=0.02, parent=root)
    # The chimney(s): tall white stacks with a red band and a puff of steam.
    n = (0, 1, 1, 2, 3)[lv]
    for i in range(n):
        cx = fx + fw * 0.3 - 0.13 * i
        ch = 0.5 + 0.08 * lv - 0.06 * i
        cyl(f"chimney{i}", 0.05, ch, (cx, fy + 0.08, z0 + ch / 2), mat="shell", bevel=0.01, verts=24, parent=root)
        torus(f"chimney_band{i}", 0.052, 0.014, (cx, fy + 0.08, z0 + ch * 0.75), mat="brick", parent=root)
        steam(f"smoke{i}", (cx, fy + 0.08, z0 + ch + 0.06), 0.045, root)
    # The crucible pouring into a mould, and the ingots it makes.
    crucible("crucible", fx - fw / 2 - 0.02, -0.18, 0.07, z0 + 0.16, root, tilt=R(40), face=R(180))
    box("mould", (0.14, 0.1, 0.04), (fx - fw / 2 - 0.1, -0.2, z0 + 0.02), mat="navy", bevel=0.01, parent=root)
    box("mould_metal", (0.11, 0.07, 0.01), (fx - fw / 2 - 0.1, -0.2, z0 + 0.04), mat="molten", bevel=0.004, parent=root)
    ingots("ingots", 0.24, -0.24, 3 + 2 * lv, root, z0, rot=R(15))
    if lv >= 3:
        # A hopper of regolith feeding the furnace from a conveyor.
        cyl("hopper", 0.1, 0.12, (fx - fw * 0.25, fy + 0.1, z0 + fh + 0.12), mat="acc_store", bevel=0.015, verts=32, parent=root, r2=0.04)
        kit.ico("ore", 0.07, (fx - fw * 0.25, fy + 0.1, z0 + fh + 0.18), mat="rock", subdiv=1, parent=root)
    if lv == 4:
        # The final level: a second, bigger crucible on a crane over the furnace.
        crucible("crucible2", fx + 0.05, fy - 0.24, 0.09, z0 + fh + 0.08, root, tilt=R(20), face=R(-90))
        pipe("crane", (fx + 0.05, fy + 0.15, z0 + fh + 0.05), (fx + 0.05, fy - 0.24, z0 + fh + 0.3), r=0.016, mat="shell", parent=root)


# ---------------------------------------------------------------------------------------------
# Assembler: a big yellow robot arm over a turntable, with giant gears and a crate of parts

def big_arm(name, x, y, z0, root, scale=1.0, face=0.0, mat="sun"):
    """An oversized industrial robot arm on a turning base, holding a gear."""
    spin = empty(f"spin_{name}", (x, y, z0), parent=root)
    s = scale
    cyl(f"{name}_base", 0.09 * s, 0.06 * s, (x, y, z0 + 0.03 * s), mat="navy", bevel=0.02, verts=32, parent=spin)
    c, sn = math.cos(face), math.sin(face)
    j0 = (x, y, z0 + 0.1 * s)
    j1 = (x - c * 0.06 * s, y - sn * 0.06 * s, z0 + 0.34 * s)
    j2 = (x + c * 0.2 * s, y + sn * 0.2 * s, z0 + 0.4 * s)
    j3 = (x + c * 0.26 * s, y + sn * 0.26 * s, z0 + 0.22 * s)
    sphere(f"{name}_shoulder", 0.07 * s, j0, mat=mat, parent=spin)
    pipe(f"{name}_upper", j0, j1, r=0.05 * s, mat=mat, parent=spin)
    sphere(f"{name}_elbow", 0.055 * s, j1, mat="shell", parent=spin)
    pipe(f"{name}_fore", j1, j2, r=0.04 * s, mat=mat, parent=spin)
    sphere(f"{name}_wrist", 0.04 * s, j2, mat="shell", parent=spin)
    pipe(f"{name}_hand", j2, j3, r=0.025 * s, mat="navy", parent=spin)
    gear(f"{name}_held", 0.05 * s, 8, 0.02 * s, (j3[0], j3[1], j3[2] - 0.02 * s), spin, mat="gear", rot=(R(90), 0, face))


@building("assembler", ("circle", 0.55))
def assembler(root, lv):
    z0 = base_disc("b_", 0.5, "acc_store", root)
    # The work table with a giant gear lying on it, turning.
    spin = empty("spin_table", (0.06, -0.04, z0), parent=root)
    cyl("table", 0.17, 0.06, (0.06, -0.04, z0 + 0.03), mat="mint", bevel=0.02, verts=40, parent=root)
    gear("big_gear", 0.13 + 0.01 * lv, 10, 0.04, (0.06, -0.04, z0 + 0.08), spin, mat="gear")
    if lv >= 2:
        gear("small_gear", 0.07, 7, 0.035, (0.06 + 0.2, -0.04 + 0.08, z0 + 0.08), root, mat="sun")
    # The arm(s).
    arms = {1: [(-0.2, 0.14, R(-30), 1.0)], 2: [(-0.22, 0.14, R(-30), 1.1)],
            3: [(-0.24, 0.14, R(-30), 1.1), (0.3, 0.2, R(210), 0.9)],
            4: [(-0.26, 0.16, R(-30), 1.25), (0.32, 0.2, R(210), 1.0), (0.04, -0.36, R(90), 0.85)]}
    for i, (x, y, f, s) in enumerate(arms[lv]):
        big_arm(f"arm{i}", x, y, z0, root, scale=s, face=f)
    # A crate of finished parts: an open box with gears in it.
    cx, cy = (-0.22, -0.26)
    box("crate", (0.16, 0.14, 0.09), (cx, cy, z0 + 0.045), mat="acc_store", bevel=0.02, parent=root)
    box("crate_in", (0.13, 0.11, 0.02), (cx, cy, z0 + 0.085), mat="navy", bevel=0.005, parent=root)
    for k in range(min(4, lv + 1)):
        gear(f"part{k}", 0.03, 6, 0.015, (cx - 0.04 + 0.03 * k, cy + 0.02 * (k % 2), z0 + 0.1 + 0.008 * k), root, mat="gear",
             rot=(R(20 * k), R(15), 0))
    if lv == 4:
        # The final level: a gear tower showing off what it makes.
        for k in range(3):
            gear(f"tower_gear{k}", 0.1 - 0.02 * k, 9 - k, 0.03, (0.06, -0.04, z0 + 0.2 + 0.1 * k), root, mat="sun" if k % 2 else "gear")
        pipe("tower_axle", (0.06, -0.04, z0 + 0.08), (0.06, -0.04, z0 + 0.46), r=0.02, mat="navy", parent=root)


# ---------------------------------------------------------------------------------------------
# Water Plant: a big glossy blue water sphere, fed through filter columns, with a pipe of clean water out

@building("water_plant", ("circle", 0.55))
def water_plant(root, lv):
    z0 = base_disc("b_", 0.5, "acc_store", root)
    sr = (0, 0.17, 0.19, 0.21, 0.24)[lv]
    sx, sy = (0.08, 0.06) if lv < 3 else (0.0, 0.04)
    # Legs, the sphere (water blue), a white equator ring with a drop-shaped finial on top.
    for k in range(4):
        a = R(45) + 2 * math.pi * k / 4
        pipe(f"leg{k}", (sx + math.cos(a) * sr * 0.9, sy + math.sin(a) * sr * 0.9, z0), (sx + math.cos(a) * sr * 0.55, sy + math.sin(a) * sr * 0.55,
             z0 + sr * 0.9), r=0.02, mat="shell", parent=root)
    sphere("sphere", sr, (sx, sy, z0 + sr * 1.3), mat="water", parent=root)
    torus("equator", sr * 1.01, 0.02, (sx, sy, z0 + sr * 1.3), mat="shell", parent=root)
    sphere("drop", sr * 0.22, (sx, sy, z0 + sr * 2.3 + sr * 0.1), mat="water", parent=root)
    cyl("drop_tip", sr * 0.22, sr * 0.35, (sx, sy, z0 + sr * 2.3 + sr * 0.35), mat="water", bevel=0.0, verts=24, parent=root, r2=0.0)
    # Filter columns (white with blue bands), one more each level.
    n = (0, 1, 2, 3, 4)[lv]
    for i in range(n):
        a = R(200) + R(55) * i if lv < 3 else R(120) + 2 * math.pi * i / n
        d = 0.32 if lv < 3 else 0.36
        x, y = sx + math.cos(a) * d, sy + math.sin(a) * d
        cyl(f"filter{i}", 0.065, 0.3 + 0.03 * lv, (x, y, z0 + (0.3 + 0.03 * lv) / 2), mat="shell", bevel=0.03, verts=32, parent=root)
        for k in range(2):
            torus(f"filter_band{i}_{k}", 0.066, 0.014, (x, y, z0 + 0.08 + 0.14 * k), mat="water", parent=root)
        pipe(f"to_sphere{i}", (x, y, z0 + 0.25), (sx + math.cos(a) * sr * 0.8, sy + math.sin(a) * sr * 0.8, z0 + sr * 1.2), r=0.018,
             mat="ice_deep", parent=root)
    # An ice chute in (pale crystals in a hopper), and the clean water out by a tap.
    if lv < 3:
        cyl("ice_hopper", 0.09, 0.1, (-0.22, -0.24, z0 + 0.1), mat="acc_store", bevel=0.015, verts=32, parent=root, r2=0.05)
        for k in range(3):
            crystal(f"ice{k}", (-0.22 + 0.03 * (k - 1), -0.24 + 0.02 * k, z0 + 0.13), 0.025, 0.06, root, tilt=(0.3 * (k - 1), 0.2))
    if lv == 4:
        # The final level: a second, smaller sphere and a pipe bridge between them.
        sphere("sphere2", 0.11, (0.34, -0.3, z0 + 0.18), mat="water", parent=root)
        torus("equator2", 0.112, 0.014, (0.34, -0.3, z0 + 0.18), mat="shell", parent=root)
        pipe("bridge", (0.3, -0.24, z0 + 0.26), (sx + 0.15, sy - 0.1, z0 + sr * 1.3), r=0.02, mat="shell", parent=root)


# ---------------------------------------------------------------------------------------------
# Carbon Cracker (Venus): a giant intake fan drawing in the carbon dioxide air, black carbon blocks coming out

def big_fan(name, x, y, z, r, root, mat="acc_extract", tilt=R(70), face=0.0):
    """A big ducted fan, tilted to face the air, its blades turning."""
    g = empty(f"{name}_mount", (0, 0, 0), parent=root)
    torus(f"{name}_duct", r, r * 0.16, (0, 0, 0), mat=mat, parent=g)
    cyl(f"{name}_back", r * 0.95, r * 0.2, (0, 0, -r * 0.12), mat="navy", bevel=0.01, verts=40, parent=g)
    spin = empty(f"spin_{name}", (0, 0, 0.0), parent=g)
    for k in range(6):
        a = 2 * math.pi * k / 6
        box(f"{name}_blade{k}", (r * 0.85, r * 0.26, 0.012), (math.cos(a) * r * 0.45, math.sin(a) * r * 0.45, 0.02), mat="shell",
            bevel=0.006, rot=(R(18), 0, a), parent=spin)
    sphere(f"{name}_hub", r * 0.18, (0, 0, 0.03), mat="shell_shade", parent=spin)
    g.location = (x, y, z)
    g.rotation_euler = (tilt, 0, face)


@building("carbon_cracker", ("circle", 0.6))
def carbon_cracker(root, lv):
    z0 = base_disc("b_", 0.55, "acc_extract", root)
    # The reactor: a chunky orange body under the fan.
    rh = (0, 0.22, 0.26, 0.3, 0.34)[lv]
    box("reactor", (0.36, 0.3, rh), (0.0, 0.1, z0 + rh / 2), mat="acc_extract", bevel=0.06, parent=root)
    box("reactor_top", (0.38, 0.32, 0.05), (0.0, 0.1, z0 + rh + 0.02), mat="shell", bevel=0.025, parent=root)
    fr = (0, 0.17, 0.19, 0.21, 0.23)[lv]
    big_fan("fan", 0.0, 0.18, z0 + rh + fr * 0.9, fr, root)
    pipe("fan_post", (0.0, 0.18, z0 + rh), (0.0, 0.18, z0 + rh + fr * 0.6), r=0.03, mat="navy", parent=root)
    # The carbon: black blocks coming out on a little conveyor, and a stack of them.
    box("belt", (0.4, 0.09, 0.03), (0.04, -0.2, z0 + 0.04), mat="navy", bevel=0.01, parent=root)
    for k in range(3):
        box(f"belt_block{k}", (0.06, 0.06, 0.05), (-0.08 + 0.12 * k, -0.2, z0 + 0.08), mat="carbon", bevel=0.012, parent=root)
    stack = (0, 3, 5, 7, 9)[lv]
    for k in range(stack):
        layer, i = divmod(k, 3)
        box(f"stack{k}", (0.07, 0.07, 0.06), (0.32 + 0.0 * i, -0.28 + 0.075 * i - 0.04 * layer, z0 + 0.03 + 0.062 * layer),
            mat="carbon", bevel=0.014, parent=root)
    if lv >= 3:
        # A second, smaller fan on the side, and an oxygen tank (what's left over).
        big_fan("fan2", -0.3, -0.02, z0 + 0.22, 0.13, root, tilt=R(80), face=R(60))
        pipe("fan2_post", (-0.3, -0.02, z0), (-0.3, -0.02, z0 + 0.14), r=0.025, mat="navy", parent=root)
        cyl("o2", 0.07, 0.24, (0.3, 0.26, z0 + 0.12), mat="shell", bevel=0.03, verts=32, parent=root)
        dome("o2_cap", 0.07, (0.3, 0.26, z0 + 0.24), mat="ice_deep", height=0.6, parent=root)
    if lv == 4:
        # The final level: a lightning coil cracking the gas, crowning the reactor.
        from futuristic import coil
        coil("cracker_coil", 0.08, z0 + rh + 0.05, z0 + rh + 0.25, 5, root, loc=(0.16, 0.02), mat="sun")
