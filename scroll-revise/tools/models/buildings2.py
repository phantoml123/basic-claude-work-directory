"""More buildings and the three small models (drone, meteor, payload). Same conventions as buildings.py:
each builder takes (root, tier) and builds around the origin, standing on a w x h tile footprint."""
import math

import kit

from kit import (box, cyl, sphere, dome, torus, pipe, empty, legs, window_strip, dish, ico, rivets, vent, fins,
                 rail, ladder, lamp, cable, barrel, crate, rocks, hazard, label, seam, detailed_pad, detailed_rect_pad)

R = math.radians

# Footprints (tiles along x, tiles along y). Anything not listed is 1 x 1.
FOOTPRINTS = {
    "drone_bay": (2, 1), "observatory": (2, 2), "fusion": (2, 2), "mass_driver": (3, 1), "concentrator": (2, 2),
    "launch_pad": (2, 2), "transmitter": (2, 1), "receiver": (2, 1), "radiator": (2, 1), "flux_tap": (2, 2),
    "helios": (3, 2), "data_core": (2, 2), "shipyard": (3, 2), "ring_station": (3, 2), "repair_hub": (2, 1),
    "sky_foundry": (3, 2),
}

MORE = {}
SINGLES = {}


def building(fn):
    MORE[fn.__name__] = fn
    return fn


def single(fn):
    SINGLES[fn.__name__] = fn
    return fn


# ---------------------------------------------------------------------------------------------
# Shared helpers

def vault(name, x0, x1, y, zbase, ry, rz, mat="hull", parent=None, bevel=0.02):
    """A barrel-vault (half-pipe) lying along X from x0 to x1: ry wide, rz tall, base at zbase."""
    o = cyl(name, ry, x1 - x0, ((x0 + x1) / 2, y, zbase), mat=mat, bevel=bevel, verts=40, rot=(0, R(90), 0), parent=parent)
    o.scale = (rz / ry, 1, 1)
    return o


def quad(parent, cx, cy, cz, s=1.0, animate=False, name="q", yaw=0.0):
    """A cargo quadcopter, 0.3 across at s=1, facing +X. With animate=True each rotor gets its own
    spin_ empty (named spin_rotor0..3 under the root)."""
    def P(x, y, z):
        c, sn = math.cos(yaw), math.sin(yaw)
        return (cx + (x * c - y * sn) * s, cy + (x * sn + y * c) * s, cz + z * s)
    box(f"{name}_body", (0.13 * s, 0.1 * s, 0.05 * s), P(0, 0, 0.05), mat="hull", bevel=0.02 * s, rot=(0, 0, yaw), parent=parent)
    box(f"{name}_stripe", (0.135 * s, 0.103 * s, 0.012 * s), P(0, 0, 0.05), mat="bits", bevel=0.004, rot=(0, 0, yaw), parent=parent)
    box(f"{name}_pod", (0.1 * s, 0.075 * s, 0.05 * s), P(0.0, 0, 0.0), mat="hull_warm", bevel=0.018 * s, rot=(0, 0, yaw), parent=parent)
    box(f"{name}_podband", (0.025 * s, 0.078 * s, 0.052 * s), P(0.0, 0, 0.0), mat="orange", bevel=0.004, rot=(0, 0, yaw), parent=parent)
    sphere(f"{name}_eye", 0.018 * s, P(0.065, 0, 0.05), mat="glow_bits", segments=10, parent=parent)
    for k in range(4):
        sx, sy = (1 if k in (0, 1) else -1), (1 if k in (0, 3) else -1)
        rx, ry = sx * 0.1, sy * 0.1
        pipe(f"{name}_arm{k}", P(sx * 0.03, sy * 0.03, 0.06), P(rx, ry, 0.075), r=0.008 * s, mat="panel", parent=parent)
        cyl(f"{name}_motor{k}", 0.019 * s, 0.03 * s, P(rx, ry, 0.075), mat="dark", bevel=0.004, verts=12, parent=parent)
        torus(f"{name}_guard{k}", 0.07 * s, 0.005 * s, P(rx, ry, 0.095), mat="hull", parent=parent)
        if animate:
            sp = empty(f"spin_rotor{k}", P(rx, ry, 0.1), parent=parent)
            blade_parent = sp
        else:
            blade_parent = parent
        for b in range(2):
            box(f"{name}_blade{k}{b}", (0.125 * s, 0.014 * s, 0.004 * s), P(rx, ry, 0.1), mat="bits" if b == 0 else "hull",
                bevel=0.001, rot=(0, 0, yaw + R(90 * b + 20 * k)), parent=blade_parent)
        cyl(f"{name}_hub{k}", 0.008 * s, 0.012 * s, P(rx, ry, 0.103), mat="dark", bevel=0.002, verts=8, parent=blade_parent)
    for sy in (-1, 1):
        pipe(f"{name}_skid{sy}", P(-0.05, sy * 0.05, -0.02), P(0.05, sy * 0.05, -0.02), r=0.006 * s, mat="dark", parent=parent)


def landing_pad(name, x, y, z, r=0.17, parent=None, glow="glow_bits", h_size=0.2):
    cyl(f"{name}_disc", r, 0.02, (x, y, z + 0.01), mat="dark", bevel=0.006, verts=32, parent=parent)
    torus(f"{name}_ring", r * 0.92, 0.008, (x, y, z + 0.022), mat=glow, parent=parent)
    label(f"{name}_H", "H", (x, y, z + 0.022), size=h_size * r / 0.17 * 0.9, rot=(0, 0, 0), mat="hull", parent=parent)
    # charging arm: post at the edge, arm over the pad with a glowing contact
    px, py = x + r * 0.95, y + r * 0.55
    cyl(f"{name}_post", 0.012, 0.1, (px, py, z + 0.07), mat="metal", bevel=0.003, verts=10, parent=parent)
    pipe(f"{name}_arm", (px, py, z + 0.12), (x + r * 0.45, y + r * 0.3, z + 0.1), r=0.009, mat="panel", parent=parent)
    sphere(f"{name}_tip", 0.014, (x + r * 0.42, y + r * 0.28, z + 0.095), mat=glow, segments=8, parent=parent)


@building
def drone_bay(root, t):
    """Hangar for cargo drones: low arched hangar with roll-up doors, and a roof deck with landing
    pads and charging arms. More pads and a control mast at higher tiers."""
    detailed_rect_pad(2, 1, parent=root)
    zb = 0.07
    # Hangar: body + vault, left side.
    x0, x1 = -0.93, 0.08
    box("hangar", (x1 - x0, 0.78, 0.17), ((x0 + x1) / 2, 0, zb + 0.085), mat="hull_warm", bevel=0.04, parent=root)
    vault("vault", x0 + 0.01, x1 - 0.01, 0, zb + 0.17, 0.39, 0.22, mat="hull", parent=root)
    for k in range(5):
        v = vault(f"rib{k}", x0 + 0.1 + k * 0.2, x0 + 0.12 + k * 0.2, 0, zb + 0.17, 0.397, 0.227, mat="panel", parent=root, bevel=0.004)
    vault("roof_stripe", x0 + 0.02, x1 - 0.02, 0, zb + 0.17, 0.392, 0.225, mat="bits", parent=root, bevel=0.002).scale = (0.58, 0.18, 1)
    # Roll-up doors on the front (-y) wall.
    for k in range(2):
        dx = x0 + 0.27 + k * 0.45
        box(f"door{k}", (0.34, 0.03, 0.15), (dx, -0.385, zb + 0.09), mat="panel", bevel=0.01, parent=root)
        for s in range(5):
            seam(f"door{k}_slat{s}", (0.33, 0.006, 0.004), (dx, -0.403, zb + 0.04 + s * 0.028), parent=root)
        box(f"door{k}_frame", (0.37, 0.02, 0.01), (dx, -0.392, zb + 0.172), mat="dark", bevel=0.003, parent=root)
        box(f"door{k}_glow", (0.3, 0.01, 0.014), (dx, -0.404, zb + 0.186), mat="glow_bits", bevel=0.003, parent=root)
        lamp(f"door{k}_lamp", (dx + 0.2, -0.40, zb + 0.14), mat="glow_bits", r=0.012, parent=root)
    vent("hangar_vent", (x0 + 0.5, 0.0, zb + 0.4), w=0.1, h=0.05, facing="-y", parent=root)
    for k in range(3):
        cyl(f"roof_fan{k}", 0.028, 0.02, (x0 + 0.2 + k * 0.28, 0.1, zb + 0.415 + (0.02 if k == 1 else 0)), mat="dark", bevel=0.004, verts=12, parent=root)
    label("hangar_label", "DRONES", (x0 + 0.5, -0.4, zb + 0.145), size=0.04, parent=root).location.y = -0.43
    # Roof deck on the right.
    dx0, dx1 = 0.12, 0.95
    dh = 0.2
    box("deck", (dx1 - dx0, 0.84, dh), ((dx0 + dx1) / 2, 0, zb + dh / 2), mat="hull", bevel=0.04, parent=root)
    box("deck_top", (dx1 - dx0 - 0.04, 0.8, 0.02), ((dx0 + dx1) / 2, 0, zb + dh), mat="panel", bevel=0.008, parent=root)
    hazard("deck_haz", dx0 + 0.06, dx1 - 0.06, -0.425, zb + dh - 0.04, n=10, h=0.03, d=0.004, parent=root)
    for i in range(3):
        window_strip(f"deck_win{i}", 0.12, (dx0 + 0.18 + i * 0.22, -0.422, zb + dh * 0.5), height=0.04, mat="glow_bits", parent=root)
    cx = (dx0 + dx1) / 2
    pads = {1: [(cx - 0.2, -0.2), (cx + 0.2, 0.2)],
            2: [(cx - 0.2, -0.2), (cx + 0.2, 0.2), (cx - 0.2, 0.2)],
            3: [(cx - 0.2, -0.2), (cx + 0.2, 0.2), (cx - 0.2, 0.2), (cx + 0.2, -0.2)]}[t]
    for i, (px, py) in enumerate(pads):
        landing_pad(f"pad{i}", px, py, zb + dh + 0.01, parent=root)
    quad(root, pads[0][0], pads[0][1], zb + dh + 0.03, 0.8, name="parked0", yaw=R(20))
    if t >= 3:
        quad(root, pads[1][0], pads[1][1], zb + dh + 0.03, 0.8, name="parked1", yaw=R(-30))
    if t >= 2:  # a second storey: extra cargo containers on the hangar roof
        crate("cargo0", (x0 + 0.78, 0.0, zb + 0.4), s=0.1, mat="orange", parent=root)
        crate("cargo1", (x0 + 0.78, 0.12, zb + 0.4), s=0.08, parent=root)
    if t >= 3:  # control mast
        mx, my = x0 + 0.12, -0.0
        cyl("mast_base", 0.05, 0.06, (mx, my, zb + 0.42), mat="dark", bevel=0.01, parent=root)
        cyl("mast", 0.025, 0.3, (mx, my, zb + 0.6), mat="hull", bevel=0.008, parent=root)
        box("mast_cab", (0.12, 0.12, 0.07), (mx, my, zb + 0.78), mat="hull_warm", bevel=0.02, parent=root)
        box("mast_glass", (0.125, 0.125, 0.035), (mx, my, zb + 0.78), mat="glow_bits", bevel=0.008, parent=root)
        sp = empty("spin_radar", (mx, my, zb + 0.84), parent=root)
        box("radar", (0.14, 0.012, 0.035), (mx, my, zb + 0.86), mat="metal", bevel=0.004, parent=sp)
        pipe("radar_stem", (mx, my, zb + 0.82), (mx, my, zb + 0.86), r=0.006, parent=sp)
        lamp("mast_lamp", (mx, my, zb + 0.9), mat="glow_bits", r=0.014, parent=root)
        for k in range(4):
            a = R(90 * k + 45)
            pipe(f"mast_guy{k}", (mx, my, zb + 0.74), (mx + math.cos(a) * 0.13, my + math.sin(a) * 0.13, zb + 0.42), r=0.004, mat="dark", parent=root)
    rocks("db_rocks", [(0.0, 0.43, 0.015)], parent=root)


@single
def drone(root):
    quad(root, 0, 0, 0.02, 1.0, animate=True, name="drone")


def on_wall(name, cx, cy, r, a, z, size, mat, parent, push=0.0, bevel=0.005):
    """A flat plate stuck on a cylinder's side at angle a (size = depth, width, height)."""
    rr = r + push
    return box(name, size, (cx + math.cos(a) * rr, cy + math.sin(a) * rr, z), mat=mat, bevel=bevel, rot=(0, 0, a), parent=parent)


def warning_sign(name, x, y, z, a, parent, s=0.05):
    """A yellow warning triangle (a rotated box) with a dark '!' on a wall facing angle a."""
    box(f"{name}_plate", (0.008, s, s), (x, y, z), mat="yellow", bevel=0.004, rot=(R(45), 0, a), parent=parent)
    dx, dy = math.cos(a) * 0.006, math.sin(a) * 0.006
    box(f"{name}_bang", (0.008, 0.007, s * 0.45), (x + dx, y + dy, z + 0.002), mat="dark", bevel=0.001, rot=(0, 0, a), parent=parent)
    box(f"{name}_dot", (0.008, 0.008, 0.008), (x + dx, y + dy, z - s * 0.28), mat="dark", bevel=0.001, rot=(0, 0, a), parent=parent)


def tank_h(name, x, y, z, length, r, along="x", mat="hull", band="blue", parent=None, bands=2):
    """A horizontal pill-shaped tank with coloured bands and saddle supports."""
    rot = (0, R(90), 0) if along == "x" else (R(90), 0, 0)
    cyl(f"{name}_body", r, length, (x, y, z), mat=mat, bevel=r * 0.35, verts=24, rot=rot, parent=parent)
    ux, uy = (1, 0) if along == "x" else (0, 1)
    for k in range(bands):
        f = (k + 0.5) / bands - 0.5
        cyl(f"{name}_band{k}", r * 1.02, 0.025, (x + ux * f * length * 0.7, y + uy * f * length * 0.7, z), mat=band, bevel=0.004,
            verts=24, rot=rot, parent=parent)
    for sgn in (-1, 1):
        box(f"{name}_saddle{sgn}", (0.03 if along == "x" else r * 1.6, r * 1.6 if along == "x" else 0.03, z - 0.07),
            (x + ux * sgn * length * 0.32, y + uy * sgn * length * 0.32, 0.07 + (z - 0.07) / 2), mat="dark", bevel=0.006, parent=parent)


def platform(name, cx, cy, r, z, parent, rail_mat="yellow"):
    cyl(f"{name}_deck", r, 0.012, (cx, cy, z), mat="dark", bevel=0.003, verts=20, parent=parent)
    pts = [(cx + math.cos(R(a)) * r * 0.95, cy + math.sin(R(a)) * r * 0.95) for a in range(0, 361, 45)]
    rail(f"{name}_rail", pts, z + 0.05, post_every=0.2, mat=rail_mat, parent=parent)


@building
def fission(root, t):
    """Small sealed fission reactor: containment dome, cooling fins, blue core window, warning signs."""
    detailed_pad(parent=root)
    zb = 0.07
    cx, cy = -0.1, 0.1
    r = (0.24, 0.26, 0.27)[t - 1]
    h = (0.2, 0.26, 0.32)[t - 1]
    cyl("drum_base", r + 0.03, 0.05, (cx, cy, zb + 0.025), mat="dark", bevel=0.01, parent=root)
    cyl("drum", r, h, (cx, cy, zb + 0.05 + h / 2 - 0.025), mat="hull", bevel=0.05, parent=root)
    dome("containment", r * 0.96, (cx, cy, zb + 0.025 + h), mat="hull", height=0.75, parent=root)
    torus("drum_band", r + 0.004, 0.012, (cx, cy, zb + 0.05 + h * 0.5), mat="orange", parent=root)
    rivets("drum_rivet", (cx, cy), r + 0.006, zb + 0.05 + h * 0.5 + 0.02, n=18, parent=root)
    for i in range(6):
        a = R(60 * i + 20)
        seam(f"dome_seam{i}", (0.005, 0.005, r * 0.5), (cx + math.cos(a) * r * 0.9, cy + math.sin(a) * r * 0.9, zb + 0.025 + h + r * 0.2), parent=root)
    # cooling fins around the drum, on the sides away from the window
    fins("fin", (cx, cy), r, zb + 0.08, zb + 0.05 + h * 0.4, n=14, depth=0.035, parent=root)
    # core window facing the camera (-55 degrees)
    a = R(-55)
    zw = zb + 0.05 + h * 0.72
    on_wall("core_frame", cx, cy, r, a, zw, (0.016, 0.13, 0.085), "dark", root, push=0.004, bevel=0.01)
    on_wall("core_glass", cx, cy, r, a, zw, (0.016, 0.1, 0.06), "core_blue", root, push=0.012, bevel=0.01)
    for k in range(3):
        on_wall(f"core_bar{k}", cx, cy, r, a, zw, (0.02, 0.004, 0.062), "dark", root, push=0.014).location.y += (k - 1) * 0.03 * math.cos(a)
    for k, da in enumerate((-30, 5)):
        aa = R(-55 + da * 2.2)
        warning_sign(f"warn{k}", cx + math.cos(aa) * (r + 0.006), cy + math.sin(aa) * (r + 0.006), zb + 0.05 + h * 0.25, aa, root, 0.045)
    # steam / coolant pipes into the turbine hall
    box("turbine", (0.3, 0.2, 0.14), (0.24, -0.24, zb + 0.07), mat="hull_warm", bevel=0.04, parent=root)
    window_strip("turbine_win", 0.2, (0.24, -0.342, zb + 0.09), mat="core_blue", parent=root)
    vent("turbine_vent", (0.38, -0.24, zb + 0.07), w=0.1, h=0.05, facing="x", parent=root)
    pipe("steam0", (cx + r * 0.7, cy - r * 0.7, zb + 0.12), (0.2, -0.2, zb + 0.14), r=0.025, mat="panel", parent=root)
    lamp("turbine_lamp", (0.14, -0.34, zb + 0.15), mat="glow_sparks", r=0.012, parent=root)
    if t >= 2:  # cooling tower
        cyl("tower", 0.1, 0.34, (0.3, 0.3, zb + 0.17), mat="hull", r2=0.07, bevel=0.02, parent=root)
        torus("tower_lip", 0.072, 0.012, (0.3, 0.3, zb + 0.34), mat="panel", parent=root)
        cyl("tower_steam", 0.06, 0.012, (0.3, 0.3, zb + 0.335), mat="frost", bevel=0.003, parent=root)
        pipe("tower_pipe", (0.3, 0.3, zb + 0.06), (0.26, -0.15, zb + 0.1), r=0.015, mat="metal", parent=root)
    if t >= 3:  # second, smaller reactor drum + control box + lights on the dome
        cyl("drum2", 0.1, 0.22, (-0.35, -0.2, zb + 0.13), mat="hull", bevel=0.03, parent=root)
        dome("dome2", 0.095, (-0.35, -0.2, zb + 0.24), mat="hull", height=0.8, parent=root)
        torus("drum2_band", 0.102, 0.008, (-0.35, -0.2, zb + 0.13), mat="orange", parent=root)
        lamp("dome_lamp", (cx, cy, zb + 0.025 + h + r * 0.75 + 0.01), mat="glow_bits", r=0.016, parent=root)
        pipe("link", (cx - r * 0.6, cy - r * 0.8, zb + 0.15), (-0.35, -0.2, zb + 0.15), r=0.012, mat="metal", parent=root)
    rocks("fis_rocks", [(0.38, 0.0, 0.016)], parent=root)


@building
def fuel_cell(root, t):
    """Fuel cell power plant: stacks of cell plates, white and blue H2/O2 tanks, pipes, cyan lights."""
    detailed_pad(parent=root)
    zb = 0.07
    stacks = {1: [(0.0, 0.1)], 2: [(-0.1, 0.1), (0.2, 0.1)], 3: [(-0.15, 0.17), (0.15, 0.17), (0.0, -0.05)]}[t]
    n = {1: 9, 2: 7, 3: 7}[t]
    sh = 0.24 + 0.04 * t
    for i, (x, y) in enumerate(stacks):
        w = n * 0.03
        box(f"stack_base{i}", (w + 0.04, 0.2, 0.03), (x, y, zb + 0.015), mat="dark", bevel=0.008, parent=root)
        for k in range(n):
            px = x - w / 2 + 0.015 + k * 0.03
            box(f"plate{i}_{k}", (0.022, 0.17, sh), (px, y, zb + 0.03 + sh / 2), mat="hull" if k % 2 else "panel", bevel=0.006, parent=root)
            box(f"cellglow{i}_{k}", (0.024, 0.1, 0.012), (px, y - 0.0, zb + 0.03 + sh * 0.35), mat="glow_bits" if k % 2 else "bits", bevel=0.002, parent=root)
        box(f"endcap{i}", (0.03, 0.19, sh + 0.02), (x - w / 2 - 0.02, y, zb + 0.04 + sh / 2), mat="blue", bevel=0.01, parent=root)
        box(f"endcap_b{i}", (0.03, 0.19, sh + 0.02), (x + w / 2 + 0.02, y, zb + 0.04 + sh / 2), mat="blue", bevel=0.01, parent=root)
        for k in range(3):  # tie rods
            pipe(f"rod{i}{k}", (x - w / 2 - 0.02, y - 0.08 + k * 0.08, zb + sh + 0.06), (x + w / 2 + 0.02, y - 0.08 + k * 0.08, zb + sh + 0.06), r=0.006, mat="metal", parent=root)
        lamp(f"stack_lamp{i}", (x, y - 0.1, zb + 0.03 + sh + 0.03), mat="glow_bits", r=0.012, parent=root)
    # tanks along the front: H2 (blue/white, fat) and O2 (white, slim)
    nt = t + 1
    for k in range(nt):
        tx = -0.3 + k * 0.6 / max(1, nt - 1) if nt > 1 else 0
        ty = -0.31
        tank_h(f"tank{k}", tx, ty, zb + 0.09, 0.26 if k % 2 == 0 else 0.2, 0.075 if k % 2 == 0 else 0.06, along="x",
               mat="hull", band="blue" if k % 2 == 0 else "bits", parent=root)
        label(f"tank_lbl{k}", "H2" if k % 2 == 0 else "O2", (tx, ty - (0.075 if k % 2 == 0 else 0.06) - 0.001, zb + 0.09), size=0.035, parent=root)
        cyl(f"tank_valve{k}", 0.012, 0.03, (tx, ty, zb + 0.09 + (0.085 if k % 2 == 0 else 0.07)), mat="dark", bevel=0.003, verts=10, parent=root)
        pipe(f"tank_pipe{k}", (tx, ty, zb + 0.18), (tx, 0.0, zb + 0.18), r=0.012, mat="metal", parent=root)
    cyl("water_out", 0.045, 0.11, (0.36, -0.1, zb + 0.07 + 0.01), mat="hull_warm", bevel=0.02, parent=root)
    cyl("water_out_cap", 0.047, 0.02, (0.36, -0.1, zb + 0.14), mat="water", bevel=0.005, parent=root)
    box("inverter", (0.12, 0.1, 0.12), (0.36, 0.3, zb + 0.06), mat="hull_warm", bevel=0.025, parent=root)
    vent("inv_vent", (0.36 - 0.0, 0.25, zb + 0.07), w=0.09, h=0.05, facing="-y", parent=root)
    lamp("inv_lamp", (0.4, 0.25, zb + 0.12), mat="glow_sparks", r=0.011, parent=root)
    cable("fc_cable", (0.3, 0.3, zb + 0.03), (0.15, 0.2, zb + 0.03), sag=0.0, segments=2, parent=root)


@building
def fuel_refinery(root, t):
    """Turns water into rocket fuel: a tall distillation column, spherical cryo tanks, frosty pipes, a flare stack."""
    detailed_pad(parent=root)
    zb = 0.07
    cols = {1: [(-0.12, 0.12, 0.55)], 2: [(-0.2, 0.12, 0.6), (0.02, 0.2, 0.5)], 3: [(-0.22, 0.14, 0.68), (0.0, 0.22, 0.55), (0.2, 0.12, 0.45)]}[t]
    for i, (x, y, h) in enumerate(cols):
        cyl(f"col_base{i}", 0.085, 0.04, (x, y, zb + 0.02), mat="dark", bevel=0.01, parent=root)
        cyl(f"col{i}", 0.07, h, (x, y, zb + h / 2), mat="hull", bevel=0.03, parent=root)
        dome(f"col_top{i}", 0.07, (x, y, zb + h), mat="hull", height=0.7, parent=root)
        for k in range(4):
            torus(f"col_ring{i}{k}", 0.073, 0.01, (x, y, zb + h * (0.2 + k * 0.2)), mat="frost" if k % 2 == 0 else "bits", parent=root)
        ladder(f"col_ladder{i}", x + 0.075, y, zb + 0.04, zb + h - 0.03, facing=0.0, width=0.04, parent=root)
        platform(f"col_plat{i}", x, y, 0.1, zb + h * 0.62, root)
        lamp(f"col_lamp{i}", (x, y, zb + h + 0.05), mat="glow_bits", r=0.012, parent=root)
    # spherical cryo tanks
    tanks = {1: [(0.2, -0.2, 0.12)], 2: [(0.22, -0.2, 0.13), (-0.2, -0.25, 0.1)], 3: [(0.22, -0.18, 0.14), (-0.05, -0.28, 0.11), (-0.3, -0.25, 0.09)]}[t]
    for i, (x, y, rr) in enumerate(tanks):
        sphere(f"tank{i}", rr, (x, y, zb + rr + 0.06), mat="hull", parent=root)
        torus(f"tank_eq{i}", rr * 1.005, 0.01, (x, y, zb + rr + 0.06), mat="blue", parent=root)
        dome(f"frost{i}", rr * 1.01, (x, y, zb + rr + 0.06 + 0.001), mat="frost", height=0.3, parent=root).scale = (1, 1, 0.3)
        for k in range(3):
            a = R(120 * k + 30)
            pipe(f"tank_leg{i}{k}", (x + math.cos(a) * rr * 0.6, y + math.sin(a) * rr * 0.6, zb + rr * 0.9),
                 (x + math.cos(a) * rr * 0.75, y + math.sin(a) * rr * 0.75, zb + 0.02), r=0.01, mat="metal", parent=root)
        pipe(f"tank_pipe{i}", (x, y, zb + rr * 2 + 0.06), (x, y + 0.2, zb + 0.4 if t < 3 else zb + 0.45), r=0.012, mat="ice", parent=root) if False else None
        pipe(f"tank_hose{i}", (x - rr * 0.8, y + rr * 0.5, zb + rr + 0.06), (cols[0][0] + 0.06, cols[0][1] - 0.02, zb + 0.12), r=0.014, mat="frost", parent=root)
    # frosty pipe bridge between columns and a pipe rack
    for i in range(len(cols) - 1):
        a, b = cols[i], cols[i + 1]
        pipe(f"bridge{i}", (a[0] + 0.05, a[1], zb + 0.3), (b[0] - 0.05, b[1], zb + 0.3), r=0.012, mat="frost", parent=root)
        pipe(f"bridge_b{i}", (a[0] + 0.05, a[1], zb + 0.35), (b[0] - 0.05, b[1], zb + 0.35), r=0.01, mat="metal", parent=root)
    # flare stack
    fx, fy = 0.36, 0.34
    cyl("flare", 0.012, 0.3 + 0.04 * t, (fx, fy, zb + 0.15 + 0.02 * t), mat="metal", bevel=0.003, verts=10, parent=root)
    cyl("flare_tip", 0.02, 0.025, (fx, fy, zb + 0.3 + 0.04 * t), mat="dark", bevel=0.004, verts=10, parent=root)
    sphere("flame", 0.022, (fx, fy, zb + 0.34 + 0.04 * t), mat="hot", scale=(1, 1, 1.6), segments=12, parent=root)
    sphere("flame_core", 0.012, (fx, fy, zb + 0.335 + 0.04 * t), mat="glow_sparks", scale=(1, 1, 1.4), segments=10, parent=root)
    pipe("flare_feed", (fx, fy, zb + 0.05), (cols[-1][0] + 0.07, cols[-1][1], zb + 0.08), r=0.011, mat="metal", parent=root)
    label("ref_label", "FUEL", (0.1, -0.455, zb + 0.015), size=0.04, rot=(0, 0, 0), mat="dark", parent=root)


@building
def sabatier(root, t):
    """Mars reactor making methane fuel: a squat reactor vessel, a CO2 intake fan, orange methane tanks, pipework."""
    detailed_pad(parent=root)
    zb = 0.07
    rx, ry = -0.08, 0.08
    r = (0.2, 0.22, 0.2)[t - 1]
    h = (0.22, 0.28, 0.32)[t - 1]
    reactors = [(rx, ry)] if t < 3 else [(-0.2, 0.14), (0.04, 0.2)]
    for i, (x, y) in enumerate(reactors):
        rr = r if t < 3 else 0.14
        cyl(f"vessel{i}", rr, h, (x, y, zb + h / 2), mat="hull", bevel=0.05, parent=root)
        dome(f"vessel_top{i}", rr * 0.95, (x, y, zb + h), mat="hull", height=0.5, parent=root)
        torus(f"vessel_band{i}", rr + 0.004, 0.012, (x, y, zb + h * 0.4), mat="orange", parent=root)
        rivets(f"vessel_rivet{i}_", (x, y), rr + 0.008, zb + h * 0.4 + 0.025, n=16, parent=root)
        fins(f"vessel_fin{i}_", (x, y), rr, zb + 0.04, zb + h * 0.3, n=12, depth=0.03, parent=root)
        a = R(-55)
        on_wall(f"vessel_win{i}", x, y, rr, a, zb + h * 0.7, (0.014, 0.08, 0.05), "glow_sparks", root, push=0.004, bevel=0.01)
        lamp(f"vessel_lamp{i}", (x, y, zb + h + rr * 0.45), mat="glow_sparks", r=0.014, parent=root)
        warning_sign(f"vessel_warn{i}", x + math.cos(R(15)) * (rr + 0.005), y + math.sin(R(15)) * (rr + 0.005), zb + h * 0.55, R(15), root, 0.04)
    # CO2 intake fan on a duct
    fx, fy = (0.28, 0.3) if t < 3 else (0.3, 0.32)
    cyl("duct", 0.09, 0.14, (fx, fy, zb + 0.07), mat="hull_warm", bevel=0.02, parent=root)
    torus("duct_lip", 0.088, 0.012, (fx, fy, zb + 0.14), mat="panel", parent=root)
    cyl("duct_inner", 0.08, 0.01, (fx, fy, zb + 0.13), mat="dark", bevel=0.002, parent=root)
    sp = empty("spin_fan", (fx, fy, zb + 0.145), parent=root)
    cyl("fan_hub", 0.02, 0.03, (fx, fy, zb + 0.145), mat="orange", bevel=0.006, verts=12, parent=sp)
    for k in range(5):
        box(f"fan_blade{k}", (0.065, 0.026, 0.006), (fx + math.cos(R(72 * k)) * 0.045, fy + math.sin(R(72 * k)) * 0.045, zb + 0.145),
            mat="orange", bevel=0.002, rot=(R(20), 0, R(72 * k)), parent=sp)
    for k in range(4):
        a = R(90 * k + 45)
        pipe(f"fan_guard{k}", (fx + math.cos(a) * 0.085, fy + math.sin(a) * 0.085, zb + 0.15), (fx, fy, zb + 0.17), r=0.004, mat="metal", parent=root)
    pipe("intake_pipe", (fx - 0.09, fy - 0.02, zb + 0.08), (rx + 0.2, ry + 0.02, zb + 0.1), r=0.022, mat="panel", parent=root)
    # methane tanks (orange)
    nt = t + 1
    for k in range(nt):
        tx, ty = 0.38 - 0.0, -0.3 + k * 0.0
        tx = -0.28 + k * (0.7 / max(1, nt - 1)) if nt > 1 else 0.2
        tank_h(f"ch4_{k}", tx, -0.33, zb + 0.08, 0.22, 0.065, along="x", mat="orange", band="hull", parent=root)
        label(f"ch4_lbl{k}", "CH4", (tx, -0.33 - 0.066, zb + 0.08), size=0.03, mat="hull", parent=root)
        pipe(f"ch4_pipe{k}", (tx, -0.33, zb + 0.15), (tx, -0.1, zb + 0.15), r=0.011, mat="metal", parent=root)
    pipe("main_pipe", (rx - 0.2, -0.1, zb + 0.15), (0.3, -0.1, zb + 0.15), r=0.014, mat="metal", parent=root)
    for k in range(3):
        cyl(f"valve{k}", 0.02, 0.03, (-0.2 + k * 0.2, -0.1, zb + 0.18), mat="red", bevel=0.005, verts=10, parent=root)
    rocks("sab_rocks", [(0.4, -0.05, 0.02), (-0.4, 0.35, 0.016)], parent=root)


@building
def thermal_storage(root, t):
    """Molten salt heat store (Mercury): fat insulated tanks with glowing orange sight windows, pipes, heat-shimmer fins."""
    detailed_pad(parent=root)
    zb = 0.07
    tanks = {1: [(-0.05, 0.05, 0.27, 0.34)], 2: [(-0.12, 0.1, 0.25, 0.36), (0.22, -0.22, 0.14, 0.24)],
             3: [(-0.1, 0.12, 0.26, 0.42), (0.26, 0.22, 0.14, 0.28), (0.2, -0.22, 0.14, 0.24)]}[t]
    for i, (x, y, r, h) in enumerate(tanks):
        cyl(f"tank_base{i}", r + 0.025, 0.04, (x, y, zb + 0.02), mat="dark", bevel=0.01, parent=root)
        cyl(f"tank{i}", r, h, (x, y, zb + 0.04 + h / 2), mat="hull", bevel=0.06, parent=root)
        dome(f"lid{i}", r * 0.96, (x, y, zb + 0.04 + h), mat="hull_warm", height=0.35, parent=root)
        for k in range(2):
            torus(f"tank_band{i}{k}", r + 0.004, 0.012, (x, y, zb + 0.04 + h * (0.3 + 0.4 * k)), mat="panel", parent=root)
        torus(f"tank_hot{i}", r + 0.006, 0.01, (x, y, zb + 0.04 + h * 0.08), mat="orange", parent=root)
        # sight window, facing the camera
        a = R(-55)
        zw = zb + 0.04 + h * 0.52
        on_wall(f"sight_frame{i}", x, y, r, a, zw, (0.02, r * 0.55, r * 0.42), "dark", root, push=0.004, bevel=0.012)
        on_wall(f"sight{i}", x, y, r, a, zw, (0.02, r * 0.42, r * 0.3), "hot", root, push=0.014, bevel=0.012)
        on_wall(f"sight_core{i}", x, y, r, a, zw, (0.02, r * 0.28, r * 0.14), "glow_sparks", root, push=0.02, bevel=0.01)
        # heat fins on the far side
        fins(f"hfin{i}_", (x, y), r, zb + 0.06, zb + 0.04 + h * 0.85, n=16, depth=0.04, mat="panel", parent=root)
        for k in range(6):
            ang = R(60 * k + 10)
            rivets(f"lidriv{i}{k}", (x, y), r * 0.9, zb + 0.04 + h + 0.0, n=0, parent=root)
        cyl(f"vent_stack{i}", 0.02, 0.07, (x, y, zb + 0.04 + h + r * 0.35 + 0.02), mat="metal", bevel=0.004, verts=10, parent=root)
        lamp(f"tank_lamp{i}", (x + r * 0.5, y, zb + 0.04 + h + r * 0.2), mat="glow_sparks", r=0.012, parent=root)
        ladder(f"tank_ladder{i}", x - r - 0.006, y + 0.0, zb + 0.05, zb + 0.04 + h, facing=R(90), width=0.05, parent=root)
    for i in range(len(tanks) - 1):
        a, b = tanks[i], tanks[i + 1]
        pipe(f"xfer{i}", (a[0] + a[2] * 0.7, a[1] - a[2] * 0.7, zb + 0.12), (b[0] - b[2] * 0.4, b[1] + b[2] * 0.4, zb + 0.12), r=0.022, mat="orange", parent=root)
        pipe(f"xfer_h{i}", (a[0] + a[2] * 0.6, a[1] - a[2] * 0.8, zb + 0.17), (b[0] - b[2] * 0.4, b[1] + b[2] * 0.6, zb + 0.17), r=0.012, mat="metal", parent=root)
    if t == 1:
        pipe("xfer", (0.2, -0.15, zb + 0.12), (0.4, -0.35, zb + 0.12), r=0.022, mat="orange", parent=root)
    box("pump", (0.12, 0.09, 0.09), (0.36, -0.36, zb + 0.05), mat="hull_warm", bevel=0.02, parent=root)
    lamp("pump_lamp", (0.4, -0.4, zb + 0.11), mat="glow_sparks", r=0.011, parent=root)
    label("ts_label", "SALT", (0.0, -0.455, zb + 0.015), size=0.035, rot=(0, 0, 0), parent=root)


@building
def cryo_vault(root, t):
    """Cold store dug into the ice (Ceres): a low half-buried bunker with a frosted dome, ice-blue lights, frost, an airlock door."""
    detailed_pad(parent=root)
    zb = 0.07
    sphere("mound", 0.46, (0, 0.02, zb - 0.1), mat="frost", scale=(1, 1, 0.42), segments=24, parent=root)
    sphere("mound_rock", 0.44, (0, 0.02, zb - 0.1), mat="regolith", scale=(0.99, 0.99, 0.3), segments=24, parent=root)
    domes = {1: [(0.0, 0.1, 0.24)], 2: [(-0.05, 0.14, 0.24), (0.27, 0.12, 0.13)], 3: [(-0.1, 0.16, 0.25), (0.26, 0.2, 0.14), (0.24, -0.04, 0.12)]}[t]
    for i, (x, y, r) in enumerate(domes):
        cyl(f"drum{i}", r * 1.05, 0.08, (x, y, zb + 0.04), mat="hull", bevel=0.025, parent=root)
        dome(f"dome{i}", r, (x, y, zb + 0.08), mat="ice", height=0.8, parent=root)
        for k in range(8):
            a = R(45 * k)
            pipe(f"dome_rib{i}{k}", (x + math.cos(a) * r, y + math.sin(a) * r, zb + 0.08), (x, y, zb + 0.08 + r * 0.8), r=0.005, mat="hull", parent=root)
        torus(f"dome_ring{i}", r * 0.62, 0.007, (x, y, zb + 0.08 + r * 0.62), mat="hull", parent=root)
        sphere(f"dome_glow{i}", r * 0.35, (x, y, zb + 0.1 + r * 0.2), mat="glow_bits", segments=12, parent=root)
        cyl(f"dome_lamp_post{i}", 0.01, 0.04, (x, y, zb + 0.08 + r * 0.8 + 0.02), mat="metal", bevel=0.002, verts=8, parent=root)
        lamp(f"dome_lamp{i}", (x, y, zb + 0.08 + r * 0.8 + 0.05), mat="glow_bits", r=0.012, parent=root)
    # airlock door at the front
    box("airlock", (0.26, 0.16, 0.14), (0.0 if t < 3 else -0.05, -0.2, zb + 0.07), mat="hull_warm", bevel=0.035, parent=root)
    ax = 0.0 if t < 3 else -0.05
    box("airlock_door", (0.11, 0.02, 0.09), (ax, -0.285, zb + 0.065), mat="panel", bevel=0.01, parent=root)
    seam("airlock_seam", (0.004, 0.005, 0.09), (ax, -0.297, zb + 0.065), parent=root)
    window_strip("airlock_win", 0.08, (ax, -0.3, zb + 0.1), height=0.02, mat="glow_bits", parent=root)
    for sx in (-1, 1):
        lamp(f"airlock_lamp{sx}", (ax + sx * 0.1, -0.285, zb + 0.13), mat="glow_bits", r=0.012, parent=root)
    hazard("airlock_haz", ax - 0.1, ax + 0.1, -0.285, zb + 0.015, n=8, h=0.014, d=0.004, parent=root)
    pipe("vault_tunnel", (ax, -0.13, zb + 0.07), (0.0, 0.0, zb + 0.07), r=0.06, mat="panel", parent=root)
    label("cv_label", "-180C", (ax + 0.0, -0.287, zb + 0.145), size=0.03, mat="proofs" if False else "dark", parent=root).scale = (1, 1, 1)
    # frost patches and ice crystals
    for i, (x, y, s) in enumerate([(0.35, -0.3, 0.07), (-0.38, -0.1, 0.06), (-0.3, 0.35, 0.08), (0.4, 0.3, 0.05), (-0.32, -0.34, 0.05)][: 3 + t]):
        ico(f"frost{i}", s, (x, y, zb + 0.005), mat="frost", scale=(1.3, 1.0, 0.18), subdiv=1, rot=(0, 0, i), parent=root)
    for i, (x, y) in enumerate([(0.38, -0.12), (-0.4, 0.15), (0.12, 0.38), (-0.14, -0.36)][: t + 1]):
        ico(f"crystal{i}", 0.04, (x, y, zb + 0.04), mat="ice", scale=(0.5, 0.5, 1.5), subdiv=1, rot=(0.2, 0.2, i), parent=root)
    if t >= 2:
        sp = empty("spin_vent", (0.34, -0.2, zb + 0.15), parent=root)
        cyl("vent_stack", 0.03, 0.15, (0.34, -0.2, zb + 0.075), mat="hull", bevel=0.008, verts=12, parent=root)
        for k in range(2):
            box(f"vent_blade{k}", (0.06, 0.012, 0.004), (0.34, -0.2, zb + 0.155), mat="metal", bevel=0.001, rot=(0, 0, R(90 * k)), parent=sp)


@building
def defence(root, t):
    """Point-defence turret against meteors (Ceres): turret on a ring base with twin barrels and a spinning radar, violet lights."""
    detailed_pad(parent=root)
    zb = 0.07
    cyl("ring_base", 0.3, 0.06, (0, 0, zb + 0.03), mat="hull", bevel=0.02, parent=root)
    torus("ring_glow", 0.285, 0.01, (0, 0, zb + 0.062), mat="glow_proofs", parent=root)
    for i in range(12):
        a = R(30 * i)
        cyl(f"ring_bolt{i}", 0.012, 0.01, (math.cos(a) * 0.255, math.sin(a) * 0.255, zb + 0.062), mat="dark", bevel=0.002, verts=8, parent=root)
    cyl("pedestal", 0.15, 0.1 + 0.03 * t, (0, 0, zb + 0.06 + (0.1 + 0.03 * t) / 2), mat="hull_warm", bevel=0.03, parent=root)
    zt = zb + 0.06 + 0.1 + 0.03 * t
    # turret: aimed up and toward +x/-y (towards the viewer's sky)
    yaw = R(-35)
    cyl("turret_ring", 0.14, 0.03, (0, 0, zt + 0.015), mat="dark", bevel=0.008, parent=root)
    box("turret", (0.24, 0.22, 0.12), (0, 0, zt + 0.09), mat="hull", bevel=0.05, rot=(0, 0, yaw), parent=root)
    box("turret_stripe", (0.245, 0.06, 0.125), (0, 0, zt + 0.09), mat="proofs", bevel=0.01, rot=(0, 0, yaw), parent=root)
    barrels = 2 if t < 3 else 4
    for k in range(barrels):
        off = ((k % 2) - 0.5) * 0.09
        zoff = 0.0 if k < 2 else 0.05
        c, s_ = math.cos(yaw), math.sin(yaw)
        bx0, by0 = c * 0.1 - s_ * off, s_ * 0.1 + c * off
        L = 0.28 + 0.03 * t
        tilt = R(30)
        bx1, by1 = bx0 + c * L * math.cos(tilt), by0 + s_ * L * math.cos(tilt)
        z0 = zt + 0.1 + zoff
        pipe(f"barrel{k}", (bx0, by0, z0), (bx1, by1, z0 + L * math.sin(tilt)), r=0.02, mat="metal", parent=root)
        pipe(f"barrel_sleeve{k}", (bx0, by0, z0), (bx0 + (bx1 - bx0) * 0.4, by0 + (by1 - by0) * 0.4, z0 + L * math.sin(tilt) * 0.4), r=0.03, mat="hull", parent=root)
        sphere(f"muzzle{k}", 0.016, (bx1, by1, z0 + L * math.sin(tilt)), mat="glow_proofs", segments=10, parent=root)
        torus(f"muzzle_ring{k}", 0.026, 0.005, (bx1 - c * 0.02, by1 - s_ * 0.02, z0 + L * math.sin(tilt) - 0.012), mat="dark", rot=(0, R(60), yaw), parent=root)
    # radar on a spinning pivot at the back of the turret
    rx, ry = -0.1 * math.cos(yaw) - 0.0, -0.1 * math.sin(yaw)
    cyl("radar_mast", 0.015, 0.1, (rx - 0.05, ry + 0.08, zt + 0.17), mat="metal", bevel=0.003, verts=10, parent=root)
    px, py, pz = rx - 0.05, ry + 0.08, zt + 0.23
    sp = empty("spin_radar", (px, py, pz), parent=root)
    dish("radar_dish", 0.09, 0.04, (px + 0.03, py, pz + 0.04), mat="hull", rot=(0, R(70), 0), parent=sp)
    pipe("radar_feed", (px, py, pz + 0.01), (px + 0.075, py, pz + 0.05), r=0.005, mat="metal", parent=sp)
    sphere("radar_tip", 0.011, (px + 0.075, py, pz + 0.05), mat="glow_proofs", segments=8, parent=sp)
    lamp("pivot_lamp", (px, py, pz - 0.05), mat="glow_proofs", r=0.01, parent=root)
    # ammo boxes and extra gear
    crate("ammo0", (0.32, -0.3, zb), s=0.08, mat="hull_warm", parent=root, rot=R(15))
    box("ammo0_stripe", (0.082, 0.03, 0.02), (0.32, -0.3, zb + 0.07), mat="proofs", bevel=0.004, rot=(0, 0, R(15)), parent=root)
    cable("ammo_cable", (0.3, -0.27, zb + 0.05), (0.18, -0.14, zt - 0.02), sag=0.03, parent=root)
    if t >= 2:
        for sx in (-1, 1):
            box(f"pod{sx}", (0.1, 0.08, 0.1), (sx * 0.3, 0.3, zb + 0.06), mat="hull", bevel=0.02, parent=root)
            for k in range(2):
                cyl(f"pod_tube{sx}{k}", 0.018, 0.02, (sx * 0.3 + (k - 0.5) * 0.045, 0.3 - 0.045, zb + 0.07), mat="dark", bevel=0.003,
                    verts=10, rot=(R(90), 0, 0), parent=root)
            lamp(f"pod_lamp{sx}", (sx * 0.3, 0.3, zb + 0.125), mat="glow_proofs", r=0.01, parent=root)
    if t >= 3:
        for sx in (-1, 1):
            cyl(f"mini{sx}", 0.05, 0.1, (sx * 0.38, -0.1, zb + 0.1), mat="hull", bevel=0.015, parent=root)
            dome(f"mini_dome{sx}", 0.05, (sx * 0.38, -0.1, zb + 0.15), mat="proofs", height=0.7, parent=root)
            pipe(f"mini_gun{sx}", (sx * 0.38, -0.1, zb + 0.16), (sx * 0.38 + 0.1, -0.15, zb + 0.22), r=0.009, mat="metal", parent=root)


@single
def meteor(root):
    """A lumpy rock about 0.35 across with a glowing orange-hot leading face; +X is the direction of travel."""
    ico("rock", 0.15, (0, 0, 0.17), mat="regolith_dark", scale=(1.15, 1.0, 0.95), subdiv=2, rot=(0.3, 0.5, 0.2), parent=root)
    for i, (x, y, z, s) in enumerate([(-0.08, 0.08, 0.2, 0.08), (-0.02, -0.1, 0.12, 0.07), (-0.1, -0.04, 0.26, 0.06), (0.0, 0.1, 0.09, 0.06)]):
        ico(f"lump{i}", s, (x, y, z), mat="regolith" if i % 2 else "regolith_dark", subdiv=1, rot=(i, i * 2, 0), parent=root)
    ico("hot_face", 0.13, (0.085, 0, 0.17), mat="hot", scale=(0.55, 1.05, 0.95), subdiv=2, rot=(0, 0, 0), parent=root)
    ico("hot_core", 0.07, (0.14, 0, 0.17), mat="glow_sparks", scale=(0.4, 1.0, 0.9), subdiv=1, parent=root)
    for i, (y, z) in enumerate([(0.09, 0.22), (-0.1, 0.13), (0.04, 0.09)]):
        ico(f"ember{i}", 0.02, (0.1, y, z), mat="hot", subdiv=1, parent=root)


def _see_through(name, alpha):
    """Make a palette material see-through (blended), for flames and flashes."""
    m = kit.material(name)
    bsdf = m.node_tree.nodes["Principled BSDF"]
    bsdf.inputs["Alpha"].default_value = alpha
    m.surface_render_method = "BLENDED"


@single
def meteor_trail(root):
    """The fireball's tail: nested glowing cones streaming back along -X from the meteor (which flies
    along +X), white-hot near the rock and red at the end, with a few sparks."""
    z = 0.17
    for name, r, length, alpha in (("fire_outer", 0.2, 3.2, 0.32), ("fire_mid", 0.13, 2.3, 0.55), ("fire_core", 0.07, 1.3, 0.9)):
        cyl(f"trail_{name}", 0.004, length, (-length / 2 + 0.05, 0, z), mat=name, r2=r, bevel=0.0, verts=20,
            rot=(0, R(90), 0), parent=root)
        _see_through(name, alpha)
    sphere("trail_head", 0.16, (0.0, 0, z), mat="fire_mid", scale=(1.2, 1, 1), segments=18, parent=root)
    for i, (x, y, dz, s) in enumerate([(-0.6, 0.12, 0.05, 0.03), (-1.1, -0.1, -0.06, 0.025), (-1.7, 0.08, 0.1, 0.02),
                                        (-2.3, -0.05, 0.02, 0.018), (-0.9, 0.02, -0.12, 0.022)]):
        sphere(f"spark{i}", s, (x, y, z + dz), mat="fire_core", segments=8, parent=root)


@single
def fireball_flash(root):
    """A burst of fire, scaled up and faded out by the game when a meteor hits or is shot down."""
    sphere("flash_outer", 0.5, (0, 0, 0), mat="fire_outer", segments=24, parent=root)
    sphere("flash_mid", 0.36, (0, 0, 0), mat="fire_mid", segments=20, parent=root)
    sphere("flash_core", 0.2, (0, 0, 0), mat="fire_core", segments=16, parent=root)
    _see_through("fire_outer", 0.35)
    _see_through("fire_mid", 0.6)
    _see_through("fire_core", 0.95)


@single
def payload(root):
    """A small capsule about 0.35 long along +X with a glowing tail."""
    z = 0.1
    cyl("body", 0.07, 0.24, (0, 0, z), mat="hull", bevel=0.03, verts=24, rot=(0, R(90), 0), parent=root)
    cyl("nose", 0.07, 0.11, (0.17, 0, z), mat="orange", r2=0.018, bevel=0.02, verts=24, rot=(0, R(-90), 0), parent=root)
    sphere("nose_tip", 0.02, (0.225, 0, z), mat="orange", segments=12, parent=root)
    cyl("band", 0.073, 0.03, (0.04, 0, z), mat="bits", bevel=0.005, verts=24, rot=(0, R(90), 0), parent=root)
    cyl("tail_nozzle", 0.055, 0.05, (-0.145, 0, z), mat="dark", r2=0.07, bevel=0.01, verts=24, rot=(0, R(90), 0), parent=root)
    cyl("tail_glow", 0.05, 0.02, (-0.175, 0, z), mat="glow_sparks", bevel=0.004, verts=24, rot=(0, R(90), 0), parent=root)
    sphere("tail_flame", 0.04, (-0.2, 0, z), mat="hot", scale=(1.6, 1, 1), segments=16, parent=root)
    for k in range(3):
        a = R(120 * k + 90)
        box(f"fin{k}", (0.08, 0.006, 0.05), (-0.1, math.cos(a) * 0.085, z + math.sin(a) * 0.085), mat="hull_warm", bevel=0.002, rot=(a - R(90), 0, 0), parent=root)
    sphere("window", 0.022, (0.07, 0, z + 0.068), mat="glow_bits", scale=(1.3, 1, 0.6), segments=10, parent=root)
    for k in range(3):
        sphere(f"rivet{k}", 0.006, (-0.04 + k * 0.03, 0.07, z), mat="metal", segments=6, parent=root)


@building
def transmitter(root, t):
    """Beams power to other worlds: a big phased-array dish tilted to the sky with a glowing emitter, power conditioners, cables."""
    detailed_rect_pad(2, 1, parent=root)
    zb = 0.07
    r = (0.3, 0.36, 0.42)[t - 1]
    cx, cy = -0.35, 0.0
    tilt = R(32)
    n = (0.0, -math.sin(tilt), math.cos(tilt))
    zc = zb + 0.3
    cyl("ped_base", 0.17, 0.06, (cx, cy, zb + 0.03), mat="dark", bevel=0.012, parent=root)
    cyl("ped", 0.1, 0.2, (cx, cy, zb + 0.13), mat="hull", bevel=0.03, parent=root)
    torus("ped_ring", 0.102, 0.01, (cx, cy, zb + 0.1), mat="orange", parent=root)
    for sx in (-1, 1):  # yoke arms
        box(f"yoke{sx}", (0.03, 0.06, 0.16), (cx + sx * r * 0.55, cy, zb + 0.28), mat="hull_warm", bevel=0.012, parent=root)
    box("yoke_bar", (r * 1.3, 0.05, 0.04), (cx, cy, zb + 0.22), mat="hull_warm", bevel=0.012, parent=root)
    c = (cx, cy, zc + 0.04)
    dish("array", r, 0.07, c, mat="hull", rot=(tilt, 0, 0), parent=root)
    for k, f in enumerate((0.3, 0.55, 0.8)):
        torus(f"array_ring{k}", r * f, 0.006, (c[0], c[1] - n[1] * -0.0 + 0.0, c[2] + 0.012 + 0.03 * f), mat="glow_sparks", rot=(tilt, 0, 0), parent=root)
    # emitter on a boom
    L = 0.26 + 0.03 * t
    tip = (c[0], c[1] + n[1] * L, c[2] + n[2] * L)
    for k in range(3):
        a = R(120 * k + 90)
        # rim points in the dish plane (u along x, v tilted)
        ux, uy, uz = math.cos(a) * r * 0.85, math.sin(a) * r * 0.85 * math.cos(tilt), math.sin(a) * r * 0.85 * math.sin(tilt)
        pipe(f"boom{k}", (c[0] + ux, c[1] + uy, c[2] + uz + 0.02), tip, r=0.007, mat="metal", parent=root)
    sphere("emitter", 0.04, tip, mat="glow_sparks", segments=16, parent=root)
    torus("emitter_ring", 0.05, 0.008, tip, mat="hull", rot=(tilt, 0, 0), parent=root)
    cyl("emitter_cap", 0.015, 0.03, (tip[0], tip[1] + n[1] * 0.045, tip[2] + n[2] * 0.045), mat="dark", bevel=0.004, verts=10, rot=(tilt, 0, 0), parent=root)
    # power conditioners
    for i in range(t + 1):
        x = 0.1 + i * 0.28
        box(f"cond{i}", (0.22, 0.2, 0.16 + 0.03 * (i % 2)), (x, 0.12, zb + 0.09), mat="hull_warm", bevel=0.035, parent=root)
        vent(f"cond_vent{i}", (x, 0.12 - 0.101, zb + 0.07), w=0.14, h=0.05, facing="-y", parent=root)
        box(f"cond_stripe{i}", (0.222, 0.2, 0.02), (x, 0.12, zb + 0.14), mat="sparks", bevel=0.004, parent=root)
        lamp(f"cond_lamp{i}", (x + 0.06, 0.02, zb + 0.15), mat="glow_sparks", r=0.011, parent=root)
        cable(f"cond_cable{i}_", (x - 0.11, 0.12, zb + 0.1), (cx + 0.12, cy + 0.05 * (i - 1), zb + 0.1), sag=0.0, segments=2, r=0.01, parent=root)
        cyl(f"cond_coil{i}", 0.04, 0.05, (x, 0.12, zb + 0.2), mat="dark", bevel=0.006, verts=12, parent=root)
        torus(f"cond_coil_ring{i}", 0.042, 0.007, (x, 0.12, zb + 0.2), mat="glow_sparks", parent=root)
    label("tx_label", "TX", (0.55, -0.4, zb + 0.015), size=0.06, rot=(0, 0, 0), parent=root)
    hazard("tx_haz", 0.1, 0.9, -0.42, zb + 0.005, n=8, h=0.01, d=0.03, parent=root) if False else None


@building
def receiver(root, t):
    """Rectenna that catches beamed power: a slanted grid of antenna rods on a frame, a collector box, cyan lights."""
    detailed_rect_pad(2, 1, parent=root)
    zb = 0.07
    cols, rows = {1: (7, 3), 2: (9, 4), 3: (11, 5)}[t]
    phi = R(22)
    u = (math.cos(phi), 0, -math.sin(phi))
    nrm = (math.sin(phi), 0, math.cos(phi))
    cx, cy, cz = -0.2, 0.02, zb + 0.3
    W, D = cols * 0.1 + 0.08, rows * 0.1 + 0.1
    box("frame", (W, D, 0.035), (cx, cy, cz), mat="hull", bevel=0.014, rot=(0, phi, 0), parent=root)
    box("mesh", (W - 0.05, D - 0.05, 0.02), (cx + nrm[0] * 0.012, cy, cz + nrm[2] * 0.012), mat="dark", bevel=0.004, rot=(0, phi, 0), parent=root)
    for sy in (-1, 1):
        box(f"edge_glow{sy}", (W - 0.02, 0.012, 0.01), (cx + nrm[0] * 0.02, cy + sy * (D / 2 - 0.01), cz + nrm[2] * 0.02), mat="glow_bits", bevel=0.003, rot=(0, phi, 0), parent=root)
    for i in range(cols):
        for j in range(rows):
            a = (i - (cols - 1) / 2) * 0.1
            b = (j - (rows - 1) / 2) * 0.1
            bx, by, bz = cx + u[0] * a + nrm[0] * 0.02, cy + b, cz + u[2] * a + nrm[2] * 0.02
            h = 0.09
            tx_, tz_ = bx + nrm[0] * h, bz + nrm[2] * h
            pipe(f"rod{i}_{j}", (bx, by, bz), (tx_, by, tz_), r=0.006, mat="metal", parent=root)
            box(f"dipole{i}_{j}", (0.004, 0.06, 0.008), (tx_, by, tz_), mat="bits" if (i + j) % 2 else "hull", bevel=0.001, rot=(0, phi, 0), parent=root)
            sphere(f"dtip{i}_{j}", 0.007, (tx_, by, tz_ + 0.004), mat="glow_bits", segments=6, parent=root) if (i + j) % 3 == 0 else None
    # support legs
    for sx in (-1, 1):
        for sy in (-1, 1):
            px, py = cx + u[0] * sx * (W / 2 - 0.05), cy + sy * (D / 2 - 0.05)
            pz = cz + u[2] * sx * (W / 2 - 0.05)
            pipe(f"leg{sx}{sy}", (px, py, pz - 0.015), (px + 0.0, py + sy * 0.03, zb + 0.01), r=0.014, mat="metal", parent=root)
            cyl(f"foot{sx}{sy}", 0.03, 0.015, (px, py + sy * 0.03, zb + 0.01), mat="dark", bevel=0.004, verts=10, parent=root)
    # collector box
    bx = 0.62
    box("collector", (0.34, 0.3, 0.2), (bx, 0.0, zb + 0.1), mat="hull_warm", bevel=0.045, parent=root)
    box("collector_band", (0.342, 0.302, 0.03), (bx, 0.0, zb + 0.12), mat="bits", bevel=0.006, parent=root)
    vent("col_vent", (bx, -0.151, zb + 0.07), w=0.14, h=0.06, facing="-y", parent=root)
    window_strip("col_win", 0.18, (bx, -0.153, zb + 0.16), height=0.03, mat="glow_bits", parent=root)
    cyl("col_dome", 0.08, 0.05, (bx - 0.05, 0.0, zb + 0.225), mat="hull", bevel=0.015, parent=root)
    dome("col_dome_top", 0.08, (bx - 0.05, 0.0, zb + 0.25), mat="glass", height=0.7, parent=root)
    lamp("col_lamp", (bx + 0.1, 0.0, zb + 0.22), mat="glow_bits", r=0.014, parent=root)
    cable("col_cable", (cx + u[0] * (W / 2) + 0.0, cy, cz + u[2] * W / 2 - 0.02), (bx - 0.17, 0.05, zb + 0.1), sag=0.04, r=0.012, parent=root)
    for k in range(t):
        cyl(f"col_cap{k}", 0.04, 0.12, (0.5 + k * 0.1, 0.24, zb + 0.06 + 0.01), mat="hull", bevel=0.015, verts=14, parent=root)
        torus(f"col_cap_ring{k}", 0.042, 0.008, (0.5 + k * 0.1, 0.24, zb + 0.1), mat="glow_bits", parent=root)


@building
def radiator(root, t):
    """Radiator fins that shed heat (Mercury): a row of tall thin white panels with coolant pipes along the bottom."""
    detailed_rect_pad(2, 1, parent=root)
    zb = 0.07
    n = {1: 6, 2: 9, 3: 12}[t]
    h = {1: 0.42, 2: 0.52, 3: 0.64}[t]
    span = 1.62
    box("trough", (span + 0.1, 0.22, 0.07), (0, 0, zb + 0.035), mat="hull_warm", bevel=0.025, parent=root)
    box("trough_glow", (span, 0.012, 0.02), (0, -0.113, zb + 0.04), mat="hot", bevel=0.004, parent=root)
    box("trough_glow_b", (span, 0.012, 0.02), (0, 0.113, zb + 0.04), mat="hot", bevel=0.004, parent=root)
    for i in range(n):
        x = -span / 2 + 0.05 + i * (span - 0.1) / (n - 1)
        hh = h * (0.9 + 0.1 * (i % 2))
        box(f"fin{i}", (0.03, 0.6, hh), (x, 0, zb + 0.07 + hh / 2), mat="hull", bevel=0.012, parent=root)
        box(f"fin_core{i}", (0.034, 0.5, 0.012), (x, 0, zb + 0.07 + hh * 0.35), mat="panel", bevel=0.002, parent=root)
        box(f"fin_core2{i}", (0.034, 0.5, 0.012), (x, 0, zb + 0.07 + hh * 0.65), mat="panel", bevel=0.002, parent=root)
        box(f"fin_glow{i}", (0.034, 0.44, 0.022), (x, 0, zb + 0.09), mat="hot", bevel=0.004, parent=root)
        box(f"fin_cap{i}", (0.04, 0.62, 0.02), (x, 0, zb + 0.07 + hh), mat="orange" if i % 3 == 0 else "panel", bevel=0.008, parent=root)
    for k, y in enumerate((-0.2, 0.2)):
        pipe(f"cool{k}", (-span / 2 - 0.02, y, zb + 0.12), (span / 2 + 0.02, y, zb + 0.12), r=0.018, mat="orange" if k else "metal", parent=root)
        for j in range(5 + t):
            torus(f"cool_ring{k}{j}", 0.02, 0.005, (-span / 2 + 0.1 + j * span / (5 + t), y, zb + 0.12), mat="dark", rot=(0, R(90), 0), parent=root)
    # pumps and manifolds at each end
    for sx in (-1, 1):
        cyl(f"pump{sx}", 0.07, 0.12, (sx * 0.88, 0.0, zb + 0.13), mat="hull", bevel=0.025, parent=root)
        torus(f"pump_band{sx}", 0.072, 0.01, (sx * 0.88, 0.0, zb + 0.13), mat="orange", parent=root)
        lamp(f"pump_lamp{sx}", (sx * 0.88, 0.0, zb + 0.2), mat="glow_sparks", r=0.014, parent=root)
        for k, y in enumerate((-0.2, 0.2)):
            pipe(f"pump_pipe{sx}{k}", (sx * 0.88, y * 0.4, zb + 0.12), (sx * 0.81, y, zb + 0.12), r=0.014, mat="metal", parent=root)
    label("rad_label", "RADIATOR", (0.0, -0.462, zb + 0.015), size=0.045, rot=(0, 0, 0), parent=root)


@building
def observatory(root, t):
    """Telescope that finds resource sites: white dome with an opening slit (on a spin_ pivot), telescope poking
    out, side lab block, small antenna array, violet lights."""
    detailed_rect_pad(2, 2, parent=root)
    zb = 0.07
    cx, cy = -0.22, 0.2
    r = (0.38, 0.43, 0.48)[t - 1]
    dh = 0.2
    cyl("drum_base", r + 0.04, 0.05, (cx, cy, zb + 0.025), mat="dark", bevel=0.012, parent=root)
    cyl("drum", r + 0.01, dh, (cx, cy, zb + dh / 2), mat="hull_warm", bevel=0.04, parent=root)
    torus("drum_ring", r + 0.012, 0.014, (cx, cy, zb + dh * 0.55), mat="proofs", parent=root)
    for i in range(10):
        a = R(36 * i)
        window_strip(f"drum_win{i}", 0.07, (cx + math.cos(a) * (r + 0.012), cy + math.sin(a) * (r + 0.012), zb + dh * 0.3), rot=(0, 0, a + R(90)), height=0.03, mat="glow_proofs", parent=root) if i % 3 == 0 else None
    rivets("drum_riv", (cx, cy), r + 0.012, zb + dh * 0.8, n=24, parent=root)
    zd = zb + dh
    sp = empty("spin_dome", (cx, cy, zd), parent=root)
    dome("dome", r, (cx, cy, zd), mat="hull", height=0.9, parent=sp)
    torus("dome_rim", r * 0.99, 0.012, (cx, cy, zd + 0.005), mat="panel", parent=sp)
    # opening slit facing +x at rest
    for k in range(14):
        th = R(5 + k * 6)
        px, pz = math.cos(th) * (r + 0.004), math.sin(th) * (r + 0.004) * 0.9
        box(f"slit{k}", (0.016, 0.1 + 0.0, 0.07), (cx + px, cy, zd + pz), mat="dark", bevel=0.003, rot=(0, -th, 0), parent=sp)
        box(f"slit_edge{k}", (0.02, 0.014, 0.05), (cx + px, cy - 0.055, zd + pz), mat="proofs", bevel=0.002, rot=(0, -th, 0), parent=sp)
        box(f"slit_edge_b{k}", (0.02, 0.014, 0.05), (cx + px, cy + 0.055, zd + pz), mat="proofs", bevel=0.002, rot=(0, -th, 0), parent=sp)
    for k in range(4):
        a = R(90 * k + 180)
        if k == 0:
            continue
        seam(f"dome_seam{k}", (0.005, 0.005, r * 0.8), (cx + math.cos(a) * r * 0.86, cy + math.sin(a) * r * 0.86, zd + r * 0.4), rot=(0, 0, a), parent=sp)
    # telescope barrel poking out of the slit
    th = R(48)
    base = (cx - 0.1, cy, zd + 0.1)
    L = r * 1.0 + 0.1
    tip = (base[0] + math.cos(th) * L, cy, base[2] + math.sin(th) * L)
    pipe("scope", base, tip, r=0.04, mat="hull_warm", parent=sp)
    pipe("scope_inner", base, tip, r=0.043, mat="proofs", parent=sp) if False else None
    for f in (0.35, 0.8):
        p = (base[0] + (tip[0] - base[0]) * f, cy, base[2] + (tip[2] - base[2]) * f)
        torus(f"scope_ring{int(f * 10)}", 0.043, 0.008, p, mat="proofs", rot=(0, R(90) - th, 0), parent=sp)
    pipe("scope_hood", (tip[0], cy, tip[2]), (tip[0] + math.cos(th) * 0.05, cy, tip[2] + math.sin(th) * 0.05), r=0.05, mat="hull", parent=sp)
    sphere("scope_lens", 0.036, (tip[0] + math.cos(th) * 0.04, cy, tip[2] + math.sin(th) * 0.04), mat="glow_proofs", scale=(1, 1, 1), segments=12, parent=sp)
    pipe("scope_mount", (base[0] - 0.02, cy, zd), (base[0] + 0.02, cy, base[2]), r=0.03, mat="metal", parent=sp)
    # side lab block(s)
    lx, ly = 0.45, -0.4
    box("lab", (0.5, 0.34, 0.2), (lx, ly, zb + 0.1), mat="hull_warm", bevel=0.055, parent=root)
    for k in range(3):
        window_strip(f"lab_win{k}", 0.1, (lx - 0.15 + k * 0.15, ly - 0.172, zb + 0.12), height=0.06, mat="glow_proofs", parent=root)
    seam("lab_seam", (0.006, 0.34, 0.14), (lx + 0.12, ly, zb + 0.1), parent=root)
    box("lab_stripe", (0.502, 0.342, 0.025), (lx, ly, zb + 0.05), mat="proofs", bevel=0.005, parent=root)
    vent("lab_vent", (lx + 0.26, ly, zb + 0.1), w=0.12, h=0.05, facing="x", parent=root)
    box("lab_door", (0.07, 0.015, 0.12), (lx + 0.18, ly - 0.175, zb + 0.07), mat="panel", bevel=0.01, parent=root)
    pipe("lab_tunnel", (lx - 0.25, ly + 0.1, zb + 0.12), (cx + r * 0.7, cy - r * 0.7, zb + 0.12), r=0.05, mat="panel", parent=root)
    label("obs_label", "OBSERVATORY", (lx, ly - 0.176, zb + 0.18), size=0.035, parent=root)
    rocks("obs_rocks", [(0.8, 0.5, 0.025), (-0.8, -0.6, 0.02)], parent=root)
    # antenna array
    na = (2, 3, 4)[t - 1]
    for i in range(na):
        ax_, ay_ = 0.35 + (i % 2) * 0.28, 0.3 + (i // 2) * 0.28 if na > 2 else 0.3 + i * 0.3
        if na > 2:
            ax_, ay_ = 0.38 + (i % 2) * 0.3, 0.15 + (i // 2) * 0.32
        cyl(f"ant_base{i}", 0.04, 0.03, (ax_, ay_, zb + 0.015), mat="dark", bevel=0.006, verts=12, parent=root)
        cyl(f"ant_pole{i}", 0.012, 0.18, (ax_, ay_, zb + 0.1), mat="metal", bevel=0.002, verts=8, parent=root)
        dish(f"ant_dish{i}", 0.07, 0.03, (ax_, ay_, zb + 0.22), mat="hull", rot=(R(-30), R(20 * i), 0), parent=root)
        lamp(f"ant_lamp{i}", (ax_, ay_, zb + 0.29), mat="glow_proofs", r=0.01, parent=root)
    if t >= 2:
        cyl("dome2_drum", 0.12, 0.1, (0.65, 0.65, zb + 0.05), mat="hull_warm", bevel=0.02, parent=root)
        dome("dome2", 0.12, (0.65, 0.65, zb + 0.1), mat="hull", height=0.8, parent=root)
        box("dome2_slit", (0.03, 0.04, 0.1), (0.65 + 0.115, 0.65, zb + 0.17), mat="dark", bevel=0.004, parent=root)
        torus("dome2_ring", 0.123, 0.008, (0.65, 0.65, zb + 0.08), mat="glow_proofs", parent=root)
    if t >= 3:
        box("lab2", (0.34, 0.28, 0.16), (-0.7, -0.5, zb + 0.08), mat="hull_warm", bevel=0.05, parent=root)
        window_strip("lab2_win", 0.2, (-0.7, -0.644, zb + 0.1), height=0.05, mat="glow_proofs", parent=root)
        cyl("tank", 0.07, 0.16, (-0.7, -0.15, zb + 0.08), mat="hull", bevel=0.025, parent=root)
        torus("tank_ring", 0.072, 0.01, (-0.7, -0.15, zb + 0.1), mat="proofs", parent=root)
        pipe("tank_pipe", (-0.7, -0.22, zb + 0.1), (-0.7, -0.36, zb + 0.1), r=0.012, mat="metal", parent=root)
        for k in range(3):
            lamp(f"lab2_lamp{k}", (-0.82 + k * 0.12, -0.64, zb + 0.18), mat="glow_proofs", r=0.01, parent=root)


@building
def fusion(root, t):
    """Helium-3 fusion reactor (tokamak): a big torus with a glowing pink-orange plasma ring visible between the
    magnet coils, coolant towers, He-3 tanks, gold lights."""
    detailed_rect_pad(2, 2, parent=root)
    zb = 0.07
    R0 = (0.46, 0.5, 0.52)[t - 1]
    zc = zb + 0.3
    cx, cy = 0.0, 0.05
    # support: leg ring and base
    cyl("base_drum", 0.38, 0.1, (cx, cy, zb + 0.05), mat="hull_warm", bevel=0.03, parent=root)
    cyl("base_plate", 0.42, 0.04, (cx, cy, zb + 0.02), mat="dark", bevel=0.01, parent=root)
    for i in range(8):
        a = R(45 * i + 22)
        pipe(f"leg{i}", (cx + math.cos(a) * 0.3, cy + math.sin(a) * 0.3, zb + 0.1), (cx + math.cos(a) * R0, cy + math.sin(a) * R0, zc - 0.05), r=0.02, mat="metal", parent=root)
    torus("plasma", R0, 0.1, (cx, cy, zc), mat="plasma", parent=root)
    torus("plasma_core", R0, 0.05, (cx, cy, zc), mat="glow_sparks", parent=root)
    # inner and outer shell rings (the vessel walls), thin so the plasma shows
    torus("vessel_in", R0 - 0.115, 0.022, (cx, cy, zc), mat="hull", parent=root)
    torus("vessel_out", R0 + 0.115, 0.022, (cx, cy, zc), mat="hull", parent=root)
    torus("vessel_top", R0, 0.022, (cx, cy, zc + 0.125), mat="hull", parent=root)
    torus("vessel_bot", R0, 0.022, (cx, cy, zc - 0.125), mat="hull", parent=root)
    nc = {1: 8, 2: 12, 3: 16}[t]
    for i in range(nc):
        a = 2 * math.pi * i / nc
        px, py = cx + math.cos(a) * R0, cy + math.sin(a) * R0
        torus(f"coil{i}", 0.17, 0.028, (px, py, zc), mat="hull" if i % 2 else "orange", rot=(R(90), 0, a), parent=root)
        torus(f"coil_in{i}", 0.17, 0.012, (px, py, zc), mat="metal", rot=(R(90), 0, a), parent=root) if False else None
        # glowing gold tick on the coil's outer rim
        sphere(f"coil_lamp{i}", 0.014, (cx + math.cos(a) * (R0 + 0.2), cy + math.sin(a) * (R0 + 0.2), zc + 0.0), mat="glow_sparks", segments=8, parent=root) if i % 2 == 0 else None
    # central solenoid column
    cyl("column", 0.17, 0.5, (cx, cy, zb + 0.32), mat="hull", bevel=0.05, parent=root)
    for k in range(4):
        torus(f"column_ring{k}", 0.172, 0.012, (cx, cy, zb + 0.2 + k * 0.1), mat="glow_sparks", parent=root)
    dome("column_top", 0.16, (cx, cy, zb + 0.57), mat="hull_warm", height=0.5, parent=root)
    lamp("column_lamp", (cx, cy, zb + 0.66), mat="glow_sparks", r=0.018, parent=root)
    # cooling towers
    towers = {1: [(0.7, 0.7)], 2: [(0.72, 0.72), (-0.72, 0.72)], 3: [(0.72, 0.72), (-0.72, 0.72), (0.0, 0.84)]}[t]
    for i, (x, y) in enumerate(towers):
        hh = 0.34 + 0.04 * t
        cyl(f"tower{i}", 0.12, hh, (x, y, zb + hh / 2), mat="hull", r2=0.085, bevel=0.025, parent=root)
        torus(f"tower_lip{i}", 0.087, 0.012, (x, y, zb + hh), mat="panel", parent=root)
        cyl(f"tower_steam{i}", 0.075, 0.01, (x, y, zb + hh - 0.01), mat="frost", bevel=0.002, parent=root)
        torus(f"tower_band{i}", 0.118, 0.01, (x, y, zb + hh * 0.3), mat="sparks", parent=root)
        pipe(f"tower_pipe{i}", (x - (0.1 if x > 0 else -0.1) * 0.7, y - 0.08, zb + 0.14), (cx + math.cos(math.atan2(y - cy, x - cx)) * (R0 + 0.12), cy + math.sin(math.atan2(y - cy, x - cx)) * (R0 + 0.12), zc - 0.08), r=0.025, mat="metal", parent=root)
    # He-3 tanks (white with gold bands) at the front
    nt = t + 1
    for i in range(nt):
        tx = 0.35 + (i % 2) * 0.28 + (0.18 if nt > 2 else 0.0) * (i // 2)
        ty = -0.68
        tx = -0.2 + i * 0.32 if nt > 1 else 0.3
        tx = 0.2 + i * 0.28 if nt <= 2 else -0.0 + i * 0.28 - 0.1
        sphere(f"he_tank{i}", 0.12, (tx + 0.1, ty, zb + 0.17), mat="hull", parent=root)
        torus(f"he_band{i}", 0.121, 0.012, (tx + 0.1, ty, zb + 0.17), mat="sparks", parent=root)
        for k in range(3):
            a = R(120 * k + 30)
            pipe(f"he_leg{i}{k}", (tx + 0.1 + math.cos(a) * 0.08, ty + math.sin(a) * 0.08, zb + 0.12), (tx + 0.1 + math.cos(a) * 0.1, ty + math.sin(a) * 0.1, zb + 0.015), r=0.01, mat="metal", parent=root)
        label(f"he_lbl{i}", "He3", (tx + 0.1, ty - 0.121, zb + 0.17), size=0.04, parent=root)
        pipe(f"he_pipe{i}", (tx + 0.1, ty + 0.1, zb + 0.22), (tx + 0.1 * 0.0, -0.4, zc - 0.15), r=0.014, mat="metal", parent=root)
        lamp(f"he_lamp{i}", (tx + 0.1, ty, zb + 0.3), mat="glow_sparks", r=0.012, parent=root)
    box("control", (0.3, 0.2, 0.15), (-0.7, -0.62, zb + 0.075), mat="hull_warm", bevel=0.04, parent=root)
    window_strip("control_win", 0.2, (-0.7, -0.722, zb + 0.1), height=0.05, mat="glow_sparks", parent=root)
    vent("control_vent", (-0.55, -0.62, zb + 0.07), w=0.1, h=0.05, facing="x", parent=root)
    warning_sign("fus_warn", -0.7, -0.725, zb + 0.04, R(-90), root, 0.05)


@building
def concentrator(root, t):
    """Solar concentrator: a big parabolic mirror dish on a sun_ pivot with a glowing hot receiver at its focus,
    a boiler block and pipes."""
    detailed_rect_pad(2, 2, parent=root)
    zb = 0.07
    r = (0.55, 0.68, 0.78)[t - 1]
    cx, cy, cz = -0.1, 0.1, zb + 0.5
    beta = R(50)
    n = (math.sin(beta), 0.0, math.cos(beta))
    cyl("pivot_base", 0.14, 0.06, (cx, cy, zb + 0.03), mat="dark", bevel=0.012, parent=root)
    cyl("pivot_post", 0.06, 0.34, (cx, cy, zb + 0.23), mat="hull", bevel=0.02, parent=root)
    torus("pivot_ring", 0.062, 0.01, (cx, cy, zb + 0.15), mat="orange", parent=root)
    for k in range(3):
        a = R(120 * k + 30)
        pipe(f"post_brace{k}", (cx, cy, zb + 0.3), (cx + math.cos(a) * 0.18, cy + math.sin(a) * 0.18, zb + 0.06), r=0.012, mat="metal", parent=root)
    sun = empty("sun_dish", (cx, cy, cz), parent=root)
    cyl("hub", 0.06, 0.12, (cx, cy, cz), mat="dark", bevel=0.015, rot=(R(90), 0, 0), parent=sun)
    dc = (cx + n[0] * 0.0, cy, cz + 0.1)
    dish("mirror", r, 0.2 + 0.05 * t, dc, mat="hull", rot=(0, beta, 0), parent=sun)
    dish("mirror_inner", r * 0.97, 0.2 + 0.05 * t, (dc[0] + n[0] * 0.012, dc[1], dc[2] + n[2] * 0.012), mat="ice", rot=(0, beta, 0), parent=sun)
    rim = torus("mirror_rim", r, 0.012, (dc[0] + n[0] * (0.1 + 0.025 * t), dc[1], dc[2] + n[2] * (0.1 + 0.025 * t)), mat="orange", rot=(0, beta, 0), parent=sun)
    # focus receiver
    F = 0.5 + 0.1 * t
    foc = (cx + n[0] * F, cy, cz + 0.1 + n[2] * F)
    for k in range(4):
        a = R(90 * k + 45)
        # points on the rim circle: in the plane perpendicular to n
        v1 = (math.cos(beta), 0, -math.sin(beta))
        v2 = (0, 1, 0)
        rp = (dc[0] + n[0] * (0.1 + 0.025 * t) + (v1[0] * math.cos(a) + v2[0] * math.sin(a)) * r,
              dc[1] + (v1[1] * math.cos(a) + v2[1] * math.sin(a)) * r,
              dc[2] + n[2] * (0.1 + 0.025 * t) + (v1[2] * math.cos(a) + v2[2] * math.sin(a)) * r)
        pipe(f"strut{k}", rp, foc, r=0.01, mat="metal", parent=sun)
    sphere("receiver_glow", 0.05, foc, mat="hot", segments=16, parent=sun)
    sphere("receiver_core", 0.03, foc, mat="glow_sparks", segments=12, parent=sun)
    cyl("receiver_cup", 0.06, 0.05, (foc[0] - n[0] * 0.05, foc[1], foc[2] - n[2] * 0.05), mat="dark", bevel=0.01, verts=16, rot=(0, beta, 0), parent=sun)
    # boiler block with pipes
    bx, by = 0.55, 0.62
    box("boiler_base", (0.5, 0.36, 0.06), (bx, by, zb + 0.03), mat="dark", bevel=0.012, parent=root)
    cyl("boiler", 0.13, 0.4, (bx - 0.1, by, zb + 0.17 + 0.03), mat="hull", bevel=0.05, rot=(0, R(90), 0), parent=root).scale = (0.9, 1, 1)
    torus("boiler_band", 0.13, 0.012, (bx - 0.1, by, zb + 0.2), mat="orange", rot=(0, R(90), 0), parent=root)
    cyl("steam_dome", 0.07, 0.12, (bx + 0.1, by, zb + 0.14), mat="hull_warm", bevel=0.025, parent=root)
    dome("steam_top", 0.07, (bx + 0.1, by, zb + 0.2), mat="hull_warm", height=0.6, parent=root)
    lamp("boiler_lamp", (bx + 0.1, by, zb + 0.27), mat="glow_sparks", r=0.014, parent=root)
    label("boiler_lbl", "BOILER", (bx - 0.1, by - 0.135, zb + 0.2), size=0.04, parent=root)
    pipe("pipe_a", (cx + 0.07, cy - 0.07, zb + 0.28), (bx - 0.3, by + 0.1, zb + 0.28), r=0.022, mat="orange", parent=root)
    pipe("pipe_b", (bx - 0.3, by + 0.1, zb + 0.28), (bx - 0.28, by, zb + 0.28), r=0.022, mat="orange", parent=root)
    pipe("pipe_c", (cx + 0.05, cy - 0.1, zb + 0.18), (bx - 0.3, by + 0.14, zb + 0.18), r=0.016, mat="metal", parent=root)
    nb = t
    for i in range(nb):
        cyl(f"cap{i}", 0.05, 0.14, (-0.75 + i * 0.12, -0.7, zb + 0.07 + 0.01), mat="hull", bevel=0.02, verts=14, parent=root)
        torus(f"cap_ring{i}", 0.052, 0.008, (-0.75 + i * 0.12, -0.7, zb + 0.12), mat="glow_sparks", parent=root)
    box("transformer", (0.2, 0.16, 0.12), (-0.62, -0.45, zb + 0.06), mat="hull_warm", bevel=0.03, parent=root)
    vent("tr_vent", (-0.62, -0.531, zb + 0.06), w=0.12, h=0.05, facing="-y", parent=root)
    rocks("conc_rocks", [(0.8, 0.7, 0.03), (-0.8, 0.0, 0.025)], parent=root)


def rocket(root, name, x, y, z0, r, h, detail=True):
    """A chunky toy rocket standing upright: white body, orange nose and fins, cyan porthole, engine bells."""
    cyl(f"{name}_body", r, h * 0.7, (x, y, z0 + h * 0.15 + h * 0.35), mat="hull", bevel=r * 0.3, verts=28, parent=root)
    cyl(f"{name}_nose", r, h * 0.2, (x, y, z0 + h * 0.15 + h * 0.7 + h * 0.1), mat="orange", r2=r * 0.12, bevel=r * 0.1, verts=28, parent=root)
    sphere(f"{name}_tip", r * 0.16, (x, y, z0 + h * 0.15 + h * 0.9), mat="orange", segments=12, parent=root)
    cyl(f"{name}_skirt", r * 1.02, h * 0.12, (x, y, z0 + h * 0.15 + h * 0.06), mat="dark", bevel=r * 0.08, verts=28, parent=root)
    torus(f"{name}_band", r * 1.01, r * 0.07, (x, y, z0 + h * 0.15 + h * 0.5), mat="orange", parent=root)
    torus(f"{name}_band2", r * 1.01, r * 0.05, (x, y, z0 + h * 0.15 + h * 0.2), mat="bits", parent=root)
    a = R(-55)
    px, py = x + math.cos(a) * r, y + math.sin(a) * r
    cyl(f"{name}_port_ring", r * 0.3, 0.014, (px, py, z0 + h * 0.15 + h * 0.62), mat="metal", bevel=0.004, verts=16, rot=(R(90), 0, a + R(90)), parent=root)
    sphere(f"{name}_port", r * 0.24, (px + math.cos(a) * 0.004, py + math.sin(a) * 0.004, z0 + h * 0.15 + h * 0.62), mat="glow_bits", scale=(0.5, 1, 1), segments=12, parent=root).rotation_euler = (0, 0, a)
    for k in range(4):
        ang = R(90 * k + 45)
        fx, fy = x + math.cos(ang) * (r + 0.03), y + math.sin(ang) * (r + 0.03)
        box(f"{name}_fin{k}", (r * 0.9, 0.022, h * 0.2), (fx, fy, z0 + h * 0.15 + h * 0.12), mat="orange", bevel=0.008, rot=(0, 0, ang), parent=root)
        cyl(f"{name}_bell{k}", r * 0.17, h * 0.1, (x + math.cos(ang) * r * 0.45, y + math.sin(ang) * r * 0.45, z0 + h * 0.08), mat="metal", r2=r * 0.28, bevel=0.005, verts=12, parent=root)
    if detail:
        for k in range(4):
            ang = R(90 * k + 10)
            seam(f"{name}_seam{k}", (0.005, 0.005, h * 0.25), (x + math.cos(ang) * r, y + math.sin(ang) * r, z0 + h * 0.15 + h * 0.4), parent=root)
        rivets(f"{name}_riv", (x, y), r * 1.0, z0 + h * 0.15 + h * 0.56, n=16, r=0.006, parent=root)


def gantry(root, name, x, y, z0, w, h, arms=(), mat="orange", rocket_xy=None, arm_z=()):
    """A lattice tower: four posts, ring braces and X braces, a lamp on top, swing arms to the rocket."""
    h2 = w / 2
    for sx in (-1, 1):
        for sy in (-1, 1):
            box(f"{name}_post{sx}{sy}", (0.03, 0.03, h), (x + sx * h2, y + sy * h2, z0 + h / 2), mat=mat, bevel=0.008, parent=root)
    n = max(3, int(h / 0.16))
    for k in range(n + 1):
        z = z0 + k * h / n
        for (ax, ay, bx, by) in ((-h2, -h2, h2, -h2), (h2, -h2, h2, h2), (h2, h2, -h2, h2), (-h2, h2, -h2, -h2)):
            pipe(f"{name}_ring{k}_{ax}{ay}{bx}", (x + ax, y + ay, z), (x + bx, y + by, z), r=0.005, mat="metal", parent=root)
        if k < n:
            z2 = z0 + (k + 1) * h / n
            for sgn, (ax, ay, bx, by) in enumerate(((-h2, -h2, h2, -h2), (h2, -h2, h2, h2))):
                pipe(f"{name}_x{k}_{sgn}", (x + ax, y + ay, z), (x + bx, y + by, z2), r=0.005, mat="dark", parent=root)
    box(f"{name}_top", (w + 0.05, w + 0.05, 0.03), (x, y, z0 + h), mat="hull", bevel=0.01, parent=root)
    lamp(f"{name}_lamp", (x, y, z0 + h + 0.03), mat="glow_sparks", r=0.018, parent=root)
    if rocket_xy:
        for k, az in enumerate(arm_z):
            pipe(f"{name}_arm{k}", (x + h2, y, az), (rocket_xy[0] - 0.12, rocket_xy[1], az), r=0.012, mat="hull", parent=root)
            cyl(f"{name}_clamp{k}", 0.03, 0.04, (rocket_xy[0] - 0.12, rocket_xy[1], az), mat="dark", bevel=0.005, verts=10, rot=(0, R(90), 0), parent=root)
            lamp(f"{name}_armlamp{k}", (rocket_xy[0] - 0.12, rocket_xy[1], az + 0.04), mat="glow_bits", r=0.01, parent=root)


@building
def launch_pad(root, t):
    """Rocket launch pad: a pad with a flame trench and a gantry tower beside a chunky toy-like rocket. Tier 2 has a
    bigger rocket and taller gantry; tier 3 adds a second, smaller rocket on a side pad."""
    detailed_rect_pad(2, 2, parent=root)
    zb = 0.07
    rx, ry = 0.15, 0.1
    rr = (0.12, 0.14, 0.15)[t - 1]
    rh = (0.7, 0.95, 1.1)[t - 1]
    # launch table with flame trench
    box("table", (0.62, 0.62, 0.1), (rx, ry, zb + 0.05), mat="hull_warm", bevel=0.03, parent=root)
    box("trench", (0.22, 0.95, 0.04), (rx, ry - 0.2, zb + 0.095), mat="rubber", bevel=0.01, parent=root)
    box("trench_glow", (0.1, 0.5, 0.012), (rx, ry - 0.4, zb + 0.098), mat="glow_sparks" if False else "dark", bevel=0.004, parent=root)
    for sx in (-1, 1):
        box(f"trench_wall{sx}", (0.03, 0.95, 0.06), (rx + sx * 0.125, ry - 0.2, zb + 0.1), mat="metal", bevel=0.008, parent=root)
    hazard("trench_haz", rx - 0.3, rx + 0.3, ry - 0.315, zb + 0.06, n=8, h=0.03, d=0.004, parent=root)
    for k in range(4):
        a = R(90 * k + 45)
        box(f"clamp{k}", (0.07, 0.03, 0.06), (rx + math.cos(a) * (rr + 0.04), ry + math.sin(a) * (rr + 0.04), zb + 0.13), mat="dark", bevel=0.008, rot=(0, 0, a), parent=root)
        lamp(f"table_lamp{k}", (rx + math.cos(a) * 0.28, ry + math.sin(a) * 0.28, zb + 0.105), mat="glow_bits" if k % 2 else "glow_sparks", r=0.012, parent=root)
    rocket(root, "rocket", rx, ry, zb + 0.1, rr, rh)
    # gantry beside it
    gh = (0.8, 1.05, 1.2)[t - 1]
    gx, gy = rx - 0.55, ry + 0.02
    box("gantry_base", (0.34, 0.34, 0.05), (gx, gy, zb + 0.025), mat="dark", bevel=0.01, parent=root)
    gantry(root, "gantry", gx, gy, zb + 0.05, 0.2, gh, rocket_xy=(rx, ry), arm_z=(zb + 0.1 + rh * 0.45, zb + 0.1 + rh * 0.75) if t > 1 else (zb + 0.1 + rh * 0.55,))
    # fuel tanks and control bunker
    tank_h("lp_tank", -0.6, -0.65, zb + 0.09, 0.3, 0.075, along="x", mat="hull", band="orange", parent=root)
    tank_h("lp_tank2", -0.2, -0.75, zb + 0.09, 0.26, 0.065, along="x", mat="hull", band="bits", parent=root)
    pipe("lp_pipe", (-0.45, -0.65, zb + 0.1), (gx, gy - 0.1, zb + 0.1), r=0.018, mat="metal", parent=root)
    pipe("lp_pipe2", (gx, gy - 0.1, zb + 0.1), (gx, gy - 0.1, zb + 0.4), r=0.014, mat="metal", parent=root)
    box("bunker", (0.34, 0.24, 0.12), (0.72, -0.55, zb + 0.06), mat="hull_warm", bevel=0.04, parent=root)
    window_strip("bunker_win", 0.22, (0.72, -0.672, zb + 0.08), height=0.04, mat="glow_bits", parent=root)
    label("lp_label", "LAUNCH", (0.72, -0.674, zb + 0.03), size=0.04, parent=root)
    # lightning mast
    pipe("mast", (0.75, 0.55, zb), (0.75, 0.55, zb + 0.5), r=0.01, mat="metal", parent=root)
    lamp("mast_lamp", (0.75, 0.55, zb + 0.52), mat="glow_sparks", r=0.014, parent=root)
    if t >= 3:
        box("pad2", (0.46, 0.46, 0.06), (0.62, 0.3, zb + 0.03), mat="hull_warm", bevel=0.02, parent=root)
        cyl("pad2_ring", 0.17, 0.01, (0.62, 0.3, zb + 0.065), mat="dark", bevel=0.003, parent=root)
        torus("pad2_glow", 0.16, 0.007, (0.62, 0.3, zb + 0.07), mat="glow_bits", parent=root)
        rocket(root, "rocket2", 0.62, 0.3, zb + 0.06, 0.07, 0.45, detail=False)
        gantry(root, "gantry2", 0.62 + 0.22, 0.3 + 0.1, zb + 0.06, 0.1, 0.5, rocket_xy=None)
    for k in range(3):
        crate(f"lp_crate{k}", (-0.8 + k * 0.1, 0.7, zb), s=0.07, parent=root, rot=k)


@building
def flux_tap(root, t):
    """Taps the Io-Jupiter flux tube (Jupiter): a tall spire with stacked coil rings and a glowing arc at the top,
    braced by struts."""
    detailed_rect_pad(2, 2, parent=root)
    zb = 0.07
    H = (0.95, 1.2, 1.45)[t - 1]
    cx, cy = 0.0, 0.0
    cyl("base", 0.3, 0.1, (cx, cy, zb + 0.05), mat="hull_warm", bevel=0.04, verts=8, parent=root)
    cyl("base_up", 0.22, 0.08, (cx, cy, zb + 0.14), mat="hull", bevel=0.03, verts=8, parent=root)
    torus("base_glow", 0.3, 0.012, (cx, cy, zb + 0.095), mat="glow_proofs", parent=root)
    cyl("spire", 0.1, H, (cx, cy, zb + 0.15 + H / 2), mat="hull", r2=0.035, bevel=0.015, verts=16, parent=root)
    nr = {1: 5, 2: 7, 3: 9}[t]
    for k in range(nr):
        f = (k + 0.7) / (nr + 0.5)
        rr = 0.19 * (1 - f * 0.75)
        z = zb + 0.22 + f * (H - 0.1)
        torus(f"coil{k}", rr, 0.022 * (1 - f * 0.4), (cx, cy, z), mat="glow_proofs" if k % 2 == 0 else "orange", parent=root)
        torus(f"coil_core{k}", rr, 0.01, (cx, cy, z + 0.03), mat="metal", parent=root)
        for j in range(3):
            a = R(120 * j + 20 * k)
            pipe(f"coil_stay{k}{j}", (cx + math.cos(a) * rr, cy + math.sin(a) * rr, z), (cx + math.cos(a) * rr * 0.4, cy + math.sin(a) * rr * 0.4, z + 0.04), r=0.006, mat="dark", parent=root)
    top = zb + 0.15 + H
    # twin electrodes and the arc
    for sx in (-1, 1):
        pipe(f"prong{sx}", (cx, cy, top - 0.05), (cx + sx * 0.08, cy, top + 0.1), r=0.011, mat="metal", parent=root)
        sphere(f"prong_tip{sx}", 0.022, (cx + sx * 0.08, cy, top + 0.11), mat="glow_sparks", segments=10, parent=root)
    pts = [(-0.08, 0.0), (-0.04, 0.03), (0.0, -0.025), (0.04, 0.03), (0.08, 0.0)]
    for i in range(len(pts) - 1):
        a, b = pts[i], pts[i + 1]
        pipe(f"arc{i}", (cx + a[0], cy, top + 0.11 + a[1]), (cx + b[0], cy, top + 0.11 + b[1]), r=0.007, mat="glow_bits", parent=root)
    sphere("arc_glow", 0.035, (cx, cy, top + 0.12), mat="glow_proofs", segments=12, parent=root)
    sphere("top_cap", 0.04, (cx, cy, top), mat="hull", segments=12, parent=root)
    # struts bracing the spire down to anchor blocks
    ns = {1: 4, 2: 6, 3: 8}[t]
    for k in range(ns):
        a = R(360 * k / ns + 22)
        ax_, ay_ = cx + math.cos(a) * 0.75, cy + math.sin(a) * 0.75
        pipe(f"strut{k}", (cx, cy, zb + 0.15 + H * 0.58), (ax_, ay_, zb + 0.06), r=0.012, mat="metal", parent=root)
        pipe(f"strut_lo{k}", (cx + math.cos(a) * 0.1, cy + math.sin(a) * 0.1, zb + 0.15 + H * 0.3), (ax_, ay_, zb + 0.06), r=0.008, mat="dark", parent=root) if t > 1 else None
        box(f"anchor{k}", (0.11, 0.11, 0.08), (ax_, ay_, zb + 0.04), mat="hull_warm", bevel=0.02, rot=(0, 0, a), parent=root)
        lamp(f"anchor_lamp{k}", (ax_, ay_, zb + 0.09), mat="glow_sparks" if k % 2 else "glow_proofs", r=0.012, parent=root)
    # capacitor banks
    for i in range(t + 1):
        x = -0.35 + i * 0.28 if t > 0 else 0
        cyl(f"cap{i}", 0.06, 0.16, (x - 0.1, -0.6, zb + 0.08), mat="hull", bevel=0.02, verts=16, parent=root)
        torus(f"cap_ring{i}", 0.062, 0.01, (x - 0.1, -0.6, zb + 0.12), mat="glow_proofs", parent=root)
        cable(f"cap_cable{i}_", (x - 0.1, -0.55, zb + 0.15), (cx - 0.1 + 0.0, -0.3, zb + 0.15), sag=0.02, r=0.01, segments=4, parent=root)
    if t >= 3:
        for sx in (-1, 1):
            cyl(f"mini{sx}", 0.05, 0.4, (sx * 0.6, 0.45, zb + 0.2), mat="hull", r2=0.025, bevel=0.01, verts=12, parent=root)
            for k in range(3):
                torus(f"mini_coil{sx}{k}", 0.075 - k * 0.012, 0.012, (sx * 0.6, 0.45, zb + 0.13 + k * 0.1), mat="glow_sparks", parent=root)
            sphere(f"mini_tip{sx}", 0.025, (sx * 0.6, 0.45, zb + 0.42), mat="glow_proofs", segments=10, parent=root)
    label("flux_label", "IO FLUX", (0.55, -0.9, zb + 0.015), size=0.05, rot=(0, 0, 0), parent=root)


# ---------------------------------------------------------------------------------------------
# Great projects (stage 1, 2, 3 = construction stages)

def beam(name, a, b, w=0.03, mat="orange", parent=None, bevel=0.006):
    """A square-section beam from a to b."""
    from mathutils import Vector
    a, b = Vector(a), Vector(b)
    d = b - a
    obj = box(name, (w, w, d.length), (a + b) / 2, mat=mat, bevel=bevel, parent=None)
    obj.rotation_mode = "QUATERNION"
    obj.rotation_quaternion = Vector((0, 0, 1)).rotation_difference(d.normalized())
    if parent is not None:
        from kit import set_parent
        set_parent(obj, parent)
    return obj


def crane(root, name, x, y, z0, h, jib=0.35, yaw=0.0, boom_to=None):
    """A little tower crane: lattice mast, jib with counterweight, cable and hook block, cab light."""
    c, s = math.cos(yaw), math.sin(yaw)
    box(f"{name}_base", (0.14, 0.14, 0.04), (x, y, z0 + 0.02), mat="dark", bevel=0.01, parent=root)
    for sx in (-1, 1):
        for sy in (-1, 1):
            box(f"{name}_leg{sx}{sy}", (0.018, 0.018, h), (x + sx * 0.035, y + sy * 0.035, z0 + 0.04 + h / 2), mat="yellow", bevel=0.004, parent=root)
    nb = max(2, int(h / 0.1))
    for k in range(nb):
        z = z0 + 0.04 + (k + 0.5) * h / nb
        pipe(f"{name}_x{k}", (x - 0.035, y - 0.035, z - h / nb / 2), (x + 0.035, y - 0.035, z + h / nb / 2), r=0.004, mat="dark", parent=root)
        pipe(f"{name}_y{k}", (x + 0.035, y - 0.035, z - h / nb / 2), (x + 0.035, y + 0.035, z + h / nb / 2), r=0.004, mat="dark", parent=root)
    zt = z0 + 0.04 + h
    box(f"{name}_cab", (0.07, 0.06, 0.05), (x, y, zt + 0.03), mat="hull", bevel=0.012, parent=root)
    box(f"{name}_cab_win", (0.03, 0.062, 0.025), (x + c * 0.03, y + s * 0.03, zt + 0.035), mat="glow_sparks", bevel=0.004, rot=(0, 0, yaw), parent=root)
    jx, jy = x + c * jib, y + s * jib
    beam(f"{name}_jib", (x - c * 0.04, y - s * 0.04, zt + 0.07), (jx, jy, zt + 0.07), w=0.022, mat="yellow", parent=root)
    beam(f"{name}_jib_low", (x - c * 0.04, y - s * 0.04, zt + 0.045), (jx, jy, zt + 0.062), w=0.012, mat="dark", parent=root, bevel=0.002)
    box(f"{name}_cw", (0.06, 0.05, 0.05), (x - c * 0.12, y - s * 0.12, zt + 0.05), mat="dark", bevel=0.01, rot=(0, 0, yaw), parent=root)
    pipe(f"{name}_cable", (jx - c * 0.04, jy - s * 0.04, zt + 0.07), (jx - c * 0.04, jy - s * 0.04, zt - 0.12), r=0.003, mat="dark", parent=root)
    box(f"{name}_hook", (0.03, 0.03, 0.03), (jx - c * 0.04, jy - s * 0.04, zt - 0.125), mat="red", bevel=0.006, parent=root)
    lamp(f"{name}_lamp", (x, y, zt + 0.12), mat="glow_sparks", r=0.012, parent=root)
    pipe(f"{name}_apex", (x, y, zt + 0.06), (x, y, zt + 0.11), r=0.006, mat="yellow", parent=root)


def scaffold(root, name, x0, x1, y, z0, z1, depth=0.12, bays=None, mat="yellow"):
    """A scaffold along x: posts, ledgers and X braces on one face, plus a plank deck."""
    n = bays or max(1, int(abs(x1 - x0) / 0.2))
    for i in range(n + 1):
        x = x0 + (x1 - x0) * i / n
        for sy in (-1, 1):
            pipe(f"{name}_p{i}_{sy}", (x, y + sy * depth / 2, z0), (x, y + sy * depth / 2, z1), r=0.007, mat=mat, parent=root)
    for lvl in (0.5, 1.0):
        z = z0 + (z1 - z0) * lvl
        for sy in (-1, 1):
            pipe(f"{name}_l{lvl}_{sy}", (x0, y + sy * depth / 2, z), (x1, y + sy * depth / 2, z), r=0.005, mat=mat, parent=root)
    for i in range(n):
        xa, xb = x0 + (x1 - x0) * i / n, x0 + (x1 - x0) * (i + 1) / n
        pipe(f"{name}_x{i}", (xa, y - depth / 2, z0), (xb, y - depth / 2, z1), r=0.004, mat="dark", parent=root)
    box(f"{name}_deck", (abs(x1 - x0), depth, 0.01), ((x0 + x1) / 2, y, z0 + (z1 - z0) * 0.5), mat="metal", bevel=0.002, parent=root)


@building
def mass_driver(root, t):
    """Electromagnetic launch rail (the Moon's great project): a long rail along X rising toward one end, ringed with
    coil hoops and capacitor banks. Stage 1: foundations and the first third with cranes. Stage 2: most of the rail
    and coils. Stage 3: complete, glowing coils and a launch carriage."""
    detailed_rect_pad(3, 1, parent=root)
    zb = 0.07
    X0, X1 = -1.35, 1.35
    z_lo, z_hi = zb + 0.17, zb + 0.5
    slope = math.atan2(z_hi - z_lo, X1 - X0)

    def rz(x):
        return z_lo + (x - X0) / (X1 - X0) * (z_hi - z_lo)

    xend = {1: X0 + 0.9, 2: X0 + 2.15, 3: X1}[t]
    # foundation piers all along the way (the future supports), with rebar stubs where nothing is built yet
    px = [X0 + 0.1 + 0.3 * i for i in range(10)]
    for i, x in enumerate(px):
        box(f"pier{i}", (0.1, 0.2, 0.05), (x, 0.0, zb + 0.025), mat="dark", bevel=0.01, parent=root)
        if x <= xend + 0.05:
            h = rz(x) - zb - 0.03
            box(f"pillar{i}", (0.07, 0.12, h), (x, 0.0, zb + 0.05 + (h - 0.05) / 2), mat="hull", bevel=0.015, parent=root)
            box(f"pillar_cap{i}", (0.11, 0.18, 0.03), (x, 0.0, rz(x) - 0.04), mat="metal", bevel=0.008, parent=root)
            if i % 2 == 0:
                window_strip(f"pillar_glow{i}", 0.05, (x, -0.062, zb + 0.12), rot=(0, 0, R(90)), height=0.03, mat="glow_bits", parent=root) if False else None
        else:
            for k in range(3):
                pipe(f"rebar{i}{k}", (x - 0.03 + k * 0.03, -0.06 + (k % 2) * 0.1, zb + 0.05), (x - 0.03 + k * 0.03, -0.06 + (k % 2) * 0.1, zb + 0.16), r=0.004, mat="dark", parent=root)
    # the rail itself
    L = (xend - X0)
    xm = (xend + X0) / 2
    box("rail_bed", (L / math.cos(slope), 0.15, 0.05), (xm, 0.0, rz(xm)), mat="dark", bevel=0.01, rot=(0, -slope, 0), parent=root)
    for sy in (-1, 1):
        box(f"rail{sy}", (L / math.cos(slope), 0.026, 0.035), (xm, sy * 0.055, rz(xm) + 0.035), mat="metal", bevel=0.007, rot=(0, -slope, 0), parent=root)
    box("rail_strip", (L / math.cos(slope), 0.03, 0.012), (xm, 0.0, rz(xm) + 0.03), mat="glow_bits" if t == 3 else "hull_warm", bevel=0.003, rot=(0, -slope, 0), parent=root)
    # coil hoops: bigger toward the muzzle? no: all alike, glowing at stage 3
    step = 0.17 if t == 3 else 0.2
    cx = X0 + 0.15
    k = 0
    while cx <= xend - 0.05:
        glow = "glow_bits" if t == 3 else ("orange" if k % 2 else "hull")
        torus(f"coil{k}", 0.115, 0.022, (cx, 0.0, rz(cx) + 0.07), mat=glow if k % 2 == 0 or t == 3 else "hull", rot=(0, R(90) - slope, 0), parent=root)
        if k % 3 == 0:
            torus(f"coil_rim{k}", 0.13, 0.008, (cx, 0.0, rz(cx) + 0.07), mat="metal", rot=(0, R(90) - slope, 0), parent=root)
        cx += step
        k += 1
    # capacitor banks along the front (-y) with cables to the rail
    cb = X0 + 0.2
    nb = 0
    while cb <= xend - 0.15:
        box(f"cap{nb}", (0.22, 0.16, 0.12), (cb, -0.32, zb + 0.06), mat="hull_warm", bevel=0.035, parent=root)
        box(f"cap_stripe{nb}", (0.222, 0.162, 0.018), (cb, -0.32, zb + 0.1), mat="sparks", bevel=0.004, parent=root)
        for j in range(2):
            cyl(f"cap_can{nb}{j}", 0.03, 0.05, (cb - 0.05 + j * 0.1, -0.32, zb + 0.145), mat="dark", bevel=0.006, verts=12, parent=root)
            torus(f"cap_can_ring{nb}{j}", 0.032, 0.006, (cb - 0.05 + j * 0.1, -0.32, zb + 0.15), mat="glow_sparks" if t == 3 else "dark", parent=root)
        lamp(f"cap_lamp{nb}", (cb + 0.08, -0.4, zb + 0.1), mat="glow_sparks" if t == 3 else "glow_bits", r=0.009, parent=root)
        cable(f"cap_cable{nb}_", (cb, -0.24, zb + 0.1), (cb, -0.1, rz(cb) - 0.02), sag=0.03, r=0.008, segments=3, parent=root)
        cb += 0.4
        nb += 1
    # hazard stripe + sign at the near end
    hazard("md_haz", X0 + 0.1, X0 + 0.9, -0.435, zb + 0.005, n=8, h=0.012, d=0.004, parent=root) if False else None
    label("md_label", "MASS DRIVER", (0.0, -0.462, zb + 0.015), size=0.06, rot=(0, 0, 0), parent=root)
    if t == 1:
        for i, x in enumerate((X0 + 1.1, X0 + 1.45)):
            pass
        crane(root, "crane0", X0 + 1.05, 0.3, zb, 0.5, jib=0.4, yaw=R(-100))
        crane(root, "crane1", X0 + 1.75, -0.3, zb, 0.55, jib=0.4, yaw=R(80))
        scaffold(root, "scaf", X0 + 1.0, X0 + 1.75, 0.0, zb + 0.05, rz(X0 + 1.5) + 0.12, depth=0.2, bays=4)
        for i in range(4):
            crate(f"mat{i}", (X0 + 1.9 + (i % 2) * 0.1, 0.32 - (i // 2) * 0.1, zb), s=0.08, parent=root, rot=i)
        barrel("mat_barrel", (X0 + 2.2, 0.3, zb), parent=root)
        box("segment", (0.35, 0.1, 0.05), (X0 + 2.4, 0.3, zb + 0.07), mat="metal", bevel=0.01, parent=root)
        for j in range(3):
            torus(f"spare_coil{j}", 0.1, 0.02, (X0 + 2.0 + j * 0.0, 0.1 + j * 0.0 - 0.0, zb + 0.05 + j * 0.045), mat="hull", parent=root)
    if t == 2:
        crane(root, "crane0", X0 + 2.3, 0.3, zb, 0.62, jib=0.45, yaw=R(-110))
        scaffold(root, "scaf", xend + 0.0, xend + 0.35, 0.0, zb + 0.05, rz(xend + 0.2) + 0.13, depth=0.2, bays=2)
        beam("next_seg", (xend + 0.05, 0.1, rz(xend) + 0.22), (xend + 0.4, 0.1, rz(xend + 0.3) + 0.24), w=0.04, mat="metal", parent=root)
        crate("mat0", (X0 + 2.1, 0.33, zb), s=0.08, parent=root)
        crate("mat1", (X0 + 2.3, 0.4, zb), s=0.08, parent=root, rot=1)
        for j in range(3):
            torus(f"spare_coil{j}", 0.1, 0.02, (X0 + 2.65, 0.3, zb + 0.05 + j * 0.045), mat="hull", parent=root)
    if t == 3:
        # muzzle ring and exit lamps
        torus("muzzle", 0.16, 0.03, (X1 - 0.02, 0.0, rz(X1) + 0.07), mat="orange", rot=(0, R(90) - slope, 0), parent=root)
        torus("muzzle_glow", 0.15, 0.012, (X1 - 0.0, 0.0, rz(X1) + 0.07), mat="glow_bits", rot=(0, R(90) - slope, 0), parent=root)
        for sy in (-1, 1):
            box(f"muzzle_post{sy}", (0.03, 0.04, 0.22), (X1 - 0.02, sy * 0.14, rz(X1) - 0.03), mat="hull", bevel=0.008, parent=root)
            lamp(f"muzzle_lamp{sy}", (X1 - 0.02, sy * 0.14, rz(X1) + 0.1), mat="glow_sparks", r=0.016, parent=root)
        # launch carriage with a capsule, near the loading end
        cxx = X0 + 0.7
        box("carriage", (0.26, 0.15, 0.04), (cxx, 0.0, rz(cxx) + 0.062), mat="hull", bevel=0.012, rot=(0, -slope, 0), parent=root)
        box("carriage_stripe", (0.262, 0.152, 0.012), (cxx, 0.0, rz(cxx) + 0.072), mat="orange", bevel=0.003, rot=(0, -slope, 0), parent=root)
        cyl("capsule", 0.04, 0.2, (cxx + 0.02, 0.0, rz(cxx) + 0.12), mat="hull", bevel=0.015, verts=16, rot=(0, R(90) - slope, 0), parent=root)
        cyl("capsule_nose", 0.04, 0.06, (cxx + 0.15, 0.0, rz(cxx) + 0.14), mat="orange", r2=0.01, bevel=0.005, verts=16, rot=(0, R(-90) + 0 - slope + R(180) * 0, 0), parent=root) if False else None
        sphere("capsule_tail", 0.03, (cxx - 0.1, 0.0, rz(cxx) + 0.115), mat="glow_sparks", segments=10, parent=root)
        for i in range(4):
            lamp(f"rail_lamp{i}", (X0 + 0.5 + i * 0.7, 0.1, rz(X0 + 0.5 + i * 0.7) + 0.045), mat="glow_bits", r=0.011, parent=root)
        # control hut at the loading end
        box("hut", (0.2, 0.2, 0.14), (X0 + 0.05, 0.3, zb + 0.07), mat="hull_warm", bevel=0.04, parent=root)
        window_strip("hut_win", 0.14, (X0 + 0.05, 0.201, zb + 0.09), height=0.04, mat="glow_bits", parent=root)
        pipe("hut_mast", (X0 + 0.1, 0.35, zb + 0.14), (X0 + 0.1, 0.35, zb + 0.4), r=0.007, mat="metal", parent=root)
        lamp("hut_mast_lamp", (X0 + 0.1, 0.35, zb + 0.41), mat="glow_sparks", r=0.012, parent=root)


def mirror_panel(root, name, x, y, ground, face_to, size=(0.21, 0.14), lift=0.08, tilt=R(35), glass=True):
    """A little heliostat: post, mount and a mirror panel tilted to face a point (x, y)."""
    yaw = math.atan2(face_to[1] - y, face_to[0] - x)
    box(f"{name}_post", (0.016, 0.016, lift), (x, y, ground + lift / 2), mat="metal", bevel=0.004, parent=root)
    box(f"{name}_foot", (0.05, 0.05, 0.012), (x, y, ground + 0.006), mat="dark", bevel=0.004, parent=root)
    zc = ground + lift + 0.005
    box(f"{name}_frame", (0.016, size[0] + 0.012, size[1] + 0.012), (x, y, zc + 0.03), mat="hull", bevel=0.004, rot=(0, -tilt, yaw), parent=root)
    if glass:
        nx, ny, nz = math.cos(yaw) * math.cos(tilt), math.sin(yaw) * math.cos(tilt), math.sin(tilt)
        box(f"{name}_glass", (0.01, size[0], size[1]), (x + nx * 0.006, y + ny * 0.006, zc + 0.03 + nz * 0.006), mat="glass", bevel=0.002, rot=(0, -tilt, yaw), parent=root)


@building
def helios(root, t):
    """Mercury's great project: a field of mirrors and transmitters around a central tower with a glowing beam
    emitter. The stages add mirrors and tower height."""
    detailed_rect_pad(3, 2, parent=root)
    zb = 0.07
    tx, ty = 0.0, 0.1
    H = {1: 0.5, 2: 0.85, 3: 1.2}[t]
    # tower: stepped, tapered, with ring platforms
    cyl("tower_base", 0.22, 0.1, (tx, ty, zb + 0.05), mat="hull_warm", bevel=0.03, verts=12, parent=root)
    cyl("tower", 0.13, H, (tx, ty, zb + 0.1 + H / 2), mat="hull", r2=0.07, bevel=0.02, verts=16, parent=root)
    nr = {1: 2, 2: 4, 3: 6}[t]
    for k in range(nr):
        f = (k + 0.5) / nr
        rr = 0.13 - 0.06 * f
        torus(f"tower_ring{k}", rr + 0.004, 0.012, (tx, ty, zb + 0.1 + H * f), mat="orange" if k % 2 == 0 else "glow_sparks", parent=root)
    for k in range(6):
        a = R(60 * k + 15)
        seam(f"tower_seam{k}", (0.005, 0.005, H * 0.5), (tx + math.cos(a) * 0.1, ty + math.sin(a) * 0.1, zb + 0.1 + H * 0.35), parent=root)
    ztop = zb + 0.1 + H
    if t == 1:  # still a stub: scaffold + crane, and a half-built emitter cradle
        for k in range(4):
            a = R(90 * k + 45)
            pipe(f"scaf_post{k}", (tx + math.cos(a) * 0.15, ty + math.sin(a) * 0.15, zb + 0.08), (tx + math.cos(a) * 0.15, ty + math.sin(a) * 0.15, ztop + 0.15), r=0.007, mat="yellow", parent=root)
        for lv in (0.0, 0.5, 1.0):
            pts = [(tx + math.cos(R(90 * k + 45)) * 0.15, ty + math.sin(R(90 * k + 45)) * 0.15) for k in range(5)]
            rail(f"scaf_rail{int(lv * 2)}", pts, zb + 0.15 + lv * (ztop - zb), post_every=1.0, mat="yellow", parent=root)
        crane(root, "crane0", 0.45, 0.45, zb, 0.7, jib=0.4, yaw=R(190))
        crane(root, "crane1", -0.55, -0.25, zb, 0.45, jib=0.35, yaw=R(40))
    # emitter on top
    cyl("emit_base", 0.1 if t > 1 else 0.07, 0.04, (tx, ty, ztop + 0.02), mat="dark", bevel=0.01, parent=root)
    if t >= 2:
        sphere("emit_ball", 0.075, (tx, ty, ztop + 0.1), mat="hull", segments=20, parent=root)
        torus("emit_ring", 0.09, 0.012, (tx, ty, ztop + 0.1), mat="glow_sparks", rot=(R(90), 0, R(25)), parent=root)
        torus("emit_ring2", 0.09, 0.012, (tx, ty, ztop + 0.1), mat="glow_sparks", rot=(R(90), 0, R(-65)), parent=root)
        sphere("emit_core", 0.05, (tx, ty, ztop + 0.1), mat="glow_sparks" if t == 2 else "hot", segments=16, parent=root)
    else:
        sphere("emit_core", 0.03, (tx, ty, ztop + 0.07), mat="glow_sparks", segments=12, parent=root)
    if t == 3:
        cyl("beam", 0.025, 0.55, (tx, ty, ztop + 0.38), mat="glow_sparks", bevel=0.005, verts=12, parent=root)
        cyl("beam_core", 0.014, 0.58, (tx, ty, ztop + 0.38), mat="plasma", bevel=0.003, verts=8, parent=root) if False else None
        sphere("beam_tip", 0.04, (tx, ty, ztop + 0.68), mat="glow_sparks", segments=12, parent=root)
        for k in range(4):
            a = R(90 * k + 45)
            pipe(f"fin{k}", (tx + math.cos(a) * 0.07, ty + math.sin(a) * 0.07, ztop + 0.04), (tx + math.cos(a) * 0.16, ty + math.sin(a) * 0.16, ztop + 0.17), r=0.01, mat="metal", parent=root)
            lamp(f"fin_lamp{k}", (tx + math.cos(a) * 0.16, ty + math.sin(a) * 0.16, ztop + 0.19), mat="glow_sparks", r=0.01, parent=root)
    # mirror field: concentric elliptical rows
    rings = {1: [(0.5, 8)], 2: [(0.5, 8), (0.82, 14)], 3: [(0.5, 8), (0.8, 14), (1.1, 20)]}[t]
    for ri, (rad, n) in enumerate(rings):
        for i in range(n):
            a = 2 * math.pi * (i + 0.5 * (ri % 2)) / n
            x, y = tx + math.cos(a) * rad * 1.2, ty + math.sin(a) * rad * 0.72
            if abs(x) > 1.4 or y > 0.88 or y < -0.88:
                continue
            if t == 1 and i % 2:
                # frame only, glass still to be fitted
                mirror_panel(root, f"m{ri}_{i}", x, y, zb, (tx, ty), glass=False)
            else:
                mirror_panel(root, f"m{ri}_{i}", x, y, zb, (tx, ty))
    # far corner rows of the field at higher stages
    if t >= 2:
        for i in range(5):
            mirror_panel(root, f"mrow_l{i}", -1.3 + 0.0, -0.7 + i * 0.35, zb, (tx, ty))
            mirror_panel(root, f"mrow_r{i}", 1.3, -0.7 + i * 0.35, zb, (tx, ty)) if t == 3 else None
    # transmitter dishes + generator hut
    box("hut", (0.34, 0.2, 0.14), (1.0, -0.62, zb + 0.07), mat="hull_warm", bevel=0.04, parent=root)
    window_strip("hut_win", 0.2, (1.0, -0.722, zb + 0.09), height=0.04, mat="glow_sparks", parent=root)
    label("hel_label", "HELIOS", (1.0, -0.724, zb + 0.035), size=0.04, parent=root)
    for i in range(t):
        cyl(f"tx_post{i}", 0.012, 0.16, (-1.1 + i * 0.22, -0.72, zb + 0.08), mat="metal", bevel=0.003, verts=8, parent=root)
        dish(f"tx_dish{i}", 0.08, 0.035, (-1.1 + i * 0.22, -0.72, zb + 0.2), mat="hull", rot=(R(35), 0, 0), parent=root)
        lamp(f"tx_lamp{i}", (-1.1 + i * 0.22, -0.78, zb + 0.24), mat="glow_sparks", r=0.011, parent=root)
    cable("hel_cable", (0.85, -0.5, zb + 0.05), (0.2, -0.05, zb + 0.05), sag=0.0, segments=3, r=0.01, parent=root)
    for k in range(t + 1):
        barrel(f"hel_barrel{k}", (-1.3, 0.7 - k * 0.1, zb), mat="orange", parent=root)


@building
def data_core(root, t):
    """Mars's great project: a planet-scale computer. Stacked server blocks with cyan light strips and vents around a
    central glowing monolith. The stages add layers."""
    detailed_rect_pad(2, 2, parent=root)
    zb = 0.07
    layers = {1: 1, 2: 3, 3: 5}[t]
    LH = 0.11
    spots = [(-0.55, -0.5), (0.55, -0.5), (-0.55, 0.5), (0.55, 0.5)]
    for bi, (x, y) in enumerate(spots):
        nl = layers if bi in (0, 3) else max(1, layers - 1 if t > 1 else 1)
        if t == 3:
            nl = 5 if bi in (0, 3) else 4
        box(f"rack_base{bi}", (0.5, 0.4, 0.04), (x, y, zb + 0.02), mat="dark", bevel=0.01, parent=root)
        for k in range(nl):
            z = zb + 0.04 + k * LH
            box(f"layer{bi}_{k}", (0.46, 0.36, LH - 0.012), (x, y, z + (LH - 0.012) / 2), mat="hull" if k % 2 == 0 else "hull_warm", bevel=0.03, parent=root)
            # cyan light strip + vent on the faces towards the camera (-y and +x)
            box(f"strip{bi}_{k}", (0.34, 0.01, 0.014), (x - 0.02, y - 0.185, z + LH * 0.62), mat="glow_bits", bevel=0.002, parent=root)
            box(f"strip_s{bi}_{k}", (0.01, 0.26, 0.014), (x + 0.235, y, z + LH * 0.62), mat="glow_bits", bevel=0.002, parent=root)
            vent(f"vent{bi}_{k}", (x - 0.02, y - 0.185, z + LH * 0.3), w=0.2, h=0.035, slats=2, facing="-y", parent=root) if k % 2 == 0 else None
            lamp(f"led{bi}_{k}", (x + 0.17, y - 0.19, z + LH * 0.3), mat="glow_bits" if (bi + k) % 3 else "glow_sparks", r=0.008, parent=root)
        zt = zb + 0.04 + nl * LH
        # open frame where the next layer will go (not yet built)
        if nl < 5 and t < 3:
            for sx in (-1, 1):
                for sy in (-1, 1):
                    pipe(f"frame{bi}{sx}{sy}", (x + sx * 0.22, y + sy * 0.17, zt), (x + sx * 0.22, y + sy * 0.17, zt + LH), r=0.006, mat="yellow", parent=root)
            for sx in (-1, 1):
                pipe(f"frame_t{bi}{sx}", (x + sx * 0.22, y - 0.17, zt + LH), (x + sx * 0.22, y + 0.17, zt + LH), r=0.005, mat="yellow", parent=root)
        else:
            cyl(f"fan{bi}", 0.05, 0.02, (x - 0.1, y, zt + 0.01), mat="dark", bevel=0.004, verts=14, parent=root)
            torus(f"fan_ring{bi}", 0.05, 0.007, (x - 0.1, y, zt + 0.02), mat="glow_bits", parent=root)
            vent(f"top_vent{bi}", (x + 0.12, y, zt + 0.0), w=0.1, h=0.06, facing="y", parent=root) if False else None
        # a bridge/cable to the monolith
        pipe(f"link{bi}", (x - (0.25 if x > 0 else -0.25), y - (0.0), zb + 0.12), (0.0, 0.0 if y < 0 else 0.0, zb + 0.12), r=0.016, mat="bits", parent=root) if False else None
    # data cables across the floor to the monolith
    for bi, (x, y) in enumerate(spots):
        px, py = x * 0.45, y * 0.45
        cable(f"floor_link{bi}_", (x * 0.62, y * 0.62, zb + 0.02), (px, py, zb + 0.02), sag=0.0, r=0.012, segments=2, mat="bits", parent=root)
        cable(f"floor_link2{bi}_", (px, py, zb + 0.02), (0.0, 0.0, zb + 0.02), sag=0.0, r=0.012, segments=2, mat="bits", parent=root)
    # central monolith
    MH = {1: 0.38, 2: 0.7, 3: 1.1}[t]
    cyl("mono_base", 0.24, 0.06, (0, 0, zb + 0.03), mat="dark", bevel=0.01, verts=8, parent=root)
    box("mono", (0.24, 0.24, MH), (0, 0, zb + 0.06 + MH / 2), mat="dark", bevel=0.03, parent=root)
    for sx, sy, w, d in ((0, -1, 0.07, 0.01), (1, 0, 0.01, 0.07)):
        box(f"mono_slit{sx}", (w + 0.0 if sx else 0.07, d if sx else 0.01, MH * 0.8), (sx * 0.121, sy * 0.121, zb + 0.06 + MH / 2), mat="glow_bits", bevel=0.003, parent=root)
    for k in range(int(MH / 0.14)):
        z = zb + 0.12 + k * 0.14
        box(f"mono_band{k}", (0.255, 0.255, 0.012), (0, 0, z), mat="bits", bevel=0.003, parent=root)
    box("mono_cap", (0.2, 0.2, 0.03), (0, 0, zb + 0.06 + MH + 0.015), mat="glow_bits", bevel=0.01, parent=root)
    if t >= 2:
        torus("mono_halo", 0.2, 0.012, (0, 0, zb + 0.06 + MH + 0.1), mat="glow_bits", parent=root)
    if t == 3:
        torus("mono_halo2", 0.15, 0.01, (0, 0, zb + 0.06 + MH + 0.2), mat="glow_sparks", parent=root)
        cyl("mono_beam", 0.02, 0.3, (0, 0, zb + 0.06 + MH + 0.25), mat="glow_bits", bevel=0.004, verts=10, parent=root)
        for k in range(4):
            a = R(90 * k + 45)
            pipe(f"mono_buttress{k}", (math.cos(a) * 0.2, math.sin(a) * 0.2, zb + 0.08), (math.cos(a) * 0.1, math.sin(a) * 0.1, zb + 0.06 + MH * 0.6), r=0.012, mat="metal", parent=root)
    if t == 1:
        crane(root, "crane0", 0.0, 0.75, zb, 0.55, jib=0.45, yaw=R(-90))
        scaf_h = zb + 0.06 + MH + 0.1
        for k in range(4):
            a = R(90 * k + 45)
            pipe(f"mono_scaf{k}", (math.cos(a) * 0.2, math.sin(a) * 0.2, zb + 0.06), (math.cos(a) * 0.2, math.sin(a) * 0.2, scaf_h + 0.15), r=0.006, mat="yellow", parent=root)
    if t == 2:
        crane(root, "crane0", 0.0, 0.8, zb, 0.85, jib=0.45, yaw=R(-90))
    # side gear: coolant tank, battery cubes
    cyl("cool_tank", 0.08, 0.14, (0.0, -0.78, zb + 0.07), mat="hull", bevel=0.025, verts=16, parent=root)
    torus("cool_tank_ring", 0.082, 0.01, (0.0, -0.78, zb + 0.1), mat="bits", parent=root)
    pipe("cool_pipe", (0.0, -0.78, zb + 0.13), (0.0, -0.2, zb + 0.13), r=0.012, mat="ice", parent=root)
    label("dc_label", "DATA CORE", (0.0, -0.905, zb + 0.015), size=0.05, rot=(0, 0, 0), parent=root)


@building
def shipyard(root, t):
    """Ceres's great project: an orbital shipyard. A big gantry crane frame over a ship under construction.
    Stage 1: frame and keel. Stage 2: half-plated hull. Stage 3: a finished glossy ship with glowing engines."""
    detailed_rect_pad(3, 2, parent=root)
    zb = 0.07
    zc = zb + 0.42
    RH = 0.25
    XA, XB, XN = -0.95, 0.6, 1.15  # tail end of the hull, start of the nose cone, nose tip

    def hull_r(x):
        if x <= XB:
            return RH if x > XA else RH * 0.8
        return max(0.03, RH * (1 - (x - XB) / (XN - XB) * 0.92))

    # cradle under the ship
    for i, x in enumerate((-0.7, -0.2, 0.3, 0.8)):
        box(f"cradle{i}", (0.1, 0.34, 0.1), (x, 0.0, zb + 0.05), mat="dark", bevel=0.015, parent=root)
        for sy in (-1, 1):
            box(f"cradle_arm{i}{sy}", (0.06, 0.05, 0.2), (x, sy * 0.15, zb + 0.18), mat="metal", bevel=0.01, rot=(R(-sy * 25), 0, 0), parent=root)
    # keel and ribs
    box("keel", (2.1 if t < 3 else 0.01, 0.09, 0.07), (0.05, 0.0, zc - RH + 0.02), mat="orange", bevel=0.015, parent=root) if t < 3 else None
    xr = {1: [-0.8 + 0.2 * i for i in range(5)], 2: [-0.8 + 0.2 * i for i in range(10)], 3: []}[t]
    for i, x in enumerate(xr):
        r_ = hull_r(x)
        if t == 2 and x < 0.15:
            continue  # plated already
        torus(f"rib{i}", r_, 0.014, (x, 0.0, zc), mat="orange", rot=(0, R(90), 0), parent=root)
    if t < 3:
        for k in range(6):
            a = R(60 * k + 30)
            xs, xe = (-0.85, 0.15 + (0.5 if t == 2 else 0.0)) if t == 2 else (-0.85, 0.0)
            pipe(f"stringer{k}", (xs, math.cos(a) * RH, zc + math.sin(a) * RH), (xe if t == 2 else xe, math.cos(a) * RH, zc + math.sin(a) * RH), r=0.008, mat="metal", parent=root)
    if t == 2:
        cyl("plating", RH, 1.0, (-0.45, 0.0, zc), mat="hull", bevel=0.03, verts=32, rot=(0, R(90), 0), parent=root)
        cyl("plating_tail", RH * 0.8, 0.14, (-1.0, 0.0, zc), mat="hull", r2=RH, bevel=0.01, verts=32, rot=(0, R(90), 0), parent=root) if False else None
        for k in range(3):
            torus(f"plating_seam{k}", RH + 0.003, 0.006, (-0.8 + k * 0.3, 0.0, zc), mat="dark", rot=(0, R(90), 0), parent=root)
        # a plate hanging from the crane
        box("plate", (0.3, 0.2, 0.015), (0.42, 0.0, zc + 0.5), mat="hull", bevel=0.005, parent=root)
        torus("plating_band", RH + 0.004, 0.012, (-0.1, 0.0, zc), mat="orange", rot=(0, R(90), 0), parent=root)
    if t == 3:
        cyl("hull", RH, XB - XA, ((XA + XB) / 2, 0.0, zc), mat="hull", bevel=0.05, verts=40, rot=(0, R(90), 0), parent=root)
        cyl("nose", RH, XN - XB, ((XB + XN) / 2, 0.0, zc), mat="hull", r2=0.03, bevel=0.03, verts=40, rot=(0, R(90), 0), parent=root)
        sphere("nose_tip", 0.04, (XN, 0.0, zc), mat="orange", segments=12, parent=root)
        cyl("tail", 0.2, 0.2, (XA - 0.1, 0.0, zc), mat="hull_warm", r2=RH, bevel=0.03, verts=32, rot=(0, R(90), 0), parent=root)
        for xx, w in ((-0.55, 0.05), (0.2, 0.05), (-0.15, 0.025)):
            cyl(f"stripe{int(xx * 100)}", RH + 0.004, w, (xx, 0.0, zc), mat="orange" if w > 0.03 else "bits", bevel=0.004, verts=40, rot=(0, R(90), 0), parent=root)
        for i in range(8):  # portholes, a glowing row along the near side
            ang = R(-65)
            x = -0.35 + i * 0.12
            sphere(f"port{i}", 0.028, (x, math.cos(ang) * RH, zc + math.sin(ang) * RH), mat="glow_bits", scale=(1, 0.5, 1), segments=10, parent=root)
        sphere("bridge", 0.07, (0.42, math.cos(R(-40)) * RH * 0.95, zc + math.sin(R(-40)) * RH * 0.95 + 0.04), mat="glow_sparks", scale=(1.5, 0.5, 0.8), segments=12, parent=root)
        for k, ang in enumerate((90, 210, 330)):  # tail fins
            a = R(ang)
            box(f"fin{k}", (0.3, 0.02, 0.17), (XA + 0.1, math.cos(a) * (RH + 0.06), zc + math.sin(a) * (RH + 0.06)), mat="orange", bevel=0.01, rot=(a - R(90), 0, 0), parent=root)
        for k in range(3):  # engines
            a = R(120 * k + 30)
            ex, ey, ez = XA - 0.22, math.cos(a) * 0.09, zc + math.sin(a) * 0.09
            cyl(f"engine{k}", 0.05, 0.12, (ex, ey, ez), mat="metal", r2=0.075, bevel=0.01, verts=20, rot=(0, R(90), 0), parent=root)
            cyl(f"engine_glow{k}", 0.06, 0.015, (ex - 0.06, ey, ez), mat="hot", bevel=0.003, verts=20, rot=(0, R(90), 0), parent=root)
            sphere(f"engine_flame{k}", 0.04, (ex - 0.1, ey, ez), mat="glow_sparks", scale=(1.6, 1, 1), segments=10, parent=root)
        cyl("engine_core", 0.04, 0.1, (XA - 0.2, 0.0, zc), mat="dark", bevel=0.01, verts=16, rot=(0, R(90), 0), parent=root)
        sphere("engine_core_glow", 0.035, (XA - 0.27, 0.0, zc), mat="glow_bits", scale=(1.5, 1, 1), segments=10, parent=root)
        label("ship_name", "CERES", (-0.2, -RH - 0.003, zc + 0.03), size=0.07, rot=(R(90), 0, 0), mat="dark", parent=root).rotation_euler = (R(90), 0, 0)
        for k in range(4):
            a = R(35 + 6 * k)
    # the gantry frame
    GH = 0.98
    GY = 0.66
    xs = (-1.25, -0.4, 0.45, 1.3) if t < 3 else (-1.25, 0.0, 1.25)
    for x in xs:
        for sy in (-1, 1):
            box(f"gpost{int(x * 100)}{sy}", (0.06, 0.06, GH), (x, sy * GY, zb + GH / 2), mat="orange", bevel=0.012, parent=root)
            box(f"gfoot{int(x * 100)}{sy}", (0.12, 0.12, 0.04), (x, sy * GY, zb + 0.02), mat="dark", bevel=0.01, parent=root)
            pipe(f"gbrace{int(x * 100)}{sy}", (x, sy * GY, zb + 0.1), (x, sy * (GY - 0.3), zb + GH), r=0.008, mat="dark", parent=root)
        box(f"gcross{int(x * 100)}", (0.07, GY * 2 + 0.06, 0.06), (x, 0.0, zb + GH), mat="orange", bevel=0.012, parent=root)
    for sy in (-1, 1):
        box(f"gbeam{sy}", (xs[-1] - xs[0] + 0.06, 0.07, 0.07), ((xs[0] + xs[-1]) / 2, sy * GY, zb + GH - 0.03), mat="hull_warm", bevel=0.015, parent=root)
        box(f"gbeam_stripe{sy}", (xs[-1] - xs[0] + 0.07, 0.072, 0.014), ((xs[0] + xs[-1]) / 2, sy * GY, zb + GH - 0.03), mat="yellow", bevel=0.003, parent=root)
    for sy in (-1, 1):
        for i in range(len(xs) - 1):
            pipe(f"gdiag{sy}{i}", (xs[i], sy * GY, zb + 0.3), (xs[i + 1], sy * GY, zb + GH - 0.1), r=0.007, mat="dark", parent=root)
            pipe(f"gdiag2{sy}{i}", (xs[i], sy * GY, zb + GH - 0.1), (xs[i + 1], sy * GY, zb + 0.3), r=0.007, mat="dark", parent=root)
    # overhead trolley + hook
    tx = {1: -0.1, 2: 0.4, 3: 0.9}[t]
    box("trolley", (0.16, 0.12, 0.06), (tx, 0.0, zb + GH + 0.06), mat="hull", bevel=0.015, parent=root)
    box("trolley_rail", (0.06, GY * 2, 0.025), (tx, 0.0, zb + GH + 0.02), mat="metal", bevel=0.005, parent=root)
    hz = zb + GH - 0.2 if t != 2 else zc + 0.5
    pipe("trolley_cable", (tx, 0.0, zb + GH + 0.03), (tx, 0.0, hz + 0.03), r=0.004, mat="dark", parent=root)
    box("hook", (0.04, 0.04, 0.05), (tx, 0.0, hz), mat="red", bevel=0.008, parent=root)
    lamp("trolley_lamp", (tx, 0.0, zb + GH + 0.12), mat="glow_sparks", r=0.014, parent=root)
    for i in range(len(xs)):
        lamp(f"gantry_lamp{i}", (xs[i], -GY - 0.0, zb + GH + 0.04), mat="glow_sparks" if i % 2 else "glow_bits", r=0.014, parent=root)
    ladder("gantry_ladder", xs[0] - 0.035, -GY - 0.04, zb + 0.04, zb + GH, facing=R(0), width=0.05, parent=root)
    # work platforms and ground crane (building stages only)
    if t < 3:
        scaffold(root, "walk", -0.8, 0.5 if t == 1 else 0.9, -GY + 0.12, zb + 0.5, zb + 0.5 + 0.0, depth=0.12, bays=6)
        crane(root, "crane0", -1.3, 0.1, zb, 0.7, jib=0.45, yaw=R(0))
        if t == 1:
            crane(root, "crane1", 1.3, -0.45, zb, 0.55, jib=0.4, yaw=R(180))
        for i in range(3 + t):
            crate(f"stack{i}", (1.1 + (i % 3) * 0.1, 0.55 - (i // 3) * 0.1, zb), s=0.08, parent=root, rot=i)
        box("plate_stack", (0.3, 0.2, 0.04), (0.75, 0.6, zb + 0.04), mat="hull", bevel=0.005, parent=root) if t == 2 else None
    # control tower
    box("tower", (0.2, 0.2, 0.3), (1.2, 0.55, zb + 0.15), mat="hull_warm", bevel=0.04, parent=root)
    box("tower_cab", (0.26, 0.26, 0.08), (1.2, 0.55, zb + 0.34), mat="hull", bevel=0.02, parent=root)
    box("tower_glass", (0.265, 0.265, 0.035), (1.2, 0.55, zb + 0.34), mat="glow_bits", bevel=0.01, parent=root)
    lamp("tower_lamp", (1.2, 0.55, zb + 0.42), mat="glow_sparks", r=0.016, parent=root)
    tank_h("sy_tank", -0.9, -0.88, zb + 0.08, 0.3, 0.07, along="x", mat="hull", band="orange", parent=root)
    label("sy_label", "SHIPYARD", (0.4, -0.9, zb + 0.015), size=0.06, rot=(0, 0, 0), parent=root)


@building
def ring_station(root, t):
    """Jupiter's great project: a ground anchor with pylons holding up a large tilted ring structure with habitat
    modules. The stages add ring segments until it's complete."""
    detailed_rect_pad(3, 2, parent=root)
    zb = 0.07
    alpha = R(52)
    Rr = 0.86
    C = (0.0, 0.12, zb + 0.92)
    u = (1, 0, 0)
    v = (0, math.cos(alpha), math.sin(alpha))

    def P(theta, rad=Rr):
        return (C[0] + rad * (math.cos(theta) * u[0] + math.sin(theta) * v[0]),
                C[1] + rad * (math.cos(theta) * u[1] + math.sin(theta) * v[1]),
                C[2] + rad * (math.cos(theta) * u[2] + math.sin(theta) * v[2]))

    nseg = 24
    step = 2 * math.pi / nseg
    order = [0]
    for k in range(1, 13):
        order += [k, -k]
    span = {1: 3, 2: 7, 3: 12}[t]
    built = [k for k in order if abs(k) <= span][: nseg]
    if t == 3:
        built = list(range(-11, 12)) + [12]
    for k in built:
        th = R(270) + k * step
        a, b = P(th - step / 2 - 0.012), P(th + step / 2 + 0.012)
        pipe(f"seg{k}", a, b, r=0.065, mat="hull", parent=root)
        pipe(f"seg_in{k}", P(th - step / 2, Rr - 0.06), P(th + step / 2, Rr - 0.06), r=0.014, mat="glow_proofs" if t > 1 else "proofs", parent=root)
        sphere(f"joint{k}", 0.072, P(th + step / 2), mat="orange" if k % 2 else "hull_warm", segments=14, parent=root)
        if k % 3 == 0:  # habitat module bulging outward
            d = ((P(th, Rr + 1) [0] - P(th, Rr)[0]), (P(th, Rr + 1)[1] - P(th, Rr)[1]), (P(th, Rr + 1)[2] - P(th, Rr)[2]))
            p0, p1 = P(th, Rr + 0.03), P(th, Rr + 0.17)
            pipe(f"hab_neck{k}", p0, p1, r=0.045, mat="panel", parent=root)
            sphere(f"hab{k}", 0.095, P(th, Rr + 0.24), mat="hull", segments=18, parent=root)
            torus(f"hab_ring{k}", 0.097, 0.01, P(th, Rr + 0.24), mat="proofs", rot=(0, R(90), 0) if False else (0, 0, 0), parent=root)
            sphere(f"hab_win{k}", 0.03, (P(th, Rr + 0.24)[0] + 0.0, P(th, Rr + 0.24)[1] - 0.07, P(th, Rr + 0.24)[2] + 0.04), mat="glow_proofs", segments=8, parent=root) if False else None
            lamp(f"hab_lamp{k}", P(th, Rr + 0.34), mat="glow_proofs", r=0.016, parent=root)
        if k % 3 == 1 and t >= 2:
            sphere(f"hab_small{k}", 0.055, P(th, Rr - 0.11), mat="hull_warm", segments=12, parent=root)
            lamp(f"hab_small_lamp{k}", P(th, Rr - 0.16), mat="glow_sparks", r=0.011, parent=root)
    # open ends of an unfinished ring: caps and guide lights
    if t < 3:
        for k in (min(built) - 1, max(built) + 1):
            th = R(270) + k * step
            e = P(th + (step / 2 if k > 0 else -step / 2) * 0)
            sphere(f"end_cap{k}", 0.075, P(th + step / 2 * (-1 if k < 0 else 1) * 0 + (step / 2 if k > 0 else -step / 2) * -1 * 0), mat="yellow", segments=10, parent=root)
            lamp(f"end_lamp{k}", P(th + (step / 2 if k > 0 else -step / 2) * -1, Rr + 0.07), mat="glow_sparks", r=0.016, parent=root)
    # pylons from ground anchors up to the ring's low points
    for k in (-3, 0, 3):
        th = R(270) + k * step
        top = P(th)
        gx, gy = top[0] * 1.0, top[1] - 0.25 * (1 if k else 0.4) - 0.0
        box(f"anchor{k}", (0.2, 0.2, 0.08), (gx, gy, zb + 0.04), mat="hull_warm", bevel=0.03, parent=root)
        beam(f"pylon{k}", (gx, gy, zb + 0.08), top, w=0.05, mat="hull", parent=root)
        beam(f"pylon_brace{k}", (gx + (0.18 if gx >= 0 else -0.18), gy, zb + 0.08), (top[0], top[1], top[2] - 0.12), w=0.022, mat="orange", parent=root)
        torus(f"pylon_ring{k}", 0.04, 0.008, ((gx + top[0]) / 2, (gy + top[1]) / 2, (zb + 0.08 + top[2]) / 2), mat="glow_proofs", rot=(0, 0, 0), parent=root) if False else None
        lamp(f"anchor_lamp{k}", (gx, gy - 0.1, zb + 0.09), mat="glow_proofs", r=0.012, parent=root)
    # ground hub: generator block, dish, tanks
    box("hub", (0.5, 0.34, 0.16), (-0.9, -0.5, zb + 0.08), mat="hull_warm", bevel=0.05, parent=root)
    window_strip("hub_win", 0.3, (-0.9, -0.673, zb + 0.1), height=0.05, mat="glow_proofs", parent=root)
    box("hub_stripe", (0.502, 0.342, 0.025), (-0.9, -0.5, zb + 0.05), mat="proofs", bevel=0.005, parent=root)
    label("rs_label", "RING", (-0.9, -0.675, zb + 0.02), size=0.04, parent=root).location.z = zb + 0.145
    cyl("hub_dish_post", 0.014, 0.2, (-0.72, -0.5, zb + 0.26), mat="metal", bevel=0.003, verts=8, parent=root)
    dish("hub_dish", 0.1, 0.04, (-0.72, -0.5, zb + 0.38), mat="hull", rot=(R(40), 0, 0), parent=root)
    lamp("hub_lamp", (-0.72, -0.57, zb + 0.43), mat="glow_proofs", r=0.012, parent=root)
    tank_h("rs_tank", 0.9, -0.7, zb + 0.08, 0.34, 0.07, along="x", mat="hull", band="proofs", parent=root)
    pipe("rs_pipe", (0.7, -0.7, zb + 0.1), (0.2, -0.45, zb + 0.1), r=0.014, mat="metal", parent=root)
    if t == 1:
        crane(root, "crane0", 0.9, 0.2, zb, 0.8, jib=0.5, yaw=R(150))
        crane(root, "crane1", -0.95, 0.35, zb, 0.7, jib=0.45, yaw=R(30))
        for i in range(4):
            crate(f"seg_crate{i}", (0.55 + (i % 2) * 0.1, 0.65 - (i // 2) * 0.1, zb), s=0.08, parent=root, rot=i)
        for j in range(3):  # spare ring segments lying on the ground
            pipe(f"spare{j}", (-0.35 + j * 0.0, 0.7 - j * 0.0, zb + 0.05 + j * 0.0), (-0.1, 0.7, zb + 0.05), r=0.05, mat="hull", parent=root) if j == 0 else None
    if t == 2:
        crane(root, "crane0", 0.95, 0.15, zb, 1.0, jib=0.55, yaw=R(150))
        for i in range(2):
            crate(f"seg_crate{i}", (0.55 + i * 0.1, 0.7, zb), s=0.08, parent=root, rot=i)
    if t == 3:
        # finished: an inner glowing hub disc and beacon
        cyl("beacon_post", 0.015, 0.3, (0.0, 0.62, zb + 0.15), mat="metal", bevel=0.003, verts=8, parent=root)
        sphere("beacon", 0.03, (0.0, 0.62, zb + 0.32), mat="glow_proofs", segments=12, parent=root)
        torus("beacon_ring", 0.06, 0.008, (0.0, 0.62, zb + 0.3), mat="glow_sparks", parent=root)
        for k in range(4):
            lamp(f"pad_lamp{k}", (-0.3 + k * 0.2, 0.8, zb + 0.08), mat="glow_proofs", r=0.012, parent=root)


def repair_rover(root, name, x, y, z, yaw=0.0):
    """A little four-wheeled repair rover with a folded arm and a welding tip, about 0.22 long, facing +X."""
    c, sn = math.cos(yaw), math.sin(yaw)

    def P(px, py, pz):
        return (x + px * c - py * sn, y + px * sn + py * c, z + pz)
    box(f"{name}_chassis", (0.2, 0.12, 0.05), P(0, 0, 0.055), mat="yellow", bevel=0.015, rot=(0, 0, yaw), parent=root)
    box(f"{name}_deck", (0.12, 0.1, 0.035), P(-0.02, 0, 0.095), mat="hull_warm", bevel=0.01, rot=(0, 0, yaw), parent=root)
    for sx in (-1, 1):
        for sy in (-1, 1):
            cyl(f"{name}_wheel{sx}{sy}", 0.03, 0.025, P(sx * 0.07, sy * 0.07, 0.03), mat="rubber", bevel=0.006, verts=14,
                rot=(R(90), 0, yaw), parent=root)
    sphere(f"{name}_eye", 0.014, P(0.1, 0, 0.07), mat="glow_bits", segments=10, parent=root)
    pipe(f"{name}_arm0", P(0.02, 0, 0.11), P(0.06, 0, 0.18), r=0.01, mat="dark", parent=root)
    pipe(f"{name}_arm1", P(0.06, 0, 0.18), P(0.13, 0, 0.14), r=0.008, mat="dark", parent=root)
    sphere(f"{name}_joint", 0.014, P(0.06, 0, 0.18), mat="orange", segments=10, parent=root)
    sphere(f"{name}_tip", 0.01, P(0.135, 0, 0.135), mat="glow_sparks", segments=8, parent=root)
    lamp(f"{name}_beacon", P(-0.06, 0, 0.125), mat="glow_sparks", r=0.01, parent=root)


@building
def repair_hub(root, t):
    """Maintenance Hub: a workshop that sends repair rovers out to worn buildings. A garage with a big
    open bay, a gantry with a robot arm welding a part, racks of spares, and a spinning amber beacon.
    More rovers, spares and a crane at higher tiers."""
    detailed_rect_pad(2, 1, parent=root)
    zb = 0.07
    # Workshop garage on the left, open bay facing the camera (-y).
    x0, x1 = -0.93, -0.05
    gh = 0.34
    cx = (x0 + x1) / 2
    box("shop_back", (x1 - x0, 0.06, gh), (cx, 0.35, zb + gh / 2), mat="hull_warm", bevel=0.02, parent=root)
    for sx, xx in ((-1, x0 + 0.04), (1, x1 - 0.04)):
        box(f"shop_side{sx}", (0.08, 0.76, gh), (xx, 0, zb + gh / 2), mat="hull_warm", bevel=0.02, parent=root)
    box("shop_roof", (x1 - x0 + 0.04, 0.82, 0.05), (cx, 0, zb + gh + 0.02), mat="hull", bevel=0.02, parent=root)
    box("shop_roof_stripe", (x1 - x0 + 0.045, 0.1, 0.052), (cx, -0.3, zb + gh + 0.02), mat="orange", bevel=0.006, parent=root)
    box("shop_floor", (x1 - x0 - 0.12, 0.7, 0.012), (cx, 0, zb + 0.006), mat="dark", bevel=0.003, parent=root)
    # inside: a warm work light and a tool wall
    box("shop_light", (x1 - x0 - 0.2, 0.04, 0.012), (cx, 0.1, zb + gh - 0.02), mat="glow_sparks", bevel=0.003, parent=root)
    box("tool_wall", (x1 - x0 - 0.2, 0.012, 0.16), (cx, 0.315, zb + 0.17), mat="panel", bevel=0.003, parent=root)
    for k in range(6):
        box(f"tool{k}", (0.012, 0.006, 0.06 + 0.02 * (k % 3)), (x0 + 0.17 + k * 0.1, 0.305, zb + 0.18), mat="metal" if k % 2 else "dark",
            bevel=0.002, parent=root)
    box("workbench", (0.36, 0.12, 0.06), (cx - 0.12, 0.22, zb + 0.07), mat="metal", bevel=0.01, parent=root)
    crate("bench_part", (cx - 0.18, 0.22, zb + 0.1), s=0.06, mat="orange", parent=root)
    repair_rover(root, "rover0", cx + 0.05, -0.08, zb, yaw=R(-70))
    # bay door frame and hazard edge
    box("bay_lintel", (x1 - x0 - 0.1, 0.05, 0.05), (cx, -0.37, zb + gh - 0.025), mat="dark", bevel=0.01, parent=root)
    hazard("bay_haz", x0 + 0.1, x1 - 0.1, -0.4, zb + gh - 0.025, n=10, h=0.03, d=0.006, parent=root)
    for sx, xx in ((-1, x0 + 0.08), (1, x1 - 0.08)):
        lamp(f"bay_lamp{sx}", (xx, -0.41, zb + gh - 0.07), mat="glow_sparks", r=0.012, parent=root)
    # the sign on the roof: a big spanner
    sx0 = cx
    zs = zb + gh + 0.12
    box("sign_post", (0.02, 0.02, 0.1), (sx0, 0.0, zb + gh + 0.08), mat="dark", bevel=0.003, parent=root)
    box("spanner_shaft", (0.26, 0.03, 0.035), (sx0, 0.0, zs), mat="yellow", bevel=0.01, rot=(R(90), R(-20), 0), parent=root)
    for sx in (-1, 1):
        hx = sx0 + sx * 0.14 * math.cos(R(20))
        hz = zs + sx * 0.14 * math.sin(R(20))
        torus(f"spanner_head{sx}", 0.04, 0.014, (hx, 0.0, hz), mat="yellow", rot=(R(90), 0, 0), parent=root)
    # spinning amber beacon on the roof corner
    bx, by = x0 + 0.12, 0.28
    cyl("beacon_base", 0.03, 0.03, (bx, by, zb + gh + 0.06), mat="dark", bevel=0.006, verts=14, parent=root)
    sphere("beacon_glass", 0.026, (bx, by, zb + gh + 0.095), mat="glow_sparks", segments=14, parent=root)
    sp = empty("spin_beacon", (bx, by, zb + gh + 0.095), parent=root)
    box("beacon_mirror", (0.05, 0.008, 0.03), (bx, by + 0.012, zb + gh + 0.095), mat="metal", bevel=0.002, parent=sp)
    # Repair bay on the right: a gantry with a robot arm welding a part.
    gx0, gx1 = 0.08, 0.9
    gz = zb + 0.42
    for xx in (gx0 + 0.03, gx1 - 0.03):
        for yy in (-0.32, 0.32):
            box(f"gantry_post{xx:.2f}{yy:.2f}", (0.04, 0.04, gz - zb), (xx, yy, (zb + gz) / 2), mat="yellow", bevel=0.008, parent=root)
        box(f"gantry_end{xx:.2f}", (0.05, 0.7, 0.05), (xx, 0, gz), mat="yellow", bevel=0.01, parent=root)
    for yy in (-0.32, 0.32):
        box(f"gantry_rail{yy:.2f}", (gx1 - gx0, 0.04, 0.04), ((gx0 + gx1) / 2, yy, gz + 0.01), mat="dark", bevel=0.008, parent=root)
    ax = 0.5
    box("trolley", (0.1, 0.72, 0.05), (ax, 0, gz + 0.045), mat="hull", bevel=0.012, parent=root)
    box("trolley_carriage", (0.1, 0.1, 0.06), (ax, 0.0, gz - 0.02), mat="hull_warm", bevel=0.015, parent=root)
    # the arm: shoulder, upper arm, elbow, forearm, torch
    sh = (ax, 0.0, gz - 0.06)
    el = (ax + 0.12, -0.08, gz - 0.16)
    wr = (ax + 0.06, -0.1, zb + 0.16)
    sphere("arm_shoulder", 0.03, sh, mat="orange", segments=12, parent=root)
    pipe("arm_upper", sh, el, r=0.018, mat="hull", parent=root)
    sphere("arm_elbow", 0.024, el, mat="orange", segments=12, parent=root)
    pipe("arm_fore", el, wr, r=0.014, mat="hull", parent=root)
    sphere("arm_wrist", 0.018, wr, mat="dark", segments=10, parent=root)
    pipe("arm_torch", wr, (wr[0] - 0.02, wr[1] - 0.01, wr[2] - 0.05), r=0.007, mat="dark", parent=root)
    tip = (wr[0] - 0.025, wr[1] - 0.012, wr[2] - 0.062)
    sphere("weld_tip", 0.014, tip, mat="hot", segments=10, parent=root)
    sphere("weld_glow", 0.026, tip, mat="glow_sparks", segments=10, parent=root)
    for k, (dx, dy, dz) in enumerate([(0.03, -0.02, 0.01), (-0.025, -0.03, 0.02), (0.01, -0.04, -0.005), (0.04, 0.01, 0.03)]):
        sphere(f"spark{k}", 0.006, (tip[0] + dx, tip[1] + dy, tip[2] + dz), mat="glow_sparks", segments=6, parent=root)
    # the part being fixed: a worn panel on a stand
    box("stand", (0.24, 0.16, 0.05), (ax + 0.02, -0.12, zb + 0.025), mat="dark", bevel=0.01, parent=root)
    box("worn_panel", (0.22, 0.12, 0.04), (ax + 0.02, -0.12, zb + 0.07), mat="panel", bevel=0.008, rot=(0, R(8), 0), parent=root)
    box("worn_patch", (0.08, 0.124, 0.042), (ax - 0.02, -0.12, zb + 0.072), mat="orange", bevel=0.004, rot=(0, R(8), 0), parent=root)
    # racks of spares along the back
    racks = {1: 2, 2: 3, 3: 4}[t]
    for i in range(racks):
        rx = gx0 + 0.12 + i * 0.19
        box(f"rack{i}", (0.16, 0.1, 0.012), (rx, 0.36, zb + 0.12), mat="metal", bevel=0.002, parent=root)
        for sx in (-1, 1):
            pipe(f"rack{i}_leg{sx}", (rx + sx * 0.07, 0.36, zb), (rx + sx * 0.07, 0.36, zb + 0.2), r=0.006, mat="dark", parent=root)
        crate(f"spare{i}a", (rx - 0.03, 0.36, zb + 0.126), s=0.06, mat="hull_warm" if i % 2 else "orange", parent=root)
        barrel(f"spare{i}b", (rx + 0.04, 0.36, zb), r=0.03, h=0.08, mat="metal" if i % 2 else "orange", parent=root)
    hazard("bay_floor_haz", gx0 + 0.05, gx1 - 0.05, -0.42, zb + 0.004, n=12, h=0.006, d=0.03, parent=root)
    label("rh_label", "REPAIR", (cx, -0.405, zb + 0.07), size=0.045, parent=root).location.y = -0.43
    if t >= 2:
        repair_rover(root, "rover1", 0.78, -0.3, zb, yaw=R(-150))
        cable("power_line", (x1 - 0.02, 0.25, zb + 0.25), (gx0 + 0.03, 0.32, gz - 0.05), sag=0.05, parent=root)
    if t >= 3:
        repair_rover(root, "rover2", -0.2, -0.36, zb, yaw=R(200))
        crane(root, "crane", x0 + 0.14, -0.22, zb + gh + 0.04, 0.35, jib=0.4, yaw=R(10))
    rocks("rh_rocks", [(0.95, 0.44, 0.015), (-0.96, -0.44, 0.012)], parent=root)


# ---------------------------------------------------------------------------------------------
# Venus: a city floating in the clouds

@building
def lift_cell(root, t):
    """A giant envelope of breathable air (on Venus, air floats): a tall cream balloon with a net of ribs and
    an orange band, moored to a frame by cables, with a valve and a light on top. Bigger at higher tiers,
    and a second, smaller envelope at tier 3."""
    detailed_pad(parent=root)
    zb = 0.07
    r = {1: 0.33, 2: 0.37, 3: 0.37}[t]
    hz = {1: 0.42, 2: 0.48, 3: 0.48}[t]
    cz = zb + 0.32 + hz * 0.85
    # The mooring frame: four posts and a ring, cables up to the envelope.
    for k in range(4):
        a = R(45 + 90 * k)
        px, py = math.cos(a) * 0.34, math.sin(a) * 0.34
        cyl(f"post{k}", 0.025, 0.24, (px, py, zb + 0.12), mat="metal", bevel=0.006, verts=12, parent=root)
        lamp(f"post_lamp{k}", (px, py, zb + 0.26), mat="glow_sparks", r=0.012, parent=root)
        pipe(f"cable{k}", (px, py, zb + 0.24), (math.cos(a) * r * 0.75, math.sin(a) * r * 0.75, cz - hz * 0.55), r=0.005,
             mat="dark", parent=root)
    torus("frame_ring", 0.34, 0.016, (0, 0, zb + 0.2), mat="hull_warm", parent=root)
    cyl("base_hub", 0.12, 0.08, (0, 0, zb + 0.04), mat="dark", bevel=0.02, parent=root)
    # The envelope, with its net of ribs.
    sphere("envelope", r, (0, 0, cz), mat="envelope", scale=(1, 1, hz / r), segments=40, parent=root)
    torus("band", r * 1.005, 0.02, (0, 0, cz), mat="envelope_band", parent=root)
    for k in range(8):
        a = R(22.5 * k)
        rib = torus(f"rib{k}", r * 1.008, 0.006, (0, 0, cz), mat="hull_warm", rot=(R(90), 0, a), parent=root)
        rib.scale = (1, hz / r, 1)
    cyl("valve", 0.05, 0.05, (0, 0, cz + hz + 0.01), mat="metal", bevel=0.01, verts=14, parent=root)
    lamp("top_lamp", (0, 0, cz + hz + 0.06), mat="glow_sparks", r=0.016, parent=root)
    if t >= 2:
        for k in range(3):
            a = R(120 * k + 30)
            box(f"gondola{k}", (0.07, 0.05, 0.04), (math.cos(a) * r * 0.9, math.sin(a) * r * 0.9, cz - hz * 0.62),
                mat="hull_warm", bevel=0.012, rot=(0, 0, a), parent=root)
            lamp(f"gondola_lamp{k}", (math.cos(a) * r * 0.97, math.sin(a) * r * 0.97, cz - hz * 0.6), mat="glow_bits",
                 r=0.008, parent=root)
    if t >= 3:
        sphere("envelope2", 0.16, (0.3, -0.28, zb + 0.5), mat="envelope", scale=(1, 1, 1.25), segments=24, parent=root)
        torus("band2", 0.161, 0.012, (0.3, -0.28, zb + 0.5), mat="envelope_band", parent=root)
        pipe("cable_b", (0.3, -0.28, zb + 0.3), (0.3, -0.28, zb + 0.08), r=0.004, mat="dark", parent=root)


@building
def acid_condenser(root, t):
    """Scoops sulphuric-acid droplets out of the clouds and splits water from them: an upturned scoop with
    vanes over a condensing column, its sight glass glowing acid-yellow, and a water tank with a blue band."""
    detailed_pad(parent=root)
    zb = 0.07
    cols = {1: [(-0.12, 0.06)], 2: [(-0.16, 0.08), (0.14, 0.14)], 3: [(-0.16, 0.08), (0.14, 0.14), (0.16, -0.14)]}[t]
    for i, (x, y) in enumerate(cols):
        h = 0.42 if i == 0 else 0.32
        cyl(f"column{i}", 0.09, h, (x, y, zb + h / 2), mat="hull", bevel=0.03, parent=root)
        for k in range(3):
            torus(f"col_band{i}{k}", 0.093, 0.008, (x, y, zb + h * (0.25 + 0.3 * k)), mat="panel", parent=root)
        a = R(-60)
        on_wall(f"sight_frame{i}", x, y, 0.09, a, zb + h * 0.55, (0.02, 0.06, 0.12), "dark", root, push=0.004, bevel=0.01)
        on_wall(f"sight{i}", x, y, 0.09, a, zb + h * 0.55, (0.02, 0.045, 0.1), "acid", root, push=0.012, bevel=0.01)
        # The scoop on top: an open cone facing the sky, with vanes.
        cyl(f"scoop{i}", 0.06, 0.12, (x, y, zb + h + 0.06), mat="metal", r2=0.16, bevel=0.0, verts=24, parent=root)
        for k in range(6):
            aa = R(60 * k)
            box(f"vane{i}{k}", (0.1, 0.006, 0.08), (x + math.cos(aa) * 0.08, y + math.sin(aa) * 0.08, zb + h + 0.07),
                mat="hull_warm", bevel=0.002, rot=(0, 0, aa), parent=root)
        lamp(f"col_lamp{i}", (x + 0.07, y - 0.05, zb + h - 0.02), mat="acid", r=0.01, parent=root)
    # The water tank and pipes.
    tank_h("tank", 0.18, -0.24, zb + 0.08, 0.26, 0.07, along="x", mat="hull_warm", band="blue", parent=root)
    pipe("feed", (cols[0][0], cols[0][1] - 0.08, zb + 0.1), (0.12, -0.24, zb + 0.1), r=0.014, mat="metal", parent=root)
    box("pump", (0.08, 0.07, 0.07), (-0.3, -0.28, zb + 0.035), mat="dark", bevel=0.015, parent=root)
    lamp("pump_lamp", (-0.3, -0.32, zb + 0.08), mat="glow_bits", r=0.01, parent=root)
    label("ac_label", "H2O", (0.18, -0.315, zb + 0.08), size=0.03, parent=root)


@building
def carbon_cracker(root, t):
    """Splits carbon dioxide into carbon and oxygen: a squat reactor with a glowing violet plasma window, intake
    fans drawing in the air, and a stack of black carbon bricks on a conveyor. A second reactor at tier 2,
    and a taller stack at tier 3."""
    detailed_pad(parent=root)
    zb = 0.07
    reactors = {1: [(-0.06, 0.08, 0.17)], 2: [(-0.12, 0.1, 0.15), (0.2, 0.16, 0.11)], 3: [(-0.12, 0.1, 0.16), (0.2, 0.16, 0.12)]}[t]
    for i, (x, y, r) in enumerate(reactors):
        cyl(f"reactor{i}", r, 0.3, (x, y, zb + 0.15), mat="hull", bevel=0.04, parent=root)
        dome(f"reactor_top{i}", r * 0.95, (x, y, zb + 0.3), mat="hull_warm", height=0.4, parent=root)
        torus(f"coil{i}a", r + 0.006, 0.012, (x, y, zb + 0.1), mat="proofs", parent=root)
        torus(f"coil{i}b", r + 0.006, 0.012, (x, y, zb + 0.2), mat="proofs", parent=root)
        on_wall(f"window_frame{i}", x, y, r, R(-70), zb + 0.15, (0.02, r * 0.7, 0.09), "dark", root, push=0.004, bevel=0.012)
        on_wall(f"window{i}", x, y, r, R(-70), zb + 0.15, (0.02, r * 0.55, 0.07), "glow_proofs", root, push=0.012, bevel=0.01)
        sp = empty(f"spin_fan{i}", (x, y, zb + 0.3 + r * 0.42), parent=root)
        cyl(f"fan_ring{i}", r * 0.5, 0.025, (x, y, zb + 0.3 + r * 0.4), mat="dark", bevel=0.005, parent=root)
        for k in range(3):
            box(f"fan_blade{i}{k}", (r * 0.85, 0.025, 0.006), (x, y, zb + 0.3 + r * 0.43), mat="metal", bevel=0.002,
                rot=(0, R(12), R(60 * k)), parent=sp)
    # The conveyor of carbon bricks.
    box("conveyor", (0.5, 0.1, 0.03), (0.05, -0.27, zb + 0.06), mat="dark", bevel=0.008, parent=root)
    for k in range(5):
        cyl(f"roller{k}", 0.012, 0.11, (-0.17 + k * 0.11, -0.27, zb + 0.075), mat="metal", bevel=0.0, verts=10,
            rot=(R(90), 0, 0), parent=root)
    stack = {1: 2, 2: 3, 3: 5}[t]
    for k in range(stack):
        box(f"brick{k}", (0.09, 0.07, 0.045), (0.2, -0.27 + (0.002 if k % 2 else -0.002), zb + 0.11 + k * 0.046),
            mat="carbon", bevel=0.008, rot=(0, 0, R(8 * (k % 2))), parent=root)
    box("brick_moving", (0.08, 0.06, 0.04), (-0.08, -0.27, zb + 0.1), mat="carbon", bevel=0.008, parent=root)
    pipe("o2_vent", (reactors[0][0], reactors[0][1] + reactors[0][2], zb + 0.25), (-0.36, 0.36, zb + 0.42), r=0.016, mat="metal", parent=root)
    cyl("o2_cap", 0.03, 0.04, (-0.36, 0.36, zb + 0.44), mat="hull_warm", bevel=0.008, verts=12, parent=root)
    label("cc_label", "C", (0.2, -0.32, zb + 0.13 + stack * 0.046), size=0.04, mat="proofs", parent=root)


@building
def silicon_works(root, t):
    """Mercury's Silicon Works: a mirror dish throwing focused sunlight into a furnace, a crystal puller on top
    drawing a shining silicon ingot out of the glowing melt, and a rack of blue wafers ready to go. A second puller
    at tier 2; a bigger dish and taller pullers at tier 3."""
    detailed_pad(parent=root)
    zb = 0.07
    # The furnace: a squat insulated block with a glowing port on the side facing the dish.
    fx, fy = 0.1, 0.1
    box("furnace", (0.34, 0.3, 0.2), (fx, fy, zb + 0.1), mat="hull_warm", bevel=0.04, parent=root)
    box("furnace_band", (0.35, 0.31, 0.03), (fx, fy, zb + 0.15), mat="orange", bevel=0.01, parent=root)
    for k in range(3):
        box(f"furnace_fin{k}", (0.02, 0.3, 0.12), (fx + 0.06 + k * 0.035, fy, zb + 0.07), mat="dark", bevel=0.004, parent=root)
    port = (fx - 0.17, fy, zb + 0.12)
    cyl("port_rim", 0.06, 0.03, port, mat="dark", bevel=0.008, rot=(0, R(90), 0), parent=root)
    cyl("port", 0.042, 0.036, port, mat="hot", bevel=0.004, rot=(0, R(90), 0), parent=root)
    # The mirror dish, fixed and aimed into the port.
    r = 0.17 if t < 3 else 0.21
    dc = (-0.25, -0.2, zb + 0.3)
    aim = (port[0] - dc[0], port[1] - dc[1], port[2] - dc[2])
    yaw = math.atan2(aim[1], aim[0])
    tilt = R(90) - math.atan2(aim[2], math.hypot(aim[0], aim[1]))
    cyl("dish_post", 0.03, 0.26, (dc[0], dc[1], zb + 0.13), mat="metal", bevel=0.008, parent=root)
    cyl("dish_foot", 0.08, 0.03, (dc[0], dc[1], zb + 0.015), mat="dark", bevel=0.008, parent=root)
    rot = (0, tilt, yaw)
    dish("mirror", r, 0.07, dc, mat="hull", rot=rot, parent=root)
    dish("mirror_inner", r * 0.95, 0.07, (dc[0] + 0.006 * math.cos(yaw), dc[1] + 0.006 * math.sin(yaw), dc[2] + 0.003),
         mat="ice", rot=rot, parent=root)
    pipe("beam_light", (dc[0], dc[1], dc[2]), port, r=0.012, mat="glow_sparks", parent=root)
    # The crystal pullers: a frame of rods round a silicon ingot rising out of the melt.
    pullers = {1: [(fx, fy)], 2: [(fx - 0.07, fy), (fx + 0.08, fy)], 3: [(fx - 0.07, fy), (fx + 0.08, fy)]}[t]
    h = 0.32 if t < 3 else 0.42
    top = zb + 0.2
    for i, (x, y) in enumerate(pullers):
        torus(f"melt{i}", 0.05, 0.012, (x, y, top + 0.01), mat="hot", parent=root)
        for k in range(3):
            a = R(120 * k + 30)
            pipe(f"rod{i}{k}", (x + 0.055 * math.cos(a), y + 0.055 * math.sin(a), top),
                 (x + 0.055 * math.cos(a), y + 0.055 * math.sin(a), top + h), r=0.008, mat="metal", parent=root)
        cyl(f"cap{i}", 0.065, 0.05, (x, y, top + h + 0.02), mat="dark", bevel=0.012, parent=root)
        lamp(f"cap_lamp{i}", (x, y, top + h + 0.055), mat="glow_sparks", r=0.012, parent=root)
        il = h * 0.55
        cyl(f"ingot{i}", 0.032, il, (x, y, top + 0.05 + il / 2 + 0.03), mat="silicon", bevel=0.01, verts=24, parent=root)
        cyl(f"ingot_tip{i}", 0.032, 0.05, (x, y, top + 0.055), mat="silicon", bevel=0.0, verts=24, r2=0.008, rot=(R(180), 0, 0),
            parent=root)
        pipe(f"pull_wire{i}", (x, y, top + 0.08 + il), (x, y, top + h), r=0.004, mat="dark", parent=root)
    # A rack of finished wafers, and a finished ingot on a cradle.
    box("rack", (0.16, 0.14, 0.03), (0.27, -0.27, zb + 0.015), mat="dark", bevel=0.008, parent=root)
    n = {1: 3, 2: 4, 3: 6}[t]
    for k in range(n):
        cyl(f"wafer{k}", 0.055, 0.008, (0.27, -0.27, zb + 0.035 + k * 0.014), mat="wafer", bevel=0.002, verts=24, parent=root)
    box("cradle", (0.16, 0.07, 0.03), (0.0, -0.33, zb + 0.015), mat="hull", bevel=0.008, parent=root)
    cyl("spare_ingot", 0.03, 0.15, (0.0, -0.33, zb + 0.06), mat="silicon", bevel=0.01, verts=24, rot=(0, R(90), 0), parent=root)
    pipe("power_line", (0.42, 0.36, zb + 0.02), (fx + 0.17, fy + 0.1, zb + 0.08), r=0.012, mat="dark", parent=root)
    label("si_label", "Si", (fx + 0.06, fy - 0.155, zb + 0.06), size=0.05, mat="sparks", parent=root)


@building
def dredge(root, t):
    """Lowers a heat-proof bucket 50 km on a cable to the 460 °C surface: a winch drum on an A-frame over a
    hatch in the deck, the cable running down into a glowing shaft, and a scorched spare bucket. A bigger
    drum at tier 2 and a second cable at tier 3."""
    detailed_pad(parent=root)
    zb = 0.07
    # The hatch: a dark shaft ringed with hazard stripes and a hot glow from far below.
    cyl("hatch_rim", 0.17, 0.03, (0.05, -0.02, zb + 0.015), mat="yellow", bevel=0.008, parent=root)
    cyl("hatch", 0.14, 0.032, (0.05, -0.02, zb + 0.017), mat="rubber", bevel=0.004, parent=root)
    cyl("hatch_glow", 0.1, 0.034, (0.05, -0.02, zb + 0.018), mat="hot", bevel=0.0, parent=root)
    # The A-frame and winch.
    for sy in (-1, 1):
        pipe(f"aframe{sy}a", (-0.22, sy * 0.2, zb + 0.02), (0.05, sy * 0.07, zb + 0.5), r=0.018, mat="orange", parent=root)
        pipe(f"aframe{sy}b", (0.32, sy * 0.2, zb + 0.02), (0.05, sy * 0.07, zb + 0.5), r=0.018, mat="orange", parent=root)
    box("aframe_top", (0.08, 0.2, 0.05), (0.05, 0, zb + 0.51), mat="dark", bevel=0.01, parent=root)
    pulley = empty("spin_pulley", (0.05, 0.0, zb + 0.47), parent=root)
    torus("pulley", 0.05, 0.014, (0.05, 0.0, zb + 0.47), mat="metal", rot=(R(90), 0, 0), parent=pulley)
    cables = [(0.05, -0.02)] if t < 3 else [(0.02, -0.03), (0.08, -0.01)]
    for i, (x, y) in enumerate(cables):
        pipe(f"cable{i}", (x, y, zb + 0.45), (x, y, zb - 0.02), r=0.005, mat="dark", parent=root)
    drum_r = 0.09 if t == 1 else 0.11
    drum = empty("spin_drum", (-0.24, 0.0, zb + 0.14), parent=root)
    cyl("drum", drum_r, 0.24, (-0.24, 0.0, zb + 0.14), mat="metal", bevel=0.01, rot=(R(90), 0, 0), parent=drum)
    for k in range(4):
        box(f"drum_rib{k}", (0.012, 0.25, drum_r * 2.05), (-0.24, 0.0, zb + 0.14), mat="dark", bevel=0.002,
            rot=(0, R(45 * k), 0), parent=drum)
    for sy in (-1, 1):
        box(f"drum_stand{sy}", (0.08, 0.03, 0.16), (-0.24, sy * 0.14, zb + 0.08), mat="hull_warm", bevel=0.01, parent=root)
    pipe("cable_feed", (-0.24, 0.0, zb + 0.14 + drum_r), (0.05, 0.0, zb + 0.47 + 0.05), r=0.005, mat="dark", parent=root)
    box("motor", (0.1, 0.08, 0.08), (-0.38, 0.12, zb + 0.04), mat="dark", bevel=0.015, parent=root)
    lamp("motor_lamp", (-0.38, 0.17, zb + 0.09), mat="glow_sparks", r=0.01, parent=root)
    # A scorched spare bucket.
    cyl("bucket", 0.07, 0.08, (0.32, 0.28, zb + 0.04), mat="dark", r2=0.05, bevel=0.01, parent=root)
    torus("bucket_rim", 0.07, 0.01, (0.32, 0.28, zb + 0.08), mat="hot", parent=root)
    hazard("dr_haz", -0.35, 0.35, -0.42, zb + 0.004, n=10, h=0.006, d=0.03, parent=root)


@building
def sky_foundry(root, t):
    """Venus's great project: a foundry that weaves carbon from the air into composite sheets. A long hall with
    roller looms feeding glossy black sheets, a furnace glowing orange, a carbon silo; stage 2 adds a second
    loom line and a chimney; stage 3 a tall weaving tower crowned with a lift envelope."""
    detailed_rect_pad(3, 2, parent=root)
    zb = 0.07
    # The hall.
    box("hall", (1.6, 0.9, 0.34), (-0.45, 0.25, zb + 0.17), mat="hull_warm", bevel=0.05, parent=root)
    vault("hall_roof", -1.24, 0.34, 0.25, zb + 0.34, 0.45, 0.16, mat="hull", parent=root)
    for k in range(6):
        vault(f"hall_rib{k}", -1.2 + k * 0.3, -1.18 + k * 0.3, 0.25, zb + 0.34, 0.455, 0.165, mat="panel", parent=root, bevel=0.004)
    for k in range(5):
        window_strip(f"hall_win{k}", 0.2, (-1.1 + k * 0.32, -0.205, zb + 0.22), height=0.06, mat="window", parent=root)
    label("sf_label", "SKY FOUNDRY", (-0.45, -0.21, zb + 0.09), size=0.06, parent=root).location.y = -0.215
    # The loom: rollers and black sheets coming out of the front of the hall.
    lines = 1 if t == 1 else 2
    for ln in range(lines):
        y = -0.42 - ln * 0.32
        box(f"loom_bed{ln}", (1.3, 0.22, 0.05), (-0.5, y, zb + 0.06), mat="dark", bevel=0.01, parent=root)
        for k in range(5):
            sp = empty(f"spin_roll{ln}{k}", (-1.05 + k * 0.28, y, zb + 0.14), parent=root)
            cyl(f"roll{ln}{k}", 0.04, 0.24, (-1.05 + k * 0.28, y, zb + 0.14), mat="metal", bevel=0.006, verts=20,
                rot=(R(90), 0, 0), parent=sp)
        box(f"sheet{ln}", (1.25, 0.2, 0.008), (-0.5, y, zb + 0.185), mat="carbon_sheet", bevel=0.002, parent=root)
        for k in range(3):
            box(f"stack{ln}{k}", (0.24, 0.2, 0.012), (0.42, y, zb + 0.09 + k * 0.016), mat="carbon_sheet", bevel=0.002, parent=root)
    # The furnace.
    cyl("furnace", 0.22, 0.42, (0.85, 0.35, zb + 0.21), mat="hull", bevel=0.05, parent=root)
    dome("furnace_top", 0.21, (0.85, 0.35, zb + 0.42), mat="hull_warm", height=0.5, parent=root)
    on_wall("furnace_door", 0.85, 0.35, 0.22, R(-90), zb + 0.16, (0.02, 0.14, 0.14), "hot", root, push=0.012, bevel=0.02)
    torus("furnace_band", 0.225, 0.014, (0.85, 0.35, zb + 0.32), mat="orange", parent=root)
    # The carbon silo.
    cyl("silo", 0.15, 0.6, (1.2, -0.45, zb + 0.3), mat="carbon", bevel=0.04, parent=root)
    dome("silo_top", 0.145, (1.2, -0.45, zb + 0.6), mat="metal", height=0.5, parent=root)
    pipe("silo_feed", (1.2, -0.3, zb + 0.5), (0.85, 0.2, zb + 0.4), r=0.02, mat="metal", parent=root)
    ladder("silo_ladder", 1.05, -0.45, zb + 0.02, zb + 0.6, facing=R(90), parent=root)
    if t >= 2:
        cyl("chimney", 0.06, 0.55, (0.6, 0.62, zb + 0.6), mat="hull_warm", bevel=0.01, parent=root)
        torus("chimney_band", 0.062, 0.01, (0.6, 0.62, zb + 0.8), mat="orange", parent=root)
        lamp("chimney_lamp", (0.6, 0.62, zb + 0.9), mat="glow_sparks", r=0.014, parent=root)
    if t >= 3:
        # The weaving tower, held up by its own envelope.
        for sx in (-1, 1):
            for sy in (-1, 1):
                pipe(f"tower_leg{sx}{sy}", (-1.1 + sx * 0.12, 0.55 + sy * 0.12, zb), (-1.1 + sx * 0.06, 0.55 + sy * 0.06, zb + 0.9),
                     r=0.016, mat="carbon", parent=root)
        for k in range(4):
            torus(f"tower_ring{k}", 0.1 - k * 0.012, 0.01, (-1.1, 0.55, zb + 0.2 + k * 0.22), mat="proofs", parent=root)
        sphere("tower_envelope", 0.24, (-1.1, 0.55, zb + 1.2), mat="envelope", scale=(1, 1, 1.3), segments=32, parent=root)
        torus("tower_band", 0.242, 0.016, (-1.1, 0.55, zb + 1.2), mat="envelope_band", parent=root)
        lamp("tower_lamp", (-1.1, 0.55, zb + 1.53), mat="glow_sparks", r=0.018, parent=root)
