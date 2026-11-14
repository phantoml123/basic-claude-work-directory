"""Each world's scenery: its ground (a sculpted height field with a painted 4096 x 4096 texture), its
rocks and crystals, and its sky (a nebula, or Mars's dusty daytime sky). Bright and cheerful: pastel
but saturated colours, coloured shadows, glowing crystals and colourful skies instead of black.

The ground mesh is a grid warped so that it's densest around the base (where you look most) and
coarse far away; the texture uses the same warp, so it's sharpest near the base too."""
import math
import os

import bpy
import bmesh  # noqa: E402 (bpy has to be loaded first)
import numpy as np
from PIL import Image, ImageFilter

import kit

HALF = 60.0      # the ground runs from -HALF to HALF (its edge is far beyond the hills)
BUILD = 6.3      # the flat area for the base: the biggest grid (11 x 11, out to 5.5) plus a margin
# Nothing (craters, rims, ejecta, rocks) may come closer to the middle than this, on any side.
CLEAR = BUILD + 1.5
GRID = 400       # mesh subdivisions along each side
WARP = 0.3       # how much of the warp is linear: spacing near the base is HALF * WARP * 2 / GRID
TEX = 4096       # texture size
FIELD = 2048     # resolution the colours are worked out at before adding fine grain at full size


def warp(u):
    """Grid coordinate (-1..1) to ground position: fine near the middle, coarse at the edge."""
    return HALF * (WARP * u + (1 - WARP) * u ** 3)


def smoothstep(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


def hexrgb(h):
    h = h.lstrip("#")
    return np.array([int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)], dtype=np.float32)


# ---------------------------------------------------------------------------------------------
# Noise

_LATTICES = {}


def _lattice(seed, n=256):
    if (seed, n) not in _LATTICES:
        _LATTICES[(seed, n)] = np.random.default_rng(seed).random((n, n)).astype(np.float32)
    return _LATTICES[(seed, n)]


def noise(x, y, freq, seed):
    """Smooth value noise in -1..1 (each octave turned to a different angle, so there's no grid look)."""
    g = _lattice(seed)
    n = g.shape[0]
    a = (seed * 0.61803) % (2 * math.pi)
    c, s = math.cos(a), math.sin(a)
    fx = (x * c - y * s) * freq + 37.1
    fy = (x * s + y * c) * freq + 91.7
    ix, iy = np.floor(fx), np.floor(fy)
    tx, ty = fx - ix, fy - iy
    sx, sy = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
    ix = ix.astype(np.int64) % n
    iy = iy.astype(np.int64) % n
    jx, jy = (ix + 1) % n, (iy + 1) % n
    v00, v10, v01, v11 = g[ix, iy], g[jx, iy], g[ix, jy], g[jx, jy]
    return (v00 + (v10 - v00) * sx + (v01 - v00) * sy + (v00 - v10 - v01 + v11) * sx * sy) * 2 - 1


def fbm(x, y, freq, seed, octaves=4, gain=0.5):
    total, amp, norm = 0.0, 1.0, 0.0
    for o in range(octaves):
        total = total + amp * noise(x, y, freq * 2.03 ** o, seed + 101 * o)
        norm += amp
        amp *= gain
    return total / norm


def ridged(x, y, freq, seed, octaves=4):
    """0..1 with sharp ridges near 1: mountain ranges."""
    total, amp, norm = 0.0, 1.0, 0.0
    for o in range(octaves):
        r = 1 - np.abs(noise(x, y, freq * 2.03 ** o, seed + 131 * o))
        total = total + amp * r * r
        norm += amp
        amp *= 0.5
    return total / norm


def noise3(p, freq, seed, n=64):
    """Smooth value noise in -1..1 on 3D points (for skies, so there's no seam)."""
    key = (seed, n, 3)
    if key not in _LATTICES:
        _LATTICES[key] = np.random.default_rng(seed).random((n, n, n)).astype(np.float32)
    g = _LATTICES[key]
    f = p * freq + 13.37
    i = np.floor(f)
    t = f - i
    s = t * t * (3 - 2 * t)
    i = i.astype(np.int64) % n
    j = (i + 1) % n
    out = 0.0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = (s[..., 0] if dx else 1 - s[..., 0]) * (s[..., 1] if dy else 1 - s[..., 1]) * (s[..., 2] if dz else 1 - s[..., 2])
                out = out + w * g[(j if dx else i)[..., 0], (j if dy else i)[..., 1], (j if dz else i)[..., 2]]
    return out * 2 - 1


def fbm3(p, freq, seed, octaves=5):
    total, amp, norm = 0.0, 1.0, 0.0
    for o in range(octaves):
        total = total + amp * noise3(p, freq * 2.03 ** o, seed + 17 * o)
        norm += amp
        amp *= 0.5
    return total / norm


# ---------------------------------------------------------------------------------------------
# The worlds

WORLDS = {
    # Lavender-grey regolith with soft blue shadows; Shackleton's inner wall falls away on one side.
    "moon": dict(
        seed=7, hills=3.2, craters=(12, 110), basin=True,
        ground=["#6a6d8e", "#8487a8", "#a2a5c2"], floor="#676a8c", rim="#dfe2f2", ejecta="#acb0cc", accent="#8ea6d4",
        cliff=["#6b6d8c", "#8183a3", "#9b9dbb"], flat="#9a9db9",
        rocks=["#a3a6be", "#7f829e"], crystal=None,
        sky=dict(kind="nebula", seed=3, top="#050820", horizon="#13205a", glow="#3f66c0",
                 nebula=["#6a3cc0", "#e0609c", "#40c0e0"], band=(0.35, 0.8, 0.45), stars=9000, emit=0.3)),
    # Warm sand and terracotta, heavily cratered, bright ray streaks, a long layered cliff.
    "mercury": dict(
        seed=11, hills=2.6, craters=(16, 190), rays=True, scarp=True,
        ground=["#946c55", "#b5876a", "#d4ad86"], floor="#835f4c", rim="#f6dcbc", ejecta="#e2c29c", accent="#cf8f68",
        cliff=["#8f5e47", "#b77655", "#d69c70", "#e8bf94"], flat="#bf9c7c",
        rocks=["#b48c6e", "#7d5c49"], crystal=None,
        sky=dict(kind="nebula", seed=5, top="#140a2c", horizon="#5a2550", glow="#ff9a5c",
                 nebula=["#ff7a59", "#c4457a", "#ffcf6b"], band=(0.6, 0.3, 0.75), stars=8000, emit=0.3)),
    # Coral-orange dust, wind-sculpted dunes, worn craters and layered mesas on the skyline.
    "mars": dict(
        seed=23, hills=2.0, craters=(8, 40), crater_depth=0.55, dunes=True, mesas=True,
        ground=["#b5563a", "#cf6f45", "#e59460"], floor="#9c4a2c", rim="#ffc79a", ejecta="#efa97c", accent="#de8256",
        cliff=["#93432a", "#bf6440", "#e48d5f", "#f6bb8e"], flat="#d4845a",
        rocks=["#a9532f", "#6b3121"], crystal=None,
        sky=dict(kind="day", seed=9, horizon="#f7c491", mid="#ea9d8a", top="#8676bf", cloud="#fff3ea", emit=0.16)),
    # Deep slate-blue, crowded with craters, dazzling salt deposits and glowing ice crystals.
    "ceres": dict(
        seed=31, hills=2.2, craters=(14, 150), spots=True, curve=True,
        ground=["#3b4c69", "#536a8c", "#7895bb"], floor="#33425c", rim="#b2cdee", ejecta="#8eaad0", accent="#6a7fc0",
        cliff=["#34435e", "#4a5f80", "#6a84a8"], flat="#5d7698",
        rocks=["#55688a", "#2f3b54"], crystal="#8ff3ff",
        sky=dict(kind="nebula", seed=13, top="#080420", horizon="#25124a", glow="#4fd2e6",
                 nebula=["#7a3ad0", "#2fb4cc", "#e060c0"], band=(0.2, 0.9, 0.4), stars=10000, emit=0.3)),
    # Dusky mauve ice crowded with bright-rimmed craters, icy knobs, the rings of an ancient giant impact.
    "callisto": dict(
        seed=43, hills=2.4, craters=(14, 200), icy=True, rings=True, knobs=True,
        ground=["#62505f", "#7f6a7c", "#a48ea4"], floor="#544352", rim="#eef2ff", ejecta="#cfcde2", accent="#8f7ba0",
        cliff=["#5f4e5c", "#7d6a7b", "#a28fa3"], flat="#8f7b8e",
        rocks=["#7f6b7c", "#4b3d4a"], crystal="#bfe2ff",
        sky=dict(kind="nebula", seed=17, top="#0b0822", horizon="#33204c", glow="#f0a070",
                 nebula=["#d07a50", "#8a4ab0", "#4a6ad0"], band=(0.7, 0.4, 0.55), stars=9000, emit=0.3)),
}

SALT = (14.0, -11.0, 3.6)   # Ceres's bright-spot crater


def craters_for(st):
    """A few big craters, lots of small ones, none touching the flat build area."""
    rng = np.random.default_rng(st["seed"])
    big, small = st["craters"]
    out = []
    while len(out) < big:
        cx, cy = rng.uniform(-HALF * 0.65, HALF * 0.65, 2)
        r = rng.uniform(1.5, 6.5)
        if max(abs(cx), abs(cy)) - 1.9 * r > CLEAR:
            out.append((float(cx), float(cy), float(r)))
    for _ in range(small):
        cx, cy = rng.uniform(-HALF * 0.9, HALF * 0.9, 2)
        r = 0.22 + 1.3 * rng.random() ** 2.6
        if max(abs(cx), abs(cy)) - 1.9 * r > CLEAR:
            out.append((float(cx), float(cy), float(r)))
    if st.get("spots"):
        out.append(SALT)
    return out


def crater_profile(d, r, depth):
    """Height of a crater at distance d (in radii): a flat-ish floor, steep walls, a crisp raised rim,
    and a central peak in the big ones."""
    wall = smoothstep(0.38, 1.0, d)
    inside = -0.3 + 0.42 * wall ** 1.7
    outside = 0.12 * np.exp(-((d - 1.0) / 0.3) ** 2)
    prof = np.where(d < 1.0, inside, outside)
    if r > 3.0:
        prof = prof + 0.2 * np.exp(-(d / 0.15) ** 2)
    return prof * r * depth


def _each_crater(x, y, craters, fn):
    """Call fn(window, d, r, cx, cy) on just the part of the arrays near each crater (much quicker)."""
    xs = x[0] if x.ndim == 2 else None
    for cx, cy, r in craters:
        reach = 2.6 * r
        if xs is not None:
            cols = np.nonzero(np.abs(xs - cx) < reach)[0]
            rows = np.nonzero(np.abs(y[:, 0] - cy) < reach)[0]
            if len(cols) == 0 or len(rows) == 0:
                continue
            win = (slice(rows[0], rows[-1] + 1), slice(cols[0], cols[-1] + 1))
        else:
            idx = np.nonzero((np.abs(x - cx) < reach) & (np.abs(y - cy) < reach))[0]
            if len(idx) == 0:
                continue
            win = idx
        d = np.sqrt((x[win] - cx) ** 2 + (y[win] - cy) ** 2) / r
        fn(win, d, r, cx, cy)


def dune_field(x, y, seed):
    """Smooth, lopsided dunes: a long gentle slope up to a rounded crest, then a steeper slip face down
    (a skewed sine wave, so there are no sharp points). Their height wanders along each dune.
    Returns (height 0..1, the wave 0..1 with 1 at the crests)."""
    px = x * 0.82 + y * 0.3 + 3.0 * fbm(x, y, 0.04, seed + 14, 2)
    phase = px * 0.6
    wave = 0.5 + 0.5 * np.sin(phase + 0.45 * np.sin(phase))
    amp = 0.75 + 0.25 * fbm(x, y, 0.08, seed + 15, 2)
    return wave ** 1.6 * amp, wave


def height(x, y, st, craters):
    """Ground height at (x, y): rolling ground, the world's landforms, craters; flat where the base goes."""
    seed = st["seed"]
    r = np.sqrt(x * x + y * y)
    box = np.maximum(np.abs(x), np.abs(y))
    away = smoothstep(BUILD + 1.0, BUILD + 7.0, box)
    h = 0.2 * fbm(x, y, 0.09, seed, 4) * (0.35 + 0.65 * away)
    # Mountains on the skyline.
    far = smoothstep(14, 42, r)
    h = h + st["hills"] * far * ridged(x, y, 0.03, seed + 7, 4) ** 1.6 + 0.8 * far * fbm(x, y, 0.018, seed + 9, 2)
    if st.get("basin"):  # Shackleton's inner wall: the ground falls away on one side
        # (and rises again to its far rim, so the ground always meets the sky)
        xb = x + 3 * fbm(x, y, 0.05, seed + 3, 2)
        h = h - 5.0 * smoothstep(-11, -28, xb) * smoothstep(-64, -46, xb)
    if st.get("scarp"):  # a long winding cliff, in layers
        line = 17 + 5 * fbm(x, x * 0, 0.035, seed + 11, 3)
        h = h + 2.0 * smoothstep(-0.35, 0.35, y - line) * smoothstep(58, 34, np.abs(x))
    if st.get("dunes"):
        zone = smoothstep(-0.05, 0.3, fbm(x, y, 0.03, seed + 13, 2)) * away
        h = h + 0.45 * zone * dune_field(x, y, seed)[0]
    if st.get("mesas"):  # stepped, flat-topped buttes
        m = fbm(x, y, 0.026, seed + 15, 3) + 0.1 * fbm(x, y, 0.2, seed + 16, 2)
        tiers = smoothstep(0.05, 0.12, m) * 2.2 + smoothstep(0.19, 0.25, m) * 1.6 + smoothstep(0.32, 0.37, m) * 1.2
        h = h + tiers * smoothstep(15, 24, r)
    if st.get("rings"):  # ridges round the far-off centre of an ancient impact
        d = np.sqrt((x + 95) ** 2 + (y - 40) ** 2)
        h = h + 0.55 * np.clip(np.sin(d * 0.55), 0, 1) ** 6 * away
    if st.get("knobs"):
        h = h + 0.7 * away * ridged(x, y, 0.07, seed + 17, 3) ** 4
    depth = st.get("crater_depth", 1.0)

    def add(win, d, cr, cx, cy):
        h[win] = h[win] + crater_profile(d, cr, depth)
    h = np.array(h, dtype=np.float64)
    _each_crater(x, y, craters, add)
    if st.get("curve"):  # a tiny world: the ground curves away towards the horizon
        h = h - 0.0028 * np.maximum(0, r - BUILD - 3) ** 2
    else:  # a ring of far hills at the edge, so the ground always meets the sky
        h = h + 2.6 * smoothstep(40, 58, r) * (0.65 + 0.35 * fbm(x, y, 0.05, seed + 19, 2))
    flat = smoothstep(BUILD + 2.2, BUILD + 0.3, box)
    return h * (1 - flat)


# ---------------------------------------------------------------------------------------------
# The ground's texture

def _ramp(t, cols):
    """Blend through a list of colours as t goes 0..1."""
    cols = [hexrgb(c) for c in cols]
    t = np.clip(t, 0, 1) * (len(cols) - 1)
    i = np.minimum(t.astype(int), len(cols) - 2)
    f = (t - i)[..., None]
    a = np.stack(cols)[i]
    b = np.stack(cols)[i + 1]
    return a * (1 - f) + b * f


def _mix(col, target, amount):
    return col * (1 - amount[..., None]) + hexrgb(target) * amount[..., None] if isinstance(target, str) \
        else col * (1 - amount[..., None]) + target * amount[..., None]


def _blur(a, sigma):
    """Gaussian blur of a 2D array (separable, edges clamped)."""
    r = max(1, int(3 * sigma))
    k = np.exp(-(np.arange(-r, r + 1) ** 2) / (2 * sigma * sigma))
    k /= k.sum()
    for axis in (0, 1):
        p = np.pad(a, [(r, r) if i == axis else (0, 0) for i in range(2)], mode="edge")
        n = a.shape[axis]
        a = sum(w * np.take(p, np.arange(i, i + n), axis=axis) for i, w in enumerate(k))
    return a


def _upsample(a, size):
    return np.asarray(Image.fromarray(a.astype(np.float32), mode="F").resize((size, size), Image.BICUBIC))


def ground_texture(path, st, craters):
    seed = st["seed"]
    u = np.linspace(-1, 1, FIELD)
    X = warp(u)
    x, y = np.meshgrid(X, -X)          # row 0 is the far +y edge (the top of the image)
    h = height(x, y, st, craters)
    step = np.gradient(X)
    gy, gx = np.gradient(h)
    slope = np.sqrt((gx / step[None, :]) ** 2 + (gy / step[:, None]) ** 2)
    # Convex bits (rims, ridges) a little lighter, hollows a little darker: crisp, sculpted shapes.
    blur = _blur(h, 3.0 * FIELD / 2048)
    cavity = np.clip((h - blur) * 4.0, -1, 1)
    lo, hi = np.percentile(h, 4), np.percentile(h, 97)
    col = _ramp((h - lo) / max(1e-3, hi - lo), st["ground"])
    # Big soft patches of a second colour, and gentle mottling.
    col = _mix(col, st["accent"], 0.35 * smoothstep(0.05, 0.5, fbm(x, y, 0.045, seed + 21, 3)))
    col *= (1 + 0.06 * fbm(x, y, 0.25, seed + 22, 3))[..., None]

    def paint(win, d, r, cx, cy):
        c = col[win]
        floor = 1 - smoothstep(0.45, 0.95, d)
        c[:] = _mix(c, st["floor"], 0.55 * floor)
        c[:] = _mix(c, st["ejecta"], 0.3 * np.exp(-((d - 1.45) / 0.35) ** 2))
        c[:] = _mix(c, st["rim"], (0.85 if st.get("icy") else 0.6) * np.exp(-((d - 1.0) / 0.1) ** 2))
        if st.get("icy") and r < 1.0:  # fresh small craters splash bright ice all round
            c[:] = _mix(c, st["rim"], 0.35 * np.exp(-(d / 1.4) ** 2))
        col[win] = c
    _each_crater(x, y, craters, paint)
    if st.get("rays"):
        for cx, cy, r in sorted(craters, key=lambda c: -c[2])[:4]:
            dx, dy = x - cx, y - cy
            d = np.sqrt(dx * dx + dy * dy) / r
            a = np.arctan2(dy, dx)
            streak = (0.5 + 0.5 * np.cos(a * 11 + cx)) ** 10 + 0.7 * (0.5 + 0.5 * np.cos(a * 17 + cy)) ** 12
            col = _mix(col, st["rim"], np.clip(0.55 * streak * np.exp(-d / 3.2) * smoothstep(1.0, 1.4, d), 0, 1))
    # Cliffs show their layers.
    steep = smoothstep(0.35, 0.9, slope)
    layers = _ramp((np.sin(h * 3.1) * 0.5 + 0.5), st["cliff"])
    col = col * (1 - 0.85 * steep[..., None]) + layers * 0.85 * steep[..., None]
    if st.get("dunes"):
        _, wave = dune_field(x, y, seed)
        zone = smoothstep(-0.05, 0.3, fbm(x, y, 0.03, seed + 13, 2))
        col = _mix(col, "#ffc18f", 0.35 * zone * smoothstep(0.7, 1.0, wave))   # sunlit crests
        col = _mix(col, "#a3482a", 0.25 * zone * smoothstep(0.45, 0.0, wave))  # darker sand in the troughs
    if st.get("spots"):  # salt in the bright-spot crater, and frost scattered about
        cx, cy, _ = SALT
        d = np.sqrt((x - cx) ** 2 + (y - cy) ** 2)
        salt = np.clip(np.exp(-(d / 1.3) ** 2) + 0.7 * np.exp(-(((x - cx - 1.7) / 1.2) ** 2 + ((y - cy + 0.9) / 0.6) ** 2)), 0, 1)
        col = _mix(col, "#f6fcff", salt)
        frost = smoothstep(0.35, 0.6, fbm(x, y, 0.08, seed + 23, 3)) * smoothstep(BUILD + 1, BUILD + 4, np.maximum(np.abs(x), np.abs(y)))
        col = _mix(col, "#cde6ff", 0.5 * frost)
    col *= (1 + 0.35 * cavity)[..., None]
    # The levelled build area: smooth and a touch lighter, with a soft edge.
    flat = smoothstep(BUILD + 1.4, BUILD - 0.3, np.maximum(np.abs(x), np.abs(y)))
    flat_col = hexrgb(st["flat"]) * (1 + 0.04 * fbm(x, y, 0.6, seed + 24, 2))[..., None]
    col = col * (1 - 0.8 * flat[..., None]) + flat_col * 0.8 * flat[..., None]
    # Up to full size, with fine grain on top.
    big = np.stack([_upsample(col[..., k], TEX) for k in range(3)], axis=-1)
    U = warp(np.linspace(-1, 1, TEX))
    bx, by = np.meshgrid(U.astype(np.float32), -U.astype(np.float32))
    grain = 0.035 * noise(bx, by, 2.2, seed + 31) + 0.02 * noise(bx, by, 6.1, seed + 32)
    big *= (1 + grain)[..., None]
    Image.fromarray((np.clip(big, 0, 1) * 255).astype(np.uint8)).save(path, optimize=True)


# ---------------------------------------------------------------------------------------------
# Rocks and crystals: built straight into one mesh per colour (hundreds of them, few draw calls)

def _icosphere(subdiv):
    bm = bmesh.new()
    bmesh.ops.create_icosphere(bm, subdivisions=subdiv, radius=1.0)
    verts = np.array([v.co[:] for v in bm.verts])
    faces = [[v.index for v in f.verts] for f in bm.faces]
    bm.free()
    return verts, faces


def _crystal(sides=6):
    """A hexagonal crystal: a prism with a pointed tip, standing on z = 0, height 1, radius 1."""
    verts, faces = [], []
    for k in range(sides):
        a = 2 * math.pi * k / sides
        verts.append((math.cos(a), math.sin(a), -0.1))
    for k in range(sides):
        a = 2 * math.pi * k / sides
        verts.append((math.cos(a), math.sin(a), 0.72))
    verts.append((0, 0, 1.0))
    verts.append((0, 0, -0.1))
    top, bottom = 2 * sides, 2 * sides + 1
    for k in range(sides):
        n = (k + 1) % sides
        faces.append([k, n, sides + n, sides + k])
        faces.append([sides + k, sides + n, top])
        faces.append([n, k, bottom])
    return np.array(verts), faces


class _MeshBuilder:
    def __init__(self):
        self.verts, self.faces = [], []
        self.count = 0

    def add(self, verts, faces):
        self.verts.append(verts)
        self.faces.extend([[i + self.count for i in f] for f in faces])
        self.count += len(verts)

    def build(self, name, mat, smooth=True):
        mesh = bpy.data.meshes.new(name)
        mesh.from_pydata(np.concatenate(self.verts).tolist(), [], self.faces)
        mesh.update()
        obj = bpy.data.objects.new(name, mesh)
        bpy.context.scene.collection.objects.link(obj)
        obj.data.materials.append(kit.material(mat))
        for p in mesh.polygons:
            p.use_smooth = smooth
        return obj


def scatter(name, st, craters, rng):
    """Boulders (lumpy and smooth, in two colours), pebbles near the base and, on icy worlds, glowing
    crystal clusters."""
    ico_v, ico_f = _icosphere(2)
    small_v, small_f = _icosphere(1)
    light, dark = MeshB(), MeshB()

    def boulder(builder, verts, faces, x, y, s):
        # Lumpy, with a few flat cut faces: chunky, faceted rocks.
        k = rng.normal(0, 1, (6, 3))
        ph = rng.uniform(0, 6.3, 6)
        bump = sum(0.2 / (i + 1) * np.sin(verts @ k[i] * (1.3 + 0.9 * i) + ph[i]) for i in range(6))
        v = verts * (1 + bump)[:, None]
        for _ in range(3):
            nrm = rng.normal(0, 1, 3)
            nrm /= np.linalg.norm(nrm)
            cut = rng.uniform(0.55, 0.85)
            depth = v @ nrm
            v = v - np.outer(np.maximum(0, depth - cut), nrm)
        v[:, 2] = np.maximum(v[:, 2], -0.35)
        v = v * np.array([rng.uniform(1.0, 1.4), 1.0, rng.uniform(0.55, 0.8)])
        a = rng.uniform(0, 2 * math.pi)
        rot = np.array([[math.cos(a), -math.sin(a), 0], [math.sin(a), math.cos(a), 0], [0, 0, 1]])
        hz = float(height(np.array([x]), np.array([y]), st, craters)[0])
        builder.add(v @ rot.T * s + np.array([x, y, hz + s * 0.12]), faces)

    placed = 0
    while placed < 300:
        x, y = rng.uniform(-45, 45, 2)
        box = max(abs(x), abs(y))
        if box < CLEAR:
            continue
        s = (0.08 + 0.3 * rng.random() ** 2.2) * (2.4 if rng.random() < 0.05 else 1) * (1 + box / 90)
        boulder(light if placed % 3 else dark, ico_v, ico_f, x, y, s)
        # some in little clusters
        if rng.random() < 0.3:
            for _ in range(rng.integers(1, 4)):
                boulder(dark if placed % 2 else light, small_v, small_f, x + rng.normal(0, s * 2), y + rng.normal(0, s * 2), s * rng.uniform(0.3, 0.6))
        placed += 1
    for _ in range(160):  # pebbles round the edge of the base
        a = rng.uniform(0, 2 * math.pi)
        d = rng.uniform(CLEAR, CLEAR + 6)
        x, y = d * math.cos(a), d * math.sin(a)
        boulder(light if rng.random() < 0.6 else dark, small_v, small_f, x, y, rng.uniform(0.025, 0.07))
    out = [light.build(f"{name}_rocks_a", f"{name}_rock_a", smooth=False), dark.build(f"{name}_rocks_b", f"{name}_rock_b", smooth=False)]
    if st.get("crystal"):
        cv, cf = _crystal()
        glow = MeshB()
        spots = [(rng.uniform(-40, 40), rng.uniform(-40, 40)) for _ in range(60)]
        for x, y in spots:
            if max(abs(x), abs(y)) < CLEAR + 1:
                continue
            hz = float(height(np.array([x]), np.array([y]), st, craters)[0])
            for _ in range(rng.integers(3, 8)):
                r = rng.uniform(0.04, 0.12)
                tall = r * rng.uniform(3, 7)
                tx, ty = rng.uniform(-0.6, 0.6), rng.uniform(-0.6, 0.6)
                v = cv * np.array([r, r, tall])
                ax, ay = tx * 0.9, ty * 0.9   # lean outwards from the middle of the cluster
                rx = np.array([[1, 0, 0], [0, math.cos(ax), -math.sin(ax)], [0, math.sin(ax), math.cos(ax)]])
                ry = np.array([[math.cos(ay), 0, math.sin(ay)], [0, 1, 0], [-math.sin(ay), 0, math.cos(ay)]])
                v = v @ (ry @ rx).T + np.array([x + tx * 0.5, y + ty * 0.5, hz - 0.02])
                glow.add(v, cf)
        out.append(glow.build(f"{name}_crystals", f"{name}_crystal", smooth=False))
    return out


MeshB = _MeshBuilder


def palette(name, st):
    """This world's rock and crystal materials."""
    kit.PALETTE[f"{name}_rock_a"] = (st["rocks"][0], 0.0, 0.8, 0)
    kit.PALETTE[f"{name}_rock_b"] = (st["rocks"][1], 0.0, 0.85, 0)
    if st.get("crystal"):
        kit.PALETTE[f"{name}_crystal"] = (st["crystal"], 0.0, 0.15, 1.6)


# ---------------------------------------------------------------------------------------------
# The ground

def terrain(texdir, world):
    st = WORLDS[world]
    palette(world, st)
    craters = craters_for(st)
    bpy.ops.mesh.primitive_grid_add(x_subdivisions=GRID, y_subdivisions=GRID, size=2)
    obj = bpy.context.active_object
    obj.name = "terrain"
    mesh = obj.data
    n = len(mesh.vertices)
    co = np.zeros(n * 3)
    mesh.vertices.foreach_get("co", co)
    co = co.reshape(n, 3)
    gu, gv = co[:, 0].copy(), co[:, 1].copy()
    x, y = warp(gu), warp(gv)
    co[:, 0], co[:, 1] = x, y
    co[:, 2] = height(x, y, st, craters)
    mesh.vertices.foreach_set("co", co.ravel())
    # The texture is laid out in grid space too, so it's sharpest near the base.
    loops = np.zeros(len(mesh.loops), dtype=np.int64)
    mesh.loops.foreach_get("vertex_index", loops)
    uv = np.stack([(gu[loops] + 1) / 2, (gv[loops] + 1) / 2], axis=1)
    mesh.uv_layers.active.data.foreach_set("uv", uv.ravel())
    for p in mesh.polygons:
        p.use_smooth = True
    mesh.update()
    name = "terrain" if world == "moon" else f"terrain_{world}"
    tex = os.path.join(texdir, f"{name}.png")
    ground_texture(tex, st, craters)
    kit.register_image(name, tex, rough=0.92)
    mesh.materials.append(kit.material(f"img:{name}"))
    scatter(world, st, craters, np.random.default_rng(st["seed"] + 5))
    return obj


# ---------------------------------------------------------------------------------------------
# Skies

def _sky_dirs(w, h):
    rows = (np.arange(h) + 0.5) / h
    lat = (0.5 - rows) * np.pi
    lon = (np.arange(w) + 0.5) / w * 2 * np.pi
    LON, LAT = np.meshgrid(lon, lat)
    p = np.stack([np.cos(LAT) * np.cos(LON), np.cos(LAT) * np.sin(LON), np.sin(LAT)], axis=-1).astype(np.float32)
    return p, LAT


def _blob(img, x, y, rx, ry, colour, amount):
    """Add a soft round glow (rx, ry in pixels) centred on pixel (x, y), wrapping round the sides."""
    h, w, _ = img.shape
    kx, ky = int(math.ceil(rx * 2.5)), int(math.ceil(ry * 2.5))
    xs = np.arange(-kx, kx + 1)
    ys = np.arange(-ky, ky + 1)
    g = np.exp(-(xs[None, :] / rx) ** 2 / 2 - (ys[:, None] / ry) ** 2 / 2) * amount
    rows = np.clip(y + ys, 0, h - 1)
    cols = (x + xs) % w
    img[np.ix_(rows, cols)] += g[..., None] * colour


def _stars(img, n, rng, density=None, sparkle=25):
    """A star field: lots of faint pin-pricks, some soft medium stars, and a few bright ones with a
    gentle glow and fine four-point sparkles. Round on the sky even near the top (where the
    equirectangular image is stretched sideways). Denser where [density] is higher (0..1)."""
    h, w, _ = img.shape
    m = n * 3
    z = rng.uniform(-0.08, 1, m)
    lon = rng.uniform(0, 2 * np.pi, m)
    lat = np.arcsin(z)
    px = (lon / (2 * np.pi) * w).astype(int) % w
    py = ((0.5 - lat / np.pi) * h).astype(int).clip(0, h - 1)
    if density is not None:
        keep = rng.random(m) < 0.3 + 0.7 * density[py, px]
        px, py, lat = px[keep], py[keep], lat[keep]
    px, py, lat = px[:n], py[:n], lat[:n]
    n = len(px)
    b = rng.random(n) ** 6                                   # most stars are faint
    tints = np.array([[1, 1, 1], [0.82, 0.9, 1], [1, 0.9, 0.78], [1, 0.82, 0.95], [0.85, 1, 0.98]])
    t = tints[rng.choice(5, n, p=[0.5, 0.2, 0.15, 0.08, 0.07])]
    haze = smoothstep(-0.02, 0.18, np.sin(lat))                # stars fade into the horizon haze
    stretch = 1 / np.maximum(np.cos(lat), 0.12)
    for i in range(n):
        x, y, br, c, f, sx = px[i], py[i], b[i], t[i], haze[i], stretch[i]
        if f <= 0.01:
            continue
        if br < 0.4:
            img[y, x] += c * (0.1 + 0.9 * br) * f
        elif br < 0.85:
            _blob(img, x, y, 0.8 * sx, 0.8, c, (0.35 + 0.6 * br) * f)
        else:
            _blob(img, x, y, 1.1 * sx, 1.1, c, 1.1 * f)
            _blob(img, x, y, 3.2 * sx, 3.2, c, 0.12 * f)
    # Fine sparkles on the very brightest.
    for i in np.argsort(-b)[:sparkle]:
        x, y, c, sx = px[i], py[i], t[i], stretch[i]
        for d in range(2, 14):
            a = 0.22 * (1 - d / 14) ** 2 * haze[i]
            for dx, dy in ((int(round(d * sx)), 0), (-int(round(d * sx)), 0), (0, d), (0, -d)):
                img[min(h - 1, max(0, y + dy)), (x + dx) % w] += c * a


def _warped(p, freq, seed, amount=0.8, octaves=5):
    """Swirly, wispy noise: fbm whose input is pushed around by more fbm (domain warping)."""
    q = np.stack([fbm3(p, freq * 0.7, seed + 11, 3), fbm3(p, freq * 0.7, seed + 23, 3), fbm3(p, freq * 0.7, seed + 37, 3)], axis=-1)
    return fbm3(p + amount * q, freq, seed, octaves)


def _full(img, w, h):
    return np.stack([np.asarray(Image.fromarray(img[..., k].astype(np.float32), mode="F").resize((w, h), Image.BICUBIC))
                     for k in range(img.shape[-1])], axis=-1)


def nebula_sky_texture(path, sk, w=4096, h=2048):
    """Deep space: a smooth gradient from a soft haze at the horizon to deep colour overhead, a big
    wispy nebula arching across the sky like a Milky Way (two colours, bright cores, dark dust
    lanes), and a star field that's densest along it. No hard edges anywhere."""
    rng = np.random.default_rng(sk["seed"])
    seed = sk["seed"]
    lw, lh = w // 2, h // 2
    p, lat = _sky_dirs(lw, lh)
    up = np.sin(lat)
    top, horizon, glow = hexrgb(sk["top"]), hexrgb(sk["horizon"]), hexrgb(sk["glow"])
    c0, c1, c2 = (hexrgb(c) for c in sk["nebula"])
    a = smoothstep(-0.1, 0.8, up)[..., None]
    img = horizon * (1 - a) + top * a
    img = img + glow * (0.3 * np.exp(-(up / 0.18) ** 2))[..., None]
    # Gentle washes of colour so no part of the sky is flat.
    wash = fbm3(p, 0.9, seed + 5, 3)
    img = img + c0 * (0.1 * smoothstep(-0.1, 0.6, wash))[..., None] + c2 * (0.05 * smoothstep(0.0, 0.7, -wash))[..., None]
    # The nebula band: a tilted circle round the sky, its width wandering.
    nrm = np.array(sk["band"], dtype=np.float32)
    nrm /= np.linalg.norm(nrm)
    width = 0.42 + 0.14 * fbm3(p, 1.3, seed + 6, 3)
    band = np.exp(-((p @ nrm) / width) ** 2)
    cloud = _warped(p, 2.0, seed + 1)
    fine = _warped(p, 5.5, seed + 2, 0.5, 4)
    dens = smoothstep(-0.5, 0.45, cloud + 0.35 * fine) * band
    core = smoothstep(0.15, 0.65, cloud + 0.25 * fine) * band
    hue = smoothstep(-0.35, 0.35, fbm3(p, 1.5, seed + 3, 3))[..., None]
    neb = c0 * (1 - hue) + c1 * hue
    img = img + neb * (0.85 * dens)[..., None] + c2 * (0.6 * core)[..., None] + np.array([1.0, 0.96, 1.0]) * (0.18 * core ** 2)[..., None]
    lanes = smoothstep(0.15, 0.55, _warped(p, 4.0, seed + 4, 0.6, 4)) * smoothstep(0.1, 0.5, dens)
    img = img * (1 - 0.45 * lanes)[..., None]
    # Below the horizon: fade smoothly into the haze (only seen through gaps in the far hills).
    below = smoothstep(0.03, -0.15, up)[..., None]
    img = img * (1 - below) + (horizon + glow * 0.3) * below
    big = _full(img, w, h)
    density = _full(dens[..., None], w, h)[..., 0]
    _stars(big, sk["stars"], rng, density=np.clip(density * 1.5, 0, 1))
    big = big + rng.uniform(-0.5, 0.5, big.shape[:2])[..., None] / 255   # dither, so gradients don't band
    Image.fromarray((np.clip(big, 0, 1) * 255).astype(np.uint8)).save(path, optimize=True)


def day_sky_texture(path, sk, w=4096, h=2048):
    """Mars by day: warm apricot at the horizon, dusty rose, a soft lavender overhead, wisps of ice
    cloud and a few faint stars high up (the game dims it at night)."""
    rng = np.random.default_rng(sk["seed"])
    lw, lh = w // 2, h // 2
    p, lat = _sky_dirs(lw, lh)
    up = np.clip(lat / (np.pi / 2), -1, 1)
    hz, mid, top = hexrgb(sk["horizon"]), hexrgb(sk["mid"]), hexrgb(sk["top"])
    t1 = smoothstep(0.0, 0.3, np.maximum(up, 0))[..., None]
    t2 = smoothstep(0.25, 1.0, np.maximum(up, 0))[..., None]
    img = hz * (1 - t1) + mid * t1
    img = img * (1 - t2) + top * t2
    img = img + np.array([1.0, 0.85, 0.7]) * (0.25 * np.exp(-(np.abs(up) / 0.08) ** 2))[..., None]
    below = smoothstep(0.02, -0.12, up)[..., None]
    img = img * (1 - below) + (hz + np.array([1.0, 0.85, 0.7]) * 0.25) * below
    # Thin, stretched clouds.
    q = p * np.array([1.0, 1.0, 4.0], dtype=np.float32)
    cl = smoothstep(0.1, 0.55, fbm3(q, 2.4, sk["seed"] + 1)) * smoothstep(0.05, 0.25, up) * (1 - smoothstep(0.6, 0.95, up))
    img = img * (1 - 0.5 * cl[..., None]) + hexrgb(sk["cloud"]) * 0.5 * cl[..., None]
    big = _full(img, w, h)
    stars = np.zeros_like(big)
    _stars(stars, 2500, rng, sparkle=6)
    rows = np.arange(h)[:, None, None]
    big += stars * 0.25 * smoothstep(h * 0.3, h * 0.15, rows)
    big = big + rng.uniform(-0.5, 0.5, big.shape[:2])[..., None] / 255
    Image.fromarray((np.clip(big, 0, 1) * 255).astype(np.uint8)).save(path, optimize=True)


def sky(texdir, world):
    sk = WORLDS[world]["sky"]
    name = "sky" if world == "moon" else f"sky_{world}"
    tex = os.path.join(texdir, f"{name}.png")
    (day_sky_texture if sk["kind"] == "day" else nebula_sky_texture)(tex, sk)
    kit.register_image(name, tex, rough=1.0, emit=sk["emit"])
    obj = kit.sphere("sky", 90, (0, 0, 0), mat=f"img:{name}", segments=96)
    bpy.context.view_layer.objects.active = obj
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.mesh.flip_normals()
    bpy.ops.object.mode_set(mode="OBJECT")
    import environment as env
    env._equirect_uvs(obj, flip=True)
    return obj


# ---------------------------------------------------------------------------------------------
# Jupiter (over Callisto) and Earth (over the Moon)

# Jupiter's belts (dark) between its zones (light): (latitude, half-width in degrees, colour, strength).
JUPITER_BELTS = [
    (-62, 9, "#8d8478", 0.6), (-50, 4, "#9a7c62", 0.55), (-43, 3, "#a07457", 0.6), (-36.5, 2.5, "#b08460", 0.45),
    (-30, 3.5, "#9c6a49", 0.8), (-14, 6.5, "#8f5638", 1.0), (8, 1.8, "#c9a27c", 0.35), (13, 5, "#94573a", 1.0),
    (27.5, 3.5, "#9b6a4a", 0.85), (35, 2.2, "#a8805f", 0.5), (41, 2.5, "#9d7a5d", 0.55), (49, 3.5, "#93806e", 0.55),
    (62, 9, "#878079", 0.6),
]
GRS = (-22.5, 75.0, 11.0, 5.5)   # the Great Red Spot: latitude, longitude, half-length, half-height (degrees)


def jupiter_texture(path, w=4096, h=2048, seed=9):
    """Jupiter: cream zones and rusty belts, swirled and streaked along their length, dark blue-grey
    festoons on the equator, white storm ovals, mottled grey-blue poles and the Great Red Spot (a
    swirling vortex in a pale collar)."""
    rng = np.random.default_rng(seed)
    p, lat = _sky_dirs(w, h)
    lon = (np.arange(w) + 0.5) / w * 2 * np.pi
    LON = np.broadcast_to(lon[None, :], lat.shape)
    deg = np.degrees(lat)
    # Noise on a cylinder, stretched along the bands (flow runs east-west).
    cyl = np.stack([np.cos(LON), np.sin(LON), lat * 2.2], axis=-1).astype(np.float32)
    w1 = fbm3(cyl, 2.6, seed + 1, 4)
    w2 = fbm3(cyl * np.array([1, 1, 2.5], dtype=np.float32), 7.0, seed + 2, 4)
    edge = 0.0
    # Curling eddies along every band edge (round, not stretched), on top of the long east-west waves.
    curl = _warped(p, 16.0, seed + 8, 1.2, 4)
    fine = _warped(p, 42.0, seed + 9, 0.8, 3)
    L = deg + 2.0 * w1 + 0.9 * w2 + 1.4 * curl + 0.45 * fine
    # The Great Red Spot pushes the bands round it.
    glat, glon, ga, gb = GRS
    dlon = np.degrees(np.angle(np.exp(1j * (LON - np.radians(glon))))) * np.cos(np.radians(glat))
    dlat = deg - glat
    e = np.sqrt((dlon / ga) ** 2 + (dlat / gb) ** 2)
    ang = np.arctan2(dlat / gb, dlon / ga)
    L = L + 2.5 * np.exp(-((e - 1.2) / 0.5) ** 2) * np.sin(ang)
    # Colours, band by band.
    img = np.broadcast_to(hexrgb("#f2e6cf"), lat.shape + (3,)).copy()
    img = img * (1 + 0.04 * np.sin(np.radians(L) * 9))[..., None]
    for c, half, col, k in JUPITER_BELTS:
        t = np.exp(-np.abs((L - c) / half) ** 6) * k
        img = img * (1 - t[..., None]) + hexrgb(col) * t[..., None]
        edge = edge + np.exp(-((np.abs(L - c) - half) / 1.2) ** 2) * k
    # Fine texture inside the bands: light and dark wisps, strongest along the edges.
    streak = fbm3(cyl * np.array([1, 1, 4], dtype=np.float32), 22.0, seed + 3, 4)
    img = img * (1 + (0.035 + 0.06 * np.clip(edge, 0, 1)) * streak)[..., None]
    img = img * (1 + 0.08 * np.clip(edge, 0, 1) * fine)[..., None]
    # Wispy blue-grey festoons trailing off the edge of the north equatorial belt.
    fest = _warped(cyl * np.array([1, 1, 1.6], dtype=np.float32), 9.0, seed + 10, 1.0, 4)
    plume = smoothstep(0.25, 0.6, fest) * np.exp(-((L - 6.5) / 2.4) ** 2)
    img = img * (1 - 0.45 * plume[..., None]) + hexrgb("#6a7d93") * 0.45 * plume[..., None]
    # Mottled, greyer poles.
    polar = smoothstep(58, 78, np.abs(deg))
    mott = fbm3(p, 9.0, seed + 5, 5)
    pole_col = hexrgb("#8e8a88") * (1 + 0.12 * mott)[..., None]
    img = img * (1 - polar[..., None]) + pole_col * polar[..., None]
    # White storm ovals.
    for olat, olon, size in ((-33.5, 200, 2.6), (-33.5, 228, 2.2), (-40.5, 300, 1.8), (41, 140, 2.0), (-55, 30, 2.4),
                             (22, 260, 1.4), (-27, 330, 1.6)):
        dx = np.degrees(np.angle(np.exp(1j * (LON - np.radians(olon))))) * np.cos(np.radians(olat))
        oe = np.sqrt((dx / (size * 1.6)) ** 2 + ((deg - olat) / size) ** 2)
        o = smoothstep(1.05, 0.35, oe + 0.15 * fine)
        img = img * (1 - 0.8 * o[..., None]) + hexrgb("#fbf6ec") * 0.8 * o[..., None]
    # The Great Red Spot: a pale collar, then a swirling orange-red oval with a darker ring.
    collar = np.exp(-((e - 1.25) / 0.28) ** 2)
    img = img * (1 - 0.6 * collar[..., None]) + hexrgb("#f7ecdb") * 0.6 * collar[..., None]
    swirl = ang + 2.2 * (1 - np.clip(e, 0, 1)) ** 1.5
    sp = np.stack([e * np.cos(swirl) * 3, e * np.sin(swirl) * 3, np.zeros_like(e) + 0.5], axis=-1).astype(np.float32)
    inner = fbm3(sp, 2.5, seed + 6, 4)
    spot = smoothstep(1.02, 0.85, e)
    core = hexrgb("#c9583a") * (1 + 0.12 * inner)[..., None]
    core = core * (1 - 0.18 * np.exp(-((e - 0.7) / 0.12) ** 2))[..., None]
    core = core * (1 + 0.12 * smoothstep(0.4, 0.0, e))[..., None]
    img = img * (1 - spot[..., None]) + core * spot[..., None]
    img = img + rng.uniform(-0.5, 0.5, img.shape[:2])[..., None] / 255
    Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8)).save(path, optimize=True)


def jupiter(texdir):
    """Jupiter hanging huge over Callisto: a smooth, slightly squashed globe with a thin haze at its edge."""
    tex = os.path.join(texdir, "jupiter.png")
    jupiter_texture(tex)
    kit.register_image("jupiter", tex, rough=0.8)
    obj = kit.sphere("jupiter", 1.0, (0, 0, 0), mat="img:jupiter", segments=160)
    import environment as env
    env._equirect_uvs(obj)
    obj.scale = (1, 1, 0.935)   # squashed by its fast spin
    bpy.context.view_layer.objects.active = obj
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    kit.PALETTE["jupiter_air"] = ("#ffd9a8", 0.0, 0.5, 0.2)
    env.make_transparent("jupiter_air", 0.1)
    air = kit.sphere("jupiter_air", 1.012, (0, 0, 0), mat="jupiter_air", segments=96)
    air.scale = (1, 1, 0.935)
    bpy.context.view_layer.objects.active = air
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    return obj, air
