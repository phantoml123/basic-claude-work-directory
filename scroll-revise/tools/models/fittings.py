"""Small fittings every component uses: railings, stairs, platforms, ladders, floodlamps, beacons, junction boxes.
Real sizes: railings 1.05 m high, stair risers about 0.18 m and goings 0.25 m, ladder rungs 0.3 m apart."""
import math

from mathutils import Matrix, Vector

import real as R


def _v(p):
    return Vector(p) if len(p) == 3 else Vector((p[0], p[1], 0.0))


def railing(name, pts, z, M, height=1.05, spacing=1.2, toe=True, closed=False, parent=None):
    """A guard rail along a polyline of (x, y) at deck level z: posts, top and middle rails, toe board."""
    pts = [Vector((p[0], p[1], z)) for p in pts]
    if closed:
        pts = pts + [pts[0]]
    for i in range(len(pts) - 1):
        a, b = pts[i], pts[i + 1]
        n = max(1, round((b - a).length / spacing))
        for k in range(n + (1 if i == len(pts) - 2 and not closed else 0)):
            p = a + (b - a) * (k / n)
            R.cyl(f"{name}p{i}_{k}", p, p + Vector((0, 0, height)), 0.022, M["truss"], parent, verts=10)
        if toe:
            d = (b - a).normalized()
            s = Vector((-d.y, d.x, 0)) * 0.006
            R.hull(f"{name}t{i}", [a + s, a - s, b + s, b - s, a + s + Vector((0, 0, 0.1)), a - s + Vector((0, 0, 0.1)),
                                   b + s + Vector((0, 0, 0.1)), b - s + Vector((0, 0, 0.1))], M["truss"], parent, bev=0.002, seg=1)
    R.tube(f"{name}top", [p + Vector((0, 0, height)) for p in pts], 0.022, M["truss"], parent, bend=0.06)
    R.tube(f"{name}mid", [p + Vector((0, 0, height * 0.52)) for p in pts], 0.015, M["truss"], parent, bend=0.06)


def platform(name, x0, x1, y0, y1, z, M, legs=False, parent=None):
    """A grating deck in a channel frame, optionally on four posts down to the ground."""
    R.box(f"{name}g", x0, x1, y0, y1, z - 0.04, z, M["grate"], parent, bev=0.004, seg=1)
    t = 0.07
    for (a, b, c, d) in ((x0, x1, y0, y0 + t), (x0, x1, y1 - t, y1), (x0, x0 + t, y0, y1), (x1 - t, x1, y0, y1)):
        R.box(f"{name}f{a}{c}", a, b, c, d, z - 0.16, z, M["truss"], parent, bev=0.006, seg=1)
    if legs:
        for (x, y) in ((x0 + 0.08, y0 + 0.08), (x1 - 0.08, y0 + 0.08), (x0 + 0.08, y1 - 0.08), (x1 - 0.08, y1 - 0.08)):
            R.box(f"{name}l{x}{y}", x - 0.06, x + 0.06, y - 0.06, y + 0.06, -0.1, z - 0.16, M["truss"], parent, bev=0.008)
            R.box(f"{name}lp{x}{y}", x - 0.15, x + 0.15, y - 0.15, y + 0.15, -0.1, 0.03, M["steel"], parent, bev=0.005)


def stair(name, top, direction, z_bottom, M, width=1.0, rails=(True, True), parent=None):
    """A steel stair from `top` (x, y, z: middle of the top nosing) going down along `direction` (x, y) to
    z_bottom: channel stringers, grating treads, handrails."""
    top = Vector(top)
    d = Vector((direction[0], direction[1], 0)).normalized()
    s = Vector((-d.y, d.x, 0))
    rise = top.z - z_bottom
    n = max(2, math.ceil(rise / 0.185))
    r, g = rise / n, 0.25
    run = g * (n - 1)
    bottom = top + d * run - Vector((0, 0, rise - r))
    for k in range(n - 1):
        c = top + d * (g * k + g / 2) - Vector((0, 0, r * (k + 1)))
        q = [c + s * (width / 2 - 0.06) * a + d * (g / 2 - 0.01) * b for a in (-1, 1) for b in (-1, 1)]
        R.hull(f"{name}tr{k}", q + [p - Vector((0, 0, 0.035)) for p in q], M["grate"], parent, bev=0.004, seg=1)
    up = Vector((0, 0, 1))
    for side in (-1, 1):
        o = s * side * width / 2
        a = top + o + Vector((0, 0, 0.05)) - d * 0.05
        b = bottom + o + d * (g + 0.1) - Vector((0, 0, r + 0.05))
        R.sweep(f"{name}st{side}", [(-0.02, -0.11), (0.02, -0.11), (0.02, 0.11), (-0.02, 0.11)], a, b, M["truss"],
                up=up, parent=parent, bev=0.004, seg=1)
        if rails[(side + 1) // 2]:
            h = Vector((0, 0, 0.95))
            posts = [a + d * 0.1, (a + b) / 2, b - d * 0.15]
            for i, p in enumerate(posts):
                R.cyl(f"{name}rp{side}{i}", p, p + h, 0.02, M["truss"], parent, verts=10)
            R.tube(f"{name}rt{side}", [p + h for p in posts], 0.02, M["truss"], parent, bend=0.05)
            R.tube(f"{name}rm{side}", [p + h * 0.5 for p in posts], 0.014, M["truss"], parent, bend=0.05)
    return bottom


def ladder(name, base, z1, facing, M, cage=True, parent=None):
    """A fixed ladder at `base` (x, y, z0) up to z1, its climbing side toward `facing` (x, y), with a safety cage
    from 2.2 m up."""
    base = Vector(base)
    f = Vector((facing[0], facing[1], 0)).normalized()
    s = Vector((-f.y, f.x, 0))
    for side in (-1, 1):
        p = base + s * 0.22 * side
        R.cyl(f"{name}r{side}", p, Vector((p.x, p.y, z1 + 1.0)), 0.025, M["truss"], parent, verts=10)
    z = base.z + 0.3
    k = 0
    while z < z1:
        R.cyl(f"{name}g{k}", base + s * 0.22 + Vector((0, 0, z - base.z)), base - s * 0.22 + Vector((0, 0, z - base.z)),
              0.016, M["steel"], parent, verts=8)
        z += 0.3
        k += 1
    if cage and z1 - base.z > 3.0:
        z, k = base.z + 2.2, 0
        while z < z1 + 1.0:
            hoop = [base + (s * math.cos(a) * 0.36 + f * (math.sin(a) * 0.36 + 0.36)) + Vector((0, 0, z - base.z))
                    for a in [math.pi * i / 10 for i in range(-1, 12)]]
            R.tube(f"{name}h{k}", hoop, 0.012, M["truss"], parent, bend=0.02)
            z += 0.9
            k += 1
        for i, a in enumerate((0.15, 0.5, 0.85)):
            ang = math.pi * a
            p = base + s * math.cos(ang) * 0.36 + f * (math.sin(ang) * 0.36 + 0.36)
            R.cyl(f"{name}cb{i}", p + Vector((0, 0, 2.2)), Vector((p.x, p.y, z1 + 1.0)), 0.01, M["truss"], parent, verts=6)


def floodlamp(name, loc, aim, M, energy=900, size_deg=100, parent=None, pair=False):
    """A finned LED floodlamp on a bracket, aimed along `aim`, with its spot light (night only)."""
    loc, aim = Vector(loc), Vector(aim).normalized()
    q = Vector((0, -1, 0)).rotation_difference(aim)
    H = R.empty(f"{name}H", Matrix.Translation(loc) @ q.to_matrix().to_4x4(), parent)
    R.rbox(f"{name}c", -0.2, 0.2, -0.07, 0.07, -0.13, 0.13, M["dark"], H, radius=0.025, seg=3)
    R.box(f"{name}l", -0.17, 0.17, -0.078, -0.07, -0.1, 0.1, M["alu"], H, bev=0)
    for i in range(4):
        for j in range(2):
            R.sphere(f"{name}d{i}{j}", 0.016, (-0.12 + i * 0.08, -0.078, -0.04 + j * 0.08), M["led"], H, segs=10)
    R.box(f"{name}g", -0.175, 0.175, -0.088, -0.082, -0.105, 0.105, M["glass"], H, bev=0)
    for k in range(7):
        x = -0.18 + k * 0.06
        R.box(f"{name}f{k}", x - 0.004, x + 0.004, 0.07, 0.13, -0.11, 0.11, M["fins_hs"], H, bev=0.001, seg=1)
    for sx in (-1, 1):
        R.box(f"{name}y{sx}", sx * 0.215 - 0.012, sx * 0.215 + 0.012, -0.03, 0.03, -0.04, 0.04, M["dark"], H, bev=0.003)
    R.spot(f"{name}L", (0, -0.12, 0), (0, -1, 0), energy, size_deg=size_deg, blend=0.6, radius=0.12, parent=H)
    return H


def beacon(name, loc, M, parent=None, size=1.0):
    """A red obstruction light: a short stalk, a base and a glowing dome."""
    loc = Vector(loc)
    R.cyl(f"{name}s", loc, loc + Vector((0, 0, 0.12 * size)), 0.03 * size, M["dark"], parent, verts=12)
    R.cyl(f"{name}b", loc + Vector((0, 0, 0.12 * size)), loc + Vector((0, 0, 0.16 * size)), 0.06 * size, M["dark"], parent,
          verts=16, bev=0.003)
    R.sphere(f"{name}d", 0.05 * size, loc + Vector((0, 0, 0.16 * size)), M["red"], parent, segs=16, half=True)


def junction_box(name, x0, x1, z0, z1, y_face, M, depth=0.18, outward=-1, parent=None, light=True):
    """A wall-mounted enclosure (on a face at y = y_face, standing out toward `outward` y) with a lid, screws and
    a status light."""
    y1 = y_face + outward * depth
    ya, yb = sorted((y_face, y1))
    R.rbox(f"{name}b", x0, x1, ya, yb, z0, z1, M["dark"], parent, radius=0.012, seg=3)
    yl = y1 + outward * 0.012
    la, lb = sorted((y1, yl))
    R.rbox(f"{name}l", x0 + 0.02, x1 - 0.02, la, lb, z0 + 0.02, z1 - 0.02, M["dark"], parent, radius=0.006, seg=2)
    for (x, z) in ((x0 + 0.045, z0 + 0.045), (x1 - 0.045, z0 + 0.045), (x0 + 0.045, z1 - 0.045), (x1 - 0.045, z1 - 0.045)):
        R.cyl(f"{name}s{x}{z}", (x, yl, z), (x, yl + outward * 0.006, z), 0.008, M["steel"], parent, verts=10)
    if light:
        R.cyl(f"{name}st", (x1 - 0.07, yl, z1 - 0.08), (x1 - 0.07, yl + outward * 0.006, z1 - 0.08), 0.007, M["status"], parent,
              verts=10)


def arc(c, r, a0, a1, z=0.0, step=0.25):
    """Points along an arc (angles in radians) about centre c (x, y), about `step` metres apart."""
    n = max(2, int(abs(a1 - a0) * r / step) + 1)
    return [(c[0] + r * math.cos(a0 + (a1 - a0) * i / (n - 1)), c[1] + r * math.sin(a0 + (a1 - a0) * i / (n - 1)), z)
            for i in range(n)]


def ring_platform(name, c, r_in, r_out, a0, a1, z, M, rail=True, parent=None):
    """A curved grating platform round a cylinder (centre c), from angle a0 to a1, with an edge beam, brackets
    to the shell and a railing on its outer edge."""
    outer = arc(c, r_out, a0, a1, step=0.2)
    inner = arc(c, r_in, a0, a1, step=0.2)
    R.extrude(f"{name}g", [(p[0], p[1]) for p in outer + inner[::-1]], z - 0.04, z, M["grate"], axis="z", parent=parent,
              bev=0.004, seg=1)
    R.tube(f"{name}e", [(p[0], p[1], z - 0.09) for p in arc(c, r_out - 0.03, a0, a1, step=0.2)], 0.05, M["truss"], parent, bend=0.05)
    n = max(2, int(abs(a1 - a0) * r_out / 1.6) + 1)
    for i in range(n):
        a = a0 + (a1 - a0) * i / (n - 1)
        d = Vector((math.cos(a), math.sin(a), 0))
        t = Vector((-d.y, d.x, 0)) * 0.012
        p_in = Vector((c[0], c[1], 0)) + d * r_in
        p_out = Vector((c[0], c[1], 0)) + d * (r_out - 0.05)
        R.hull(f"{name}b{i}", [p + t * s + Vector((0, 0, zz)) for s in (-1, 1) for (p, zz) in
                               ((p_in, z - 0.04), (p_out, z - 0.04), (p_in, z - 0.7))], M["truss"], parent, bev=0.003, seg=1)
    if rail:
        railing(f"{name}r", [(p[0], p[1]) for p in arc(c, r_out - 0.04, a0, a1, step=0.6)], z, M, parent=parent)
