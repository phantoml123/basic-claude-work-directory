"""Star Birds style buildings, second batch: power (Fission and Fusion Reactors, Fuel Cell Plant, Solar Concentrator,
Molten Salt Store) and extraction (Ice Miner, Deep Core Bore, and Venus's Acid Condenser, Carbon Cracker and Surface
Dredge). What each does shows in its working parts."""
import math

import kit
from kit import box, cyl, sphere, dome, torus, pipe, empty
from sb import (R, TAU, building, Colours, group, place, drum, cap_dome, band, clamps, dashes, slots, studs, coil_stack,
                hex_panel, arm, ring_of, seam, panel_lines, rivets, grilles, window_strip, manifold, fins_round)
from sb_batch1 import rocks, cut_above


def liquid_window(name, r, z, h, root, liquid, frame, x=0.0, y=0.0, n=8, fill=0.6):
    """A window band round a tank showing the liquid inside up to its level."""
    drum(f"{name}_empty", r * 0.96, h, z, "water_plant_air", root, x=x, y=y, bevel=0.0)
    drum(f"{name}_liquid", r * 0.97, h * fill, z, liquid, root, x=x, y=y, bevel=0.0)
    band(f"{name}_sill", r, z, frame, root, t=max(0.007, r * 0.05), x=x, y=y)
    band(f"{name}_lintel", r, z + h, frame, root, t=max(0.007, r * 0.05), x=x, y=y)
    for i in range(n):
        a = TAU * i / n
        box(f"{name}_mullion{i}", (0.012, max(0.01, r * 0.07), h), (x + math.cos(a) * r * 0.98, y + math.sin(a) * r * 0.98, z + h / 2),
            mat=frame, bevel=0.003, rot=(0, 0, a), parent=root)


# ---------------------------------------------------------------------------------------------
# Fission Reactor: a containment dome with control-rod drives on top, ringed by ribbed cooling towers

FISS = Colours("fission", body="#d4efe3", accent="#f2c14e", dark="#1d5a48", trim="#e8762c", glass="#9cf0c8")


def cooling_tower(name, r, h, z0, c, root, x=0.0, y=0.0):
    """A waisted cooling tower with horizontal ribs, an accent band and a dark mouth."""
    drum(f"{name}_low", r, h * 0.58, z0, c.body, root, x=x, y=y, r2=r * 0.72, bevel=0.006)
    drum(f"{name}_high", r * 0.72, h * 0.42, z0 + h * 0.58, c.body, root, x=x, y=y, r2=r * 0.82, bevel=0.006)
    for k in range(5):
        u = (k + 1) / 6
        rr = r + (r * 0.72 - r) * min(1.0, u / 0.58) if u <= 0.58 else r * 0.72 + (r * 0.82 - r * 0.72) * (u - 0.58) / 0.42
        seam(f"{name}_rib{k}", rr * 1.005, z0 + h * u, root, x=x, y=y)
    band(f"{name}_band", r * 0.9, z0 + h * 0.22, c.accent, root, t=max(0.008, r * 0.05), x=x, y=y)
    band(f"{name}_lip", r * 0.82, z0 + h, c.dark, root, t=max(0.008, r * 0.05), x=x, y=y)
    drum(f"{name}_mouth", r * 0.76, 0.01, z0 + h - 0.012, "sb_gunmetal", root, x=x, y=y, bevel=0.0)
    for i, (a, bx, by) in enumerate(ring_of(6, r * 0.98)):
        box(f"{name}_leg{i}", (0.02, 0.014, 0.05), (x + bx, y + by, z0 + 0.025), mat=c.dark, bevel=0.004, rot=(0, R(-12), a), parent=root)


@building("fission", 0.62)
def fission(root, lv):
    c = FISS
    dr = (0, 0.18, 0.2, 0.22, 0.24)[lv]
    drum("foot", dr + 0.08, 0.05, 0.0, c.dark, root)
    drum("hall", dr + 0.05, 0.12, 0.05, c.body, root)
    window_strip("hall_win", dr + 0.052, 0.12, 0.03, 10, root, "sb_gunmetal", c.dark)
    grilles("hall_vent", dr + 0.054, 0.08, 4, root, c.accent, w=0.06, h=0.04, k=3, a0=R(45))
    drum("drum", dr, 0.1, 0.17, c.accent, root)
    panel_lines("drum_panel", dr * 1.003, 0.18, 0.26, 12, root)
    cap_dome("dome", dr, 0.27, c.body, root, height=0.8)
    rivets("dome_rivet", dr * 1.0, 0.275, 24, root)
    # Control-rod drives: a ring of little cylinders on the dome's crown, round a hatch.
    cz = 0.27 + dr * 0.8
    drum("crown_hatch", dr * 0.3, 0.03, cz - 0.02, c.dark, root, verts=32)
    for i, (a, x, y) in enumerate(ring_of(8, dr * 0.42)):
        z = 0.27 + dr * 0.8 * math.sqrt(max(0.0, 1 - 0.42 ** 2)) - 0.01
        drum(f"rod{i}", 0.016, 0.07, z, "sb_metal", root, x=x, y=y, verts=12)
        sphere(f"rod_cap{i}", 0.017, (x, y, z + 0.07), mat=c.accent, parent=root, segments=10)
    # Cooling towers round the reactor, coolant loops out to each.
    n = (0, 2, 3, 4, 4)[lv]
    th = (0, 0.36, 0.42, 0.46, 0.54)[lv]
    tr = (0, 0.12, 0.12, 0.11, 0.12)[lv]
    d = 0.62 - tr - 0.04
    for i, (a, x, y) in enumerate(ring_of(n, d, a0=R(90) if n == 3 else 0)):
        cooling_tower(f"tower{i}", tr, th, 0.0, c, root, x=x, y=y)
        for k in (-1, 1):
            b = a + k * 0.09
            pipe(f"loop{i}_{k}", (math.cos(b) * (dr + 0.05), math.sin(b) * (dr + 0.05), 0.08), (x - math.cos(a) * tr * 0.9 + math.cos(b) * 0.0,
                 y - math.sin(a) * tr * 0.9, 0.08), r=0.012, mat=c.trim if k < 0 else "sb_metal", parent=root)
    if lv >= 3:
        manifold("coolant", dr + 0.06, 0.16, 8, root, c.trim, t=0.01)
    if lv == 4:
        band("crown", dr * 0.55, cz + 0.06, c.trim, root, t=0.014)
        clamps("crown_clamp", dr * 0.55, cz + 0.06, 4, c.accent, root, size=0.026, a0=R(45))


# ---------------------------------------------------------------------------------------------
# Fusion Reactor: a slim tokamak ring threaded through D-shaped magnet coils on pylons, round a central solenoid

FUS = Colours("fusion", body="#e8e2f7", accent="#e8459a", dark="#3a2a6a", trim="#58d8f0", glass="#c9b6ff")


def d_coil(name, a, rr, cz, tube, root, mat):
    """A magnet coil: a slim hoop round the ring's tube, with a clamp block on its outside."""
    x, y = math.cos(a) * rr, math.sin(a) * rr
    torus(f"{name}", tube * 1.45, 0.014, (x, y, cz), mat=mat, rot=(R(90), 0, a + R(90)), parent=root)
    torus(f"{name}_b", tube * 1.45, 0.014, (x + math.cos(a + R(90)) * 0.03, y + math.sin(a + R(90)) * 0.03, cz), mat=mat,
          rot=(R(90), 0, a + R(90)), parent=root)
    box(f"{name}_block", (0.04, 0.05, 0.05), (math.cos(a) * (rr + tube * 1.45), math.sin(a) * (rr + tube * 1.45), cz), mat="sb_gunmetal",
        bevel=0.01, rot=(0, 0, a), parent=root)


@building("fusion", 1.0)
def fusion(root, lv):
    c = FUS
    rr = (0, 0.5, 0.56, 0.62, 0.66)[lv]
    tube = (0, 0.075, 0.08, 0.085, 0.09)[lv]
    cz = 0.12 + tube * 1.5
    n = (0, 12, 14, 16, 18)[lv]
    torus("ring", rr, tube, (0, 0, cz), mat=c.body, parent=root)
    seam("ring_seam_top", rr, cz + tube * 0.98, root)
    for i, (a, x, y) in enumerate(ring_of(n, rr)):
        d_coil(f"coil{i}", a, rr, cz, tube, root, c.accent if i % 2 == 0 else c.dark)
        if i % 2 == 0:
            drum(f"pylon{i}", 0.03, cz - tube * 1.5 - 0.0, 0.0, c.dark, root, x=x, y=y, verts=16)
    # The central solenoid: a tall coil stack, with the control room at its foot.
    sh = (0, 0.34, 0.4, 0.46, 0.52)[lv]
    drum("hub", 0.2, 0.08, 0.0, c.dark, root)
    window_strip("hub_win", 0.202, 0.05, 0.024, 8, root, "sb_gunmetal", c.dark)
    coil_stack("solenoid", 0.11, 0.08, 0.08 + sh, 8, c.accent, c.body, root)
    drum("solenoid_cap", 0.12, 0.04, 0.08 + sh, c.dark, root)
    sphere("plasma", 0.05, (0, 0, 0.08 + sh + 0.08), mat=c.trim, parent=root)
    for i, (a, x, y) in enumerate(ring_of(4, 0.0, a0=R(45))):
        arm(f"feed{i}", a, 0.12, rr - tube * 1.6, 0.06, c.trim, root, t=0.022)
    if lv >= 2:
        # Neutral-beam injectors: long barrels on the ground, aimed in at the ring.
        for i, (a, x, y) in enumerate(ring_of(2 if lv == 2 else 4, rr + tube + 0.16, a0=0)):
            g = group(f"injector{i}_g", root)
            cyl(f"injector{i}", 0.04, 0.22, (0, 0, 0), mat=c.body, bevel=0.01, verts=24, rot=(0, R(90), 0), parent=g)
            for k in range(3):
                torus(f"injector_band{i}_{k}", 0.042, 0.007, (-0.08 + 0.08 * k, 0, 0), mat=c.accent, rot=(0, R(90), 0), parent=g)
            box(f"injector_box{i}", (0.1, 0.1, 0.09), (0.13, 0, -0.01), mat=c.dark, bevel=0.015, parent=g)
            place(g, (x, y, cz), (0, 0, a + math.pi))
    if lv >= 3:
        dashes("field", rr + tube + 0.04, 0.008, 28, c.trim, root)
    if lv == 4:
        cap_dome("core_glass", 0.1, 0.08 + sh + 0.02, c.glass, root, height=1.1)
        band("halo", 0.16, 0.08 + sh + 0.08, c.accent, root, t=0.012)
        clamps("halo_clamp", 0.16, 0.08 + sh + 0.08, 4, c.trim, root, size=0.026, a0=R(45))


# ---------------------------------------------------------------------------------------------
# Fuel Cell Plant: a stack of plates clamped by tie rods, fed from hydrogen and oxygen spheres, water out of the top

FUEL_CELL = Colours("fuel_cell", body="#f1f6fb", accent="#1fb9a9", dark="#22365c", trim="#e86b9a", glass="#59b9ff")
kit.PALETTE["fuel_cell_o2"] = ("#bfe3ff", 0.0, 0.3, 0)


def plate_stack(name, r, n, z0, root, c, x=0.0, y=0.0):
    """Cell plates stacked between two end plates, clamped by tie rods."""
    drum(f"{name}_end0", r * 1.08, 0.03, z0, c.dark, root, x=x, y=y)
    z = z0 + 0.03
    for k in range(n):
        drum(f"{name}{k}", r if k % 2 == 0 else r * 0.94, 0.02, z, c.body if k % 2 == 0 else c.accent, root, x=x, y=y, bevel=0.004, verts=40)
        z += 0.02
    drum(f"{name}_end1", r * 1.08, 0.03, z, c.dark, root, x=x, y=y)
    for i, (a, rx, ry) in enumerate(ring_of(4, r * 1.03, a0=R(45))):
        pipe(f"{name}_rod{i}", (x + rx, y + ry, z0), (x + rx, y + ry, z + 0.04), r=0.007, mat="sb_metal", parent=root)
        sphere(f"{name}_nut{i}", 0.011, (x + rx, y + ry, z + 0.042), mat="sb_metal", parent=root, segments=8)
    return z + 0.03


def gas_sphere(name, x, y, r, mat, root, c):
    drum(f"{name}_collar", r * 0.5, r * 0.4, 0.0, c.dark, root, x=x, y=y, verts=24)
    sphere(name, r, (x, y, r * 1.25), mat=mat, parent=root)
    band(f"{name}_belt", r, r * 1.25, c.dark, root, t=max(0.006, r * 0.06), x=x, y=y)
    drum(f"{name}_valve", r * 0.2, r * 0.3, r * 2.2, "sb_metal", root, x=x, y=y, verts=16)


@building("fuel_cell", 0.45)
def fuel_cell(root, lv):
    c = FUEL_CELL
    drum("foot", 0.24, 0.04, 0.0, c.dark, root)
    n = (0, 8, 11, 11, 14)[lv]
    top = plate_stack("stack", 0.17, n, 0.04, root, c)
    # Water comes out of the top into a little bulb (the waterline shows).
    from sb_batch1 import water_bulb
    water_bulb("water", 0.07 if lv < 4 else 0.085, top, root, fill=0.55)
    # Hydrogen (white) and oxygen (pale blue) spheres in pairs, piped into the stack.
    pairs = 1 if lv <= 2 else 2
    for i, (a, x, y) in enumerate(ring_of(2 * pairs, 0.33, a0=0 if pairs == 1 else R(45))):
        mat = c.body if i % 2 == 0 else "fuel_cell_o2"
        gas_sphere(f"gas{i}", x, y, 0.075, mat, root, c)
        arm(f"gas_pipe{i}", a, 0.18, 0.27, 0.06, c.accent, root, t=0.018)
    if lv >= 2:
        clamps("stack_clamp", 0.18, 0.04 + (top - 0.04) * 0.5, 4, c.trim, root, size=0.03, a0=R(45) if pairs == 1 else 0)
    if lv == 4:
        manifold("feed", 0.2, 0.06, 4, root, c.accent, t=0.01)


# ---------------------------------------------------------------------------------------------
# Solar Concentrator: a mirror dish of petals following the Sun, its receiver at the focus; later a tower of heliostats

CONC = Colours("concentrator", body="#fbf1df", accent="#f0b429", dark="#164e5c", trim="#e8594b", glass="#cfefff")


@building("concentrator", 0.9)
def concentrator(root, lv):
    c = CONC
    if lv <= 2:
        dr = 0.6 if lv == 1 else 0.72
        drum("foot", 0.28, 0.05, 0.0, c.dark, root)
        drum("pedestal", 0.18, 0.2, 0.05, c.body, root)
        grilles("pedestal_vent", 0.182, 0.13, 4, root, c.accent, w=0.06, h=0.05, k=4, a0=R(45))
        drum("drive_ring", 0.2, 0.04, 0.25, c.accent, root)
        studs("drive_teeth", 0.2, 0.27, 24, c.dark, root, s=0.01)
        sun = empty("sun_dish", (0, 0, 0.3), parent=root)
        g = group("dish_g", sun)
        kit.dish("dish", dr, 0.2, (0, 0, 0.1), mat=c.glass, parent=g)
        for i in range(12):
            a = TAU * i / 12
            box(f"petal{i}", (dr * 0.88, 0.008, 0.008), (math.cos(a) * dr * 0.5, math.sin(a) * dr * 0.5, 0.06 + 0.13 * 0.5), mat=c.dark,
                bevel=0.0, rot=(0, -math.atan2(0.14, dr * 0.88), a), parent=g)
        torus("dish_rim", dr, 0.018, (0, 0, 0.2), mat=c.body, parent=g)
        clamps("dish_clamp", dr, 0.2, 6, c.accent, g)
        for i, (a, x, y) in enumerate(ring_of(3, dr * 0.95, a0=R(90))):
            pipe(f"focus_arm{i}", (x, y, 0.2), (0, 0, 0.5), r=0.008, mat="sb_metal", parent=g)
        drum("receiver", 0.06, 0.08, 0.46, c.dark, g, verts=24)
        drum("receiver_hot", 0.062, 0.03, 0.46, "sb_molten", g, verts=24, bevel=0.003)
        place(g, (0, 0, 0.3), (R(28), 0, 0))
        return
    # Levels 3 and 4: a receiver tower (its hot window glowing) ringed by hexagonal mirrors tilted in towards it.
    th = 0.62 if lv == 3 else 0.78
    drum("foot", 0.22, 0.05, 0.0, c.dark, root)
    drum("tower", 0.1, th, 0.05, c.body, root, r2=0.075)
    for k in range(4):
        seam(f"tower_seam{k}", 0.1 - 0.025 * (k + 1) / 5, 0.05 + th * (k + 1) / 5, root)
    drum("receiver", 0.13, 0.14, 0.05 + th, c.dark, root)
    drum("receiver_hot", 0.132, 0.06, 0.05 + th + 0.04, "sb_molten", root, bevel=0.003)
    cap_dome("receiver_cap", 0.12, 0.05 + th + 0.14, c.body, root, height=0.5)
    rings = [(0.45, 6, 0.13)] if lv == 3 else [(0.4, 6, 0.12), (0.7, 12, 0.11)]
    for ri, (d, n, hr) in enumerate(rings):
        for i, (a, x, y) in enumerate(ring_of(n, d, a0=R(30) * ri)):
            drum(f"h_post{ri}_{i}", 0.025, 0.12, 0.0, c.dark, root, x=x, y=y, verts=16)
            g = group(f"h{ri}_{i}_g", root)
            hex_panel(f"h{ri}_{i}", hr, c, g, rim=c.body, spokes="sb_white")
            place(g, (x, y, 0.14), (0, -R(30), a))
    if lv == 4:
        band("crown", 0.16, 0.05 + th + 0.2, c.trim, root, t=0.016)
        clamps("crown_clamp", 0.16, 0.05 + th + 0.2, 4, c.accent, root, size=0.028, a0=R(45))


# ---------------------------------------------------------------------------------------------
# Molten Salt Store: an insulated tank with a window onto the hot salt, heat fins, and heat exchangers round it

SALT = Colours("thermal_storage", body="#f6ece2", accent="#e8592f", dark="#5a1f2e", trim="#f2c14e", glass="#ff9b4a")


@building("thermal_storage", 0.6)
def thermal_storage(root, lv):
    c = SALT
    h = (0, 0.26, 0.32, 0.34, 0.4)[lv]
    drum("foot", 0.43, 0.04, 0.0, c.dark, root)
    drum("tank_low", 0.4, h * 0.45, 0.04, c.body, root)
    liquid_window("salt", 0.4, 0.04 + h * 0.45, h * 0.22, root, "sb_molten", c.dark, n=12, fill=0.7)
    drum("tank_high", 0.4, h * 0.33, 0.04 + h * 0.67, c.body, root)
    panel_lines("tank_panel", 0.401, 0.05, 0.04 + h * 0.44, 16, root)
    cap_dome("roof", 0.39, 0.04 + h, c.body, root, height=0.3)
    rivets("roof_rivet", 0.39, 0.04 + h + 0.01, 32, root)
    nf = (0, 12, 16, 16, 20)[lv]
    fins_round("fin", 0.4, 0.06, 0.04 + h * 0.4, nf, root, c.accent, depth=0.035, t=0.01)
    rz = 0.04 + h + 0.39 * 0.3
    # Insulated hot pipes running down the roof from the inlet to the window onto the salt.
    for i, (a, x, y) in enumerate(ring_of(4, 0.0, a0=R(45))):
        pts = []
        for k in range(9):
            phi = R(14) + (R(88) - R(14)) * k / 8
            rad = 0.39 * math.sin(phi) * 1.03
            pts.append((math.cos(a) * rad, math.sin(a) * rad, 0.04 + h + 0.39 * 0.3 * math.cos(phi) * 1.06))
        pts.append((math.cos(a) * 0.415, math.sin(a) * 0.415, 0.04 + h * 0.67))
        for k in range(len(pts) - 1):
            pipe(f"hot_line{i}_{k}", pts[k], pts[k + 1], r=0.018, mat=c.accent, parent=root)
        for k in (2, 5):
            torus(f"hot_line_clip{i}_{k}", 0.022, 0.006, pts[k], mat=c.dark, rot=(R(90), 0, a + R(90)), parent=root)
    drum("inlet", 0.07, 0.07, rz - 0.02, c.accent, root, verts=32)
    band("inlet_ring", 0.072, rz + 0.04, c.dark, root, t=0.01)
    for i, (a, x, y) in enumerate(ring_of(2, 0.06)):
        pipe(f"hot_pipe{i}", (x, y, rz + 0.05), (x, y, rz + 0.13), r=0.014, mat="sb_metal", parent=root)
    if lv >= 2:
        clamps("roof_clamp", 0.38, 0.04 + h, 6, c.trim, root)
    if lv >= 3:
        for i, (a, x, y) in enumerate(ring_of(4, 0.52, a0=R(45))):
            g = group(f"hx{i}_g", root)
            cyl(f"hx{i}", 0.04, 0.16, (0, 0, 0), mat=c.body, bevel=0.01, verts=24, rot=(R(90), 0, 0), parent=g)
            for k in (-1, 1):
                torus(f"hx_flange{i}_{k}", 0.042, 0.008, (0, k * 0.07, 0), mat=c.accent, rot=(R(90), 0, 0), parent=g)
            place(g, (x, y, 0.07), (0, 0, a))
            arm(f"hx_pipe{i}", a, 0.42, 0.49, 0.07, c.dark, root, t=0.02)
    if lv == 4:
        coil_stack("crown", 0.08, rz + 0.06, rz + 0.22, 4, c.trim, c.dark, root)
        sphere("crown_orb", 0.045, (0, 0, rz + 0.27), mat=c.glass, parent=root)


# ---------------------------------------------------------------------------------------------
# Ice Miner: a heated drill in a frosted bore hole, ice crystals heaped round it, a melt tank's water level showing

ICE = Colours("ice_miner", body="#eef8fd", accent="#3aa7ef", dark="#1e3a6e", trim="#f2c14e", glass="#bfe9ff")


def crystal(name, r, h, root, mat):
    """A hexagonal ice crystal with a pointed tip, standing on the origin (put it in a group to tilt and place it)."""
    cyl(f"{name}_prism", r, h, (0, 0, h / 2), mat=mat, bevel=0.004, verts=6, parent=root)
    cyl(f"{name}_tip", r, r * 1.5, (0, 0, h + r * 0.75), mat=mat, bevel=0.0, verts=6, parent=root, r2=0.0)


@building("ice_miner", 0.45)
def ice_miner(root, lv):
    c = ICE
    drum("foot", 0.38, 0.04, 0.0, c.dark, root)
    hh = (0, 0.14, 0.16, 0.18, 0.2)[lv]
    drum("housing", 0.35, hh, 0.04, c.body, root)
    seam("housing_seam", 0.351, 0.04 + hh * 0.7, root)
    panel_lines("housing_panel", 0.351, 0.05, 0.04 + hh * 0.68, 12, root)
    grilles("housing_vent", 0.352, 0.04 + hh * 0.38, 4, root, c.accent, w=0.06, h=0.045, a0=R(45))
    top = 0.04 + hh
    drum("deck", 0.33, 0.015, top, c.dark, root)
    # The frosted bore hole, and the heated drill coming up out of it.
    drum("hole", 0.1, 0.01, top + 0.012, "sb_gunmetal", root, verts=32)
    for i, (a, x, y) in enumerate(ring_of(10, 0.12)):
        kit.ico(f"frost{i}", 0.014, (x, y, top + 0.02), mat="sb_ice", subdiv=1, rot=(i, i, i), parent=root)
    th = (0, 0.3, 0.36, 0.42, 0.48)[lv]
    bob = empty("bob_drill", (0, 0, top), parent=root)
    coil_stack("heater", 0.055, top + 0.02, top + th * 0.55, 5, c.trim, "sb_metal", bob)
    drum("drill_motor", 0.08, 0.08, top + th * 0.55, c.accent, bob, verts=32)
    fins_round("motor_fin", 0.08, top + th * 0.55 + 0.01, top + th * 0.55 + 0.07, 12, bob, c.dark, depth=0.012, t=0.006)
    cap_dome("motor_cap", 0.07, top + th * 0.55 + 0.08, c.body, bob, height=0.6)
    # Ice crystals in a tray ring round it.
    n = (0, 6, 8, 10, 12)[lv]
    drum("tray", 0.3, 0.025, top + 0.012, c.accent, root)
    drum("tray_in", 0.27, 0.01, top + 0.03, c.dark, root)
    for i, (a, x, y) in enumerate(ring_of(n, 0.23)):
        g = group(f"ice{i}_g", root)
        crystal(f"ice{i}", 0.026, 0.09 + 0.02 * lv * (1.0 if i % 2 == 0 else 0.7), g, c.glass if i % 2 else "sb_ice")
        place(g, (x, y, top + 0.03), (0, R(14), a))
    if lv >= 2:
        # Melt tanks with the water level showing.
        for i, (a, x, y) in enumerate(ring_of(2 if lv == 2 else 4, 0.42, a0=R(90) if lv == 2 else R(45))):
            drum(f"melt{i}", 0.055, 0.04, 0.0, c.body, root, x=x, y=y, verts=24)
            liquid_window(f"melt_win{i}", 0.055, 0.04, 0.08, root, c.accent, c.dark, x=x, y=y, n=6, fill=0.6)
            cap_dome(f"melt_cap{i}", 0.054, 0.12, c.body, root, height=0.5, x=x, y=y)
            arm(f"melt_pipe{i}", a, 0.34, 0.37, 0.08, c.accent, root, t=0.018)
    if lv == 4:
        g = group("king_g", root)
        crystal("king", 0.045, 0.28, g, c.accent)
        place(g, (0, 0, top + th * 0.55 + 0.12))


# ---------------------------------------------------------------------------------------------
# Deep Core Bore: a tiered tower driving a drill string kilometres down, drill pipe racked round its foot

DEEP = Colours("deep_bore", body="#e4e1f2", accent="#e9a23b", dark="#2e2654", trim="#2ec4b6", glass="#bba8ff")


@building("deep_bore", 0.7)
def deep_bore(root, lv):
    c = DEEP
    drum("foot", 0.5, 0.05, 0.0, c.dark, root)
    drum("drive", 0.44, 0.14, 0.05, c.body, root)
    window_strip("drive_win", 0.442, 0.13, 0.03, 12, root, "sb_gunmetal", c.dark)
    panel_lines("drive_panel", 0.441, 0.06, 0.1, 24, root)
    clamps("drive_clamp", 0.455, 0.1, 6, c.accent, root)
    # Drill pipe racked upright in a ring round the tower's foot.
    for i, (a, x, y) in enumerate(ring_of(16, 0.36)):
        drum(f"pipe{i}", 0.018, 0.18, 0.19, "sb_metal", root, x=x, y=y, verts=12)
        band(f"pipe_joint{i}", 0.02, 0.19 + 0.14, c.accent, root, t=0.005, x=x, y=y)
    band("rack_ring", 0.36, 0.3, c.dark, root, t=0.01)
    # The tower: tiers stepping in as they rise, each with a ring.
    tiers = (0, 3, 4, 5, 6)[lv]
    z = 0.19
    r = 0.24
    for k in range(tiers):
        drum(f"tier{k}", r, 0.12, z, c.body if k % 2 == 0 else c.dark, root, verts=48)
        band(f"tier_ring{k}", r * 1.01, z + 0.12, c.accent, root, t=0.01)
        if k % 2 == 0:
            slots(f"tier_slot{k}", r * 1.005, z + 0.06, 8, c.trim, root, w=0.03, h=0.02)
        z += 0.12
        r *= 0.86
    # A drilling mast on the top tier: four posts up to a crown block, the string hanging from it.
    mh = (0, 0.24, 0.3, 0.34, 0.38)[lv]
    for i, (a, x, y) in enumerate(ring_of(4, r * 0.8, a0=R(45))):
        pipe(f"mast_post{i}", (x, y, z), (x * 0.35, y * 0.35, z + mh), r=0.012, mat=c.dark, parent=root)
        sphere(f"mast_foot{i}", 0.018, (x, y, z), mat=c.accent, parent=root, segments=10)
    drum("crown_block", r * 0.5, 0.05, z + mh, c.accent, root, verts=24)
    band("crown_block_ring", r * 0.5, z + mh + 0.05, c.dark, root, t=0.008)
    for i, (a, x, y) in enumerate(ring_of(2, 0.025)):
        pipe(f"hoist{i}", (x, y, z + mh), (x, y, z + 0.27), r=0.004, mat="sb_metal", parent=root)
    # The drill string turning at the top, with its swivel.
    spin = empty("spin_string", (0, 0, z), parent=root)
    drum("swivel", r * 0.9, 0.06, z, c.trim, spin, verts=32)
    for i, (a, x, y) in enumerate(ring_of(3, r * 0.7)):
        box(f"swivel_lug{i}", (0.04, 0.025, 0.04), (x, y, z + 0.08), mat=c.accent, bevel=0.01, rot=(0, 0, a), parent=spin)
    drum("kelly", 0.03, 0.18, z + 0.06, "sb_metal", spin, verts=16)
    drum("kelly_cap", 0.045, 0.03, z + 0.24, c.dark, spin, verts=24)
    if lv >= 3:
        for i, (a, x, y) in enumerate(ring_of(4, 0.26, a0=R(45))):
            box(f"buttress{i}", (0.14, 0.03, 0.22), (x, y, 0.19 + 0.11), mat=c.dark, bevel=0.01, rot=(0, 0, a), parent=root)
    if lv == 4:
        band("crown", r + 0.12, z + 0.03, c.accent, root, t=0.016)
        for i, (a, x, y) in enumerate(ring_of(4, 0.0, a0=R(45))):
            arm(f"crown_arm{i}", a, r * 0.8, r + 0.11, z + 0.03, c.body, root, t=0.018)
        cap_dome("crown_eye", 0.05, z + 0.27, c.glass, root, height=1.0)


# ---------------------------------------------------------------------------------------------
# Acid Condenser (Venus): mesh vanes catching acid droplets, drip gutters at their feet, the acid level showing

ACID = Colours("acid_condenser", body="#eef7d6", accent="#9ccc2c", dark="#1f4d2b", trim="#ffd23f", glass="#d8ff5a")


@building("acid_condenser", 0.5)
def acid_condenser(root, lv):
    c = ACID
    drum("foot", 0.3, 0.04, 0.0, c.dark, root)
    ch = (0, 0.42, 0.48, 0.54, 0.62)[lv]
    drum("column_low", 0.1, ch * 0.3, 0.04, c.body, root)
    liquid_window("acid", 0.1, 0.04 + ch * 0.3, ch * 0.25, root, c.glass, c.dark, n=6, fill=0.55)
    drum("column_high", 0.1, ch * 0.45, 0.04 + ch * 0.55, c.body, root)
    seam("column_seam", 0.101, 0.04 + ch * 0.8, root)
    cap_dome("column_cap", 0.1, 0.04 + ch, c.accent, root, height=0.6)
    n = (0, 4, 6, 8, 8)[lv]
    vh = ch * 0.78
    for i, (a, x, y) in enumerate(ring_of(n, 0.235)):
        g = group(f"vane{i}_g", root)
        box(f"vane{i}", (0.24, 0.01, vh), (0, 0, vh / 2), mat="sb_gunmetal", bevel=0.003, parent=g)
        for k in range(5):
            box(f"vane{i}_wire{k}", (0.24, 0.014, 0.004), (0, 0, vh * (k + 0.5) / 5), mat=c.body, bevel=0.0, parent=g)
        for k in range(3):
            box(f"vane{i}_strut{k}", (0.004, 0.014, vh), (-0.08 + 0.08 * k, 0, vh / 2), mat=c.body, bevel=0.0, parent=g)
        box(f"vane{i}_edge", (0.02, 0.022, vh + 0.02), (0.125, 0, vh / 2), mat=c.body, bevel=0.006, parent=g)
        box(f"vane{i}_gutter", (0.26, 0.04, 0.025), (0, 0, 0.012), mat=c.accent, bevel=0.006, parent=g)
        place(g, (x, y, 0.04), (0, 0, a))
    if lv >= 3:
        band("vane_ring", 0.36, 0.04 + vh * 0.6, c.dark, root, t=0.012)
    if lv == 4:
        clamps("crown_clamp", 0.105, 0.04 + ch * 0.9, 4, c.trim, root, size=0.026, a0=R(45))
        cap_dome("crown_eye", 0.04, 0.04 + ch + 0.06, c.glass, root, height=1.0)


# ---------------------------------------------------------------------------------------------
# Carbon Cracker (Venus): a grilled intake fan drawing in the air over an electric reactor; carbon blocks in bins

CARB = Colours("carbon_cracker", body="#ece6dc", accent="#ef7a2b", dark="#2b2f38", trim="#f2c14e", glass="#ffb066")


def ducted_fan(name, r, z, c, root):
    """A ducted fan facing up, its blades turning under a grille."""
    torus(f"{name}_duct", r, r * 0.12, (0, 0, z), mat=c.accent, parent=root)
    drum(f"{name}_bowl", r * 0.96, 0.05, z - 0.06, "sb_gunmetal", root, verts=40)
    spin = empty(f"spin_{name}", (0, 0, z), parent=root)
    for i, (a, bx, by) in enumerate(ring_of(7, r * 0.45)):
        box(f"{name}_blade{i}", (r * 0.85, r * 0.22, 0.008), (bx, by, z - 0.02), mat=c.body, bevel=0.003, rot=(R(18), 0, a), parent=spin)
    sphere(f"{name}_hub", r * 0.16, (0, 0, z - 0.01), mat=c.trim, scale=(1, 1, 0.6), parent=spin, segments=16)
    for k in range(5):
        u = (k - 2) / 2.5
        box(f"{name}_grille{k}", (2 * r * math.sqrt(max(0.0, 1 - u * u)) * 0.95, 0.008, 0.008), (0, u * r, z + 0.01), mat=c.dark, bevel=0.0,
            parent=root)


@building("carbon_cracker", 0.6)
def carbon_cracker(root, lv):
    c = CARB
    drum("foot", 0.42, 0.04, 0.0, c.dark, root)
    rh = (0, 0.2, 0.24, 0.26, 0.3)[lv]
    drum("reactor", 0.36, rh, 0.04, c.body, root)
    window_strip("reactor_win", 0.362, 0.04 + rh * 0.55, rh * 0.18, 12, root, c.glass, c.dark)
    panel_lines("reactor_panel", 0.361, 0.05, 0.04 + rh * 0.42, 16, root)
    clamps("reactor_clamp", 0.37, 0.08, 4, c.accent, root, a0=R(45))
    fr = (0, 0.24, 0.26, 0.28, 0.3)[lv]
    drum("fan_mount", 0.3, 0.05, 0.04 + rh, c.dark, root)
    ducted_fan("fan", fr, 0.04 + rh + 0.1, c, root)
    # Carbon blocks in four bins built against the reactor.
    pile = (0, 2, 3, 3, 4)[lv]
    for i, (a, x, y) in enumerate(ring_of(4, 0.42, a0=R(45))):
        g = group(f"bin{i}_g", root)
        box(f"bin{i}", (0.12, 0.16, 0.06), (0, 0, 0.03), mat=c.accent, bevel=0.01, parent=g)
        for k in range(pile):
            box(f"carbon{i}_{k}", (0.05, 0.05, 0.045), (((k % 2) - 0.5) * 0.05, ((k // 2) % 2 - 0.5) * 0.06, 0.07 + (k // 4) * 0.045),
                mat=c.dark, bevel=0.01, parent=g)
        place(g, (x, y, 0.0), (0, 0, a))
    if lv >= 3:
        # Electrode coils round the fan mount: the arcs that crack the gas.
        for i, (a, x, y) in enumerate(ring_of(4, 0.3, a0=0)):
            coil_stack(f"electrode{i}", 0.035, 0.04 + rh + 0.05, 0.04 + rh + 0.2, 4, c.trim, "sb_metal", root, x=x, y=y)
    if lv == 4:
        coil_stack("coil", 0.05, 0.04 + rh + 0.13, 0.04 + rh + 0.36, 5, c.trim, c.dark, root)
        sphere("coil_orb", 0.04, (0, 0, 0.04 + rh + 0.41), mat=c.glass, parent=root)


# ---------------------------------------------------------------------------------------------
# Surface Dredge (Venus): winches and booms lowering buckets on cables to the surface, buckets coming up full of rock

DREDGE = Colours("dredge", body="#ffd451", accent="#2d4a86", dark="#1b2440", trim="#ffffff", glass="#9fe3ff")


@building("dredge", 0.55)
def dredge(root, lv):
    c = DREDGE
    drum("foot", 0.28, 0.04, 0.0, c.dark, root)
    th = (0, 0.36, 0.42, 0.48, 0.54)[lv]
    drum("tower", 0.16, th, 0.04, c.body, root)
    window_strip("tower_win", 0.162, 0.04 + th * 0.78, 0.03, 8, root, "sb_gunmetal", c.dark)
    panel_lines("tower_panel", 0.161, 0.05, 0.04 + th * 0.7, 12, root)
    cap_dome("tower_cap", 0.16, 0.04 + th, c.accent, root, height=0.45)
    n = (0, 2, 3, 4, 4)[lv]
    reach = 0.46
    bz = 0.04 + th * 0.88
    for i, (a, x, y) in enumerate(ring_of(n, reach)):
        # The winch drum against the tower, the boom out to a sheave, and a bucket of rock on the cable.
        g = group(f"winch{i}_g", root)
        cyl(f"winch{i}", 0.045, 0.08, (0, 0, 0), mat=c.accent, bevel=0.01, verts=24, rot=(R(90), 0, 0), parent=g)
        for k in (-1, 1):
            cyl(f"winch_flange{i}_{k}", 0.055, 0.008, (0, k * 0.04, 0), mat=c.dark, bevel=0.002, verts=24, rot=(R(90), 0, 0), parent=g)
        place(g, (math.cos(a) * 0.2, math.sin(a) * 0.2, bz - 0.12), (0, 0, a + R(90)))
        arm(f"boom{i}", a, 0.14, reach, bz, c.body, root, t=0.03)
        sphere(f"sheave{i}", 0.026, (x, y, bz), mat=c.dark, parent=root, segments=16)
        bob = empty(f"bob_bucket{i}", (x, y, bz - 0.2), parent=root)
        pipe(f"cable{i}", (x, y, bz), (x, y, bz - 0.22), r=0.004, mat=c.dark, parent=bob)
        drum(f"bucket{i}", 0.05, 0.07, bz - 0.3, c.accent, bob, x=x, y=y, verts=24, r2=0.036)
        rocks(f"bucket_ore{i}", x, y, bz - 0.225, 0.04, 3, bob)
    if lv >= 3:
        clamps("tower_clamp", 0.17, 0.1, 4, c.accent, root, a0=R(45))
    if lv == 4:
        cap_dome("lookout", 0.07, 0.04 + th + 0.07, c.glass, root, height=1.0)
