"""Star Birds style buildings, first batch: the Regolith Bore, Solar Array, Battery Bank, Smelter, Storage Silo and
Water Plant."""
import math

import kit
from kit import box, cyl, sphere, dome, torus, pipe, empty
from sb import (R, TAU, building, Colours, group, place, drum, cap_dome, band, clamps, dashes, slots, studs, coil_stack, lens,
                steam, hex_panel, bulb, arm, ring_of)


# ---------------------------------------------------------------------------------------------
# Regolith Bore: a fluted bore spinning down into the ground out of a round housing, its motor head on top

BORE = Colours("drill", body="#f7efe2", accent="#ff8a3d", dark="#1e5a62", trim="#ffd25a")


def _flutes(name, r, z0, z1, turns, mat, root, n=2, t=0.022):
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
        for end in (pts[0], pts[-1]):
            sphere(f"{name}{s}_end{end[2]:.2f}", t, end, mat=mat, parent=root, segments=12)


@building("drill", 0.45)
def drill(root, lv):
    c = BORE
    # The housing: a dark skirt, a cream drum with slots, a dashed ring on top and orange clamps round it.
    drum("skirt", 0.39, 0.07, 0.0, c.dark, root)
    drum("housing", 0.36, 0.13, 0.07, c.body, root)
    slots("housing_slot", 0.362, 0.135, 8, c.dark, root)
    dashes("housing_dash", 0.27, 0.205, 12, c.trim, root)
    clamps("housing_clamp", 0.38, 0.11, 4, c.accent, root, size=0.055, a0=R(45))
    top = (0, 0.46, 0.56, 0.64, 0.74)[lv]
    # The bore: a shaft with spiral flutes, spinning, plunging into the hole in the housing's middle.
    drum("hole", 0.15, 0.02, 0.195, c.dark, root, verts=40)
    spin = empty("spin_bore", (0, 0, 0.2), parent=root)
    drum("shaft", 0.07, top - 0.2, 0.2, "sb_steel", spin, verts=32)
    _flutes("flute", 0.1, 0.22, top - 0.05, 1.2 + 0.25 * lv, c.accent, spin)
    # The motor head.
    hr = (0, 0.16, 0.17, 0.19, 0.2)[lv]
    drum("head", hr, 0.1, top, c.body, root)
    band("head_band", hr * 1.01, top + 0.03, c.accent, root, t=0.018)
    studs("head_light", hr * 1.02, top + 0.075, 6, c.trim, root, s=0.014)
    cap_dome("head_cap", hr * 0.86, top + 0.1, c.dark, root, height=0.55)
    if lv >= 2:
        # Ore pods round the housing, full of regolith.
        for i, (a, x, y) in enumerate(ring_of(4, 0.27)):
            drum(f"pod{i}", 0.07, 0.07, 0.2, c.accent, root, x=x, y=y, verts=24)
            sphere(f"pod_ore{i}", 0.06, (x, y, 0.27), mat="sb_steel", scale=(1, 1, 0.55), parent=root, segments=16)
    if lv >= 3:
        # A collar ring half way up the bore, held by four arms off the head, with clamps.
        cz = 0.2 + (top - 0.2) * 0.45
        band("collar", 0.17, cz, c.accent, root, t=0.022)
        clamps("collar_clamp", 0.17, cz, 4, c.trim, root, size=0.035)
        for i, (a, x, y) in enumerate(ring_of(4, 0.17)):
            box(f"collar_rod{i}", (0.03, 0.03, top - cz), (x, y, (top + cz) / 2), mat=c.body, bevel=0.012, parent=root)
    if lv == 4:
        # The final level: a glass dome on the head with a beacon, and a crown ring with clamps.
        cap_dome("crown_glass", 0.12, top + 0.15, c.glass, root, height=0.9)
        band("crown", 0.24, top + 0.1, c.trim, root, t=0.024)
        clamps("crown_clamp", 0.24, top + 0.1, 6, c.accent, root, size=0.04)


# ---------------------------------------------------------------------------------------------
# Solar Array: hexagonal panels (pale blue glass, white spokes, a thick rim) on a post that follows the Sun

SOLAR = Colours("solar", body="#cdeedd", accent="#ffd25a", dark="#1f6f6a", trim="#ffffff", glass="#79d5ff")


@building("solar", 0.5)
def solar(root, lv):
    c = SOLAR
    drum("foot", 0.16, 0.05, 0.0, c.dark, root)
    drum("foot_top", 0.12, 0.05, 0.05, c.body, root)
    band("foot_band", 0.122, 0.075, c.accent, root, t=0.014)
    post = (0, 0.24, 0.26, 0.28, 0.3)[lv]
    drum("post", 0.05, post - 0.1, 0.1, c.dark, root, verts=32)
    band("post_ring", 0.055, post - 0.03, c.accent, root, t=0.014)
    sun = empty("sun_panels", (0, 0, post), parent=root)
    g = group("panels", sun)
    if lv == 1:
        hex_panel("hex", 0.34, c, g)
    elif lv == 2:
        # Three panels in a trefoil round a hub.
        for i, (a, x, y) in enumerate(ring_of(3, 0.2, a0=R(90))):
            h = group(f"hex{i}_g", g)
            hex_panel(f"hex{i}", 0.17, c, h)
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
            place(h, (x, y, 0))
        if lv == 4:
            # The final level: a sun tracker in the middle, a glass eye on a short drum.
            drum("tracker", 0.1, 0.06, 0.0, c.accent, g, verts=32)
            cap_dome("tracker_eye", 0.08, 0.06, c.glass, g, height=0.8)
            band("tracker_ring", 0.1, 0.06, c.dark, g, t=0.012)
    drum("mount", 0.07, 0.03, -0.03, c.accent, g, verts=24)
    place(g, (0, 0, post + 0.03), (R(22), 0, 0))


# ---------------------------------------------------------------------------------------------
# Battery Bank: a fat battery cell with a terminal on top and a charge meter all round it

BATT = Colours("battery", body="#f4f7fb", accent="#8be36a", dark="#1d4e5a", trim="#ffd25a", glass="#a8f0c0")


def battery_cell(name, r, h, z0, root, x=0.0, y=0.0, meters=1, big=True):
    c = BATT
    drum(f"{name}_body", r, h, z0, c.body, root, x=x, y=y, bevel=r * 0.22)
    for m in range(meters):
        mz = z0 + h * (0.28 + 0.3 * m)
        drum(f"{name}_meter{m}", r * 1.02, h * 0.16, mz, c.dark, root, x=x, y=y, bevel=0.01)
        slots(f"{name}_bar{m}_", r * 1.035, mz + h * 0.08, 10 if big else 6, c.accent, root, w=r * 0.36, h=h * 0.1, x=x, y=y)
    cap_dome(f"{name}_top", r * 0.98, z0 + h, c.body, root, height=0.35, x=x, y=y)
    drum(f"{name}_term", r * 0.32, 0.05, z0 + h + r * 0.28, c.dark, root, x=x, y=y, verts=24)
    sphere(f"{name}_nub", r * 0.2, (x, y, z0 + h + r * 0.28 + 0.06), mat=c.trim, scale=(1, 1, 0.6), parent=root, segments=16)


@building("battery", 0.35)
def battery(root, lv):
    c = BATT
    drum("foot", 0.26, 0.05, 0.0, c.dark, root)
    if lv <= 2:
        h = 0.32 if lv == 1 else 0.42
        battery_cell("cell", 0.22, h, 0.05, root, meters=lv)
        clamps("clamp", 0.25, 0.08, 4, c.accent, root, size=0.05, a0=R(45))
        if lv == 2:
            studs("term_stud", 0.12, 0.05 + h + 0.07, 4, c.accent, root, s=0.016)
        return
    # Levels 3 and 4: a big middle cell and four small ones round it, joined at the top.
    h = 0.44 if lv == 3 else 0.5
    battery_cell("cell", 0.17, h, 0.05, root, meters=2)
    for i, (a, x, y) in enumerate(ring_of(4, 0.255, a0=R(45))):
        battery_cell(f"sat{i}", 0.075, h * 0.6, 0.05, root, x=x, y=y, big=False)
        arm(f"link{i}", a, 0.15, 0.24, 0.05 + h * 0.6, c.accent, root, t=0.026)
    if lv == 4:
        # The final level: a capacitor coil on the big cell, and a charge sphere crowning it.
        coil_stack("coil", 0.09, 0.05 + h + 0.12, 0.05 + h + 0.32, 5, c.accent, c.dark, root)
        sphere("orb", 0.07, (0, 0, 0.05 + h + 0.4), mat=c.trim, parent=root)
        band("orb_ring", 0.075, 0.05 + h + 0.4, c.dark, root, t=0.012)


# ---------------------------------------------------------------------------------------------
# Smelter: a red furnace drum with glowing portholes, a lavender dome and a chimney puffing steam; crucibles round it

SMELT = Colours("smelter", body="#d8cdf7", accent="#ff5a5f", dark="#3a2b6e", trim="#ff9a3c", glass="#ffb23e")


def porthole(name, r, z, a, size, root, rim, glass):
    """A round window in a wall facing outwards along angle a."""
    x, y = math.cos(a) * r, math.sin(a) * r
    cyl(f"{name}_glass", size, 0.02, (x, y, z), mat=glass, bevel=0.0, verts=24, rot=(0, R(90), a), parent=root)
    torus(f"{name}_rim", size, size * 0.24, (x, y, z), mat=rim, rot=(0, R(90), a), parent=root)


@building("smelter", 0.6)
def smelter(root, lv):
    c = SMELT
    drum("foot", 0.48, 0.06, 0.0, c.dark, root)
    fh = (0, 0.16, 0.18, 0.2, 0.22)[lv]
    drum("furnace", 0.44, fh, 0.06, c.accent, root)
    for i in range(8):
        porthole(f"port{i}", 0.445, 0.06 + fh * 0.5, TAU * (i + 0.5) / 8, 0.035, root, c.dark, c.glass)
    dr = 0.4
    cap_dome("dome", dr, 0.06 + fh, c.body, root, height=0.62)
    clamps("dome_clamp", 0.43, 0.06 + fh, 6, c.trim, root, size=0.05)
    # The chimney, its rings, and the steam.
    top = 0.06 + fh + dr * 0.62
    ch = (0, 0.18, 0.22, 0.3, 0.36)[lv]
    drum("chimney", 0.1, ch, top - 0.04, c.body, root, verts=40)
    band("chimney_band", 0.102, top + ch * 0.4, c.accent, root, t=0.016)
    band("chimney_rim", 0.1, top - 0.04 + ch, c.dark, root, t=0.02)
    drum("chimney_mouth", 0.08, 0.01, top - 0.05 + ch, c.dark, root, verts=32)
    steam("smoke", (0, 0, top + ch + 0.06), 0.06, root)
    if lv >= 2:
        # Crucibles of molten metal round the furnace, on short arms.
        n = 4 if lv < 4 else 6
        for i, (a, x, y) in enumerate(ring_of(n, 0.5, a0=R(45) if n == 4 else 0)):
            drum(f"crucible{i}", 0.065, 0.08, 0.0, c.dark, root, x=x, y=y, verts=24)
            cyl(f"crucible_metal{i}", 0.05, 0.012, (x, y, 0.08), mat=c.glass, bevel=0.0, verts=24, parent=root)
            band(f"crucible_rim{i}", 0.06, 0.08, c.trim, root, t=0.012, x=x, y=y)
    if lv >= 3:
        # A coil round the chimney, and a dashed ring of light round the dome.
        coil_stack("chimney_coil", 0.13, top + 0.02, top + ch * 0.32, 3, c.trim, c.body, root)
        dashes("dome_dash", 0.3, 0.06 + fh + 0.17, 14, c.trim, root, h=0.02)
    if lv == 4:
        # The final level: a crown ring round the chimney top with clamps, and portholes on the dome.
        band("crown", 0.18, top + ch * 0.85, c.accent, root, t=0.024)
        clamps("crown_clamp", 0.18, top + ch * 0.85, 4, c.trim, root, size=0.04, a0=R(45))
        for i, (a, x, y) in enumerate(ring_of(4, 0.18, a0=R(45))):
            box(f"crown_rod{i}", (0.026, 0.026, ch * 0.45), (x * 0.75, y * 0.75, top + ch * 0.62), mat=c.body, bevel=0.01, parent=root)


# ---------------------------------------------------------------------------------------------
# Storage Silo: a big round tank with bands and a hatch; levels add satellite tanks, a walkway and a crane

STORE = Colours("storage", body="#fff1d6", accent="#28bfae", dark="#24325a", trim="#ffcf4a")


def tank(name, r, h, z0, root, x=0.0, y=0.0, c=STORE, bands=2):
    drum(f"{name}", r, h, z0, c.body, root, x=x, y=y, bevel=r * 0.18)
    for k in range(bands):
        band(f"{name}_band{k}", r * 1.01, z0 + h * (0.3 + 0.38 * k), c.accent, root, t=max(0.01, r * 0.07), x=x, y=y)
    cap_dome(f"{name}_dome", r * 0.97, z0 + h, c.body, root, height=0.5, x=x, y=y)


@building("storage", 0.55)
def storage(root, lv):
    c = STORE
    drum("foot", 0.36, 0.06, 0.0, c.dark, root)
    h = (0, 0.34, 0.42, 0.46, 0.56)[lv]
    tank("tank", 0.32, h, 0.06, root, bands=2 if lv < 3 else 3)
    slots("tank_slot", 0.322, 0.06 + h * 0.5, 8, c.dark, root, w=0.06, h=0.03)
    clamps("tank_clamp", 0.34, 0.09, 4, c.trim, root, size=0.055, a0=R(45))
    # The hatch on top.
    hz = 0.06 + h + 0.32 * 0.5 * 0.97
    drum("hatch", 0.1, 0.04, hz - 0.01, c.accent, root, verts=32)
    band("hatch_wheel", 0.07, hz + 0.04, c.dark, root, t=0.012)
    if lv >= 2:
        # Satellite tanks round the big one, joined by bridges.
        n = 4 if lv == 2 else 6
        for i, (a, x, y) in enumerate(ring_of(n, 0.44, a0=R(45) if n == 4 else R(30))):
            tank(f"sat{i}", 0.085, h * 0.55, 0.0, root, x=x, y=y, bands=1)
            arm(f"bridge{i}", a, 0.3, 0.38, h * 0.45, c.accent, root, t=0.028)
    if lv >= 3:
        # A walkway round the tank, with clamps.
        band("walk", 0.37, 0.06 + h * 0.72, c.dark, root, t=0.022)
        clamps("walk_clamp", 0.37, 0.06 + h * 0.72, 6, c.trim, root, size=0.035)
    if lv == 4:
        # The final level: a crane ring that turns on top, and a glass lookout.
        spin = empty("spin_crane", (0, 0, hz + 0.05), parent=root)
        band("crane_ring", 0.16, hz + 0.08, c.accent, spin, t=0.025)
        for i, (a, x, y) in enumerate(ring_of(2, 0.16)):
            box(f"crane_jib{i}", (0.22, 0.04, 0.04), (math.cos(a) * 0.24, math.sin(a) * 0.24, hz + 0.08), mat=c.trim, bevel=0.015,
                rot=(0, 0, a), parent=spin)
        cap_dome("lookout", 0.08, hz + 0.04, c.glass, root, height=1.0)


# ---------------------------------------------------------------------------------------------
# Water Plant: a big glass bulb of clean water in a white cage, fed by filter columns

WATER = Colours("water_plant", body="#f2f7ff", accent="#ff7aa8", dark="#1d6b75", trim="#ffd25a", glass="#4fb6ff")


def filter_column(name, x, y, h, root, c=WATER):
    drum(name, 0.065, h, 0.0, c.body, root, x=x, y=y)
    for k in range(2):
        band(f"{name}_band{k}", 0.066, h * (0.35 + 0.35 * k), c.glass, root, t=0.014, x=x, y=y)
    cap_dome(f"{name}_cap", 0.063, h, c.accent, root, height=0.6, x=x, y=y)


@building("water_plant", 0.5)
def water_plant(root, lv):
    c = WATER
    drum("foot", 0.33, 0.05, 0.0, c.dark, root)
    drum("base", 0.3, 0.1, 0.05, c.body, root)
    slots("base_slot", 0.302, 0.1, 8, c.dark, root)
    br = (0, 0.2, 0.22, 0.22, 0.25)[lv]
    bulb("bulb", br, 0.15, c, root)
    # A white cage of two hoops over the bulb.
    for k in range(2):
        torus(f"cage{k}", br * 1.06, 0.012, (0, 0, 0.15 + br), mat=c.body, rot=(R(90), 0, R(45) + k * R(90)), parent=root)
    if lv == 2:
        for i, (a, x, y) in enumerate(ring_of(4, 0.38, a0=R(45))):
            filter_column(f"filter{i}", x, y, 0.24, root)
            arm(f"feed{i}", a, 0.28, 0.33, 0.12, c.glass, root, t=0.024)
    if lv >= 3:
        # Small bulbs round the big one, alternating with filter columns.
        for i, (a, x, y) in enumerate(ring_of(6, 0.38, a0=R(30))):
            if i % 2 == 0:
                bulb(f"small{i}", 0.08, 0.0, c, root, x=x, y=y)
            else:
                filter_column(f"filter{i}", x, y, 0.22 if lv == 3 else 0.28, root)
            arm(f"feed{i}", a, 0.28, 0.32, 0.1, c.glass, root, t=0.022)
        dashes("base_dash", 0.24, 0.155, 12, c.trim, root)
    if lv == 4:
        # The final level: a crown ring round the bulb's neck with clamps.
        band("crown", br * 0.62, 0.15 + br * 2.05, c.trim, root, t=0.022)
        clamps("crown_clamp", br * 0.62, 0.15 + br * 2.05, 4, c.accent, root, size=0.035, a0=R(45))
