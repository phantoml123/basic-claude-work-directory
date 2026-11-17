"""Star Birds style great projects, three stages each: the Moon's Mass Driver (a launch rail, symmetrical end to end
about its length), and the round Helios Array (Mercury), Sky Foundry (Venus) and Olympus Data Core (Mars)."""
import math

import kit
from kit import box, cyl, sphere, dome, torus, pipe, empty
from sb import (R, TAU, building, Colours, group, place, drum, cap_dome, band, clamps, dashes, slots, studs, coil_stack,
                hex_panel, arm, ring_of, seam, panel_lines, rivets, grilles, window_strip, manifold, fins_round, SHAPES,
                BUILDINGS4, LEVELS)
from sb_batch1 import rocks, water_bulb
from sb_batch2 import liquid_window, cooling_tower


def project_rect(game_id, w, d, levels=3):
    """Register a long project with a rectangular footprint."""
    def wrap(fn):
        BUILDINGS4[game_id] = fn
        SHAPES[game_id] = ("rect", w, d)
        LEVELS[game_id] = levels
        return fn
    return wrap


# ---------------------------------------------------------------------------------------------
# Mass Driver: a long launch rail of electromagnetic coils, rising at one end, fed by capacitor banks

MD = Colours("mass_driver", body="#efeaf6", accent="#3f7be0", dark="#232a4a", trim="#f2c14e", glass="#9fe3ff")


@project_rect("mass_driver", 2.8, 0.9)
def mass_driver(root, lv):
    c = MD
    L = 2.6
    # The plinth the rail runs along, rounded at its ends.
    box("plinth", (L, 0.5, 0.06), (0, 0, 0.03), mat=c.dark, bevel=0.03, parent=root)
    box("deck", (L - 0.06, 0.42, 0.04), (0, 0, 0.08), mat=c.body, bevel=0.015, parent=root)
    for sx in (-1, 1):
        drum(f"end{sx}", 0.25, 0.06, 0.0, c.dark, root, x=sx * L / 2, y=0.0)
    for k in range(16):
        x = -L / 2 + 0.08 + k * (L - 0.16) / 15
        box(f"deck_light{k}", (0.04, 0.012, 0.008), (x, 0.19, 0.103), mat=c.trim, bevel=0.002, parent=root)
        box(f"deck_light_b{k}", (0.04, 0.012, 0.008), (x, -0.19, 0.103), mat=c.trim, bevel=0.002, parent=root)
    # The rail: two bars rising from the breech (-x) to the muzzle (+x), threaded through coil rings.
    rise = (0, 0.18, 0.3, 0.42)[lv]
    def rail_z(x):
        return 0.16 + rise * max(0.0, (x + L / 2) / L) ** 1.6
    pts = [(-L / 2 + 0.1 + k * (L - 0.2) / 20) for k in range(21)]
    for sy in (-1, 1):
        for k in range(20):
            x0, x1 = pts[k], pts[k + 1]
            pipe(f"rail{sy}_{k}", (x0, sy * 0.06, rail_z(x0)), (x1, sy * 0.06, rail_z(x1)), r=0.016, mat="sb_metal", parent=root)
    n = (0, 8, 11, 14)[lv]
    for k in range(n):
        x = -L / 2 + 0.2 + k * (L - 0.4) / (n - 1)
        z = rail_z(x)
        torus(f"coil{k}", 0.12, 0.022, (x, 0, z), mat=c.accent if k % 2 == 0 else c.dark, rot=(0, R(90), 0), parent=root)
        box(f"coil_foot{k}", (0.05, 0.2, z - 0.1), (x, 0, 0.1 + (z - 0.1) / 2), mat=c.dark, bevel=0.01, parent=root)
    # The breech house at the low end, the launch cradle sitting in it.
    drum("breech", 0.2, 0.2, 0.06, c.body, root, x=-L / 2, y=0.0)
    window_strip("breech_win", 0.202, 0.2, 0.03, 8, root, "sb_gunmetal", c.dark, x=-L / 2)
    cap_dome("breech_cap", 0.2, 0.26, c.accent, root, height=0.4, x=-L / 2)
    clamps("breech_clamp", 0.21, 0.12, 4, c.trim, root, x=-L / 2, a0=R(45))
    if lv >= 2:
        # Capacitor banks down both sides.
        for sy in (-1, 1):
            for k in range(7):
                x = -L / 2 + 0.45 + k * 0.3
                drum(f"cap{sy}_{k}", 0.045, 0.12, 0.1, c.body, root, x=x, y=sy * 0.32, verts=20)
                band(f"cap_band{sy}_{k}", 0.046, 0.18, c.accent, root, t=0.006, x=x, y=sy * 0.32)
                sphere(f"cap_top{sy}_{k}", 0.025, (x, sy * 0.32, 0.225), mat="sb_metal", parent=root, segments=10)
            pipe(f"cap_bus{sy}", (-L / 2 + 0.45, sy * 0.32, 0.235), (-L / 2 + 0.45 + 1.8, sy * 0.32, 0.235), r=0.01, mat="sb_metal", parent=root)
    # The muzzle at the high end: a big final coil and its stand.
    mx = L / 2 - 0.12
    mz = rail_z(mx)
    torus("muzzle", 0.17, 0.035, (mx, 0, mz), mat=c.trim, rot=(0, R(90), 0), parent=root)
    drum("muzzle_stand", 0.12, mz - 0.17, 0.06, c.dark, root, x=L / 2, y=0.0, verts=32)
    if lv == 3:
        # The final stage: a payload sitting in the cradle, ready to go, and a beacon on the muzzle.
        g = group("payload_g", root)
        cyl("payload", 0.06, 0.18, (0, 0, 0), mat=c.body, bevel=0.01, verts=24, rot=(0, R(90), 0), parent=g)
        cyl("payload_nose", 0.06, 0.08, (0.13, 0, 0), mat=c.accent, bevel=0.0, verts=24, rot=(0, R(90), 0), parent=g, r2=0.01)
        place(g, (-L / 2 + 0.35, 0, rail_z(-L / 2 + 0.35) + 0.06))
        sphere("beacon", 0.03, (mx, 0, mz + 0.22), mat=c.trim, parent=root, segments=12)


# ---------------------------------------------------------------------------------------------
# Helios Array (Mercury): a tower collecting the Sun from rings of hexagonal panels round it

HELIOS = Colours("helios", body="#fff2dc", accent="#ff9a2e", dark="#3a2a1e", trim="#ffd23f", glass="#ffd98a")


@building("helios", 1.3, levels=3)
def helios(root, lv):
    c = HELIOS
    drum("foot", 0.3, 0.05, 0.0, c.dark, root)
    th = (0, 0.6, 0.8, 1.0)[lv]
    drum("tower", 0.15, th, 0.05, c.body, root, r2=0.11)
    for k in range(4):
        seam(f"tower_seam{k}", 0.15 - 0.04 * (k + 1) / 5, 0.05 + th * (k + 1) / 5, root)
    drum("collector", 0.22, 0.14, 0.05 + th, c.dark, root)
    drum("collector_hot", 0.222, 0.06, 0.05 + th + 0.04, "sb_molten", root, bevel=0.003)
    clamps("collector_clamp", 0.22, 0.05 + th + 0.07, 6, c.accent, root, size=0.04)
    cap_dome("collector_cap", 0.2, 0.05 + th + 0.14, c.body, root, height=0.5)
    rings = [(0.55, 8, 0.15), (0.85, 12, 0.15), (1.12, 16, 0.14)][:lv]
    # The mirrors' posts stand on rails round the tower, tied to its foot by spokes.
    for ri, (d, n, hr) in enumerate(rings):
        torus(f"rail{ri}", d, 0.018, (0, 0, 0.018), mat=c.dark, parent=root, segments=96)
    for i, (a, x, y) in enumerate(ring_of(6, 0.0, a0=R(30))):
        arm(f"rail_spoke{i}", a, 0.29, rings[-1][0], 0.018, c.dark, root, t=0.024)
    for ri, (d, n, hr) in enumerate(rings):
        for i, (a, x, y) in enumerate(ring_of(n, d, a0=R(15) * ri)):
            drum(f"post{ri}_{i}", 0.03, 0.14, 0.0, c.dark, root, x=x, y=y, verts=16)
            g = group(f"hx{ri}_{i}_g", root)
            hex_panel(f"hx{ri}_{i}", hr, c, g, rim=c.body, spokes="sb_white", glass=c.glass)
            place(g, (x, y, 0.16), (0, -R(28), a))
    if lv >= 2:
        manifold("power_main", 0.4, 0.04, 8, root, c.accent, t=0.014)
    if lv == 3:
        band("crown", 0.28, 0.05 + th + 0.24, c.trim, root, t=0.02)
        for i, (a, x, y) in enumerate(ring_of(4, 0.28, a0=R(45))):
            pipe(f"crown_rod{i}", (x, y, 0.05 + th + 0.24), (x * 0.5, y * 0.5, 0.05 + th + 0.14), r=0.012, mat=c.body, parent=root)


# ---------------------------------------------------------------------------------------------
# Sky Foundry (Venus): a great furnace dome with stacks and crane arms, turning out hulls for the cloud cities

FOUNDRY = Colours("sky_foundry", body="#f3e6f0", accent="#e2557a", dark="#3a1f3a", trim="#ffc94a", glass="#ffb07a")


@building("sky_foundry", 1.3, levels=3)
def sky_foundry(root, lv):
    c = FOUNDRY
    drum("foot", 0.9, 0.06, 0.0, c.dark, root)
    drum("hall", 0.82, 0.18, 0.06, c.accent, root)
    window_strip("hall_win", 0.822, 0.16, 0.05, 24, root, c.glass, c.dark)
    panel_lines("hall_panel", 0.821, 0.07, 0.13, 32, root)
    dh = (0, 0.5, 0.6, 0.7)[lv]
    cap_dome("dome", 0.76, 0.24, c.body, root, height=dh / 0.76)
    rivets("dome_rivet", 0.77, 0.25, 48, root)
    clamps("dome_clamp", 0.8, 0.24, 8, c.trim, root, size=0.05)
    n = (0, 3, 4, 6)[lv]
    for i, (a, x, y) in enumerate(ring_of(n, 0.5, a0=R(90))):
        z0 = 0.24 + dh * math.sqrt(max(0.0, 1 - (0.5 / 0.76) ** 2)) - 0.03
        drum(f"stack{i}", 0.07, 0.4, z0, c.body, root, x=x, y=y, verts=32)
        for k in range(2):
            band(f"stack_band{i}_{k}", 0.072, z0 + 0.12 + 0.16 * k, c.accent, root, t=0.01, x=x, y=y)
        band(f"stack_lip{i}", 0.07, z0 + 0.4, c.dark, root, t=0.012, x=x, y=y)
        drum(f"stack_mouth{i}", 0.058, 0.01, z0 + 0.39, "sb_gunmetal", root, x=x, y=y, bevel=0.0)
    # The pour: a crucible ring on top, molten metal in it.
    tz = 0.24 + dh
    drum("crucible", 0.22, 0.1, tz - 0.04, c.dark, root)
    drum("crucible_metal", 0.19, 0.01, tz + 0.055, "sb_molten", root, bevel=0.0)
    band("crucible_rim", 0.22, tz + 0.06, c.trim, root, t=0.014)
    if lv >= 2:
        # Crane arms reaching out from the crown, turning.
        spin = empty("spin_cranes", (0, 0, tz + 0.1), parent=root)
        for i, (a, x, y) in enumerate(ring_of(2, 0.0)):
            arm(f"crane{i}", a, 0.18, 0.8, tz + 0.16, c.trim, spin, t=0.04)
            pipe(f"crane_line{i}", (math.cos(a) * 0.75, math.sin(a) * 0.75, tz + 0.15), (math.cos(a) * 0.75, math.sin(a) * 0.75, tz - 0.1),
                 r=0.006, mat=c.dark, parent=spin)
            box(f"crane_load{i}", (0.12, 0.08, 0.06), (math.cos(a) * 0.75, math.sin(a) * 0.75, tz - 0.13), mat="sb_ingot", bevel=0.012,
                rot=(0, 0, a), parent=spin)
        drum("crane_hub", 0.14, 0.08, tz + 0.1, c.accent, root, verts=32)
    if lv == 3:
        manifold("gas_main", 0.86, 0.1, 12, root, c.trim, t=0.014)


# ---------------------------------------------------------------------------------------------
# Olympus Data Core (Mars): stacked server rings with light strips, cooling fins, the core glowing under glass on top

CORE = Colours("data_core", body="#e9f0f7", accent="#3ad1c7", dark="#1c2436", trim="#e8594b", glass="#8fe8ff")


@building("data_core", 1.0, levels=3)
def data_core(root, lv):
    c = CORE
    drum("foot", 0.84, 0.06, 0.0, c.dark, root)
    drum("plinth", 0.78, 0.12, 0.06, c.body, root)
    grilles("plinth_vent", 0.782, 0.12, 12, root, c.accent, w=0.08, h=0.06)
    tiers = (0, 3, 5, 7)[lv]
    z = 0.18
    r = 0.6
    for k in range(tiers):
        h = 0.11
        drum(f"tier{k}", r, h, z, c.dark if k % 2 == 0 else c.body, root, verts=64)
        window_strip(f"tier_lights{k}", r * 1.003, z + h * 0.5, 0.025, 24, root, c.accent if k % 2 == 0 else c.glass, c.dark)
        if k % 2 == 1:
            fins_round(f"tier_fin{k}", r, z + 0.01, z + h - 0.01, 32, root, c.body, depth=0.025, t=0.006)
        z += h
        r *= 0.9
    cap_dome("core_glass", r * 0.8, z, c.glass, root, height=0.9)
    sphere("core", r * 0.4, (0, 0, z + r * 0.35), mat=c.accent, parent=root)
    clamps("core_clamp", r * 0.82, z, 6, c.trim, root, size=0.04)
    if lv >= 2:
        # Coolant towers round the stack.
        for i, (a, x, y) in enumerate(ring_of(4, 0.86, a0=R(45))):
            drum(f"coolant{i}", 0.08, 0.36, 0.0, c.body, root, x=x, y=y, verts=32)
            liquid_window(f"coolant_win{i}", 0.08, 0.12, 0.12, root, c.accent, c.dark, x=x, y=y, n=6, fill=0.7)
            cap_dome(f"coolant_cap{i}", 0.079, 0.36, c.dark, root, height=0.5, x=x, y=y)
            arm(f"coolant_pipe{i}", a, 0.78, 0.8, 0.2, c.accent, root, t=0.03)
    if lv == 3:
        spin = empty("spin_antenna", (0, 0, z + r * 0.8 * 0.9 + 0.02), parent=root)
        drum("antenna_mast", 0.015, 0.2, z + r * 0.8 * 0.9, "sb_metal", root, verts=12)
        kit.dish("antenna", 0.1, 0.04, (0, 0, z + r * 0.8 * 0.9 + 0.22), mat=c.body, rot=(R(30), 0, 0), parent=spin)
