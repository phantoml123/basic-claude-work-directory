"""Star Birds style buildings, second batch: power (Fission and Fusion Reactors, Fuel Cell Plant, Solar Concentrator,
Molten Salt Store) and extraction (Ice Miner, Deep Core Bore, and Venus's Acid Condenser, Carbon Cracker and Surface
Dredge)."""
import math

import kit
from kit import box, cyl, sphere, dome, torus, pipe, empty
from sb import (R, TAU, building, Colours, group, place, drum, cap_dome, band, clamps, dashes, slots, studs, coil_stack, lens,
                hex_panel, bulb, arm, ring_of)


def cooling_tower(name, r, h, z0, c, root, x=0.0, y=0.0, puff=True):
    """A waisted cooling tower: narrowing to a waist, flaring a little to its lip, with bands and a puff of steam."""
    drum(f"{name}_low", r, h * 0.58, z0, c.body, root, x=x, y=y, r2=r * 0.7, bevel=0.01)
    drum(f"{name}_high", r * 0.7, h * 0.42, z0 + h * 0.58, c.body, root, x=x, y=y, r2=r * 0.82, bevel=0.01)
    band(f"{name}_band", r * 0.86, z0 + h * 0.3, c.accent, root, t=max(0.012, r * 0.08), x=x, y=y)
    band(f"{name}_lip", r * 0.82, z0 + h, c.dark, root, t=max(0.012, r * 0.08), x=x, y=y)
    drum(f"{name}_mouth", r * 0.74, 0.01, z0 + h - 0.012, c.dark, root, x=x, y=y, bevel=0.0)


def reactor_dome(name, r, z0, c, root, x=0.0, y=0.0):
    """A small containment dome on a drum, ringed with slots."""
    drum(f"{name}_drum", r, r * 0.55, z0, c.dark, root, x=x, y=y)
    slots(f"{name}_slot", r * 1.01, z0 + r * 0.28, 6, c.trim, root, w=r * 0.3, h=r * 0.14, x=x, y=y)
    cap_dome(f"{name}_dome", r * 0.96, z0 + r * 0.55, c.body, root, height=0.85, x=x, y=y)
    band(f"{name}_band", r * 0.97, z0 + r * 0.55, c.accent, root, t=max(0.01, r * 0.08), x=x, y=y)


# ---------------------------------------------------------------------------------------------
# Fission Reactor: a big waisted cooling tower, puffing steam, over the reactor; containment domes round it

FISS = Colours("fission", body="#d7f5e6", accent="#ffcf3a", dark="#1d5e4a", trim="#ff8a3d", glass="#9cf0c8")


@building("fission", 0.62)
def fission(root, lv):
    c = FISS
    drum("foot", 0.36, 0.06, 0.0, c.dark, root)
    drum("hall", 0.32, 0.1, 0.06, c.accent, root)
    slots("hall_slot", 0.322, 0.11, 10, c.dark, root, w=0.05, h=0.03)
    clamps("hall_clamp", 0.34, 0.1, 4, c.trim, root, size=0.05, a0=R(45))
    th = (0, 0.42, 0.5, 0.56, 0.66)[lv]
    cooling_tower("tower", 0.26, th, 0.16, c, root)
    domes = {1: 0, 2: 2, 3: 3, 4: 4}[lv]
    for i, (a, x, y) in enumerate(ring_of(domes, 0.47, a0=R(90) if domes == 3 else 0)):
        reactor_dome(f"core{i}", 0.12, 0.0, c, root, x=x, y=y)
        arm(f"loop{i}", a, 0.32, 0.37, 0.07, c.accent, root, t=0.03)
    if lv >= 3:
        # A ring of glowing coolant lights round the hall roof.
        dashes("hall_dash", 0.28, 0.165, 14, c.glass, root, h=0.014)
    if lv == 4:
        # The final level: a crown ring round the tower's waist, with clamps.
        band("crown", 0.21, 0.16 + th * 0.62, c.trim, root, t=0.024)
        clamps("crown_clamp", 0.21, 0.16 + th * 0.62, 6, c.accent, root, size=0.035)


# ---------------------------------------------------------------------------------------------
# Fusion Reactor: a tokamak ring wrapped in magnet coils, round a central column with a plasma core

FUS = Colours("fusion", body="#e6dcff", accent="#ff4fa3", dark="#3b2470", trim="#5ef0ff", glass="#c7a8ff")


@building("fusion", 1.0)
def fusion(root, lv):
    c = FUS
    rr = (0, 0.5, 0.56, 0.62, 0.66)[lv]
    tube = (0, 0.12, 0.13, 0.14, 0.15)[lv]
    cz = 0.08 + tube
    n = (0, 8, 10, 12, 16)[lv]
    # Feet under the ring, the ring, and the magnet coils round it.
    for i, (a, x, y) in enumerate(ring_of(n // 2, rr, a0=TAU / n)):
        drum(f"foot{i}", tube * 0.7, cz - tube * 0.5, 0.0, c.dark, root, x=x, y=y, verts=24)
    torus("ring", rr, tube, (0, 0, cz), mat=c.body, parent=root)
    for i, (a, x, y) in enumerate(ring_of(n, rr)):
        torus(f"coil{i}", tube * 1.32, tube * 0.28, (x, y, cz), mat=c.accent if i % 2 == 0 else c.dark, rot=(R(90), 0, a + R(90)),
              parent=root)
    # The central column, spokes out to the ring, and the plasma core on top.
    ch = (0, 0.34, 0.4, 0.46, 0.52)[lv]
    drum("column_foot", 0.2, 0.06, 0.0, c.dark, root)
    drum("column", 0.13, ch, 0.06, c.body, root)
    band("column_band", 0.132, 0.06 + ch * 0.5, c.accent, root, t=0.018)
    slots("column_slot", 0.133, 0.06 + ch * 0.75, 6, c.dark, root, w=0.04, h=0.03)
    for i, (a, x, y) in enumerate(ring_of(4, 0.0, a0=R(45))):
        arm(f"spoke{i}", a, 0.12, rr - tube * 0.9, cz, c.dark, root, t=0.035)
    sphere("plasma", 0.09, (0, 0, 0.06 + ch + 0.09), mat=c.trim, parent=root)
    band("plasma_ring", 0.1, 0.06 + ch + 0.09, c.dark, root, t=0.016)
    if lv >= 2:
        clamps("column_clamp", 0.14, 0.06 + ch * 0.3, 4, c.trim, root, size=0.035)
    if lv >= 3:
        # A field ring of light round the whole machine, lying on the ground.
        dashes("field", rr + tube + 0.14, 0.01, 24, c.trim, root, h=0.014, w=0.024)
    if lv == 4:
        # The final level: the plasma core under a glass dome, and a second, tilted coil ring round it.
        cap_dome("core_glass", 0.15, 0.06 + ch, c.glass, root, height=1.0)
        band("halo", 0.2, 0.06 + ch + 0.1, c.accent, root, t=0.02)
        clamps("halo_clamp", 0.2, 0.06 + ch + 0.1, 4, c.trim, root, size=0.03, a0=R(45))


# ---------------------------------------------------------------------------------------------
# Fuel Cell Plant: a stack of cell plates (alternating colours, like a stack of discs) under a water bulb

FUEL_CELL = Colours("fuel_cell", body="#f3f8ff", accent="#27d3c3", dark="#22355e", trim="#ff7aa8", glass="#59b9ff")


def cell_stack(name, r, n, z0, root, c, x=0.0, y=0.0):
    """Plates stacked up: thin discs, alternating colours, with a dark spine of slots."""
    h = 0.032
    for k in range(n):
        drum(f"{name}{k}", r if k % 2 == 0 else r * 0.92, h, z0 + k * h, c.body if k % 2 == 0 else c.accent, root, x=x, y=y,
             bevel=0.008, verts=40)
    return z0 + n * h


@building("fuel_cell", 0.45)
def fuel_cell(root, lv):
    c = FUEL_CELL
    drum("foot", 0.3, 0.05, 0.0, c.dark, root)
    n = (0, 7, 9, 9, 11)[lv]
    top = cell_stack("plate", 0.22, n, 0.05, root, c)
    clamps("stack_clamp", 0.23, 0.05 + (top - 0.05) * 0.5, 4, c.trim, root, size=0.045, a0=R(45))
    drum("lid", 0.2, 0.04, top, c.dark, root)
    bulb("water", 0.1 if lv < 4 else 0.12, top + 0.04, c, root)
    if lv >= 2:
        band("stack_band", 0.225, 0.05 + (top - 0.05) * 0.25, c.dark, root, t=0.014)
    if lv >= 3:
        # Three small stacks round the big one, piped in.
        for i, (a, x, y) in enumerate(ring_of(3, 0.33, a0=R(90))):
            t2 = cell_stack(f"small{i}", 0.08, 6, 0.0, root, c, x=x, y=y)
            cap_dome(f"small_cap{i}", 0.075, t2, c.dark, root, height=0.5, x=x, y=y)
            arm(f"pipe{i}", a, 0.2, 0.27, 0.12, c.glass, root, t=0.026)
    if lv == 4:
        # The final level: a ring of steam vents round the lid.
        for i, (a, x, y) in enumerate(ring_of(4, 0.15, a0=R(45))):
            drum(f"vent{i}", 0.025, 0.05, top + 0.02, c.accent, root, x=x, y=y, verts=16)


# ---------------------------------------------------------------------------------------------
# Solar Concentrator: a big mirror dish following the Sun; later a receiver tower ringed by hexagonal mirrors

CONC = Colours("concentrator", body="#fff3dc", accent="#ffc12e", dark="#164e5c", trim="#ff6b5b", glass="#bfe9ff")


@building("concentrator", 0.9)
def concentrator(root, lv):
    c = CONC
    if lv <= 2:
        dr = 0.6 if lv == 1 else 0.72
        drum("foot", 0.3, 0.06, 0.0, c.dark, root)
        drum("pedestal", 0.2, 0.22, 0.06, c.body, root)
        band("pedestal_band", 0.202, 0.18, c.accent, root, t=0.018)
        clamps("pedestal_clamp", 0.24, 0.07, 4, c.trim, root, size=0.04, a0=R(45))
        sun = empty("sun_dish", (0, 0, 0.3), parent=root)
        g = group("dish_g", sun)
        kit.dish("dish", dr, 0.2, (0, 0, 0.1), mat=c.glass, parent=g)
        torus("dish_rim", dr, 0.03, (0, 0, 0.2), mat=c.body, parent=g)
        clamps("dish_clamp", dr, 0.2, 6, c.accent, g, size=0.05)
        drum("mast", 0.03, 0.42, 0.04, c.dark, g, verts=20)
        sphere("receiver", 0.07, (0, 0, 0.5), mat=c.accent, parent=g)
        band("receiver_ring", 0.075, 0.5, c.dark, g, t=0.014)
        place(g, (0, 0, 0.3), (R(28), 0, 0))
        return
    # Levels 3 and 4: a receiver tower ringed by hexagonal mirrors, each tilted in towards it.
    th = 0.62 if lv == 3 else 0.78
    drum("foot", 0.24, 0.06, 0.0, c.dark, root)
    drum("tower", 0.11, th, 0.06, c.body, root, r2=0.08)
    band("tower_band", 0.1, 0.06 + th * 0.4, c.accent, root, t=0.018)
    drum("receiver", 0.15, 0.12, 0.06 + th, c.accent, root)
    slots("receiver_slot", 0.152, 0.06 + th + 0.06, 8, c.dark, root, w=0.04, h=0.04)
    cap_dome("receiver_cap", 0.14, 0.06 + th + 0.12, c.body, root, height=0.6)
    rings = [(0.45, 6, 0.13)] if lv == 3 else [(0.4, 6, 0.12), (0.7, 12, 0.11)]
    for ri, (d, n, hr) in enumerate(rings):
        for i, (a, x, y) in enumerate(ring_of(n, d, a0=R(30) * ri)):
            drum(f"h_post{ri}_{i}", 0.03, 0.12, 0.0, c.dark, root, x=x, y=y, verts=16)
            g = group(f"h{ri}_{i}_g", root)
            hex_panel(f"h{ri}_{i}", hr, c, g, rim=c.body, spokes="sb_white")
            place(g, (x, y, 0.14), (R(30), 0, a + R(90)))
    if lv == 4:
        band("crown", 0.18, 0.06 + th + 0.2, c.trim, root, t=0.022)
        clamps("crown_clamp", 0.18, 0.06 + th + 0.2, 4, c.accent, root, size=0.035, a0=R(45))


# ---------------------------------------------------------------------------------------------
# Molten Salt Store: a squat insulated tank of hot salt, with a ring of heat fins and a hot window band

SALT = Colours("thermal_storage", body="#fff0e2", accent="#ff6a3d", dark="#5a1f2e", trim="#ffc93c", glass="#ff9b4a")


@building("thermal_storage", 0.6)
def thermal_storage(root, lv):
    c = SALT
    h = (0, 0.24, 0.3, 0.32, 0.38)[lv]
    drum("foot", 0.44, 0.05, 0.0, c.dark, root)
    drum("tank", 0.4, h, 0.05, c.body, root)
    drum("window", 0.405, h * 0.2, 0.05 + h * 0.45, c.glass, root, bevel=0.01)
    band("window_rim0", 0.41, 0.05 + h * 0.45, c.dark, root, t=0.012)
    band("window_rim1", 0.41, 0.05 + h * 0.65, c.dark, root, t=0.012)
    cap_dome("roof", 0.39, 0.05 + h, c.body, root, height=0.32)
    # Heat fins round the tank, evenly.
    nf = (0, 12, 16, 16, 20)[lv]
    for i, (a, x, y) in enumerate(ring_of(nf, 0.42)):
        box(f"fin{i}", (0.06, 0.016, h * 0.4), (x, y, 0.05 + h * 0.22), mat=c.accent, bevel=0.007, rot=(0, 0, a), parent=root)
    # The hot pipe up into the roof.
    rz = 0.05 + h + 0.39 * 0.32
    drum("inlet", 0.08, 0.08, rz - 0.02, c.accent, root, verts=32)
    band("inlet_ring", 0.082, rz + 0.04, c.dark, root, t=0.014)
    if lv >= 2:
        clamps("roof_clamp", 0.38, 0.05 + h, 6, c.trim, root, size=0.04)
    if lv >= 3:
        # Heat exchanger pods round the tank.
        for i, (a, x, y) in enumerate(ring_of(4, 0.53, a0=R(45))):
            drum(f"pod{i}", 0.06, 0.16, 0.0, c.accent, root, x=x, y=y, verts=24)
            cap_dome(f"pod_cap{i}", 0.058, 0.16, c.body, root, height=0.6, x=x, y=y)
            arm(f"pod_arm{i}", a, 0.42, 0.48, 0.1, c.dark, root, t=0.026)
    if lv == 4:
        # The final level: a coil crown over the inlet.
        coil_stack("crown", 0.1, rz + 0.06, rz + 0.24, 4, c.trim, c.dark, root)
        sphere("crown_orb", 0.05, (0, 0, rz + 0.3), mat=c.glass, parent=root)


# ---------------------------------------------------------------------------------------------
# Ice Miner: a housing crowned with ice crystals round a glass melt dome

ICE = Colours("ice_miner", body="#f1fbff", accent="#4fb9ff", dark="#1e3a6e", trim="#ffd25a", glass="#bfe9ff")


def crystal(name, r, h, root, mat):
    """A hexagonal ice crystal with a pointed tip, standing on the origin (put it in a group to tilt and place it)."""
    cyl(f"{name}_prism", r, h, (0, 0, h / 2), mat=mat, bevel=0.006, verts=6, parent=root)
    cyl(f"{name}_tip", r, r * 1.5, (0, 0, h + r * 0.75), mat=mat, bevel=0.0, verts=6, parent=root, r2=0.0)


@building("ice_miner", 0.45)
def ice_miner(root, lv):
    c = ICE
    drum("foot", 0.38, 0.05, 0.0, c.dark, root)
    hh = (0, 0.14, 0.16, 0.18, 0.2)[lv]
    drum("housing", 0.34, hh, 0.05, c.body, root)
    band("housing_band", 0.342, 0.05 + hh * 0.45, c.accent, root, t=0.016)
    clamps("housing_clamp", 0.36, 0.09, 4, c.accent, root, size=0.05, a0=R(45))
    top = 0.05 + hh
    # The melt dome in the middle: glass, with water inside.
    cap_dome("melt", 0.13, top, c.glass, root, height=0.9)
    drum("melt_rim", 0.15, 0.03, top - 0.01, c.dark, root)
    # The crown of ice crystals round it, leaning out.
    n = (0, 6, 8, 8, 10)[lv]
    ch = (0, 0.16, 0.2, 0.22, 0.24)[lv]
    for i, (a, x, y) in enumerate(ring_of(n, 0.24)):
        g = group(f"ice{i}_g", root)
        crystal(f"ice{i}", 0.035, ch * (1.0 if i % 2 == 0 else 0.78), g, c.glass if i % 2 else "sb_white")
        place(g, (x, y, top - 0.01), (0, R(18), a))
    if lv >= 3:
        # A second, inner ring of crystals, and dashed lights on the housing.
        for i, (a, x, y) in enumerate(ring_of(6, 0.13, a0=R(30))):
            g = group(f"inner{i}_g", root)
            crystal(f"inner{i}", 0.025, ch * 0.6, g, c.glass)
            place(g, (x, y, top + 0.06), (0, R(10), a))
        dashes("housing_dash", 0.31, 0.05 + hh * 0.8, 12, c.trim, root, h=0.012)
    if lv == 4:
        # The final level: one giant crystal rising out of the dome.
        g = group("king_g", root)
        crystal("king", 0.06, 0.34, g, c.accent)
        place(g, (0, 0, top + 0.05))


# ---------------------------------------------------------------------------------------------
# Deep Core Bore: a tall tower of stacked rings driving a bore kilometres down, over a heavy drive drum

DEEP = Colours("deep_bore", body="#e3e0f5", accent="#ffb83d", dark="#2e2654", trim="#2ec4b6", glass="#bba8ff")


@building("deep_bore", 0.7)
def deep_bore(root, lv):
    c = DEEP
    drum("foot", 0.5, 0.06, 0.0, c.dark, root)
    drum("drive", 0.44, 0.14, 0.06, c.body, root)
    slots("drive_slot", 0.442, 0.13, 12, c.dark, root, w=0.05, h=0.03)
    dashes("drive_dash", 0.34, 0.205, 16, c.accent, root, h=0.012)
    clamps("drive_clamp", 0.46, 0.12, 6, c.accent, root, size=0.05)
    # The tower: drums stacked smaller as they go up, each with a gold ring, and the bore spinning in its middle.
    tiers = (0, 3, 4, 5, 6)[lv]
    z = 0.2
    r = 0.24
    for k in range(tiers):
        h = 0.12
        drum(f"tier{k}", r, h, z, c.body if k % 2 == 0 else c.dark, root, verts=48)
        band(f"tier_ring{k}", r * 1.02, z + h, c.accent, root, t=0.016)
        z += h
        r *= 0.86
    spin = empty("spin_bore", (0, 0, z), parent=root)
    drum("bore_head", r * 0.9, 0.08, z, c.trim, spin, verts=32)
    for i, (a, x, y) in enumerate(ring_of(3, r * 0.7)):
        box(f"bore_tooth{i}", (0.05, 0.03, 0.05), (x, y, z + 0.1), mat=c.accent, bevel=0.012, rot=(0, 0, a), parent=spin)
    cap_dome("bore_cap", r * 0.6, z + 0.08, c.glass, root, height=0.8)
    if lv >= 3:
        # Buttress fins round the tower's foot.
        for i, (a, x, y) in enumerate(ring_of(4, 0.26, a0=R(45))):
            box(f"buttress{i}", (0.18, 0.04, 0.26), (x, y, 0.2 + 0.13), mat=c.dark, bevel=0.015, rot=(0, 0, a), parent=root)
    if lv == 4:
        # The final level: a platinum ring orbiting the top on four arms.
        band("crown", r + 0.14, z + 0.04, c.accent, root, t=0.024)
        for i, (a, x, y) in enumerate(ring_of(4, 0.0, a0=R(45))):
            arm(f"crown_arm{i}", a, r * 0.8, r + 0.13, z + 0.04, c.body, root, t=0.022)


# ---------------------------------------------------------------------------------------------
# Acid Condenser (Venus): collector vanes catching acid droplets from the clouds, round a condenser column

ACID = Colours("acid_condenser", body="#effbd0", accent="#a6e22e", dark="#1f4d2b", trim="#ffd23f", glass="#d8ff5a")


@building("acid_condenser", 0.5)
def acid_condenser(root, lv):
    c = ACID
    drum("foot", 0.3, 0.05, 0.0, c.dark, root)
    ch = (0, 0.4, 0.46, 0.52, 0.6)[lv]
    drum("column", 0.1, ch, 0.05, c.body, root)
    for k in range(3):
        band(f"column_band{k}", 0.102, 0.05 + ch * (0.25 + 0.25 * k), c.accent, root, t=0.014)
    bulb("drip", 0.07, 0.05 + ch, c, root)
    # Vanes: tall thin collector sails standing out from the column like a turbine's.
    n = (0, 4, 6, 8, 8)[lv]
    vh = ch * 0.8
    for i, (a, x, y) in enumerate(ring_of(n, 0.24)):
        box(f"vane{i}", (0.26, 0.022, vh), (x, y, 0.05 + vh / 2), mat=c.glass, bevel=0.009, rot=(0, 0, a), parent=root)
        box(f"vane_edge{i}", (0.03, 0.03, vh + 0.02), (math.cos(a) * 0.37, math.sin(a) * 0.37, 0.05 + vh / 2), mat=c.body,
            bevel=0.012, rot=(0, 0, a), parent=root)
        sphere(f"vane_tip{i}", 0.02, (math.cos(a) * 0.37, math.sin(a) * 0.37, 0.06 + vh), mat=c.trim, parent=root, segments=12)
    if lv >= 3:
        band("vane_ring", 0.37, 0.05 + vh * 0.55, c.dark, root, t=0.016)
    if lv == 4:
        clamps("crown_clamp", 0.11, 0.05 + ch * 0.85, 4, c.trim, root, size=0.035, a0=R(45))


# ---------------------------------------------------------------------------------------------
# Carbon Cracker (Venus): a big ducted fan drawing in the air over a reactor drum, carbon blocks stacked round it

CARB = Colours("carbon_cracker", body="#efe7da", accent="#ff7b2e", dark="#2b2f38", trim="#ffd25a", glass="#ffb066")


def ducted_fan(name, r, z, c, root, x=0.0, y=0.0):
    """A ducted fan facing up: a thick ring with its blades turning inside."""
    torus(f"{name}_duct", r, r * 0.17, (x, y, z), mat=c.accent, parent=root)
    drum(f"{name}_bowl", r * 0.95, 0.04, z - 0.06, c.dark, root, x=x, y=y, verts=40)
    spin = empty(f"spin_{name}", (x, y, z), parent=root)
    for i, (a, bx, by) in enumerate(ring_of(6, r * 0.45)):
        box(f"{name}_blade{i}", (r * 0.85, r * 0.25, 0.012), (x + bx, y + by, z - 0.01), mat=c.body, bevel=0.005, rot=(R(16), 0, a),
            parent=spin)
    sphere(f"{name}_hub", r * 0.18, (x, y, z), mat=c.trim, scale=(1, 1, 0.6), parent=spin, segments=16)


@building("carbon_cracker", 0.6)
def carbon_cracker(root, lv):
    c = CARB
    drum("foot", 0.42, 0.05, 0.0, c.dark, root)
    rh = (0, 0.2, 0.24, 0.26, 0.3)[lv]
    drum("reactor", 0.36, rh, 0.05, c.body, root)
    slots("reactor_slot", 0.362, 0.05 + rh * 0.5, 10, c.glass, root, w=0.05, h=0.04)
    clamps("reactor_clamp", 0.38, 0.09, 4, c.accent, root, size=0.05, a0=R(45))
    fr = (0, 0.24, 0.26, 0.28, 0.3)[lv]
    drum("fan_mount", 0.3, 0.06, 0.05 + rh, c.dark, root)
    ducted_fan("fan", fr, 0.05 + rh + 0.1, c, root)
    # Carbon: black blocks stacked in four piles round the reactor.
    pile = (0, 2, 3, 3, 4)[lv]
    for i, (a, x, y) in enumerate(ring_of(4, 0.46, a0=R(45))):
        for k in range(pile):
            box(f"carbon{i}_{k}", (0.07, 0.07, 0.055), (x, y, 0.03 + k * 0.058), mat=c.dark, bevel=0.012, rot=(0, 0, a + k * 0.3),
                parent=root)
    if lv >= 3:
        dashes("reactor_dash", 0.3, 0.06 + rh + 0.06, 12, c.trim, root, h=0.012)
    if lv == 4:
        # The final level: a cracking coil standing up through the fan's hub.
        coil_stack("coil", 0.06, 0.05 + rh + 0.12, 0.05 + rh + 0.38, 5, c.trim, c.dark, root)
        sphere("coil_orb", 0.05, (0, 0, 0.05 + rh + 0.44), mat=c.glass, parent=root)


# ---------------------------------------------------------------------------------------------
# Surface Dredge (Venus): booms from a winch tower lowering heat-proof buckets to the surface far below

DREDGE = Colours("dredge", body="#ffd84a", accent="#27407a", dark="#1b2440", trim="#ffffff", glass="#9fe3ff")


@building("dredge", 0.55)
def dredge(root, lv):
    c = DREDGE
    drum("foot", 0.3, 0.05, 0.0, c.dark, root)
    th = (0, 0.36, 0.42, 0.48, 0.54)[lv]
    drum("tower", 0.17, th, 0.05, c.body, root)
    band("tower_band", 0.172, 0.05 + th * 0.4, c.accent, root, t=0.018)
    slots("tower_slot", 0.172, 0.05 + th * 0.7, 6, c.accent, root, w=0.04, h=0.03)
    cap_dome("tower_cap", 0.17, 0.05 + th, c.accent, root, height=0.5)
    n = (0, 2, 3, 4, 4)[lv]
    reach = 0.44
    spin = empty("spin_booms", (0, 0, 0.05 + th), parent=root)
    for i, (a, x, y) in enumerate(ring_of(n, reach)):
        # The boom, the drum at its root, and the bucket hanging off its end.
        arm(f"boom{i}", a, 0.12, reach, 0.05 + th * 0.92, c.body, spin, t=0.035)
        cyl(f"winch{i}", 0.05, 0.08, (math.cos(a) * 0.18, math.sin(a) * 0.18, 0.05 + th * 0.92), mat=c.accent, bevel=0.012, verts=24,
            rot=(R(90), 0, a + R(90)), parent=spin)
        bob = empty(f"bob_bucket{i}", (x, y, 0.05 + th * 0.5), parent=spin)
        pipe(f"cable{i}", (x, y, 0.05 + th * 0.92), (x, y, 0.05 + th * 0.4), r=0.006, mat=c.dark, parent=bob)
        drum(f"bucket{i}", 0.055, 0.08, 0.05 + th * 0.3, c.accent, bob, x=x, y=y, verts=24, r2=0.04)
        band(f"bucket_rim{i}", 0.056, 0.05 + th * 0.3 + 0.08, c.body, bob, t=0.01, x=x, y=y)
    if lv >= 3:
        clamps("tower_clamp", 0.18, 0.1, 4, c.accent, root, size=0.04, a0=R(45))
    if lv == 4:
        cap_dome("lookout", 0.08, 0.05 + th + 0.08, c.glass, root, height=1.0)
