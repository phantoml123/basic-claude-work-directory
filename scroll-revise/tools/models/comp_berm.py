"""L15, berm (docs/planet/17-buildings-by-component.md).

A shielding berm round something that must not be seen from the rest of the base (a reactor core): an octagonal
ring of printed retaining walls leaning back against a regolith mound that falls away outside. Each wall segment
is a printed panel on a footing, with a coping and drainage-free weep slots (left where the printer paused) and
lifting anchors; the mound is shaped and pocked like the ground round it. Openings leave gaps for a road and a
pipe crossing, closed off by return walls.

Local frame: the berm is centred on the origin; side k faces outward at angle (k + 0.5) * 45 degrees.
"""
import math
import random

import bmesh
from mathutils import Vector, noise

import real as R

LEAN = 0.55     # how far a wall leans back (m per its height)


def FOOT(r=11.0, width=8.0, **_):
    e = r + width + 1.0
    return (-e, e, -e, e)


def VIEWS(r=11.0, h=4.5, **_):
    return {"day": ((r * 2.8, -r * 3.0, h * 2.6), (0.0, 0.0, h * 0.4), 26, False),
            "night": ((r * 2.8, -r * 3.0, h * 2.6), (0.0, 0.0, h * 0.4), 26, True),
            "inside": ((r * 0.55, -r * 0.45, 1.8), (-r * 0.5, r * 0.6, h * 0.6), 24, False)}


def side_pts(r, k):
    """The inner face's two ends at the ground, for side k of the octagon (apothem r)."""
    R0 = r / math.cos(math.pi / 8)
    a0 = k * math.pi / 4
    a1 = (k + 1) * math.pi / 4
    return Vector((R0 * math.cos(a0), R0 * math.sin(a0), 0.0)), Vector((R0 * math.cos(a1), R0 * math.sin(a1), 0.0))


def build(M, r=11.0, h=4.5, width=8.0, openings=(6,), seed=3):
    rnd = random.Random(seed)
    for k in range(8):
        if k in openings:
            continue
        a, b = side_pts(r, k)
        mid = (a + b) / 2
        out = Vector((mid.x, mid.y, 0)).normalized()
        t = (b - a).normalized()
        L = (b - a).length
        # the wall: a printed slab leaning back, on a footing, with a coping
        with R.group(f"wall{k}", matrix=R.frame_matrix(a, t, out, Vector((0, 0, 1)))):
            R.extrude(f"ft{k}", [(-0.6, -0.4), (1.6, -0.4), (1.6, 0.25), (-0.6, 0.25)], -0.2, L + 0.2, M["sinter"], bev=0.02)
            prof = [(0.0, 0.25), (0.55, 0.25), (0.55 + h * LEAN * 0.95, h), (h * LEAN, h), (h * LEAN - 0.06, h - 0.06)]
            R.extrude(f"pw{k}", prof, 0.02, L - 0.02, M["printed"], bev=0.02)
            R.extrude(f"cp{k}", [(h * LEAN - 0.1, h), (0.55 + h * LEAN * 0.95 + 0.12, h), (0.55 + h * LEAN * 0.95 + 0.12, h + 0.16),
                                 (h * LEAN - 0.1, h + 0.16)], -0.04, L + 0.04, M["sinter"], bev=0.015)
            for x in (L * 0.25, L * 0.5, L * 0.75):
                R.cyl(f"la{k}{x:.1f}", (x, h * LEAN + 0.2, h + 0.15), (x, h * LEAN + 0.2, h + 0.17), 0.05, M["dark"], verts=14)
            for j in range(3):
                x = L * (0.2 + 0.3 * j) + rnd.uniform(-0.3, 0.3)
                z = 0.9 + rnd.uniform(0, 0.4)
                R.box(f"ws{k}{j}", x - 0.15, x + 0.15, z * LEAN - 0.02, z * LEAN + 0.05, z - 0.03, z + 0.03, M["black"], bev=0.0)
    # return walls at the openings
    for k in openings:
        for end, sg in ((0, 1), (1, -1)):
            a, b = side_pts(r, k)
            p = a if end == 0 else b
            out = Vector((p.x, p.y, 0)).normalized()
            t = (b - a).normalized() * sg
            with R.group(f"ret{k}{end}", matrix=R.frame_matrix(p, out, t, Vector((0, 0, 1)))):
                R.extrude(f"rw{k}{end}", [(0.0, 0.25), (0.5, 0.25), (0.5, h), (0.0, h)], -0.2, width * 0.75, M["printed"], bev=0.02, axis="x")
    # the mound outside the walls
    mound(M, r, h, width, openings, rnd)


def mound(M, r, h, width, openings, rnd):
    bm = bmesh.new()
    na, nr = 160, 18
    R0 = r / math.cos(math.pi / 8)
    grid = []
    for i in range(na):
        ang = 2 * math.pi * i / na
        # apothem direction: distance from centre to the octagon's inner face at this angle
        k = int(ang // (math.pi / 4)) % 8
        rel = ang - (k + 0.5) * math.pi / 4
        r_face = r / math.cos(rel)
        row = []
        for j in range(nr + 1):
            f = j / nr
            dist = r_face + h * LEAN * 0.95 + 0.6 + f * width
            closed = k in openings
            top = h + 0.05
            z = top * (1 - f) ** 1.6 * (1.0 if not closed else 0.0) - 0.05
            q = Vector((math.cos(ang) * dist, math.sin(ang) * dist, 0))
            z += 0.18 * noise.noise(q * 0.35) + 0.05 * noise.noise(q * 2.1)
            row.append(bm.verts.new((q.x, q.y, max(z, -0.2))))
        grid.append(row)
    for i in range(na):
        k = int((2 * math.pi * i / na) // (math.pi / 4)) % 8
        if k in openings:
            continue
        for j in range(nr):
            a, b = grid[i][j], grid[(i + 1) % na][j]
            c, d = grid[(i + 1) % na][j + 1], grid[i][j + 1]
            bm.faces.new((a, b, c, d))
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])
    for f in bm.faces:
        if f.normal.z < 0:
            f.normal_flip()
    R.from_bm("mound", bm, M["regolith"], smooth=True, sharp=80)
