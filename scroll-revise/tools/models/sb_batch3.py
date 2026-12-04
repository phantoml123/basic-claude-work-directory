"""Star Birds style buildings, third batch: the refineries (Assembler, Fuel Refinery, Titanium Refinery, Brine Extractor,
Mars's Sabatier Reactor and Mercury's Silicon Works). What each does shows in its working parts."""
import math

import kit
from kit import box, cyl, sphere, dome, torus, pipe, empty
from sb import (R, TAU, building, Colours, group, place, drum, cap_dome, band, clamps, dashes, slots, studs, coil_stack,
                hex_panel, arm, ring_of, seam, panel_lines, rivets, grilles, window_strip, manifold, fins_round)
from sb_batch1 import rocks
from sb_batch2 import liquid_window, ducted_fan


def gear(name, x, y, z, r, t, root, mat, teeth=10, rot=(0, 0, 0)):
    """A cog: a disc with teeth round it and a hub (lying flat unless turned by rot)."""
    g = group(f"{name}_g", root)
    cyl(f"{name}_disc", r, t, (0, 0, 0), mat=mat, bevel=t * 0.25, verts=32, parent=g)
    for i in range(teeth):
        a = TAU * i / teeth
        box(f"{name}_tooth{i}", (r * 0.3, r * 0.22, t), (math.cos(a) * r * 1.08, math.sin(a) * r * 1.08, 0), mat=mat, bevel=t * 0.2,
            rot=(0, 0, a), parent=g)
    cyl(f"{name}_hub", r * 0.32, t * 1.3, (0, 0, 0), mat="sb_gunmetal", bevel=t * 0.25, verts=16, parent=g)
    return place(g, (x, y, z), rot)


# ---------------------------------------------------------------------------------------------
# Assembler: jointed robot arms working round a turntable of parts, racks of finished components round the cell

ASM = Colours("assembler", body="#f2eefb", accent="#7a5cf0", dark="#2a2550", trim="#f2c14e", glass="#9fe3ff")


def robot_arm(name, x, y, z0, face, reach, root, c, k=1.0):
    """A jointed industrial arm on a turning base, its gripper over the table."""
    spin = empty(f"{name}_pivot", (x, y, z0), parent=root)
    drum(f"{name}_base", 0.06 * k, 0.04 * k, z0, c.dark, spin, x=x, y=y, verts=24)
    drum(f"{name}_turn", 0.048 * k, 0.04 * k, z0 + 0.04 * k, c.accent, spin, x=x, y=y, verts=24)
    cs, sn = math.cos(face), math.sin(face)
    j1 = (x - cs * 0.02 * k, y - sn * 0.02 * k, z0 + 0.22 * k)
    j2 = (x + cs * reach * 0.7, y + sn * reach * 0.7, z0 + 0.27 * k)
    j3 = (x + cs * reach, y + sn * reach, z0 + 0.15 * k)
    pipe(f"{name}_upper", (x, y, z0 + 0.08 * k), j1, r=0.026 * k, mat=c.body, parent=spin)
    pipe(f"{name}_fore", j1, j2, r=0.02 * k, mat=c.accent, parent=spin)
    pipe(f"{name}_wrist", j2, j3, r=0.013 * k, mat=c.body, parent=spin)
    for i, j in enumerate((j1, j2)):
        sphere(f"{name}_joint{i}", 0.03 * k, j, mat=c.dark, parent=spin, segments=16)
    box(f"{name}_grip", (0.035 * k, 0.045 * k, 0.03 * k), j3, mat="sb_metal", bevel=0.006, parent=spin)


@building("assembler", 0.55)
def assembler(root, lv):
    c = ASM
    drum("foot", 0.47, 0.04, 0.0, c.dark, root)
    drum("deck", 0.44, 0.08, 0.04, c.body, root)
    grilles("deck_vent", 0.442, 0.08, 8, root, c.accent, w=0.05, h=0.035, k=3)
    seam("deck_seam", 0.441, 0.105, root)
    dashes("deck_dash", 0.4, 0.125, 20, c.trim, root)
    # The turntable, a big gear being machined on it, turning.
    spin = empty("spin_table", (0, 0, 0.12), parent=root)
    drum("table", 0.15, 0.03, 0.12, c.dark, spin, verts=40)
    gear("work_gear", 0, 0, 0.165, 0.09, 0.022, spin, "sb_metal", teeth=14)
    # The arms round the cell.
    n = 2 if lv <= 2 else 4
    for i, (a, x, y) in enumerate(ring_of(n, 0.29, a0=R(90))):
        robot_arm(f"arm{i}", x, y, 0.12, a + math.pi, 0.2, root, c, k=1.1 if lv <= 2 else 1.0)
    # Racks of finished components between the arms: shelves of gears.
    nr = 2 if lv == 1 else 4
    for i, (a, x, y) in enumerate(ring_of(nr, 0.33, a0=0 if nr == 2 else R(45))):
        g = group(f"rack{i}_g", root)
        box(f"rack{i}", (0.07, 0.16, 0.012), (0, 0, 0.0), mat=c.dark, bevel=0.003, parent=g)
        box(f"rack{i}_shelf", (0.07, 0.16, 0.012), (0, 0, 0.07), mat=c.dark, bevel=0.003, parent=g)
        for sy in (-1, 1):
            box(f"rack{i}_side{sy}", (0.07, 0.012, 0.09), (0, sy * 0.075, 0.04), mat=c.accent, bevel=0.003, parent=g)
        for k in range(3):
            gear(f"part{i}_{k}", 0, -0.045 + 0.045 * k, 0.03, 0.024, 0.01, g, c.trim if k % 2 else "sb_metal", teeth=8, rot=(0, R(90), 0))
            gear(f"part{i}_{k}b", 0, -0.045 + 0.045 * k, 0.1, 0.022, 0.01, g, "sb_metal" if k % 2 else c.trim, teeth=8, rot=(0, R(90), 0))
        place(g, (x, y, 0.125), (0, 0, a))
    if lv >= 3:
        manifold("power", 0.45, 0.06, 8, root, c.accent, t=0.009)
    if lv == 4:
        # The final level: a gantry bridge across the cell, riding round on a rail, its tool head over the work.
        torus("gantry_rail", 0.4, 0.014, (0, 0, 0.128), mat="sb_metal", parent=root, segments=96)
        gsp = empty("spin_gantry", (0, 0, 0.12), parent=root)
        for sx in (-1, 1):
            drum(f"gantry_foot{sx}", 0.036, 0.03, 0.12, c.dark, gsp, x=sx * 0.4, verts=24)
            drum(f"gantry_post{sx}", 0.021, 0.37, 0.15, c.body, gsp, x=sx * 0.4, verts=24)
            band(f"gantry_post_band{sx}", 0.022, 0.3, c.trim, gsp, t=0.006, x=sx * 0.4)
        box("gantry_beam", (0.86, 0.05, 0.04), (0, 0, 0.54), mat=c.accent, bevel=0.012, parent=gsp)
        box("gantry_carriage", (0.09, 0.08, 0.06), (0, 0, 0.5), mat=c.dark, bevel=0.012, parent=gsp)
        drum("tool", 0.03, 0.08, 0.39, c.body, gsp, verts=24)
        drum("tool_bit", 0.012, 0.08, 0.31, "sb_metal", gsp, verts=12, r2=0.003)


# ---------------------------------------------------------------------------------------------
# Fuel Refinery: a distillation column splitting water, frosted cryogenic bullet tanks of fuel round it

FUELR = Colours("fuel_refinery", body="#f5f3ee", accent="#ff7a3a", dark="#203a5c", trim="#ffd23f", glass="#9fe3ff")


def bullet_tank(name, r, length, a, d, root, c, z0=0.0):
    """A cryogenic tank lying on its side, pointing out along angle a: a white bullet with bands and frosted ends."""
    g = group(f"{name}_g", root)
    cz = r + 0.04
    cyl(f"{name}", r, length, (0, 0, cz), mat=c.body, bevel=0.0, verts=32, rot=(0, R(90), 0), parent=g)
    for sx in (-1, 1):
        sphere(f"{name}_end{sx}", r, (sx * length / 2, 0, cz), mat="sb_ice" if sx > 0 else c.body, parent=g, segments=24)
    for k in (-1, 0, 1):
        torus(f"{name}_band{k}", r * 1.02, max(0.006, r * 0.08), (k * length * 0.28, 0, cz), mat=c.accent if k == 0 else c.dark,
              rot=(0, R(90), 0), parent=g)
    for sx in (-1, 1):
        box(f"{name}_saddle{sx}", (0.03, r * 1.5, cz), (sx * length * 0.3, 0, cz / 2), mat=c.dark, bevel=0.008, parent=g)
    return place(g, (math.cos(a) * d, math.sin(a) * d, z0), (0, 0, a))


@building("fuel_refinery", 0.6)
def fuel_refinery(root, lv):
    c = FUELR
    drum("foot", 0.24, 0.04, 0.0, c.dark, root)
    ch = (0, 0.5, 0.58, 0.66, 0.76)[lv]
    drum("column", 0.12, ch, 0.04, c.body, root)
    for k in range(6):
        seam(f"tray{k}", 0.121, 0.04 + ch * (k + 1) / 7, root)
    band("column_band0", 0.122, 0.04 + ch * 0.2, c.accent, root, t=0.012)
    band("column_band1", 0.122, 0.04 + ch * 0.62, c.accent, root, t=0.012)
    slots("column_port", 0.122, 0.04 + ch * 0.42, 6, c.dark, root, w=0.03, h=0.03)
    cap_dome("column_cap", 0.12, 0.04 + ch, c.dark, root, height=0.5)
    drum("vent", 0.03, 0.08, 0.04 + ch + 0.05, "sb_metal", root, verts=16)
    # Cryo tanks pointing out from the column, piped to it.
    n = 2 if lv == 1 else (3 if lv == 2 else 4)
    for i, (a, x, y) in enumerate(ring_of(n, 0.36, a0=R(90) if n == 3 else 0)):
        bullet_tank(f"tank{i}", 0.06, 0.24, a, 0.4, root, c)
        pipe(f"line{i}", (math.cos(a) * 0.12, math.sin(a) * 0.12, 0.04 + ch * 0.3), (math.cos(a) * 0.27, math.sin(a) * 0.27, 0.13), r=0.012,
             mat=c.accent, parent=root)
    if lv >= 3:
        manifold("water_in", 0.14, 0.06, 6, root, c.glass, t=0.01)
    if lv == 4:
        drum("liquefier", 0.15, 0.07, 0.04 + ch * 0.82, c.accent, root)
        fins_round("liquefier_fin", 0.15, 0.04 + ch * 0.82 + 0.01, 0.04 + ch * 0.82 + 0.06, 20, root, c.body, depth=0.02, t=0.006)


# ---------------------------------------------------------------------------------------------
# Titanium Refinery: rotary kilns on tyres radiating from a reactor, bins of silvery titanium sponge between them

TI = Colours("ti_refinery", body="#e9eef4", accent="#3fb5c8", dark="#24344a", trim="#f2c14e", glass="#c7d2e0")


def kiln(name, a, d0, length, r, root, c):
    """A rotary kiln lying along angle a from d0 out, tilted a little, on tyres and stands, turning."""
    g = group(f"{name}_g", root)
    cz = r + 0.05
    roll = empty(f"roll_{name}", (length / 2, 0, cz), parent=g)
    cyl(f"{name}", r, length, (length / 2, 0, cz), mat=c.body, bevel=0.006, verts=32, rot=(0, R(90), 0), parent=roll)
    for k in (0.2, 0.5, 0.8):
        torus(f"{name}_tyre{k}", r * 1.06, 0.012, (length * k, 0, cz), mat=c.accent, rot=(0, R(90), 0), parent=roll)
    for k in (0.2, 0.8):
        box(f"{name}_stand{k}", (0.04, r * 1.6, cz - r * 0.6), (length * k, 0, (cz - r * 0.6) / 2), mat=c.dark, bevel=0.008, parent=g)
    cyl(f"{name}_end", r * 0.8, 0.03, (length + 0.012, 0, cz), mat="sb_molten", bevel=0.004, verts=24, rot=(0, R(90), 0), parent=g)
    torus(f"{name}_end_rim", r * 0.85, 0.01, (length + 0.012, 0, cz), mat=c.dark, rot=(0, R(90), 0), parent=g)
    return place(g, (math.cos(a) * d0, math.sin(a) * d0, 0.0), (0, 0, a))


@building("ti_refinery", 0.65)
def ti_refinery(root, lv):
    c = TI
    drum("foot", 0.24, 0.04, 0.0, c.dark, root)
    rh = (0, 0.24, 0.28, 0.3, 0.34)[lv]
    drum("reactor_base", 0.18, rh * 0.45, 0.04, c.accent, root)
    grilles("reactor_vent", 0.182, 0.04 + rh * 0.22, 4, root, c.dark, slat="sb_metal", w=0.05, h=0.035, k=3, a0=R(45))
    sphere("reactor", 0.15, (0, 0, 0.04 + rh * 0.45 + 0.12), mat=c.glass, parent=root)
    band("reactor_belt", 0.15, 0.04 + rh * 0.45 + 0.12, c.dark, root, t=0.012)
    for k in range(2):
        g = group(f"reactor_hoop{k}_g", root)
        torus(f"reactor_hoop{k}", 0.152, 0.006, (0, 0, 0), mat=c.dark, rot=(R(90), 0, 0), parent=g)
        place(g, (0, 0, 0.04 + rh * 0.45 + 0.12), (0, 0, R(45) + k * R(90)))
    hopper_z = 0.04 + rh * 0.45 + 0.26
    drum("hopper", 0.06, 0.06, hopper_z, "sb_metal", root, r2=0.09, verts=24)
    rocks("hopper_ore", 0, 0, hopper_z + 0.06, 0.07, 4, root, spread=1.2)
    n = 2 if lv <= 2 else 4
    for i, (a, x, y) in enumerate(ring_of(n, 0.0, a0=0 if n == 2 else R(45))):
        kiln(f"kiln{i}", a, 0.2, 0.3 if lv <= 2 else 0.28, 0.06, root, c)
    # Bins of titanium sponge between the kilns, each filled by a chute from the reactor.
    for i, (a, x, y) in enumerate(ring_of(n, 0.38, a0=R(90) if n == 2 else 0)):
        drum(f"bin{i}", 0.07, 0.07, 0.0, c.dark, root, x=x, y=y, verts=24)
        pipe(f"chute{i}", (math.cos(a) * 0.16, math.sin(a) * 0.16, 0.13), (math.cos(a) * 0.33, math.sin(a) * 0.33, 0.085), r=0.016,
             mat=c.trim, parent=root)
        for k, (b, bx, by) in enumerate(ring_of(5, 0.035)):
            kit.ico(f"sponge{i}_{k}", 0.022, (x + bx, y + by, 0.075), mat="sb_ingot", subdiv=1, rot=(k, k, k), parent=root)
    if lv >= 3:
        manifold("argon", 0.2, 0.06, 6, root, c.accent, t=0.009)
    if lv == 4:
        band("crown", 0.12, hopper_z + 0.03, c.trim, root, t=0.014)
        clamps("crown_clamp", 0.12, hopper_z + 0.03, 4, c.accent, root, size=0.024, a0=R(45))


# ---------------------------------------------------------------------------------------------
# Brine Extractor: a wellhead with evaporation pans round it like petals, brine in them and pink lithium crystals

BRINE = Colours("brine_well", body="#fdf3f7", accent="#ff6fa8", dark="#2c3e5c", trim="#7fe0d0", glass="#9fd8ff")


@building("brine_well", 0.55)
def brine_well(root, lv):
    c = BRINE
    drum("foot", 0.16, 0.04, 0.0, c.dark, root)
    wh = (0, 0.3, 0.34, 0.38, 0.44)[lv]
    drum("head", 0.1, 0.1, 0.04, c.body, root)
    for k in range(3):
        z = 0.14 + k * (wh - 0.1) / 3
        drum(f"spool{k}", 0.045, (wh - 0.1) / 3 - 0.02, z, "sb_metal", root, verts=24)
        drum(f"flange{k}", 0.07, 0.018, z + (wh - 0.1) / 3 - 0.02, c.accent, root, verts=24)
    torus("wheel", 0.07, 0.008, (0, 0, wh + 0.07), mat=c.accent, parent=root)
    for k in range(2):
        g = group(f"wheel_spoke{k}_g", root)
        box(f"wheel_spoke{k}", (0.14, 0.008, 0.008), (0, 0, 0), mat=c.accent, bevel=0.0, parent=g)
        place(g, (0, 0, wh + 0.07), (0, 0, k * R(90)))
    drum("wheel_stem", 0.012, 0.06, wh + 0.02, "sb_metal", root, verts=12)
    # The pans: rounded trays round the well, each fed by a pipe, brine in them and crystals at their edges.
    n = (0, 4, 6, 8, 8)[lv]
    for i, (a, x, y) in enumerate(ring_of(n, 0.33)):
        g = group(f"pan{i}_g", root)
        box(f"pan{i}", (0.24, 0.16 if n <= 6 else 0.12, 0.04), (0, 0, 0.02), mat=c.body, bevel=0.012, parent=g)
        box(f"pan{i}_brine", (0.21, (0.16 if n <= 6 else 0.12) - 0.03, 0.01), (0, 0, 0.038), mat=c.glass, bevel=0.003, parent=g)
        for k in range(3):
            kit.ico(f"pan{i}_salt{k}", 0.014, (0.06 + 0.02 * k, 0.02 * (k - 1), 0.045), mat=c.accent if k % 2 == 0 else "sb_white", subdiv=1,
                    rot=(k, i, k), parent=g)
        place(g, (x, y, 0.0), (0, 0, a))
        pipe(f"feed{i}", (math.cos(a) * 0.1, math.sin(a) * 0.1, 0.08), (math.cos(a) * 0.22, math.sin(a) * 0.22, 0.05), r=0.01, mat=c.dark,
             parent=root)
    if lv >= 3:
        # A ring of lithium hoppers on the outside, each fed by a pipe from the well between the pans, pink crystals
        # heaped in them.
        for i, (a, x, y) in enumerate(ring_of(4, 0.5, a0=R(22.5))):
            drum(f"hopper{i}", 0.045, 0.06, 0.0, c.dark, root, x=x, y=y, verts=20)
            pipe(f"hopper_feed{i}", (math.cos(a) * 0.1, math.sin(a) * 0.1, 0.09), (math.cos(a) * 0.46, math.sin(a) * 0.46, 0.055), r=0.009,
                 mat=c.accent, parent=root)
            rocks(f"lithium{i}", x, y, 0.065, 0.04, 3, root, mat=c.accent)
    if lv == 4:
        band("crown", 0.09, 0.14 + (wh - 0.1) * 0.6, c.trim, root, t=0.012)
        clamps("crown_clamp", 0.09, 0.14 + (wh - 0.1) * 0.6, 4, c.accent, root, size=0.022, a0=R(45))


# ---------------------------------------------------------------------------------------------
# Sabatier Reactor (Mars): catalyst columns round a methane sphere, intake fans for the air, racks of argon bottles

SAB = Colours("sabatier", body="#eef3ec", accent="#e7553b", dark="#3a2a28", trim="#7cd3c2", glass="#c9ffd9")
kit.PALETTE["sabatier_argon"] = ("#a97cf0", 0.1, 0.3, 0)


@building("sabatier", 0.6)
def sabatier(root, lv):
    c = SAB
    drum("foot", 0.3, 0.04, 0.0, c.dark, root)
    sr = (0, 0.13, 0.14, 0.15, 0.17)[lv]
    drum("sphere_collar", sr * 0.7, 0.06, 0.04, c.dark, root, verts=32)
    sphere("methane", sr, (0, 0, 0.1 + sr), mat=c.body, parent=root)
    band("methane_belt", sr, 0.1 + sr, c.accent, root, t=0.012)
    drum("methane_valve", 0.025, 0.05, 0.1 + 2 * sr - 0.01, "sb_metal", root, verts=16)
    # Catalyst columns round the sphere, each with a heater coil, piped into it.
    n = 2 if lv == 1 else (3 if lv == 2 else 4)
    ch = (0, 0.34, 0.38, 0.42, 0.48)[lv]
    for i, (a, x, y) in enumerate(ring_of(n, 0.3, a0=R(90) if n == 3 else 0)):
        drum(f"column{i}", 0.06, ch, 0.0, c.body, root, x=x, y=y, verts=32)
        coil_stack(f"heater{i}", 0.068, ch * 0.3, ch * 0.62, 4, c.accent, c.body, root, x=x, y=y)
        cap_dome(f"column_cap{i}", 0.059, ch, c.dark, root, height=0.5, x=x, y=y)
        pipe(f"to_sphere{i}", (x - math.cos(a) * 0.06, y - math.sin(a) * 0.06, ch * 0.75), (math.cos(a) * sr * 0.8, math.sin(a) * sr * 0.8,
             0.1 + sr * 1.3), r=0.01, mat=c.accent, parent=root)
    # Argon bottles racked between the columns, on an argon main that runs round from the columns' feet.
    torus("argon_main", 0.42, 0.012, (0, 0, 0.014), mat=c.trim, parent=root)
    for i, (a, x, y) in enumerate(ring_of(n, 0.3, a0=R(90) if n == 3 else 0)):
        pipe(f"argon_spoke{i}", (math.cos(a) * 0.35, math.sin(a) * 0.35, 0.014), (math.cos(a) * 0.42, math.sin(a) * 0.42, 0.014), r=0.012,
             mat=c.trim, parent=root)
    for i, (a, x, y) in enumerate(ring_of(n, 0.42, a0=(R(90) if n == 3 else 0) + TAU / (2 * n))):
        drum(f"rack{i}", 0.07, 0.02, 0.0, c.dark, root, x=x, y=y, verts=24)
        for k, (b, bx, by) in enumerate(ring_of(4, 0.035, a0=R(45))):
            drum(f"bottle{i}_{k}", 0.018, 0.12, 0.02, "sabatier_argon", root, x=x + bx, y=y + by, verts=12)
            sphere(f"bottle_cap{i}_{k}", 0.012, (x + bx, y + by, 0.145), mat="sb_metal", parent=root, segments=8)
    if lv >= 3:
        # Intake fans for the carbon dioxide air, on the sphere's collar.
        manifold("co2", sr + 0.06, 0.07, 6, root, c.trim, t=0.009)
    if lv == 4:
        band("crown", sr * 0.6, 0.1 + 2 * sr * 0.95, c.trim, root, t=0.012)
        clamps("crown_clamp", sr * 0.6, 0.1 + 2 * sr * 0.95, 4, c.accent, root, size=0.022, a0=R(45))


# ---------------------------------------------------------------------------------------------
# Silicon Works (Mercury): mirror petals focusing sunlight on a furnace, a crystal puller over it, wafers stacked

SIL = Colours("silicon_works", body="#f1f4fa", accent="#3d63d6", dark="#1f2440", trim="#f2c14e", glass="#cfefff")
kit.PALETTE["silicon_wafer"] = ("#2a3c78", 0.6, 0.12, 0)


@building("silicon_works", 0.6)
def silicon_works(root, lv):
    c = SIL
    drum("foot", 0.26, 0.04, 0.0, c.dark, root)
    fh = (0, 0.16, 0.18, 0.2, 0.22)[lv]
    drum("furnace", 0.2, fh, 0.04, c.body, root)
    panel_lines("furnace_panel", 0.201, 0.05, 0.04 + fh * 0.6, 12, root)
    drum("furnace_band", 0.205, 0.03, 0.04 + fh * 0.62, c.accent, root, bevel=0.006)
    drum("hot_window", 0.12, 0.02, 0.04 + fh, "sb_molten", root, bevel=0.004)
    band("hot_rim", 0.125, 0.04 + fh + 0.02, c.dark, root, t=0.012)
    # The crystal puller rising out of the furnace, its seed rod slowly drawing up.
    ph = (0, 0.3, 0.36, 0.42, 0.5)[lv]
    drum("puller", 0.05, ph, 0.04 + fh + 0.02, c.body, root, verts=32)
    for k in range(3):
        band(f"puller_band{k}", 0.052, 0.04 + fh + 0.02 + ph * (0.25 + 0.25 * k), c.accent, root, t=0.008)
    bob = empty("bob_seed", (0, 0, 0.04 + fh + ph), parent=root)
    drum("seed_rod", 0.008, 0.1, 0.04 + fh + 0.02 + ph, "sb_metal", bob, verts=12)
    drum("seed_head", 0.025, 0.03, 0.04 + fh + 0.02 + ph + 0.1, c.dark, bob, verts=16)
    # Mirror petals on posts round it, tilted in to focus the Sun on the hot window.
    # The posts stand on a ring that's tied to the furnace's foot by four spokes.
    torus("petal_ring", 0.43, 0.016, (0, 0, 0.016), mat=c.dark, parent=root)
    for i, (a, x, y) in enumerate(ring_of(4, 0.0, a0=R(45))):
        arm(f"petal_spoke{i}", a, 0.25, 0.43, 0.016, c.dark, root, t=0.022)
    n = (0, 6, 8, 10, 12)[lv]
    for i, (a, x, y) in enumerate(ring_of(n, 0.43)):
        drum(f"petal_post{i}", 0.018, 0.1, 0.0, c.dark, root, x=x, y=y, verts=12)
        g = group(f"petal{i}_g", root)
        box(f"petal{i}", (0.1, 0.14, 0.012), (0, 0, 0), mat=c.glass, bevel=0.004, parent=g)
        box(f"petal{i}_frame", (0.11, 0.15, 0.008), (0, 0, -0.008), mat=c.body, bevel=0.003, parent=g)
        place(g, (x, y, 0.12), (0, -R(40), a))
    # Stacks of finished wafers on the furnace's ledge.
    for i, (a, x, y) in enumerate(ring_of(4, 0.25, a0=R(45))):
        for k in range(3 + lv // 2):
            cyl(f"wafer{i}_{k}", 0.035, 0.008, (x, y, 0.045 + k * 0.012), mat="silicon_wafer", bevel=0.002, verts=24, parent=root)
    if lv >= 3:
        manifold("argon", 0.22, 0.06, 6, root, c.accent, t=0.009)
    if lv == 4:
        band("crown", 0.1, 0.04 + fh + ph * 0.6, c.trim, root, t=0.012)
        clamps("crown_clamp", 0.1, 0.04 + fh + ph * 0.6, 4, c.accent, root, size=0.022, a0=R(45))
