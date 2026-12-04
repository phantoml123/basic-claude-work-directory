"""L17, cable run (docs/planet/17-buildings-by-component.md).

Power cables between buildings in a covered tray on low posts: a steel channel with a lid held down by clips,
on short posts with base plates bolted to small printed pads; bends where the run turns; at each end the cables
leave the tray in a flexible bundle and drop to the ground (or into a box).

Local frame: the run follows a polyline of (x, y) points at tray height H above z = 0.
"""
import math

from mathutils import Vector

import real as R

H = 0.55            # tray bottom above the ground
TW, TH = 0.32, 0.12  # tray width and depth


def FOOT(pts=((0.0, 0.0), (12.0, 0.0)), **_):
    xs = [p[0] for p in pts]
    ys = [p[1] for p in pts]
    return (min(xs) - 0.6, max(xs) + 0.6, min(ys) - 0.6, max(ys) + 0.6)


def VIEWS(**_):
    return {"day": ((9.0, -5.5, 1.6), (5.0, 0.0, 0.5), 30, False),
            "night": ((9.0, -5.5, 1.6), (5.0, 0.0, 0.5), 30, True)}


def build(M, pts=((0.0, 0.0), (12.0, 0.0)), spacing=2.4, ends=(True, True), name="cr"):
    P = [Vector((p[0], p[1], 0.0)) for p in pts]
    for i in range(len(P) - 1):
        a, b = P[i], P[i + 1]
        d = (b - a)
        ln = d.length
        d.normalize()
        s = Vector((-d.y, d.x, 0))
        # extend into the bend so the segments meet
        e0 = 0.0 if i == 0 else TW / 2
        e1 = 0.0 if i == len(P) - 2 else TW / 2
        a2, b2 = a - d * e0, b + d * e1

        def q(p, ss, zz):
            return p + s * ss + Vector((0, 0, zz))

        R.hull(f"{name}tb{i}", [q(p, ss, zz) for p in (a2, b2) for ss in (-TW / 2, TW / 2) for zz in (H, H + 0.012)], M["truss"], bev=0.003, seg=1)
        for sg in (-1, 1):
            R.hull(f"{name}ts{i}{sg}", [q(p, sg * ss, zz) for p in (a2, b2) for ss in (TW / 2 - 0.006, TW / 2) for zz in (H, H + TH)], M["truss"],
                   bev=0.002, seg=1)
        R.hull(f"{name}lid{i}", [q(p, ss, zz) for p in (a2, b2) for ss in (-TW / 2 - 0.02, TW / 2 + 0.02) for zz in (H + TH, H + TH + 0.01)],
               M["dark"], bev=0.003, seg=1)
        # cables, just visible under the lid's edge
        for k, off in enumerate((-0.08, 0.0, 0.08)):
            R.cyl(f"{name}c{i}{k}", q(a2, off, H + 0.05), q(b2, off, H + 0.05), 0.035, M["rubber"], verts=10)
        # posts and lid clips
        n = max(1, int(ln / spacing))
        for k in range(n + 1):
            p = a + d * (ln * k / n)
            if 0 < i and k == 0:
                continue
            R.hull(f"{name}p{i}{k}", [p + s * ss + d * dd + Vector((0, 0, zz)) for ss in (-0.04, 0.04) for dd in (-0.04, 0.04) for zz in (0.12, H)],
                   M["galv"], bev=0.006)
            R.hull(f"{name}pa{i}{k}", [p + s * ss + d * dd + Vector((0, 0, zz)) for ss in (-TW / 2 - 0.04, TW / 2 + 0.04) for dd in (-0.03, 0.03)
                                       for zz in (H - 0.05, H)], M["truss"], bev=0.004)
            R.hull(f"{name}pp{i}{k}", [p + s * ss + d * dd + Vector((0, 0, zz)) for ss in (-0.13, 0.13) for dd in (-0.13, 0.13) for zz in (0.1, 0.12)],
                   M["truss"], bev=0.004)
            R.hull(f"{name}pd{i}{k}", [p + s * ss + d * dd + Vector((0, 0, zz)) for ss in (-0.22, 0.22) for dd in (-0.22, 0.22) for zz in (-0.2, 0.1)],
                   M["printed"], bev=0.015)
            for sg in (-1, 1):
                R.hull(f"{name}cl{i}{k}{sg}", [p + s * (sg * ss) + d * dd + Vector((0, 0, zz)) for ss in (TW / 2 + 0.01, TW / 2 + 0.03)
                                               for dd in (-0.03, 0.03) for zz in (H + TH - 0.06, H + TH + 0.012)], M["steel"], bev=0.002)
    # the cables leave the tray at the ends and drop to the ground
    for j, (p, d) in enumerate(((P[0], (P[0] - P[1]).normalized()), (P[-1], (P[-1] - P[-2]).normalized()))):
        if not ends[j]:
            continue
        R.tube(f"{name}drop{j}", [p + Vector((0, 0, H + 0.05)), p + d * 0.35 + Vector((0, 0, H + 0.02)), p + d * 0.55 + Vector((0, 0, 0.2)),
                                  p + d * 0.6 + Vector((0, 0, -0.1))], 0.06, M["rubber"], bend=0.2)
        R.cyl(f"{name}gl{j}", p + d * 0.6 + Vector((0, 0, -0.05)), p + d * 0.6 + Vector((0, 0, 0.08)), 0.11, M["dark"], verts=16, bev=0.006)
