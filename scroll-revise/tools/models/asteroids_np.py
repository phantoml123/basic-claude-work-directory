"""The asteroids you mine, made without Blender: several real-looking shapes for each kind, and the pieces they break into.

Real small asteroids aren't stretched balls. Each shape here is built like one of the kinds that have been visited:
two lobes stuck together (a contact binary, like Itokawa or Arrokoth), a long body with a saddle (Eros), an angular
lump of flat faces (Gaspra), a spinning top with a ridge round its middle (Ryugu, Bennu), a flattened peanut, and a
rubble pile of smaller lumps. A ray from the centre meets the furthest of the lobes; flat cuts give it faces; broad
noise, shallow craters with soft rims and scattered boulders give it a surface. The colouring is quiet, as real
asteroids are: one rock colour with gentle patches, darker in the hollows (baked in), and the detail coming from the
light on the shape, not painted on.

Each kind carries its epic material where you'd expect to find it:
    math  Mathsteroid: clusters of violet crystals (Axiomite) growing out of the hollows
    phys  Physicoid:   glowing orange fissures (Quantium) cracked into the rock, scorched round the edges
    comp  Computoid:   clusters of cubic cyan crystals (Logicite), intergrown like pyrite

Writes asteroid_<kind>_<n>.glb (n = 0..3), with spot_0.. empties on the surface (each pointing its +Y straight out of
the ground there: where mining charges land), and asteroid_chunks_<kind>_<n>.glb: that same rock broken into pieces
that fit back together (each under chunk_0.., placed where it sat in the whole, for the game to throw apart).

    python3 tools/models/asteroids_np.py app/src/main/assets/game/models
"""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
from fracture import joined, open_edges, volume, voronoi_pieces  # noqa: E402
from glbedit import Glb, Prim, matrix_quat  # noqa: E402

VARIANTS = 4
SHAPES = ["fragment", "elongated", "basin", "top"]


def srgb(h):
    h = h.lstrip("#")
    c = np.array([int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)])
    return np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4)


KINDS = {
    "math": dict(seed=3, rock=srgb("#57545c"), patch=srgb("#4a4652"), glow=srgb("#b06cff"), strength=3.0),
    "phys": dict(seed=8, rock=srgb("#55504d"), patch=srgb("#5d5048"), glow=srgb("#ff7a2a"), strength=5.0),
    "comp": dict(seed=13, rock=srgb("#4e5156"), patch=srgb("#43474e"), glow=srgb("#46e0ff"), strength=3.4),
}


# ---------------------------------------------------------------------------------------------
# Smooth 3D value noise

def _hash(ix, iy, iz, seed):
    h = (ix * 73856093) ^ (iy * 19349663) ^ (iz * 83492791) ^ (seed * 2654435761)
    h = (h ^ (h >> 13)) * 1274126177
    h = h ^ (h >> 16)
    return (h & 0xFFFFFF).astype(np.float64) / 0xFFFFFF


def vnoise(p, seed):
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


def ridged(p, freq, seed, octaves=4):
    """Ridged noise in [0, 1]: sharp crests and creases, for an angular, broken surface."""
    out, amp, total = 0.0, 1.0, 0.0
    for k in range(octaves):
        out = out + amp * (1 - np.abs(vnoise(p * freq * (2 ** k), seed + k * 29)))
        total += amp
        amp *= 0.5
    return out / total


def fbm(p, freq, seed, octaves=4):
    out, amp, total = 0.0, 1.0, 0.0
    for k in range(octaves):
        out = out + amp * vnoise(p * freq * (2 ** k), seed + k * 17)
        total += amp
        amp *= 0.5
    return out / total


# ---------------------------------------------------------------------------------------------
# Meshes

def icosphere(n):
    t = (1 + 5 ** 0.5) / 2
    v = [(-1, t, 0), (1, t, 0), (-1, -t, 0), (1, -t, 0), (0, -1, t), (0, 1, t), (0, -1, -t), (0, 1, -t),
         (t, 0, -1), (t, 0, 1), (-t, 0, -1), (-t, 0, 1)]
    f = [(0, 11, 5), (0, 5, 1), (0, 1, 7), (0, 7, 10), (0, 10, 11), (1, 5, 9), (5, 11, 4), (11, 10, 2), (10, 7, 6), (7, 1, 8),
         (3, 9, 4), (3, 4, 2), (3, 2, 6), (3, 6, 8), (3, 8, 9), (4, 9, 5), (2, 4, 11), (6, 2, 10), (8, 6, 7), (9, 8, 1)]
    verts = [np.array(p, float) / np.linalg.norm(p) for p in v]
    faces = list(f)
    for _ in range(n):
        cache = {}

        def mid(a, b):
            k = (min(a, b), max(a, b))
            if k not in cache:
                m = verts[a] + verts[b]
                verts.append(m / np.linalg.norm(m))
                cache[k] = len(verts) - 1
            return cache[k]

        nf = []
        for a, b, c in faces:
            ab, bc, ca = mid(a, b), mid(b, c), mid(c, a)
            nf += [(a, ab, ca), (b, bc, ab), (c, ca, bc), (ab, bc, ca)]
        faces = nf
    return np.array(verts), np.array(faces, dtype=np.int64)


def normals(pos, tris):
    n = np.zeros_like(pos)
    fn = np.cross(pos[tris[:, 1]] - pos[tris[:, 0]], pos[tris[:, 2]] - pos[tris[:, 0]])
    for k in range(3):
        np.add.at(n, tris[:, k], fn)
    return n / np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-12)


def neighbours(tris, nv):
    """Each vertex's neighbours, for smoothing over the mesh."""
    e = np.concatenate([tris[:, [0, 1]], tris[:, [1, 2]], tris[:, [2, 0]]])
    e = np.concatenate([e, e[:, ::-1]])
    order = np.argsort(e[:, 0], kind="stable")
    e = e[order]
    starts = np.searchsorted(e[:, 0], np.arange(nv + 1))
    return e[:, 1], starts


def smooth(values, nb, starts, times):
    v = values.copy()
    counts = np.diff(starts)
    for _ in range(times):
        s = np.add.reduceat(v[nb], starts[:-1]) if v.ndim == 1 else np.add.reduceat(v[nb], starts[:-1], axis=0)
        v = (v + s / counts[:, None] if v.ndim > 1 else v + s / counts) / 2
    return v


def flat(pos, tris):
    """Split a mesh into faceted triangles (each with its own corners), for crisp faces."""
    p = pos[tris].reshape(-1, 3)
    n = np.repeat(np.cross(pos[tris[:, 1]] - pos[tris[:, 0]], pos[tris[:, 2]] - pos[tris[:, 0]]), 3, axis=0)
    n /= np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-12)
    return p, n, np.arange(len(p)).reshape(-1, 3)


def rot_to(a, b):
    """The rotation taking unit vector a to unit vector b."""
    v = np.cross(a, b)
    c = float(np.dot(a, b))
    if c < -0.9999:
        axis = np.cross(a, [1, 0, 0]) if abs(a[0]) < 0.9 else np.cross(a, [0, 1, 0])
        axis /= np.linalg.norm(axis)
        return 2 * np.outer(axis, axis) - np.eye(3)
    vx = np.array([[0, -v[2], v[1]], [v[2], 0, -v[0]], [-v[1], v[0], 0]])
    return np.eye(3) + vx + vx @ vx / (1 + c)


def random_rot(rng):
    q = rng.normal(size=4)
    q /= np.linalg.norm(q)
    x, y, z, w = q
    return np.array([[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
                     [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
                     [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]])


# ---------------------------------------------------------------------------------------------
# The shape: how far the surface is from the centre in each direction

class Body:
    """One solid body (never lobes stuck together): an irregular rock broken along flat fracture faces, scooped by big
    impact basins, then cratered and strewn with boulders, as collision fragments are."""

    def __init__(self, shape, seed):
        self.shape, self.seed = shape, seed
        rng = np.random.default_rng(seed)
        self.rng = rng
        self.R = random_rot(rng)
        axes = {"fragment": (1.0, 0.8, 0.62), "elongated": (1.0, 0.56, 0.48), "top": (1.0, 1.0, 0.82), "basin": (1.0, 0.86, 0.7)}[shape]
        self.axes = np.array(axes) * rng.uniform(0.92, 1.08, 3)
        ncut = {"fragment": 13, "elongated": 9, "top": 3, "basin": 8}[shape]
        self.cuts = []
        for _ in range(ncut):
            n = rng.normal(size=3)
            self.cuts.append((n / np.linalg.norm(n), rng.uniform(0.62, 0.9)))
        # Big basins first (they scoop the outline), then craters of every size with crisp rims.
        craters = []
        nb = {"fragment": 2, "elongated": 1, "top": 1, "basin": 3}[shape]
        for (lo, hi), count, depth, lip in (((0.42, 0.7), nb, 0.26, 0.22), ((0.1, 0.22), 14, 0.24, 0.16), ((0.03, 0.08), 46, 0.26, 0.15)):
            for _ in range(count):
                c = rng.normal(size=3)
                craters.append((c / np.linalg.norm(c), rng.uniform(lo, hi), depth, lip))
        self.craters = craters
        self.boulders = []
        for _ in range(240):
            c = rng.normal(size=3)
            self.boulders.append((c / np.linalg.norm(c), rng.uniform(0.008, 0.028), rng.uniform(0.006, 0.026)))

    def radius(self, d):
        """How far out the surface is along unit directions d (n, 3)."""
        dl = d @ self.R
        r = 1 / np.sqrt(((dl / self.axes) ** 2).sum(1))
        s = self.seed
        r = r * (1 + 0.16 * fbm(d, 0.8, s, 2) + 0.06 * fbm(d, 2.0, s + 1, 2))
        if self.shape == "top":
            # A spinning top: a ridge round its middle, faces sloping to the poles.
            r = r * (1.2 - 0.55 * np.abs(dl[:, 2]) ** 1.15)
        rmax = np.quantile(r, 0.98)
        for n, k in self.cuts:
            dn = d @ n
            plane = np.where(dn > 1e-3, k * rmax / np.maximum(dn, 1e-3), 1e9)
            soft = 0.015
            r = -soft * np.logaddexp(-r / soft, -plane / soft)
        return r * (1 + 0.012 * fbm(d, 6.0, s + 5, 2))

    def surface_detail(self, d):
        """Craters and boulders: the change in radius (relative), how far into a crater floor, and the boulders."""
        dh = np.zeros(len(d))
        floor = np.zeros(len(d))
        for c, size, depth, lip in self.craters:
            t = np.arccos(np.clip(d @ c, -1, 1)) / size
            bowl = np.where(t < 1, depth * size * np.clip(1 - t * t, 0, 1) ** 1.4, 0.0)
            rim = depth * size * 0.3 * np.exp(-((t - 1.0) / lip) ** 2)
            dh += -bowl + rim
            floor = np.maximum(floor, np.clip(1 - t, 0, 1))
        bump = np.zeros(len(d))
        for c, size, h in self.boulders:
            a = np.arccos(np.clip(d @ c, -1, 1)) / size
            bump += h * np.exp(-a * a * 3)
        return dh + bump, floor, bump


# ---------------------------------------------------------------------------------------------
# One asteroid

def rock_mesh(kind, body, subdiv=6):
    st = KINDS[kind]
    dirs, tris = icosphere(subdiv)
    r = body.radius(dirs)
    dh, floor, bump = body.surface_detail(dirs)
    r = r * (1 + dh)
    pos = dirs * r[:, None]
    # Size: about two and a half across the long way, like the old ones.
    scale = 1.25 / np.abs(pos).max()
    pos *= scale
    nb, starts = neighbours(tris, len(pos))
    # Hollows: where the surface is below its smoothed self (crater floors, the neck of a contact binary, between lumps).
    rr = np.linalg.norm(pos, axis=1)
    cavity = smooth(rr, nb, starts, 12) - rr
    cavity = np.clip(cavity / 0.03, -1, 1)
    s = body.seed
    patches = fbm(dirs, 1.2, s + 21, 3)
    col = st["rock"][None, :] * (1 + 0.04 * fbm(dirs, 5.0, s + 22, 2))[:, None]
    col = col + (st["patch"] - st["rock"])[None, :] * np.clip(0.5 + patches, 0, 1)[:, None] * 0.5
    col *= (1 - 0.5 * np.clip(cavity, 0, 1))[:, None]    # darker in the hollows
    col *= (1 + 0.08 * np.clip(-cavity, 0, 1))[:, None]  # a touch lighter on the crests
    col *= (1 - 0.06 * floor)[:, None]
    return pos, tris, normals(pos, tris), np.clip(col, 0, 1), cavity, scale


def sites(pos, nrm, cavity, rng, n, apart=0.7, avoid=()):
    """[n] places for features: hollows, spread out."""
    order = np.argsort(-cavity + rng.uniform(0, 0.4, len(cavity)))
    out = []
    for i in order:
        p = pos[i] / np.linalg.norm(pos[i])
        if all(np.arccos(np.clip(p @ (q / np.linalg.norm(q)), -1, 1)) > apart for q, _ in out) and \
                all(np.arccos(np.clip(p @ a, -1, 1)) > apart * 0.6 for a in avoid):
            out.append((pos[i], nrm[i]))
            if len(out) == n:
                break
    return out


def crystal(base, axis, radius, length, sides=6):
    """A pointed crystal: a prism with a pyramid tip, its foot at [base] pointing along [axis]."""
    R = rot_to(np.array([0, 0, 1.0]), axis / np.linalg.norm(axis))
    a = np.linspace(0, 2 * np.pi, sides, endpoint=False)
    ring = np.stack([np.cos(a), np.sin(a), np.zeros(sides)], 1) * radius
    tip_h = radius * 2.2
    v = np.concatenate([ring, ring + [0, 0, length], [[0, 0, length + tip_h]]])
    f = []
    for i in range(sides):
        j = (i + 1) % sides
        f += [[i, j, sides + j], [i, sides + j, sides + i], [sides + i, sides + j, 2 * sides]]
    v = v @ R.T + base
    return flat(v, np.array(f))


def cube(centre, size, R):
    c = np.array([[x, y, z] for x in (-1, 1) for y in (-1, 1) for z in (-1, 1)], float) * size / 2
    f = [[0, 1, 3], [0, 3, 2], [4, 6, 7], [4, 7, 5], [0, 4, 5], [0, 5, 1], [2, 3, 7], [2, 7, 6], [0, 2, 6], [0, 6, 4],
         [1, 5, 7], [1, 7, 3]]
    return flat(c @ R.T + centre, np.array(f))


def merge(parts):
    pos = np.concatenate([p for p, _, _ in parts])
    nrm = np.concatenate([n for _, n, _ in parts])
    tris, off = [], 0
    for p, _, t in parts:
        tris.append(t + off)
        off += len(p)
    return pos, nrm, np.concatenate(tris)


def features(kind, pos, nrm, cavity, rng, col, surf):
    """The kind's epic material: (glow parts, dark parts), plus where they are (to keep charges clear)."""
    glow, dark, where = [], [], []
    if kind == "math":
        for p, n in sites(pos, nrm, cavity, rng, 3, apart=0.9):
            where.append(p / np.linalg.norm(p))
            t1 = np.cross(n, [0.3, 0.8, 0.5]); t1 /= np.linalg.norm(t1); t2 = np.cross(n, t1)
            for k in range(rng.integers(6, 10)):
                off = (t1 * rng.normal() + t2 * rng.normal()) * 0.05
                axis = n + (t1 * rng.normal() + t2 * rng.normal()) * 0.45
                L = rng.uniform(0.12, 0.34) * (1.4 if k < 2 else 1.0)
                rad = rng.uniform(0.028, 0.055)
                glow.append(crystal(p + off - n * 0.05, axis, rad, L))
    elif kind == "comp":
        for p, n in sites(pos, nrm, cavity, rng, 3, apart=0.9):
            where.append(p / np.linalg.norm(p))
            t1 = np.cross(n, [0.3, 0.8, 0.5]); t1 /= np.linalg.norm(t1); t2 = np.cross(n, t1)
            frame = np.stack([t1, t2, n], 1)
            for k in range(rng.integers(8, 14)):
                off = (t1 * rng.normal() + t2 * rng.normal()) * 0.07
                size = rng.uniform(0.06, 0.14)
                # Intergrown: most share the cluster's grain, a few are turned (as pyrite cubes grow).
                R = frame if rng.uniform() < 0.6 else frame @ random_rot(rng)
                part = cube(p + off + n * (size * rng.uniform(-0.1, 0.25)), size, R)
                (glow if rng.uniform() < 0.55 else dark).append(part)
    else:  # phys: glowing fissures
        unit = pos / np.linalg.norm(pos, axis=1, keepdims=True)
        crack_pts = []
        for c in range(5):
            d = rng.normal(size=3); d /= np.linalg.norm(d)
            fwd = np.cross(d, rng.normal(size=3)); fwd /= np.linalg.norm(fwd)
            steps = rng.integers(22, 40)
            pts = []
            for s in range(steps):
                pts.append(d.copy())
                turn = rng.normal() * 0.35
                side = np.cross(d, fwd)
                fwd = fwd * math.cos(turn) + side * math.sin(turn)
                d = d + fwd * 0.045
                d /= np.linalg.norm(d)
                fwd = fwd - d * (fwd @ d); fwd /= np.linalg.norm(fwd)
            where.append(pts[len(pts) // 2])
            crack_pts.append(np.array(pts))
        # Lay each crack on the surface as a thin glowing ribbon, widest in the middle.
        for pts in crack_pts:
            # On the true surface (not snapped to the mesh's corners), just proud of it.
            idx = [int(np.argmax(unit @ q)) for q in pts]
            N = nrm[idx]
            P = surf(pts) + N * 0.004
            m = len(P)
            w = 0.042 * np.sin(np.pi * (np.arange(m) + 0.5) / m) ** 0.7 + 0.006
            fwdv = np.gradient(P, axis=0)
            side = np.cross(N, fwdv)
            side /= np.maximum(np.linalg.norm(side, axis=1, keepdims=True), 1e-9)
            v = np.concatenate([P + side * w[:, None], P - side * w[:, None]])
            f = []
            for i in range(m - 1):
                f += [[i, i + 1, m + i + 1], [i, m + i + 1, m + i]]
            glow.append((v, np.concatenate([N, N]), np.array(f)))
            # Scorched round the crack.
            dist = np.min(np.linalg.norm(pos[:, None, :] - P[None, ::2, :], axis=2), axis=1)
            col *= (1 - 0.55 * np.exp(-(dist / 0.07) ** 2))[:, None]
    return glow, dark, where


def charge_spots(pos, nrm, avoid, n=16):
    unit = pos / np.linalg.norm(pos, axis=1, keepdims=True)
    out = []
    k = 0
    while len(out) < n and k < 400:
        y = 1 - 2 * (k + 0.5) / 60
        rr = math.sqrt(max(0, 1 - y * y))
        phi = k * math.pi * (3 - math.sqrt(5))
        d = np.array([math.cos(phi) * rr, y, math.sin(phi) * rr])
        k += 1
        if any(np.arccos(np.clip(d @ a, -1, 1)) < 0.45 for a in avoid):
            continue
        i = int(np.argmax(unit @ d))
        out.append((pos[i] - nrm[i] * 0.01, nrm[i]))
    return out


def material(name, colour, rough, emissive=None, strength=1.0, metal=0.0):
    m = {"name": name, "pbrMetallicRoughness": {"baseColorFactor": [float(c) for c in colour] + [1.0], "metallicFactor": metal,
                                                "roughnessFactor": rough}}
    if emissive is not None:
        m["emissiveFactor"] = [float(c) for c in emissive]
        m["extensions"] = {"KHR_materials_emissive_strength": {"emissiveStrength": strength}}
    return m


def new_glb(name, materials):
    m = Glb.__new__(Glb)
    m.g = {"asset": {"version": "2.0", "generator": "asteroids_np.py"}, "extensionsUsed": ["KHR_materials_emissive_strength"],
           "scene": 0, "scenes": [{"nodes": [0]}], "nodes": [{"name": name, "children": []}], "materials": materials, "meshes": []}
    m.meshes, m.images = [], []
    return m


def add(m, parent, name, prims, translation=(0, 0, 0), rotation=None):
    node = m.add_node(name, parent, translation, rotation)
    if prims:
        m.add_mesh(node, prims, name=name)
    return node


def prim(mat, pos, nrm, tris, col=None):
    attrs = {"POSITION": pos.astype(np.float32), "NORMAL": nrm.astype(np.float32)}
    if col is not None:
        attrs["COLOR_0"] = col.astype(np.float32)
    return Prim(mat, attrs, tris)


def kind_materials(kind):
    st = KINDS[kind]
    glow = st["glow"]
    return [
        material(f"asteroid_{kind}", [1, 1, 1], 0.92),
        material(f"epic_{kind}", glow * 0.7, 0.15 if kind != "phys" else 0.6, glow, st["strength"]),
        material(f"epic_{kind}_dark", glow * 0.18 + 0.05, 0.3, None, metal=0.6),
    ]


def asteroid(kind, variant, out):
    st = KINDS[kind]
    shape = SHAPES[variant % len(SHAPES)]
    body = Body(shape, st["seed"] * 100 + variant * 7 + 1)
    rng = np.random.default_rng(st["seed"] * 31 + variant)
    pos, tris, nrm, col, cavity, scale = rock_mesh(kind, body)

    def surf(d):
        d = np.asarray(d, float)
        d = d / np.linalg.norm(d, axis=1, keepdims=True)
        return d * (body.radius(d) * (1 + body.surface_detail(d)[0]) * scale)[:, None]

    glow, dark, where = features(kind, pos, nrm, cavity, rng, col, surf)
    m = new_glb(f"asteroid_{kind}_{variant}", kind_materials(kind))
    add(m, 0, "rock", [prim(0, pos, nrm, tris, col)])
    if glow:
        add(m, 0, "epic_glow", [prim(1, *merge(glow))])
    if dark:
        add(m, 0, "epic_dark", [prim(2, *merge(dark))])
    for i, (p, n) in enumerate(charge_spots(pos, nrm, where)):
        add(m, 0, f"spot_{i}", None, translation=p, rotation=matrix_quat(rot_to(np.array([0, 1.0, 0]), n)))
    m.save(out)
    # And the same rock in pieces, for when it's blown apart.
    pieces = fracture(kind, variant, body, scale, pos, col, glow, dark, out.replace(f"asteroid_{kind}_", f"asteroid_chunks_{kind}_"))
    return f"{shape}; {pieces}"


def fracture(kind, variant, body, scale, pos, col, glow, dark, out):
    """The rock itself broken into pieces that fit back together, for when it's blown apart. Points are scattered
    through it and each piece is the part of the rock nearest one of them (a Voronoi fracture): a few big chunks from
    the core and many smaller fragments spalled off the surface, as rock breaks. Each piece's outside is the asteroid's
    own surface, craters, colours and all (a step coarser than the whole rock: the pieces only fly for a moment); its
    inside is rough fracture faces of freshly broken rock (material fracture_<kind>, which the game warms with a brief
    glow at the blast). The subject's material breaks with it: each crystal or cube goes with the piece it grows
    from, the fissures split where the pieces part. Each piece hangs under chunk_i, its origin at its own centre of
    mass, placed where it sat in the whole.
    """
    st = KINDS[kind]
    rng = np.random.default_rng(st["seed"] * 77 + variant)

    def surface_r(d):
        return body.radius(d) * (1 + body.surface_detail(d)[0]) * scale

    # The rock a step coarser: its first corners are the same corners, at the same places, with the same colours.
    dirs5, tris5 = icosphere(5)
    P = pos[:len(dirs5)]
    C = col[:len(dirs5)]
    N = normals(P, tris5)
    # Break points: a few far apart (big chunks), then more closer together all through it (smaller ones, chunky
    # rather than thin flakes: no crowding them at the surface).
    seeds = []
    for count, depth, apart in ((5, (0.0, 0.6), 0.62), (13, (0.15, 0.88), 0.36)):
        made, tries = 0, 0
        while made < count and tries < 20000:
            tries += 1
            d = rng.normal(size=3)
            d /= np.linalg.norm(d)
            p = d * surface_r(d[None, :])[0] * rng.uniform(*depth)
            if all(np.linalg.norm(p - q) > apart for q in seeds):
                seeds.append(p)
                made += 1
    seeds = np.array(seeds)

    def fresh(p):
        """Fracture faces: fresh rock, a touch lighter and cooler than the weathered surface, grainy."""
        grain = 1 + 0.12 * fbm(p, 14.0, variant + 40, 2) + 0.1 * fbm(p, 3.0, variant + 41, 2)
        tone = st["rock"] * np.array([0.98, 1.0, 1.06]) * 1.08
        return np.clip(tone[None, :] * grain[:, None], 0, 1)

    def rough(p):
        """How far a fracture face is pushed in or out: broad undulations, sharp steps and fine grit."""
        return 0.06 * fbm(p, 2.6, variant + 50, 3) + 0.045 * (ridged(p, 4.5, variant + 51, 2) - 0.5) + 0.01 * fbm(p, 16.0, variant + 52, 2)

    pieces = voronoi_pieces(P, N, C, tris5, seeds, fresh, rough=rough, spacing=0.065, seed=variant)
    # They must fit back together into the whole rock, each a closed solid (no gaps to see through).
    whole = volume(P, tris5)
    parts = sum(volume(pp, pt) for pp, pt, _ in map(joined, filter(None, pieces)))
    gaps = sum(open_edges(g, pt) for _, pt, g in map(joined, filter(None, pieces)))
    assert abs(parts / whole - 1) < 2e-3 and gaps == 0, f"pieces don't fit: {parts / whole:.6f} of the rock, {gaps} open edges"

    # The subject's material, shared out: whole crystals and cubes by where they sit, fissures triangle by triangle.
    def nearest(x):
        return np.argmin(((x[:, None, :] - seeds[None, :, :]) ** 2).sum(2), axis=1)

    def share(parts):
        by = {}
        for v, nv, f in parts:
            if kind == "phys":
                owner = nearest(v[f].mean(1))
                for i in np.unique(owner):
                    by.setdefault(i, []).append((v, nv, f[owner == i]))
            else:
                by.setdefault(int(nearest(v.mean(0)[None, :])[0]), []).append((v, nv, f))
        return by

    glow_by, dark_by = share(glow), share(dark)
    mats = kind_materials(kind) + [material(f"fracture_{kind}", [1, 1, 1], 0.95, np.array([1.0, 0.3, 0.05]), 3.0)]
    m = new_glb(f"asteroid_chunks_{kind}_{variant}", mats)
    made = 0
    for i, piece in enumerate(pieces):
        if piece is None:
            continue
        (op, on, oc, ot, _), (fp, fn, fc, ft, _) = piece
        allp, allt, _ = joined(piece)
        # Its centre of mass (the solid's, not the corners'), for it to tumble about.
        a, b, c = allp[allt[:, 0]], allp[allt[:, 1]], allp[allt[:, 2]]
        vol = np.einsum("ij,ij->i", a, np.cross(b, c)) / 6
        centre = ((a + b + c) / 4 * vol[:, None]).sum(0) / vol.sum()
        node = m.add_node(f"chunk_{made}", 0, centre)
        prims = [prim(0, op - centre, on, ot, oc)] if len(ot) else []
        if len(ft):
            prims.append(prim(3, fp - centre, fn, ft, fc))
        m.add_mesh(node, prims, name=f"piece{made}")
        for name, by, mat in (("glint", glow_by, 1), ("dark", dark_by, 2)):
            if i in by:
                v, nv, f = merge([(v - centre, nv, f) for v, nv, f in by[i]])
                used = np.unique(f)
                remap = np.full(len(v), -1)
                remap[used] = np.arange(len(used))
                add(m, node, f"{name}{made}", [prim(mat, v[used], nv[used], remap[f])])
        made += 1
    m.save(out)
    return f"{made} pieces, closed, {100 * parts / whole:.3f}% of the rock"


if __name__ == "__main__":
    folder = sys.argv[1]
    only = set(sys.argv[2].split(",")) if len(sys.argv) > 2 else None   # e.g. math_0,phys_1 (default: all)
    for kind in KINDS:
        for v in range(VARIANTS):
            if only and f"{kind}_{v}" not in only:
                continue
            shape = asteroid(kind, v, os.path.join(folder, f"asteroid_{kind}_{v}.glb"))
            print(f"asteroid_{kind}_{v}: {shape}")
