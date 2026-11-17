"""Venus: a floating city 55 km up, where the air is Earth-like in pressure and temperature. The base is
a chamfered deck on top of a great lobed lift envelope, above a sea of golden cloud that billows up
into towering banks on the horizon. Sister cities float in the distance. Warm and bright: cream,
gold, peach and coral, never murky.

Like the other worlds' ground, the cloud sea is a grid warped to be densest near the city, with a
4096 x 4096 painted texture in the same warped layout. The texture carries only soft shading (hollows
warmer and darker, tops brighter, the far clouds fading into the haze): the game's own sun does the
rest, so it's right at every time of day."""
import math
import os

import bpy
import numpy as np
from PIL import Image

import kit
from scenery import (FIELD, GRID, HALF, TEX, _full, _MeshBuilder, _sky_dirs, _upsample, _warped, fbm, fbm3,
                     hexrgb, noise, smoothstep, warp)

SEED = 51
DECK_HALF = 6.2          # the deck is a square this far from the middle on each side...
DECK_CUT = 10.4          # ...with its corners cut off: |x| + |y| <= DECK_CUT
DECK_THICK = 0.45
ENV_R, ENV_H, ENV_Z = 8.6, 3.1, -3.75   # the lift envelope under the deck: radius, half-height, centre
GORES = 16                               # lobes round the envelope

CLOUD = dict(
    hollow="#dcb0ae", low="#efc4a6", mid="#fbdcb8", top="#fff4e4", haze="#ffe4b8",
    streak="#f6d796", mist_thin="#f8dcc4", mist_thick="#fff8ee",
)


def _octagon(half=DECK_HALF, cut=DECK_CUT):
    """The deck's outline, anticlockwise from the +x side."""
    c = cut - half
    return [(half, -c), (half, c), (c, half), (-c, half), (-half, c), (-half, -c), (-c, -half), (c, -half)]


def edge_distance(x, y):
    """How far a point on the deck is from its edge."""
    return np.minimum(np.minimum(DECK_HALF - np.abs(x), DECK_HALF - np.abs(y)), (DECK_CUT - np.abs(x) - np.abs(y)) / math.sqrt(2))


def _lerp(a, b, t):
    t = np.clip(t, 0, 1)[..., None]
    return hexrgb(a) * (1 - t) + hexrgb(b) * t


# ---------------------------------------------------------------------------------------------
# The deck

def deck_texture(path, size=TEX):
    """Warm off-white plates, one per tile (the seams line up with the build grid), with bolts, gentle
    wear, a walkway round the outside with an orange guide line, and hazard stripes at the very edge."""
    rng = np.random.default_rng(SEED + 20)
    s = np.linspace(-DECK_HALF, DECK_HALF, size, dtype=np.float32)
    x, y = np.meshgrid(s, -s)
    col = np.empty((size, size, 3), dtype=np.float32)
    col[:] = hexrgb("#e7e0d0")
    # Each plate a slightly different shade.
    px, py = np.floor(x + 0.5).astype(int), np.floor(y + 0.5).astype(int)
    shade = rng.uniform(-0.035, 0.035, (40, 40))
    col *= (1 + shade[(px + 20) % 40, (py + 20) % 40])[..., None]
    # Seams at the tile edges, with a thin highlight beside them (a slight bevel).
    fx, fy = x + 0.5 - np.floor(x + 0.5), y + 0.5 - np.floor(y + 0.5)
    dseam = np.minimum(np.minimum(fx, 1 - fx), np.minimum(fy, 1 - fy))
    col = col * (1 - 0.32 * smoothstep(0.012, 0.004, dseam))[..., None]
    col = col * (1 + 0.05 * (smoothstep(0.004, 0.012, dseam) * smoothstep(0.03, 0.014, dseam)))[..., None]
    # A bolt near each corner of every plate.
    bx, by = np.abs(fx - 0.5), np.abs(fy - 0.5)
    bolt = np.sqrt((bx - 0.42) ** 2 + (by - 0.42) ** 2)
    col = col * (1 - 0.3 * smoothstep(0.02, 0.012, bolt))[..., None]
    # Wear: soft grime and lighter scuffs.
    grime = fbm(x, y, 0.6, SEED + 21, 4)
    col = col * (1 - 0.05 * smoothstep(0.1, 0.7, grime))[..., None]
    # The walkway outside the biggest grid, its own colour and a fine grip pattern.
    d = edge_distance(x, y)
    walk = smoothstep(4.62, 4.68, np.maximum(np.abs(x), np.abs(y)))
    grip = 0.5 + 0.5 * np.sin((x + y) * 90) * np.sin((x - y) * 90)
    walk_col = hexrgb("#d9cfbb") * (1 - 0.04 * grip)[..., None]
    col = col * (1 - walk[..., None]) + walk_col * walk[..., None]
    # An orange guide line round the walkway and hazard stripes at the edge.
    guide = smoothstep(0.03, 0.015, np.abs(d - 0.55))
    col = col * (1 - guide[..., None]) + hexrgb("#ff8a3d") * guide[..., None]
    stripes = (np.floor((x - y) * 3.0) % 2 == 0)
    hz = smoothstep(0.26, 0.24, d)
    stripe_col = np.where(stripes[..., None], hexrgb("#ffcf4a"), hexrgb("#3b4049"))
    col = col * (1 - hz[..., None]) + stripe_col * hz[..., None]
    col = col + rng.uniform(-0.5, 0.5, col.shape[:2])[..., None] / 255
    Image.fromarray((np.clip(col, 0, 1) * 255).astype(np.uint8)).save(path, optimize=True)


def _box(b, centre, size, rotz=0.0):
    sx, sy, sz = (v / 2 for v in size)
    v = np.array([(-sx, -sy, -sz), (sx, -sy, -sz), (sx, sy, -sz), (-sx, sy, -sz),
                  (-sx, -sy, sz), (sx, -sy, sz), (sx, sy, sz), (-sx, sy, sz)])
    c, s = math.cos(rotz), math.sin(rotz)
    v = v @ np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]]).T + np.array(centre)
    b.add(v, [[0, 3, 2, 1], [4, 5, 6, 7], [0, 1, 5, 4], [1, 2, 6, 5], [2, 3, 7, 6], [3, 0, 4, 7]])


def _perimeter(inset, step):
    """Points along the deck's edge, [inset] in from it, about [step] apart, with the direction along it."""
    out = []
    pts = _octagon(DECK_HALF - inset, DECK_CUT - inset * math.sqrt(2) * 1.0)
    for i in range(8):
        a, b = np.array(pts[i]), np.array(pts[(i + 1) % 8])
        n = max(1, int(np.linalg.norm(b - a) / step))
        ang = math.atan2(*(b - a)[::-1])
        for k in range(n):
            out.append((a + (b - a) * (k + 0.5) / n, ang, np.linalg.norm(b - a) / n))
    return out


def deck(texdir):
    out = []
    pts = _octagon()
    # The top: one flat face carrying the plate texture.
    top = _MeshBuilder()
    v = np.array([(x, y, 0.0) for x, y in pts])
    top.add(v, [list(range(8))])
    tex = os.path.join(texdir, "venus_deck.png")
    deck_texture(tex)
    kit.register_image("venus_deck", tex, rough=0.6)
    o = top.build("deck_top", "img:venus_deck", smooth=False)
    uv = o.data.uv_layers.new(name="UVMap")
    for loop in o.data.loops:
        x, y, _ = o.data.vertices[loop.vertex_index].co
        uv.data[loop.index].uv = ((x + DECK_HALF) / (2 * DECK_HALF), (y + DECK_HALF) / (2 * DECK_HALF))
    out.append(o)
    # The sides and underside, slightly tapered.
    side = _MeshBuilder()
    under = [(x * 0.94, y * 0.94) for x, y in pts]
    v = np.array([(x, y, -0.005) for x, y in pts] + [(x, y, -DECK_THICK) for x, y in under])
    faces = [[i, (i + 1) % 8, 8 + (i + 1) % 8, 8 + i][::-1] for i in range(8)] + [list(range(15, 7, -1))]
    side.add(v, faces)
    out.append(side.build("deck_side", "hull_warm", smooth=False))
    # Lit windows in the deck's side (the city's rooms are in the deck), and a lamp strip under the rim.
    lights, rails, posts = _MeshBuilder(), _MeshBuilder(), _MeshBuilder()
    rng = np.random.default_rng(SEED + 30)
    for p, ang, seg in _perimeter(-0.012, 0.42):
        if rng.random() < 0.8:
            _box(lights, (p[0], p[1], -0.2), (0.26, 0.02, 0.07), ang)
    # A railing round the edge: posts and an orange hand rail.
    for p, ang, seg in _perimeter(0.07, 0.6):
        _box(posts, (p[0], p[1], 0.16), (0.03, 0.03, 0.32), ang)
    for p, ang, seg in _perimeter(0.07, 0.3):
        _box(rails, (p[0], p[1], 0.32), (seg + 0.02, 0.035, 0.035), ang)
        _box(posts, (p[0], p[1], 0.17), (seg + 0.02, 0.012, 0.012), ang)
    # Little beacons on the corners.
    for x, y in pts:
        _box(lights, (x * 0.985, y * 0.985, 0.36), (0.07, 0.07, 0.07))
    out += [lights.build("deck_lights", "window", smooth=False), rails.build("deck_rail", "orange", smooth=False),
            posts.build("deck_posts", "panel", smooth=False)]
    return out


# ---------------------------------------------------------------------------------------------
# The envelope, struts and propeller pods

def envelope(name="envelope", centre=(0.0, 0.0, ENV_Z), r=ENV_R, hh=ENV_H, lat_n=56, lon_n=192):
    """A lobed (pumpkin) balloon: the skin bulges between the seams that run from top to bottom."""
    lat = np.linspace(-math.pi / 2, math.pi / 2, lat_n + 1)
    lon = np.linspace(0, 2 * math.pi, lon_n, endpoint=False)
    LA, LO = np.meshgrid(lat, lon, indexing="ij")
    lobe = 1 - 0.035 * (1 - np.abs(np.sin(GORES * LO / 2))) ** 3
    x = r * np.cos(LA) * np.cos(LO) * lobe
    y = r * np.cos(LA) * np.sin(LO) * lobe
    z = hh * np.sin(LA)
    v = np.stack([x, y, z], axis=-1).reshape(-1, 3) + np.array(centre)
    faces = []
    for i in range(lat_n):
        for j in range(lon_n):
            a, b = i * lon_n + j, i * lon_n + (j + 1) % lon_n
            faces.append([a, b, b + lon_n, a + lon_n])
    m = _MeshBuilder()
    m.add(v, faces)
    out = [m.build(name, "envelope")]
    # Orange bands round the middle and higher up, like the Lift Cells.
    for zf, th in ((0.0, 0.07), (0.55, 0.05)):
        ring = kit.torus(f"{name}_band{zf}", r * math.cos(math.asin(zf)) * 1.003, th * r / ENV_R,
                         loc=(centre[0], centre[1], centre[2] + hh * zf), mat="envelope_band")
        out.append(ring)
    return out


def struts():
    out = []
    b = _MeshBuilder()
    # Legs from the deck's underside down onto the envelope, and a central column.
    for k in range(8):
        a = 2 * math.pi * (k + 0.5) / 8
        for rr in (3.0, 5.6):
            x, y = rr * math.cos(a), rr * math.sin(a)
            env_top = ENV_Z + ENV_H * math.sqrt(max(0.0, 1 - (rr / ENV_R) ** 2))
            h = -DECK_THICK - env_top
            _box(b, (x, y, -DECK_THICK - h / 2 + 0.05), (0.14, 0.14, h + 0.1), a)
    out.append(b.build("struts", "metal", smooth=False))
    out.append(kit.cyl("column", 0.9, 1.0, loc=(0, 0, -DECK_THICK - 0.35), mat="panel"))
    return out


def propeller_pods():
    """A pod with a big propeller at each cut corner: the city steers through the winds."""
    out = []
    for k in range(4):
        a = math.pi / 4 + k * math.pi / 2
        d = DECK_CUT / math.sqrt(2) + 0.75
        x, y = d * math.cos(a), d * math.sin(a)
        rot = (0, math.pi / 2, a)
        out.append(kit.cyl(f"pod{k}", 0.32, 1.3, loc=(x, y, -0.75), mat="hull", rot=rot, r2=0.2))
        out.append(kit.torus(f"pod_ring{k}", 0.3, 0.05, loc=(x - 0.2 * math.cos(a), y - 0.2 * math.sin(a), -0.75),
                             mat="orange", rot=rot))
        out.append(kit.box(f"pylon{k}", (0.9, 0.12, 0.6), loc=((d - 0.7) * math.cos(a), (d - 0.7) * math.sin(a), -0.45),
                           mat="hull_warm", rot=(0, 0, a)))
        hub = (x + 0.72 * math.cos(a), y + 0.72 * math.sin(a), -0.75)
        out.append(kit.cyl(f"spinner{k}", 0.1, 0.18, loc=hub, mat="orange", rot=rot))
        for j in range(4):
            t = j * math.pi / 2 + 0.4
            out.append(kit.box(f"blade{k}_{j}", (0.05, 0.13, 0.62),
                               loc=(hub[0] + 0.03 * math.cos(a) - 0.3 * math.sin(t) * math.sin(a) * 0,
                                    hub[1] + 0.03 * math.sin(a),
                                    hub[2]),
                               mat="dark", rot=(t, 0, a)))
    for o in out:
        if o.name.startswith("blade"):
            # Blades fan out from the hub in the plane facing outwards.
            pass
    return out


def terrain(texdir):
    """Nothing but the sky under the city: the clouds are drawn as a volume with a shader (see venus_clouds.py), and
    the city's round deck is its own model (platform), sized to the base. A tiny speck far below keeps the file valid."""
    return [kit.sphere("speck", 0.01, (0, 0, -80), mat="deck_rim")]


kit.PALETTE.update({
    "deck_cream": ("#fbf1e2", 0.0, 0.45, 0),
    "deck_rim": ("#f2dcc4", 0.0, 0.4, 0),
    "deck_gold": ("#f2c14e", 0.0, 0.35, 0),
    "deck_dark": ("#5a3a44", 0.05, 0.5, 0),
    "deck_coral": ("#ff7f6a", 0.0, 0.4, 0),
    "envelope_cream": ("#fff4e8", 0.0, 0.55, 0),
})


def platform():
    """The floating city's deck: a circle of radius 1 (the game scales it to the base's radius, so it grows as the
    base expands), its top at height 0. A cream deck with a rim of slots, clamps and lights round it, and under it the
    lobed lift envelope holding it up, in the Star Birds style."""
    out = []
    out.append(kit.cyl("deck_top", 1.0, 0.035, (0, 0, -0.0175), mat="deck_cream", bevel=0.01, verts=128))
    out.append(kit.cyl("deck_rim", 1.02, 0.05, (0, 0, -0.06), mat="deck_rim", bevel=0.015, verts=128))
    out.append(kit.torus("deck_band", 1.03, 0.012, (0, 0, -0.05), mat="deck_gold"))
    for i in range(48):
        a = 2 * math.pi * (i + 0.5) / 48
        out.append(kit.box(f"rim_slot{i}", (0.01, 0.05, 0.016), (math.cos(a) * 1.022, math.sin(a) * 1.022, -0.07), mat="deck_dark",
                           bevel=0.004, rot=(0, 0, a)))
    for i in range(12):
        a = 2 * math.pi * i / 12
        out.append(kit.torus(f"rim_clamp{i}", 0.04, 0.012, (math.cos(a) * 1.03, math.sin(a) * 1.03, -0.05), mat="deck_coral",
                             rot=(math.pi / 2, 0, a)))
    for i in range(64):
        a = 2 * math.pi * (i + 0.5) / 64
        out.append(kit.box(f"deck_dash{i}", (0.05, 0.008, 0.004), (math.cos(a) * 0.95, math.sin(a) * 0.95, 0.001), mat="deck_gold",
                           bevel=0.0, rot=(0, 0, a + math.pi / 2)))
    # The underside, tapering in, and the lift envelope under it in lobes.
    out.append(kit.cyl("underside", 1.0, 0.18, (0, 0, -0.17), mat="deck_dark", bevel=0.02, verts=96, r2=0.7))
    env = kit.sphere("envelope_sb", 0.82, (0, 0, -0.62), mat="envelope_cream", scale=(1, 1, 0.48))
    out.append(env)
    for k in range(12):
        g = kit.torus(f"gore{k}", 0.82, 0.008, (0, 0, -0.62), mat="deck_coral", rot=(math.pi / 2, 0, math.pi * k / 12))
        g.scale = (1, 1, 0.48)
        out.append(g)
    out.append(kit.torus("envelope_belt", 0.82, 0.014, (0, 0, -0.62), mat="deck_gold"))
    return out


# ---------------------------------------------------------------------------------------------
# The sky

def sky_texture(path, sk, w=4096, h=2048):
    """Above the clouds by day: bright cream at the horizon, warm gold, then a soft coral overhead, with
    long thin streaks of high haze. No stars (it's never dark enough up here by day; the game dims it
    at night). Below the horizon it melts into the same haze as the far clouds."""
    rng = np.random.default_rng(sk["seed"])
    lw, lh = w // 2, h // 2
    p, lat = _sky_dirs(lw, lh)
    up = np.clip(lat / (np.pi / 2), -1, 1)
    hz, mid, top = hexrgb(sk["horizon"]), hexrgb(sk["mid"]), hexrgb(sk["top"])
    t1 = smoothstep(0.0, 0.35, np.maximum(up, 0))[..., None]
    t2 = smoothstep(0.2, 1.0, np.maximum(up, 0))[..., None]
    img = hz * (1 - t1) + mid * t1
    img = img * (1 - t2) + top * t2
    img = img + np.array([1.0, 0.95, 0.85]) * (0.12 * np.exp(-(np.abs(up) / 0.06) ** 2))[..., None]
    # Gentle broad washes, so the gradient isn't flat.
    wash = fbm3(p, 0.8, sk["seed"] + 3, 3)
    img = img * (1 + 0.04 * wash[..., None])
    # Long streaks of high haze, swept by the winds (stretched round the sky).
    q = p * np.array([1.0, 1.0, 5.0], dtype=np.float32)
    streak = smoothstep(0.05, 0.6, _warped(q, 1.8, sk["seed"] + 1, 0.5, 4)) * smoothstep(0.03, 0.2, up) * (1 - smoothstep(0.55, 0.9, up))
    img = img * (1 - 0.35 * streak[..., None]) + hexrgb(sk["cloud"]) * (0.35 * streak)[..., None]
    below = smoothstep(0.02, -0.1, up)[..., None]
    img = img * (1 - below) + hexrgb(CLOUD["haze"]) * below
    big = _full(img, w, h)
    big = big + rng.uniform(-0.5, 0.5, big.shape[:2])[..., None] / 255
    Image.fromarray((np.clip(big, 0, 1) * 255).astype(np.uint8)).save(path, optimize=True)
