"""Star Birds style buildings, first batch: the Regolith Bore, Solar Array, Battery Bank, Smelter, Storage Silo and
Water Plant. What each does shows in its working parts: rock round the bore's pit and in its hoppers, a meter on the
battery, ore going into the smelter and molten metal coming out, stock behind the silo's windows, water in the bulb."""
import math

import bpy
import kit
from kit import box, cyl, sphere, dome, torus, pipe, empty
from sb import (R, TAU, building, Colours, group, place, drum, cap_dome, band, clamps, dashes, slots, studs, coil_stack,
                hex_panel, arm, ring_of, seam, panel_lines, rivets, grilles, window_strip, manifold, fins_round)


def rocks(name, x, y, z, r, n, root, mat="sb_rock", spread=1.0):
    """A little heap of rock chunks (a mound with a few loose pieces on it)."""
    sphere(f"{name}_mound", r, (x, y, z), mat=mat, scale=(1, 1, 0.45), parent=root, segments=16)
    for k in range(n):
        a = TAU * k / n + 0.4
        kit.ico(f"{name}{k}", r * 0.35, (x + math.cos(a) * r * 0.5 * spread, y + math.sin(a) * r * 0.5 * spread, z + r * 0.3), mat=mat,
                subdiv=1, rot=(k, k * 0.7, k * 1.3), parent=root)


def cut_above(obj, z_world, zc):
    """Delete the vertices of a sphere (centred at height zc) above a height: what's left is filled to that level."""
    bpy.context.view_layer.objects.active = obj
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="DESELECT")
    bpy.ops.object.mode_set(mode="OBJECT")
    for v in obj.data.vertices:
        v.select = v.co.z + zc > z_world
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.delete(type="VERT")
    bpy.ops.object.mode_set(mode="OBJECT")


# ---------------------------------------------------------------------------------------------
# Regolith Bore: a fluted bore turning in a pit ringed with dug-up rock, chutes carrying it down to ore hoppers

BORE = Colours("drill", body="#efe6d6", accent="#e8762c", dark="#24525a", trim="#f2c14e", glass="#8fd6f0")


def _flutes(name, r, z0, z1, turns, mat, root, n=2, t=0.016):
    """Smooth spiral flutes winding up a shaft (n starts, so it looks the same from every side): tubes along helices."""
    steps = int(turns * 20)
    for s in range(n):
        pts = []
        for k in range(steps + 1):
            u = k / steps
            a = s * TAU / n + u * turns * TAU
            pts.append((math.cos(a) * r, math.sin(a) * r, z0 + (z1 - z0) * u))
        for k in range(steps):
            pipe(f"{name}{s}_{k}", pts[k], pts[k + 1], r=t, mat=mat, parent=root)


@building("drill", 0.45)
def drill(root, lv):
    c = BORE
    drum("skirt", 0.39, 0.05, 0.0, c.dark, root)
    drum("housing", 0.36, 0.14, 0.05, c.body, root)
    seam("housing_seam", 0.361, 0.12, root)
    panel_lines("housing_panel", 0.361, 0.06, 0.18, 12, root, a0=TAU / 24)
    grilles("housing_vent", 0.362, 0.115, 4, root, c.accent, w=0.08, h=0.06, a0=R(-45))
    clamps("housing_clamp", 0.375, 0.1, 4, c.accent, root, a0=R(45))
    drum("deck", 0.34, 0.02, 0.19, c.dark, root)
    dashes("deck_dash", 0.31, 0.212, 16, c.trim, root)
    # The pit, ringed with chips of dug-up regolith.
    drum("pit", 0.14, 0.012, 0.205, "sb_gunmetal", root, verts=40)
    band("pit_rim", 0.145, 0.214, "sb_metal", root, t=0.01)
    for i, (a, x, y) in enumerate(ring_of(10, 0.19)):
        kit.ico(f"chip{i}", 0.018, (x, y, 0.222), mat="sb_rock", subdiv=1, rot=(i, i * 0.5, i * 0.9), parent=root)
    top = (0, 0.46, 0.54, 0.62, 0.72)[lv]
    # The bore: a shaft with spiral flutes, turning.
    spin = empty("spin_bore", (0, 0, 0.2), parent=root)
    drum("shaft", 0.05, top - 0.2, 0.2, "sb_metal", spin, verts=32)
    _flutes("flute", 0.075, 0.21, top - 0.04, 1.4 + 0.3 * lv, c.accent, spin)
    # The motor head: finned for cooling, a coupling under it and a cap.
    hr = (0, 0.13, 0.14, 0.15, 0.16)[lv]
    drum("coupling", 0.075, 0.03, top - 0.03, c.dark, root, verts=32)
    drum("head", hr, 0.1, top, c.body, root)
    fins_round("head_fin", hr, top + 0.015, top + 0.085, 18, root, c.accent, depth=0.018, t=0.007)
    drum("head_cap", hr * 0.72, 0.035, top + 0.1, c.dark, root)
    cap_dome("head_dome", hr * 0.45, top + 0.135, "sb_metal", root, height=0.6)
    # Chutes from the head down to the ore hoppers, full of regolith.
    n = 2 if lv == 1 else 4
    for i, (a, x, y) in enumerate(ring_of(n, 0.27, a0=0 if n == 2 else R(45))):
        drum(f"hopper{i}", 0.07, 0.08, 0.21, c.accent, root, x=x, y=y, verts=24, r2=0.08)
        rocks(f"ore{i}", x, y, 0.29, 0.06, 4, root)
        x0, y0 = math.cos(a) * hr * 0.9, math.sin(a) * hr * 0.9
        g = group(f"chute{i}_g", root)
        length = math.hypot(x - x0, y - y0) + 0.02
        dz = top + 0.02 - 0.32
        box(f"chute{i}", (math.hypot(length, dz), 0.05, 0.012), (0, 0, 0), mat="sb_metal", bevel=0.004, parent=g)
        for sy in (-1, 1):
            box(f"chute{i}_side{sy}", (math.hypot(length, dz), 0.008, 0.03), (0, sy * 0.025, 0.012), mat=c.accent, bevel=0.003, parent=g)
        place(g, ((x + x0) / 2, (y + y0) / 2, (top + 0.02 + 0.32) / 2), (0, math.atan2(dz, length), a))
    if lv >= 3:
        # A collar ring half way up the bore, with clamps, on four rods off the head.
        cz = 0.2 + (top - 0.2) * 0.45
        band("collar", 0.13, cz, c.accent, root, t=0.016)
        clamps("collar_clamp", 0.13, cz, 4, c.trim, root, size=0.028)
        for i, (a, x, y) in enumerate(ring_of(4, 0.13)):
            box(f"collar_rod{i}", (0.018, 0.018, top - cz), (x, y, (top + cz) / 2), mat="sb_metal", bevel=0.006, parent=root)
    if lv == 4:
        # The final level: a crown ring with clamps round the head, and a sensor eye on the cap.
        band("crown", 0.21, top + 0.05, c.trim, root, t=0.018)
        clamps("crown_clamp", 0.21, top + 0.05, 6, c.accent, root, size=0.032)
        cap_dome("crown_eye", 0.045, top + 0.16, c.glass, root, height=1.0)


# ---------------------------------------------------------------------------------------------
# Solar Array: hexagonal panels (pale blue glass, white spokes, a thick rim) on a post that follows the Sun

SOLAR = Colours("solar", body="#d4ece0", accent="#f2c14e", dark="#1f5f5a", trim="#ffffff", glass="#6ccaf5")


def _ribs(name, r, root, mat):
    """Ribs under a panel, from its middle out to its corners."""
    for k in range(6):
        a = math.pi / 6 + k * math.pi / 3
        box(f"{name}{k}", (r, 0.012, 0.014), (math.cos(a) * r / 2, math.sin(a) * r / 2, -0.012), mat=mat, bevel=0.003, rot=(0, 0, a),
            parent=root)


@building("solar", 0.5)
def solar(root, lv):
    c = SOLAR
    drum("foot", 0.15, 0.04, 0.0, c.dark, root)
    drum("inverter", 0.12, 0.06, 0.04, c.body, root)
    grilles("inverter_vent", 0.122, 0.07, 3, root, c.accent, w=0.05, h=0.035, k=3)
    seam("inverter_seam", 0.122, 0.095, root)
    post = (0, 0.24, 0.26, 0.28, 0.3)[lv]
    drum("post", 0.04, post - 0.1, 0.1, "sb_metal", root, verts=24)
    for i, (a, x, y) in enumerate(ring_of(4, 0.048, a0=R(45))):
        pipe(f"cable{i}", (x, y, 0.1), (x, y, post - 0.02), r=0.007, mat=c.dark, parent=root)
    drum("junction", 0.06, 0.04, post - 0.04, c.accent, root, verts=24)
    sun = empty("sun_panels", (0, 0, post), parent=root)
    g = group("panels", sun)
    if lv == 1:
        hex_panel("hex", 0.34, c, g)
        _ribs("hex_rib", 0.34, g, "sb_gunmetal")
    elif lv == 2:
        # Three panels in a trefoil round a hub.
        for i, (a, x, y) in enumerate(ring_of(3, 0.2, a0=R(90))):
            h = group(f"hex{i}_g", g)
            hex_panel(f"hex{i}", 0.17, c, h)
            _ribs(f"hex{i}_rib", 0.17, h, "sb_gunmetal")
            place(h, (x, y, 0))
        drum("hub", 0.06, 0.04, -0.01, c.accent, g, verts=24)
    else:
        # A flower of seven: one in the middle and six round it, edge to edge.
        r = 0.13 if lv == 3 else 0.14
        gap = 2 * r * 1.14 * math.cos(math.pi / 6) + 0.012
        spots = [(0.0, 0.0)] + [(x, y) for a, x, y in ring_of(6, gap)]
        for i, (x, y) in enumerate(spots):
            if lv == 4 and i == 0:
                continue
            h = group(f"hex{i}_g", g)
            hex_panel(f"hex{i}", r, c, h)
            _ribs(f"hex{i}_rib", r, h, "sb_gunmetal")
            place(h, (x, y, 0))
        if lv == 4:
            # The final level: a sun tracker in the middle, a glass eye on a short drum.
            drum("tracker", 0.1, 0.06, 0.0, c.accent, g, verts=32)
            seam("tracker_seam", 0.101, 0.03, g)
            cap_dome("tracker_eye", 0.075, 0.06, c.glass, g, height=0.8)
            band("tracker_ring", 0.09, 0.06, c.dark, g, t=0.01)
    drum("mount", 0.065, 0.03, -0.03, c.accent, g, verts=24)
    place(g, (0, 0, post + 0.03), (R(22), 0, 0))


# ---------------------------------------------------------------------------------------------
# Battery Bank: cells with cooling ribs, a charge meter round each, and insulated terminals joined by bus bars

BATT = Colours("battery", body="#eef2f6", accent="#6fcf5a", dark="#1d4650", trim="#f2c14e", glass="#a8f0c0")


def battery_cell(name, r, h, z0, root, x=0.0, y=0.0, meters=1, ribs=True):
    c = BATT
    drum(f"{name}_body", r, h, z0, c.body, root, x=x, y=y, bevel=r * 0.08)
    if ribs:
        fins_round(f"{name}_rib", r, z0 + h * 0.08, z0 + h * 0.22, 16, root, c.dark, depth=0.012, t=0.006, x=x, y=y)
    for m in range(meters):
        mz = z0 + h * (0.34 + 0.3 * m)
        drum(f"{name}_meter{m}", r * 1.01, h * 0.15, mz, c.dark, root, x=x, y=y, bevel=0.004)
        slots(f"{name}_bar{m}_", r * 1.02, mz + h * 0.075, 12 if r > 0.1 else 8, c.accent, root, w=r * 0.3, h=h * 0.09, x=x, y=y,
              depth=0.01)
    seam(f"{name}_seam", r * 1.005, z0 + h * 0.92, root, x=x, y=y)
    cap_dome(f"{name}_top", r * 0.99, z0 + h, c.body, root, height=0.22, x=x, y=y)
    tz = z0 + h + r * 0.2
    drum(f"{name}_term", r * 0.22, 0.03, tz, "sb_metal", root, x=x, y=y, verts=20)
    for k in range(3):
        band(f"{name}_insul{k}", r * 0.2 - k * 0.004, tz + 0.04 + k * 0.022, c.trim, root, t=max(0.006, r * 0.05), x=x, y=y)
    drum(f"{name}_post", r * 0.08, 0.08, tz + 0.02, "sb_metal", root, x=x, y=y, verts=16)
    return tz + 0.1


@building("battery", 0.35)
def battery(root, lv):
    c = BATT
    drum("foot", 0.26, 0.04, 0.0, c.dark, root)
    grilles("foot_vent", 0.262, 0.02, 4, root, c.dark, slat="sb_metal", w=0.06, h=0.026, k=3, a0=R(45))
    if lv <= 2:
        h = 0.32 if lv == 1 else 0.42
        battery_cell("cell", 0.21, h, 0.04, root, meters=lv)
        clamps("clamp", 0.215, 0.07, 4, c.accent, root, a0=R(45))
        return
    # Levels 3 and 4: a big middle cell and four small ones round it, their terminals joined by bus bars.
    h = 0.44 if lv == 3 else 0.5
    tip = battery_cell("cell", 0.16, h, 0.04, root, meters=2)
    for i, (a, x, y) in enumerate(ring_of(4, 0.255, a0=R(45))):
        stip = battery_cell(f"sat{i}", 0.07, h * 0.6, 0.04, root, x=x, y=y, ribs=False)
        pipe(f"bus{i}", (x, y, stip - 0.02), (math.cos(a) * 0.03, math.sin(a) * 0.03, tip - 0.02), r=0.01, mat="sb_metal", parent=root)
    if lv == 4:
        # The final level: a capacitor coil on the big cell's terminal, under a charge sphere.
        coil_stack("coil", 0.06, tip, tip + 0.16, 5, c.accent, c.dark, root)
        sphere("orb", 0.05, (0, 0, tip + 0.22), mat="sb_metal", parent=root)
        band("orb_ring", 0.055, tip + 0.22, c.trim, root, t=0.01)


# ---------------------------------------------------------------------------------------------
# Smelter: ore going in at the top, molten metal glowing in the furnace's portholes, pouring out of spouts into moulds

SMELT = Colours("smelter", body="#cfc8e8", accent="#d9483f", dark="#33265e", trim="#f0943a", glass="#ff9b3a")


def porthole(name, r, z, a, size, root, rim, glass):
    """A round window in a wall facing outwards along angle a."""
    x, y = math.cos(a) * r, math.sin(a) * r
    cyl(f"{name}_glass", size, 0.02, (x, y, z), mat=glass, bevel=0.0, verts=24, rot=(0, R(90), a), parent=root)
    torus(f"{name}_rim", size, size * 0.18, (x, y, z), mat=rim, rot=(0, R(90), a), parent=root)


def spout_and_mould(name, a, r0, z, root, c):
    """A tapping spout out of the furnace, pouring molten metal into a casting trough built into the foot's rim."""
    x0, y0 = math.cos(a) * r0, math.sin(a) * r0
    g = group(f"{name}_g", root)
    box(f"{name}_spout", (0.07, 0.04, 0.02), (0.035, 0, 0), mat=c.dark, bevel=0.006, parent=g)
    box(f"{name}_metal", (0.06, 0.022, 0.01), (0.035, 0, 0.01), mat="sb_molten", bevel=0.003, parent=g)
    place(g, (x0, y0, z), (0, R(25), a))
    mx, my = math.cos(a) * (r0 + 0.06), math.sin(a) * (r0 + 0.06)
    pipe(f"{name}_pour", (mx, my, z - 0.03), (mx, my, 0.045), r=0.007, mat="sb_molten", parent=root)
    g2 = group(f"{name}_trough_g", root)
    box(f"{name}_trough", (0.1, 0.12, 0.05), (0, 0, 0.025), mat="sb_gunmetal", bevel=0.01, parent=g2)
    box(f"{name}_trough_metal", (0.08, 0.1, 0.01), (0, 0, 0.05), mat="sb_molten", bevel=0.003, parent=g2)
    for k in (-1, 1):
        box(f"{name}_ingot{k}", (0.05, 0.022, 0.016), (0.0, k * 0.032, 0.06), mat="sb_ingot", bevel=0.005, parent=g2)
    place(g2, (mx, my, 0.0), (0, 0, a))


@building("smelter", 0.6)
def smelter(root, lv):
    c = SMELT
    drum("foot", 0.47, 0.05, 0.0, c.dark, root)
    fh = (0, 0.16, 0.18, 0.2, 0.22)[lv]
    drum("furnace", 0.43, fh, 0.05, c.accent, root)
    seam("furnace_seam", 0.431, 0.05 + fh * 0.82, root)
    panel_lines("furnace_panel", 0.431, 0.06, 0.05 + fh * 0.8, 16, root)
    for i in range(8):
        porthole(f"port{i}", 0.432, 0.05 + fh * 0.45, TAU * (i + 0.5) / 8, 0.03, root, c.dark, c.glass)
    dr = 0.39
    cap_dome("dome", dr, 0.05 + fh, c.body, root, height=0.55)
    rivets("dome_rivet", 0.4, 0.05 + fh + 0.012, 32, root)
    seam("dome_seam", dr * 0.93, 0.05 + fh + dr * 0.55 * 0.37, root)
    clamps("dome_clamp", 0.42, 0.05 + fh, 6, c.trim, root)
    # The ore hopper on top, full of regolith, feeding the furnace.
    top = 0.05 + fh + dr * 0.55
    drum("hopper_neck", 0.09, 0.05, top - 0.03, c.dark, root, verts=32)
    drum("hopper", 0.15, 0.11, top + 0.02, "sb_metal", root, r2=0.2, verts=40)
    band("hopper_rim", 0.2, top + 0.13, c.trim, root, t=0.012)
    rocks("hopper_ore", 0, 0, top + 0.12, 0.15, 6, root, spread=1.3)
    # Chimneys (heat-proof, banded) evenly round the hopper.
    nch = 2 if lv <= 2 else 4
    chh = (0, 0.2, 0.24, 0.28, 0.34)[lv]
    for i, (a, x, y) in enumerate(ring_of(nch, 0.27, a0=R(90))):
        z0 = 0.05 + fh + dr * 0.55 * math.sqrt(max(0.0, 1 - (0.27 / dr) ** 2)) - 0.02
        drum(f"chimney{i}", 0.045, chh, z0, c.body, root, x=x, y=y, verts=24)
        for k in range(2):
            band(f"chimney_band{i}_{k}", 0.046, z0 + chh * (0.35 + 0.35 * k), c.accent, root, t=0.008, x=x, y=y)
        band(f"chimney_lip{i}", 0.044, z0 + chh, c.dark, root, t=0.01, x=x, y=y)
        drum(f"chimney_mouth{i}", 0.036, 0.01, z0 + chh - 0.008, "sb_gunmetal", root, x=x, y=y, bevel=0.0)
    # Spouts pouring into moulds.
    ns = 2 if lv == 1 else 4
    for i, (a, x, y) in enumerate(ring_of(ns, 0.0, a0=R(0) if ns == 2 else R(45))):
        spout_and_mould(f"spout{i}", a, 0.43, 0.05 + fh * 0.25, root, c)
    if lv >= 3:
        # A heat-exchanger manifold round the furnace's top.
        manifold("exhaust", 0.45, 0.05 + fh * 0.9, 8, root, "sb_metal", t=0.01)
    if lv == 4:
        # The final level: an arc electrode crown over the hopper.
        band("crown", 0.24, top + 0.22, c.trim, root, t=0.016)
        for i, (a, x, y) in enumerate(ring_of(3, 0.08)):
            pipe(f"electrode{i}", (x, y, top + 0.32), (x * 0.6, y * 0.6, top + 0.12), r=0.014, mat="sb_metal", parent=root)
        drum("electrode_frame", 0.12, 0.03, top + 0.31, c.dark, root, verts=32)
        for i, (a, x, y) in enumerate(ring_of(4, 0.24, a0=R(45))):
            pipe(f"crown_rod{i}", (x, y, top + 0.22), (x * 0.5, y * 0.5, top + 0.31), r=0.01, mat=c.body, parent=root)


# ---------------------------------------------------------------------------------------------
# Storage Silo: a tank with a window band showing its stock in layers; satellite tanks, a walkway and a crane later

STORE = Colours("storage", body="#f3ead6", accent="#2aa898", dark="#25304f", trim="#f2c14e", glass="#9ee8ff")


def store_tank(name, r, h, z0, root, x=0.0, y=0.0, c=STORE, window=True):
    """A tank: solid below and above, and between them a window band where the stock inside shows, in layers."""
    lo = h * 0.36
    wh = h * 0.3
    drum(f"{name}_low", r, lo, z0, c.body, root, x=x, y=y, bevel=r * 0.05)
    if window:
        z = z0 + lo
        for k, (m, share) in enumerate((("sb_rock", 0.4), ("sb_ingot", 0.35), ("sb_ice", 0.25))):
            drum(f"{name}_stock{k}", r * 0.9, wh * share, z, m, root, x=x, y=y, bevel=0.002)
            z += wh * share
        for i in range(8):
            a = TAU * i / 8
            box(f"{name}_mullion{i}", (0.014, max(0.012, r * 0.08), wh), (x + math.cos(a) * r * 0.97, y + math.sin(a) * r * 0.97,
                z0 + lo + wh / 2), mat=c.dark, bevel=0.003, rot=(0, 0, a), parent=root)
    else:
        drum(f"{name}_mid", r, wh, z0 + lo, c.body, root, x=x, y=y, bevel=0.0)
    drum(f"{name}_high", r, h - lo - wh, z0 + lo + wh, c.body, root, x=x, y=y, bevel=r * 0.05)
    band(f"{name}_sill", r * 1.0, z0 + lo, c.accent, root, t=max(0.008, r * 0.05), x=x, y=y)
    band(f"{name}_lintel", r * 1.0, z0 + lo + wh, c.accent, root, t=max(0.008, r * 0.05), x=x, y=y)
    cap_dome(f"{name}_dome", r * 0.98, z0 + h, c.body, root, height=0.35, x=x, y=y)
    return z0 + h + r * 0.98 * 0.35


@building("storage", 0.55)
def storage(root, lv):
    c = STORE
    drum("foot", 0.36, 0.05, 0.0, c.dark, root)
    h = (0, 0.36, 0.44, 0.48, 0.58)[lv]
    top = store_tank("tank", 0.32, h, 0.05, root)
    panel_lines("tank_panel", 0.321, 0.06, 0.05 + h * 0.36, 12, root)
    clamps("tank_clamp", 0.33, 0.09, 4, c.trim, root, a0=R(45))
    # Loading hatches round the roof.
    for i, (a, x, y) in enumerate(ring_of(4, 0.18, a0=R(45))):
        z = 0.05 + h + 0.32 * 0.35 * math.sqrt(max(0.0, 1 - (0.18 / 0.31) ** 2)) - 0.01
        drum(f"hatch{i}", 0.045, 0.035, z, c.accent, root, x=x, y=y, verts=24)
        band(f"hatch_wheel{i}", 0.03, z + 0.04, c.dark, root, t=0.006, x=x, y=y)
    drum("roof_hub", 0.08, 0.05, top - 0.03, c.dark, root, verts=32)
    if lv >= 2:
        # Satellite tanks round the big one, joined by bridges.
        n = 4 if lv == 2 else 6
        for i, (a, x, y) in enumerate(ring_of(n, 0.44, a0=R(45) if n == 4 else R(30))):
            store_tank(f"sat{i}", 0.085, h * 0.55, 0.0, root, x=x, y=y)
            arm(f"bridge{i}", a, 0.3, 0.37, h * 0.45, c.accent, root, t=0.022)
    if lv >= 3:
        # A walkway round the tank, with clamps.
        band("walk", 0.35, 0.05 + h * 0.8, c.dark, root, t=0.016)
        clamps("walk_clamp", 0.35, 0.05 + h * 0.8, 6, c.trim, root, size=0.03)
    if lv == 4:
        # The final level: a crane that turns on the roof, its hook over the hatches.
        spin = empty("spin_crane", (0, 0, top + 0.02), parent=root)
        drum("crane_turret", 0.07, 0.06, top + 0.02, c.accent, spin, verts=32)
        box("crane_jib", (0.4, 0.035, 0.035), (0.12, 0, top + 0.1), mat=c.trim, bevel=0.01, parent=spin)
        box("crane_counter", (0.08, 0.06, 0.05), (-0.1, 0, top + 0.1), mat=c.dark, bevel=0.012, parent=spin)
        pipe("crane_line", (0.3, 0, top + 0.09), (0.3, 0, top - 0.05), r=0.004, mat=c.dark, parent=spin)
        box("crane_hook", (0.03, 0.03, 0.02), (0.3, 0, top - 0.06), mat="sb_metal", bevel=0.006, parent=spin)


# ---------------------------------------------------------------------------------------------
# Water Plant: a glass bulb of clean water (its waterline showing) in a cage, fed by filter columns and an ice hopper

WATER = Colours("water_plant", body="#eef5fb", accent="#e86b9a", dark="#1e5e6a", trim="#f2c14e", glass="#3fa9f5")
kit.PALETTE["water_plant_air"] = ("#d6f3ff", 0.1, 0.05, 0)


def water_bulb(name, r, z, root, x=0.0, y=0.0, c=WATER, fill=0.6):
    """A glass bulb with water in its lower part (the waterline shows), on a collar, with a neck and a valve."""
    zc = z + r
    sphere(f"{name}_air", r, (x, y, zc), mat="water_plant_air", parent=root)
    water = sphere(f"{name}_water", r * 1.004, (x, y, zc), mat=c.glass, parent=root)
    cut = zc - r + 2 * r * fill
    cut_above(water, cut, zc)
    band(f"{name}_waterline", math.sqrt(max(0.0, r * r - (cut - zc) ** 2)) * 1.01, cut, c.accent, root, t=max(0.004, r * 0.025), x=x, y=y)
    drum(f"{name}_collar", r * 0.62, r * 0.2, z - r * 0.02, c.body, root, x=x, y=y, verts=32)
    drum(f"{name}_neck", r * 0.28, r * 0.36, z + r * 1.9, c.body, root, x=x, y=y, verts=24)
    torus(f"{name}_valve", r * 0.3, max(0.006, r * 0.04), (x, y, z + r * 2.28), mat=c.accent, parent=root)
    sphere(f"{name}_cap", r * 0.18, (x, y, z + r * 2.32), mat=c.dark, scale=(1, 1, 0.6), parent=root, segments=16)


def filter_column(name, x, y, h, root, c=WATER):
    """A filter: a column with a window showing its layers of sand and gravel."""
    drum(name, 0.06, h, 0.0, c.body, root, x=x, y=y)
    z = h * 0.25
    for k, m in enumerate(("sb_rock", "sb_metal", "water_plant_air")):
        drum(f"{name}_layer{k}", 0.061, h * 0.12, z, m, root, x=x, y=y, bevel=0.002)
        z += h * 0.12
    band(f"{name}_band", 0.062, h * 0.24, c.accent, root, t=0.008, x=x, y=y)
    band(f"{name}_band2", 0.062, z, c.accent, root, t=0.008, x=x, y=y)
    cap_dome(f"{name}_cap", 0.059, h, c.dark, root, height=0.5, x=x, y=y)


@building("water_plant", 0.5)
def water_plant(root, lv):
    c = WATER
    drum("foot", 0.33, 0.05, 0.0, c.dark, root)
    drum("base", 0.3, 0.1, 0.05, c.body, root)
    grilles("base_vent", 0.302, 0.1, 6, root, c.accent, w=0.06, h=0.05)
    seam("base_seam", 0.301, 0.135, root)
    br = (0, 0.19, 0.21, 0.21, 0.24)[lv]
    water_bulb("bulb", br, 0.15, root, fill=0.45 + 0.08 * lv)
    for k in range(2):
        torus(f"cage{k}", br * 1.05, 0.007, (0, 0, 0.15 + br), mat="sb_metal", rot=(R(90), 0, R(45) + k * R(90)), parent=root)
    band("cage_belt", br * 1.05, 0.15 + br, "sb_metal", root, t=0.007)
    if lv == 1:
        # Ice hoppers on the base, feeding it.
        for i, (a, x, y) in enumerate(ring_of(2, 0.22)):
            drum(f"ice_hopper{i}", 0.06, 0.06, 0.15, c.accent, root, x=x, y=y, verts=24, r2=0.075)
            for k, (b, ix, iy) in enumerate(ring_of(4, 0.03)):
                box(f"ice{i}_{k}", (0.03, 0.03, 0.03), (x + ix, y + iy, 0.22), mat="sb_ice", bevel=0.006, rot=(k, k * 0.5, k), parent=root)
    else:
        n = 4 if lv == 2 else 6
        for i, (a, x, y) in enumerate(ring_of(n, 0.38, a0=R(45) if n == 4 else R(30))):
            if lv >= 3 and i % 2 == 0:
                water_bulb(f"small{i}", 0.07, 0.0, root, x=x, y=y, fill=0.6)
            else:
                filter_column(f"filter{i}", x, y, 0.24 if lv < 4 else 0.3, root)
            arm(f"feed{i}", a, 0.29, 0.33, 0.1, c.glass, root, t=0.02)
    if lv >= 3:
        dashes("base_dash", 0.24, 0.153, 12, c.trim, root)
    if lv == 4:
        # The final level: a crown ring round the neck with clamps.
        band("crown", br * 0.55, 0.15 + br * 2.05, c.trim, root, t=0.014)
        clamps("crown_clamp", br * 0.55, 0.15 + br * 2.05, 4, c.accent, root, size=0.028, a0=R(45))
