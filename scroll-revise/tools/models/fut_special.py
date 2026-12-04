"""New-style special buildings (violet): the Research Lab, Mercury's Radiator Fins and Venus's Lift Cell. (The great
projects keep their own models.)"""
import math

import kit
from kit import box, cyl, sphere, dome, torus, pipe, empty, lamp
from futuristic import building, octa_pad, rect_pad, capsule, coil, window_band, hatch, struts, R, _flanged_pipe

Z0 = 0.105
ACC = "acc_special"


# ---------------------------------------------------------------------------------------------
# Research Lab: a domed observatory with a slit and a telescope, lab wings round it

def lab_wing(name, x, y, root, face, w=0.18, h=0.12, z0=Z0):
    """A lab module: a rounded box with a strip of windows, a violet band and a vent."""
    box(name, (w, w * 0.62, h), (x, y, z0 + h / 2), mat="shell", bevel=0.04, rot=(0, 0, face), parent=root)
    box(f"{name}_band", (w + 0.004, w * 0.62 + 0.004, 0.025), (x, y, z0 + 0.02), mat=ACC, bevel=0.01, rot=(0, 0, face), parent=root)
    box(f"{name}_win", (w * 0.75, w * 0.62 + 0.008, 0.028), (x, y, z0 + h * 0.66), mat="glass_dark", bevel=0.008, rot=(0, 0, face),
        parent=root)
    cyl(f"{name}_vent", 0.025, 0.03, (x, y, z0 + h + 0.012), mat="steel", bevel=0.005, verts=16, parent=root)


@building("lab", ("circle", 0.6))
def lab(root, lv):
    pr = (0, 0.48, 0.52, 0.56, 0.58)[lv]
    octa_pad("f_", pr, ACC, lv, root)
    dr = (0, 0.17, 0.19, 0.22, 0.24)[lv]
    wall = (0, 0.1, 0.12, 0.14, 0.16)[lv]
    # The observatory: a violet drum, a white dome that turns, a dark slit and the telescope looking out of it.
    cyl("drum", dr * 1.04, wall, (0, 0, Z0 + wall / 2), mat=ACC, bevel=0.02, verts=48, parent=root)
    window_band("drum_win", dr * 1.04, Z0 + wall * 0.55, 8, root=root)
    spin = empty("spin_dome", (0, 0, Z0 + wall), parent=root)
    dome("dome", dr, (0, 0, Z0 + wall), mat="shell", height=0.95, parent=spin)
    box("slit", (0.05, dr * 1.05, dr * 0.7), (0, -dr * 0.45, Z0 + wall + dr * 0.55), mat="navy", bevel=0.01, rot=(R(-30), 0, 0),
        parent=spin)
    pipe("scope", (0, 0, Z0 + wall + dr * 0.35), (0, -dr * 0.95, Z0 + wall + dr * 0.95), r=0.032, mat="shell_shade", parent=spin)
    torus("scope_ring", 0.034, 0.008, (0, -dr * 0.95, Z0 + wall + dr * 0.95), mat=ACC, rot=(R(55), 0, 0), parent=spin)
    # Lab wings round it, one more each level.
    n = (0, 1, 2, 3, 4)[lv]
    for i in range(n):
        a = R(-40) + 2 * math.pi * i / 4
        d = dr + 0.15
        lab_wing(f"wing{i}", math.cos(a) * d, math.sin(a) * d, root, a + R(90))
    if lv >= 2:
        # A dish on a mast for the data.
        mx, my = math.cos(R(135)) * (dr + 0.16), math.sin(R(135)) * (dr + 0.16)
        pipe("mast", (mx, my, Z0), (mx, my, Z0 + 0.32), r=0.01, mat="steel", parent=root)
        kit.dish("dish", 0.07, 0.03, (mx, my, Z0 + 0.34), mat="shell", rot=(R(40), 0, R(200)), parent=root)
    if lv >= 3:
        torus("walk", dr + 0.06, 0.01, (0, 0, Z0 + wall + 0.01), mat="shell_shade", parent=root)
    if lv == 4:
        # The final level: a tall interferometer spire with rings, beside the dome.
        sx, sy = math.cos(R(45)) * (dr + 0.2), math.sin(R(45)) * (dr + 0.2)
        capsule("spire", 0.04, 0.6, (sx, sy, Z0), mat="shell", cap=ACC, root=root)
        for k in range(3):
            torus(f"spire_ring{k}", 0.06 - 0.008 * k, 0.01, (sx, sy, Z0 + 0.3 + 0.1 * k), mat=ACC, parent=root)


# ---------------------------------------------------------------------------------------------
# Radiator Fins (Mercury): tall fin panels standing in a row on a coolant manifold

def fin_panel(name, x, y, w, h, root, z0=Z0):
    """A radiator panel: a thin white slab with violet edges and coolant channels running up it."""
    box(name, (0.025, w, h), (x, y, z0 + 0.05 + h / 2), mat="shell", bevel=0.006, parent=root)
    for sy in (-1, 1):
        box(f"{name}_edge{sy}", (0.03, 0.02, h), (x, y + sy * w / 2, z0 + 0.05 + h / 2), mat=ACC, bevel=0.005, parent=root)
    for k in range(3):
        box(f"{name}_chan{k}", (0.028, 0.008, h * 0.86), (x, y + (k - 1) * w * 0.25, z0 + 0.05 + h / 2), mat="shell_shade", bevel=0.002,
            parent=root)
    box(f"{name}_foot", (0.06, w * 0.5, 0.05), (x, y, z0 + 0.025), mat="navy", bevel=0.01, parent=root)


@building("radiator", ("rect", 1.4, 0.6))
def radiator(root, lv):
    rect_pad("f_", 1.36, 0.56, ACC, lv, root)
    n = (0, 5, 7, 9, 11)[lv]
    h = (0, 0.36, 0.44, 0.52, 0.6)[lv]
    rows = 1 if lv < 4 else 2
    for row in range(rows):
        y = 0.0 if rows == 1 else (-0.12 + 0.24 * row)
        w = 0.36 if rows == 1 else 0.2
        span = 1.0
        for i in range(n):
            x = -span / 2 + span * i / max(1, n - 1)
            fin_panel(f"fin{row}_{i}", x, y, w, h * (1.0 if rows == 1 else 0.9), root)
        pipe(f"manifold{row}", (-span / 2 - 0.05, y, Z0 + 0.06), (span / 2 + 0.05, y, Z0 + 0.06), r=0.022, mat="steel", parent=root)
        pipe(f"header{row}", (-span / 2, y, Z0 + 0.06 + h), (span / 2, y, Z0 + 0.06 + h), r=0.014, mat=ACC, parent=root)
    # A pump house at one end.
    box("pump", (0.12, 0.2, 0.14), (0.6, 0.0, Z0 + 0.07), mat="shell", bevel=0.035, parent=root)
    box("pump_band", (0.124, 0.204, 0.03), (0.6, 0.0, Z0 + 0.025), mat=ACC, bevel=0.01, parent=root)
    lamp("pump_lamp", (0.6, -0.105, Z0 + 0.1), mat="lamp_soft", r=0.01, parent=root)
    if lv == 3:
        # Wings: a second, shorter fin behind every other panel, angled out.
        for i in range(0, n, 2):
            x = -0.5 + 1.0 * i / max(1, n - 1)
            box(f"wing{i}", (0.02, 0.16, h * 0.6), (x, 0.24, Z0 + 0.05 + h * 0.3), mat="shell_shade", bevel=0.005,
                rot=(R(-20), 0, 0), parent=root)
    if lv == 4:
        # The final level: a coolant tank and a crown header joining the two rows.
        capsule("coolant", 0.06, 0.3, (-0.62, 0.0, Z0), mat="shell", cap=ACC, root=root)
        for k in range(3):
            pipe(f"crown{k}", (-0.3 + 0.3 * k, -0.12, Z0 + 0.06 + h), (-0.3 + 0.3 * k, 0.12, Z0 + 0.06 + h), r=0.012, mat=ACC, parent=root)


# ---------------------------------------------------------------------------------------------
# Lift Cell (Venus): a big buoyant envelope tethered over its winch, holding the floating base up

def envelope(name, x, y, z, r, root, bob_name):
    """A lifting envelope: a white balloon with violet gores, gently bobbing on its tethers."""
    bob = empty(bob_name, (x, y, z), parent=root)
    sphere(f"{name}", r, (x, y, z), mat="shell", scale=(1, 1, 0.82), parent=bob)
    for k in range(6):
        a = 2 * math.pi * k / 6
        torus(f"{name}_gore{k}", r * 0.99, 0.008, (x, y, z), mat=ACC, rot=(R(90), 0, a), parent=bob)
    torus(f"{name}_belt", r * 1.0, 0.012, (x, y, z), mat="shell_shade", parent=bob)
    cyl(f"{name}_valve", r * 0.18, 0.03, (x, y, z + r * 0.82), mat=ACC, bevel=0.008, verts=20, parent=bob)
    return bob


@building("lift_cell", ("circle", 0.6))
def lift_cell(root, lv):
    pr = (0, 0.48, 0.52, 0.56, 0.58)[lv]
    octa_pad("f_", pr, ACC, lv, root)
    # The winch drum the tethers wind onto.
    cyl("winch", 0.12, 0.1, (0, 0, Z0 + 0.05), mat=ACC, bevel=0.025, verts=40, parent=root)
    cyl("winch_top", 0.1, 0.03, (0, 0, Z0 + 0.11), mat="shell", bevel=0.01, verts=40, parent=root)
    spots = {1: [(0, 0, 0.26)], 2: [(0, 0, 0.3)], 3: [(-0.16, 0.06, 0.24), (0.18, 0.04, 0.24)],
             4: [(0, 0.0, 0.3), (-0.3, -0.18, 0.18), (0.3, -0.18, 0.18)]}[lv]
    for k, (x, y, r) in enumerate(spots):
        z = Z0 + 0.42 + r + 0.06 * lv
        envelope(f"cell{k}", x, y, z, r, root, f"bob_cell{k}")
        for t in range(3):
            a = 2 * math.pi * t / 3
            pipe(f"tether{k}_{t}", (x * 0.4 + math.cos(a) * 0.08, y * 0.4 + math.sin(a) * 0.08, Z0 + 0.12),
                 (x + math.cos(a) * r * 0.5, y + math.sin(a) * r * 0.5, z - r * 0.7), r=0.005, mat="steel", parent=root)
    if lv >= 2:
        # Gas bottles for topping the envelope up.
        for k in range(min(lv, 3)):
            a = R(220) + R(40) * k
            capsule(f"bottle{k}", 0.035, 0.16, (math.cos(a) * pr * 0.68, math.sin(a) * pr * 0.68, Z0), mat="shell", cap=ACC, root=root)
    if lv >= 3:
        struts("anchor", 4, pr * 0.8, 0.12, Z0, Z0 + 0.1, root, joint=ACC, a0=R(45))
