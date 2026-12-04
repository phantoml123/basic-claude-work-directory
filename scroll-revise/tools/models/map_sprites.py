"""Globe pictures of the planets and moons for the game's Solar System map, in the game's toy style but
recognisably each one: real maps (see maps/SOURCE.txt; Earth and Jupiter from nasa/) simplified into a
few bold, bright colours (the big shapes kept, the photographic detail gone), wrapped round a sphere
lit from the right (the map turns each picture so that side faces the Sun) with soft cartoon shading,
coloured shadows, a glossy highlight and a clean outline. An atmosphere's glow where there is one,
and Saturn with its rings.

    venv/bin/python tools/models/map_sprites.py [--from DIR]   # -> app/src/main/assets/game/map/*.png

--from takes the full-size maps (as downloaded) and also refreshes the smaller copies kept in maps/."""
import argparse
import math
import os

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
MAPS = os.path.join(HERE, "maps")
NASA = os.path.join(HERE, "nasa")
OUT = os.path.join(HERE, "..", "..", "app", "src", "main", "assets", "game", "map")
SIZE = 512
SS = 2   # supersampling

# name: (map file, centre longitude in degrees, tilt towards you in degrees, atmosphere colour or None,
#        atmosphere strength, how much the edge darkens (gas giants), planet radius as a share of half the picture)
BODIES = {
    "mercury": ("mercury.jpg", 0, 8, None, 0, 0.0, 0.8),
    "venus": ("venus.jpg", 0, 10, (1.0, 0.9, 0.7), 0.55, 0.35, 0.8),
    "earth": ("nasa:earth.png", 15, 22, (0.45, 0.7, 1.0), 0.75, 0.0, 0.8),
    "moon": ("moon.jpg", 0, 6, None, 0, 0.0, 0.8),
    "mars": ("mars.jpg", -65, 20, (1.0, 0.65, 0.5), 0.25, 0.0, 0.8),
    "ceres": ("ceres.jpg", 0, 10, None, 0, 0.0, 0.8),
    "jupiter": ("nasa:jupiter.png", 295, 6, (1.0, 0.92, 0.8), 0.25, 0.45, 0.8),
    "io": ("io.jpg", 0, 8, None, 0, 0.0, 0.8),
    "europa": ("europa.jpg", 0, 8, None, 0, 0.0, 0.8),
    "callisto": ("callisto.jpg", 0, 8, None, 0, 0.0, 0.8),
    "saturn": ("saturn.jpg", 0, 22, (1.0, 0.93, 0.75), 0.2, 0.4, 0.4),
    "titan": ("titan.jpg", 0, 10, (1.0, 0.65, 0.3), 0.8, 0.3, 0.8),
    "enceladus": ("enceladus.jpg", 180, 10, None, 0, 0.0, 0.8),
    "neptune": ("neptune.jpg", 0, 18, (0.45, 0.6, 1.0), 0.55, 0.45, 0.8),
    "triton": ("triton.jpg", 0, -35, None, 0, 0.0, 0.8),
    "pluto": ("pluto.jpg", -50, 15, (0.75, 0.8, 1.0), 0.15, 0.0, 0.8),
}
LIGHT = np.array([0.82, 0.12, 0.56])
LIGHT = LIGHT / np.linalg.norm(LIGHT)


def refresh_maps(src):
    """Smaller copies of the downloaded maps (2048 x 1024), kept in maps/."""
    os.makedirs(MAPS, exist_ok=True)
    for name, (f, *_rest) in BODIES.items():
        if f.startswith("nasa:"):
            continue
        stem = os.path.splitext(f)[0]
        cands = [p for p in os.listdir(src) if os.path.splitext(p)[0] == stem]
        if not cands:
            continue
        im = Image.open(os.path.join(src, cands[0]))
        if im.mode not in ("RGB", "RGBA", "L"):
            a = np.asarray(im)
            if a.dtype == np.uint16:
                a = (a / 257).astype(np.uint8)
            im = Image.fromarray(a)
        im = im.convert("RGB").resize((2048, 1024), Image.LANCZOS)
        im.save(os.path.join(MAPS, stem + ".jpg"), quality=92)
    ring = os.path.join(src, "saturn_ring.png")
    if os.path.exists(ring):
        Image.open(ring).save(os.path.join(MAPS, "saturn_ring.png"))


def load_map(f, colours=7):
    """The map, simplified for the toy style: smoothed, reduced to a few colours, then made brighter."""
    from PIL import ImageEnhance, ImageFilter
    path = os.path.join(NASA, f[5:]) if f.startswith("nasa:") else os.path.join(MAPS, f)
    im = Image.open(path).convert("RGB").resize((512, 256), Image.LANCZOS)
    for _ in range(2):
        im = im.filter(ImageFilter.MedianFilter(5))
    im = im.quantize(colors=colours, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE).convert("RGB")
    im = im.filter(ImageFilter.MedianFilter(3))
    im = ImageEnhance.Color(im).enhance(1.45)
    im = ImageEnhance.Brightness(im).enhance(1.08)
    im = im.resize((1024, 512), Image.BICUBIC).filter(ImageFilter.GaussianBlur(1.2))
    return np.asarray(im, dtype=np.float32) / 255.0


def sample(tex, lat, lon):
    """Bilinear lookup in an equirectangular map (lon wraps)."""
    h, w, _ = tex.shape
    u = (lon / (2 * np.pi) + 0.5) % 1.0 * w - 0.5
    v = np.clip((0.5 - lat / np.pi) * h - 0.5, 0, h - 1.001)
    x0 = np.floor(u).astype(int)
    y0 = np.floor(v).astype(int)
    fx = (u - x0)[..., None]
    fy = (v - y0)[..., None]
    x0 %= w
    x1 = (x0 + 1) % w
    y1 = np.minimum(y0 + 1, h - 1)
    a = tex[y0, x0] * (1 - fx) + tex[y0, x1] * fx
    b = tex[y1, x0] * (1 - fx) + tex[y1, x1] * fx
    return a * (1 - fy) + b * fy


def smooth(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


def globe(name):
    f, lon0, tilt, air, air_k, limb, share = BODIES[name]
    tex = load_map(f)
    n = SIZE * SS
    g = (np.arange(n) + 0.5) / n * 2 - 1
    X, Y = np.meshgrid(g, -g)
    X, Y = X / share, Y / share                   # in planet radii
    r2 = X * X + Y * Y
    inside = r2 < 1
    Z = np.sqrt(np.clip(1 - r2, 0, 1))
    # The surface normal, tilted towards you about the horizontal, then to longitude/latitude.
    t = math.radians(tilt)
    ny = Y * math.cos(t) + Z * math.sin(t)
    nz = -Y * math.sin(t) + Z * math.cos(t)
    lat = np.arcsin(np.clip(ny, -1, 1))
    lon = np.arctan2(X, nz) + math.radians(lon0)
    col = sample(tex, lat, lon)
    if name == "titan":
        # From space Titan is a ball of orange haze: the surface only just shows through.
        col = col.mean(axis=-1, keepdims=True) * np.array([0.35, 0.24, 0.12]) + np.array([0.62, 0.42, 0.18])
    # Cartoon lighting from the right: a lit side, a soft middle band and a violet-tinted shadow side.
    cosl = X * LIGHT[0] + Y * LIGHT[1] + Z * LIGHT[2]
    lit = smooth(0.12, 0.2, cosl)
    mid = smooth(-0.22, -0.14, cosl)
    shadow = np.array([0.42, 0.38, 0.62], np.float32)
    shade = shadow[None, None] * (1 - mid[..., None]) + np.full(3, 0.78, np.float32) * mid[..., None]
    shade = shade * (1 - lit[..., None]) + np.full(3, 1.05, np.float32) * lit[..., None]
    if limb:
        shade = shade * (1 - 0.5 * limb * (1 - Z) ** 3)[..., None]
    rgb = col * shade
    # A glossy highlight up towards the light, like the buildings' plastic.
    hx, hy = 0.42, 0.38
    gloss = np.exp(-(((X - hx) ** 2 + (Y - hy) ** 2) / 0.05)) * inside
    rgb = rgb + 0.22 * gloss[..., None]
    # A clean darker outline round the edge.
    rr0 = np.sqrt(r2)
    edge = smooth(0.93, 0.985, rr0) * inside
    rgb = rgb * (1 - 0.45 * edge[..., None])
    alpha = inside.astype(np.float32)
    if air:
        a = np.array(air, np.float32)
        lit = smooth(-0.3, 0.4, cosl)
        rim = (1 - Z) ** 2.5 * inside
        rgb = rgb + a * (air_k * 0.6 * rim * lit)[..., None]
        # A soft glow just outside the edge, on the sunlit side.
        rr = np.sqrt(r2)
        halo = np.exp(-((rr - 1) / 0.035) ** 2) * (rr >= 1) * lit * air_k
        rgb = np.where(inside[..., None], rgb, a * halo[..., None])
        alpha = np.maximum(alpha, np.clip(halo, 0, 1))
    if name == "saturn":
        rgb, alpha = rings(rgb, alpha, X, Y, Z, inside, cosl)
    img = np.concatenate([np.clip(rgb, 0, 1), alpha[..., None]], axis=-1)
    # Premultiplied while shrinking (so the edges don't go dark), then back.
    pm = img.copy()
    pm[..., :3] *= pm[..., 3:]
    small = pm.reshape(SIZE, SS, SIZE, SS, 4).mean(axis=(1, 3))
    a = small[..., 3:]
    small[..., :3] = np.where(a > 1e-4, small[..., :3] / np.maximum(a, 1e-4), 0)
    return Image.fromarray((np.clip(small, 0, 1) * 255).astype(np.uint8), "RGBA")


def rings(rgb, alpha, X, Y, Z, inside, cosl):
    """Saturn's rings, tilted towards you: the near side crosses in front of the planet, the far side is
    hidden behind it, and the planet's shadow falls across them on the side away from the Sun."""
    ring = np.asarray(Image.open(os.path.join(MAPS, "saturn_ring.png")).convert("RGBA"), np.float32) / 255
    prof = ring.mean(axis=0)                        # colour and opacity from the inside edge out
    # Toy style: a few clean bands rather than every ringlet.
    k = np.convolve(np.ones(31) / 31, np.ones(1), mode="full")
    prof = np.stack([np.convolve(prof[:, c], k, mode="same") for c in range(4)], axis=1)
    prof[:, 3] = np.round(prof[:, 3] * 4) / 4
    lum = np.round(prof[:, :3].mean(axis=1, keepdims=True) * 6) / 6
    prof[:, :3] = (0.25 + 0.85 * lum) * np.array([1.0, 0.9, 0.72])      # warm cream bands
    inner, outer = 1.24, 2.27
    t = math.radians(24)
    d = -Y / math.sin(t)                            # distance across the ring plane (towards you is +)
    depth = d * math.cos(t)
    s = np.sqrt(X * X + d * d)
    on = (s >= inner) & (s <= outer)
    idx = (np.clip((s - inner) / (outer - inner), 0, 0.9999) * (len(prof) - 1)).astype(int)
    rc = prof[idx, :3] * 1.05
    ra = prof[idx, 3] * on * 0.95
    shadow = (X < 0) & (np.abs(d) < 1.0)
    rc = np.where(shadow[..., None], rc * np.array([0.42, 0.38, 0.62]), rc)
    ra = np.where(inside & (depth < Z), 0.0, ra)    # behind the planet
    out_rgb = rc * ra[..., None] + rgb * (1 - ra[..., None])
    out_a = ra + alpha * (1 - ra)
    return out_rgb, out_a


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--from", dest="src")
    ap.add_argument("--only", nargs="*")
    args = ap.parse_args()
    if args.src:
        refresh_maps(args.src)
    os.makedirs(OUT, exist_ok=True)
    for name in args.only or BODIES:
        globe(name).save(os.path.join(OUT, f"{name}.png"), optimize=True)
        print(name)


if __name__ == "__main__":
    main()
