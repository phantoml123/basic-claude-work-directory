"""New-style extraction buildings (orange): the Ice Miner, the Deep Core Bore, and Venus's Acid Condenser, Carbon Cracker
and Surface Dredge. (The Regolith Bore is in futuristic.py.)"""
import math

import kit
from kit import box, cyl, sphere, dome, torus, pipe, empty, lamp
from futuristic import building, octa_pad, capsule, coil, window_band, hatch, struts, R, _flanged_pipe, _pump

Z0 = 0.105
ACC = "acc_extract"


def frost_tank(name, x, y, r, h, root, z0=Z0):
    """A melt tank for ice: white with a blue glass cap, an orange band and frost fins."""
    capsule(name, r, h, (x, y, z0), mat="shell", cap="visor", root=root)
    torus(f"{name}_band", r * 1.03, 0.012, (x, y, z0 + h * 0.28), mat=ACC, parent=root)
    kit.fins(f"{name}_fin", (x, y), r, z0 + h * 0.4, z0 + h * 0.7, n=10, depth=0.016, mat="shell_shade", parent=root)


def frame_legs(name, n, r0, r1, z0, z1, root, mat="shell", joint=ACC, a0=0.0):
    """Legs leaning in from a ring on the deck to a ring up high (a tripod, a quad frame)."""
    for i in range(n):
        a = a0 + 2 * math.pi * i / n
        p0 = (math.cos(a) * r0, math.sin(a) * r0, z0)
        p1 = (math.cos(a) * r1, math.sin(a) * r1, z1)
        pipe(f"{name}{i}", p0, p1, r=0.02, mat=mat, parent=root)
        cyl(f"{name}_foot{i}", 0.035, 0.03, p0, mat="navy", bevel=0.008, verts=16, parent=root)
        sphere(f"{name}_knee{i}", 0.024, p1, mat=joint, parent=root)


# ---------------------------------------------------------------------------------------------
# Ice Miner: a heated drill hung in a frame over its well, with melt tanks

@building("ice_miner", ("circle", 0.55))
def ice_miner(root, lv):
    pr = (0, 0.43, 0.47, 0.51, 0.53)[lv]
    octa_pad("f_", pr, ACC, lv, root)
    # The well: a dark ring in the deck with a blue-lit lip, and the heated drill string hanging into it.
    wx, wy = (0.07, 0.05) if lv < 3 else (0.0, 0.0)
    cyl("well", 0.12, 0.03, (wx, wy, Z0 + 0.005), mat="navy", bevel=0.01, verts=40, parent=root)
    torus("well_lip", 0.12, 0.016, (wx, wy, Z0 + 0.02), mat="shell_shade", parent=root)
    top = (0, 0.42, 0.52, 0.6, 0.72)[lv]
    n_legs = 3 if lv < 3 else 4
    frame_legs("leg", n_legs, 0.24 if lv < 3 else 0.3, 0.05, Z0, Z0 + top, root, a0=R(90))
    # The winch house at the top, and the heated drill string down into the well (it bobs as it works).
    cyl("winch", 0.07, 0.08, (wx, wy, Z0 + top + 0.03), mat=ACC, bevel=0.02, verts=32, parent=root)
    dome("winch_cap", 0.07, (wx, wy, Z0 + top + 0.07), mat="shell", height=0.6, parent=root)
    bob = empty("bob_drill", (wx, wy, Z0 + top * 0.5), parent=root)
    pipe("string", (wx, wy, Z0 + 0.02), (wx, wy, Z0 + top), r=0.016, mat="steel", parent=bob)
    coil("heater", 0.045, Z0 + 0.08, Z0 + 0.08 + top * 0.35, 3 + lv, bob, loc=(wx, wy), mat="acc_extract", t=0.01)
    # Melt tanks round it, piped to the well head.
    n_tanks = (0, 1, 2, 3, 4)[lv]
    th = (0, 0.24, 0.28, 0.3, 0.34)[lv]
    for i in range(n_tanks):
        a = R(200) + 2 * math.pi * i / max(3, n_tanks)
        d = 0.32 if lv < 3 else 0.36
        x, y = math.cos(a) * d, math.sin(a) * d
        frost_tank(f"tank{i}", x, y, 0.07, th, root)
        _flanged_pipe(f"feed{i}", (x * 0.75, y * 0.75, Z0 + 0.07), (wx + math.cos(a) * 0.13, wy + math.sin(a) * 0.13, Z0 + 0.05), root,
                      r=0.012)
    if lv >= 2:
        _pump("pump", 0.0, -0.36 if lv < 3 else -0.4, Z0, root)
    if lv >= 3:
        torus("collar", 0.1, 0.02, (0, 0, Z0 + top * 0.6), mat=ACC, parent=root)
        torus("deck_ring", 0.3, 0.012, (0, 0, Z0 + 0.03), mat="shell_shade", parent=root)
    if lv == 4:
        # The final level: a heat-exchanger crown on the frame and a steam stack.
        cyl("crown", 0.1, 0.06, (0, 0, Z0 + top + 0.13), mat="shell", bevel=0.02, verts=32, parent=root)
        kit.fins("crown_fin", (0, 0), 0.1, Z0 + top + 0.1, Z0 + top + 0.17, n=12, depth=0.025, mat=ACC, parent=root)
        cyl("stack", 0.03, 0.3, (0.3, 0.26, Z0 + 0.15), mat="shell_shade", bevel=0.008, verts=20, parent=root)
        torus("stack_rim", 0.031, 0.008, (0.3, 0.26, Z0 + 0.3), mat=ACC, parent=root)


# ---------------------------------------------------------------------------------------------
# Deep Core Bore: a tall lattice derrick over a heavy drive house, its drill string turning inside

def lattice(name, half, z0, z1, root, braces=4, mat="shell", tip=ACC):
    """A square lattice tower: four corner posts tapering in, with X braces between them."""
    top_half = half * 0.45
    corners0 = [(sx * half, sy * half) for sx, sy in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
    corners1 = [(sx * top_half, sy * top_half) for sx, sy in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
    for i in range(4):
        pipe(f"{name}_post{i}", (*corners0[i], z0), (*corners1[i], z1), r=0.016, mat=mat, parent=root)
    for k in range(braces):
        t0, t1 = k / braces, (k + 1) / braces
        for i in range(4):
            j = (i + 1) % 4
            a = [corners0[i][m] + (corners1[i][m] - corners0[i][m]) * t0 for m in range(2)]
            b = [corners0[j][m] + (corners1[j][m] - corners0[j][m]) * t1 for m in range(2)]
            pipe(f"{name}_brace{k}_{i}", (*a, z0 + (z1 - z0) * t0), (*b, z0 + (z1 - z0) * t1), r=0.007, mat="steel", parent=root)
    box(f"{name}_crown", (top_half * 2 + 0.06, top_half * 2 + 0.06, 0.04), (0, 0, z1 + 0.02), mat=tip, bevel=0.012, parent=root)
    lamp(f"{name}_beacon", (0, 0, z1 + 0.05), mat="lamp_soft", r=0.014, parent=root)


@building("deep_bore", ("circle", 0.65))
def deep_bore(root, lv):
    pr = (0, 0.52, 0.56, 0.6, 0.63)[lv]
    octa_pad("f_", pr, ACC, lv, root)
    # The drive house: a broad orange drum with a white top, round the drill string.
    hr = (0, 0.2, 0.22, 0.24, 0.26)[lv]
    cyl("house_low", hr, 0.1, (0, 0, Z0 + 0.05), mat=ACC, bevel=0.025, verts=48, parent=root)
    cyl("house", hr * 0.92, 0.06, (0, 0, Z0 + 0.13), mat="shell", bevel=0.02, verts=48, parent=root)
    window_band("house_win", hr, Z0 + 0.06, 8, root=root)
    hatch("door", (hr * math.cos(R(-90)), hr * math.sin(R(-90)), Z0 + 0.06), R(-90), root=root)
    mast = (0, 0.5, 0.72, 0.88, 1.04)[lv]
    lattice("derrick", 0.15, Z0 + 0.16, Z0 + 0.16 + mast, root, braces=3 + lv)
    spin = empty("spin_string", (0, 0, Z0 + 0.16), parent=root)
    pipe("string", (0, 0, Z0 + 0.12), (0, 0, Z0 + 0.12 + mast * 0.9), r=0.022, mat="steel", parent=spin)
    for k in range(3):
        box(f"string_clamp{k}", (0.06, 0.02, 0.02), (0, 0, Z0 + 0.2 + mast * 0.25 * k), mat=ACC, bevel=0.006, parent=spin)
    # A platinum hopper and the power feed (it's very hungry).
    capsule("hopper", 0.07, 0.2, (pr * 0.62, -pr * 0.4, Z0), mat="shell", cap="steel", root=root)
    torus("hopper_band", 0.072, 0.01, (pr * 0.62, -pr * 0.4, Z0 + 0.07), mat=ACC, parent=root)
    box("transformer", (0.14, 0.12, 0.14), (-pr * 0.6, -pr * 0.42, Z0 + 0.07), mat="shell", bevel=0.03, parent=root)
    kit.fins("transformer_fin", (-pr * 0.6, -pr * 0.42), 0.06, Z0 + 0.02, Z0 + 0.12, n=8, depth=0.02, mat="shell_shade", parent=root)
    if lv >= 2:
        # A rack of drill pipes waiting to go down.
        for k in range(5):
            pipe(f"pipe_lay{k}", (-0.25, pr * 0.55 - 0.032 * k, Z0 + 0.025 + 0.012 * (k % 2)), (0.25, pr * 0.55 - 0.032 * k, Z0 + 0.025 + 0.012 * (k % 2)),
                 r=0.014, mat="steel", parent=root)
        box("rack_frame", (0.56, 0.2, 0.02), (0, pr * 0.49, Z0 + 0.01), mat="navy", bevel=0.005, parent=root)
    if lv >= 3:
        struts("guy", 4, pr * 0.85, 0.14, Z0, Z0 + 0.16 + mast * 0.55, root, a0=R(45))
        capsule("hopper2", 0.07, 0.2, (pr * 0.62, pr * 0.1, Z0), mat="shell", cap="steel", root=root)
    if lv == 4:
        # The final level: a travelling block on the derrick, a second drive drum and a cooling loop.
        box("block", (0.1, 0.1, 0.08), (0, 0, Z0 + 0.16 + mast * 0.72), mat=ACC, bevel=0.02, parent=root)
        pipe("block_line", (0, 0, Z0 + 0.2 + mast * 0.72), (0, 0, Z0 + 0.16 + mast), r=0.006, mat="navy", parent=root)
        cyl("drum2", hr * 0.75, 0.08, (0, 0, Z0 + 0.2), mat=ACC, bevel=0.02, verts=40, parent=root)
        torus("cooling", hr * 1.15, 0.02, (0, 0, Z0 + 0.04), mat="shell_shade", parent=root)


# ---------------------------------------------------------------------------------------------
# Acid Condenser (Venus): mesh collectors catching droplets from the clouds, round a condenser column

def mesh_panel(name, x, y, w, h, root, face=0.0, z0=Z0):
    """A tall mesh collector: a white frame, a dark mesh, and a gutter at the foot."""
    c, s = math.cos(face), math.sin(face)
    box(f"{name}_mesh", (0.01, w, h), (x, y, z0 + 0.04 + h / 2), mat="glass_dark", bevel=0.002, rot=(0, 0, face), parent=root)
    for k in range(4):
        box(f"{name}_wire{k}", (0.012, w, 0.005), (x, y, z0 + 0.06 + h * (k + 0.5) / 4), mat="shell_shade", bevel=0.0,
            rot=(0, 0, face), parent=root)
    for sy in (-1, 1):
        box(f"{name}_post{sy}", (0.025, 0.025, h + 0.06), (x - s * sy * w / 2, y + c * sy * w / 2, z0 + 0.04 + h / 2), mat="shell",
            bevel=0.008, rot=(0, 0, face), parent=root)
    box(f"{name}_gutter", (0.04, w + 0.03, 0.03), (x, y, z0 + 0.03), mat=ACC, bevel=0.01, rot=(0, 0, face), parent=root)
    box(f"{name}_top", (0.03, w + 0.04, 0.025), (x, y, z0 + 0.06 + h), mat="shell", bevel=0.008, rot=(0, 0, face), parent=root)


@building("acid_condenser", ("circle", 0.55))
def acid_condenser(root, lv):
    pr = (0, 0.43, 0.47, 0.51, 0.53)[lv]
    octa_pad("f_", pr, ACC, lv, root)
    ch = (0, 0.36, 0.44, 0.52, 0.6)[lv]
    cr = 0.09 if lv < 3 else 0.1
    cyl("col_low", cr * 1.15, 0.1, (0, 0, Z0 + 0.05), mat=ACC, bevel=0.02, verts=40, parent=root)
    capsule("col", cr, ch, (0, 0, Z0 + 0.06), mat="shell", cap="shell_shade", root=root)
    window_band("col_win", cr, Z0 + ch * 0.6, 6, root=root)
    kit.fins("col_fin", (0, 0), cr, Z0 + ch * 0.25, Z0 + ch * 0.45, n=12, depth=0.02, mat="shell_shade", parent=root)
    n = (0, 3, 5, 7, 8)[lv]
    span = (0, R(150), R(250), R(330), R(360))[lv]
    ph = (0, 0.24, 0.28, 0.32, 0.36)[lv]
    d = 0.33 if lv < 4 else 0.36
    for i in range(n):
        a = R(200) - span / 2 + span * (i + 0.5) / n
        mesh_panel(f"mesh{i}", math.cos(a) * d, math.sin(a) * d, 0.16 if lv < 4 else 0.2, ph, root, face=a)
        pipe(f"drain{i}", (math.cos(a) * (d - 0.03), math.sin(a) * (d - 0.03), Z0 + 0.03), (math.cos(a) * cr, math.sin(a) * cr, Z0 + 0.06),
             r=0.008, mat="shell_shade", parent=root)
    # An acid tank and a water tank (what's split out of it).
    if lv < 3:
        capsule("acid", 0.06, 0.18, (0.16, -0.15, Z0), mat="shell", cap=ACC, root=root)
        capsule("water", 0.06, 0.2, (-0.15, -0.16, Z0), mat="shell", cap="visor", root=root)
    if lv >= 3:
        torus("ring", 0.2, 0.014, (0, 0, Z0 + ch * 0.8), mat=ACC, parent=root)
        for k in range(3):
            a = R(30) + 2 * math.pi * k / 3
            pipe(f"stay{k}", (math.cos(a) * 0.2, math.sin(a) * 0.2, Z0 + ch * 0.8), (math.cos(a) * cr, math.sin(a) * cr, Z0 + ch * 0.9),
                 r=0.008, mat="steel", parent=root)
    if lv == 4:
        # The final level: a cloud scoop on top of the column (a turning funnel) and twin water tanks.
        spin = empty("spin_scoop", (0, 0, Z0 + ch + 0.1), parent=root)
        cyl("scoop", 0.12, 0.08, (0, 0, Z0 + ch + 0.12), mat="shell", bevel=0.01, verts=32, parent=spin, r2=0.05)
        for k in range(4):
            a = 2 * math.pi * k / 4
            box(f"scoop_vane{k}", (0.12, 0.012, 0.05), (math.cos(a) * 0.08, math.sin(a) * 0.08, Z0 + ch + 0.13), mat=ACC, bevel=0.004,
                rot=(0, 0, a), parent=spin)


# ---------------------------------------------------------------------------------------------
# Carbon Cracker (Venus): electric reactor columns splitting carbon dioxide, with intake fans and carbon hoppers

def reactor_column(name, x, y, r, h, root, z0=Z0):
    capsule(name, r, h, (x, y, z0), mat="shell", cap="navy", root=root)
    coil(f"{name}_coil", r * 1.15, z0 + h * 0.35, z0 + h * 0.75, 4, root, loc=(x, y))
    torus(f"{name}_band", r * 1.03, 0.012, (x, y, z0 + h * 0.2), mat=ACC, parent=root)


def intake_fan(name, x, y, root, r=0.08, z0=Z0, h=0.1):
    """A ducted fan drawing in the air: a white ring on legs, its blades turning."""
    cyl(f"{name}_duct", r * 1.1, h, (x, y, z0 + 0.06 + h / 2), mat="shell", bevel=0.01, verts=32, parent=root)
    cyl(f"{name}_inside", r, h * 1.02, (x, y, z0 + 0.06 + h / 2), mat="navy", bevel=0.0, verts=32, parent=root)
    spin = empty(f"spin_{name}", (x, y, z0 + 0.06 + h), parent=root)
    for k in range(5):
        a = 2 * math.pi * k / 5
        box(f"{name}_blade{k}", (r * 0.9, 0.03, 0.008), (x + math.cos(a) * r * 0.45, y + math.sin(a) * r * 0.45, z0 + 0.06 + h + 0.005),
            mat="shell_shade", bevel=0.003, rot=(R(15), 0, a), parent=spin)
    sphere(f"{name}_hub", 0.022, (x, y, z0 + 0.06 + h + 0.01), mat=ACC, parent=spin)
    for k in range(3):
        a = 2 * math.pi * k / 3
        pipe(f"{name}_leg{k}", (x + math.cos(a) * r, y + math.sin(a) * r, z0), (x + math.cos(a) * r, y + math.sin(a) * r, z0 + 0.06),
             r=0.01, mat="steel", parent=root)


@building("carbon_cracker", ("circle", 0.6))
def carbon_cracker(root, lv):
    pr = (0, 0.48, 0.52, 0.56, 0.58)[lv]
    octa_pad("f_", pr, ACC, lv, root)
    h = (0, 0.36, 0.42, 0.48, 0.56)[lv]
    if lv <= 2:
        spots = [(-0.1, 0.06)] if lv == 1 else [(-0.17, 0.08), (0.06, 0.18)]
        for i, (x, y) in enumerate(spots):
            reactor_column(f"reactor{i}", x, y, 0.08, h, root)
        intake_fan("fan0", 0.2, -0.12, root)
        box("hopper", (0.14, 0.12, 0.12), (-0.16, -0.24, Z0 + 0.06), mat="navy", bevel=0.03, parent=root)
        box("hopper_band", (0.144, 0.124, 0.024), (-0.16, -0.24, Z0 + 0.1), mat=ACC, bevel=0.008, parent=root)
        _flanged_pipe("feed", (0.14, -0.06, Z0 + 0.12), (-0.04, 0.02, Z0 + 0.14), root)
        if lv == 2:
            intake_fan("fan1", 0.28, 0.14, root, r=0.07)
            _flanged_pipe("feed1", (0.24, 0.1, Z0 + 0.12), (0.12, 0.16, Z0 + 0.14), root)
        return
    # Levels 3 and 4: three reactors round an intake tower, fans between, hoppers at the edge.
    cyl("intake", 0.1, h * 0.8, (0, 0, Z0 + h * 0.4), mat="shell", bevel=0.02, verts=40, parent=root)
    cyl("intake_top", 0.12, 0.05, (0, 0, Z0 + h * 0.8), mat=ACC, bevel=0.015, verts=40, parent=root)
    kit.vent("intake_vent", (0, -0.1, Z0 + h * 0.5), w=0.08, h=0.1, slats=5, facing="-y", mat="navy", parent=root)
    for i in range(3):
        a = R(90) + 2 * math.pi * i / 3
        x, y = math.cos(a) * 0.3, math.sin(a) * 0.3
        reactor_column(f"reactor{i}", x, y, 0.075, h, root)
        _flanged_pipe(f"feed{i}", (x * 0.7, y * 0.7, Z0 + h * 0.3), (math.cos(a) * 0.1, math.sin(a) * 0.1, Z0 + h * 0.35), root)
        b = a + R(60)
        intake_fan(f"fan{i}", math.cos(b) * 0.34, math.sin(b) * 0.34, root, r=0.06, h=0.07)
    if lv == 4:
        # The final level: a big plasma coil crowning the intake and carbon hoppers on a ring.
        coil("crown", 0.1, Z0 + h * 0.85, Z0 + h * 0.85 + 0.2, 5, root)
        dome("crown_cap", 0.07, (0, 0, Z0 + h * 0.85 + 0.21), mat="shell", height=0.6, parent=root)
        for k in range(3):
            a = R(30) + 2 * math.pi * k / 3 + R(60)
            box(f"hopper{k}", (0.1, 0.08, 0.1), (math.cos(a) * 0.48, math.sin(a) * 0.48, Z0 + 0.05), mat="navy", bevel=0.025,
                rot=(0, 0, a), parent=root)


# ---------------------------------------------------------------------------------------------
# Surface Dredge (Venus): winches lowering a heat-proof bucket on a cable to the surface far below

def winch(name, x, y, root, face=0.0, z0=Z0, r=0.07, w=0.16):
    """A cable drum on a frame, turning."""
    c, s = math.cos(face), math.sin(face)
    for sx in (-1, 1):
        box(f"{name}_cheek{sx}", (0.03, 0.1, 0.16), (x - s * sx * w / 2, y + c * sx * w / 2, z0 + 0.08), mat="shell", bevel=0.012,
            rot=(0, 0, face), parent=root)
    spin = empty(f"spin_{name}", (x, y, z0 + 0.11), parent=root)
    cyl(f"{name}_drum", r, w * 0.85, (x, y, z0 + 0.11), mat="navy", bevel=0.01, verts=32, rot=(R(90), 0, face), parent=spin)
    for k in range(3):
        t = (k - 1) * w * 0.25
        torus(f"{name}_wrap{k}", r * 1.02, 0.01, (x - s * t, y + c * t, z0 + 0.11), mat="steel", rot=(R(90), 0, face), parent=spin)
    box(f"{name}_motor", (0.08, 0.07, 0.07), (x + c * 0.1, y + s * 0.1, z0 + 0.04), mat=ACC, bevel=0.02, rot=(0, 0, face), parent=root)


def boom_and_bucket(name, x0, y0, x1, y1, z, root, z0=Z0):
    """A boom out past the edge of the deck, and a bucket hanging off its end on a cable (it bobs)."""
    pipe(f"{name}_boom", (x0, y0, z0 + 0.12), (x1, y1, z), r=0.022, mat="shell", parent=root)
    pipe(f"{name}_tie", (x0, y0, z0 + 0.3), (x1, y1, z), r=0.008, mat="steel", parent=root)
    sphere(f"{name}_sheave", 0.03, (x1, y1, z), mat=ACC, parent=root)
    bob = empty(f"bob_{name}", (x1, y1, z - 0.15), parent=root)
    pipe(f"{name}_cable", (x1, y1, z), (x1, y1, z - 0.2), r=0.005, mat="navy", parent=bob)
    cyl(f"{name}_bucket", 0.05, 0.07, (x1, y1, z - 0.24), mat=ACC, bevel=0.012, verts=24, parent=bob, r2=0.035)
    torus(f"{name}_bucket_rim", 0.05, 0.008, (x1, y1, z - 0.205), mat="shell_shade", parent=bob)


@building("dredge", ("circle", 0.6))
def dredge(root, lv):
    pr = (0, 0.48, 0.52, 0.56, 0.58)[lv]
    octa_pad("f_", pr, ACC, lv, root)
    # An ore bin for what comes up.
    bx, by = (-0.2, -0.18) if lv < 3 else (0.0, 0.0)
    cyl("bin", 0.12 if lv < 3 else 0.14, 0.14, (bx, by, Z0 + 0.07), mat="shell", bevel=0.02, verts=32, parent=root, r2=0.09)
    torus("bin_rim", 0.12 if lv < 3 else 0.14, 0.012, (bx, by, Z0 + 0.14), mat=ACC, parent=root)
    cyl("bin_ore", 0.11, 0.02, (bx, by, Z0 + 0.13), mat="navy", bevel=0.0, verts=24, parent=root)
    arms = (0, 1, 2, 3, 4)[lv]
    reach = (0, 0.62, 0.66, 0.7, 0.74)[lv]
    hz = (0, 0.42, 0.48, 0.55, 0.62)[lv]
    for i in range(arms):
        a = R(30) + 2 * math.pi * i / max(arms, 1) if lv >= 3 else R(30) + R(80) * i
        wx, wy = math.cos(a) * 0.24, math.sin(a) * 0.24
        winch(f"winch{i}", wx, wy, root, face=a)
        boom_and_bucket(f"bucket{i}", wx, wy, math.cos(a) * reach, math.sin(a) * reach, Z0 + hz, root)
    if lv >= 3:
        # A turning gantry over the bin, and heat shields on the winches.
        spin = empty("spin_gantry", (0, 0, Z0 + 0.3), parent=root)
        box("gantry", (0.36, 0.05, 0.04), (0, 0, Z0 + 0.32), mat=ACC, bevel=0.01, parent=spin)
        cyl("gantry_hub", 0.05, 0.12, (0, 0, Z0 + 0.24), mat="shell", bevel=0.01, verts=20, parent=root)
    if lv == 4:
        # The final level: a tall heat-shield tower and a cooling ring.
        capsule("shield", 0.06, 0.5, (0, 0, Z0 + 0.14), mat="shell", cap=ACC, root=root)
        torus("cooling", 0.42, 0.016, (0, 0, Z0 + 0.04), mat="shell_shade", parent=root)
