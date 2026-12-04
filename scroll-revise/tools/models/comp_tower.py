"""The Outpost Hub's tower (docs/planet/17-buildings-by-component.md).

On the service block's base (skirt, lower wall, cornice), a chamfered square shaft rises in storeys marked by
shadow-line grooves: recessed window strips on alternate storeys, louvred vents between, dark piers up the
chamfered corners. On top, a control level whose glazing leans outward, ringed by mullions, glowing softly
behind; then a coping, a roof with an antenna crown (a lattice mast with dishes and whips) and beacons.

Local frame: the tower is centred on the origin.
"""
import math

from mathutils import Vector

import real as R
import fittings as F
import comp_service_block as SB
import comp_wing_end as WE

HALF = 6.0
K = 1.4
SHAFT = (6.3, 34.0)
STOREY = 4.0


def FOOT(**_):
    return (-HALF, HALF, -HALF, HALF)


VIEWS = {
    "day": ((30.0, -38.0, 4.0), (0.0, 0.0, 18.0), 26, False),
    "night": ((30.0, -38.0, 4.0), (0.0, 0.0, 18.0), 26, True),
    "top": ((14.0, -16.0, 40.0), (0.0, 0.0, 37.0), 28, False),
}


def build(M, half=HALF, height=SHAFT[1]):
    rect = (-half, half, -half, half)
    SB.base(M, rect, K, airlock_face="front", seed=8)
    z0, z1 = SHAFT[0], height
    srect = (-half + 0.5, half - 0.5, -half + 0.5, half - 0.5)
    shaft = R.hull("shaft", SB.ring(0.0, z0 - 0.02, srect, K) + SB.ring(0.0, z1, srect, K), M["shaft"], bev=0.03, seg=3)
    floors = [z0 + STOREY * i for i in range(1, int((z1 - z0) / STOREY) + 1) if z0 + STOREY * i < z1 - 1.0]
    for i, (nm, o, u, n, ln) in enumerate(SB.faces(srect, K)):
        frame = WE.face_matrix(o, u, n)
        S = R.empty(f"sf_{nm}", frame)
        for zf in floors:
            R.cutter("shaft_cut", f"gr{nm}{zf}", [(x, y, z) for x in (-0.3, ln + 0.3) for y in (-0.3, 0.035) for z in (zf, zf + 0.05)], S)
        if ln < 3.0:
            # a dark pier up the chamfered corner
            R.hull(f"cp{nm}", [(x, y, z) for x in (0.15, ln - 0.15) for y in (0.05, -0.18) for z in (z0, z1 - 0.2)] +
                   [(x, -0.24, z) for x in (0.27, ln - 0.27) for z in (z0 + 0.05, z1 - 0.25)], M["dark"], S, bev=0.012, seg=2)
            continue
        with R.group(f"sd_{nm}", matrix=frame):
            for k, zf in enumerate([z0] + floors):
                if zf + STOREY > z1 + 0.1:
                    break
                if k % 2 == 0:
                    wz0, wz1 = zf + 1.3, zf + 2.6
                    WE.strip_windows(f"w{k}", 0.9, ln - 0.9, wz0, wz1, 0.0, -1, M)
                else:
                    for j, xv in enumerate((ln * 0.25, ln * 0.5, ln * 0.75)):
                        WE.louvre(f"v{k}{j}", xv, zf + 1.6, 0.6, 0.5, 0.0, -1, M)
        for k, zf in enumerate([z0] + floors):
            if zf + STOREY > z1 + 0.1:
                break
            if k % 2 == 0:
                R.cutter("shaft_cut", f"ws{nm}{k}", [(x, y, z) for x in (0.9, ln - 0.9) for y in (-0.3, 0.5)
                                                     for z in (zf + 1.3, zf + 2.6)], S)
            else:
                for j, xv in enumerate((ln * 0.25, ln * 0.5, ln * 0.75)):
                    R.cutter("shaft_cut", f"vs{nm}{k}{j}", [(x, y, z) for x in (xv - 0.3, xv + 0.3) for y in (-0.2, 0.12)
                                                            for z in (zf + 1.35, zf + 1.85)], S)
    R.cut(shaft, "shaft_cut")
    # ------------------------------------------------------------------ control level
    zc0, zc1 = z1, z1 + 4.6
    R.hull("sill", SB.ring(0.0, zc0 - 0.02, srect, K) + SB.ring(0.25, zc0 + 0.5, srect, K) + SB.ring(0.0, zc0 + 0.5, srect, K),
           M["dark"], bev=0.015, seg=2)
    gb, gt = (0.15, zc0 + 0.55), (0.85, zc1 - 0.55)
    R.hull("glowcore", SB.ring(gb[0] - 0.35, gb[1], srect, K) + SB.ring(gt[0] - 0.35, gt[1], srect, K), M["backlight"], bev=0)
    R.hull("frostcore", SB.ring(gb[0] - 0.12, gb[1], srect, K) + SB.ring(gt[0] - 0.12, gt[1], srect, K), M["frost"], bev=0)
    outer = R.hull("glazing", SB.ring(gb[0], gb[1], srect, K) + SB.ring(gt[0], gt[1], srect, K), M["glass"], bev=0)
    R.cutter("glaze_cut", "in", SB.ring(gb[0] - 0.03, gb[1] - 0.1, srect, K) + SB.ring(gt[0] - 0.03, gt[1] + 0.1, srect, K))
    R.cut(outer, "glaze_cut")
    pb = SB.plan(gb[0], *srect, K)
    pt = SB.plan(gt[0], *srect, K)
    for i in range(8):
        b0, b1 = Vector((*pb[i], gb[1])), Vector((*pb[(i + 1) % 8], gb[1]))
        t0, t1 = Vector((*pt[i], gt[1])), Vector((*pt[(i + 1) % 8], gt[1]))
        m = max(1, round((b1 - b0).length / 1.3))
        for j in range(m + 1):
            f = j / m
            p, q = b0.lerp(b1, f), t0.lerp(t1, f)
            tan = (b1 - b0).normalized() * 0.04
            nrm = Vector(((b1 - b0).y, -(b1 - b0).x, 0)).normalized() * 0.08
            R.hull(f"mul{i}{j}", [p + tan * s + nrm * d for s in (-1, 1) for d in (-0.02, 1)] +
                   [q + tan * s + nrm * d for s in (-1, 1) for d in (-0.02, 1)], M["dark"], bev=0.004, seg=1)
        # a transom half way up
        R.hull(f"tran{i}", [b0.lerp(t0, 0.5) + Vector((0, 0, dz)) + Vector(((b1 - b0).y, -(b1 - b0).x, 0)).normalized() * d
                            for dz in (-0.04, 0.04) for d in (-0.02, 0.07)] +
               [b1.lerp(t1, 0.5) + Vector((0, 0, dz)) + Vector(((b1 - b0).y, -(b1 - b0).x, 0)).normalized() * d
                for dz in (-0.04, 0.04) for d in (-0.02, 0.07)], M["dark"], bev=0.003, seg=1)
    R.hull("head", SB.ring(gt[0] + 0.05, zc1 - 0.6, srect, K) + SB.ring(gt[0] + 0.25, zc1 - 0.1, srect, K) +
           SB.ring(gt[0] + 0.05, zc1 + 0.6, srect, K), M["pier"], bev=0.02, seg=3)
    R.hull("coping", SB.ring(gt[0] + 0.1, zc1 + 0.58, srect, K) + SB.ring(gt[0] + 0.1, zc1 + 0.72, srect, K), M["dark"], bev=0.01, seg=2)
    zr = zc1 + 0.72
    # lamps under the control level, aimed down the faces
    for (nm, o, u, n, ln) in SB.faces(srect, K):
        if ln >= 3.0:
            p = o + u * ln / 2 + n * 0.55
            F.floodlamp(f"tl{nm}", (p.x, p.y, zc0 - 0.3), (n.x * 0.25, n.y * 0.25, -1.0), M, energy=1600, size_deg=60)
            R.box(f"tlb{nm}", *sorted((p.x, p.x - n.x * 0.55)), *sorted((p.y, p.y - n.y * 0.55)), zc0 - 0.12, zc0 - 0.05, M["dark"], bev=0.004) \
                if abs(n.x) > 0.9 or abs(n.y) > 0.9 else None
    # ------------------------------------------------------------------ antenna crown
    mast(M, (0.0, 0.0, zr), 9.0)
    for (x, y) in SB.plan(gt[0], *srect, K):
        F.beacon(f"b{x:.1f}{y:.1f}", (x * 0.95, y * 0.95, zr), M)
    for (x, y, h) in ((-3.0, 2.6, 3.5), (3.2, -2.4, 2.8), (2.8, 3.0, 4.2)):
        R.box(f"wb{x}", x - 0.15, x + 0.15, y - 0.15, y + 0.15, zr, zr + 0.15, M["dark"], bev=0.01)
        R.cyl(f"ww{x}", (x, y, zr + 0.15), (x, y, zr + h), 0.015, M["steel"], verts=8, r1=0.006)
    dish(M, "d1", (-2.4, -2.2, zr), 1.1, 200.0, 25.0)
    dish(M, "d2", (2.6, 0.6, zr), 0.8, 40.0, 35.0)


def mast(M, base, h, w=0.9):
    """A square lattice mast: four legs, horizontals and diagonals, a platform part way up, a beacon on top."""
    base = Vector(base)
    R.box("mastbase", base.x - w, base.x + w, base.y - w, base.y + w, base.z, base.z + 0.3, M["dark"], bev=0.02)
    legs = [Vector((sx * w / 2, sy * w / 2, 0)) for (sx, sy) in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
    top = h
    for i, l in enumerate(legs):
        R.cyl(f"leg{i}", base + l + Vector((0, 0, 0.3)), base + l * 0.55 + Vector((0, 0, top)), 0.045, M["truss"], verts=10)
    n = 7
    for k in range(n + 1):
        f = k / n
        z = 0.3 + (top - 0.3) * f
        s = 1 - 0.45 * f
        for i in range(4):
            a, b = legs[i] * s, legs[(i + 1) % 4] * s
            R.cyl(f"h{k}{i}", base + a + Vector((0, 0, z)), base + b + Vector((0, 0, z)), 0.02, M["truss"], verts=8)
            if k < n:
                f2 = (k + 1) / n
                z2 = 0.3 + (top - 0.3) * f2
                s2 = 1 - 0.45 * f2
                R.cyl(f"d{k}{i}", base + a + Vector((0, 0, z)), base + legs[(i + 1) % 4] * s2 + Vector((0, 0, z2)), 0.015, M["truss"], verts=6)
    R.cyl("mtop", base + Vector((0, 0, top)), base + Vector((0, 0, top + 1.6)), 0.04, M["steel"], verts=10)
    F.beacon("mastbeacon", base + Vector((0, 0, top + 1.6)), M, size=1.3)
    for k, z in enumerate((top * 0.55, top * 0.8)):
        for a in (0.4, 2.5, 4.4):
            d = Vector((math.cos(a), math.sin(a), 0))
            p = base + d * 0.4 * (1 - 0.45 * z / top) + Vector((0, 0, z))
            R.cyl(f"pan{k}{a}", p, p + d * 0.25, 0.02, M["steel"], verts=8)
            R.rbox(f"pnl{k}{a}", -0.12, 0.12, -0.04, 0.04, -0.45, 0.45, M["dark"], R.empty(f"pnE{k}{a}", R.place_matrix(p + d * 0.3,
                   math.degrees(a) + 90)), radius=0.02, seg=2)


def dish(M, name, base, r, az, el):
    """A small dish on a pedestal: yoke, reflector, feed on struts."""
    base = Vector(base)
    R.cyl(f"{name}p", base, base + Vector((0, 0, 1.0)), 0.14, M["dark"], verts=16, bev=0.01)
    R.cyl(f"{name}pb", base, base + Vector((0, 0, 0.08)), 0.35, M["dark"], verts=16, bev=0.01)
    E = R.empty(f"{name}E", R.place_matrix(base + Vector((0, 0, 1.15)), az))
    E2 = R.empty(f"{name}E2", None, E)
    E2.rotation_euler = (math.radians(90 - el), 0, 0)
    R.box(f"{name}y", -0.25, 0.25, -0.12, 0.12, -0.2, 0.0, M["dark"], E, bev=0.01)
    prof = [(0.0, 0.0)] + [(r * i / 10, 0.25 * r * (i / 10) ** 2) for i in range(1, 11)] + [(r, 0.25 * r + 0.03)] + \
           [(r * (10 - i) / 10, 0.25 * r * ((10 - i) / 10) ** 2 + 0.03) for i in range(1, 11)]
    R.lathe(f"{name}r", prof, M["alu"], centre=(0, 0, 0), parent=E2, verts=40)
    for a in (0.0, 2.09, 4.19):
        d = Vector((math.cos(a), math.sin(a), 0))
        R.cyl(f"{name}s{a}", d * r * 0.85 + Vector((0, 0, 0.2 * r)), Vector((0, 0, r * 0.75)), 0.012, M["steel"], E2, verts=6)
    R.cyl(f"{name}f", (0, 0, r * 0.7), (0, 0, r * 0.85), 0.06, M["dark"], E2, verts=12)
