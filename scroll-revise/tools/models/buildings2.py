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
    bx, by = 0.55, -0.45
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
