"""The scenery around the moon base: the ground, the starry sky, Earth hanging over the horizon, the
sun, and the markers drawn on grid tiles. Textures are generated here (or taken from NASA maps)."""
import math
import os
import random

import bpy
import numpy as np
from PIL import Image, ImageEnhance, ImageFilter

import kit

HALF = 40.0        # the ground runs from -40 to 40 in x and y (far enough that its edge is hidden)
BUILD = 4.6        # flat, smooth area for the base: the biggest grid (9 x 9) plus a margin
GRID_RES = 220


def _smoothstep(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


def terrain_height(x, y, rng):
    """Gentle rolling ground with craters; flat where the base goes. One side drops towards the dark
    floor of Shackleton crater, where the ice is."""
    h = 0.12 * np.sin(x * 0.35 + 1.3) * np.cos(y * 0.28 - 0.4) + 0.06 * np.sin(x * 0.9 + y * 0.7)
    # The crater edge: the ground falls away towards -x.
    h += -3.5 * _smoothstep(-8.0, -20.0, x)
    # Far hills, so the horizon isn't flat.
    h += 1.6 * _smoothstep(18, 38, np.sqrt(x * x + y * y)) * (0.6 + 0.4 * np.sin(np.arctan2(y, x) * 5 + 0.7))
    craters = [(-9.5, 6.0, 2.2), (8.5, 8.5, 1.8), (9.0, -7.5, 2.6), (-6.5, -9.5, 1.5), (11.0, 1.5, 1.2),
               (2.5, 10.5, 1.4), (-2.5, -11.0, 1.8), (6.5, -11.5, 1.0), (18, 14, 4.5), (-16, -22, 5.0), (24, -18, 3.5),
               (-26, 12, 4.0), (5, 26, 3.2)]
    for _ in range(60):
        cx, cy = rng.uniform(-HALF, HALF, 2)
        if max(abs(cx), abs(cy)) > BUILD + 1.5:
            craters.append((cx, cy, rng.uniform(0.3, 0.8)))
    for cx, cy, r in craters:
        d = np.sqrt((x - cx) ** 2 + (y - cy) ** 2) / r
        bowl = -0.35 * r * np.clip(1 - d * d, 0, 1)
        rim = 0.12 * r * np.exp(-((d - 1.0) ** 2) / 0.04)
        h += bowl + rim
    # Flatten the build area (with a soft edge) to a level plain at height 0.
    flat = _smoothstep(BUILD + 1.8, BUILD, np.maximum(abs(x), abs(y)))
    return h * (1 - flat), craters


def terrain_texture(path, size, rng, craters):
    xs = np.linspace(-HALF, HALF, size)
    x, y = np.meshgrid(xs, -xs)
    base = np.full((size, size), 0.47)
    # Soft mottling at a few scales.
    for scale, amp in ((0.45, 0.06), (1.3, 0.05), (3.1, 0.04), (7.7, 0.025)):
        base += amp * np.sin(x * scale + rng.uniform(0, 6)) * np.sin(y * scale * 0.83 + rng.uniform(0, 6))
    noise = rng.normal(0, 0.035, (size, size))
    base += noise
    for cx, cy, r in craters:
        d = np.sqrt((x - cx) ** 2 + (y - cy) ** 2) / r
        base -= 0.16 * np.clip(1 - d * d, 0, 1)            # darker crater floors
        base += 0.13 * np.exp(-((d - 1.05) ** 2) / 0.03)  # bright rims
        base += 0.05 * np.exp(-((d - 1.6) ** 2) / 0.25)   # a lighter apron of ejecta
    base -= 0.25 * _smoothstep(-8.0, -20.0, x)           # the shadowed crater floor
    # The build area is slightly smoother and warmer (it's been levelled).
    flat = _smoothstep(BUILD + 1.2, BUILD - 0.2, np.maximum(abs(x), abs(y)))
    base = base * (1 - 0.6 * flat) + 0.6 * 0.42 * flat
    # Slightly warm in the light, slightly cool in the hollows.
    rgb = np.stack([base * 1.02, base * 0.99, base * (0.93 + 0.12 * (0.47 - base))], axis=-1)
    img = Image.fromarray((np.clip(rgb, 0, 1) * 255).astype(np.uint8))
    img.filter(ImageFilter.GaussianBlur(0.6)).save(path)


def terrain(texdir, seed=7):
    rng = np.random.default_rng(seed)
    bpy.ops.mesh.primitive_grid_add(x_subdivisions=GRID_RES, y_subdivisions=GRID_RES, size=HALF * 2)
    obj = bpy.context.active_object
    obj.name = "terrain"
    co = np.array([v.co[:] for v in obj.data.vertices])
    h, craters = terrain_height(co[:, 0], co[:, 1], rng)
    for v, z in zip(obj.data.vertices, h):
        v.co.z = z
    # Top-down UVs.
    uv = obj.data.uv_layers.active.data
    for loop in obj.data.loops:
        p = obj.data.vertices[loop.vertex_index].co
        uv[loop.index].uv = ((p.x + HALF) / (2 * HALF), (p.y + HALF) / (2 * HALF))
    for poly in obj.data.polygons:
        poly.use_smooth = True
    tex = os.path.join(texdir, "terrain.png")
    terrain_texture(tex, 2048, np.random.default_rng(seed + 1), craters)
    kit.register_image("terrain", tex, rough=0.95)
    obj.data.materials.append(kit.material("img:terrain"))
    # Scattered rocks outside the base.
    random.seed(seed)
    n = 0
    while n < 140:
        x, y = random.uniform(-24, 24), random.uniform(-24, 24)
        if max(abs(x), abs(y)) < BUILD + 0.6:
            continue
        hz, _ = terrain_height(np.array([x]), np.array([y]), np.random.default_rng(seed))
        s = random.uniform(0.05, 0.22) * (2.2 if random.random() < 0.08 else 1)
        kit.ico(f"rock{n}", s, (x, y, float(hz[0]) + s * 0.25), mat="regolith" if n % 3 else "regolith_dark",
                scale=(1.3, 1.0, 0.65), subdiv=1, rot=(random.random(), random.random(), random.random() * 6))
        n += 1
    return obj


def stars_texture(path, w=4096, h=2048, seed=3):
    rng = np.random.default_rng(seed)
    img = np.zeros((h, w, 3), dtype=np.float32)
    img[:] = (0.008, 0.01, 0.022)
    # A faint band of the Milky Way.
    yy, xx = np.mgrid[0:h, 0:w]
    band = np.exp(-((yy - h * 0.42 - 180 * np.sin(xx / w * 2 * np.pi)) ** 2) / (2 * 120 ** 2))
    cloud = 0.5 + 0.5 * np.sin(xx / 97.0) * np.cos(yy / 61.0) * np.sin((xx + yy) / 233.0)
    img += (band * cloud)[..., None] * np.array([0.05, 0.045, 0.07])
    n = 9000
    sx = rng.integers(0, w, n)
    sy = rng.integers(0, h, n)
    b = rng.power(6, n) ** 3
    tint = rng.choice([np.array([1, 1, 1]), np.array([0.8, 0.88, 1]), np.array([1, 0.9, 0.75])], n)
    for x, y, br, t in zip(sx, sy, b, tint):
        img[y, x] += t * (0.25 + 1.6 * br)
        if br > 0.55:
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                img[(y + dy) % h, (x + dx) % w] += t * 0.35 * br
    Image.fromarray((np.clip(img, 0, 1) ** 0.85 * 255).astype(np.uint8)).save(path)


def sky(texdir):
    tex = os.path.join(texdir, "stars.png")
    if not os.path.exists(tex):
        stars_texture(tex)
    kit.register_image("stars", tex, rough=1.0, emit=1.0)
    obj = kit.sphere("sky", 90, (0, 0, 0), mat="img:stars", segments=48)
    # Look at it from the inside.
    bpy.context.view_layer.objects.active = obj
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.mesh.flip_normals()
    bpy.ops.object.mode_set(mode="OBJECT")
    _equirect_uvs(obj, flip=True)
    return obj


def _equirect_uvs(obj, flip=False):
    uv = obj.data.uv_layers.active.data
    for poly in obj.data.polygons:
        lons = []
        for li in poly.loop_indices:
            p = obj.data.vertices[obj.data.loops[li].vertex_index].co.normalized()
            lon = math.atan2(p.y, p.x)
            lat = math.asin(max(-1, min(1, p.z)))
            u = 0.5 + lon / (2 * math.pi)
            lons.append(u)
            uv[li].uv = ((1 - u) if flip else u, 0.5 + lat / math.pi)
        # Mend the seam: keep each face's u values on the same side.
        us = [uv[li].uv[0] for li in poly.loop_indices]
        if max(us) - min(us) > 0.5:
            for li in poly.loop_indices:
                if uv[li].uv[0] < 0.5:
                    uv[li].uv = (uv[li].uv[0] + 1, uv[li].uv[1])


def stylise(src, dst, size=(1024, 512), saturation=1.35, contrast=1.1, posterise=None):
    img = Image.open(src).convert("RGB").resize(size, Image.LANCZOS)
    img = ImageEnhance.Color(img).enhance(saturation)
    img = ImageEnhance.Contrast(img).enhance(contrast)
    img = img.filter(ImageFilter.SMOOTH_MORE)
    img.save(dst)


def earth(texdir, nasa_dir):
    """Earth, from NASA's Blue Marble, a little brighter and more saturated to suit the style."""
    tex = os.path.join(texdir, "earth.png")
    stylise(os.path.join(nasa_dir, "earth.png"), tex, saturation=1.4, contrast=1.08)
    kit.register_image("earth", tex, rough=0.6)
    obj = kit.sphere("earth", 1.0, (0, 0, 0), mat="img:earth", segments=64)
    _equirect_uvs(obj)
    # A thin, see-through atmosphere shell.
    atmo = kit.sphere("earth_air", 1.045, (0, 0, 0), mat="air", segments=48)
    return obj, atmo


def sun():
    return kit.sphere("sun", 1.0, (0, 0, 0), mat="sun_disc", segments=32)


def tile_marker(name, mat):
    """A rounded square outline the size of a tile, lying flat."""
    outer = kit.box(f"{name}_o", (0.94, 0.94, 0.01), (0, 0, 0.006), mat=mat, bevel=0.12, segments=4)
    inner = kit.box(f"{name}_i", (0.84, 0.84, 0.05), (0, 0, 0.006), mat=mat, bevel=0.08, segments=4)
    mod = outer.modifiers.new("cut", "BOOLEAN")
    mod.operation = "DIFFERENCE"
    mod.object = inner
    bpy.context.view_layer.objects.active = outer
    for m in list(outer.modifiers):
        bpy.ops.object.modifier_apply(modifier=m.name)
    bpy.data.objects.remove(inner)
    return outer


def selection_marker():
    """Four glowing corner brackets around a tile."""
    parts = []
    for i, (sx, sy) in enumerate(((1, 1), (1, -1), (-1, 1), (-1, -1))):
        parts.append(kit.box(f"sel_a{i}", (0.22, 0.05, 0.03), (sx * 0.39, sy * 0.47, 0.02), mat="select", bevel=0.015))
        parts.append(kit.box(f"sel_b{i}", (0.05, 0.22, 0.03), (sx * 0.47, sy * 0.39, 0.02), mat="select", bevel=0.015))
    return parts


EXTRA_PALETTE = {
    "air": ("#8fc8ff", 0.0, 0.5, 0.25),
    "sun_disc": ("#fff4dc", 0.0, 0.5, 30.0),
    "tile_line": ("#ffffff", 0.0, 0.5, 0.15),
    "select": ("#59e6ff", 0.0, 0.3, 3.0),
}
kit.PALETTE.update(EXTRA_PALETTE)
TRANSPARENT = {"air": 0.14, "tile_line": 0.35}


def make_transparent(name, alpha):
    m = kit.material(name)
    bsdf = m.node_tree.nodes["Principled BSDF"]
    bsdf.inputs["Alpha"].default_value = alpha
    m.surface_render_method = "BLENDED"
