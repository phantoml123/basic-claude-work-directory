"""The buildings' look, after Star Birds: round, symmetrical buildings that stand straight on the ground (no foundation
slabs), built from chunky stacked drums and domes with thick rims, and detailed with parts that belong to the building
itself: bumper clamps spaced evenly round a rim, dashed light rings, rows of rounded slots, glass domes and bulbs, lens
"eyes" in thick frames, coil-spring stacks. Nothing loose: no struts, ladders or props lying about. Each building has its
own colours (a body colour, an accent, a dark, a trim and its glass) and its own size.

Every builder takes (root, level) and builds around the origin, standing on the ground at z = 0, with +z up. Levels look
clearly different: the building grows and gains more of its signature parts, level 3 adds its specialisation's ring of
kit, and level 4 (the final level) a crown.

Children of empties named spin_*, bob_*, roll_*, swing_* and sun_* are animated by the game."""
import math

import kit
from kit import box, cyl, sphere, dome, torus, pipe, empty, lamp

R = math.radians
TAU = 2 * math.pi

SHAPES = {}
BUILDINGS4 = {}
LEVELS = {}


def building(game_id, radius, levels=4):
    """Register a builder under the building's id in the game: a round footprint of [radius], and its levels."""
    def wrap(fn):
        BUILDINGS4[game_id] = fn
        SHAPES[game_id] = ("circle", radius)
        LEVELS[game_id] = levels
        return fn
    return wrap


class Colours:
    """A building's own colours, registered as materials named <id>_<part>."""

    def __init__(self, gid, body, accent, dark, trim, glass="#8fe3ff", light="#fff4d8", rough=0.42):
        self.gid = gid
        for part, (hexc, metal, rgh) in {
            "body": (body, 0.0, rough), "accent": (accent, 0.0, rough), "dark": (dark, 0.05, rough + 0.05),
            "trim": (trim, 0.0, rough), "glass": (glass, 0.1, 0.06), "light": (light, 0.0, 0.3),
        }.items():
            kit.PALETTE[f"{gid}_{part}"] = (hexc, metal, rgh, 0)
        self.body, self.accent, self.dark = f"{gid}_body", f"{gid}_accent", f"{gid}_dark"
        self.trim, self.glass, self.light = f"{gid}_trim", f"{gid}_glass", f"{gid}_light"


kit.PALETTE.update({
    "sb_white": ("#f6f3ee", 0.0, 0.38, 0),
    "sb_steel": ("#b9c3d3", 0.5, 0.3, 0),
    "sb_steam": ("#f4f6fa", 0.0, 0.7, 0),
})


# ---------------------------------------------------------------------------------------------
# Grouping: parts built around the origin, then moved and turned together (kit places everything in world coordinates)

def group(name, root):
    """An empty at the origin to build a part under; call place() on it when the part's done."""
    return empty(name, (0, 0, 0), parent=root)


def place(g, loc=(0, 0, 0), rot=(0, 0, 0)):
    g.location = loc
    g.rotation_euler = rot
    return g


# ---------------------------------------------------------------------------------------------
# Body parts

def drum(name, r, h, z0, mat, root, bevel=None, verts=64, r2=None, x=0.0, y=0.0):
    """A rounded cylinder standing on z0 (a cone frustum if r2 is given)."""
    b = bevel if bevel is not None else min(0.022, r * 0.1, h * 0.25)
    return cyl(name, r, h, (x, y, z0 + h / 2), mat=mat, bevel=b, verts=verts, parent=root, r2=r2)


def cap_dome(name, r, z, mat, root, height=0.8, x=0.0, y=0.0):
    return dome(name, r, (x, y, z), mat=mat, height=height, parent=root)


def band(name, r, z, mat, root, t=0.016, x=0.0, y=0.0):
    """A thick ring round a body (a raised band)."""
    return torus(name, r, t, (x, y, z), mat=mat, parent=root)


def clamps(name, r, z, n, mat, root, size=0.04, t=None, a0=0.0, x=0.0, y=0.0):
    """Bumper clamps evenly round a rim: rounded hoops hugging the edge (half inside the body), Star Birds' most
    recognisable detail."""
    t = t if t is not None else size * 0.3
    for i in range(n):
        a = a0 + TAU * i / n
        torus(f"{name}{i}", size, t, (x + math.cos(a) * r, y + math.sin(a) * r, z), mat=mat, rot=(R(90), 0, a), parent=root)


def dashes(name, r, z, n, mat, root, length=None, w=0.012, h=0.008, a0=0.0, x=0.0, y=0.0):
    """A dashed light ring lying on a flat top: short rounded bars round a circle."""
    length = length if length is not None else TAU * r / n * 0.55
    for i in range(n):
        a = a0 + TAU * (i + 0.5) / n
        box(f"{name}{i}", (length, w, h), (x + math.cos(a) * r, y + math.sin(a) * r, z), mat=mat, bevel=min(w, h) * 0.45,
            rot=(0, 0, a + math.pi / 2), parent=root)


def slots(name, r, z, n, mat, root, w=0.05, h=0.024, a0=0.0, x=0.0, y=0.0, depth=0.016):
    """Rounded slot windows evenly round a wall."""
    for i in range(n):
        a = a0 + TAU * (i + 0.5) / n
        box(f"{name}{i}", (depth, w, h), (x + math.cos(a) * r, y + math.sin(a) * r, z), mat=mat, bevel=min(h, w) * 0.45,
            rot=(0, 0, a), parent=root)


def studs(name, r, z, n, mat, root, s=0.014, a0=0.0, x=0.0, y=0.0):
    """Little round lights or bolts evenly round a ring."""
    for i in range(n):
        a = a0 + TAU * i / n
        sphere(f"{name}{i}", s, (x + math.cos(a) * r, y + math.sin(a) * r, z), mat=mat, parent=root, segments=12)


def coil_stack(name, r, z0, z1, n, mat, core_mat, root, x=0.0, y=0.0, t=None):
    """A spring: a stack of thick rings round a core."""
    t = t if t is not None else min(0.018, (z1 - z0) / n * 0.32)
    drum(f"{name}_core", r * 0.62, z1 - z0, z0, core_mat, root, x=x, y=y, verts=32)
    for k in range(n):
        torus(f"{name}{k}", r, t, (x, y, z0 + (z1 - z0) * (k + 0.5) / n), mat=mat, parent=root)


def lens(name, r, mats, root, depth=0.05):
    """An eye: a glass disc in a thick frame on a short drum, facing +z (put it in a group to aim it)."""
    drum(f"{name}_back", r * 1.1, depth, -depth, mats.dark, root, verts=40)
    torus(f"{name}_frame", r * 1.05, r * 0.2, (0, 0, 0), mat=mats.accent, parent=root)
    cyl(f"{name}_glass", r, 0.012, (0, 0, 0.0), mat=mats.glass, bevel=0.0, verts=40, parent=root)
    sphere(f"{name}_pupil", r * 0.32, (0, 0, -0.005), mat=mats.light, scale=(1, 1, 0.3), parent=root, segments=16)


def _unused_steam(name, loc, size, root):
    """A puff of steam leaving a stack: three soft balls."""
    x, y, z = loc
    puffs = [(0.0, 0.0, 0.0, 1.0)] + [(math.cos(a) * 0.75, math.sin(a) * 0.75, 0.45, 0.72) for a in (0.3, 0.3 + TAU / 3, 0.3 + 2 * TAU / 3)] + \
        [(0.0, 0.0, 1.0, 0.68)]
    for k, (dx, dy, dz, s) in enumerate(puffs):
        sphere(f"{name}{k}", size * s, (x + dx * size, y + dy * size, z + dz * size), mat="sb_steam", parent=root, segments=16)


def hex_panel(name, r, mats, root, rim=None, spokes="sb_white", glass=None, thick=0.03):
    """A Star Birds solar panel: a hexagon of pale blue glass in a thick rounded rim, six white spokes from its middle to
    its corners. Built flat round the origin, facing +z (put it in a group to tilt it)."""
    rim = rim or mats.body
    glass = glass or mats.glass
    turn = (0, 0, math.pi / 6)
    cyl(f"{name}_rim", r * 1.14, thick, (0, 0, 0), mat=rim, bevel=thick * 0.45, verts=6, rot=turn, parent=root)
    cyl(f"{name}_glass", r, thick * 0.4, (0, 0, thick * 0.38), mat=glass, bevel=0.0, verts=6, rot=turn, parent=root)
    for k in range(3):
        a = math.pi / 6 + k * math.pi / 3
        box(f"{name}_spoke{k}", (2 * r * 0.98, 0.012, 0.008), (0, 0, thick * 0.6), mat=spokes, bevel=0.003, rot=(0, 0, a), parent=root)
    sphere(f"{name}_hub", 0.018, (0, 0, thick * 0.6), mat=spokes, scale=(1, 1, 0.5), parent=root, segments=12)


def bulb(name, r, z, mats, root, x=0.0, y=0.0, neck=0.4, glass=None):
    """A glass bulb (a flask) on a ringed collar, with a short neck and a cap."""
    glass = glass or mats.glass
    sphere(f"{name}", r, (x, y, z + r), mat=glass, parent=root)
    torus(f"{name}_belt", r * 1.0, r * 0.07, (x, y, z + r), mat=mats.accent, parent=root)
    drum(f"{name}_collar", r * 0.6, r * 0.25, z - r * 0.05, mats.body, root, x=x, y=y, verts=32)
    drum(f"{name}_neck", r * neck, r * 0.4, z + r * 1.85, mats.body, root, x=x, y=y, verts=24)
    torus(f"{name}_neck_ring", r * neck * 1.05, r * 0.06, (x, y, z + r * 2.1), mat=mats.trim, parent=root)
    sphere(f"{name}_cap", r * neck * 0.8, (x, y, z + r * 2.3), mat=mats.accent, parent=root, segments=16)


def arm(name, a, r0, r1, z, mat, root, t=0.03, x=0.0, y=0.0):
    """A short rounded beam joining the middle of a building to something round it (along angle a)."""
    c, s = math.cos(a), math.sin(a)
    length = r1 - r0
    box(name, (length, t * 1.6, t), (x + c * (r0 + length / 2), y + s * (r0 + length / 2), z), mat=mat, bevel=t * 0.45,
        rot=(0, 0, a), parent=root)


def ring_of(n, r, a0=0.0):
    """Points evenly round a circle: (angle, x, y)."""
    return [(a0 + TAU * i / n, math.cos(a0 + TAU * i / n) * r, math.sin(a0 + TAU * i / n) * r) for i in range(n)]


# ---------------------------------------------------------------------------------------------
# Surface detail: what makes a body read as a machine (all of it part of the body, and even round it)

kit.PALETTE.update({
    "sb_metal": ("#8d97a8", 0.7, 0.32, 0),
    "sb_gunmetal": ("#3c4250", 0.6, 0.4, 0),
    "sb_rock": ("#9a9186", 0.0, 0.85, 0),
    "sb_ice": ("#d8f3ff", 0.0, 0.15, 0),
    "sb_molten": ("#ff8a1f", 0.0, 0.4, 0),
    "sb_ingot": ("#c8d0dc", 0.8, 0.25, 0),
})


def seam(name, r, z, root, mat="sb_gunmetal", x=0.0, y=0.0):
    """A thin groove round a body, where two panels meet."""
    return torus(name, r, 0.0045, (x, y, z), mat=mat, parent=root)


def panel_lines(name, r, z0, z1, n, root, mat="sb_gunmetal", a0=0.0, x=0.0, y=0.0):
    """Thin upright seams evenly round a wall: the body's cladding panels."""
    for i in range(n):
        a = a0 + TAU * i / n
        box(f"{name}{i}", (0.006, 0.006, z1 - z0), (x + math.cos(a) * r, y + math.sin(a) * r, (z0 + z1) / 2), mat=mat, bevel=0.0,
            rot=(0, 0, a), parent=root)


def rivets(name, r, z, n, root, mat="sb_metal", s=0.006, a0=0.0, x=0.0, y=0.0):
    for i in range(n):
        a = a0 + TAU * i / n
        sphere(f"{name}{i}", s, (x + math.cos(a) * r, y + math.sin(a) * r, z), mat=mat, parent=root, segments=8)


def grilles(name, r, z, n, root, frame, slat="sb_gunmetal", w=0.07, h=0.05, k=4, a0=0.0, x=0.0, y=0.0):
    """Vent grilles evenly round a wall: a frame with slats across it."""
    for i in range(n):
        a = a0 + TAU * (i + 0.5) / n
        cx, cy = x + math.cos(a) * r, y + math.sin(a) * r
        box(f"{name}{i}", (0.01, w, h), (cx, cy, z), mat=frame, bevel=0.004, rot=(0, 0, a), parent=root)
        for j in range(k):
            box(f"{name}{i}_s{j}", (0.014, w * 0.84, h * 0.09), (cx, cy, z - h * 0.36 + j * h * 0.72 / max(1, k - 1)), mat=slat,
                bevel=0.002, rot=(0, 0, a), parent=root)


def window_strip(name, r, z, h, n, root, glass, mullion, x=0.0, y=0.0):
    """A band of windows all round: dark glass with mullions between the panes."""
    drum(f"{name}", r, h, z - h / 2, glass, root, bevel=0.003, x=x, y=y)
    for i in range(n):
        a = TAU * i / n
        box(f"{name}_m{i}", (0.012, 0.014, h * 1.04), (x + math.cos(a) * (r + 0.002), y + math.sin(a) * (r + 0.002), z), mat=mullion,
            bevel=0.002, rot=(0, 0, a), parent=root)


def manifold(name, r, z, n, root, mat, t=0.012, stub=0.03, x=0.0, y=0.0):
    """A pipe ring hugging a body, with short feeder stubs going into it evenly."""
    torus(f"{name}", r, t, (x, y, z), mat=mat, parent=root)
    for i in range(n):
        a = TAU * (i + 0.5) / n
        pipe(f"{name}_stub{i}", (x + math.cos(a) * r, y + math.sin(a) * r, z), (x + math.cos(a) * (r - stub), y + math.sin(a) * (r - stub), z),
             r=t * 0.9, mat=mat, parent=root)
        torus(f"{name}_flange{i}", t * 1.3, t * 0.45, (x + math.cos(a) * (r - stub * 0.5), y + math.sin(a) * (r - stub * 0.5), z), mat=mat,
              rot=(R(90), 0, a + R(90)), parent=root)


def fins_round(name, r, z0, z1, n, root, mat, depth=0.03, t=0.008, a0=0.0, x=0.0, y=0.0):
    """Cooling fins standing out evenly round a body."""
    for i in range(n):
        a = a0 + TAU * i / n
        box(f"{name}{i}", (depth, t, z1 - z0), (x + math.cos(a) * (r + depth / 2), y + math.sin(a) * (r + depth / 2), (z0 + z1) / 2), mat=mat,
            bevel=0.002, rot=(0, 0, a), parent=root)
