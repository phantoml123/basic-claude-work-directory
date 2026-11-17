"""New-style logistics buildings (blue): the Launch Pad and Landing Pad (with bays the game animates), the Drone Bay,
and the Power Transmitter and Receiver; and the cargo rocket that flies between pads.

A pad's bay is a square hatch over a dark shaft: an empty named bay_<k>_r<NN> marks the middle of the shaft at deck
height (NN is half the hatch's width in hundredths), and its two doors hang off empties door_<k>_a and door_<k>_b, which
the game slides apart (a towards -x, b towards +x) as a rocket rises out of the shaft or sinks into it."""
import math

import kit
from kit import box, cyl, sphere, dome, torus, pipe, empty, lamp
from futuristic import building, octa_pad, rect_pad, capsule, coil, window_band, hatch, struts, R, _flanged_pipe, _inverter
from fut_extract import lattice

Z0 = 0.105
ACC = "acc_logi"
SINGLES4 = {}


def single(name):
    """Register a one-off model (no levels) that isn't a building: the rocket."""
    def wrap(fn):
        SINGLES4[name] = fn
        return fn
    return wrap


# ---------------------------------------------------------------------------------------------
# Pad bays

def bay(k, x, y, half, root, z0=Z0):
    """A hatch over a rocket shaft: a raised blue frame, a dark shaft, and two sliding doors with stripes."""
    rim = 0.05
    # The frame round the hatch, and the dark shaft inside it.
    for sx in (-1, 1):
        box(f"bay{k}_frame_x{sx}", (rim, 2 * half + 2 * rim, 0.05), (x + sx * (half + rim / 2), y, z0 + 0.025), mat=ACC, bevel=0.015,
            parent=root)
        box(f"bay{k}_frame_y{sx}", (2 * half, rim, 0.05), (x, y + sx * (half + rim / 2), z0 + 0.025), mat=ACC, bevel=0.015, parent=root)
    box(f"bay{k}_shaft", (2 * half, 2 * half, 0.01), (x, y, z0 + 0.012), mat="navy", bevel=0.0, parent=root)
    for i in range(4):
        sx, sy = (-1, -1, 1, 1)[i], (-1, 1, -1, 1)[i]
        lamp(f"bay{k}_light{i}", (x + sx * (half + rim / 2), y + sy * (half + rim / 2), z0 + 0.055), mat="lamp_soft", r=0.012, parent=root)
    empty(f"bay_{k}_r{int(round(half * 100)):02d}", (x, y, z0 + 0.02), parent=root)
    # The doors: each half of the hatch, a white slab with a blue stripe and a seam, sliding sideways.
    for side, sx in (("a", -1), ("b", 1)):
        piv = empty(f"door_{k}_{side}", (x + sx * half / 2, y, z0 + 0.045), parent=root)
        box(f"bay{k}_door_{side}", (half - 0.006, 2 * half - 0.01, 0.026), (x + sx * half / 2, y, z0 + 0.045), mat="shell", bevel=0.008,
            parent=piv)
        box(f"bay{k}_stripe_{side}", (0.03, 2 * half * 0.8, 0.028), (x + sx * half * 0.2, y, z0 + 0.046), mat=ACC, bevel=0.004, parent=piv)
        for j in range(2):
            box(f"bay{k}_rib_{side}{j}", (half * 0.6, 0.012, 0.03), (x + sx * half * 0.55, y + (j - 0.5) * half * 0.9, z0 + 0.047),
                mat="shell_shade", bevel=0.003, parent=piv)


def fuel_spheres(name, x, y, n, root, r=0.07, z0=Z0, rot=0.0):
    """Spherical fuel tanks on short legs, side by side."""
    c, s = math.cos(rot), math.sin(rot)
    for i in range(n):
        t = (i - (n - 1) / 2) * (2 * r + 0.04)
        cx, cy = x + c * t, y + s * t
        for k in range(3):
            a = 2 * math.pi * k / 3
            pipe(f"{name}{i}_leg{k}", (cx + math.cos(a) * r * 0.8, cy + math.sin(a) * r * 0.8, z0), (cx + math.cos(a) * r * 0.5,
                 cy + math.sin(a) * r * 0.5, z0 + r * 0.8), r=0.008, mat="steel", parent=root)
        sphere(f"{name}{i}", r, (cx, cy, z0 + r * 1.15), mat="shell", parent=root)
        torus(f"{name}{i}_belt", r * 1.01, 0.008, (cx, cy, z0 + r * 1.15), mat=ACC, parent=root)


def control_room(name, x, y, root, face=0.0, z0=Z0, w=0.2, h=0.12):
    """A little control room: a white box with a band of dark windows and an aerial."""
    box(name, (w, w * 0.7, h), (x, y, z0 + h / 2), mat="shell", bevel=0.035, rot=(0, 0, face), parent=root)
    box(f"{name}_band", (w + 0.004, w * 0.7 + 0.004, 0.025), (x, y, z0 + 0.02), mat=ACC, bevel=0.01, rot=(0, 0, face), parent=root)
    box(f"{name}_win", (w * 0.8, w * 0.7 + 0.008, 0.03), (x, y, z0 + h * 0.68), mat="glass_dark", bevel=0.008, rot=(0, 0, face), parent=root)
    pipe(f"{name}_aerial", (x, y, z0 + h), (x, y, z0 + h + 0.12), r=0.006, mat="steel", parent=root)
    sphere(f"{name}_aerial_tip", 0.012, (x, y, z0 + h + 0.12), mat=ACC, parent=root)


# ---------------------------------------------------------------------------------------------
# Launch Pad: one bay for each rocket it can have out at once, a gantry tower, fuel tanks

@building("launch_pad", ("circle", 0.95))
def launch_pad(root, lv):
    pr = (0, 0.84, 0.88, 0.91, 0.93)[lv]
    octa_pad("f_", pr, ACC, lv, root, sides=12)
    half = (0, 0.17, 0.15, 0.13, 0.12)[lv]
    spots = {
        1: [(0.05, 0.05)],
        2: [(-0.2, 0.12), (0.22, 0.12)],
        3: [(-0.24, 0.14), (0.24, 0.14), (0.0, -0.28)],
        4: [(-0.3, 0.3), (0.3, 0.3), (-0.3, -0.3), (0.3, -0.3)],
    }[lv]
    for k, (x, y) in enumerate(spots):
        bay(k, x, y, half, root)
    if lv <= 3:
        # A service gantry beside the bays, with an arm reaching over the first.
        gx, gy = (-0.36, -0.22) if lv == 1 else (-0.46, -0.2) if lv == 2 else (-0.52, -0.3)
        th = 0.7 + 0.08 * lv
        lattice("gantry", 0.07, Z0, Z0 + th, root, braces=4 + lv, tip=ACC)
        for o in [o for o in root.children if o.name.startswith("gantry")]:
            o.location = (o.location[0] + gx, o.location[1] + gy, o.location[2])
        bx, by = spots[0]
        pipe("gantry_arm", (gx, gy, Z0 + th * 0.75), (bx - half * 0.3, by - half * 0.3, Z0 + th * 0.75), r=0.014, mat=ACC, parent=root)
        pipe("gantry_hose", (bx - half * 0.3, by - half * 0.3, Z0 + th * 0.75), (bx - half * 0.3, by - half * 0.3, Z0 + th * 0.45), r=0.008,
             mat="navy", parent=root)
    # Fuel tanks, and a control room from level 2.
    if lv < 4:
        fuel_spheres("fuel", pr * 0.45, -pr * 0.62, min(lv + 1, 3), root, rot=R(-20), r=0.06)
    if lv >= 2 and lv < 4:
        control_room("control", -pr * 0.1 if lv == 2 else pr * 0.52, -pr * 0.58 if lv == 2 else -pr * 0.2, root, face=R(10))
    if lv == 4:
        # The final level: a control tower in the middle with a turning radar, and fuel tanks at the rim.
        capsule("tower", 0.09, 0.62, (0, 0, Z0), mat="shell", cap="glass_dark", root=root)
        torus("tower_band", 0.092, 0.014, (0, 0, Z0 + 0.2), mat=ACC, parent=root)
        window_band("tower_win", 0.09, Z0 + 0.42, 6, root=root)
        spin = empty("spin_radar", (0, 0, Z0 + 0.68), parent=root)
        box("radar", (0.22, 0.03, 0.06), (0, 0, Z0 + 0.72), mat=ACC, bevel=0.01, rot=(R(15), 0, 0), parent=spin)
        pipe("radar_mast", (0, 0, Z0 + 0.62), (0, 0, Z0 + 0.7), r=0.012, mat="steel", parent=root)
        for k, a in enumerate((R(0), R(90), R(180), R(270))):
            fuel_spheres(f"fuel{k}", math.cos(a) * pr * 0.72, math.sin(a) * pr * 0.72, 1, root, r=0.06)


# ---------------------------------------------------------------------------------------------
# Landing Pad: one big bay in a landing circle, with approach lights and a cargo bay

@building("landing_pad", ("circle", 0.8), levels=1)
def landing_pad(root, lv):
    pr = 0.76
    octa_pad("f_", pr, ACC, 3, root, sides=12)
    # The landing circle: a broad blue ring and stripes pointing in.
    torus("target", 0.4, 0.02, (0, 0, Z0 + 0.012), mat=ACC, parent=root)
    for k in range(8):
        a = 2 * math.pi * k / 8 + R(22.5)
        box(f"stripe{k}", (0.1, 0.03, 0.008), (math.cos(a) * 0.5, math.sin(a) * 0.5, Z0 + 0.006), mat=ACC if k % 2 else "shell_shade",
            bevel=0.003, rot=(0, 0, a), parent=root)
    bay(0, 0.0, 0.0, 0.2, root)
    # Approach lights on short posts round the rim.
    for k in range(6):
        a = 2 * math.pi * k / 6
        x, y = math.cos(a) * pr * 0.86, math.sin(a) * pr * 0.86
        pipe(f"post{k}", (x, y, Z0), (x, y, Z0 + 0.08), r=0.012, mat="shell", parent=root)
        lamp(f"post_lamp{k}", (x, y, Z0 + 0.09), mat="lamp_soft", r=0.016, parent=root)
    # A cargo bay where what's unloaded goes, and a little control room.
    box("cargo", (0.22, 0.16, 0.12), (0.38, -0.42, Z0 + 0.06), mat="shell", bevel=0.035, rot=(0, 0, R(40)), parent=root)
    box("cargo_door", (0.12, 0.012, 0.08), (0.33, -0.48, Z0 + 0.05), mat=ACC, bevel=0.008, rot=(0, 0, R(40)), parent=root)
    control_room("control", -0.4, -0.4, root, face=R(-40), w=0.16, h=0.1)


# ---------------------------------------------------------------------------------------------
# The cargo rocket: its origin is the bottom of its legs; an empty named plume holds its exhaust (the game hides it
# when the engine's off).

@single("rocket")
def rocket(root):
    r = 0.075
    h = 0.5
    z = 0.06
    cyl("body", r, h, (0, 0, z + h / 2), mat="shell", bevel=0.01, verts=40, parent=root)
    cyl("nose", r, 0.2, (0, 0, z + h + 0.1), mat="shell", bevel=0.0, verts=40, parent=root, r2=0.0)
    sphere("nose_tip", 0.012, (0, 0, z + h + 0.2), mat=ACC, parent=root)
    for k, zz in enumerate((0.12, 0.42)):
        torus(f"band{k}", r * 1.01, 0.012, (0, 0, z + h * zz), mat=ACC, parent=root)
    box("window", (0.04, 0.012, 0.03), (0, -r, z + h * 0.8), mat="glass_dark", bevel=0.006, parent=root)
    cyl("bell", r * 0.6, 0.07, (0, 0, z - 0.02), mat="navy", bevel=0.005, verts=24, parent=root, r2=r * 0.85)
    for k in range(4):
        a = R(45) + 2 * math.pi * k / 4
        box(f"fin{k}", (0.09, 0.012, 0.13), (math.cos(a) * (r + 0.035), math.sin(a) * (r + 0.035), z + 0.08), mat=ACC, bevel=0.005,
            rot=(0, 0, a), parent=root)
        pipe(f"leg{k}", (math.cos(a + R(45)) * r * 0.9, math.sin(a + R(45)) * r * 0.9, z + 0.06),
             (math.cos(a + R(45)) * (r + 0.06), math.sin(a + R(45)) * (r + 0.06), 0.0), r=0.007, mat="steel", parent=root)
    plume = empty("plume", (0, 0, z - 0.05), parent=root)
    cyl("plume_core", r * 0.5, 0.22, (0, 0, z - 0.16), mat="acc_extract", bevel=0.0, verts=20, parent=plume, r2=0.005)
    for k, (dz, s) in enumerate(((-0.12, 1.0), (-0.24, 1.25), (-0.36, 1.4))):
        sphere(f"plume_puff{k}", r * s, (0.01 * k, 0.0, z + dz), mat="shell_shade", parent=plume, segments=16)


# ---------------------------------------------------------------------------------------------
# Drone Bay: a hangar with landing spots for the maintenance drones and charging posts

def landing_spot(name, x, y, root, r=0.11, z0=Z0):
    cyl(name, r, 0.02, (x, y, z0 + 0.01), mat="shell_shade", bevel=0.006, verts=32, parent=root)
    torus(f"{name}_ring", r * 0.8, 0.008, (x, y, z0 + 0.022), mat=ACC, parent=root)
    box(f"{name}_h1", (0.012, r * 0.8, 0.006), (x - r * 0.25, y, z0 + 0.022), mat=ACC, bevel=0.0, parent=root)
    box(f"{name}_h2", (0.012, r * 0.8, 0.006), (x + r * 0.25, y, z0 + 0.022), mat=ACC, bevel=0.0, parent=root)
    box(f"{name}_h3", (r * 0.5, 0.012, 0.006), (x, y, z0 + 0.022), mat=ACC, bevel=0.0, parent=root)
    pipe(f"{name}_charger", (x + r * 1.05, y + r * 0.6, z0), (x + r * 1.05, y + r * 0.6, z0 + 0.1), r=0.01, mat="shell", parent=root)
    lamp(f"{name}_charger_lamp", (x + r * 1.05, y + r * 0.6, z0 + 0.105), mat="lamp_soft", r=0.01, parent=root)


def hangar(name, x, y, length, r, root, z0=Z0):
    """A half-round hangar lying along x, open at the front (-y) with a dark door, ribs over its roof."""
    cyl(f"{name}_shell", r, length, (x, y, z0), mat="shell", bevel=0.01, verts=40, rot=(0, R(90), 0), parent=root)
    for k in range(int(length / 0.12) + 1):
        t = -length / 2 + k * length / max(1, int(length / 0.12))
        torus(f"{name}_rib{k}", r * 1.01, 0.01, (x + t, y, z0), mat=ACC if k % 2 == 0 else "shell_shade", rot=(0, R(90), 0), parent=root)


@building("drone_bay", ("rect", 1.4, 0.8))
def drone_bay(root, lv):
    rect_pad("f_", 1.36, 0.76, ACC, lv, root)
    hl = (0, 0.5, 0.56, 0.62, 0.62)[lv]
    hr = (0, 0.18, 0.2, 0.22, 0.22)[lv]
    hangar("hangar", -0.3, 0.08, hl, hr, root)
    # The door faces the landing spots: a dark arch on the hangar's end.
    cyl("hangar_mouth", hr * 0.8, 0.02, (-0.3 + hl / 2 + 0.005, 0.08, Z0), mat="navy", bevel=0.0, verts=40, rot=(0, R(90), 0), parent=root)
    n = (0, 2, 3, 4, 4)[lv]
    spots = [(0.24, 0.16), (0.48, 0.16), (0.24, -0.18), (0.48, -0.18)][:n]
    for k, (x, y) in enumerate(spots):
        landing_spot(f"spot{k}", x, y, root)
    if lv >= 3:
        control_room("control", -0.32, -0.26, root, w=0.18, h=0.12)
        spin = empty("spin_dish", (-0.32, -0.26, Z0 + 0.2), parent=root)
        kit.dish("dish", 0.05, 0.02, (-0.32, -0.26, Z0 + 0.22), mat="shell", rot=(R(40), 0, 0), parent=spin)
    if lv == 4:
        # The final level: a second hangar on the roof of the first and a parts store.
        hangar("hangar2", -0.3, 0.08, 0.36, 0.11, root, z0=Z0 + hr * 0.95)
        box("parts", (0.14, 0.1, 0.1), (0.04, -0.26, Z0 + 0.05), mat=ACC, bevel=0.025, parent=root)


# ---------------------------------------------------------------------------------------------
# Power Transmitter: a big beam dish on a turret, over capacitor banks; Power Receiver: a field of rectenna panels

@building("transmitter", ("rect", 1.4, 0.8))
def transmitter(root, lv):
    rect_pad("f_", 1.36, 0.76, ACC, lv, root)
    dr = (0, 0.24, 0.28, 0.3, 0.32)[lv]
    tz = (0, 0.24, 0.3, 0.34, 0.38)[lv]
    dx = 0.18 if lv < 4 else 0.3
    # The turret and its dish, aimed up at the sky.
    cyl("turret_base", 0.14, 0.08, (dx, 0, Z0 + 0.04), mat=ACC, bevel=0.025, verts=40, parent=root)
    cyl("turret", 0.09, tz - 0.08, (dx, 0, Z0 + 0.08 + (tz - 0.08) / 2), mat="shell", bevel=0.02, verts=32, parent=root)
    spin = empty("spin_dish", (dx, 0, Z0 + tz), parent=root)
    kit.dish("dish", dr, 0.12, (dx, 0, Z0 + tz + 0.06), mat="shell", rot=(R(30), 0, 0), parent=spin)
    torus("dish_rim", dr, 0.016, (dx, -0.03, Z0 + tz + 0.12), mat=ACC, rot=(R(30), 0, 0), parent=spin)
    coil("emitter", 0.035, Z0 + tz + 0.06, Z0 + tz + 0.26, 4, spin, loc=(dx, -0.06), mat="steel", t=0.008)
    # Capacitor banks: rows of upright cans.
    n = (0, 3, 4, 6, 8)[lv]
    for k in range(n):
        x = -0.55 + (k % 4) * 0.11
        y = -0.18 + (k // 4) * 0.36
        capsule(f"cap{k}", 0.04, 0.16, (x, y, Z0), mat="shell", cap=ACC, root=root, verts=24)
    _inverter("switch", -0.45, 0.2 if lv < 3 else 0.0, Z0, root, w=0.16)
    if lv >= 3:
        struts("brace", 3, 0.22, 0.09, Z0, Z0 + tz * 0.7, root, joint=ACC)
        for o in [o for o in root.children if o.name.startswith("brace")]:
            o.location = (o.location[0] + dx, o.location[1], o.location[2])
    if lv == 4:
        # The final level: a second, smaller dish on its own turret.
        cyl("turret2", 0.06, 0.2, (-0.12, 0.2, Z0 + 0.1), mat="shell", bevel=0.015, verts=24, parent=root)
        spin2 = empty("spin_dish2", (-0.12, 0.2, Z0 + 0.2), parent=root)
        kit.dish("dish2", 0.15, 0.07, (-0.12, 0.2, Z0 + 0.24), mat="shell", rot=(R(30), 0, R(180)), parent=spin2)


def rectenna(name, x, y, w, h, root, z0=Z0, tilt=R(35)):
    """A rectenna panel: a dark mesh in a white frame on two legs, tilted up to the sky."""
    zc = z0 + 0.06 + h * 0.5 * math.sin(tilt)
    box(f"{name}_mesh", (w, h, 0.012), (x, y, zc), mat="glass_dark", bevel=0.003, rot=(tilt, 0, 0), parent=root)
    box(f"{name}_frame", (w + 0.02, h + 0.02, 0.008), (x, y, zc - 0.006), mat="shell", bevel=0.003, rot=(tilt, 0, 0), parent=root)
    for k in range(3):
        box(f"{name}_dipole{k}", (w * 0.9, 0.006, 0.006), (x, y + (k - 1) * h * 0.3 * math.cos(tilt), zc + (k - 1) * h * 0.3 * math.sin(tilt) + 0.008),
            mat="steel", bevel=0.0, rot=(tilt, 0, 0), parent=root)
    for sx in (-1, 1):
        pipe(f"{name}_leg{sx}", (x + sx * w * 0.35, y, z0), (x + sx * w * 0.35, y, zc), r=0.008, mat="steel", parent=root)


@building("receiver", ("rect", 1.4, 0.8))
def receiver(root, lv):
    rect_pad("f_", 1.36, 0.76, ACC, lv, root)
    cols = (0, 2, 3, 4, 4)[lv]
    rows = 2
    for i in range(cols):
        for j in range(rows):
            x = -0.5 + i * 0.24 + (0.12 if lv == 1 else 0.0)
            y = -0.17 + j * 0.3
            rectenna(f"panel{i}_{j}", x, y, 0.2, 0.2, root)
    # The converter hut, cabled to the panels.
    hx = 0.48
    box("converter", (0.18, 0.2, 0.14), (hx, 0.0, Z0 + 0.07), mat="shell", bevel=0.035, parent=root)
    box("converter_band", (0.184, 0.204, 0.03), (hx, 0.0, Z0 + 0.025), mat=ACC, bevel=0.01, parent=root)
    kit.vent("converter_vent", (hx, -0.101, Z0 + 0.08), w=0.1, h=0.06, slats=4, facing="-y", mat="navy", parent=root)
    pipe("trunk", (hx - 0.09, 0.0, Z0 + 0.03), (-0.5, 0.0, Z0 + 0.03), r=0.012, mat="navy", parent=root)
    if lv >= 3:
        coil("converter_coil", 0.04, Z0 + 0.14, Z0 + 0.3, 4, root, loc=(hx, 0.05))
    if lv == 4:
        # The final level: a collector dish over the converter.
        spin = empty("spin_dish", (hx, -0.05, Z0 + 0.32), parent=root)
        kit.dish("dish", 0.12, 0.05, (hx, -0.05, Z0 + 0.34), mat="shell", rot=(R(25), 0, 0), parent=spin)
