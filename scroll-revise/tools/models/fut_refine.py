"""New-style refining buildings (teal): smelters, assemblers, the water plant, fuel refinery, titanium refinery, brine
extractor, Sabatier reactor and silicon works. (The Storage Silo is in futuristic.py.)"""
import math

import kit
from kit import box, cyl, sphere, dome, torus, pipe, empty, lamp
from futuristic import building, octa_pad, capsule, coil, window_band, hatch, struts, R, _flanged_pipe, _pump, _tank

Z0 = 0.105
ACC = "acc_store"


def chimney(name, x, y, r, h, root, z0=Z0):
    cyl(f"{name}", r, h, (x, y, z0 + h / 2), mat="shell", bevel=0.008, verts=24, parent=root, r2=r * 0.85)
    torus(f"{name}_band", r * 0.95, 0.01, (x, y, z0 + h * 0.6), mat=ACC, parent=root)
    torus(f"{name}_rim", r * 0.86, 0.01, (x, y, z0 + h), mat="navy", parent=root)
    cyl(f"{name}_mouth", r * 0.78, 0.015, (x, y, z0 + h - 0.006), mat="navy", bevel=0.0, verts=20, parent=root)


def furnace(name, x, y, w, d, h, root, rot=0.0, z0=Z0):
    """A rounded furnace block: a teal base, a white body, dark slit windows and a little soft-lit door."""
    c, s = math.cos(rot), math.sin(rot)
    box(f"{name}_base", (w + 0.02, d + 0.02, h * 0.3), (x, y, z0 + h * 0.15), mat=ACC, bevel=0.03, rot=(0, 0, rot), parent=root)
    box(f"{name}", (w, d, h * 0.7), (x, y, z0 + h * 0.3 + h * 0.35), mat="shell", bevel=0.05, rot=(0, 0, rot), parent=root)
    for k in range(3):
        t = (k - 1) * w * 0.28
        box(f"{name}_win{k}", (w * 0.16, 0.012, 0.03), (x + c * t + s * d / 2, y + s * t - c * d / 2, z0 + h * 0.72), mat="glass_dark",
            bevel=0.004, rot=(0, 0, rot), parent=root)
    box(f"{name}_door", (w * 0.3, 0.014, h * 0.22), (x + s * (d / 2 + 0.006), y - c * (d / 2 + 0.006), z0 + h * 0.18), mat="lamp_soft",
        bevel=0.006, rot=(0, 0, rot), parent=root)


def hopper(name, x, y, r, z, root):
    """A feed hopper: an upturned cone on a short neck."""
    cyl(f"{name}", r, r * 1.1, (x, y, z), mat="shell_shade", bevel=0.01, verts=24, parent=root, r2=r * 0.3)
    cyl(f"{name}_lip", r * 1.04, 0.02, (x, y, z + r * 0.55), mat=ACC, bevel=0.006, verts=24, parent=root)


def crate_stack(name, x, y, n, root, z0=Z0, rot=0.0):
    """Finished goods: a stack of rounded crates."""
    for k in range(n):
        dx = (k % 2) * 0.07 - 0.035
        dz = (k // 2) * 0.062
        box(f"{name}{k}", (0.06, 0.06, 0.055), (x + dx * math.cos(rot), y + dx * math.sin(rot), z0 + 0.03 + dz), mat="shell" if k % 3 else ACC,
            bevel=0.012, rot=(0, 0, rot), parent=root)


# ---------------------------------------------------------------------------------------------
# Smelter: furnaces with chimneys and a feed hopper

@building("smelter", ("circle", 0.6))
def smelter(root, lv):
    pr = (0, 0.48, 0.52, 0.56, 0.58)[lv]
    octa_pad("f_", pr, ACC, lv, root)
    if lv <= 2:
        w = 0.32 if lv == 1 else 0.42
        furnace("furnace", 0.0, 0.06, w, 0.24, 0.24 if lv == 1 else 0.28, root)
        hopper("hopper", -w * 0.25, 0.08, 0.07, Z0 + 0.36 if lv == 1 else Z0 + 0.4, root)
        n = lv
        for i in range(n):
            chimney(f"chimney{i}", w * 0.28 - 0.12 * i, 0.16, 0.04, 0.42 + 0.06 * i, root)
        crate_stack("ingots", 0.28, -0.26, 2 + lv, root)
        if lv == 2:
            box("conveyor", (0.42, 0.07, 0.02), (-0.2, -0.24, Z0 + 0.06), mat="navy", bevel=0.006, rot=(0, 0, R(20)), parent=root)
            for k in range(4):
                pipe(f"conveyor_leg{k}", (-0.38 + 0.12 * k, -0.3 + 0.04 * k, Z0), (-0.38 + 0.12 * k, -0.3 + 0.04 * k, Z0 + 0.05),
                     r=0.008, mat="steel", parent=root)
        return
    # Levels 3 and 4: a round furnace hall with chimneys round it, and ladles of molten metal on rails.
    hr = 0.2 if lv == 3 else 0.22
    hh = 0.28 if lv == 3 else 0.34
    cyl("hall_low", hr * 1.08, hh * 0.3, (0, 0, Z0 + hh * 0.15), mat=ACC, bevel=0.025, verts=48, parent=root)
    cyl("hall", hr, hh * 0.7, (0, 0, Z0 + hh * 0.3 + hh * 0.35), mat="shell", bevel=0.03, verts=48, parent=root)
    dome("hall_roof", hr, (0, 0, Z0 + hh), mat="shell_shade", height=0.45, parent=root)
    window_band("hall_win", hr, Z0 + hh * 0.72, 8, root=root)
    hopper("hopper", 0, 0, 0.08, Z0 + hh + hr * 0.45 + 0.05, root)
    for i in range(3):
        a = R(90) + 2 * math.pi * i / 3
        chimney(f"chimney{i}", math.cos(a) * 0.36, math.sin(a) * 0.36, 0.045, 0.5 + 0.08 * (lv - 3), root)
        _flanged_pipe(f"flue{i}", (math.cos(a) * 0.32, math.sin(a) * 0.32, Z0 + 0.2), (math.cos(a) * hr, math.sin(a) * hr, Z0 + 0.22), root,
                      r=0.016)
    torus("rail", 0.3, 0.008, (0, 0, Z0 + 0.012), mat="steel", parent=root)
    spin = empty("spin_ladles", (0, 0, Z0), parent=root)
    for k in range(2 if lv == 3 else 3):
        a = 2 * math.pi * k / (2 if lv == 3 else 3) + R(30)
        cyl(f"ladle{k}", 0.04, 0.05, (math.cos(a) * 0.3, math.sin(a) * 0.3, Z0 + 0.04), mat="navy", bevel=0.01, verts=16, parent=spin)
        torus(f"ladle_rim{k}", 0.04, 0.008, (math.cos(a) * 0.3, math.sin(a) * 0.3, Z0 + 0.065), mat=ACC, parent=spin)
    if lv == 4:
        # The final level: an arc electrode crown over the hall and an ingot store.
        for k in range(3):
            a = R(30) + 2 * math.pi * k / 3
            pipe(f"electrode{k}", (math.cos(a) * 0.08, math.sin(a) * 0.08, Z0 + hh + 0.25), (math.cos(a) * 0.05, math.sin(a) * 0.05, Z0 + hh + 0.05),
                 r=0.016, mat="steel", parent=root)
        cyl("electrode_frame", 0.13, 0.04, (0, 0, Z0 + hh + 0.27), mat=ACC, bevel=0.01, verts=32, parent=root)
        crate_stack("ingots", 0.0, -0.46, 4, root)


# ---------------------------------------------------------------------------------------------
# Assembler: robot arms working over a turntable, crates of components beside

def robot_arm(name, x, y, root, z0=Z0, reach=0.18, face=0.0, accent=ACC, k=1.0):
    """A jointed industrial robot arm on a turning base ([k] scales it), its gripper holding a gear."""
    spin = empty(f"spin_{name}", (x, y, z0), parent=root)
    cyl(f"{name}_base", 0.07 * k, 0.05 * k, (x, y, z0 + 0.025 * k), mat="navy", bevel=0.012, verts=24, parent=spin)
    cyl(f"{name}_turn", 0.055 * k, 0.04 * k, (x, y, z0 + 0.07 * k), mat=accent, bevel=0.01, verts=24, parent=spin)
    c, s = math.cos(face), math.sin(face)
    j1 = (x - c * 0.03 * k, y - s * 0.03 * k, z0 + 0.24 * k)
    j2 = (x + c * reach * 0.7, y + s * reach * 0.7, z0 + 0.3 * k)
    j3 = (x + c * reach, y + s * reach, z0 + 0.16 * k)
    pipe(f"{name}_upper", (x, y, z0 + 0.08 * k), j1, r=0.03 * k, mat="shell", parent=spin)
    pipe(f"{name}_fore", j1, j2, r=0.024 * k, mat=accent, parent=spin)
    pipe(f"{name}_wrist", j2, j3, r=0.016 * k, mat="shell", parent=spin)
    for i, j in enumerate((j1, j2)):
        sphere(f"{name}_joint{i}", 0.034 * k, j, mat="shell_shade", parent=spin)
    box(f"{name}_tool", (0.04 * k, 0.05 * k, 0.03 * k), j3, mat="navy", bevel=0.008, parent=spin)
    gear(f"{name}_held", j3[0], j3[1], j3[2] - 0.035 * k, 0.03 * k, 0.012, spin)


def gear(name, x, y, z, r, t, root, mat="steel", teeth=10):
    """A cog lying flat: a disc with teeth round it and a dark hub."""
    cyl(f"{name}_disc", r, t, (x, y, z), mat=mat, bevel=t * 0.3, verts=32, parent=root)
    for i in range(teeth):
        a = 2 * math.pi * i / teeth
        box(f"{name}_tooth{i}", (r * 0.32, r * 0.24, t), (x + math.cos(a) * r * 1.08, y + math.sin(a) * r * 1.08, z), mat=mat,
            bevel=t * 0.2, rot=(0, 0, a), parent=root)
    cyl(f"{name}_hub", r * 0.35, t * 1.3, (x, y, z), mat="navy", bevel=t * 0.3, verts=16, parent=root)


@building("assembler", ("circle", 0.55))
def assembler(root, lv):
    pr = (0, 0.43, 0.47, 0.51, 0.53)[lv]
    octa_pad("f_", pr, ACC, lv, root)
    # The work table: a turning disc with parts on it.
    tr = (0, 0.12, 0.14, 0.16, 0.18)[lv]
    cyl("table_base", tr * 1.05, 0.05, (0, 0, Z0 + 0.025), mat=ACC, bevel=0.015, verts=40, parent=root)
    spin = empty("spin_table", (0, 0, Z0 + 0.05), parent=root)
    cyl("table", tr, 0.02, (0, 0, Z0 + 0.06), mat="shell_shade", bevel=0.006, verts=40, parent=spin)
    gear("table_gear", 0, 0, Z0 + 0.085, tr * 0.55, 0.02, spin, teeth=12)
    for k in range(3):
        a = 2 * math.pi * k / 3 + R(30)
        gear(f"part{k}", math.cos(a) * tr * 0.78, math.sin(a) * tr * 0.78, Z0 + 0.08, 0.025, 0.012, spin, mat=ACC, teeth=8)
    n = (0, 1, 2, 3, 4)[lv]
    for i in range(n):
        a = R(200) + 2 * math.pi * i / max(n, 1) if lv > 1 else R(200)
        d = tr + 0.15
        robot_arm(f"arm{i}", math.cos(a) * d, math.sin(a) * d, root, face=a + math.pi, reach=d * 0.95, k=1.15 if lv < 3 else 1.0)
    # A metal feed and crates of finished components.
    crate_stack("crates", pr * 0.55, -pr * 0.45, 2 + lv, root, rot=R(30))
    if lv <= 2:
        capsule("feed", 0.06, 0.2, (-pr * 0.55, -pr * 0.42, Z0), mat="shell", cap="steel", root=root)
    if lv >= 3:
        # A conveyor carrying finished parts out to the crates, and a parts hopper.
        box("belt", (0.34, 0.08, 0.025), (pr * 0.3, -pr * 0.18, Z0 + 0.05), mat="navy", bevel=0.008, rot=(0, 0, R(-40)), parent=root)
        for k in range(3):
            gear(f"belt_gear{k}", pr * 0.3 + math.cos(R(-40)) * (k - 1) * 0.1, -pr * 0.18 + math.sin(R(-40)) * (k - 1) * 0.1, Z0 + 0.072,
                 0.022, 0.012, root, mat=ACC, teeth=8)
        for sx in (-1, 1):
            pipe(f"belt_leg{sx}", (pr * 0.3 + sx * 0.12, -pr * 0.18 - sx * 0.1, Z0), (pr * 0.3 + sx * 0.12, -pr * 0.18 - sx * 0.1, Z0 + 0.04),
                 r=0.01, mat="steel", parent=root)
        hopper("hopper", -pr * 0.5, pr * 0.3, 0.06, Z0 + 0.3, root)
    if lv == 4:
        # The final level: an overhead gantry with a fifth arm hanging from it.
        box("gantry", (pr * 1.6, 0.05, 0.04), (0, 0, Z0 + 0.42), mat=ACC, bevel=0.012, parent=root)
        for sx in (-1, 1):
            pipe(f"gantry_leg{sx}", (sx * pr * 0.78, 0, Z0), (sx * pr * 0.78, 0, Z0 + 0.42), r=0.016, mat="shell", parent=root)
        box("gantry_trolley", (0.07, 0.08, 0.05), (0.05, 0, Z0 + 0.38), mat="shell", bevel=0.015, parent=root)
        pipe("gantry_tool", (0.05, 0, Z0 + 0.36), (0.05, 0, Z0 + 0.2), r=0.012, mat="steel", parent=root)


# ---------------------------------------------------------------------------------------------
# Water Plant: filter columns and a clean-water sphere

def filter_column(name, x, y, r, h, root, z0=Z0):
    capsule(name, r, h, (x, y, z0), mat="shell", cap="shell_shade", root=root)
    for k in range(3):
        torus(f"{name}_ring{k}", r * 1.03, 0.009, (x, y, z0 + h * (0.25 + 0.22 * k)), mat=ACC, parent=root)
    box(f"{name}_sight", (0.012, r * 0.4, h * 0.3), (x - r, y, z0 + h * 0.55), mat="visor", bevel=0.003, parent=root)


def water_sphere(name, x, y, r, root, z0=Z0):
    for k in range(4):
        a = R(45) + 2 * math.pi * k / 4
        pipe(f"{name}_leg{k}", (x + math.cos(a) * r * 0.9, y + math.sin(a) * r * 0.9, z0), (x + math.cos(a) * r * 0.6, y + math.sin(a) * r * 0.6,
             z0 + r * 0.9), r=0.012, mat="steel", parent=root)
    sphere(f"{name}", r, (x, y, z0 + r * 1.2), mat="shell", parent=root)
    torus(f"{name}_belt", r * 1.01, 0.012, (x, y, z0 + r * 1.2), mat="visor", parent=root)


@building("water_plant", ("circle", 0.55))
def water_plant(root, lv):
    pr = (0, 0.43, 0.47, 0.51, 0.53)[lv]
    octa_pad("f_", pr, ACC, lv, root)
    # An open settling pool of clear water.
    px, py = (-0.06, -0.26) if lv <= 2 else (0.3, -0.3)
    pool_r = 0.11 + 0.01 * lv
    cyl("pool_rim", pool_r + 0.025, 0.05, (px, py, Z0 + 0.025), mat="shell", bevel=0.012, verts=40, parent=root)
    cyl("pool_water", pool_r, 0.012, (px, py, Z0 + 0.045), mat="visor", bevel=0.0, verts=40, parent=root)
    spin = empty("spin_skimmer", (px, py, Z0 + 0.06), parent=root)
    box("skimmer", (pool_r * 2, 0.02, 0.02), (px, py, Z0 + 0.065), mat=ACC, bevel=0.005, parent=spin)
    if lv <= 2:
        water_sphere("clean", 0.14, 0.08, 0.12 if lv == 1 else 0.13, root)
        for i in range(lv):
            filter_column(f"filter{i}", -0.18, 0.14 - 0.2 * i, 0.07, 0.3 + 0.04 * i, root)
            _flanged_pipe(f"to_clean{i}", (-0.12, 0.14 - 0.2 * i, Z0 + 0.14), (0.04, 0.08, Z0 + 0.14), root, r=0.012)
        _pump("pump", 0.24, -0.22, Z0, root)
        capsule("ice_bin", 0.06, 0.16, (-0.32, 0.0, Z0), mat="shell", cap=ACC, root=root)
        return
    # Levels 3 and 4: a big clean-water sphere in the middle with filter columns round it.
    water_sphere("clean", 0, 0, 0.15 if lv == 3 else 0.17, root)
    n = 3 if lv == 3 else 5
    for i in range(n):
        a = R(90) + 2 * math.pi * i / n
        x, y = math.cos(a) * 0.33, math.sin(a) * 0.33
        filter_column(f"filter{i}", x, y, 0.06, 0.32 + 0.04 * (lv - 3), root)
        _flanged_pipe(f"to_clean{i}", (x * 0.8, y * 0.8, Z0 + 0.18), (math.cos(a) * 0.14, math.sin(a) * 0.14, Z0 + 0.2), root, r=0.012)
    torus("walk", 0.24, 0.01, (0, 0, Z0 + 0.04), mat="shell_shade", parent=root)
    if lv == 4:
        # The final level: a reverse-osmosis rack of long pressure tubes on top of the sphere.
        for k in range(4):
            pipe(f"ro{k}", (-0.12, -0.06 + 0.04 * k, Z0 + 0.4), (0.12, -0.06 + 0.04 * k, Z0 + 0.4), r=0.018, mat="shell", parent=root)
            torus(f"ro_cap{k}", 0.018, 0.006, (0.12, -0.06 + 0.04 * k, Z0 + 0.4), mat=ACC, rot=(0, R(90), 0), parent=root)
        box("ro_frame", (0.28, 0.2, 0.02), (0, 0, Z0 + 0.38), mat="navy", bevel=0.005, parent=root)


def bullet_tank(name, x, y, r, length, root, face=0.0, z0=Z0):
    """A cryogenic tank lying on its side on two saddles: a white bullet with teal hoops and a frosty end cap."""
    c, s = math.cos(face), math.sin(face)
    cz = z0 + r + 0.05
    cyl(name, r, length, (x, y, cz), mat="shell", bevel=0.0, verts=32, rot=(0, R(90), face), parent=root)
    for sx in (-1, 1):
        sphere(f"{name}_end{sx}", r, (x + c * sx * length / 2, y + s * sx * length / 2, cz), mat="shell" if sx < 0 else "visor",
               scale=(1, 1, 1), parent=root)
        box(f"{name}_saddle{sx}", (0.04, r * 1.6, 0.06), (x + c * sx * length * 0.3, y + s * sx * length * 0.3, z0 + 0.03), mat="navy",
            bevel=0.01, rot=(0, 0, face), parent=root)
    for k in (-1, 0, 1):
        torus(f"{name}_hoop{k}", r * 1.02, 0.009, (x + c * k * length * 0.25, y + s * k * length * 0.25, cz), mat=ACC,
              rot=(0, R(90), face), parent=root)


# ---------------------------------------------------------------------------------------------
# Fuel Refinery: an electrolysis column and spherical cryogenic tanks of hydrogen and oxygen

@building("fuel_refinery", ("circle", 0.6))
def fuel_refinery(root, lv):
    pr = (0, 0.48, 0.52, 0.56, 0.58)[lv]
    octa_pad("f_", pr, ACC, lv, root)
    ch = (0, 0.4, 0.5, 0.6, 0.72)[lv]
    cx, cy = (-0.12, 0.1) if lv < 3 else (0.0, 0.0)
    capsule("column", 0.08, ch, (cx, cy, Z0), mat="shell", cap="navy", root=root)
    coil("column_coil", 0.095, Z0 + ch * 0.3, Z0 + ch * 0.6, 3 + lv, root, loc=(cx, cy), mat="steel")
    for k in range(2):
        torus(f"column_band{k}", 0.083, 0.01, (cx, cy, Z0 + ch * (0.15 + 0.6 * k)), mat=ACC, parent=root)
    n = (0, 1, 2, 3, 4)[lv]
    for i in range(n):
        if lv < 3:
            x, y = 0.18, 0.12 - 0.26 * i
        else:
            a = R(-30) + 2 * math.pi * i / n
            x, y = math.cos(a) * 0.36, math.sin(a) * 0.36
        bullet_tank(f"cryo{i}", x, y, 0.065, 0.26, root, face=math.atan2(y - cy, x - cx) + R(90))
        _flanged_pipe(f"line{i}", (x + (cx - x) * 0.4, y + (cy - y) * 0.4, Z0 + 0.12), (cx + (x - cx) * 0.25, cy + (y - cy) * 0.25, Z0 + 0.16), root,
                      r=0.012)
    if lv >= 2:
        # A flare stack.
        fx, fy = (-0.3, -0.24) if lv < 3 else (0.0, -0.0)
        if lv < 3:
            cyl("flare", 0.02, 0.5, (fx, fy, Z0 + 0.25), mat="shell_shade", bevel=0.005, verts=16, parent=root)
            torus("flare_tip", 0.024, 0.008, (fx, fy, Z0 + 0.5), mat=ACC, parent=root)
    if lv >= 3:
        torus("walk", 0.16, 0.012, (0, 0, Z0 + ch * 0.55), mat="shell_shade", parent=root)
    if lv == 4:
        # The final level: a liquefier crown on the column and a fuel loading arm.
        cyl("liquefier", 0.12, 0.08, (0, 0, Z0 + ch + 0.1), mat=ACC, bevel=0.02, verts=32, parent=root)
        kit.fins("liquefier_fin", (0, 0), 0.12, Z0 + ch + 0.07, Z0 + ch + 0.14, n=12, depth=0.025, mat="shell", parent=root)
        pipe("arm0", (0.3, -0.3, Z0), (0.32, -0.32, Z0 + 0.3), r=0.014, mat="shell", parent=root)
        pipe("arm1", (0.32, -0.32, Z0 + 0.3), (0.5, -0.4, Z0 + 0.2), r=0.012, mat=ACC, parent=root)


# ---------------------------------------------------------------------------------------------
# Titanium Refinery: rotary kilns on rollers, with a cyclone separator

def kiln(name, x, y, length, r, root, rot=0.0, z0=Z0):
    """A long kiln drum lying on its side on roller stands, with tyres round it."""
    c, s = math.cos(rot), math.sin(rot)
    cz = z0 + r + 0.06
    cyl(name, r, length, (x, y, cz), mat="shell", bevel=0.01, verts=32, rot=(0, R(90), rot), parent=root)
    for k in (-1, 0, 1):
        t = k * length * 0.35
        torus(f"{name}_tyre{k}", r * 1.04, 0.014, (x + c * t, y + s * t, cz), mat=ACC, rot=(0, R(90), rot), parent=root)
        box(f"{name}_stand{k}", (0.04, r * 1.4, 0.07), (x + c * t, y + s * t, z0 + 0.035), mat="navy", bevel=0.01, rot=(0, 0, rot), parent=root)
    for sx in (-1, 1):
        cyl(f"{name}_end{sx}", r * 0.8, 0.03, (x + c * sx * length / 2, y + s * sx * length / 2, cz), mat="shell_shade", bevel=0.008,
            verts=24, rot=(0, R(90), rot), parent=root)


def cyclone(name, x, y, r, h, root, z0=Z0):
    cyl(f"{name}_top", r, h * 0.5, (x, y, z0 + h * 0.75), mat="shell", bevel=0.01, verts=24, parent=root)
    cyl(f"{name}_cone", r, h * 0.45, (x, y, z0 + h * 0.275), mat="shell_shade", bevel=0.01, verts=24, parent=root, r2=r * 0.25)
    torus(f"{name}_band", r * 1.03, 0.01, (x, y, z0 + h * 0.8), mat=ACC, parent=root)
    for k in range(3):
        a = 2 * math.pi * k / 3
        pipe(f"{name}_leg{k}", (x + math.cos(a) * r, y + math.sin(a) * r, z0), (x + math.cos(a) * r, y + math.sin(a) * r, z0 + h * 0.5),
             r=0.008, mat="steel", parent=root)


@building("ti_refinery", ("circle", 0.6))
def ti_refinery(root, lv):
    pr = (0, 0.48, 0.52, 0.56, 0.58)[lv]
    octa_pad("f_", pr, ACC, lv, root)
    if lv <= 2:
        kiln("kiln", 0.0, 0.08, 0.5 if lv == 1 else 0.62, 0.08, root, rot=R(10))
        hopper("hopper", -0.24, 0.06, 0.06, Z0 + 0.28, root)
        if lv == 2:
            cyclone("cyclone", 0.26, -0.18, 0.06, 0.36, root)
            _flanged_pipe("duct", (0.26, 0.06, Z0 + 0.18), (0.26, -0.12, Z0 + 0.3), root, r=0.014)
        crate_stack("ingots", -0.2, -0.26, 2 + lv, root)
        return
    # Levels 3 and 4: two kilns side by side, cyclones at their hot ends, a chlorination tower.
    for k, y in enumerate((0.14, -0.14)):
        kiln(f"kiln{k}", -0.04, y, 0.56, 0.07, root)
        cyclone(f"cyclone{k}", 0.34, y, 0.055, 0.34, root)
    tower_h = 0.5 if lv == 3 else 0.66
    capsule("tower", 0.07, tower_h, (-0.38, 0.0, Z0), mat="shell", cap=ACC, root=root)
    window_band("tower_win", 0.07, Z0 + tower_h * 0.6, 4, root=root, centre=(-0.38, 0.0))
    if lv == 4:
        # The final level: a reactor sphere for the Kroll process, and a vacuum still.
        water_sphere("reactor", 0.0, 0.0, 0.08, root, z0=Z0 + 0.22)
        capsule("still", 0.05, 0.3, (0.0, -0.4, Z0), mat="shell", cap="steel", root=root)


# ---------------------------------------------------------------------------------------------
# Brine Extractor: a well head and shallow evaporation pans, lithium crystals in bins

def pan(name, x, y, w, d, root, rot=0.0, z0=Z0):
    box(f"{name}_rim", (w, d, 0.035), (x, y, z0 + 0.018), mat="shell", bevel=0.01, rot=(0, 0, rot), parent=root)
    box(f"{name}_brine", (w - 0.03, d - 0.03, 0.01), (x, y, z0 + 0.032), mat="visor", bevel=0.003, rot=(0, 0, rot), parent=root)
    box(f"{name}_salt", (w * 0.3, d * 0.3, 0.012), (x + 0.02, y, z0 + 0.036), mat="shell_shade", bevel=0.004, rot=(0, 0, rot + 0.4),
        parent=root)


@building("brine_well", ("circle", 0.55))
def brine_well(root, lv):
    pr = (0, 0.43, 0.47, 0.51, 0.53)[lv]
    octa_pad("f_", pr, ACC, lv, root)
    # The well head: a valve tree on a teal drum.
    wx, wy = (-0.16, 0.12) if lv < 3 else (0.0, 0.0)
    cyl("head", 0.08, 0.1, (wx, wy, Z0 + 0.05), mat=ACC, bevel=0.02, verts=32, parent=root)
    pipe("tree", (wx, wy, Z0 + 0.1), (wx, wy, Z0 + 0.3 + 0.05 * lv), r=0.02, mat="steel", parent=root)
    for k in range(2 + (lv >= 3)):
        z = Z0 + 0.16 + 0.07 * k
        torus(f"valve{k}", 0.035, 0.01, (wx, wy, z), mat=ACC, parent=root)
        pipe(f"valve_arm{k}", (wx - 0.06, wy, z), (wx + 0.06, wy, z), r=0.01, mat="shell_shade", parent=root)
    n = (0, 2, 4, 6, 8)[lv]
    if lv < 3:
        for i in range(n):
            pan(f"pan{i}", 0.12 + 0.17 * (i // 2), -0.1 + 0.2 * (i % 2) - 0.12, 0.15, 0.17, root)
    else:
        for i in range(n):
            a = 2 * math.pi * i / n
            pan(f"pan{i}", math.cos(a) * 0.32, math.sin(a) * 0.32, 0.14, 0.16, root, rot=a)
    # Lithium crystals collected in bins.
    for k in range(1 + lv // 2):
        a = R(240) + R(40) * k
        cyl(f"bin{k}", 0.05, 0.08, (math.cos(a) * pr * 0.7, math.sin(a) * pr * 0.7, Z0 + 0.04), mat="shell", bevel=0.01, verts=16, parent=root)
        kit.ico(f"crystals{k}", 0.04, (math.cos(a) * pr * 0.7, math.sin(a) * pr * 0.7, Z0 + 0.09), mat="shell_shade", subdiv=1, parent=root)
    if lv >= 3:
        _pump("pump", 0.0, -0.18, Z0, root)
    if lv == 4:
        # The final level: an evaporator tower on the well with a condenser ring.
        capsule("evaporator", 0.07, 0.5, (0, 0, Z0 + 0.1), mat="shell", cap=ACC, root=root)
        torus("condenser", 0.12, 0.016, (0, 0, Z0 + 0.48), mat="shell_shade", parent=root)
        kit.fins("evap_fin", (0, 0), 0.07, Z0 + 0.3, Z0 + 0.42, n=10, depth=0.02, mat="shell_shade", parent=root)


# ---------------------------------------------------------------------------------------------
# Sabatier Reactor (Mars): reactor vessels making methane, argon bottled off the air

def bottle_rack(name, x, y, n, root, rot=0.0, z0=Z0):
    c, s = math.cos(rot), math.sin(rot)
    box(f"{name}_frame", (0.04 * n + 0.02, 0.06, 0.02), (x, y, z0 + 0.01), mat="navy", bevel=0.005, rot=(0, 0, rot), parent=root)
    for k in range(n):
        t = (k - (n - 1) / 2) * 0.04
        capsule(f"{name}_b{k}", 0.016, 0.14, (x + c * t, y + s * t, z0 + 0.02), mat="shell", cap="acc_logi", root=root, verts=16)


@building("sabatier", ("circle", 0.6))
def sabatier(root, lv):
    pr = (0, 0.48, 0.52, 0.56, 0.58)[lv]
    octa_pad("f_", pr, ACC, lv, root)
    n = (0, 1, 2, 3, 3)[lv]
    vh = (0, 0.32, 0.36, 0.42, 0.5)[lv]
    for i in range(n):
        if lv < 3:
            x, y = -0.12 + 0.22 * i, 0.1
        else:
            a = R(90) + 2 * math.pi * i / 3
            x, y = math.cos(a) * 0.22, math.sin(a) * 0.22
        capsule(f"vessel{i}", 0.08, vh, (x, y, Z0), mat="shell", cap="shell_shade", root=root)
        coil(f"vessel_coil{i}", 0.09, Z0 + vh * 0.25, Z0 + vh * 0.5, 3, root, loc=(x, y), mat=ACC)
    water_sphere("methane", 0.2 if lv < 3 else 0.0, -0.2 if lv < 3 else 0.0, 0.09 if lv < 3 else 0.1, root)
    bottle_rack("argon", -0.22, -0.24, 3 + lv, root, rot=R(-20))
    if lv >= 2:
        intake = (0.3, 0.2) if lv < 3 else (-0.4, 0.22)
        cyl("intake", 0.05, 0.12, (intake[0], intake[1], Z0 + 0.06), mat="shell", bevel=0.01, verts=20, parent=root)
        kit.vent("intake_vent", (intake[0], intake[1] - 0.05, Z0 + 0.08), w=0.06, h=0.06, slats=3, facing="-y", mat="navy", parent=root)
    if lv >= 3:
        for i in range(3):
            a = R(90) + 2 * math.pi * i / 3
            _flanged_pipe(f"to_sphere{i}", (math.cos(a) * 0.15, math.sin(a) * 0.15, Z0 + 0.12), (math.cos(a) * 0.08, math.sin(a) * 0.08, Z0 + 0.16),
                          root, r=0.012)
    if lv == 4:
        # The final level: a heat-recovery loop round the vessels and a second argon rack.
        torus("loop", 0.3, 0.018, (0, 0, Z0 + vh * 0.8), mat=ACC, parent=root)
        bottle_rack("argon2", 0.3, -0.3, 5, root, rot=R(40))


# ---------------------------------------------------------------------------------------------
# Silicon Works (Mercury): a furnace lit by mirrors focusing sunlight, and a crystal puller

@building("silicon_works", ("circle", 0.6))
def silicon_works(root, lv):
    pr = (0, 0.48, 0.52, 0.56, 0.58)[lv]
    octa_pad("f_", pr, ACC, lv, root)
    fh = (0, 0.18, 0.22, 0.24, 0.28)[lv]
    cyl("furnace", 0.12, fh, (0, 0, Z0 + fh / 2), mat="shell", bevel=0.03, verts=40, parent=root)
    cyl("furnace_band", 0.125, 0.04, (0, 0, Z0 + 0.03), mat=ACC, bevel=0.01, verts=40, parent=root)
    cyl("window", 0.05, 0.02, (0, 0, Z0 + fh + 0.005), mat="lamp_soft", bevel=0.005, verts=24, parent=root)
    # Mirrors round it, tilted in to focus the Sun on the furnace's window.
    n = (0, 3, 5, 7, 9)[lv]
    for i in range(n):
        a = R(200) + 2 * math.pi * i / max(n, 3) if lv >= 3 else R(160) + R(55) * i
        d = 0.36 if lv < 4 else 0.42
        x, y = math.cos(a) * d, math.sin(a) * d
        pipe(f"m_post{i}", (x, y, Z0), (x, y, Z0 + 0.12), r=0.01, mat="steel", parent=root)
        kit.dish(f"mirror{i}", 0.07, 0.015, (x, y, Z0 + 0.14), mat="visor", rot=(R(50), 0, a + R(90)), parent=root)
    # The crystal puller: a tall thin column with a slowly bobbing seed rod.
    px, py = (0.18, -0.16) if lv < 3 else (0.0, 0.0)
    ph = (0, 0.36, 0.44, 0.5, 0.6)[lv]
    z_base = Z0 if lv < 3 else Z0 + fh
    capsule("puller", 0.045, ph, (px, py, z_base), mat="shell", cap="navy", root=root)
    window_band("puller_win", 0.045, z_base + ph * 0.5, 4, root=root, centre=(px, py))
    bob = empty("bob_seed", (px, py, z_base + ph), parent=root)
    pipe("seed", (px, py, z_base + ph), (px, py, z_base + ph + 0.1), r=0.006, mat="steel", parent=bob)
    if lv >= 2:
        crate_stack("wafers", -0.3, -0.22, 2 + lv, root)
    if lv == 4:
        # The final level: a second furnace ring and a cooling stack.
        torus("ring2", 0.18, 0.025, (0, 0, Z0 + fh * 0.6), mat=ACC, parent=root)
        chimney("stack", 0.3, 0.3, 0.035, 0.42, root)
