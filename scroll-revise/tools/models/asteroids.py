"""The mining charge that lands on asteroids. (The asteroids themselves and their pieces are now made without Blender by
asteroids_np.py, in several shapes for each kind; the rock builders below are the older, single-shape ones.)

The asteroids you mine (one for each kind), the mining charge that lands on them, and the pieces they break into.

Each asteroid is built the way the worlds' ground is: one height function (lumps of smooth 3D noise, and craters big and
small with bowls, raised rims and ejecta) shapes the mesh, and the same function bakes its texture, so the colours follow
the shapes: darker crater floors, bright rims and ejecta, rays from the freshest craters, shading in the hollows and
fine grain on top. Each kind has its own rock:
    asteroid_math  Mathsteroid: violet-grey rock with geometric crystal shards growing out of it
    asteroid_phys  Physicoid:   rusty iron rock with glowing seams of hot, strange matter
    asteroid_comp  Computoid:   dark basalt with glowing cyan circuit traces and chips grown across it
They're about 2 across, centred on the origin (the game spins them about their centre). Empties spot_0, spot_1... sit
on the surface, each pointing out of the rock along its +Z: where the mining charges land.
mining_charge: a small charge about 0.3 tall, standing on +Z from its feet at the origin (the game points +Z out of the
rock where it lands), with a ring that glows (and flashes before it goes off).
asteroid_chunks_*: the rock broken into pieces, each under its own empty (chunk_0, chunk_1...) so the game can throw
them apart, textured with the same rock.
"""
import math
import os
import random

import bmesh
import bpy
import numpy as np
from mathutils import Vector
from PIL import Image

import kit
from kit import cyl, ico, pipe, box, torus
from buildings2 import single
from scenery import smoothstep, _ramp, _mix, _blur

R = math.radians
TEXDIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "textures")
TEX_W, TEX_H = 2048, 1024

kit.PALETTE.update({
    "crystal_axiomite": ("#c45cff", 0.0, 0.08, 1.4),
    "seam_quantium": ("#ffb347", 0.0, 0.3, 6.0),
    "trace_logicite": ("#4fe6ff", 0.0, 0.3, 5.0),
    "chip_logicite": ("#0f6d86", 0.2, 0.25, 0.6),
    "charge_ring": ("#ffd23f", 0.0, 0.3, 5.0),
})

# Each kind's rock: its colour ramp (low to high ground), crater floors, rims, ejecta, a second colour in broad patches,
# and what's special about its surface.
KINDS = {
    "math": dict(seed=3, ground=["#34313f", "#5a5570", "#8a84a6", "#aaa4c4"], floor="#2a2735", rim="#d6d0ee",
                 ejecta="#9d97bc", accent="#7d6cb0", fleck="#e6b8ff"),
    "phys": dict(seed=8, ground=["#2f1d17", "#5e3a2c", "#8e5c44", "#b07a5a"], floor="#24160f", rim="#e2a882",
                 ejecta="#b4805f", accent="#93472c", vein="#ff8a3a"),
    "comp": dict(seed=13, ground=["#16191f", "#2b313b", "#48525f", "#66717f"], floor="#101317", rim="#9aa6b6",
                 ejecta="#606b7a", accent="#24485a", fleck="#bfe9ff"),
}


# ---------------------------------------------------------------------------------------------
# Smooth 3D value noise (vectorised), so the rock is seamless all the way round

def _hash(ix, iy, iz, seed):
    h = (ix * 73856093) ^ (iy * 19349663) ^ (iz * 83492791) ^ (seed * 2654435761)
    h = (h ^ (h >> 13)) * 1274126177
    h = h ^ (h >> 16)
    return (h & 0xFFFFFF).astype(np.float64) / 0xFFFFFF


def vnoise(p, seed):
    """Value noise in [-1, 1] at points p (..., 3)."""
    f = np.floor(p)
    t = p - f
    t = t * t * (3 - 2 * t)
    i = f.astype(np.int64)
    out = 0.0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = (t[..., 0] if dx else 1 - t[..., 0]) * (t[..., 1] if dy else 1 - t[..., 1]) * (t[..., 2] if dz else 1 - t[..., 2])
                out = out + w * _hash(i[..., 0] + dx, i[..., 1] + dy, i[..., 2] + dz, seed)
    return out * 2 - 1


def fbm(p, freq, seed, octaves=4):
    out, amp, total = 0.0, 1.0, 0.0
    for k in range(octaves):
        out = out + amp * vnoise(p * freq * (2 ** k), seed + k * 17)
        total += amp
        amp *= 0.5
    return out / total


# ---------------------------------------------------------------------------------------------
# The rock's shape: one height function for the mesh and the texture

class Rock:
    def __init__(self, kind):
        st = KINDS[kind]
        self.kind, self.st = kind, st
        rnd = random.Random(st["seed"])
        craters = []
        # Big, medium and small craters; each one's depth is about a quarter of its radius (shallow bowls, like the Moon's).
        for size_range, n in (((0.28, 0.48), 4), ((0.13, 0.24), 9), ((0.045, 0.10), 18)):
            for _ in range(n):
                c = np.array([rnd.uniform(-1, 1), rnd.uniform(-1, 1), rnd.uniform(-1, 1)])
                size = rnd.uniform(*size_range)
                craters.append((c / np.linalg.norm(c), size, size * rnd.uniform(0.22, 0.32)))
        self.craters = craters
        # The freshest few small craters throw out bright rays.
        self.rays = craters[4 + 9:][:3]
        # Not a ball: a lumpy potato, longer one way than the others.
        self.squash = np.array([1.22, 0.96, 0.84])

    def crater_terms(self, d, smallest=0.0, lip_width=0.22):
        """Height change from the craters (only those at least [smallest] across, with lips [lip_width] of the radius
        wide), and for the texture: how far into a floor, onto a rim, into ejecta."""
        dh = np.zeros(d.shape[:-1])
        floor = np.zeros_like(dh)
        rim = np.zeros_like(dh)
        ejecta = np.zeros_like(dh)
        for c, size, depth in self.craters:
            t = np.arccos(np.clip(d @ c, -1, 1)) / size
            if size >= smallest:
                bowl = np.where(t < 1, depth * np.clip(1 - t * t, 0, 1) ** 1.2, 0.0)
                lip = depth * 0.4 * np.exp(-((t - 1.0) / lip_width) ** 2)
                spray = depth * 0.08 * np.exp(-((t - 1.6) / 0.5) ** 2)
                dh += -bowl + lip + spray
            floor = np.maximum(floor, 1 - smoothstep(0.35, 1.0, t))
            rim = np.maximum(rim, np.exp(-((t - 1.0) / 0.22) ** 2))
            ejecta = np.maximum(ejecta, np.exp(-((t - 1.55) / 0.5) ** 2) * smoothstep(1.0, 1.25, t))
        return dh, floor, rim, ejecta

    def base(self, d):
        s = self.st["seed"]
        return 1 + 0.2 * fbm(d, 1.2, s, 3) + 0.05 * fbm(d, 4.0, s + 5, 3) + 0.018 * fbm(d, 12.0, s + 9, 3)

    def height(self, d):
        """Radius along unit directions d (..., 3) for the mesh: the bigger craters only, with lips broad enough for the
        mesh to show smoothly (the small ones are painted into the texture)."""
        return self.base(d) + self.crater_terms(d, smallest=0.12, lip_width=0.32)[0]

    def texture(self, path):
        """Bake the rock's colours over the whole sphere (an equirectangular image: rows from the top pole down)."""
        st, s = self.st, self.st["seed"]
        lat = (0.5 - (np.arange(TEX_H) + 0.5) / TEX_H) * np.pi
        lon = (np.arange(TEX_W) + 0.5) / TEX_W * 2 * np.pi
        LON, LAT = np.meshgrid(lon, lat)
        d = np.stack([np.cos(LAT) * np.cos(LON), np.cos(LAT) * np.sin(LON), np.sin(LAT)], axis=-1)
        dh, floor, rim, ejecta = self.crater_terms(d)
        h = self.base(d) + dh
        lo, hi = np.percentile(h, 3), np.percentile(h, 97)
        col = _ramp((h - lo) / max(1e-3, hi - lo), st["ground"])
        # Broad patches of a second colour, and gentle mottling.
        col = _mix(col, st["accent"], 0.3 * smoothstep(0.05, 0.55, fbm(d, 1.8, s + 21, 3)))
        col *= (1 + 0.08 * fbm(d, 6.0, s + 22, 3))[..., None]
        # Crater floors darker, ejecta lighter, rims bright (all soft-edged).
        col = _mix(col, st["floor"], 0.42 * floor)
        col = _mix(col, st["ejecta"], 0.32 * ejecta)
        col = _mix(col, st["rim"], 0.4 * rim)
        # Rays from the freshest craters.
        for c, size, _ in self.rays:
            a = np.arccos(np.clip(d @ c, -1, 1)) / size
            t1 = np.cross(c, [0.3, 0.8, 0.5])
            t1 /= np.linalg.norm(t1)
            t2 = np.cross(c, t1)
            ang = np.arctan2(d @ t2, d @ t1)
            streak = (0.5 + 0.5 * np.cos(ang * 9 + s)) ** 10 + 0.7 * (0.5 + 0.5 * np.cos(ang * 15 + 2 * s)) ** 12
            col = _mix(col, st["rim"], np.clip(0.5 * streak * np.exp(-a / 3.0) * smoothstep(1.0, 1.4, a), 0, 1))
        # Each kind's own surface: glowing veins, or bright flecks (violet crystal, or metal).
        if "vein" in st:
            ridge = np.abs(fbm(d, 3.2, s + 31, 3))
            col = _mix(col, st["vein"], 0.75 * (1 - smoothstep(0.0, 0.035, ridge)) * smoothstep(-0.2, 0.3, fbm(d, 1.5, s + 32, 2)))
        if "fleck" in st:
            spark = smoothstep(0.72, 0.9, vnoise(d * 160, s + 33))
            col = _mix(col, st["fleck"], 0.55 * spark)
        # Shading in the hollows and on the bumps (from the height itself), steep slopes darker.
        pad = 64
        hw = np.concatenate([h[:, -pad:], h, h[:, :pad]], axis=1)  # wrap round in longitude for the blur
        blur = _blur(hw, 6.0)[:, pad:-pad]
        cavity = np.clip((h - blur) * 18.0, -1, 1)
        gy, gx = np.gradient(h)
        slope = np.sqrt(gx ** 2 + gy ** 2) * TEX_W / (2 * np.pi)
        col *= (1 + 0.45 * cavity)[..., None]
        col *= (1 - 0.35 * smoothstep(0.25, 0.9, slope))[..., None]
        # Fine grain.
        grain = 0.05 * vnoise(d * 90, s + 41) + 0.03 * vnoise(d * 240, s + 42)
        col *= (1 + grain)[..., None]
        Image.fromarray((np.clip(col, 0, 1) * 255).astype(np.uint8)).save(path, quality=90)


def _sphere_uv(mesh, dirs_of_vertex):
    """Wrap the equirectangular texture round [mesh] by each corner's direction from the centre, mending the seam."""
    loops = np.zeros(len(mesh.loops), dtype=np.int64)
    mesh.loops.foreach_get("vertex_index", loops)
    d = dirs_of_vertex[loops]
    u = 0.5 + np.arctan2(d[:, 1], d[:, 0]) / (2 * np.pi)
    u = np.where(u < 0, u + 1, u)
    v = 0.5 + np.arcsin(np.clip(d[:, 2], -1, 1)) / np.pi
    for p in mesh.polygons:
        idx = list(range(p.loop_start, p.loop_start + p.loop_total))
        us = u[idx]
        if us.max() - us.min() > 0.5:
            for i in idx:
                if u[i] < 0.5:
                    u[i] += 1.0
    uvl = mesh.uv_layers.new(name="UVMap")
    uvl.data.foreach_set("uv", np.stack([u, v], axis=1).ravel())


def _rock_mesh(name, rock, parent, subdiv=6, scale=1.0, squash=(1, 1, 1), local_seed=None):
    """An ico-sphere shaped by [rock]'s height function (or, for a piece, a lump of its own) and textured with its image."""
    bm = bmesh.new()
    bmesh.ops.create_icosphere(bm, subdivisions=subdiv, radius=1.0)
    verts = np.array([v.co[:] for v in bm.verts])
    faces = [[v.index for v in f.verts] for f in bm.faces]
    bm.free()
    dirs = verts / np.linalg.norm(verts, axis=1, keepdims=True)
    if local_seed is None:
        r = rock.height(dirs)
        squash = tuple(np.array(squash) * rock.squash)
    else:
        r = 1 + 0.2 * fbm(dirs, 1.5, local_seed, 3) + 0.06 * fbm(dirs, 5.0, local_seed + 3, 2)
    co = dirs * r[:, None] * scale * np.array(squash)
    mesh = bpy.data.meshes.new(name)
    mesh.from_pydata(co.tolist(), [], faces)
    mesh.update()
    _sphere_uv(mesh, dirs)
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.scene.collection.objects.link(obj)
    obj.data.materials.append(kit.material(f"img:asteroid_{rock.kind}"))
    for p in mesh.polygons:
        p.use_smooth = True
    obj.parent = parent
    return obj


_baked = set()


def _register(kind):
    """Bake the kind's texture once (per run) and register it as an image material."""
    path = os.path.join(TEXDIR, f"asteroid_{kind}.jpg")
    if kind not in _baked:
        os.makedirs(TEXDIR, exist_ok=True)
        Rock(kind).texture(path)
        _baked.add(kind)
    kit.register_image(f"asteroid_{kind}", path, rough=0.9)


def _surface(rock, d, lift=0.0):
    d = np.array(tuple(d), dtype=float)
    d = d / np.linalg.norm(d)
    return Vector(tuple(d * (rock.height(d[None, :])[0] + lift) * rock.squash))


def _point_out(obj, d):
    """Turn [obj] (built pointing up +Z) to point along [d]."""
    obj.rotation_mode = "QUATERNION"
    obj.rotation_quaternion = Vector((0, 0, 1)).rotation_difference(Vector(d).normalized())


def _rand_dir(rnd):
    return Vector((rnd.uniform(-1, 1), rnd.uniform(-1, 1), rnd.uniform(-1, 1))).normalized()


def _features(rock, parent):
    kind = rock.kind
    rnd = random.Random(rock.st["seed"] + 5)
    if kind == "math":
        # Crystal shards in tidy clusters: four-sided points, like a lattice breaking through.
        for c in range(8):
            d = _rand_dir(rnd)
            for k in range(4):
                dd = (d + _rand_dir(rnd) * 0.16).normalized()
                p = _surface(rock, dd, -0.02)
                h = rnd.uniform(0.25, 0.5)
                shard = cyl(f"shard{c}_{k}", rnd.uniform(0.06, 0.11), h, tuple(p + dd * h * 0.3), mat="crystal_axiomite",
                            r2=0.0, verts=4, bevel=0.0, parent=parent)
                _point_out(shard, dd)
    elif kind == "phys":
        # Seams of glowing matter laid along the surface, and a few hot spots.
        for c in range(10):
            d = _rand_dir(rnd)
            t = d.cross(Vector((0.3, 0.7, 0.2))).normalized()
            pts = [_surface(rock, (d + t * (k - 6) * 0.05 + d.cross(t) * math.sin(k * 0.65 + c) * 0.06), 0.004) for k in range(13)]
            for k in range(12):
                pipe(f"seam{c}_{k}", tuple(pts[k]), tuple(pts[k + 1]), r=0.017, mat="seam_quantium", parent=parent)
        for c in range(8):
            ico(f"hot{c}", rnd.uniform(0.05, 0.09), tuple(_surface(rock, _rand_dir(rnd))), mat="seam_quantium", subdiv=2, parent=parent)
    else:
        # Circuit traces: right-angled runs ending in pads, with little chips sitting on the rock.
        for c in range(16):
            d = _rand_dir(rnd)
            t = d.cross(Vector((0.2, 0.1, 0.9))).normalized()
            b = d.cross(t)
            a = _surface(rock, d, 0.012)
            m = _surface(rock, d + t * 0.18, 0.012)
            e = _surface(rock, d + t * 0.18 + b * 0.14, 0.012)
            pipe(f"trace{c}a", tuple(a), tuple(m), r=0.016, mat="trace_logicite", parent=parent)
            pipe(f"trace{c}b", tuple(m), tuple(e), r=0.016, mat="trace_logicite", parent=parent)
            ico(f"pad{c}", 0.035, tuple(e), mat="trace_logicite", subdiv=2, parent=parent)
            if c % 2 == 0:
                chip = box(f"chip{c}", (0.12, 0.12, 0.05), tuple(a), mat="chip_logicite", bevel=0.01, parent=parent)
                _point_out(chip, d)


def _spots(rock, parent, n=18):
    """Where mining charges can land: empties spread evenly over the surface, each turned so its +Z points straight out
    of the ground there (the surface's own slope, not just away from the centre)."""
    for i in range(n):
        y = 1 - 2 * (i + 0.5) / n
        rr = math.sqrt(1 - y * y)
        phi = i * math.pi * (3 - math.sqrt(5))
        d = Vector((math.cos(phi) * rr, math.sin(phi) * rr, y))
        t1 = d.cross(Vector((0.31, 0.53, 0.79))).normalized()
        t2 = d.cross(t1)
        eps = 0.06
        a = _surface(rock, d + t1 * eps) - _surface(rock, d - t1 * eps)
        b = _surface(rock, d + t2 * eps) - _surface(rock, d - t2 * eps)
        p = _surface(rock, d, -0.01)
        normal = a.cross(b).normalized()
        if normal.dot(p) < 0:
            normal = -normal
        e = kit.empty(f"spot_{i}", tuple(p), parent=parent)
        _point_out(e, normal)


def _asteroid(root, kind):
    _register(kind)
    rock = Rock(kind)
    _rock_mesh("rock", rock, root)
    _features(rock, root)
    _spots(rock, root)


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
    """The rock in pieces: lumps of the same rock (same texture), each under an empty (chunk_i) placed where it sat in
    the whole, so the game can fling each one outward from the centre."""
    _register(kind)
    rock = Rock(kind)
    glow = {"math": "crystal_axiomite", "phys": "seam_quantium", "comp": "trace_logicite"}[kind]
    rnd = random.Random(rock.st["seed"] + 21)
    for i in range(n):
        # Spread the pieces evenly over the sphere (a Fibonacci spiral).
        y = 1 - 2 * (i + 0.5) / n
        rr = math.sqrt(1 - y * y)
        phi = i * math.pi * (3 - math.sqrt(5))
        d = Vector((math.cos(phi) * rr, y, math.sin(phi) * rr))
        c = _surface(rock, d) * 0.62
        e = kit.empty(f"chunk_{i}", tuple(c))
        e.parent = root
        size = rnd.uniform(0.32, 0.46)
        _rock_mesh(f"piece{i}", rock, e, subdiv=4, scale=size, squash=(1.0, rnd.uniform(0.7, 1.0), rnd.uniform(0.6, 0.9)),
                   local_seed=rock.st["seed"] + 200 + i)
        if i % 3 == 0:
            ico(f"glint{i}", size * 0.3, tuple(d * size * 0.75), mat=glow, subdiv=2, parent=e)


@single
def asteroid_chunks_math(root):
    _chunks(root, "math")


@single
def asteroid_chunks_phys(root):
    _chunks(root, "phys")


@single
def asteroid_chunks_comp(root):
    _chunks(root, "comp")
