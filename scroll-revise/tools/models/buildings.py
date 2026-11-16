"""The moon base's buildings. Each function builds one building at a visual tier (1, 2 or 3: it gets
bigger and busier as you upgrade it) under a root empty, standing on a 1 x 1 tile at the origin."""
import math

from kit import (box, cyl, sphere, dome, torus, pipe, empty, legs, window_strip, dish, ico, rivets, vent, fins,
                 rail, ladder, lamp, cable, barrel, crate, rocks, hazard, label, seam, detailed_pad)

R = math.radians


def lander(root, t):
    """Base HQ: the lander you arrived in. A squat capsule on legs with an orange band, thrusters,
    a ladder down to the pad and its call sign on the side."""
    detailed_pad(parent=root)
    z0 = 0.30
    legs("lander", 0.40, z0, n=4, loc=(0, 0, 0.07), parent=root)
    for i in range(4):  # shock absorbers on each leg
        a = R(45 + 90 * i)
        pipe(f"strut{i}", (math.cos(a) * 0.2, math.sin(a) * 0.2, z0 + 0.02), (math.cos(a) * 0.3, math.sin(a) * 0.3, 0.16),
             r=0.016, mat="hull", parent=root)
    cyl("body", 0.30, 0.30, (0, 0, z0 + 0.15), mat="hull", bevel=0.08, parent=root)
    cyl("band", 0.305, 0.07, (0, 0, z0 + 0.10), mat="orange", bevel=0.02, parent=root)
    rivets("band_rivet", (0, 0), 0.31, z0 + 0.137, n=20, parent=root)
    rivets("band_rivet_lo", (0, 0), 0.31, z0 + 0.063, n=20, parent=root)
    for i in range(6):  # panel seams up the body
        a = R(60 * i + 15)
        seam(f"body_seam{i}", (0.006, 0.006, 0.12), (math.cos(a) * 0.3, math.sin(a) * 0.3, z0 + 0.22), parent=root)
    dome("roof", 0.27, (0, 0, z0 + 0.30), mat="hull", height=0.7, parent=root)
    torus("windows", 0.262, 0.035, (0, 0, z0 + 0.36), mat="window", parent=root)
    for i in range(8):  # window frames
        a = R(45 * i)
        box(f"win_frame{i}", (0.012, 0.03, 0.08), (math.cos(a) * 0.288, math.sin(a) * 0.288, z0 + 0.36), mat="dark",
            bevel=0.003, rot=(0, 0, a), parent=root)
    cyl("hatch_top", 0.07, 0.03, (0, 0, z0 + 0.48), mat="panel", bevel=0.01, parent=root)
    rivets("hatch_rivet", (0, 0), 0.06, z0 + 0.497, n=10, r=0.006, parent=root)
    # Engine bells and reaction-control quads.
    for i in range(3):
        a = R(120 * i + 30)
        cyl(f"thruster{i}", 0.06, 0.08, (math.cos(a) * 0.14, math.sin(a) * 0.14, z0 - 0.02), mat="metal", r2=0.035,
            bevel=0.01, parent=root)
        torus(f"thruster_glow{i}", 0.045, 0.008, (math.cos(a) * 0.14, math.sin(a) * 0.14, z0 - 0.06), mat="hot", parent=root)
    for i in range(4):
        a = R(90 * i + 45)
        cx, cy = math.cos(a) * 0.31, math.sin(a) * 0.31
        box(f"rcs{i}", (0.05, 0.05, 0.05), (cx, cy, z0 + 0.22), mat="panel", bevel=0.012, rot=(0, 0, a), parent=root)
        for k, (dx, dz) in enumerate(((0.035, 0), (0, 0.035), (0, -0.035))):
            cyl(f"rcs{i}_n{k}", 0.009, 0.02, (cx + math.cos(a) * dx, cy + math.sin(a) * dx, z0 + 0.22 + dz), mat="dark",
                rot=(0, R(90), a) if dx else (0, 0, 0), bevel=0.002, verts=10, parent=root)
    box("hatch", (0.04, 0.16, 0.2), (0.29, 0, z0 + 0.15), mat="dark", bevel=0.02, parent=root)
    box("hatch_window", (0.045, 0.07, 0.05), (0.292, 0, z0 + 0.2), mat="window", bevel=0.01, parent=root)
    ladder("ladder", 0.34, 0, 0.07, z0 + 0.06, facing=0, width=0.09, parent=root)
    label("callsign", "LR-01", (0.0, -0.302, z0 + 0.2), size=0.055, rot=(R(90), 0, 0), mat="dark", parent=root)
    pipe("antenna", (-0.08, 0.05, z0 + 0.45), (-0.12, 0.08, z0 + 0.72), r=0.012, parent=root)
    lamp("beacon", (-0.12, 0.08, z0 + 0.74), mat="glow_sparks", r=0.025, parent=root)
    dish("small_dish", 0.06, 0.03, (0.1, -0.1, z0 + 0.5), mat="hull", rot=(R(40), 0, R(30)), parent=root)
    barrel("barrel1", (-0.34, 0.33, 0.07), parent=root)
    barrel("barrel2", (-0.26, 0.37, 0.07), mat="teal", parent=root)
    crate("crate1", (0.33, -0.33, 0.07), parent=root, rot=0.3)
    if t >= 2:
        box("side_module", (0.3, 0.22, 0.2), (-0.2, -0.28, 0.2), mat="hull_warm", bevel=0.06, parent=root)
        window_strip("side_win", 0.18, (-0.2, -0.392, 0.22), parent=root)
        seam("side_seam", (0.006, 0.225, 0.16), (-0.12, -0.28, 0.2), parent=root)
        vent("side_vent", (-0.2, -0.393, 0.15), w=0.12, h=0.04, facing="-y", parent=root)
        pipe("tunnel", (-0.08, -0.15, 0.4), (-0.15, -0.2, 0.25), r=0.05, mat="panel", parent=root)
        for k in range(3):
            torus(f"tunnel_rib{k}", 0.052, 0.008, (-0.095 - k * 0.025, -0.16 - k * 0.018, 0.37 - k * 0.05), mat="dark",
                  rot=(R(40), R(-20), 0), parent=root)
        for k in range(2):  # little solar wings
            box(f"wing{k}", (0.18, 0.1, 0.01), (-0.2 + (k - 0.5) * 0.2, -0.28, 0.33), mat="img:solar", bevel=0.004,
                rot=(R(15), 0, 0), parent=root)
    if t >= 3:
        box("side_module2", (0.24, 0.28, 0.18), (-0.28, 0.24, 0.17), mat="hull_warm", bevel=0.06, parent=root)
        window_strip("side2_win", 0.16, (-0.28, 0.382, 0.2), parent=root)
        spin = empty("spin_dish", (-0.28, 0.24, 0.30), parent=root)
        cyl("mast", 0.015, 0.12, (-0.28, 0.24, 0.31), mat="metal", parent=spin)
        dish("dish", 0.11, 0.05, (-0.28, 0.24, 0.40), mat="hull", rot=(R(35), 0, 0), parent=spin)
        lamp("dish_tip", (-0.28, 0.2, 0.47), mat="glow_bits", r=0.012, parent=spin)
        rail("roof_rail", [(-0.38, 0.12), (-0.38, 0.36), (-0.18, 0.36)], 0.34, parent=root)


def drill(root, t):
    """Regolith drill: rigs with spinning bits boring into the ground, hydraulic arms, and a hopper
    of grey regolith."""
    detailed_pad(parent=root)
    spots = {1: [(0.08, 0.06)], 2: [(-0.17, 0.12), (0.17, 0.12)], 3: [(-0.24, 0.16), (0.0, 0.2), (0.24, 0.16)]}[t]
    h = 0.55 + 0.08 * t
    for i, (x, y) in enumerate(spots):
        # A mound of churned-up regolith and the bore hole.
        cyl(f"mound{i}", 0.12, 0.04, (x, y, 0.09), mat="regolith", r2=0.07, bevel=0.01, parent=root)
        cyl(f"hole{i}", 0.06, 0.02, (x, y, 0.105), mat="rubber", bevel=0.005, parent=root)
        rocks(f"chips{i}_", [(x + 0.1, y - 0.06, 0.018), (x - 0.09, y + 0.07, 0.014), (x + 0.05, y + 0.1, 0.012)], parent=root)
        for sx in (-1, 1):
            box(f"post{i}{sx}", (0.045, 0.045, h), (x + sx * 0.1, y, 0.07 + h / 2), mat="orange", bevel=0.012, parent=root)
            for k in range(3):  # lattice cross-bracing
                z = 0.18 + k * (h - 0.2) / 3
                pipe(f"brace{i}{sx}{k}", (x + sx * 0.1, y - 0.02, z), (x + sx * 0.1, y + 0.02, z + 0.12), r=0.006,
                     mat="dark", parent=root)
            box(f"foot{i}{sx}", (0.09, 0.09, 0.03), (x + sx * 0.1, y, 0.085), mat="dark", bevel=0.01, parent=root)
        box(f"crossbar{i}", (0.26, 0.08, 0.07), (x, y, 0.07 + h), mat="orange", bevel=0.02, parent=root)
        hazard(f"bar_haz{i}_", x - 0.12, x + 0.12, y - 0.042, 0.07 + h, n=6, h=0.04, d=0.004, parent=root)
        lamp(f"warn{i}", (x, y, 0.07 + h + 0.05), mat="glow_sparks", r=0.02, parent=root)
        # Motor with cooling fins, and hydraulic pistons pushing the bit down.
        cyl(f"motor{i}", 0.06, 0.12, (x, y, 0.07 + h - 0.1), mat="hull", bevel=0.02, parent=root)
        fins(f"motor_fin{i}_", (x, y), 0.06, 0.07 + h - 0.15, 0.07 + h - 0.05, n=10, depth=0.02, parent=root)
        for sx in (-1, 1):
            pipe(f"piston{i}{sx}", (x + sx * 0.06, y, 0.07 + h - 0.05), (x + sx * 0.045, y, 0.3), r=0.014, mat="metal",
                 parent=root)
        # The bit plunges up and down as it bores (the piston rods ride with it).
        bob = empty(f"bob_bit{i}", (x, y, 0.2), parent=root)
        for sx in (-1, 1):
            pipe(f"piston_rod{i}{sx}", (x + sx * 0.045, y, 0.3), (x + sx * 0.035, y, 0.22), r=0.008, mat="hull", parent=bob)
        cable(f"hose{i}_", (x + 0.06, y + 0.02, 0.07 + h - 0.08), (x + 0.12, y - 0.2, 0.2), sag=0.05, mat="rubber",
              parent=root)
        spin = empty(f"spin_bit{i}", (x, y, 0.2), parent=bob)
        pipe(f"shaft{i}", (x, y, 0.07 + h - 0.16), (x, y, 0.2), r=0.022, mat="metal", parent=spin)
        cyl(f"collar{i}", 0.04, 0.03, (x, y, 0.27), mat="dark", bevel=0.006, parent=spin)
        cyl(f"bit{i}", 0.06, 0.12, (x, y, 0.16), mat="metal", r2=0.012, verts=8, bevel=0.004, rot=(math.pi, 0, 0),
            parent=spin)
        for k in range(3):
            box(f"tooth{i}{k}", (0.07, 0.012, 0.03), (x, y, 0.19 + k * 0.025), mat="yellow", bevel=0.003,
                rot=(0, 0, R(60 * k)), parent=spin)
    # Hopper full of regolith, with a hazard band and a chute.
    hx = 0.0 if t > 1 else -0.2
    hy = -0.22
    hw = 0.36 if t > 1 else 0.24
    box("hopper", (hw, 0.2, 0.16), (hx, hy, 0.15), mat="hull", bevel=0.04, parent=root)
    hazard("hopper_haz", hx - hw / 2 + 0.02, hx + hw / 2 - 0.02, hy - 0.101, 0.19, n=8, h=0.03, d=0.004, parent=root)
    label("hopper_label", "REGOLITH", (hx, hy - 0.103, 0.13), size=0.028, parent=root)
    for k in range(6 + 3 * t):
        ico(f"ore{k}", 0.03 + 0.01 * (k % 3), (hx - hw / 2 + 0.05 + (k * 0.047) % (hw - 0.08), hy - 0.05 + (k * 0.031) % 0.1, 0.24),
            mat="regolith" if k % 3 else "regolith_dark", subdiv=1, parent=root)
    box("chute", (0.06, 0.12, 0.02), (hx + hw / 2 + 0.02, hy, 0.2), mat="metal", bevel=0.005, rot=(R(-25), 0, R(90)),
        parent=root)
    barrel("drill_barrel", (0.36, -0.36, 0.07), mat="orange", parent=root)
    if t >= 3:
        box("conveyor", (0.07, 0.34, 0.025), (0, -0.02, 0.33), mat="dark", bevel=0.008, rot=(R(-25), 0, 0), parent=root)
        for k in range(6):
            box(f"conveyor_roller{k}", (0.075, 0.012, 0.012), (0, -0.16 + k * 0.055, 0.27 + k * 0.026), mat="metal",
                bevel=0.003, parent=root)


def solar(root, t):
    """Solar array: big panels on trusses that turn to follow the sun, with an inverter."""
    detailed_pad(parent=root)
    spots = {1: [(0, 0.04)], 2: [(-0.2, 0.06), (0.2, 0.06)], 3: [(-0.21, -0.17), (0.21, -0.17), (-0.21, 0.22), (0.21, 0.22)]}[t]
    size = {1: 0.7, 2: 0.44, 3: 0.42}[t]
    for i, (x, y) in enumerate(spots):
        post_h = 0.26 if t == 1 else 0.2
        cyl(f"base{i}", 0.06, 0.04, (x, y, 0.09), mat="dark", bevel=0.01, parent=root)
        cyl(f"post{i}", 0.026, post_h, (x, y, 0.07 + post_h / 2), mat="metal", parent=root)
        for k in range(3):  # bracing feet
            a = R(120 * k)
            pipe(f"foot{i}{k}", (x, y, 0.07 + post_h * 0.45), (x + math.cos(a) * 0.08, y + math.sin(a) * 0.08, 0.075),
                 r=0.008, mat="metal", parent=root)
        sun = empty(f"sun_panel{i}", (x, y, 0.07 + post_h), parent=root)
        cyl(f"hub{i}", 0.04, 0.06, (x, y, 0.07 + post_h), mat="dark", rot=(R(90), 0, 0), parent=sun)
        # The panel faces +X, tilted 40 degrees up from flat; the game spins the pivot to face the sun.
        tilt = (0, R(40), 0)
        nx, nz = math.sin(R(40)), math.cos(R(40))  # the panel's facing
        cz = 0.07 + post_h + 0.05
        box(f"frame{i}", (size * 0.62, size, 0.03), (x, y, cz), mat="hull", bevel=0.012, rot=tilt, parent=sun)
        box(f"cells{i}", (size * 0.57, size * 0.94, 0.012), (x + nx * 0.012, y, cz + nz * 0.012), mat="img:solar",
            bevel=0.003, rot=tilt, parent=sun)
        box(f"spine{i}", (0.03, size * 0.9, 0.02), (x - nx * 0.022, y, cz - nz * 0.022), mat="metal", bevel=0.005, rot=tilt,
            parent=sun)
        cable(f"panel_cable{i}_", (x, y, 0.1), (0.0 if t > 1 else 0.28, -0.36 if t < 3 else 0.02, 0.1), sag=0.0, r=0.006,
              segments=2, parent=root)
    ix, iy = (0.28, -0.32) if t == 1 else ((0.0, -0.33) if t == 2 else (0.0, 0.02))
    box("inverter", (0.18, 0.12, 0.14), (ix, iy, 0.14), mat="hull_warm", bevel=0.03, parent=root)
    vent("inverter_vent", (ix, iy - 0.061, 0.13), w=0.12, h=0.06, facing="-y", parent=root)
    lamp("inverter_light", (ix + 0.06, iy - 0.06, 0.19), mat="glow_sparks", r=0.012, parent=root)
    rocks("solar_rocks", [(0.36, 0.36, 0.02), (-0.36, -0.36, 0.016)], parent=root)


def battery(root, t):
    """Battery bank: chunky cells with glowing charge rings (gold, the colour of Sparks), linked by
    bus bars, with a charge display."""
    detailed_pad(parent=root)
    n = {1: 2, 2: 4, 3: 6}[t]
    cols = 2 if n <= 4 else 3
    rows = math.ceil(n / cols)
    hgt = 0.34 if t < 3 else 0.4
    tops = []
    for i in range(n):
        cx = (i % cols - (cols - 1) / 2) * 0.27
        cy = (i // cols - (rows - 1) / 2) * 0.3 + (0.06 if t == 1 else 0)
        cyl(f"cell{i}", 0.11, hgt, (cx, cy, 0.07 + hgt / 2), mat="hull", bevel=0.05, parent=root)
        cyl(f"cell_base{i}", 0.12, 0.04, (cx, cy, 0.09), mat="dark", bevel=0.012, parent=root)
        for k in range(3):
            torus(f"charge{i}{k}", 0.112, 0.01, (cx, cy, 0.07 + hgt * (0.3 + 0.2 * k)), mat="glow_sparks", parent=root)
        for k in range(4):
            a = R(90 * k + 45)
            seam(f"cell_seam{i}{k}", (0.005, 0.005, hgt * 0.5), (cx + math.cos(a) * 0.11, cy + math.sin(a) * 0.11,
                 0.07 + hgt * 0.5), parent=root)
        cyl(f"cap{i}", 0.06, 0.04, (cx, cy, 0.07 + hgt + 0.01), mat="dark", parent=root)
        for k, m in enumerate(("red", "dark")):  # + and - terminals
            cyl(f"term{i}{k}", 0.015, 0.03, (cx + (k - 0.5) * 0.06, cy, 0.07 + hgt + 0.04), mat=m, bevel=0.004, verts=12,
                parent=root)
        tops.append((cx, cy, 0.07 + hgt + 0.055))
    for i in range(len(tops) - 1):  # bus bars
        a, b = tops[i], tops[i + 1]
        if abs(a[1] - b[1]) < 0.01:
            pipe(f"bus{i}", (a[0] + 0.03, a[1], a[2]), (b[0] - 0.03, b[1], b[2]), r=0.01, mat="sparks", parent=root)
    disp_y = -0.38 if t < 3 else -0.42
    box("display", (0.22, 0.05, 0.12), (0.0, disp_y, 0.14), mat="hull_warm", bevel=0.015, parent=root)
    for k in range(4):  # charge bars on the display
        box(f"display_bar{k}", (0.03, 0.005, 0.06), (-0.06 + k * 0.04, disp_y - 0.026, 0.145), mat="glow_sparks",
            bevel=0.002, parent=root)
    if t >= 3:
        box("transformer", (0.6, 0.1, 0.08), (0, 0.42, 0.11), mat="dark", bevel=0.02, parent=root)
        for k in range(5):
            fins(f"tx_fin{k}_", (-0.24 + k * 0.12, 0.42), 0.02, 0.15, 0.2, n=4, depth=0.015, parent=root)


def ice_miner(root, t):
    """Ice miner: a robotic pump over a pit of glinting ice (Computer Science cyan accents)."""
    detailed_pad(parent=root)
    cyl("pit_rim", 0.25, 0.05, (0.12, 0.1, 0.09), mat="regolith_dark", bevel=0.02, parent=root)
    cyl("pit_floor", 0.21, 0.02, (0.12, 0.1, 0.1), mat="rubber", bevel=0.005, parent=root)
    for k in range(7 + 3 * t):
        a = k * 2.4
        rr = 0.05 + 0.09 * ((k * 0.37) % 1)
        ico(f"ice{k}", 0.04 + 0.015 * (k % 3), (0.12 + math.cos(a) * rr, 0.1 + math.sin(a) * rr, 0.13),
            mat="ice", scale=(0.7, 0.7, 1.7), subdiv=1, rot=(0.35 * math.sin(k), 0.35 * math.cos(k), k), parent=root)
    for k in range(4):  # rim posts with lights
        a = R(90 * k + 20)
        lamp(f"rim_light{k}", (0.12 + math.cos(a) * 0.26, 0.1 + math.sin(a) * 0.26, 0.13), mat="glow_bits", r=0.014,
             parent=root)
    box("pump_body", (0.26, 0.22, 0.24), (-0.2, -0.18, 0.19), mat="hull", bevel=0.06, parent=root)
    seam("pump_seam", (0.265, 0.006, 0.006), (-0.2, -0.18, 0.24), parent=root)
    box("screen", (0.005, 0.12, 0.07), (-0.069, -0.18, 0.22), mat="glow_bits", bevel=0.002, parent=root)
    vent("pump_vent", (-0.2, -0.291, 0.15), w=0.14, h=0.06, facing="-y", parent=root)
    label("pump_label", "H2O", (-0.2, -0.293, 0.255), size=0.035, parent=root)
    pipe("intake", (-0.1, -0.1, 0.25), (0.06, 0.05, 0.14), r=0.03, mat="bits", parent=root)
    for k in range(3):
        torus(f"intake_band{k}", 0.033, 0.006, (-0.06 + k * 0.05, -0.06 + k * 0.045, 0.22 - k * 0.03), mat="dark",
              rot=(R(30), R(40), 0), parent=root)
    spin = empty("spin_fan", (-0.2, -0.18, 0.32), parent=root)
    cyl("fan_hub", 0.03, 0.04, (-0.2, -0.18, 0.33), mat="dark", parent=spin)
    for k in range(3):
        a = R(120 * k)
        box(f"blade{k}", (0.14, 0.04, 0.012), (-0.2 + math.cos(a) * 0.07, -0.18 + math.sin(a) * 0.07, 0.34),
            mat="bits", bevel=0.005, rot=(0, R(12), a), parent=spin)
    torus("fan_guard", 0.15, 0.006, (-0.2, -0.18, 0.345), mat="metal", parent=root)
    barrel("ice_barrel", (0.36, -0.34, 0.07), mat="teal", parent=root)
    if t >= 2:
        box("tank", (0.18, 0.18, 0.2), (0.27, -0.27, 0.17), mat="hull_warm", bevel=0.06, parent=root)
        box("tank_glow", (0.005, 0.12, 0.08), (0.27 - 0.091, -0.27, 0.18), mat="water", bevel=0.002, parent=root)
        pipe("tank_pipe", (0.18, -0.2, 0.12), (-0.07, -0.2, 0.12), r=0.018, mat="metal", parent=root)
    if t >= 3:
        pipe("arm1", (-0.3, 0.22, 0.08), (-0.22, 0.2, 0.44), r=0.03, mat="bits", parent=root)
        sphere("joint", 0.045, (-0.22, 0.2, 0.44), mat="dark", parent=root)
        box("arm_base", (0.12, 0.12, 0.06), (-0.3, 0.22, 0.1), mat="dark", bevel=0.015, parent=root)
        # The forearm and scoop dip into the pit and lift out again.
        arm = empty("swing_arm", (-0.22, 0.2, 0.44), parent=root)
        pipe("arm2", (-0.22, 0.2, 0.44), (0.04, 0.13, 0.3), r=0.025, mat="bits", parent=arm)
        cyl("scoop", 0.045, 0.06, (0.05, 0.12, 0.26), mat="metal", r2=0.03, rot=(R(30), 0, 0), parent=arm)


def water_plant(root, t):
    """Water plant: tanks with glowing blue sight glasses, gauges, valves and a pump house."""
    detailed_pad(parent=root)
    n = {1: 1, 2: 2, 3: 3}[t]
    hgt = 0.42 + 0.04 * t
    xs = [(i - (n - 1) / 2) * 0.26 for i in range(n)]
    for i, x in enumerate(xs):
        cyl(f"tank_base{i}", 0.12, 0.04, (x, 0.08, 0.09), mat="dark", bevel=0.01, parent=root)
        cyl(f"tank{i}", 0.11, hgt, (x, 0.08, 0.07 + hgt / 2), mat="hull", bevel=0.06, parent=root)
        box(f"tank_win{i}", (0.006, 0.05, hgt * 0.6), (x - 0.108, 0.08, 0.07 + hgt / 2), mat="water", bevel=0.002,
            parent=root)
        sphere(f"tank_top{i}", 0.08, (x, 0.08, 0.07 + hgt), mat="hull", scale=(1, 1, 0.55), parent=root)
        for k in range(2):
            torus(f"tank_ring{i}{k}", 0.111, 0.01, (x, 0.08, 0.07 + hgt * (0.25 + 0.5 * k)), mat="bits", parent=root)
        rivets(f"tank_rivets{i}_", (x, 0.08), 0.112, 0.07 + hgt * 0.5, n=14, r=0.006, parent=root)
        cyl(f"gauge{i}", 0.022, 0.012, (x + 0.08, 0.08 - 0.08, 0.07 + hgt * 0.6), mat="hull_warm", rot=(R(90), 0, R(-45)),
            bevel=0.003, verts=16, parent=root)
        cyl(f"gauge_face{i}", 0.017, 0.004, (x + 0.085, 0.08 - 0.085, 0.07 + hgt * 0.6), mat="glow_bits",
            rot=(R(90), 0, R(-45)), bevel=0.001, verts=16, parent=root)
        ladder(f"tank_ladder{i}", x, 0.08 + 0.12, 0.08, 0.07 + hgt, facing=R(90), width=0.06, parent=root)
    for i in range(n - 1):
        pipe(f"link{i}", (xs[i] + 0.1, 0.08, 0.07 + hgt * 0.8), (xs[i + 1] - 0.1, 0.08, 0.07 + hgt * 0.8), r=0.018,
             mat="metal", parent=root)
    box("pumphouse", (0.38, 0.16, 0.15), (0, -0.27, 0.145), mat="hull_warm", bevel=0.04, parent=root)
    box("pump_screen", (0.1, 0.005, 0.05), (0.09, -0.351, 0.16), mat="glow_bits", bevel=0.002, parent=root)
    # The pump's piston, working up and down in its housing on the roof.
    cyl("piston_housing", 0.045, 0.06, (-0.1, -0.27, 0.25), mat="dark", bevel=0.01, parent=root)
    piston = empty("bob_piston", (-0.1, -0.27, 0.28), parent=root)
    pipe("piston_rod", (-0.1, -0.27, 0.26), (-0.1, -0.27, 0.34), r=0.014, mat="metal", parent=piston)
    cyl("piston_cap", 0.032, 0.02, (-0.1, -0.27, 0.345), mat="bits", bevel=0.006, parent=piston)
    vent("pump_vent", (-0.08, -0.351, 0.14), w=0.12, h=0.06, facing="-y", parent=root)
    for i, x in enumerate(xs):
        pipe(f"pipe{i}", (x, -0.03, 0.12), (x * 0.5, -0.19, 0.16), r=0.022, mat="metal", parent=root)
        torus(f"valve{i}", 0.03, 0.006, (x * 0.75, -0.11, 0.2), mat="red", rot=(R(90), 0, 0), parent=root)
        pipe(f"valve_stem{i}", (x * 0.75, -0.11, 0.14), (x * 0.75, -0.11, 0.2), r=0.006, mat="metal", parent=root)
    barrel("water_barrel", (0.37, 0.37, 0.07), mat="teal", parent=root)


def smelter(root, t):
    """Smelter: a stubby riveted furnace with a glowing mouth, chimney, ore chute and a stack of ingots."""
    detailed_pad(parent=root)
    w = 0.42 + 0.04 * t
    box("furnace", (w, 0.42, 0.34), (0, 0.02, 0.24), mat="dark", bevel=0.07, parent=root)
    box("furnace_band", (w + 0.01, 0.43, 0.05), (0, 0.02, 0.36), mat="orange", bevel=0.02, parent=root)
    for k in range(7):  # rivets along the band
        for sy in (-1, 1):
            sphere(f"band_rivet{k}{sy}", 0.008, (-w / 2 + 0.05 + k * (w - 0.1) / 6, 0.02 + sy * 0.217, 0.36), mat="metal",
                   segments=8, parent=root)
    box("mouth", (0.2, 0.02, 0.1), (0, -0.2, 0.17), mat="hot", bevel=0.02, parent=root)
    box("mouth_frame", (0.26, 0.03, 0.15), (0, -0.19, 0.17), mat="metal", bevel=0.02, parent=root)
    box("mouth_lip", (0.24, 0.08, 0.02), (0, -0.23, 0.11), mat="metal", bevel=0.006, parent=root)
    for k in range(3):  # glowing slag drips
        sphere(f"slag{k}", 0.015, (-0.05 + k * 0.05, -0.27, 0.085), mat="hot", scale=(1.3, 1, 0.5), segments=10, parent=root)
    vent("side_vent", (w / 2 + 0.002, 0.02, 0.2), w=0.18, h=0.08, facing="x", parent=root)
    cyl("chimney", 0.06, 0.36, (0.12, 0.12, 0.57), mat="hull", bevel=0.02, parent=root)
    for k in range(3):
        torus(f"chimney_band{k}", 0.061, 0.007, (0.12, 0.12, 0.45 + k * 0.1), mat="dark", parent=root)
    cyl("chimney_top", 0.075, 0.04, (0.12, 0.12, 0.76), mat="orange", bevel=0.01, parent=root)
    sphere("ember", 0.035, (0.12, 0.12, 0.79), mat="hot", parent=root)
    ladder("chimney_ladder", 0.19, 0.12, 0.42, 0.74, facing=R(0), width=0.05, parent=root)
    box("chute", (0.14, 0.14, 0.12), (-0.12, 0.12, 0.47), mat="hull", bevel=0.03, parent=root)
    hazard("chute_haz", -0.18, -0.06, 0.05, 0.5, n=6, h=0.03, d=0.004, parent=root)
    for k in range(5):
        ico(f"ore{k}", 0.028, (-0.12 + 0.025 * (k - 2), 0.12 + 0.01 * (k % 2), 0.55), mat="regolith", subdiv=1, parent=root)
    for k in range(t + 2):  # ingots stacked in front
        layer = k // 2
        box(f"ingot{k}", (0.1, 0.045, 0.032), (0.27 + (k % 2) * 0.0, -0.3 + (k % 2) * 0.055, 0.09 + layer * 0.034),
            mat="metal", bevel=0.01, rot=(0, 0, R(90 * layer)), parent=root)
    cable("smelter_cable", (-w / 2, -0.1, 0.12), (-0.38, -0.38, 0.08), sag=0.02, parent=root)
    if t >= 2:
        box("control", (0.12, 0.1, 0.18), (-0.33, -0.3, 0.16), mat="hull_warm", bevel=0.03, parent=root)
        box("control_screen", (0.08, 0.005, 0.05), (-0.33, -0.351, 0.19), mat="glow_sparks", bevel=0.002, parent=root)
    if t >= 3:
        box("furnace2", (0.22, 0.22, 0.22), (0.3, 0.3, 0.18), mat="dark", bevel=0.05, parent=root)
        box("mouth2", (0.005, 0.1, 0.06), (0.189, 0.3, 0.16), mat="hot", bevel=0.002, parent=root)
        pipe("crane_post", (-0.36, 0.36, 0.07), (-0.36, 0.36, 0.62), r=0.02, mat="orange", parent=root)
        pipe("crane_arm", (-0.36, 0.36, 0.6), (-0.1, 0.16, 0.66), r=0.016, mat="orange", parent=root)
        # The crane's bucket lifts ore up to the chute and lowers again.
        hoist = empty("bob_crane", (-0.1, 0.16, 0.6), parent=root)
        pipe("crane_cable", (-0.1, 0.16, 0.66), (-0.1, 0.16, 0.56), r=0.004, mat="dark", parent=hoist)
        box("crane_bucket", (0.06, 0.06, 0.05), (-0.1, 0.16, 0.54), mat="metal", bevel=0.01, parent=hoist)


def lab(root, t):
    """Research lab: a ribbed dome with a glowing window band, airlock, telescope, and three beacons for
    Bits, Sparks and Proofs."""
    detailed_pad(parent=root)
    r = 0.33 + 0.02 * t
    cyl("base", r, 0.16, (0, 0, 0.15), mat="hull_warm", bevel=0.05, parent=root)
    rivets("base_rivet", (0, 0), r + 0.002, 0.2, n=24, parent=root)
    dome("dome", r * 0.96, (0, 0, 0.23), mat="hull", height=0.85, parent=root)
    for k in range(8):  # dome ribs
        a = R(45 * k)
        torus(f"rib{k}", r * 0.96, 0.008, (0, 0, 0.23), mat="panel", rot=(R(90), 0, a), parent=root)
    torus("window_band", r * 0.93, 0.03, (0, 0, 0.3), mat="window", parent=root)
    # Airlock.
    box("airlock", (0.16, 0.14, 0.16), (0, -r - 0.03, 0.15), mat="hull", bevel=0.04, parent=root)
    box("airlock_door", (0.08, 0.01, 0.11), (0, -r - 0.1, 0.14), mat="dark", bevel=0.01, parent=root)
    box("airlock_win", (0.04, 0.012, 0.03), (0, -r - 0.105, 0.17), mat="window", bevel=0.005, parent=root)
    hazard("airlock_haz", -0.07, 0.07, -r - 0.1, 0.075, n=6, h=0.008, d=0.03, parent=root)
    label("lab_label", "LAB", (0, -r - 0.103, 0.215), size=0.03, parent=root)
    spin = empty("spin_scope", (0, 0, 0.5), parent=root)
    cyl("scope_mount", 0.05, 0.08, (0, 0, 0.52), mat="dark", parent=spin)
    cyl("scope", 0.045, 0.28, (0.06, 0, 0.62), mat="hull", rot=(0, R(55), 0), parent=spin)
    torus("scope_band", 0.047, 0.006, (0.08, 0, 0.64), mat="proofs", rot=(0, R(55), 0), parent=spin)
    cyl("scope_lens", 0.05, 0.03, (0.17, 0, 0.7), mat="glass", rot=(0, R(55), 0), parent=spin)
    for i, m in enumerate(("glow_bits", "glow_sparks", "glow_proofs")):
        a = R(30 + 120 * i)
        x, y = math.cos(a) * (r + 0.04), math.sin(a) * (r + 0.04)
        cyl(f"beacon_post{i}", 0.018, 0.24, (x, y, 0.19), mat="metal", parent=root)
        lamp(f"beacon{i}", (x, y, 0.33), mat=m, r=0.035, parent=root)
    pipe("lab_antenna", (-0.12, 0.12, 0.45), (-0.16, 0.16, 0.66), r=0.008, parent=root)
    lamp("lab_antenna_tip", (-0.16, 0.16, 0.67), mat="red", r=0.012, parent=root)
    if t >= 2:
        box("annex", (0.2, 0.3, 0.16), (-0.33, -0.18, 0.15), mat="hull_warm", bevel=0.05, parent=root)
        window_strip("annex_win", 0.2, (-0.431, -0.18, 0.17), rot=(0, 0, R(90)), parent=root)
    if t >= 3:
        dish("lab_dish", 0.1, 0.04, (0.32, 0.3, 0.3), mat="hull", rot=(R(40), 0, R(45)), parent=root)
        cyl("lab_dish_post", 0.015, 0.2, (0.32, 0.3, 0.17), mat="metal", parent=root)


def comms_dish(root, t):
    """Comms dish: receives the research you earn in Shorts. A ribbed dish on a braced lattice tower."""
    detailed_pad(parent=root)
    hgt = 0.3 + 0.1 * t
    r = 0.26 + 0.05 * t
    box("plinth", (0.32, 0.32, 0.1), (0, 0, 0.12), mat="hull_warm", bevel=0.03, parent=root)
    corners = ((1, 1), (1, -1), (-1, -1), (-1, 1))
    for sx, sy in corners:
        pipe(f"strut{sx}{sy}", (sx * 0.12, sy * 0.12, 0.16), (sx * 0.03, sy * 0.03, 0.12 + hgt), r=0.016, mat="metal",
             parent=root)
    for k in range(3):  # cross braces between the legs
        z = 0.2 + k * (hgt - 0.1) / 3
        f = 0.12 - (0.09 * (z - 0.16) / (hgt - 0.04))
        for i in range(4):
            a, b = corners[i], corners[(i + 1) % 4]
            pipe(f"xbrace{k}{i}", (a[0] * f, a[1] * f, z), (b[0] * f, b[1] * f, z + 0.06), r=0.006, mat="metal", parent=root)
    lamp("tower_light", (0.13, -0.13, 0.19), mat="glow_bits", r=0.014, parent=root)
    spin = empty("spin_dish", (0, 0, 0.12 + hgt), parent=root)
    cyl("turret", 0.08, 0.09, (0, 0, 0.16 + hgt), mat="hull", bevel=0.02, parent=spin)
    vent("turret_vent", (0, -0.081, 0.16 + hgt), w=0.06, h=0.04, facing="-y", parent=spin)
    tilt = (R(50), 0, 0)
    cz = 0.22 + hgt + r * 0.35
    dish("dish", r, r * 0.35, (0, -0.04, cz), mat="hull", rot=tilt, parent=spin)
    torus("dish_rim", r * 0.98, 0.01, (0, -0.04 - math.sin(R(50)) * r * 0.17, cz + math.cos(R(50)) * r * 0.17),
          mat="bits", rot=tilt, parent=spin)
    # Feed horn held by three struts.
    tip = (0, -0.22 - r * 0.32, 0.32 + hgt + r * 0.5)
    for k in range(3):
        a = R(120 * k)
        start = (math.cos(a) * r * 0.6, -0.04 + math.sin(a) * r * 0.6 * math.cos(R(50)),
                 cz + math.sin(a) * r * 0.6 * math.sin(R(50)))
        pipe(f"feed_strut{k}", start, tip, r=0.006, parent=spin)
    cyl("feed", 0.025, 0.05, tip, mat="dark", rot=tilt, parent=spin)
    lamp("feed_tip", (tip[0], tip[1] - 0.02, tip[2] + 0.02), mat="glow_bits", r=0.016, parent=spin)
    box("console", (0.18, 0.12, 0.1), (0.28, -0.3, 0.12), mat="hull", bevel=0.03, parent=root)
    box("console_screen", (0.12, 0.005, 0.05), (0.28, -0.361, 0.13), mat="glow_bits", bevel=0.002, parent=root)
    cable("comms_cable", (0.2, -0.28, 0.1), (0.1, -0.1, 0.13), sag=0.01, parent=root)
    label("comms_label", "SHORTS LINK", (0.28, -0.362, 0.088), size=0.016, parent=root)


def storage(root, t):
    """Storage depot: stacked crates in the three research colours, a silo with a ladder, and a little
    cargo robot."""
    detailed_pad(parent=root)
    crates = [(-0.22, -0.2, 0, "orange"), (-0.02, -0.22, 0, "teal"), (-0.2, 0.0, 0, "proofs")]
    if t >= 2:
        crates += [(-0.21, -0.2, 1, "teal"), (-0.01, -0.21, 1, "orange")]
    if t >= 3:
        crates += [(-0.19, 0.0, 1, "orange"), (-0.12, -0.12, 2, "proofs")]
    for i, (x, y, level, m) in enumerate(crates):
        z = 0.15 + level * 0.165
        box(f"crate{i}", (0.18, 0.18, 0.16), (x, y, z), mat=m, bevel=0.03, parent=root)
        box(f"crate_band{i}", (0.185, 0.185, 0.03), (x, y, z), mat="hull", bevel=0.01, parent=root)
        box(f"crate_latch{i}", (0.03, 0.006, 0.03), (x, y - 0.093, z + 0.04), mat="dark", bevel=0.003, parent=root)
    hgt = 0.36 + 0.12 * t
    cyl("silo_base", 0.15, 0.04, (0.22, 0.2, 0.09), mat="dark", bevel=0.01, parent=root)
    cyl("silo", 0.14, hgt, (0.22, 0.2, 0.07 + hgt / 2), mat="hull", bevel=0.06, parent=root)
    sphere("silo_top", 0.13, (0.22, 0.2, 0.07 + hgt), mat="hull", scale=(1, 1, 0.5), parent=root)
    for k in range(t + 1):
        torus(f"silo_ring{k}", 0.142, 0.01, (0.22, 0.2, 0.15 + k * 0.13), mat="proofs", parent=root)
    ladder("silo_ladder", 0.22 + 0.15, 0.2, 0.08, 0.07 + hgt, facing=R(0), width=0.05, parent=root)
    rail("silo_rail", [(0.12, 0.1), (0.32, 0.1), (0.32, 0.3)], 0.07 + hgt + 0.1, parent=root)
    label("silo_label", "DEPOT", (0.22, 0.2 - 0.141, 0.07 + hgt * 0.55), size=0.03, parent=root)
    # A little cargo robot.
    box("bot", (0.1, 0.08, 0.05), (0.2, -0.3, 0.12), mat="yellow", bevel=0.015, parent=root)
    for sx in (-1, 1):
        for sy in (-1, 1):
            cyl(f"bot_wheel{sx}{sy}", 0.018, 0.015, (0.2 + sx * 0.035, -0.3 + sy * 0.045, 0.09), mat="rubber",
                rot=(R(90), 0, 0), bevel=0.003, verts=12, parent=root)
    box("bot_fork", (0.06, 0.012, 0.04), (0.2, -0.35, 0.1), mat="metal", bevel=0.003, parent=root)
    lamp("bot_eye", (0.23, -0.34, 0.15), mat="glow_bits", r=0.01, parent=root)


BUILDINGS = {
    "lander": lander,
    "drill": drill,
    "solar": solar,
    "battery": battery,
    "ice_miner": ice_miner,
    "water_plant": water_plant,
    "smelter": smelter,
    "lab": lab,
    "storage": storage,
}


from buildings2 import MORE  # noqa: E402

BUILDINGS.update(MORE)
