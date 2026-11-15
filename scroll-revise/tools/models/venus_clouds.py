"""Venus's clouds: a real volume, not meshes. The game draws them with a shader (VenusClouds.kt) that
marches each pixel's view ray through a band of cloud below the city, reading a block of tileable 3D
noise; this file makes that noise (app/src/main/assets/game/venus_noise.bin, 128 x 128 x 128 bytes) and
runs the very same march in numpy, so the scene previews show what the game will draw.

Coordinates are the game's: y is up, the deck's top is at y = 0. Keep CLOUD and march() in step with
VenusClouds.kt."""
import math
import os

import numpy as np

N = 128
HERE = os.path.dirname(os.path.abspath(__file__))
NOISE = os.path.join(HERE, "..", "..", "app", "src", "main", "assets", "game", "venus_noise.bin")

# The cloud band and how it looks (the same numbers are in VenusClouds.kt).
CLOUD = dict(
    bottom=-14.0, top=-1.6,      # the band (the deck is at 0, the envelope's bottom at about -6.9)
    scale=1 / 26.0,              # the big billows: one tile of noise every 26 units
    detail=1 / 7.0,              # the small wisps
    cover_low=0.3, cover_high=0.64,
    sigma=0.55,                  # how quickly light dies away in the cloud, per unit of density
    sigma_light=0.5,
    steps=32,
    reach=70.0,                  # beyond this far into the cloud, a ray just sees the far haze
    wind=(0.35, 0.0, 0.12), wind_detail=(0.6, 0.0, -0.22),
    albedo_low=(1.0, 0.84, 0.74), albedo_high=(1.0, 0.98, 0.95),
    # The light from the sky on the clouds (times the sky's brightness): cream above, gold from the cloud below.
    sky_top=(1.0, 0.93, 0.82), sky_bottom=(1.0, 0.86, 0.68),
)


# ---------------------------------------------------------------------------------------------
# The noise

def _value_fbm(rng, octaves=(4, 8, 16, 32)):
    """Smooth value noise that tiles, summed over octaves (lattices that divide the tile exactly)."""
    g = (np.arange(N) + 0.5) / N
    out = np.zeros((N, N, N), dtype=np.float32)
    amp, norm = 1.0, 0.0
    for f in octaves:
        lat = rng.random((f, f, f)).astype(np.float32)
        x = g * f
        i0 = np.floor(x).astype(int) % f
        i1 = (i0 + 1) % f
        t = x - np.floor(x)
        s = t * t * (3 - 2 * t)
        # Separable trilinear interpolation of the periodic lattice up to N^3.
        a = lat[:, :, i0] * (1 - s) + lat[:, :, i1] * s                    # along x
        a = a[:, i0, :] * (1 - s)[None, :, None] + a[:, i1, :] * s[None, :, None]   # along y
        a = a[i0, :, :] * (1 - s)[:, None, None] + a[i1, :, :] * s[:, None, None]   # along z
        out += amp * a
        norm += amp
        amp *= 0.5
    return out / norm


def _worley(rng, cells):
    """Inverted cellular noise that tiles: 1 at a scattered point, falling off between them (billows)."""
    pts = rng.random((cells, cells, cells, 3)).astype(np.float32)
    g = (np.arange(N) + 0.5) / N * cells
    Z, Y, X = np.meshgrid(g, g, g, indexing="ij")
    cz, cy, cx = np.floor(Z).astype(int), np.floor(Y).astype(int), np.floor(X).astype(int)
    best = np.full((N, N, N), 9.0, dtype=np.float32)
    for dz in (-1, 0, 1):
        for dy in (-1, 0, 1):
            for dx in (-1, 0, 1):
                nz, ny, nx = cz + dz, cy + dy, cx + dx
                p = pts[nz % cells, ny % cells, nx % cells]
                d = (X - (nx + p[..., 0])) ** 2 + (Y - (ny + p[..., 1])) ** 2 + (Z - (nz + p[..., 2])) ** 2
                best = np.minimum(best, d)
    return 1 - np.clip(np.sqrt(best), 0, 1)


def make_noise(path=NOISE, seed=73):
    """Billowy cloud noise: value noise for the broad shapes, sharpened by layers of cellular noise so
    the edges are rounded and puffy, stored as bytes (index [z][y][x])."""
    rng = np.random.default_rng(seed)
    v = _value_fbm(rng)
    w = 0.625 * _worley(rng, 4) + 0.25 * _worley(rng, 8) + 0.125 * _worley(rng, 16)
    pw = np.clip((v - (w - 1.0)) / (2.0 - w), 0, 1)          # value noise reshaped by the billows ("Perlin-Worley")
    lo, hi = np.percentile(pw, 1), np.percentile(pw, 99.5)
    pw = np.clip((pw - lo) / (hi - lo), 0, 1)
    data = np.round(pw * 255).astype(np.uint8)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    data.tofile(path)
    return data


def load_noise(path=NOISE):
    if not os.path.exists(path):
        make_noise(path)
    return (np.fromfile(path, dtype=np.uint8).reshape(N, N, N).astype(np.float32) / 255.0)


# ---------------------------------------------------------------------------------------------
# The march (the same steps as the shader)

def _sample(vol, uvw):
    """Trilinear, wrapping: what texture() on a 3D texture with linear filtering and REPEAT gives."""
    f = uvw * N - 0.5
    i0 = np.floor(f)
    t = (f - i0).astype(np.float32)
    i0 = i0.astype(np.int64) % N
    i1 = (i0 + 1) % N
    x0, y0, z0 = i0[..., 0], i0[..., 1], i0[..., 2]
    x1, y1, z1 = i1[..., 0], i1[..., 1], i1[..., 2]
    tx, ty, tz = t[..., 0], t[..., 1], t[..., 2]
    c00 = vol[z0, y0, x0] * (1 - tx) + vol[z0, y0, x1] * tx
    c10 = vol[z0, y1, x0] * (1 - tx) + vol[z0, y1, x1] * tx
    c01 = vol[z1, y0, x0] * (1 - tx) + vol[z1, y0, x1] * tx
    c11 = vol[z1, y1, x0] * (1 - tx) + vol[z1, y1, x1] * tx
    return (c00 * (1 - ty) + c10 * ty) * (1 - tz) + (c01 * (1 - ty) + c11 * ty) * tz


def _smooth(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


def density(vol, p, time, near=1.0):
    """[near] (1 close by, 0 far away) fades out the fine wisps with distance, so far clouds don't shimmer."""
    c = CLOUD
    # The big picture: long banks of cloud stretched along the wind, their tops at different heights, with
    # thinner stretches and clearings between them.
    bank = _sample(vol, p * np.array([1 / 170.0, 1 / 90.0, 1 / 65.0], np.float32)
                   + np.array([0.37, 0.11, 0.73], np.float32) + np.array(c["wind"], np.float32) * time / 170.0)
    bank = _smooth(0.3, 0.72, bank)
    top = c["top"] - 8.0 * (1 - bank)
    h = np.clip((p[..., 1] - c["bottom"]) / (top - c["bottom"]), 0, 1.0001)
    n = _sample(vol, p * c["scale"] + np.array(c["wind"], dtype=np.float32) * c["scale"] * time)
    dn = _sample(vol, p * c["detail"] + np.array(c["wind_detail"], dtype=np.float32) * c["detail"] * time)
    n = n - 0.35 * (1 - dn) * h * near                # wisps eaten away more near the top
    cover = c["cover_low"] + (c["cover_high"] - c["cover_low"]) * h + 0.3 * (0.5 - bank)
    d = np.clip((n - cover) / (1 - cover), 0, 1)
    d = d * _smooth(1.0, 0.8, h) * (h <= 1.0)          # no hard ceiling
    d = d * (2.2 + (0.9 - 2.2) * h) + 1.2 * _smooth(0.12, 0.0, h)   # thicker lower down, a solid floor at the bottom
    return d


def march(vol, cam, dirs, limit, sun_dir, sun_col, amb_top, amb_bottom, time=0.0, jitter=None):
    """Colour (premultiplied) and coverage of the clouds along each ray. [cam] (3), [dirs] (..., 3) unit
    directions, [limit] (...) distance to whatever's in front (inf for none)."""
    c = CLOUD
    shape = dirs.shape[:-1]
    d = dirs.reshape(-1, 3).astype(np.float32)
    lim = limit.reshape(-1).astype(np.float32)
    col = np.zeros((len(d), 3), dtype=np.float32)
    T = np.ones(len(d), dtype=np.float32)
    dy = np.where(np.abs(d[:, 1]) < 1e-5, -1e-5, d[:, 1])
    ta = (c["top"] - cam[1]) / dy
    tb = (c["bottom"] - cam[1]) / dy
    t0 = np.maximum(np.minimum(ta, tb), 0)
    t_end = np.minimum(np.maximum(ta, tb), lim)
    capped = t0 + c["reach"] < t_end
    t1 = np.minimum(t_end, t0 + c["reach"])
    live = t1 > t0
    j = jitter.reshape(-1) if jitter is not None else np.full(len(d), 0.5, dtype=np.float32)
    sun_dir = np.asarray(sun_dir, dtype=np.float32)
    lo, hi = np.array(c["albedo_low"], np.float32), np.array(c["albedo_high"], np.float32)
    steps = c["steps"]
    for i in range(steps):
        idx = np.nonzero(live & (T > 0.02))[0]
        if len(idx) == 0:
            break
        a0 = ((i + j[idx]) / steps) ** 1.5
        a1 = ((i + 1 + j[idx]) / steps) ** 1.5
        span = t1[idx] - t0[idx]
        t = t0[idx] + span * a0
        dt = span * (np.minimum(a1, 1.0) - a0)
        p = cam[None, :] + d[idx] * t[:, None]
        near = 1 - _smooth(15.0, 45.0, t)
        rho = density(vol, p, time, near)
        has = rho > 0.001
        if not has.any():
            continue
        idx, p, rho, dt, near = idx[has], p[has], rho[has], dt[has], near[has]
        h = np.clip((p[:, 1] - c["bottom"]) / (c["top"] - c["bottom"]), 0, 1)
        # Light from the Sun, dimmed by the cloud between here and it (two looks towards it); light
        # bouncing around inside the cloud keeps the shaded parts from going dark.
        od = density(vol, p + sun_dir * 1.2, time, near) * 1.2 + density(vol, p + sun_dir * 3.5, time, near) * 2.3
        tsun = np.maximum(np.exp(-c["sigma_light"] * od), 0.35 * np.exp(-0.12 * od))
        cos = d[idx] @ sun_dir
        phase = 0.55 + 0.9 * np.maximum(cos, 0) ** 8
        amb = np.asarray(amb_bottom, np.float32)[None] * (1 - h[:, None]) + np.asarray(amb_top, np.float32)[None] * h[:, None]
        albedo = lo[None] * (1 - h[:, None]) + hi[None] * h[:, None]
        deep = 0.5 + 0.5 * _smooth(0.0, 0.85, h)          # less light gets down into the deep cloud
        light = albedo * (np.asarray(sun_col, np.float32)[None] * (tsun * phase)[:, None] + amb) * deep[:, None]
        a = 1 - np.exp(-c["sigma"] * rho * dt)
        col[idx] += (T[idx] * a)[:, None] * light
        T[idx] *= 1 - a
    # A ray that goes on further into the cloud sees the far haze: lit cloud, all the way.
    haze = hi * (np.asarray(sun_col, np.float32) * 0.55 + np.asarray(amb_top, np.float32))
    far = capped & live
    col[far] += T[far, None] * haze[None]
    T[far] = 0
    # The game draws the clouds on a box just inside the sky dome: they fade out towards its edge.
    entry = cam[None, :] + d * t0[:, None]
    fade = 1 - _smooth(46.0, 59.0, np.hypot(entry[:, 0], entry[:, 2]))
    fade = np.where(live, fade, 0.0).astype(np.float32)
    return (col * fade[:, None]).reshape(*shape, 3), ((1 - T) * fade).reshape(shape)


def jitter(xs, ys):
    """The random offset (0..1) the shader staggers each pixel's steps by, from its position on screen
    (gl_FragCoord, counted from the bottom left)."""
    return np.mod(np.sin(xs * 12.9898 + ys * 78.233) * 43758.5453, 1.0).astype(np.float32)


if __name__ == "__main__":
    d = make_noise()
    print(NOISE, d.shape, d.mean(), d.std())
