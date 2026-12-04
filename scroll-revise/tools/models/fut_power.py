"""New-style power buildings (yellow): batteries, reactors, fuel cells, the concentrator and the molten salt store.
Each looks clearly different at each of its four levels: one compact module, then more and taller modules, then (the
specialised level 3) a wider ring of kit, then the final level's crown of extra machinery."""
import math

import kit
from kit import box, cyl, sphere, dome, torus, pipe, empty, lamp
from futuristic import building, octa_pad, rect_pad, capsule, coil, window_band, hatch, struts, R, _inverter, _flanged_pipe

Z0 = 0.105  # the top of a foundation's deck


def cell(name, x, y, r, h, root, band="acc_power", cap="shell", z0=Z0):
    """A battery cell: a capsule with a yellow band, a charge strip and a terminal on top."""
    capsule(name, r, h, (x, y, z0), mat="shell", cap=cap, root=root)
    torus(f"{name}_band", r * 1.02, r * 0.14, (x, y, z0 + h * 0.3), mat=band, parent=root)
    box(f"{name}_strip", (0.012, r * 0.5, h * 0.36), (x - r * 1.0, y, z0 + h * 0.58), mat="navy", bevel=0.003, parent=root)
    for k in range(3):
        box(f"{name}_charge{k}", (0.014, r * 0.36, h * 0.07), (x - r * 1.01, y, z0 + h * (0.45 + 0.11 * k)), mat="acc_power",
            bevel=0.002, parent=root)
    cyl(f"{name}_term", r * 0.3, 0.03, (x, y, z0 + h + 0.01), mat="steel", bevel=0.006, verts=16, parent=root)


# ---------------------------------------------------------------------------------------------
# Battery Bank: capsule cells round a terminal post, more and bigger each level

@building("battery", ("circle", 0.5))
def battery(root, lv):
    pr = (0, 0.4, 0.43, 0.47, 0.49)[lv]
    octa_pad("f_", pr, "acc_power", lv, root)
    if lv == 1:
        for i, (x, y) in enumerate(((-0.12, 0.05), (0.12, 0.05))):
            cell(f"cell{i}", x, y, 0.09, 0.3, root)
        box("rack", (0.4, 0.08, 0.05), (0, -0.16, Z0 + 0.025), mat="shell_shade", bevel=0.015, parent=root)
        box("rack_band", (0.404, 0.084, 0.014), (0, -0.16, Z0 + 0.012), mat="acc_power", bevel=0.004, parent=root)
        lamp("rack_lamp", (0.14, -0.2, Z0 + 0.04), mat="lamp_soft", r=0.01, parent=root)
        pipe("bus", (-0.12, 0.05, Z0 + 0.32), (0.12, 0.05, Z0 + 0.32), r=0.012, mat="steel", parent=root)
        return
    # A terminal post in the middle, cells round it on a ring, bus bars out to each.
    n = (0, 0, 4, 6, 6)[lv]
    rr = (0, 0, 0.22, 0.3, 0.31)[lv]
    ch = (0, 0, 0.34, 0.38, 0.4)[lv]
    post_h = (0, 0, 0.42, 0.5, 0.62)[lv]
    cyl("post_low", 0.08, 0.1, (0, 0, Z0 + 0.05), mat="acc_power", bevel=0.02, verts=32, parent=root)
    capsule("post", 0.06, post_h, (0, 0, Z0 + 0.06), mat="shell", cap="navy", root=root)
    window_band("post_win", 0.06, Z0 + post_h * 0.6, 4, root=root)
    for i in range(n):
        a = R(30) + 2 * math.pi * i / n
        x, y = math.cos(a) * rr, math.sin(a) * rr
        cell(f"cell{i}", x, y, 0.075 if lv < 4 else 0.08, ch, root)
        pipe(f"bus{i}", (x * 0.4, y * 0.4, Z0 + post_h * 0.75), (x, y, Z0 + ch + 0.02), r=0.009, mat="steel", parent=root)
    if lv >= 3:
        # A walkway ring and insulator spikes on the post.
        torus("walk", rr + 0.1, 0.012, (0, 0, Z0 + 0.03), mat="shell_shade", parent=root)
        for k in range(3):
            torus(f"insulator{k}", 0.05, 0.012, (0, 0, Z0 + post_h * (0.82 + 0.06 * k)), mat="acc_power", parent=root)
    if lv == 4:
        # The final level: a capacitor sphere on a crown above the post, and a second tier of small cells.
        cyl("crown", 0.09, 0.04, (0, 0, Z0 + post_h + 0.07), mat="acc_power", bevel=0.012, verts=32, parent=root)
        sphere("capacitor", 0.08, (0, 0, Z0 + post_h + 0.16), mat="shell", parent=root)
        torus("capacitor_band", 0.082, 0.012, (0, 0, Z0 + post_h + 0.16), mat="navy", parent=root)
        for i in range(3):
            a = R(90) + 2 * math.pi * i / 3
            cell(f"top{i}", math.cos(a) * 0.13, math.sin(a) * 0.13, 0.04, 0.14, root, z0=Z0 + post_h * 0.55)
            pipe(f"top_arm{i}", (0, 0, Z0 + post_h * 0.55), (math.cos(a) * 0.13, math.sin(a) * 0.13, Z0 + post_h * 0.55),
                 r=0.01, mat="shell_shade", parent=root)


# ---------------------------------------------------------------------------------------------
# Fission Reactor: a white containment dome on a yellow drum, with cooling towers that multiply

def cooling_tower(name, x, y, r, h, root, z0=Z0):
    """A waisted cooling tower: a shell frustum flaring back out at the top, a yellow band and a dark rim."""
    cyl(f"{name}_low", r, h * 0.55, (x, y, z0 + h * 0.275), mat="shell", bevel=0.01, verts=40, parent=root, r2=r * 0.72)
    cyl(f"{name}_high", r * 0.72, h * 0.45, (x, y, z0 + h * 0.775), mat="shell", bevel=0.01, verts=40, parent=root, r2=r * 0.84)
    torus(f"{name}_band", r * 0.9, 0.012, (x, y, z0 + h * 0.2), mat="acc_power", parent=root)
    torus(f"{name}_rim", r * 0.84, 0.014, (x, y, z0 + h), mat="navy", parent=root)
    cyl(f"{name}_inside", r * 0.78, 0.02, (x, y, z0 + h - 0.02), mat="navy", bevel=0.0, verts=32, parent=root)


@building("fission", ("circle", 0.6))
def fission(root, lv):
    pr = (0, 0.48, 0.52, 0.56, 0.58)[lv]
    octa_pad("f_", pr, "acc_power", lv, root)
    vr = (0, 0.17, 0.19, 0.2, 0.22)[lv]
    vh = (0, 0.16, 0.2, 0.24, 0.28)[lv]
    # The vessel: a yellow drum with fins, a white wall, and a dome.
    cx, cy = (0.06, 0.04) if lv < 3 else (0.0, 0.0)
    cyl("drum", vr * 1.1, vh * 0.45, (cx, cy, Z0 + vh * 0.225), mat="acc_power", bevel=0.02, verts=48, parent=root)
    cyl("wall", vr, vh * 0.55, (cx, cy, Z0 + vh * 0.45 + vh * 0.275), mat="shell", bevel=0.01, verts=48, parent=root)
    dome("dome", vr, (cx, cy, Z0 + vh), mat="shell", height=0.85, parent=root)
    torus("dome_seam", vr * 1.01, 0.012, (cx, cy, Z0 + vh), mat="navy", parent=root)
    window_band("win", vr, Z0 + vh * 0.75, 6, root=root, centre=(cx, cy))
    hatch("door", (cx + vr * 1.1 * math.cos(R(-90)), cy + vr * 1.1 * math.sin(R(-90)), Z0 + 0.06), R(-90), root=root,
          accent="acc_power")
    kit.fins("drum_fin", (cx, cy), vr * 1.1, Z0 + 0.02, Z0 + vh * 0.42, n=16, depth=0.02, mat="shell_shade", parent=root)
    cyl("cap_vent", vr * 0.25, 0.04, (cx, cy, Z0 + vh + vr * 0.85), mat="steel", bevel=0.008, verts=20, parent=root)
    if lv == 1:
        cooling_tower("tower0", -0.26, -0.18, 0.11, 0.3, root)
        _flanged_pipe("loop", (-0.18, -0.12, Z0 + 0.06), (cx - vr, cy - 0.04, Z0 + 0.07), root, r=0.018)
        return
    if lv == 2:
        for i, (x, y) in enumerate(((-0.28, -0.12), (-0.08, -0.32))):
            cooling_tower(f"tower{i}", x, y, 0.11, 0.36, root)
            _flanged_pipe(f"loop{i}", (x * 0.6, y * 0.6, Z0 + 0.06), (cx - vr * 0.7, cy - vr * 0.7, Z0 + 0.07), root, r=0.016)
        _inverter("switch", 0.3, -0.22, Z0, root, w=0.14)
        return
    # Levels 3 and 4: the vessel in the middle, three towers round it, a crane rail and a turbine hall.
    th = 0.42 if lv == 3 else 0.52
    for i in range(3):
        a = R(150) + 2 * math.pi * i / 3
        x, y = math.cos(a) * 0.36, math.sin(a) * 0.36
        cooling_tower(f"tower{i}", x, y, 0.11, th, root)
        _flanged_pipe(f"loop{i}", (x * 0.62, y * 0.62, Z0 + 0.07), (math.cos(a) * vr * 1.1, math.sin(a) * vr * 1.1, Z0 + 0.08), root,
                      r=0.016)
    for k, a in enumerate((R(30), R(270))):
        x, y = math.cos(a) * 0.38, math.sin(a) * 0.38
        box(f"hall{k}", (0.16, 0.1, 0.1), (x, y, Z0 + 0.05), mat="shell", bevel=0.03, rot=(0, 0, a), parent=root)
        box(f"hall_band{k}", (0.164, 0.104, 0.024), (x, y, Z0 + 0.02), mat="acc_power", bevel=0.008, rot=(0, 0, a), parent=root)
        lamp(f"hall_lamp{k}", (x, y, Z0 + 0.105), mat="lamp_soft", r=0.01, parent=root)
    struts("strut", 4, pr * 0.75, vr * 1.05, Z0, Z0 + vh * 0.9, root, joint="acc_power", a0=R(45))
    if lv == 4:
        # The final level: a refuelling crane over the dome, and a second, higher containment ring.
        torus("ring2", vr * 1.25, 0.022, (0, 0, Z0 + vh * 0.95), mat="acc_power", parent=root)
        for i in range(2):
            a = R(90) + math.pi * i
            pipe(f"crane_leg{i}", (math.cos(a) * vr * 1.3, math.sin(a) * vr * 1.3, Z0), (math.cos(a) * vr * 1.1, math.sin(a) * vr * 1.1,
                 Z0 + vh + vr + 0.12), r=0.014, mat="steel", parent=root)
        box("crane_beam", (0.04, vr * 2.4, 0.04), (0, 0, Z0 + vh + vr + 0.13), mat="acc_power", bevel=0.01, parent=root)
        box("crane_trolley", (0.07, 0.06, 0.05), (0, 0.04, Z0 + vh + vr + 0.1), mat="shell", bevel=0.015, parent=root)


# ---------------------------------------------------------------------------------------------
# Fusion Reactor: a tokamak ring wrapped in magnet coils, round a central column

@building("fusion", ("circle", 1.0))
def fusion(root, lv):
    pr = (0, 0.8, 0.86, 0.92, 0.96)[lv]
    octa_pad("f_", pr, "acc_power", lv, root, sides=12)
    ring_r = (0, 0.36, 0.42, 0.46, 0.5)[lv]
    tube = (0, 0.1, 0.11, 0.12, 0.13)[lv]
    cz = Z0 + 0.12 + tube
    # Stands under the ring, the ring itself, and its magnet coils (D-shaped hoops round the tube).
    n_coils = (0, 8, 10, 12, 16)[lv]
    for i in range(n_coils):
        a = 2 * math.pi * i / n_coils
        x, y = math.cos(a) * ring_r, math.sin(a) * ring_r
        box(f"stand{i}", (0.05, 0.05, cz - Z0), (x, y, (Z0 + cz) / 2 - 0.02), mat="navy", bevel=0.01, rot=(0, 0, a), parent=root)
        torus(f"coil{i}", tube * 1.35, 0.024, (x, y, cz), mat="acc_power" if i % 2 == 0 else "shell_shade",
              rot=(R(90), 0, a + R(90)), parent=root)
    torus("ring", ring_r, tube, (0, 0, cz), mat="shell", parent=root)
    # The central column, with windows and a cap.
    col_h = (0, 0.36, 0.46, 0.54, 0.66)[lv]
    cyl("col_low", 0.12, 0.1, (0, 0, Z0 + 0.05), mat="acc_power", bevel=0.02, verts=40, parent=root)
    cyl("col", 0.09, col_h, (0, 0, Z0 + 0.1 + col_h / 2), mat="shell", bevel=0.02, verts=40, parent=root)
    window_band("col_win", 0.09, Z0 + 0.1 + col_h * 0.65, 6, root=root)
    dome("col_cap", 0.09, (0, 0, Z0 + 0.1 + col_h), mat="glass_dark", height=0.7, parent=root)
    # Feed pipes from the column to the ring.
    for i in range(4):
        a = R(45) + 2 * math.pi * i / 4
        pipe(f"feed{i}", (math.cos(a) * 0.09, math.sin(a) * 0.09, Z0 + 0.12), (math.cos(a) * (ring_r - tube), math.sin(a) * (ring_r - tube), cz),
             r=0.014, mat="steel", parent=root)
    # A helium-3 tank and a control hut at the edge.
    capsule("he3", 0.07, 0.24, (pr * 0.62, -pr * 0.42, Z0), mat="shell", cap="acc_power", root=root)
    torus("he3_band", 0.072, 0.01, (pr * 0.62, -pr * 0.42, Z0 + 0.08), mat="navy", parent=root)
    box("hut", (0.2, 0.14, 0.12), (-pr * 0.6, -pr * 0.45, Z0 + 0.06), mat="shell", bevel=0.04, rot=(0, 0, R(30)), parent=root)
    box("hut_win", (0.12, 0.012, 0.03), (-pr * 0.6 + 0.035, -pr * 0.45 - 0.06, Z0 + 0.08), mat="glass_dark", bevel=0.005,
        rot=(0, 0, R(30)), parent=root)
    if lv >= 2:
        # Neutral-beam injectors: long barrels aimed into the ring.
        for i, a in enumerate((R(20), R(200))[: (1 if lv == 2 else 2)]):
            x0, y0 = math.cos(a) * (pr * 0.88), math.sin(a) * (pr * 0.88)
            x1, y1 = math.cos(a) * (ring_r + tube * 1.2), math.sin(a) * (ring_r + tube * 1.2)
            pipe(f"injector{i}", (x0, y0, cz), (x1, y1, cz), r=0.035, mat="shell", parent=root)
            torus(f"injector_band{i}", 0.036, 0.008, ((x0 + x1) / 2, (y0 + y1) / 2, cz), mat="acc_power",
                  rot=(R(90), 0, a + R(90)), parent=root)
            box(f"injector_box{i}", (0.12, 0.1, 0.12), (x0, y0, cz - 0.02), mat="shell_shade", bevel=0.03, rot=(0, 0, a), parent=root)
            pipe(f"injector_leg{i}", (x0, y0, Z0), (x0, y0, cz - 0.08), r=0.016, mat="navy", parent=root)
    if lv >= 3:
        # An outer ring of struts holding a second, thin field ring above.
        torus("field", ring_r + tube * 1.6, 0.016, (0, 0, cz + tube * 1.5), mat="acc_power", parent=root)
        for i in range(6):
            a = R(30) + 2 * math.pi * i / 6
            r1 = ring_r + tube * 1.6
            pipe(f"field_post{i}", (math.cos(a) * r1, math.sin(a) * r1, Z0), (math.cos(a) * r1, math.sin(a) * r1, cz + tube * 1.5),
                 r=0.012, mat="steel", parent=root)
    if lv == 4:
        # The final level: a half-dome containment hood over the column and a second helium tank farm.
        dome("hood", ring_r * 0.62, (0, 0, cz + tube * 1.6), mat="shell", height=0.5, parent=root)
        torus("hood_rim", ring_r * 0.62, 0.02, (0, 0, cz + tube * 1.6), mat="acc_power", parent=root)
        for k in range(6):
            a = 2 * math.pi * k / 6
            box(f"hood_win{k}", (0.014, 0.05, 0.03), (math.cos(a) * ring_r * 0.6, math.sin(a) * ring_r * 0.6, cz + tube * 1.6 + 0.05),
                mat="glass_dark", bevel=0.004, rot=(0, 0, a), parent=root)
        for k in range(2):
            capsule(f"he3b{k}", 0.06, 0.2, (pr * 0.42 + 0.14 * k, -pr * 0.66, Z0), mat="shell", cap="acc_power", root=root)


# ---------------------------------------------------------------------------------------------
# Fuel Cell Plant: stacks of plates (the cells) beside a water tank

def stack(name, x, y, w, d, h, root, rot=0.0, z0=Z0):
    """A fuel cell stack: a white housing with ribbed plate edges, a yellow end plate and a status light."""
    box(name, (w, d, h), (x, y, z0 + h / 2), mat="shell", bevel=0.02, rot=(0, 0, rot), parent=root)
    c, s = math.cos(rot), math.sin(rot)
    n = max(3, int(h / 0.035))
    for k in range(n):
        z = z0 + 0.03 + (h - 0.06) * k / (n - 1)
        box(f"{name}_plate{k}", (w + 0.012, d * 0.7, 0.008), (x, y, z), mat="shell_shade", bevel=0.002, rot=(0, 0, rot), parent=root)
    for sx in (-1, 1):
        box(f"{name}_end{sx}", (0.02, d + 0.01, h + 0.01), (x + c * sx * w / 2, y + s * sx * w / 2, z0 + h / 2), mat="acc_power",
            bevel=0.006, rot=(0, 0, rot), parent=root)
    lamp(f"{name}_lamp", (x, y, z0 + h + 0.01), mat="lamp_soft", r=0.01, parent=root)


@building("fuel_cell", ("circle", 0.55))
def fuel_cell(root, lv):
    pr = (0, 0.44, 0.47, 0.51, 0.53)[lv]
    octa_pad("f_", pr, "acc_power", lv, root)
    # The water tank: blue-white with a level strip.
    tr = 0.12 if lv < 3 else 0.14
    th = (0, 0.26, 0.32, 0.36, 0.48)[lv]
    tx, ty = (-0.18, 0.12) if lv < 3 else (0.0, 0.0)
    capsule("tank", tr, th, (tx, ty, Z0), mat="shell", cap="visor", root=root)
    torus("tank_band", tr * 1.02, 0.012, (tx, ty, Z0 + th * 0.3), mat="acc_power", parent=root)
    box("tank_level", (0.012, tr * 0.4, th * 0.4), (tx - tr, ty, Z0 + th * 0.5), mat="visor", bevel=0.003, parent=root)
    n = (0, 1, 2, 3, 4)[lv]
    sh = (0, 0.16, 0.2, 0.22, 0.24)[lv]
    for i in range(n):
        if lv < 3:
            x, y, rot = 0.14, -0.06 + (i - (n - 1) / 2) * 0.18, 0.0
        else:
            a = R(-30) + 2 * math.pi * i / n
            x, y, rot = math.cos(a) * 0.3, math.sin(a) * 0.3, a + R(90)
        stack(f"stack{i}", x, y, 0.18, 0.12, sh, root, rot=rot)
        _flanged_pipe(f"feed{i}", (tx + (x - tx) * 0.35, ty + (y - ty) * 0.35, Z0 + 0.08), (x + (tx - x) * 0.35, y + (ty - y) * 0.35, Z0 + 0.06),
                      root, r=0.013)
    # A stack vent (the water vapour), puffing out of a short chimney.
    vx, vy = (0.26, 0.24) if lv < 3 else (0.0, -0.0)
    if lv < 3:
        cyl("chimney", 0.035, 0.2, (vx, vy, Z0 + 0.1), mat="shell_shade", bevel=0.008, verts=20, parent=root)
        torus("chimney_rim", 0.036, 0.008, (vx, vy, Z0 + 0.2), mat="acc_power", parent=root)
    if lv >= 3:
        torus("walk", 0.3, 0.012, (0, 0, Z0 + sh + 0.04), mat="shell_shade", parent=root)
        window_band("tank_win", tr, Z0 + th * 0.7, 6, root=root)
    if lv == 4:
        # The final level: an electrolyser ring round the tank's top, and twin vent chimneys.
        torus("electrolyser", tr * 1.3, 0.03, (0, 0, Z0 + th * 0.85), mat="acc_power", parent=root)
        for k in range(6):
            a = 2 * math.pi * k / 6
            sphere(f"electrode{k}", 0.025, (math.cos(a) * tr * 1.3, math.sin(a) * tr * 1.3, Z0 + th * 0.85 + 0.03), mat="shell",
                   parent=root)
        for k, a in enumerate((R(90), R(270))):
            x, y = math.cos(a) * 0.42, math.sin(a) * 0.42
            cyl(f"chimney{k}", 0.03, 0.26, (x, y, Z0 + 0.13), mat="shell_shade", bevel=0.008, verts=20, parent=root)
            torus(f"chimney_rim{k}", 0.031, 0.008, (x, y, Z0 + 0.26), mat="acc_power", parent=root)


# ---------------------------------------------------------------------------------------------
# Solar Concentrator: a big mirror dish on a turning mount; later a field of heliostats round a receiver tower

def heliostat(name, x, y, root, size=0.12, z0=Z0, face=0.0):
    """A small flat mirror on a post, tilted toward the tower."""
    pipe(f"{name}_post", (x, y, z0), (x, y, z0 + 0.1), r=0.01, mat="steel", parent=root)
    box(f"{name}_mirror", (size, size * 0.8, 0.01), (x, y, z0 + 0.11), mat="visor", bevel=0.003, rot=(R(30), 0, face), parent=root)
    box(f"{name}_frame", (size + 0.012, size * 0.8 + 0.012, 0.008), (x, y, z0 + 0.105), mat="shell", bevel=0.002,
        rot=(R(30), 0, face), parent=root)


@building("concentrator", ("circle", 1.0))
def concentrator(root, lv):
    pr = (0, 0.8, 0.86, 0.92, 0.96)[lv]
    octa_pad("f_", pr, "acc_power", lv, root, sides=12)
    if lv <= 2:
        # One big dish on a turning mount (the "sun" pivot follows the Sun), its receiver at the focus on three arms.
        dr = 0.5 if lv == 1 else 0.62
        mz = Z0 + 0.32 if lv == 1 else Z0 + 0.4
        cyl("mount_base", 0.16, 0.1, (0, 0, Z0 + 0.05), mat="acc_power", bevel=0.03, verts=40, parent=root)
        cyl("mount", 0.09, mz - Z0 - 0.1, (0, 0, (mz + Z0 + 0.1) / 2), mat="shell", bevel=0.02, verts=32, parent=root)
        piv = empty("sun_dish", (0, 0, mz), parent=root)
        kit.dish("dish", dr, 0.2, (0, 0, mz + 0.06), mat="visor", rot=(R(35), 0, 0), parent=piv)
        torus("dish_rim", dr, 0.02, (0, -0.03, mz + 0.12), mat="shell", rot=(R(35), 0, 0), parent=piv)
        focus = (0, -0.22, mz + 0.44)
        for k in range(3):
            a = R(90) + 2 * math.pi * k / 3
            pipe(f"arm{k}", (math.cos(a) * dr * 0.75, -0.03 + math.sin(a) * dr * 0.75 * math.cos(R(35)), mz + 0.06 + math.sin(a) * dr * 0.4),
                 focus, r=0.012, mat="steel", parent=piv)
        capsule("receiver", 0.05, 0.14, (focus[0], focus[1], focus[2] - 0.07), mat="shell", cap="acc_power", root=piv)
        _inverter("boiler", pr * 0.55, -pr * 0.5, Z0, root, w=0.2)
        if lv == 2:
            cooling = (-pr * 0.55, -pr * 0.5)
            capsule("steam", 0.08, 0.26, (cooling[0], cooling[1], Z0), mat="shell", cap="acc_power", root=root)
            _flanged_pipe("steam_pipe", (cooling[0] + 0.06, cooling[1] + 0.04, Z0 + 0.1), (-0.1, -0.06, Z0 + 0.1), root)
            for k in range(4):
                a = R(45) + 2 * math.pi * k / 4
                pipe(f"brace{k}", (math.cos(a) * 0.3, math.sin(a) * 0.3, Z0), (math.cos(a) * 0.08, math.sin(a) * 0.08, mz - 0.06),
                     r=0.012, mat="shell_shade", parent=root)
        return
    # Levels 3 and 4: a receiver tower in the middle, ringed by heliostat mirrors.
    th = 0.7 if lv == 3 else 0.9
    cyl("tower_low", 0.14, 0.14, (0, 0, Z0 + 0.07), mat="acc_power", bevel=0.03, verts=40, parent=root)
    cyl("tower", 0.08, th, (0, 0, Z0 + 0.14 + th / 2), mat="shell", bevel=0.02, verts=32, parent=root, r2=0.06)
    window_band("tower_win", 0.075, Z0 + th * 0.4, 4, root=root)
    cyl("receiver", 0.11, 0.12, (0, 0, Z0 + 0.14 + th), mat="acc_power", bevel=0.03, verts=40, parent=root)
    kit.fins("receiver_fin", (0, 0), 0.11, Z0 + 0.09 + th, Z0 + 0.19 + th, n=16, depth=0.02, mat="shell", parent=root)
    dome("receiver_cap", 0.1, (0, 0, Z0 + 0.2 + th), mat="shell", height=0.6, parent=root)
    rings = ((0.42, 10), (0.66, 14)) if lv == 3 else ((0.38, 9), (0.58, 13), (0.78, 17))
    for ri, (r, n) in enumerate(rings):
        for k in range(n):
            a = 2 * math.pi * (k + 0.5 * ri) / n
            heliostat(f"h{ri}_{k}", math.cos(a) * r, math.sin(a) * r, root, face=a + R(90))
    _inverter("boiler", 0.2, -0.16, Z0, root, w=0.16)
    if lv == 4:
        # The final level: a secondary dish crowning the tower and a molten salt loop down to a tank.
        kit.dish("crown_dish", 0.16, 0.06, (0, 0, Z0 + 0.32 + th), mat="visor", rot=(R(180), 0, 0), parent=root)
        capsule("salt", 0.07, 0.22, (-0.2, 0.18, Z0), mat="shell", cap="acc_extract", root=root)
        pipe("salt_pipe", (-0.16, 0.14, Z0 + 0.2), (-0.05, 0.05, Z0 + th * 0.8), r=0.014, mat="acc_extract", parent=root)


# ---------------------------------------------------------------------------------------------
# Molten Salt Store: squat insulated tanks, a hot one (orange) and a cold one (yellow), with heat exchangers

def salt_tank(name, x, y, r, h, root, hot=True, z0=Z0):
    accent = "acc_extract" if hot else "acc_power"
    cyl(f"{name}_skirt", r * 1.05, h * 0.2, (x, y, z0 + h * 0.1), mat=accent, bevel=0.02, verts=48, parent=root)
    cyl(f"{name}_body", r, h * 0.8, (x, y, z0 + h * 0.2 + h * 0.4), mat="shell", bevel=0.01, verts=48, parent=root)
    for k in range(3):
        torus(f"{name}_hoop{k}", r * 1.01, 0.01, (x, y, z0 + h * (0.35 + 0.2 * k)), mat="shell_shade", parent=root)
    dome(f"{name}_roof", r, (x, y, z0 + h), mat="shell_shade", height=0.25, parent=root)
    cyl(f"{name}_hatch", r * 0.25, 0.02, (x, y, z0 + h + r * 0.25), mat=accent, bevel=0.005, verts=20, parent=root)
    box(f"{name}_temp", (0.012, r * 0.3, h * 0.35), (x - r, y, z0 + h * 0.55), mat=accent, bevel=0.003, parent=root)


@building("thermal_storage", ("circle", 0.6))
def thermal_storage(root, lv):
    pr = (0, 0.48, 0.52, 0.56, 0.58)[lv]
    octa_pad("f_", pr, "acc_power", lv, root)
    if lv == 1:
        salt_tank("hot", 0.0, 0.04, 0.26, 0.22, root)
        _pump("pump", 0.0, -0.33, root)
        return
    if lv == 2:
        salt_tank("hot", -0.19, 0.08, 0.19, 0.26, root, hot=True)
        salt_tank("cold", 0.2, 0.06, 0.17, 0.22, root, hot=False)
        exchanger("hx", 0.0, -0.28, root)
        _flanged_pipe("p0", (-0.1, -0.2, Z0 + 0.06), (-0.16, -0.08, Z0 + 0.08), root, r=0.014)
        _flanged_pipe("p1", (0.1, -0.2, Z0 + 0.06), (0.16, -0.08, Z0 + 0.08), root, r=0.014)
        return
    # Levels 3 and 4: a big hot tank in the middle, cold tanks round it, exchangers between.
    h = 0.32 if lv == 3 else 0.4
    salt_tank("hot", 0, 0, 0.2, h, root, hot=True)
    for i in range(3):
        a = R(90) + 2 * math.pi * i / 3
        x, y = math.cos(a) * 0.36, math.sin(a) * 0.36
        salt_tank(f"cold{i}", x, y, 0.11, h * 0.62, root, hot=False)
        b = a + R(60)
        exchanger(f"hx{i}", math.cos(b) * 0.34, math.sin(b) * 0.34, root, rot=b)
        _flanged_pipe(f"loop{i}", (x * 0.7, y * 0.7, Z0 + 0.12), (math.cos(a) * 0.2, math.sin(a) * 0.2, Z0 + 0.14), root, r=0.014)
    if lv == 4:
        # The final level: a heat-pipe crown of fins over the hot tank and a second gantry.
        cyl("crown", 0.12, 0.08, (0, 0, Z0 + h + 0.09), mat="acc_extract", bevel=0.02, verts=40, parent=root)
        kit.fins("crown_fin", (0, 0), 0.12, Z0 + h + 0.05, Z0 + h + 0.2, n=14, depth=0.035, mat="shell", parent=root)
        dome("crown_cap", 0.1, (0, 0, Z0 + h + 0.2), mat="shell_shade", height=0.5, parent=root)
        for k in range(2):
            a = R(30) + math.pi * k
            pipe(f"gantry{k}", (math.cos(a) * 0.5, math.sin(a) * 0.5, Z0), (math.cos(a) * 0.22, math.sin(a) * 0.22, Z0 + h + 0.1), r=0.012,
                 mat="steel", parent=root)


def exchanger(name, x, y, root, rot=0.0, z0=Z0):
    """A heat exchanger: a horizontal drum on saddles with flanged ends."""
    c, s = math.cos(rot), math.sin(rot)
    cyl(name, 0.045, 0.2, (x, y, z0 + 0.07), mat="shell", bevel=0.01, verts=24, rot=(R(90), 0, rot), parent=root)
    for sx in (-1, 1):
        torus(f"{name}_flange{sx}", 0.047, 0.01, (x - s * sx * 0.09, y + c * sx * 0.09, z0 + 0.07), mat="acc_extract",
              rot=(R(90), 0, rot), parent=root)
        box(f"{name}_saddle{sx}", (0.07, 0.02, 0.05), (x - s * sx * 0.06, y + c * sx * 0.06, z0 + 0.025), mat="navy", bevel=0.006,
            rot=(0, 0, rot), parent=root)


def _pump(name, x, y, root, face=0.0):
    from futuristic import _pump as pump
    pump(name, x, y, Z0, root, face=face)
