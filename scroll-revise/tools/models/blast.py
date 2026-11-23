"""Write blast_<kind>.glb: the explosion when a mined asteroid is blown apart (AsteroidRenderer's Blast moves it all).

    flash         the white-hot pop at the instant of the bang (a soft glow, gone in a quarter of a second)
    fire_0..5     soft, ragged balls of fire (flat sprites facing the camera, like the Sun's halo): the fireball
    smoke_0..7    dust and smoke puffs in the rock's colour, billowing out and thinning away
    ring          the shock ring, in the subject's colour, racing out across the view
    spark_0..39   white-hot streaks flung out (spark_glow_* in the subject's colour)
    bit_0..47     small broken rocks and grit flying out with the big pieces

Each sprite has its own material so the game can fade and recolour it on its own; the sprites lie in the XY plane,
facing +Z (towards the camera, which looks straight down -Z at the rock).

    python3 tools/models/blast.py app/src/main/assets/game/models
"""
import io
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(__file__))
from asteroids_np import KINDS, fbm, flat, icosphere, new_glb, prim  # noqa: E402
from glbedit import Prim  # noqa: E402

FIRES, SMOKES, SPARKS, GLOW_SPARKS, BITS = 6, 8, 28, 12, 48


def _png(rgba):
    buf = io.BytesIO()
    Image.fromarray((np.clip(rgba, 0, 1) * 255).astype(np.uint8), "RGBA").save(buf, "PNG", optimize=True)
    return buf.getvalue()


def _field(size, seed):
    """Pixel coordinates (-1 to 1), radius, and points to sample noise at: turned and moved off the noise's grid, so
    no square cells or mirrored patterns show."""
    y, x = np.mgrid[0:size, 0:size].astype(np.float64)
    c = (size - 1) / 2
    u, v = (x - c) / c, (y - c) / c
    a = 0.61 + seed
    pu, pv = u * np.cos(a) - v * np.sin(a), u * np.sin(a) + v * np.cos(a)
    p = np.stack([pu + 13.37 + seed * 3.1, pv + 7.21, pu * 0.31 - pv * 0.47 + seed * 1.7], -1).reshape(-1, 3)
    return u, v, np.hypot(u, v), p


def _soft(img, px):
    """Blurred a little (as smoke is), each channel."""
    from PIL import ImageFilter
    chans = [Image.fromarray((np.clip(img[..., i], 0, 1) * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(px))
             for i in range(img.shape[-1])]
    return np.dstack([np.asarray(c, np.float64) / 255 for c in chans])


def puff_texture(size=128, seed=1):
    """A soft, ragged ball: dense in the middle, wispy and uneven at the edge (fire and smoke)."""
    u, v, r, p = _field(size, seed)
    lumps = fbm(p, 1.4, seed, 4).reshape(size, size)
    fine = fbm(p, 3.6, seed + 5, 4).reshape(size, size)
    edge = 0.74 + 0.4 * lumps
    a = np.clip(1 - r / np.maximum(edge, 0.25), 0, 1) ** 1.2 * np.clip(0.75 + 0.9 * fine, 0, 1)
    a *= np.clip((1 - r) * 5, 0, 1)
    # Lit a little from the upper left (a billow's rounded side), darker in its folds.
    shade = np.clip(0.8 + 0.35 * fine - 0.12 * (u - v) * (1 - r), 0.45, 1)
    return _png(_soft(np.dstack([shade, shade, shade, a]), size / 110))


def glow_texture(size=128):
    """A smooth round glow, brightest in the middle (the flash)."""
    u, v, r, _ = _field(size, 0)
    a = np.clip(np.exp(-r * r * 16) + 0.12 * np.exp(-r * 5) - 0.004, 0, 1) * np.clip((1 - r) * 4, 0, 1)
    return _png(np.dstack([np.ones_like(r), np.ones_like(r), np.ones_like(r), a]))


def ring_texture(size=256, seed=3):
    """A thin, bright, slightly broken ring with a faint haze inside it."""
    u, v, r, p = _field(size, seed)
    ang = np.arctan2(v, u)
    breakup = fbm(np.stack([np.cos(ang) * 3, np.sin(ang) * 3, r * 2], -1).reshape(-1, 3), 1.5, seed, 3).reshape(size, size)
    band = np.exp(-((r - 0.8) / (0.05 + 0.02 * breakup)) ** 2) * np.clip(0.7 + 0.8 * breakup, 0.15, 1)
    haze = 0.22 * np.exp(-((r - 0.62) / 0.2) ** 2)
    a = np.clip(band + haze, 0, 1) * np.clip((1 - r) * 8, 0, 1)
    return _png(np.dstack([np.ones_like(r), np.ones_like(r), np.ones_like(r), a]))


def quad():
    pos = np.array([[-0.5, -0.5, 0], [0.5, -0.5, 0], [0.5, 0.5, 0], [-0.5, 0.5, 0]], float)
    nrm = np.tile([0, 0, 1.0], (4, 1))
    uv = np.array([[0, 1], [1, 1], [1, 0], [0, 0]], float)
    return pos, nrm, uv, np.array([[0, 1, 2], [0, 2, 3]])


def streak():
    """A thin spindle along +Y from 0 to 1: a spark's streak (the game stretches it with its speed)."""
    k = 6
    a = np.linspace(0, 2 * np.pi, k, endpoint=False)
    ring = np.stack([np.cos(a) * 0.5, np.full(k, 0.25), np.sin(a) * 0.5], 1)
    v = np.concatenate([ring, [[0, 0, 0], [0, 1.0, 0]]])
    f = []
    for i in range(k):
        j = (i + 1) % k
        f += [[k, j, i], [k + 1, i, j]]
    return flat(v, np.array(f))


def rock_bit(rng):
    """A small broken rock: lumpy, angular, about 1 across."""
    d, t = icosphere(1)
    r = rng.uniform(0.7, 1.15, len(d)) * (1 + 0.25 * fbm(d * 1.3, 2.0, int(rng.integers(1000)), 2))
    v = d * r[:, None] * np.array([1.0, rng.uniform(0.6, 0.9), rng.uniform(0.45, 0.75)]) * 0.5
    return flat(v, t)


def material(name, colour, alpha, emissive, strength, tex=None, blend=True, rough=1.0):
    m = {"name": name, "doubleSided": True,
         "pbrMetallicRoughness": {"baseColorFactor": [float(c) for c in colour] + [float(alpha)], "metallicFactor": 0.0,
                                  "roughnessFactor": rough}}
    if blend:
        m["alphaMode"] = "BLEND"
    if tex is not None:
        m["pbrMetallicRoughness"]["baseColorTexture"] = {"index": tex}
        m["emissiveTexture"] = {"index": tex}
    if emissive is not None:
        m["emissiveFactor"] = [float(c) for c in emissive]
        m["extensions"] = {"KHR_materials_emissive_strength": {"emissiveStrength": float(strength)}}
    return m


def blast(kind, out):
    st = KINDS[kind]
    glow = st["glow"]
    dust = np.clip(st["rock"] * 4.0 + np.array([0.05, 0.04, 0.03]), 0, 1)   # fine rock dust, lit by the Sun: pale
    rng = np.random.default_rng(st["seed"] * 5 + 1)
    mats = []
    mats.append(material("flash", [1, 0.97, 0.9], 1.0, [1, 0.95, 0.85], 30, tex=3))
    for k in range(FIRES):
        mats.append(material(f"fire_{k}", [1, 0.9, 0.7], 0.95, [1, 0.8, 0.5], 24, tex=0))
    for k in range(SMOKES):
        mats.append(material(f"smoke_{k}", dust, 0.5, dust * 0.4, 1.0, tex=1))
    mats.append(material("ring", glow, 0.8, glow, 16, tex=2))
    mats.append(material("spark_hot", [1, 0.85, 0.6], 1.0, [1, 0.75, 0.4], 40))
    mats.append(material("spark_glow", glow, 1.0, glow, 30))
    mats.append(material("bits", [1, 1, 1], 1.0, None, 0, blend=False, rough=0.95))
    m = new_glb(f"blast_{kind}", mats)
    m.g["textures"] = [{"sampler": 0, "source": i} for i in range(4)]
    m.g["samplers"] = [{"magFilter": 9729, "minFilter": 9987, "wrapS": 33071, "wrapT": 33071}]
    m.g["images"] = [{"mimeType": "image/png", "name": n} for n in ("fire", "smoke", "ring", "glow")]
    m.images = [puff_texture(128, 1), puff_texture(128, 7), ring_texture(256, 3), glow_texture()]

    def sprite(name, mat):
        p, n, uv, t = quad()
        node = m.add_node(name, 0)
        m.add_mesh(node, [Prim(mat, {"POSITION": p.astype(np.float32), "NORMAL": n.astype(np.float32),
                                     "TEXCOORD_0": uv.astype(np.float32)}, t)], name=name)

    sprite("flash", 0)
    for k in range(FIRES):
        sprite(f"fire_{k}", 1 + k)
    for k in range(SMOKES):
        sprite(f"smoke_{k}", 1 + FIRES + k)
    sprite("ring", 1 + FIRES + SMOKES)
    def shared(name, mesh):
        """Another node showing a mesh already made (the same shape, many times over)."""
        node = m.add_node(name, 0)
        m.g["nodes"][node]["mesh"] = mesh

    sp, sn, stt = streak()
    first = {}
    for k in range(SPARKS + GLOW_SPARKS):
        hot = k < SPARKS
        name = f"spark_{k}" if hot else f"spark_glow_{k - SPARKS}"
        if hot in first:
            shared(name, first[hot])
        else:
            node = m.add_node(name, 0)
            m.add_mesh(node, [prim(1 + FIRES + SMOKES + (1 if hot else 2), sp, sn, stt)], name=name)
            first[hot] = m.g["nodes"][node]["mesh"]
    shapes = []
    for k in range(BITS):
        if len(shapes) < 8:
            bp, bn, bt = rock_bit(rng)
            tone = st["rock"] * rng.uniform(0.75, 1.25) * (1 + 0.08 * rng.normal(size=3))
            col = np.repeat(np.clip(tone[None, :] * rng.uniform(0.85, 1.15, (len(bt), 1)), 0, 1), 3, axis=0)
            node = m.add_node(f"bit_{k}", 0)
            m.add_mesh(node, [prim(1 + FIRES + SMOKES + 3, bp, bn, bt, col)], name=f"bit_{k}")
            shapes.append(m.g["nodes"][node]["mesh"])
        else:
            shared(f"bit_{k}", shapes[k % len(shapes)])
    m.save(out)


if __name__ == "__main__":
    folder = sys.argv[1]
    for kind in KINDS:
        path = os.path.join(folder, f"blast_{kind}.glb")
        blast(kind, path)
        print(path, os.path.getsize(path))
