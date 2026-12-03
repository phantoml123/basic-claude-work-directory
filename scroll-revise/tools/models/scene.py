"""The stage every component preview and building render shares: lunar ground levelled under what stands on it,
rocks, a low south-pole Sun, Earthshine at night, and the cameras.

    rects = [(x0, x1, y0, y1), ...]       # footprints to level (world metres)
    scene.stage(M, rects, extent=60)
    scene.shoot(views, out, args)
"""
import argparse
import math
import os
import random
import sys

import bpy
from mathutils import Vector, noise

import real as R


def args(argv=None, extra=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("out")
    ap.add_argument("--quick", action="store_true")
    ap.add_argument("--only", default="")
    ap.add_argument("--samples", type=int, default=96)
    ap.add_argument("--res", default="1280x800")
    for (a, kw) in (extra or []):
        ap.add_argument(a, **kw)
    argv = argv if argv is not None else (sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:])
    return ap.parse_args(argv)


def _inside(x, y, rects, margin):
    """Distance outside the nearest footprint grown by `margin` (0 inside)."""
    best = 1e9
    for (x0, x1, y0, y1) in rects:
        dx = max(x0 - margin - x, 0.0, x - x1 - margin)
        dy = max(y0 - margin - y, 0.0, y - y1 - margin)
        best = min(best, math.hypot(dx, dy))
    return best


def pit_depth(x, y, pit):
    """How far below the surrounding ground a terraced pit (x0, x1, y0, y1, depth, benches) cuts at (x, y): benches
    stepping down the walls at about 40 degrees, and the floor scored by cutter passes along x."""
    x0, x1, y0, y1, depth, benches = pit
    d = min(x - x0, x1 - x, y - y0, y1 - y)
    if d <= 0.0:
        return 0.0
    wall = depth * 1.6
    t = min(d / wall, 1.0)
    step = t * benches
    k = math.floor(step)
    f = step - k
    ramp = 0.45
    part = 0.0 if f < 1 - ramp else (f - (1 - ramp)) / ramp
    part = part * part * (3 - 2 * part)
    z = depth * min(1.0, (k + part) / benches)
    if t >= 1.0:
        z = depth + 0.035 * (0.5 + 0.5 * math.cos(y * 2 * math.pi / 1.25)) + 0.02 * noise.noise(Vector((x * 0.6, y * 0.6, 2.2)))
    return z


def band(x, y, a, b):
    """(distance across, fraction along) for the segment a-b."""
    a, b = Vector((a[0], a[1], 0)), Vector((b[0], b[1], 0))
    ab = b - a
    t = (Vector((x, y, 0)) - a).dot(ab) / ab.length_squared
    p = a + ab * max(0.0, min(1.0, t))
    return (Vector((x, y, 0)) - p).length, t


def height_fn(rects, craters=(), level=0.0, margin=1.5, blend=8.0, rough=1.0, tracks=(), pits=(), ridges=(), scrapes=()):
    """Lunar ground levelled to `level` on the footprints, rising into rough ground over `blend` metres. `tracks`
    is a list of ((x0, y0), (x1, y1)) rover track centre lines (pairs of ruts 2.2 m apart)."""
    def track(x, y):
        dz, dist = 0.0, 0.0
        for (a, b) in tracks:
            a, b = Vector((a[0], a[1], 0)), Vector((b[0], b[1], 0))
            ab = b - a
            t = max(0.0, min(1.0, (Vector((x, y, 0)) - a).dot(ab) / ab.length_squared))
            p = a + ab * t
            side = Vector((-ab.y, ab.x, 0)).normalized()
            off = (Vector((x, y, 0)) - p).dot(side)
            along = (Vector((x, y, 0)) - a).dot(ab.normalized())
            for c in (-1.1, 1.1):
                d = abs(off - c)
                w = 0.17
                if d < w:
                    tread = 0.75 + 0.25 * math.cos(along * 2 * math.pi / 0.22)
                    dz -= 0.035 * (1 - (d / w) ** 4) * tread
                elif d < w + 0.14:
                    dz += 0.012 * math.sin(math.pi * (d - w) / 0.14)
                if d < w + 0.12:
                    dist = max(dist, 1.0 - max(0.0, d - w) / 0.12)
        return dz, dist

    def h(x, y):
        base = rough * (0.30 * noise.fractal(Vector((x / 16, y / 16, 0.3)), 1.0, 2.0, 4) +
                        0.06 * noise.fractal(Vector((x / 3, y / 3, 1.7)), 1.0, 2.0, 3) +
                        0.014 * noise.fractal(Vector((x / 0.5, y / 0.5, 3.1)), 1.0, 2.0, 2) +
                        0.006 * noise.noise(Vector((x / 0.13, y / 0.13, 5.3))))
        d = _inside(x, y, rects, margin)
        t = min(1.0, d / blend)
        t = t * t * (3 - 2 * t)
        z = level + base * (0.12 + 0.88 * t)
        # a little regolith drifted against the footprints' edges
        if 0.0 < d < 1.5:
            z += 0.12 * (1 - d / 1.5) ** 1.6 * (0.7 + 0.3 * noise.noise(Vector((x * 1.3, y * 1.3, 0.5))))
        z += track(x, y)[0]
        for p in pits:
            z -= pit_depth(x, y, p)
        for (a, b, depth, width) in scrapes:
            d, t = band(x, y, a, b)
            if d < width / 2 and 0.0 <= t <= 1.0:
                e = 1.0 - (d / (width / 2)) ** 8
                z -= depth * e
                z += 0.02 * math.cos(math.hypot(x - a[0], y - a[1]) * 2 * math.pi / 0.6) * e
        for (a, b, hgt, width) in ridges:
            d, t = band(x, y, a, b)
            if d < width and 0.0 <= t <= 1.0:
                q = d / width
                z += hgt * (1 - q * q) ** 1.5 * (0.85 + 0.15 * noise.noise(Vector((x * 0.7, y * 0.7, 4.1))))
        for (cx, cy, r, dep) in craters:
            q = math.hypot(x - cx, y - cy) / r
            if q < 1.0:
                z -= dep * (1 - q * q)
            elif q < 1.5:
                z += 0.18 * dep * math.sin(math.pi * (q - 1.0) / 0.5)
        return z

    h.track = track
    return h


def stage(M, rects, extent=60.0, focus=None, fine=0.08, coarse=0.5, craters=None, tracks=(), seed=4, rocks=2500,
          level=0.0, rough=1.0, pits=(), ridges=(), scrapes=()):
    """Ground, rocks and lights. `focus` (x0, x1, y0, y1) is where the grid is fine (default: the footprints and
    10 m round them)."""
    if focus is None:
        focus = (min(r[0] for r in rects) - 10, max(r[1] for r in rects) + 10,
                 min(r[2] for r in rects) - 10, max(r[3] for r in rects) + 10)
    rnd = random.Random(seed)
    if craters is None:
        craters = []
        for _ in range(14):
            cx, cy = rnd.uniform(-extent, extent), rnd.uniform(-extent, extent)
            r = 0.3 + (1 - rnd.random()) ** -0.6 * 0.4
            if _inside(cx, cy, rects, 3.0 + r) > 0:
                craters.append((cx, cy, min(r, 5.0), min(r, 5.0) * 0.14))
    h = height_fn(rects, craters, level=level, tracks=tracks, rough=rough, pits=pits, ridges=ridges, scrapes=scrapes)
    xs = R.axis(-extent * 2.5, extent * 2.5, fine, coarse, [(focus[0], focus[1])])
    ys = R.axis(-extent * 2.5, extent * 2.5, fine, coarse, [(focus[2], focus[3])])
    xs = _thin(xs, -extent, extent, 2.0)
    ys = _thin(ys, -extent, extent, 2.0)
    R.ground_grid(h, xs, ys, M, disturb=lambda x, y: h.track(x, y)[1])

    def avoid(x, y):
        return _inside(x, y, rects, 0.6) <= 0.0 or any(pit_depth(x, y, p) > 0.0 for p in pits)

    R.rocks(h, rocks, focus, avoid, M, seed=seed, max_size=0.3)
    R.rocks(h, rocks // 8, (-extent * 1.5, extent * 1.5, -extent * 1.5, extent * 1.5), avoid, M, seed=seed + 5, max_size=0.9)
    lights()
    return h


def _thin(xs, a, b, far):
    """Beyond a..b, space the grid lines `far` apart."""
    out = []
    for x in xs:
        if a <= x <= b or not out or abs(x - out[-1]) >= far:
            out.append(x)
    if out[-1] != xs[-1]:
        out.append(xs[-1])
    return out


def lights(elev=11.0, azim=-35.0):
    R.sun(elev, azim, strength=5.0)
    es = R.sun(4.0, azim + 185.0, strength=0.05, name="earthshine", colour=(0.75, 0.85, 1.0), angle=2.0)
    es["night"] = True
    R.post(bloom=0.45)


def shoot(views, a):
    """Render the views {name: (camera, target, lens, night)}; `a` from args()."""
    os.makedirs(a.out, exist_ok=True)
    res = tuple(int(v) for v in a.res.split("x"))
    samples = 32 if a.quick else a.samples
    names = a.only.split(",") if a.only else list(views)
    for name in names:
        if name not in views:
            continue
        loc, tgt, lens, night = views[name]
        cam = R.camera(loc, tgt, lens, name=f"cam_{name}")
        R.render(os.path.join(a.out, f"{name}.png"), cam, res, samples, night=night, exposure=1.5 if night else 0.2)
        print("rendered", name, flush=True)
