"""More buildings and the three small models (drone, meteor, payload). Same conventions as buildings.py:
each builder takes (root, tier) and builds around the origin, standing on a w x h tile footprint."""
import math

from kit import (box, cyl, sphere, dome, torus, pipe, empty, legs, window_strip, dish, ico, rivets, vent, fins,
                 rail, ladder, lamp, cable, barrel, crate, rocks, hazard, label, seam, detailed_pad, detailed_rect_pad)

R = math.radians

# Footprints (tiles along x, tiles along y). Anything not listed is 1 x 1.
FOOTPRINTS = {
    "drone_bay": (2, 1), "observatory": (2, 2), "fusion": (2, 2), "mass_driver": (3, 1), "concentrator": (2, 2),
    "launch_pad": (2, 2), "transmitter": (2, 1), "receiver": (2, 1), "radiator": (2, 1), "flux_tap": (2, 2),
    "helios": (3, 2), "data_core": (2, 2), "shipyard": (3, 2), "ring_station": (3, 2),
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
