"""The asteroids you mine (one for each kind), the mining charge that lands on them, and the pieces they break into.

Each asteroid is a lumpy, cratered rock about 2 across, centred on the origin (the game spins it about its centre):
    asteroid_math  Mathsteroid: violet-grey rock with geometric crystal shards growing out of it
    asteroid_phys  Physicoid:   iron-red rock with glowing seams of hot, strange matter
    asteroid_comp  Computoid:   dark slate with glowing cyan circuit traces and chips grown across it
mining_charge: a small charge about 0.3 tall, standing on +Z from its feet at the origin (the game points +Z out of the
rock where it lands), with a ring that glows (and flashes before it goes off).
asteroid_chunks_*: the same rock broken into pieces, each under its own empty (chunk_0, chunk_1...) so the game can
throw them apart.
"""
import math
import random

import bmesh  # noqa: F401  (importable once bpy is)
import bpy
from mathutils import Vector, noise

import kit
from kit import cyl, ico, pipe, box, torus
from buildings2 import single

R = math.radians

kit.PALETTE.update({
    "rock_violet": ("#5d566f", 0.0, 0.9, 0),
    "rock_violet_light": ("#7f7896", 0.0, 0.85, 0),
    "rock_iron": ("#6b4a3c", 0.35, 0.7, 0),
    "rock_iron_light": ("#8e6450", 0.35, 0.65, 0),
    "rock_slate": ("#2f3540", 0.1, 0.8, 0),
    "rock_slate_light": ("#46505e", 0.1, 0.75, 0),
    "crystal_axiomite": ("#c45cff", 0.0, 0.08, 1.4),
    "seam_quantium": ("#ffb347", 0.0, 0.3, 6.0),
    "trace_logicite": ("#4fe6ff", 0.0, 0.3, 5.0),
    "chip_logicite": ("#0f6d86", 0.2, 0.25, 0.6),
    "charge_ring": ("#ffd23f", 0.0, 0.3, 5.0),
})

KINDS = {
    "math": ("rock_violet", "rock_violet_light"),
    "phys": ("rock_iron", "rock_iron_light"),
    "comp": ("rock_slate", "rock_slate_light"),
}


def _smooth(obj):
    for p in obj.data.polygons:
        p.use_smooth = True


def _lumpy(obj, seed, radius=1.0, craters=16):
    """Push an ico-sphere's vertices about: broad lumps, finer and finer grain, and craters (big and small) with
    raised rims."""
    rnd = random.Random(seed)
    centres = []
    for i in range(craters):
        big = i < 5
        centres.append((Vector((rnd.uniform(-1, 1), rnd.uniform(-1, 1), rnd.uniform(-1, 1))).normalized(),
                        rnd.uniform(0.22, 0.42) if big else rnd.uniform(0.07, 0.17), rnd.uniform(0.07, 0.13) if big else rnd.uniform(0.03, 0.06)))
    off = Vector((seed * 1.7, seed * 0.3, seed * 2.9))
    for v in obj.data.vertices:
        d = v.co.normalized()
        r = radius * (1 + 0.16 * noise.noise(d * 1.6 + off) + 0.06 * noise.noise(d * 4.5 + off) + 0.025 * noise.noise(d * 11 + off)
                      + 0.012 * noise.noise(d * 24 + off) + 0.006 * noise.noise(d * 50 + off))
        for c, size, depth in centres:
            a = d.angle(c)
            if a < size:
                t = a / size
                r -= radius * depth * (1 - t * t)
            elif a < size * 1.35:
                t = (a - size) / (size * 0.35)
                r += radius * depth * 0.35 * math.sin(t * math.pi)
        v.co = d * r
    obj.data.update()
    _smooth(obj)


def _surface(direction, seed=0):
    """A point on the rock's surface along [direction] (a little inside, so things sit in it)."""
    d = Vector(direction).normalized()
    off = Vector((seed * 1.7, seed * 0.3, seed * 2.9))
    return d * (1 + 0.16 * noise.noise(d * 1.6 + off) + 0.06 * noise.noise(d * 4.5 + off) - 0.04)


def _rock(name, kind, seed, parent, radius=1.0, subdiv=5):
    dark, light = KINDS[kind]
    obj = ico(name, 1.0, (0, 0, 0), mat=dark, subdiv=subdiv, parent=parent)
    _lumpy(obj, seed, radius)
    # A second, lighter skin of boulders here and there.
    rnd = random.Random(seed + 11)
    for i in range(14):
        d = Vector((rnd.uniform(-1, 1), rnd.uniform(-1, 1), rnd.uniform(-1, 1))).normalized()
        p = _surface(d, seed) * radius
        size = rnd.uniform(0.06, 0.14) * radius
        b = ico(f"{name}_boulder{i}", size, tuple(p), mat=light if i % 2 else dark, subdiv=3,
                rot=(rnd.random() * 3, rnd.random() * 3, rnd.random() * 3), parent=parent)
        _lumpy(b, seed + 100 + i, radius=size, craters=0)
    return obj


def _point_out(obj, d):
    """Turn [obj] (built pointing up +Z) to point along [d]."""
    obj.rotation_mode = "QUATERNION"
    obj.rotation_quaternion = Vector((0, 0, 1)).rotation_difference(Vector(d).normalized())


def _features(kind, seed, parent, radius=1.0):
    rnd = random.Random(seed + 5)
    if kind == "math":
        # Crystal shards in tidy clusters: four-sided points, like a lattice breaking through.
        for c in range(8):
            d = Vector((rnd.uniform(-1, 1), rnd.uniform(-1, 1), rnd.uniform(-1, 1))).normalized()
            for k in range(4):
                dd = (d + Vector((rnd.uniform(-1, 1), rnd.uniform(-1, 1), rnd.uniform(-1, 1))) * 0.16).normalized()
                p = _surface(dd, seed) * radius
                h = rnd.uniform(0.25, 0.5) * radius
                shard = cyl(f"shard{c}_{k}", rnd.uniform(0.06, 0.11) * radius, h, tuple(p + dd * h * 0.3), mat="crystal_axiomite",
                            r2=0.0, verts=4, bevel=0.0, parent=parent)
                _point_out(shard, dd)
    elif kind == "phys":
        # Seams of glowing matter: short glowing bars laid along the surface, and a few hot spots.
        for c in range(10):
            d = Vector((rnd.uniform(-1, 1), rnd.uniform(-1, 1), rnd.uniform(-1, 1))).normalized()
            t = d.cross(Vector((0.3, 0.7, 0.2))).normalized()
            pts = [_surface((d + t * (k - 3) * 0.1 + d.cross(t) * math.sin(k * 1.3 + c) * 0.06).normalized(), seed) * radius * 1.012
                   for k in range(7)]
            for k in range(6):
                pipe(f"seam{c}_{k}", tuple(pts[k]), tuple(pts[k + 1]), r=0.028 * radius, mat="seam_quantium", parent=parent)
        for c in range(8):
            d = Vector((rnd.uniform(-1, 1), rnd.uniform(-1, 1), rnd.uniform(-1, 1))).normalized()
            ico(f"hot{c}", rnd.uniform(0.05, 0.09) * radius, tuple(_surface(d, seed) * radius), mat="seam_quantium", subdiv=1, parent=parent)
    else:
        # Circuit traces: right-angled runs ending in pads, with little chips sitting on the rock.
        for c in range(16):
            d = Vector((rnd.uniform(-1, 1), rnd.uniform(-1, 1), rnd.uniform(-1, 1))).normalized()
            t = d.cross(Vector((0.2, 0.1, 0.9))).normalized()
            b = d.cross(t)
            a = _surface(d, seed) * radius * 1.012
            m = _surface((d + t * 0.18).normalized(), seed) * radius * 1.012
            e = _surface((d + t * 0.18 + b * 0.14).normalized(), seed) * radius * 1.012
            pipe(f"trace{c}a", tuple(a), tuple(m), r=0.016 * radius, mat="trace_logicite", parent=parent)
            pipe(f"trace{c}b", tuple(m), tuple(e), r=0.016 * radius, mat="trace_logicite", parent=parent)
            ico(f"pad{c}", 0.035 * radius, tuple(e), mat="trace_logicite", subdiv=2, parent=parent)
            if c % 2 == 0:
                chip = box(f"chip{c}", (0.12 * radius, 0.12 * radius, 0.05 * radius), tuple(a), mat="chip_logicite", bevel=0.01,
                           parent=parent)
                _point_out(chip, d)


SEEDS = {"math": 3, "phys": 8, "comp": 13}


def _asteroid(root, kind):
    _rock("rock", kind, SEEDS[kind], root)
    _features(kind, SEEDS[kind], root)


@single
def asteroid_math(root):
    _asteroid(root, "math")


@single
def asteroid_phys(root):
    _asteroid(root, "phys")


@single
def asteroid_comp(root):
    _asteroid(root, "comp")


@single
def mining_charge(root):
    """A mining charge: three splayed feet, a squat body, a glowing ring and a stubby antenna; about 0.3 tall on +Z."""
    for k in range(3):
        a = R(120 * k)
        pipe(f"leg{k}", (0.0, 0.0, 0.1), (math.cos(a) * 0.13, math.sin(a) * 0.13, 0.0), r=0.012, mat="metal", parent=root)
    cyl("body", 0.075, 0.16, (0, 0, 0.16), mat="dark", bevel=0.02, verts=20, parent=root)
    torus("ring", 0.082, 0.016, (0, 0, 0.17), mat="charge_ring", parent=root)
    cyl("cap", 0.06, 0.04, (0, 0, 0.26), mat="metal", bevel=0.01, verts=20, parent=root)
    pipe("antenna", (0, 0, 0.28), (0, 0, 0.36), r=0.006, mat="metal", parent=root)
    ico("tip", 0.016, (0, 0, 0.365), mat="charge_ring", subdiv=1, parent=root)


def _chunks(root, kind, n=14):
    """The rock in pieces: each piece is a lump of the same rock and colour, under its own empty (chunk_i) placed where it
    sat in the whole, so the game can fling each one outward from the centre."""
    dark, light = KINDS[kind]
    glow = {"math": "crystal_axiomite", "phys": "seam_quantium", "comp": "trace_logicite"}[kind]
    rnd = random.Random(SEEDS[kind] + 21)
    for i in range(n):
        # Spread the pieces evenly over the sphere (a Fibonacci spiral).
        y = 1 - 2 * (i + 0.5) / n
        r = math.sqrt(1 - y * y)
        phi = i * math.pi * (3 - math.sqrt(5))
        d = Vector((math.cos(phi) * r, y, math.sin(phi) * r))
        c = _surface(d, SEEDS[kind]) * 0.62
        e = kit.empty(f"chunk_{i}", tuple(c))
        e.parent = root
        size = rnd.uniform(0.32, 0.46)
        piece = ico(f"piece{i}", size, (0, 0, 0), mat=dark if i % 3 else light, subdiv=3,
                    rot=(rnd.random() * 3, rnd.random() * 3, rnd.random() * 3), parent=e)
        piece.location = (0, 0, 0)
        _lumpy(piece, SEEDS[kind] + 200 + i, radius=size, craters=2)
        sy, sz = rnd.uniform(0.7, 1.0), rnd.uniform(0.6, 0.9)
        for v in piece.data.vertices:
            v.co = Vector((v.co.x, v.co.y * sy, v.co.z * sz))
        if i % 3 == 0:
            ico(f"glint{i}", size * 0.35, tuple(d * size * 0.6), mat=glow, subdiv=1, parent=e)


@single
def asteroid_chunks_math(root):
    _chunks(root, "math")


@single
def asteroid_chunks_phys(root):
    _chunks(root, "phys")


@single
def asteroid_chunks_comp(root):
    _chunks(root, "comp")
