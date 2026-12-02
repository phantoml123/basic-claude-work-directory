"""Armour plating for the planet version's buildings: real geometry instead of painted-on panel lines.

Every big face of a shape is cut into plates (large and small, in the uneven, designed-looking way of spaceship
hulls), and each plate is a raised slab with chamfered edges, so there are true grooves between them that catch
the low Sun and throw thin shadows. Some plates are doubled (a raised panel inside a panel), some are left out to
show a recessed bay with pipes running through it, and some are vent grilles. Bands of a face can be turned into a
row of recessed, lit windows with mullions. The shape underneath turns dark, so the grooves and bays read dark.

    plate(obj, mats, seed=1)          # after the shape is built and placed
"""
import math
import random

import bpy
from mathutils import Vector

# material slots on every plating mesh
PLATE, UNDER, GLASS, STEEL, ALT = range(5)


class _Mesh:
    def __init__(self):
        self.v = []
        self.f = []
        self.mat = []
        self.tone = []

    def slab(self, pts, n, lift, chamfer, mat=PLATE, tone=0.5, sink=0.03):
        """A raised slab on the polygon pts (wound anticlockwise seen from outside), its top inset by chamfer."""
        c = sum(pts, Vector()) / len(pts)
        base = len(self.v)
        k = len(pts)
        for p in pts:
            self.v.append(p - n * sink)
        for p in pts:
            d = c - p
            ln = d.length
            self.v.append(p + (d * (min(chamfer, ln * 0.45) / ln) if ln > 1e-6 else d) + n * lift)
        self._face(list(range(base + k, base + 2 * k)), mat, tone)
        for i in range(k):
            j = (i + 1) % k
            self._face([base + i, base + j, base + k + j, base + k + i], mat, tone)

    def prism(self, a, b, r, up, sides=6, mat=STEEL, tone=0.5):
        """A pipe from a to b (radius r), its sides turned so one faces `up`."""
        ax = (b - a).normalized()
        s1 = up.cross(ax).normalized()
        s2 = ax.cross(s1)
        base = len(self.v)
        for p in (a, b):
            for i in range(sides):
                t = 2 * math.pi * (i + .5) / sides
                self.v.append(p + (s1 * math.cos(t) + s2 * math.sin(t)) * r)
        for i in range(sides):
            j = (i + 1) % sides
            self._face([base + i, base + j, base + sides + j, base + sides + i], mat, tone)
        self._face(list(range(base + sides - 1, base - 1, -1)), mat, tone)
        self._face(list(range(base + sides, base + 2 * sides)), mat, tone)

    def _face(self, idx, mat, tone):
        self.f.append(idx)
        self.mat.append(mat)
        self.tone.append(tone)


def _bilin(c, u, v):
    return c[0] * ((1 - u) * (1 - v)) + c[1] * (u * (1 - v)) + c[2] * (u * v) + c[3] * ((1 - u) * v)


class _Plater:
    def __init__(self, rnd, size, gap, lift, accent, recess, double, vent, windows, zfn, window_w):
        self.r = rnd
        self.smin, self.smax = size
        self.gap = gap
        self.lift = lift
        self.accent = accent
        self.p_recess, self.p_double, self.p_vent = recess, double, vent
        self.windows = windows
        self.z = zfn
        self.window_w = window_w
        self.m = _Mesh()

    # --- cutting a face into plates
    def split(self, rect, Lu, Lv, out, depth=0):
        u0, u1, v0, v1 = rect
        wu, wv = (u1 - u0) * Lu, (v1 - v0) * Lv
        target = self.r.uniform(self.smin, self.smax)
        if (wu <= target and wv <= target) or depth > 12:
            out.append(rect)
            return
        axis = "u" if wu >= wv else "v"
        if min(wu, wv) > target and self.r.random() < 0.3:
            axis = "v" if axis == "u" else "u"
        L = wu if axis == "u" else wv
        if L < self.smin * 1.2:
            axis = "v" if axis == "u" else "u"
            L = wu if axis == "u" else wv
            if L < self.smin * 1.2:
                out.append(rect)
                return
        f = self.r.choice((0.5, 0.5, 1 / 3, 2 / 3, 0.25, 0.75, 0.4, 0.6))
        lo = min(0.45, self.smin * 0.55 / L)
        f = min(max(f, lo), 1 - lo)
        if axis == "u":
            m = u0 + (u1 - u0) * f
            self.split((u0, m, v0, v1), Lu, Lv, out, depth + 1)
            self.split((m, u1, v0, v1), Lu, Lv, out, depth + 1)
        else:
            m = v0 + (v1 - v0) * f
            self.split((u0, u1, v0, m), Lu, Lv, out, depth + 1)
            self.split((u0, u1, m, v1), Lu, Lv, out, depth + 1)

    def quad(self, c, n, wall):
        """Plate the quad c = [p00, p10, p11, p01] (anticlockwise from outside)."""
        Lu = ((c[1] - c[0]).length + (c[2] - c[3]).length) / 2
        Lv = ((c[3] - c[0]).length + (c[2] - c[1]).length) / 2
        if min(Lu, Lv) < 0.22:
            return
        # first cut at the window bands (world heights), along whichever side climbs
        rects = [(0.0, 1.0, 0.0, 1.0, False)]
        if wall and self.windows:
            zs = [self.z(p) for p in c]
            dzu = ((zs[1] - zs[0]) + (zs[2] - zs[3])) / 2
            dzv = ((zs[3] - zs[0]) + (zs[2] - zs[1])) / 2
            along_v = abs(dzv) >= abs(dzu)
            dz = dzv if along_v else dzu
            if abs(dz) > 0.3:
                cuts = []
                for (z0, z1) in self.windows:
                    for zz in (z0, z1):
                        t = (zz - zs[0]) / dz
                        if 0.02 < t < 0.98:
                            cuts.append(t)
                cuts = sorted(set(cuts))
                edges = [0.0] + cuts + [1.0]
                rects = []
                for a, b in zip(edges, edges[1:]):
                    zm = zs[0] + dz * (a + b) / 2
                    win = any(z0 <= zm <= z1 for (z0, z1) in self.windows)
                    rects.append(((0.0, 1.0, a, b, win) if along_v else (a, b, 0.0, 1.0, win)))
                self._along_v = along_v
        for (u0, u1, v0, v1, win) in rects:
            if win:
                self.window_row(c, n, (u0, u1, v0, v1), Lu, Lv)
                continue
            plates = []
            self.split((u0, u1, v0, v1), Lu, Lv, plates)
            for p in plates:
                self.plate(c, n, p, Lu, Lv)

    def _corners(self, c, rect, Lu, Lv, inset):
        u0, u1, v0, v1 = rect
        du = min(inset / Lu, (u1 - u0) * 0.3)
        dv = min(inset / Lv, (v1 - v0) * 0.3)
        return [_bilin(c, u0 + du, v0 + dv), _bilin(c, u1 - du, v0 + dv), _bilin(c, u1 - du, v1 - dv), _bilin(c, u0 + du, v1 - dv)]

    def plate(self, c, n, rect, Lu, Lv):
        r = self.r
        u0, u1, v0, v1 = rect
        wu, wv = (u1 - u0) * Lu, (v1 - v0) * Lv
        small, big = min(wu, wv), max(wu, wv)
        mat = ALT if r.random() < self.accent else PLATE
        tone = r.random()
        lift = r.choice(self.lift)
        pts = self._corners(c, rect, Lu, Lv, self.gap / 2)
        roll = r.random()
        if small > 0.7 and big < 5.5 and roll < self.p_recess:
            # a recessed bay: a frame round the edge, pipes along it, the dark structure showing
            fw = 0.14
            outer = pts
            inner = self._corners(c, rect, Lu, Lv, self.gap / 2 + fw)
            for i in range(4):
                j = (i + 1) % 4
                self.m.slab([outer[i], outer[j], inner[j], inner[i]], n, lift + 0.04, 0.03, mat, tone)
            along_u = wu >= wv
            k = max(1, min(4, int(small / 0.38)))
            pr = min(0.13, small / (k * 3.2))
            for q in range(k):
                t = (q + 0.5) / k
                if along_u:
                    a = _bilin(c, u0 + (u1 - u0) * 0.04, v0 + (v1 - v0) * t)
                    b = _bilin(c, u1 - (u1 - u0) * 0.04, v0 + (v1 - v0) * t)
                else:
                    a = _bilin(c, u0 + (u1 - u0) * t, v0 + (v1 - v0) * 0.04)
                    b = _bilin(c, u0 + (u1 - u0) * t, v1 - (v1 - v0) * 0.04)
                self.m.prism(a + n * pr, b + n * pr, pr, n, mat=STEEL)
            return
        if small > 0.5 and roll < self.p_recess + self.p_vent:
            # a vent grille: slats across the plate on a dark floor
            self.m.slab(pts, n, 0.015, 0.0, UNDER, tone)
            along_u = wu >= wv
            nslat = max(3, int(big / 0.16))
            for q in range(1, nslat):
                t = q / nslat
                if along_u:
                    sl = (u0 + (u1 - u0) * (t - 0.18 / nslat), u0 + (u1 - u0) * (t + 0.18 / nslat), v0, v1)
                else:
                    sl = (u0, u1, v0 + (v1 - v0) * (t - 0.18 / nslat), v0 + (v1 - v0) * (t + 0.18 / nslat))
                self.m.slab(self._corners(c, sl, Lu, Lv, 0.08), n, lift * 0.7, 0.0, mat, tone)
            return
        self.m.slab(pts, n, lift, min(0.07, small * 0.12), mat, tone)
        if small > 0.9 and roll < self.p_recess + self.p_vent + self.p_double:
            # a panel within the panel
            inner = self._corners(c, rect, Lu, Lv, self.gap / 2 + r.uniform(0.18, 0.32))
            self.m.slab([p + n * lift for p in inner], n, r.choice((0.025, 0.04)), 0.02, mat, tone)

    def window_row(self, c, n, rect, Lu, Lv):
        """Recessed lit windows between mullions, with a sill and a header."""
        u0, u1, v0, v1 = rect
        along_v = getattr(self, "_along_v", True)
        # the band runs along the side that doesn't climb
        L = (u1 - u0) * Lu if along_v else (v1 - v0) * Lv
        H = (v1 - v0) * Lv if along_v else (u1 - u0) * Lu
        k = max(1, round(L / self.window_w))
        mull = 0.34 / L
        sill = min(0.32, H * 0.22) / H
        lift = max(self.lift) + 0.05

        def sub(a, b, s, t):  # a..b along the band, s..t across it (0 = bottom)
            if along_v:
                return (u0 + (u1 - u0) * a, u0 + (u1 - u0) * b, v0 + (v1 - v0) * s, v0 + (v1 - v0) * t)
            return (u0 + (u1 - u0) * s, u0 + (u1 - u0) * t, v0 + (v1 - v0) * a, v0 + (v1 - v0) * b)

        g = self.gap / 2
        self.m.slab(self._corners(c, sub(0, 1, 0, sill), Lu, Lv, g), n, lift, 0.04, PLATE, 0.3)
        self.m.slab(self._corners(c, sub(0, 1, 1 - sill, 1), Lu, Lv, g), n, lift, 0.04, PLATE, 0.3)
        for q in range(k + 1):
            a = q / k
            self.m.slab(self._corners(c, sub(max(0, a - mull / 2), min(1, a + mull / 2), sill, 1 - sill), Lu, Lv, 0.01), n, lift * 0.9, 0.03, PLATE, 0.3)
            if q < k:
                self.m.slab(self._corners(c, sub(a, a + 1 / k, sill, 1 - sill), Lu, Lv, 0.0), n, 0.03, 0.0, GLASS, 0.5)

    def ngon(self, pts, n):
        """A flat face with more than four corners: a rim of plates round the edge, a grid of plates inside."""
        k = len(pts)
        c = sum(pts, Vector()) / k
        rim = self.r.uniform(0.45, 0.8)
        # inset polygon (convex): each corner moved in along its bisector
        inner = []
        for i in range(k):
            a, p, b = pts[i - 1], pts[i], pts[(i + 1) % k]
            e1 = (p - a).normalized()
            e2 = (b - p).normalized()
            in1 = n.cross(e1).normalized()
            in2 = n.cross(e2).normalized()
            bis = (in1 + in2)
            if bis.length < 1e-6:
                bis = in1
            bis.normalize()
            cosh = max(0.3, bis.dot(in1))
            d = rim / cosh
            q = p + bis * d
            if (q - c).dot(p - c) < 0 or (c - p).length < d * 1.05:
                q = p + (c - p) * 0.5
            inner.append(q)
        for i in range(k):
            j = (i + 1) % k
            self.quad([pts[i], pts[j], inner[j], inner[i]], n, False)
        # inside: rectangles along the longest edge, kept where they fit
        best = max(range(k), key=lambda i: (inner[(i + 1) % k] - inner[i]).length)
        ux = (inner[(best + 1) % k] - inner[best]).normalized()
        vy = n.cross(ux).normalized()
        P2 = [((p - c).dot(ux), (p - c).dot(vy)) for p in inner]
        xs = [p[0] for p in P2]
        ys = [p[1] for p in P2]
        x0, x1, y0, y1 = min(xs), max(xs), min(ys), max(ys)
        if x1 - x0 < 0.6 or y1 - y0 < 0.6:
            return
        corners = [c + ux * x0 + vy * y0, c + ux * x1 + vy * y0, c + ux * x1 + vy * y1, c + ux * x0 + vy * y1]

        def inside(q):
            x, y = (q - c).dot(ux), (q - c).dot(vy)
            s = None
            for i in range(k):
                ax, ay = P2[i]
                bx, by = P2[(i + 1) % k]
                cr = (bx - ax) * (y - ay) - (by - ay) * (x - ax)
                if abs(cr) < 1e-9:
                    continue
                if s is None:
                    s = cr > 0
                elif (cr > 0) != s:
                    return False
            return True

        Lu, Lv = x1 - x0, y1 - y0
        rects = []
        self.split((0.0, 1.0, 0.0, 1.0), Lu, Lv, rects)
        for rc in rects:
            q = self._corners(corners, rc, Lu, Lv, self.gap / 2)
            if all(inside(p) for p in q):
                self.plate(corners, n, rc, Lu, Lv)


def plate(obj, mats, seed=1, size=(1.1, 3.4), gap=0.06, lift=(0.06, 0.09, 0.13), accent=0.05, recess=0.06,
          double=0.14, vent=0.04, windows=(), window_w=1.7, skip=None, under=True, alt=None):
    """Cover obj's faces with plates (a new mesh parented to obj). obj's own material is used for the plates;
    `alt` (default: the matching contrast tone) for a share of them; obj itself turns dark underneath.
    windows: world-height bands [(z0, z1)] that become rows of lit windows on the walls.
    skip(centre_world, normal_world) -> True leaves a face bare."""
    bpy.context.view_layer.update()
    me = obj.data
    mw = obj.matrix_world
    nmw = mw.to_3x3()
    rnd = random.Random(seed)
    base_mat = me.materials[0] if me.materials else mats["hull_l"]
    if alt is None:
        alt = mats["hull_d"] if base_mat == mats.get("hull_l") else mats["hull_l"]
    pl = _Plater(rnd, size, gap, lift, accent, recess, double, vent, list(windows), lambda p: (mw @ p).z, window_w)
    for poly in me.polygons:
        pts = [me.vertices[i].co.copy() for i in poly.vertices]
        n = poly.normal.copy()
        nw = (nmw @ n).normalized()
        if nw.z < -0.75:
            continue
        if skip and skip(mw @ (sum(pts, Vector()) / len(pts)), nw):
            continue
        wall = abs(nw.z) < 0.6
        if len(pts) == 4:
            pl.quad(pts, n, wall)
        elif len(pts) == 3:
            # a corner triangle: one plate
            pl.m.slab(pts, n, min(pl.lift), 0.02, PLATE, rnd.random())
        else:
            pl.ngon(pts, n)
    m = pl.m
    if not m.f:
        return None
    pm = bpy.data.meshes.new(obj.name + "_plates")
    pm.from_pydata([tuple(v) for v in m.v], [], m.f)
    pm.update()
    for s in (base_mat, mats["under"], mats["glass"], mats["steel"], alt):
        pm.materials.append(s)
    pm.polygons.foreach_set("material_index", m.mat)
    at = pm.attributes.new("tone", "FLOAT", "FACE")
    at.data.foreach_set("value", m.tone)
    po = bpy.data.objects.new(obj.name + "_plates", pm)
    bpy.context.scene.collection.objects.link(po)
    po.parent = obj
    po.matrix_parent_inverse.identity()
    if under:
        obj.data.materials.clear()
        obj.data.materials.append(mats["under"])
    return po


_opts = {}


def options(obj, **kw):
    """Settings for one object's plating when plate_all reaches it (windows, size, skip...)."""
    _opts[obj.name] = kw
    return obj


def plate_all(mats, kinds=("hull_l", "hull_d"), min_size=1.4, seed=1, **kw):
    """Plate every object made of one of the hull materials that's big enough to carry plates."""
    bpy.context.view_layer.update()
    want = {mats[k] for k in kinds}
    objs = [o for o in bpy.context.scene.objects if o.type == "MESH" and o.data.materials and o.data.materials[0] in want
            and not o.name.endswith("_plates") and max(o.dimensions) >= min_size and o.get("no_plates") is None]
    for i, o in enumerate(objs):
        d = max(o.dimensions)
        if d < 4:
            sz = (0.45, 1.2)
        elif d < 12:
            sz = (0.8, 2.4)
        else:
            sz = (1.1, 3.4)
        opts = dict(size=sz)
        opts.update(kw)
        opts.update(_opts.get(o.name, {}))
        if opts.pop("off", False):
            continue
        plate(o, mats, seed=seed * 1000 + i, **opts)
