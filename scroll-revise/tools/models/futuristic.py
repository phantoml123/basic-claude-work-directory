"""The buildings in the new style: smooth, rounded, futuristic structures (soft white shells blocked out in each kind of
building's colour, dark glass windows, coils, pipes and machinery), standing anywhere on the ground rather than on square
tiles. No neon: lights are small and soft, and nothing glows in rings.

Each building has four levels, and each level looks clearly different:
    1  the basic building: one compact module
    2  bigger and busier: more modules, a taller core
    3  the specialised building: a wider foundation and a ring of extra kit round it
    4  the final level (paid in epic material): the biggest, most built-up version, with extra machinery on top

The colours say what a building is for: orange extraction, yellow power, teal refining and storage, blue logistics,
violet special. SHAPES gives each building's footprint on the ground, the same at every level: ("circle", radius) or
("rect", width, depth). Children of empties named spin_*, bob_* and sun_* are animated by the game, as before.
"""
import math

import kit
from kit import box, cyl, sphere, dome, torus, pipe, empty, lamp

R = math.radians

kit.PALETTE.update({
    "shell": ("#f3f0e8", 0.0, 0.3, 0),
    "shell_shade": ("#d5d9e1", 0.0, 0.38, 0),
    "navy": ("#26304a", 0.1, 0.35, 0),
    "steel": ("#8f9bb0", 0.75, 0.28, 0),
    "visor": ("#3d6bd6", 0.2, 0.06, 0.5),
    "acc_extract": ("#ff8a3d", 0.0, 0.32, 0),
    "acc_power": ("#ffc23a", 0.0, 0.32, 0),
    "acc_store": ("#2ec4b6", 0.0, 0.32, 0),
    "acc_logi": ("#4a9dff", 0.0, 0.32, 0),
    "acc_special": ("#a77bff", 0.0, 0.32, 0),
    "glass_dark": ("#2c4a78", 0.3, 0.06, 0.12),
    "lamp_soft": ("#fff0d6", 0.0, 0.3, 1.0),
})

SHAPES = {}
BUILDINGS4 = {}
LEVELS = {}


def building(game_id, shape, levels=4):
    """Register a builder (root, level) under the building's id in the game, with its footprint shape and how many
    levels (or stages) it has."""
    def wrap(fn):
        BUILDINGS4[game_id] = fn
        SHAPES[game_id] = shape
        LEVELS[game_id] = levels
        return fn
    return wrap


# ---------------------------------------------------------------------------------------------
# Shared parts

def octa_pad(p, r, accent, level, root, sides=8):
    """A faceted foundation: a stepped many-sided slab, its rim panels picked out in the building's colour on
    alternate sides, a deck with seams, and marker lights at the corners (more of them as it levels up)."""
    rot = (0, 0, math.pi / sides)
    cyl(f"{p}base", r, 0.05, (0, 0, 0.025), mat="navy", bevel=0.012, verts=sides, rot=rot, parent=root)
    cyl(f"{p}step", r * 0.95, 0.04, (0, 0, 0.065), mat="shell_shade", bevel=0.012, verts=sides, rot=rot, parent=root)
    cyl(f"{p}deck", r * 0.83, 0.025, (0, 0, 0.09), mat="shell", bevel=0.008, verts=sides, rot=rot, parent=root)
    side = 2 * r * 0.95 * math.sin(math.pi / sides)
    for i in range(sides):
        a = 2 * math.pi * (i + 0.5) / sides
        rr = r * 0.95 * math.cos(math.pi / sides)
        if i % 2 == 0:
            box(f"{p}rim{i}", (0.03, side * 0.7, 0.03), (math.cos(a) * (rr + 0.006), math.sin(a) * (rr + 0.006), 0.065),
                mat=accent, bevel=0.008, rot=(0, 0, a), parent=root)
        else:
            box(f"{p}vent{i}", (0.02, side * 0.5, 0.018), (math.cos(a) * (rr + 0.004), math.sin(a) * (rr + 0.004), 0.065),
                mat="navy", bevel=0.004, rot=(0, 0, a), parent=root)
    for i in range(sides):
        a = 2 * math.pi * i / sides
        if i % (2 if level < 3 else 1) == 0:
            lamp(f"{p}light{i}", (math.cos(a) * r * 0.9, math.sin(a) * r * 0.9, 0.092), mat="lamp_soft", r=0.011, parent=root)
    # Seams across the deck.
    for i in range(sides // 2):
        a = math.pi * i / (sides // 2)
        box(f"{p}seam{i}", (r * 1.55, 0.006, 0.004), (0, 0, 0.103), mat="shell_shade", bevel=0.0, rot=(0, 0, a), parent=root)


def rect_pad(p, w, d, accent, level, root):
    """A rectangular foundation with chamfered corners: a dark slab, a pale step, a deck, the building's colour along
    its long edges, and lights in the corners."""
    box(f"{p}base", (w, d, 0.05), (0, 0, 0.025), mat="navy", bevel=0.03, parent=root)
    box(f"{p}step", (w - 0.04, d - 0.04, 0.04), (0, 0, 0.065), mat="shell_shade", bevel=0.025, parent=root)
    box(f"{p}deck", (w - 0.12, d - 0.12, 0.025), (0, 0, 0.09), mat="shell", bevel=0.01, parent=root)
    for sy in (-1, 1):
        box(f"{p}edge{sy}", (w * 0.7, 0.03, 0.03), (0, sy * (d / 2 - 0.012), 0.065), mat=accent, bevel=0.008, parent=root)
    for sx in (-1, 1):
        box(f"{p}end{sx}", (0.02, d * 0.5, 0.018), (sx * (w / 2 - 0.012), 0, 0.065), mat="navy", bevel=0.004, parent=root)
    k = 0
    for sx in (-1, 1):
        for sy in (-1, 1):
            lamp(f"{p}light{k}", (sx * (w / 2 - 0.08), sy * (d / 2 - 0.08), 0.1), mat="lamp_soft", r=0.012, parent=root)
            k += 1
    for i in range(int(w / 0.25)):
        box(f"{p}seam{i}", (0.006, d - 0.14, 0.004), (-w / 2 + 0.2 + i * 0.25, 0, 0.103), mat="shell_shade", bevel=0.0, parent=root)


def capsule(name, r, h, loc, mat="shell", root=None, cap=None, verts=48):
    """An upright capsule: a cylinder with domed ends (the top one in [cap] if given); loc is the bottom centre."""
    x, y, z = loc
    body = max(0.0, h - 2 * r)
    cyl(f"{name}_body", r, body, (x, y, z + r + body / 2), mat=mat, bevel=0.0, verts=verts, parent=root)
    sphere(f"{name}_top", r, (x, y, z + r + body), mat=cap or mat, parent=root)
    sphere(f"{name}_bot", r, (x, y, z + r), mat=mat, parent=root)


def coil(name, r, z0, z1, n, root, loc=(0, 0), mat="steel", t=0.014):
    """An emitter coil: a stack of metal windings round a dark core."""
    x, y = loc
    cyl(f"{name}_core", r * 0.55, z1 - z0, (x, y, (z0 + z1) / 2), mat="navy", bevel=0.006, verts=24, parent=root)
    for k in range(n):
        z = z0 + (z1 - z0) * (k + 0.5) / n
        torus(f"{name}_turn{k}", r * (1.0 - 0.06 * abs(k - (n - 1) / 2) / max(1, n)), t, (x, y, z), mat=mat, parent=root)
    cyl(f"{name}_capT", r * 0.75, 0.025, (x, y, z1), mat="shell_shade", bevel=0.008, verts=24, parent=root)
    cyl(f"{name}_capB", r * 0.75, 0.025, (x, y, z0), mat="shell_shade", bevel=0.008, verts=24, parent=root)


def window_band(name, r, z, n, mat="glass_dark", h=0.035, root=None, centre=(0, 0)):
    """Dark glass slit windows round a cylinder."""
    cx, cy = centre
    for i in range(n):
        a = 2 * math.pi * (i + 0.5) / n
        box(f"{name}{i}", (0.014, r * 0.4, h), (cx + math.cos(a) * r, cy + math.sin(a) * r, z), mat=mat,
            bevel=0.004, rot=(0, 0, a), parent=root)


def hatch(name, loc, facing, w=0.08, h=0.1, root=None, accent="acc_extract"):
    """A rounded door on a wall facing angle [facing] (radians), with a coloured frame and a little light."""
    x, y, z = loc
    box(f"{name}_frame", (0.014, w + 0.02, h + 0.02), (x, y, z), mat=accent, bevel=0.006, rot=(0, 0, facing), parent=root)
    box(f"{name}_door", (0.016, w, h), (x + math.cos(facing) * 0.003, y + math.sin(facing) * 0.003, z), mat="shell_shade",
        bevel=0.008, rot=(0, 0, facing), parent=root)
    lamp(f"{name}_lamp", (x + math.cos(facing) * 0.012, y + math.sin(facing) * 0.012, z + h / 2 + 0.025), mat="lamp_soft", r=0.008,
         parent=root)


def struts(name, n, r0, r1, z0, z1, root, mat="shell", joint="acc_extract", a0=0.0):
    """Struts leaning in from the foundation to a collar, with coloured ball joints."""
    for i in range(n):
        a = a0 + 2 * math.pi * i / n
        p0 = (math.cos(a) * r0, math.sin(a) * r0, z0)
        p1 = (math.cos(a) * r1, math.sin(a) * r1, z1)
        pipe(f"{name}{i}", p0, p1, r=0.018, mat=mat, parent=root)
        sphere(f"{name}_j0_{i}", 0.026, p0, mat=joint, parent=root)
        sphere(f"{name}_j1_{i}", 0.024, p1, mat=joint, parent=root)


# ---------------------------------------------------------------------------------------------
# Regolith Bore (extraction): a domed housing over a glowing bore head, with an emitter coil and ore hoppers

@building("drill", ("circle", 0.55))
def bore(root, lv):
    pr = (0, 0.43, 0.47, 0.52, 0.54)[lv]
    octa_pad("f_", pr, "acc_extract", lv, root)
    z0 = 0.105
    hr = (0, 0.15, 0.17, 0.19, 0.19)[lv]
    hh = (0, 0.22, 0.3, 0.36, 0.42)[lv]
    # The bore head: a dark well in the deck, ringed by a heavy turntable that turns as it bores.
    cyl("well", hr * 1.5, 0.03, (0, 0, z0 + 0.005), mat="navy", bevel=0.01, verts=48, parent=root)
    spin = empty("spin_ring", (0, 0, z0 + 0.05), parent=root)
    torus("ring0", hr * 1.55, 0.022, (0, 0, z0 + 0.05), mat="steel", parent=spin)
    for i in range(4):
        a = 2 * math.pi * i / 4
        box(f"ring_shoe{i}", (0.05, 0.03, 0.03), (math.cos(a) * hr * 1.55, math.sin(a) * hr * 1.55, z0 + 0.05), mat="acc_extract",
            bevel=0.01, rot=(0, 0, a), parent=spin)
    # The housing: white above, blocked out in orange below, with windows, a hatch and vents.
    base = z0 + 0.04
    cyl("housing_low", hr * 1.08, hh * 0.38, (0, 0, base + hh * 0.19), mat="acc_extract", bevel=0.03, verts=64, parent=root)
    cyl("housing", hr, hh * 0.62, (0, 0, base + hh * 0.38 + hh * 0.31), mat="shell", bevel=0.03, verts=64, parent=root)
    torus("housing_lip", hr * 1.04, 0.014, (0, 0, base + hh * 0.38), mat="shell_shade", parent=root)
    window_band("win", hr, base + hh * 0.72, 4 + 2 * lv, root=root)
    hatch("door", (hr * 1.08 * math.cos(R(-60)), hr * 1.08 * math.sin(R(-60)), base + hh * 0.2), R(-60), w=0.06, h=0.08, root=root)

    top = base + hh
    # The emitter coil standing on the housing, under a glass dome.
    cz1 = top + 0.12 + 0.05 * lv
    coil("coil", hr * 0.62, top + 0.01, cz1, 2 + lv, root)
    if lv < 4:
        dome("cap", hr * 0.55, (0, 0, cz1 + 0.012), mat="glass_dark", height=0.8, parent=root)
    # Ore hoppers: chunky orange pods round the housing with white lids, piped in (one more each level, up to three).
    pods = min(lv, 3)
    for i in range(pods):
        a = R(200) + 2 * math.pi * i / 3
        d = hr + 0.17
        px, py = math.cos(a) * d, math.sin(a) * d
        ph = 0.14 + 0.03 * lv
        capsule(f"pod{i}", 0.07, ph, (px, py, z0), mat="acc_extract", cap="shell", root=root)
        torus(f"pod_band{i}", 0.072, 0.01, (px, py, z0 + ph * 0.45), mat="navy", parent=root)
        pipe(f"pod_pipe{i}", (px * 0.72, py * 0.72, z0 + 0.1), (math.cos(a) * hr * 1.0, math.sin(a) * hr * 1.0, z0 + 0.12),
             r=0.02, mat="shell_shade", parent=root)
        lamp(f"pod_lamp{i}", (px, py, z0 + ph + 0.012), mat="lamp_soft", r=0.012, parent=root)
    if lv >= 2:
        # A dish on a short mast, and a second ring turning the other way higher up.
        pipe("mast", (-hr * 0.7, hr * 0.7, top - 0.02), (-hr * 0.9, hr * 0.9, top + 0.14), r=0.01, mat="shell_shade", parent=root)
        kit.dish("dish", 0.05, 0.02, (-hr * 0.9, hr * 0.9, top + 0.15), mat="shell", rot=(R(35), 0, R(135)), parent=root)
    if lv >= 3:
        # Struts leaning in from the foundation to a collar, and cooling fins round the orange skirt.
        struts("strut", 4, pr * 0.82, hr * 1.1, z0, base + hh * 0.85, root, a0=R(45))
        torus("collar", hr * 1.12, 0.02, (0, 0, base + hh * 0.85), mat="acc_extract", parent=root)
        for i in range(12):
            a = 2 * math.pi * i / 12
            box(f"fin{i}", (0.05, 0.01, hh * 0.3), (math.cos(a) * (hr * 1.08 + 0.025), math.sin(a) * (hr * 1.08 + 0.025),
                base + hh * 0.17), mat="shell_shade", bevel=0.003, rot=(0, 0, a), parent=root)
    if lv >= 4:
        # The final level: a second, bigger housing stage on top with its own hoppers' feed, a heavy crown over the
        # coil, and a sensor boom.
        ring_z = cz1 + 0.04
        cyl("crown", hr * 0.8, 0.06, (0, 0, ring_z), mat="acc_extract", bevel=0.02, verts=48, parent=root)
        cyl("crown_top", hr * 0.6, 0.04, (0, 0, ring_z + 0.05), mat="shell", bevel=0.015, verts=48, parent=root)
        dome("crown_cap", hr * 0.45, (0, 0, ring_z + 0.07), mat="glass_dark", height=0.8, parent=root)
        for i in range(4):
            a = 2 * math.pi * i / 4 + R(45)
            box(f"crown_fin{i}", (0.07, 0.018, 0.08), (math.cos(a) * hr * 0.85, math.sin(a) * hr * 0.85, ring_z + 0.02), mat="shell_shade",
                bevel=0.006, rot=(0, 0, a), parent=root)
        pipe("boom", (hr * 0.6, -hr * 0.6, top + 0.05), (hr * 1.6, -hr * 1.6, top + 0.22), r=0.012, mat="steel", parent=root)
        sphere("boom_sensor", 0.03, (hr * 1.6, -hr * 1.6, top + 0.22), mat="acc_extract", parent=root)
        for i in range(6):
            a = 2 * math.pi * i / 6 + R(15)
            box(f"rib{i}", (0.014, 0.03, hh * 0.5), (math.cos(a) * hr * 1.0, math.sin(a) * hr * 1.0, base + hh * 0.68),
                mat="acc_extract", bevel=0.004, rot=(0, 0, a), parent=root)


# ---------------------------------------------------------------------------------------------
# Solar Array (power): framed panels on swivelling yokes that follow the Sun; from level 3, wings off a tower

def _framed_panel(name, w, d, loc, parent, edge="shell", corner="shell_shade", tilt=R(24)):
    """A solar panel in a rounded frame, tilted [tilt] about its long axis, with a hub and ribs behind it."""
    x, y, z = loc
    c, s_ = math.cos(tilt), math.sin(tilt)
    def at(dy, dz):  # a point dy across and dz up from the panel's centre, after tilting
        return (x, y + dy * c - dz * s_, z + dy * s_ + dz * c)
    box(f"{name}_cells", (w, d, 0.018), (x, y, z), mat="img:solar", bevel=0.003, rot=(tilt, 0, 0), parent=parent)
    for sy in (-1, 1):
        box(f"{name}_rail{sy}", (w + 0.03, 0.026, 0.034), at(sy * (d / 2 + 0.01), 0.002), mat=edge, bevel=0.009,
            rot=(tilt, 0, 0), parent=parent)
    for sx in (-1, 1):
        box(f"{name}_end{sx}", (0.026, d + 0.02, 0.034), (x + sx * (w / 2 + 0.01), y, z), mat=edge, bevel=0.009,
            rot=(tilt, 0, 0), parent=parent)
        for sy in (-1, 1):
            sphere(f"{name}_corner{sx}{sy}", 0.024, (x + sx * (w / 2 + 0.01),) + at(sy * (d / 2 + 0.01), 0.004)[1:],
                   mat=corner, parent=parent)
    # Behind: a hub where it meets the yoke, and two ribs.
    cyl(f"{name}_hub", 0.05, 0.03, at(0, -0.03), mat="shell_shade", bevel=0.01, verts=24, rot=(tilt, 0, 0), parent=parent)
    for sx in (-1, 1):
        box(f"{name}_rib{sx}", (0.022, d * 0.85, 0.02), (x + sx * w * 0.28,) + at(0, -0.022)[1:], mat="shell_shade", bevel=0.006,
            rot=(tilt, 0, 0), parent=parent)


def _yoke(name, x, y, z_base, z_pivot, root, spread=0.12):
    """A swivel yoke: a turntable on the deck and two arms up to the panel's axle."""
    cyl(f"{name}_turn", 0.07, 0.03, (x, y, z_base + 0.015), mat="navy", bevel=0.008, verts=32, parent=root)
    torus(f"{name}_turn_ring", 0.07, 0.008, (x, y, z_base + 0.03), mat="acc_power", parent=root)
    for sx in (-1, 1):
        box(f"{name}_arm{sx}", (0.03, 0.04, z_pivot - z_base), (x + sx * spread, y, (z_base + z_pivot) / 2), mat="shell",
            bevel=0.01, parent=root)
        sphere(f"{name}_knuckle{sx}", 0.026, (x + sx * spread, y, z_pivot), mat="acc_power", parent=root)
    box(f"{name}_cross", (2 * spread + 0.03, 0.04, 0.035), (x, y, z_base + 0.05), mat="shell", bevel=0.012, parent=root)
    pipe(f"{name}_axle", (x - spread, y, z_pivot), (x + spread, y, z_pivot), r=0.012, mat="steel", parent=root)


def _inverter(name, x, y, z0, root, w=0.2):
    """A rounded cabinet where the power goes into the base: vents, a status light and a yellow band."""
    box(f"{name}", (w, 0.13, 0.15), (x, y, z0 + 0.075), mat="shell", bevel=0.04, parent=root)
    box(f"{name}_band", (w + 0.004, 0.134, 0.03), (x, y, z0 + 0.03), mat="acc_power", bevel=0.012, parent=root)
    kit.vent(f"{name}_vent", (x - w * 0.18, y - 0.066, z0 + 0.09), w=w * 0.42, h=0.06, slats=4, facing="-y", mat="navy", parent=root)
    box(f"{name}_bar", (w * 0.3, 0.012, 0.025), (x + w * 0.22, y - 0.066, z0 + 0.1), mat="lamp_soft", bevel=0.005, parent=root)
    cyl(f"{name}_cap", 0.03, 0.02, (x + w * 0.25, y + 0.02, z0 + 0.155), mat="navy", bevel=0.005, verts=16, parent=root)


@building("solar", ("rect", 1.4, 0.7))
def solar(root, lv):
    rect_pad("f_", 1.36, 0.66, "acc_power", lv, root)
    z0 = 0.105
    # A cable trench along the front, and a junction box where it meets the base.
    box("trench", (1.1, 0.04, 0.012), (0, -0.25, z0 + 0.002), mat="navy", bevel=0.004, parent=root)
    box("junction", (0.08, 0.06, 0.06), (-0.6, -0.25, z0 + 0.03), mat="shell_shade", bevel=0.015, parent=root)
    lamp("junction_lamp", (-0.6, -0.282, z0 + 0.045), mat="lamp_soft", r=0.008, parent=root)
    if lv == 1:
        # One big panel on a swivel yoke, beside an inverter cabinet.
        _yoke("yoke", 0, 0.04, z0, z0 + 0.3, root, spread=0.16)
        piv = empty("sun_panel0", (0, 0.04, z0 + 0.3), parent=root)
        _framed_panel("panel0", 0.96, 0.5, (0, 0.04, z0 + 0.32), piv)
        _inverter("inverter", 0.52, -0.2, z0, root, w=0.16)
        cable_pts = [(-0.05, 0.0, z0 + 0.03), (-0.35, -0.2, z0 + 0.01), (-0.56, -0.25, z0 + 0.02)]
        kit.cable("cable", cable_pts[0], cable_pts[2], sag=0.0, r=0.008, segments=3, mat="navy", parent=root)
        return
    if lv == 2:
        # Two panels on their own yokes, a long inverter between, and a little battery pod.
        for i, x in enumerate((-0.33, 0.33)):
            _yoke(f"yoke{i}", x, 0.05, z0, z0 + 0.32, root, spread=0.13)
            piv = empty(f"sun_panel{i}", (x, 0.05, z0 + 0.32), parent=root)
            _framed_panel(f"panel{i}", 0.6, 0.5, (x, 0.05, z0 + 0.34), piv)
        _inverter("inverter", 0, -0.2, z0, root, w=0.26)
        capsule("cell", 0.05, 0.14, (0.56, -0.2, z0), mat="shell", cap="acc_power", root=root)
        torus("cell_band", 0.052, 0.008, (0.56, -0.2, z0 + 0.05), mat="navy", parent=root)
        return
    # Levels 3 and 4: a tower in the middle with a wing of panels on each side, turning together; batteries at its feet.
    th = 0.46 if lv == 3 else 0.6
    cyl("tower_low", 0.11, 0.14, (0, 0.04, z0 + 0.07), mat="acc_power", bevel=0.03, verts=48, parent=root)
    capsule("tower", 0.09, th, (0, 0.04, z0 + 0.1), mat="shell", cap="glass_dark", root=root)
    window_band("tower_win", 0.09, z0 + th * 0.55, 6, root=root, centre=(0, 0.04))
    torus("tower_band", 0.092, 0.012, (0, 0.04, z0 + th * 0.35), mat="acc_power", parent=root)
    wz = z0 + th * 0.62
    n = 2 if lv == 3 else 3
    pw = 0.24 if lv == 3 else 0.17
    for sx in (-1, 1):
        # The wing's spar, and its panels hung off it (each wing is one pivot, so the panels turn as a set).
        pipe(f"spar{sx}", (sx * 0.08, 0.04, wz), (sx * 0.64, 0.04, wz), r=0.016, mat="steel", parent=root)
        sphere(f"spar_end{sx}", 0.024, (sx * 0.64, 0.04, wz), mat="acc_power", parent=root)
        piv = empty(f"sun_wing{sx}", (sx * 0.36, 0.04, wz), parent=root)
        for k in range(n):
            x = sx * (0.14 + pw / 2 + k * (pw + 0.025))
            _framed_panel(f"wing{sx}_{k}", pw, 0.48, (x, 0.04, wz + 0.02), piv, edge="navy" if lv == 4 else "shell",
                          corner="shell" if lv == 4 else "shell_shade")
    # A brace under each wing, and battery pods at the tower's feet.
    for sx in (-1, 1):
        pipe(f"brace{sx}", (sx * 0.1, 0.04, z0 + 0.06), (sx * 0.42, 0.04, wz - 0.01), r=0.012, mat="shell_shade", parent=root)
        capsule(f"cell{sx}", 0.05, 0.13, (sx * 0.2, -0.2, z0), mat="shell", cap="acc_power", root=root)
    _inverter("inverter", 0.48, -0.21, z0, root, w=0.18)
    cyl("dish_mast", 0.012, 0.12, (0.06, 0.12, z0 + th + 0.02), mat="shell_shade", bevel=0.004, verts=16, parent=root)
    kit.dish("dish", 0.05, 0.02, (0.06, 0.12, z0 + th + 0.09), mat="shell", rot=(R(40), 0, R(160)), parent=root)
    if lv == 4:
        # The final level: a big concentrator dish crowning the tower, a second battery bank and a sensor mast.
        cyl("crown", 0.1, 0.05, (0, 0.04, z0 + th + 0.08), mat="acc_power", bevel=0.015, verts=48, parent=root)
        kit.dish("concentrator", 0.16, 0.06, (0, 0.04, z0 + th + 0.12), mat="shell", rot=(R(30), 0, 0), parent=root)
        sphere("receiver", 0.03, (0, -0.02, z0 + th + 0.24), mat="navy", parent=root)
        pipe("receiver_arm", (0, 0.04, z0 + th + 0.12), (0, -0.02, z0 + th + 0.24), r=0.008, mat="steel", parent=root)
        for sx in (-1, 1):
            capsule(f"cell2_{sx}", 0.05, 0.13, (sx * 0.32, -0.2, z0), mat="shell", cap="acc_power", root=root)
        pipe("mast", (-0.5, 0.2, z0), (-0.5, 0.2, z0 + 0.5), r=0.01, mat="steel", parent=root)
        sphere("mast_tip", 0.02, (-0.5, 0.2, z0 + 0.5), mat="acc_power", parent=root)


# ---------------------------------------------------------------------------------------------
# Storage Silo (storage): big rounded tanks blocked out in teal, with pumps, ladders and a crane

def _tank(name, r, h, loc, root, lv, accent="acc_store", cap_mat="shell"):
    """A storage tank: a ribbed teal skirt, a white body and dome, a glowing level gauge, a ladder and a valve on top."""
    x, y, z = loc
    skirt = h * 0.32
    cyl(f"{name}_skirt", r * 1.04, skirt, (x, y, z + skirt / 2), mat=accent, bevel=0.025, verts=48, parent=root)
    for i in range(12):
        a = 2 * math.pi * i / 12
        box(f"{name}_rib{i}", (0.02, 0.012, skirt * 0.8), (x + math.cos(a) * r * 1.05, y + math.sin(a) * r * 1.05, z + skirt * 0.5),
            mat="shell_shade", bevel=0.003, rot=(0, 0, a), parent=root)
    body = h - skirt
    cyl(f"{name}_body", r, body, (x, y, z + skirt + body / 2), mat="shell", bevel=0.0, verts=48, parent=root)
    torus(f"{name}_seam", r * 1.03, 0.012, (x, y, z + skirt), mat="navy", parent=root)
    torus(f"{name}_hoop", r * 1.01, 0.008, (x, y, z + skirt + body * 0.6), mat="shell_shade", parent=root)
    dome(f"{name}_dome", r, (x, y, z + h), mat=cap_mat, height=0.55, parent=root)
    # The level gauge: glowing segments up one side (more of them lit at higher levels).
    seg = 5
    for k in range(seg):
        lit = k < 2 + lv
        box(f"{name}_gauge{k}", (0.014, r * 0.3, body * 0.12), (x - r * 1.0, y, z + skirt + body * (0.12 + 0.17 * k)),
            mat="acc_store" if lit else "navy", bevel=0.003, parent=root)
    # A ladder up the front.
    for sx in (-1, 1):
        box(f"{name}_ladder{sx}", (0.008, 0.008, h * 0.9), (x + sx * 0.025, y - r * 1.03, z + h * 0.47), mat="shell_shade",
            bevel=0.002, parent=root)
    for k in range(int(h / 0.05)):
        box(f"{name}_rung{k}", (0.05, 0.008, 0.006), (x, y - r * 1.03, z + 0.04 + k * 0.05), mat="shell_shade", bevel=0.002,
            parent=root)
    # On top: a hatch, a valve wheel and a vent pipe.
    hz = z + h + r * 0.5
    cyl(f"{name}_hatch", r * 0.3, 0.03, (x, y, hz), mat="shell_shade", bevel=0.01, verts=24, parent=root)
    torus(f"{name}_wheel", r * 0.18, 0.008, (x, y, hz + 0.03), mat=accent, parent=root)
    pipe(f"{name}_vent", (x + r * 0.45, y + r * 0.2, z + h + r * 0.35), (x + r * 0.45, y + r * 0.2, z + h + r * 0.75), r=0.012,
         mat="steel", parent=root)
    sphere(f"{name}_vent_cap", 0.02, (x + r * 0.45, y + r * 0.2, z + h + r * 0.77), mat="acc_store", parent=root)


def _pump(name, x, y, z0, root, face=0.0):
    """A small pump house: a rounded box with a teal band, a vent and a glowing window."""
    box(name, (0.12, 0.1, 0.11), (x, y, z0 + 0.055), mat="shell", bevel=0.03, rot=(0, 0, face), parent=root)
    box(f"{name}_band", (0.124, 0.104, 0.025), (x, y, z0 + 0.025), mat="acc_store", bevel=0.01, rot=(0, 0, face), parent=root)
    box(f"{name}_win", (0.05, 0.012, 0.02), (x - math.sin(face) * 0.051, y - math.cos(face) * 0.051, z0 + 0.075), mat="lamp_soft",
        bevel=0.004, rot=(0, 0, face), parent=root)
    cyl(f"{name}_motor", 0.03, 0.04, (x, y, z0 + 0.13), mat="navy", bevel=0.008, verts=20, parent=root)


def _flanged_pipe(name, a, b, root, r=0.016):
    pipe(name, a, b, r=r, mat="shell_shade", parent=root)
    for k, p in enumerate((a, b)):
        sphere(f"{name}_flange{k}", r * 1.6, p, mat="acc_store", parent=root)


@building("storage", ("circle", 0.6))
def silo(root, lv):
    pr = (0, 0.48, 0.52, 0.56, 0.58)[lv]
    octa_pad("f_", pr, "acc_store", lv, root)
    z0 = 0.105
    if lv == 1:
        # One big tank, with a pump and a loading arm.
        _tank("tank0", 0.21, 0.4, (0.04, 0.04, z0), root, lv)
        _pump("pump", -0.27, -0.12, z0, root, face=R(20))
        _flanged_pipe("pump_pipe", (-0.22, -0.08, z0 + 0.08), (-0.12, -0.02, z0 + 0.1), root)
        pipe("arm0", (-0.27, -0.12, z0 + 0.15), (-0.32, 0.12, z0 + 0.28), r=0.014, mat="acc_store", parent=root)
        pipe("arm1", (-0.32, 0.12, z0 + 0.28), (-0.36, 0.22, z0 + 0.16), r=0.012, mat="shell_shade", parent=root)
        sphere("arm_joint", 0.022, (-0.32, 0.12, z0 + 0.28), mat="navy", parent=root)
        torus("hose_reel", 0.04, 0.012, (0.3, -0.25, z0 + 0.05), mat="navy", rot=(R(90), 0, R(30)), parent=root)
        return
    if lv == 2:
        # Two tanks of different heights, a pump house between them and a pipe bridge over it.
        _tank("tank0", 0.17, 0.5, (-0.2, 0.06, z0), root, lv)
        _tank("tank1", 0.15, 0.38, (0.21, 0.08, z0), root, lv)
        _pump("pump", 0.0, -0.2, z0, root)
        _flanged_pipe("bridge", (-0.06, 0.06, z0 + 0.42), (0.08, 0.08, z0 + 0.36), root, r=0.018)
        _flanged_pipe("feed0", (-0.04, -0.17, z0 + 0.08), (-0.12, -0.06, z0 + 0.1), root)
        _flanged_pipe("feed1", (0.04, -0.17, z0 + 0.08), (0.12, -0.04, z0 + 0.1), root)
        box("walk", (0.36, 0.06, 0.012), (0, 0.24, z0 + 0.3), mat="shell_shade", bevel=0.004, parent=root)
        lamp("walk_lamp", (0, 0.27, z0 + 0.31), mat="lamp_soft", r=0.01, parent=root)
        return
    # Levels 3 and 4: three tanks round a hub, joined by a catwalk ring, and a crane on the hub.
    hub_h = 0.5 if lv == 3 else 0.86
    hub_r = 0.11 if lv == 3 else 0.13
    th = 0.42 if lv == 3 else 0.5
    for i in range(3):
        a = R(90) + 2 * math.pi * i / 3
        tx, ty = math.cos(a) * 0.32, math.sin(a) * 0.32
        _tank(f"tank{i}", 0.13, th, (tx, ty, z0), root, lv, cap_mat="acc_store" if lv == 4 else "shell")
        _flanged_pipe(f"feed{i}", (tx * 0.62, ty * 0.62, z0 + 0.22), (tx * 0.33, ty * 0.33, z0 + 0.24), root)
        _pump(f"pump{i}", math.cos(a + R(60)) * 0.33, math.sin(a + R(60)) * 0.33, z0, root, face=-(a + R(60)) + R(90))
    torus("catwalk", 0.32, 0.016, (0, 0, z0 + th * 0.78), mat="shell_shade", parent=root)
    for i in range(6):
        a = 2 * math.pi * i / 6 + R(30)
        pipe(f"catwalk_post{i}", (math.cos(a) * 0.32, math.sin(a) * 0.32, z0 + 0.02), (math.cos(a) * 0.32, math.sin(a) * 0.32,
             z0 + th * 0.78), r=0.008, mat="shell_shade", parent=root)
    cyl("hub_low", hub_r * 1.12, hub_h * 0.3, (0, 0, z0 + hub_h * 0.15), mat="acc_store", bevel=0.025, verts=48, parent=root)
    cyl("hub", hub_r, hub_h * 0.7, (0, 0, z0 + hub_h * 0.3 + hub_h * 0.35), mat="shell", bevel=0.025, verts=48, parent=root)
    window_band("hub_win", hub_r, z0 + hub_h * 0.7, 6, root=root)
    hatch("hub_door", (hub_r * 1.12 * math.cos(R(-90)), hub_r * 1.12 * math.sin(R(-90)), z0 + 0.07), R(-90), w=0.06, h=0.08,
          root=root, accent="acc_store")
    dome("hub_cap", hub_r, (0, 0, z0 + hub_h), mat="glass_dark", height=0.6, parent=root)
    swing = empty("spin_crane", (0, 0, z0 + hub_h + 0.05), parent=root)
    box("crane_arm", (0.44, 0.04, 0.04), (0.18, 0, z0 + hub_h + 0.06), mat="acc_store", bevel=0.012, parent=swing)
    box("crane_cab", (0.08, 0.07, 0.07), (-0.05, 0, z0 + hub_h + 0.08), mat="shell", bevel=0.02, parent=swing)
    box("crane_win", (0.012, 0.05, 0.025), (-0.091, 0, z0 + hub_h + 0.09), mat="glass_dark", bevel=0.004, parent=swing)
    pipe("crane_line", (0.36, 0, z0 + hub_h + 0.05), (0.36, 0, z0 + hub_h - 0.14), r=0.006, mat="navy", parent=swing)
    box("crane_grab", (0.05, 0.05, 0.03), (0.36, 0, z0 + hub_h - 0.15), mat="shell_shade", bevel=0.01, parent=swing)
    if lv == 4:
        # The final level: a pressurised top stage on the hub, a second crane lower down, and a walkway round the hub.
        cyl("hub_stage", hub_r * 1.2, 0.08, (0, 0, z0 + hub_h * 0.88), mat="acc_store", bevel=0.02, verts=48, parent=root)
        for i in range(6):
            a = 2 * math.pi * i / 6
            cyl(f"hub_bottle{i}", 0.025, 0.12, (math.cos(a) * hub_r * 1.25, math.sin(a) * hub_r * 1.25, z0 + hub_h * 0.88 + 0.06),
                mat="shell", bevel=0.01, verts=16, parent=root)
        torus("hub_walk", hub_r * 1.5, 0.012, (0, 0, z0 + hub_h * 0.5), mat="shell_shade", parent=root)
        swing2 = empty("spin_crane2", (0, 0, z0 + hub_h * 0.62), parent=root)
        box("crane2_arm", (0.3, 0.03, 0.03), (-0.13, 0.0, z0 + hub_h * 0.62), mat="acc_store", bevel=0.01, parent=swing2)
        pipe("crane2_line", (-0.26, 0, z0 + hub_h * 0.62), (-0.26, 0, z0 + hub_h * 0.62 - 0.12), r=0.005, mat="navy", parent=swing2)
