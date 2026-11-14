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


# How each world's ground differs. "rgb" tints the grey texture; the rest switch on landforms.
STYLES = {
    # The Moon's south pole: grey, gently cratered, one side falling away into Shackleton crater.
    "moon": dict(seed=7, base=0.47, rgb=(1.02, 0.99, 0.93), craters=60, basin=True, rocks=("regolith", "regolith_dark")),
    # Mercury: browner, battered by far more craters, bright ray streaks, and a long cliff (a "lobate scarp").
    "mercury": dict(seed=11, base=0.41, rgb=(1.05, 0.96, 0.85), craters=160, rays=True, scarp=True,
                    rocks=("mercury_rock", "mercury_rock_dark")),
    # Mars: rusty dust, dunes, worn-down craters and flat-topped mesas on the skyline.
    "mars": dict(seed=23, base=0.5, rgb=(1.42, 0.8, 0.5), craters=22, crater_depth=0.55, dunes=True, mesas=True,
                 rocks=("mars_rock", "mars_rock_dark")),
    # Ceres: very dark, icy, with dazzling salt spots in a crater, and a horizon that curves away (it's tiny).
    "ceres": dict(seed=31, base=0.27, rgb=(0.97, 0.99, 1.05), craters=100, spots=True, curve=True,
                  rocks=("ceres_rock", "ceres_rock_dark")),
    # Callisto: dark brown ice crowded with craters whose rims are bright fresh ice, and the rings of an
    # ancient giant impact (Valhalla) out in the distance.
    "callisto": dict(seed=43, base=0.31, rgb=(1.08, 0.97, 0.84), craters=170, icy_rims=True, rings=True,
                     rocks=("callisto_rock", "callisto_rock_dark")),
}

MOON_CRATERS = [(-9.5, 6.0, 2.2), (8.5, 8.5, 1.8), (9.0, -7.5, 2.6), (-6.5, -9.5, 1.5), (11.0, 1.5, 1.2),
                (2.5, 10.5, 1.4), (-2.5, -11.0, 1.8), (6.5, -11.5, 1.0), (18, 14, 4.5), (-16, -22, 5.0), (24, -18, 3.5),
                (-26, 12, 4.0), (5, 26, 3.2)]


def crater_list(st, rng):
    """The big named craters, then lots of small ones, never touching the flat build area."""
    if st is STYLES["moon"]:
        craters = list(MOON_CRATERS)
    else:
        craters = []
        while len(craters) < 14:
            cx, cy = rng.uniform(-HALF * 0.8, HALF * 0.8, 2)
            r = rng.uniform(1.0, 5.0)
            if max(abs(cx), abs(cy)) - r > BUILD + 1.0:
                craters.append((float(cx), float(cy), float(r)))
    for _ in range(st["craters"]):
        cx, cy = rng.uniform(-HALF, HALF, 2)
        r = rng.uniform(0.3, 0.8) if st is STYLES["moon"] else float(rng.power(0.35) * 1.4 + 0.25)
        if max(abs(cx), abs(cy)) - r > BUILD + 0.6:
            craters.append((float(cx), float(cy), float(r)))
    if st.get("spots"):
        craters.append((12.0, -10.0, 3.2))  # the bright-spot crater
    return craters


def terrain_height(x, y, craters, st):
    """Rolling ground with craters and the world's own landforms; flat where the base goes."""
    r = np.sqrt(x * x + y * y)
    ang = np.arctan2(y, x)
    outside = _smoothstep(BUILD + 1.0, BUILD + 5.0, np.maximum(abs(x), abs(y)))
    h = 0.12 * np.sin(x * 0.35 + 1.3) * np.cos(y * 0.28 - 0.4) + 0.06 * np.sin(x * 0.9 + y * 0.7)
    if st.get("basin"):  # the crater edge: the ground falls away towards -x
        h += -3.5 * _smoothstep(-8.0, -20.0, x)
    # Far hills, so the horizon isn't flat.
    h += 1.6 * _smoothstep(18, 38, r) * (0.6 + 0.4 * np.sin(ang * 5 + 0.7))
    if st.get("scarp"):  # a long winding cliff behind the base
        line = 15 + 3.0 * np.sin(x * 0.11 + 0.5) + 1.2 * np.sin(x * 0.37)
        h += 1.3 * _smoothstep(-0.6, 0.9, y - line) * _smoothstep(36, 22, abs(x))
    if st.get("dunes"):  # rows of dunes, wavy, away from the base
        h += 0.22 * np.sin(0.85 * x + 0.9 * np.sin(0.21 * y)) ** 2 * outside
    if st.get("mesas"):  # flat-topped hills on the skyline
        mask = np.sin(ang * 3 + 1.1) * np.cos(r * 0.19) + 0.3 * np.sin(ang * 7)
        h += 3.2 * _smoothstep(0.35, 0.5, mask) * _smoothstep(17, 24, r)
    if st.get("rings"):  # Valhalla's rings: ridges round a far-off centre
        d = np.sqrt((x + 70) ** 2 + (y - 35) ** 2)
        h += 0.35 * np.clip(np.sin(d * 0.75), 0, 1) ** 4 * outside
    depth = st.get("crater_depth", 1.0)
    for cx, cy, cr in craters:
        d = np.sqrt((x - cx) ** 2 + (y - cy) ** 2) / cr
        bowl = -0.35 * cr * np.clip(1 - d * d, 0, 1) * depth
        rim = 0.12 * cr * np.exp(-((d - 1.0) ** 2) / 0.04) * depth
        h += bowl + rim
    if st.get("curve"):  # a tiny world: the ground curves away below the horizon
        h -= 0.0035 * np.maximum(0, r - BUILD - 2) ** 2
    # Flatten the build area (with a soft edge) to a level plain at height 0.
    flat = _smoothstep(BUILD + 1.8, BUILD, np.maximum(abs(x), abs(y)))
    return h * (1 - flat)


def terrain_texture(path, size, rng, craters, st):
    xs = np.linspace(-HALF, HALF, size)
    x, y = np.meshgrid(xs, -xs)
    b0 = st["base"]
    base = np.full((size, size), b0)
    # Soft, natural-looking mottling: smooth random noise at a few scales.
    for cells, amp in ((6, 0.045), (18, 0.035), (50, 0.025), (140, 0.018)):
        small = rng.normal(0, 1, (cells, cells)).astype(np.float32)
        base += amp * np.asarray(Image.fromarray(small, mode="F").resize((size, size), Image.BICUBIC))
    base += rng.normal(0, 0.03, (size, size))
    rim_bright = 0.2 if st.get("icy_rims") else 0.13
    bright = np.zeros_like(base)  # extra white (salt and ice), not tinted
    for cx, cy, r in craters:
        # Only the patch of texture around the crater (the rest is untouched): much quicker.
        cols = slice(*np.searchsorted(xs, [cx - 3.2 * r, cx + 3.2 * r]))
        rows = slice(*np.searchsorted(xs, [-cy - 3.2 * r, -cy + 3.2 * r]))
        d = np.sqrt((x[rows, cols] - cx) ** 2 + (y[rows, cols] - cy) ** 2) / r
        b = base[rows, cols]
        b -= 0.16 * np.clip(1 - d * d, 0, 1) * (0.4 if st.get("icy_rims") else 1)   # darker floors
        b += rim_bright * np.exp(-((d - 1.05) ** 2) / 0.03)                        # bright rims
        b += 0.05 * np.exp(-((d - 1.6) ** 2) / 0.25)                               # a lighter apron of ejecta
        if st.get("icy_rims") and r < 1.0:  # small, fresh craters splash bright ice all round
            bright[rows, cols] += 0.16 * np.exp(-(d / 1.3) ** 2)
    if st.get("rays"):  # streaks of bright ejecta from the biggest craters
        for cx, cy, r in sorted(craters, key=lambda c: -c[2])[:4]:
            dx, dy = x - cx, y - cy
            d = np.sqrt(dx * dx + dy * dy) / r
            a = np.arctan2(dy, dx)
            streak = (0.5 + 0.5 * np.cos(a * 11 + cx)) ** 8 + 0.6 * (0.5 + 0.5 * np.cos(a * 17 + cy)) ** 10
            base += 0.16 * streak * np.exp(-d / 3.5) * _smoothstep(1.0, 1.4, d)
    if st.get("basin"):
        base -= 0.25 * _smoothstep(-8.0, -20.0, x)  # the shadowed crater floor
    if st.get("dunes"):  # dark sand in the dune troughs
        trough = 1 - np.sin(0.85 * x + 0.9 * np.sin(0.21 * -y)) ** 2
        base -= 0.1 * trough * _smoothstep(BUILD + 1, BUILD + 5, np.maximum(abs(x), abs(y)))
    if st.get("spots"):  # salt deposits in the bright-spot crater, and frost here and there
        cx, cy = 12.0, -10.0
        d = np.sqrt((x - cx) ** 2 + (y - cy) ** 2)
        bright += 0.9 * np.exp(-(d / 1.2) ** 2) + 0.6 * np.exp(-(((x - cx - 1.6) / 1.1) ** 2 + ((y - cy + 0.8) / 0.6) ** 2))
        for _ in range(12):
            fx, fy = rng.uniform(-HALF, HALF, 2)
            if max(abs(fx), abs(fy)) > BUILD + 2:
                bright += 0.25 * np.exp(-(((x - fx) ** 2 + (y - fy) ** 2) / rng.uniform(0.3, 2.0)))
    # The build area is slightly smoother (it's been levelled).
    flat = _smoothstep(BUILD + 1.2, BUILD - 0.2, np.maximum(abs(x), abs(y)))
    base = base * (1 - 0.6 * flat) + 0.6 * (b0 - 0.05) * flat
    bright *= 1 - flat
    # Tint, slightly warm in the light and cool in the hollows; then the white bits on top.
    tr, tg, tb = st["rgb"]
    rgb = np.stack([base * tr, base * tg, base * (tb + 0.12 * (b0 - base))], axis=-1)
    rgb += bright[..., None] * np.array([1.0, 1.0, 1.04])
    img = Image.fromarray((np.clip(rgb, 0, 1) * 255).astype(np.uint8))
    img.filter(ImageFilter.GaussianBlur(0.6)).save(path, quality=88)


def terrain(texdir, style="moon"):
    st = STYLES[style]
    seed = st["seed"]
    rng = np.random.default_rng(seed)
    craters = crater_list(st, rng)
    bpy.ops.mesh.primitive_grid_add(x_subdivisions=GRID_RES, y_subdivisions=GRID_RES, size=HALF * 2)
    obj = bpy.context.active_object
    obj.name = "terrain"
    co = np.array([v.co[:] for v in obj.data.vertices])
    h = terrain_height(co[:, 0], co[:, 1], craters, st)
    for v, z in zip(obj.data.vertices, h):
        v.co.z = z
    # Top-down UVs.
    uv = obj.data.uv_layers.active.data
    for loop in obj.data.loops:
        p = obj.data.vertices[loop.vertex_index].co
        uv[loop.index].uv = ((p.x + HALF) / (2 * HALF), (p.y + HALF) / (2 * HALF))
    for poly in obj.data.polygons:
        poly.use_smooth = True
    # JPEG keeps the ground's big texture small in the app.
    name = "terrain" if style == "moon" else f"terrain_{style}"
    tex = os.path.join(texdir, f"{name}.jpg")
    terrain_texture(tex, 2048, np.random.default_rng(seed + 1), craters, st)
    kit.register_image(name, tex, rough=0.95)
    obj.data.materials.append(kit.material(f"img:{name}"))
    # Scattered rocks outside the base, merged into one mesh per colour (fewer draw calls).
    random.seed(seed)
    light, dark = st["rocks"]
    rocks = []
    while len(rocks) < 140:
        x, y = random.uniform(-24, 24), random.uniform(-24, 24)
        if max(abs(x), abs(y)) < BUILD + 0.6:
            continue
        hz = terrain_height(np.array([x]), np.array([y]), craters, st)
        s = random.uniform(0.05, 0.22) * (2.2 if random.random() < 0.08 else 1)
        n = len(rocks)
        mat = ("frost" if style == "ceres" and n % 7 == 0 else light) if n % 3 else dark
        rocks.append(kit.ico(f"rock{n}", s, (x, y, float(hz[0]) + s * 0.25), mat=mat, scale=(1.3, 1.0, 0.65), subdiv=1,
                             rot=(random.random(), random.random(), random.random() * 6)))
    holder = kit.empty("rocks", (0, 0, 0))
    for o in rocks:
        kit.set_parent(o, holder)
    kit.join_static(holder)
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


def mars_sky_texture(path, w=2048, h=1024, seed=5):
    """Mars's dusty butterscotch sky: pale and hazy at the horizon, deeper towards the top, with a few
    faint stars (the game dims it at night)."""
    rng = np.random.default_rng(seed)
    rows = np.arange(h)
    lat = (0.5 - (rows + 0.5) / h) * np.pi           # +pi/2 at the top row
    up = np.clip(lat / (np.pi / 2), 0, 1)[:, None]
    horizon = np.array([0.88, 0.66, 0.47])
    mid = np.array([0.76, 0.5, 0.34])
    top = np.array([0.42, 0.27, 0.22])
    t1 = np.clip(up / 0.25, 0, 1)
    t2 = np.clip((up - 0.25) / 0.75, 0, 1)
    col = horizon * (1 - t1[..., None]) + mid * t1[..., None]
    col = col * (1 - t2[..., None]) + top * t2[..., None]
    img = np.repeat(col, w, axis=1).astype(np.float32)
    xx = np.arange(w)[None, :]
    yy = rows[:, None]
    img *= (1 + 0.04 * np.sin(xx / w * 2 * np.pi * 3 + yy / 40.0))[..., None]   # gentle streaks of dust
    for _ in range(900):
        sx, sy = rng.integers(0, w), rng.integers(0, int(h * 0.3))
        img[sy, sx] += 0.12 + 0.2 * rng.random() ** 4
    Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(0.4)).save(path, quality=90)


def sky_mars(texdir):
    tex = os.path.join(texdir, "sky_mars.jpg")
    mars_sky_texture(tex)
    kit.register_image("sky_mars", tex, rough=1.0, emit=0.13)
    obj = kit.sphere("sky", 90, (0, 0, 0), mat="img:sky_mars", segments=48)
    bpy.context.view_layer.objects.active = obj
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.mesh.flip_normals()
    bpy.ops.object.mode_set(mode="OBJECT")
    _equirect_uvs(obj, flip=True)
    return obj


def jupiter_texture(path, w=2048, h=1024, seed=9):
    """Jupiter's cream zones and brown belts, swirled at their edges, with the Great Red Spot."""
    rng = np.random.default_rng(seed)
    v, u = np.mgrid[0:h, 0:w]
    lat = (0.5 - (v + 0.5) / h) * np.pi
    lon = (u + 0.5) / w * 2 * np.pi
    # Swirl the bands a little so the edges aren't ruler-straight.
    wob = 0.025 * np.sin(lon * 7 + lat * 30) + 0.012 * np.sin(lon * 19 - lat * 55) + 0.006 * np.sin(lon * 41 + lat * 90)
    L = lat + wob
    deg = np.degrees(L)
    cream = np.array([0.95, 0.9, 0.78])
    tan = np.array([0.82, 0.64, 0.46])
    brown = np.array([0.6, 0.4, 0.28])
    polar = np.array([0.52, 0.5, 0.5])
    # Belts (darker) at these latitudes, with these widths and darkness.
    belts = [(-62, 8, 0.5), (-45, 6, 0.6), (-30, 5, 0.7), (-17, 7, 1.0), (8, 4, 0.5), (16, 7, 1.0), (28, 5, 0.7), (42, 6, 0.6),
             (58, 8, 0.5)]
    dark = np.zeros((h, w))
    for c, wd, k in belts:
        dark = np.maximum(dark, k * np.exp(-((deg - c) / wd) ** 2))
    img = cream * (1 - dark[..., None]) + (tan * (1 - dark[..., None]) + brown * dark[..., None]) * dark[..., None]
    pole = _smoothstep(55, 80, np.abs(deg))[..., None]
    img = img * (1 - pole) + polar * pole
    # Fine streaks along the bands.
    img *= (1 + 0.05 * np.sin(lon * 60 + deg * 3) * np.sin(deg * 2.3))[..., None]
    # The Great Red Spot, with a pale collar.
    sx, sy = np.radians(70), np.radians(-22)
    dlon = np.angle(np.exp(1j * (lon - sx)))
    e = np.sqrt((dlon / np.radians(11)) ** 2 + ((lat - sy) / np.radians(5.5)) ** 2)
    collar = np.exp(-((e - 1.15) / 0.18) ** 2)[..., None]
    spot = np.clip(1.15 - e, 0, 1)[..., None] ** 0.6
    img = img * (1 - collar * 0.5) + np.array([0.98, 0.93, 0.85]) * collar * 0.5
    img = img * (1 - spot) + np.array([0.78, 0.36, 0.22]) * spot
    # Small white storm ovals.
    for _ in range(9):
        ox, oy = rng.uniform(0, 2 * np.pi), np.radians(rng.choice([-40, -34, 22, 36, 48]))
        d = np.angle(np.exp(1j * (lon - ox)))
        o = np.exp(-((d / np.radians(2.2)) ** 2 + ((lat - oy) / np.radians(1.3)) ** 2))[..., None]
        img = img * (1 - o) + np.array([0.98, 0.96, 0.92]) * o
    Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(0.8)).save(path, quality=90)


def jupiter(texdir):
    """Jupiter hanging huge over Callisto."""
    tex = os.path.join(texdir, "jupiter.jpg")
    jupiter_texture(tex)
    kit.register_image("jupiter", tex, rough=0.75)
    obj = kit.sphere("jupiter", 1.0, (0, 0, 0), mat="img:jupiter", segments=64)
    obj.scale = (1, 1, 0.935)  # it's visibly squashed by its fast spin
    _equirect_uvs(obj)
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
    src = os.path.join(nasa_dir, "earth.png")
    stylise(src, tex, size=Image.open(src).size, saturation=1.4, contrast=1.08)   # at full size
    kit.register_image("earth", tex, rough=0.6)
    obj = kit.sphere("earth", 1.0, (0, 0, 0), mat="img:earth", segments=128)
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
    "mercury_rock": ("#857a6e", 0.0, 0.92, 0),
    "mercury_rock_dark": ("#5f564d", 0.0, 0.95, 0),
    "mars_rock": ("#9a5634", 0.0, 0.92, 0),
    "mars_rock_dark": ("#5c3122", 0.0, 0.95, 0),
    "ceres_rock": ("#55565c", 0.0, 0.9, 0),
    "ceres_rock_dark": ("#38393d", 0.0, 0.95, 0),
    "callisto_rock": ("#6e6358", 0.0, 0.9, 0),
    "callisto_rock_dark": ("#463e37", 0.0, 0.95, 0),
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
