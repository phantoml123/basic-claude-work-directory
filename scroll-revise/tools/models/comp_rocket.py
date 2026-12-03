"""L20, the LT-4 rocket (docs/planet/17-buildings-by-component.md).

A near-future lunar lander standing on four legs: a round plated body (welded courses with flush seams), a blunt
ogive nose with a dark tip, a crew hatch and three small windows lit from behind frosted glass, four RCS pods, a
cable raceway, and a dark aft skirt with four engine bells hanging under it. Each leg is a telescoping strut with
two side braces and a footpad. No wings, no fins, no text.

Origin at the centre of the base on the ground; the hatch faces -y.
"""
import math

from mathutils import Vector

import real as R
import fittings as F

RB = 2.1            # barrel radius
Z_LIP = 3.0         # bottom of the aft skirt
Z_SK = 6.0          # top of the aft skirt
Z_BARREL = 15.5     # top of the barrel
NOSE = 5.6          # nose length
COURSES = (6.0, 7.9, 9.8, 11.7, 13.6, 15.5)
HATCH = -math.pi / 2
FOOT = (-6.0, 6.0, -6.0, 6.0)
EXTENT = 40.0
VIEWS = {
    "day": ((19.0, -25.0, 3.5), (0.0, 0.0, 10.2), 26, False),
    "night": ((19.0, -25.0, 3.5), (0.0, 0.0, 10.2), 26, True),
    "close": ((7.0, -8.5, 1.1), (0.0, 0.0, 3.6), 22, False),
}


def pol(r, a, z):
    return Vector((r * math.cos(a), r * math.sin(a), z))


def ogive(x):
    """Radius of the tangent-ogive nose at distance x above its base."""
    rho = (RB * RB + NOSE * NOSE) / (2 * RB)
    return math.sqrt(max(rho * rho - x * x, 0.0)) + RB - rho


def aft_profile():
    prof = [(0.0, 3.42), (1.9, 3.42), (2.2, 3.2), (2.24, Z_LIP), (2.37, Z_LIP), (2.38, 3.1)]
    for i in range(1, 9):
        t = i / 8
        prof.append((2.38 - (2.38 - 2.14) * t * t, 3.1 + (Z_SK - 0.06 - 3.1) * t))
    prof += [(2.12, Z_SK - 0.04), (2.08, Z_SK - 0.02), (2.08, Z_SK), (0.0, Z_SK)]
    return prof


def course_profile(z0, z1):
    """One welded course of the barrel; the chamfers on neighbouring courses make the groove at each joint."""
    return [(0.0, z0), (RB - 0.016, z0), (RB, z0 + 0.016), (RB, z1 - 0.016), (RB - 0.016, z1), (0.0, z1)]


def nose_profile():
    prof = [(0.0, Z_BARREL), (RB - 0.016, Z_BARREL), (RB, Z_BARREL + 0.016)]
    n = 22
    for i in range(1, n + 1):
        x = NOSE * 0.93 * i / n
        prof.append((ogive(x), Z_BARREL + x))
    prof.append((0.0, Z_BARREL + NOSE * 0.93))
    return prof


def windows(M, parts):
    """Three small windows above the hatch and one in it: a recess, frosted glass and a glowing panel behind."""
    spots = [(HATCH - 0.2, 14.35), (HATCH, 14.45), (HATCH + 0.2, 14.35), (HATCH, 12.95)]
    for i, (a, z) in enumerate(spots):
        w, h = (0.17, 0.26) if i < 3 else (0.13, 0.2)
        u = Vector((-math.sin(a), math.cos(a), 0.0))
        n = Vector((math.cos(a), math.sin(a), 0.0))
        c = pol(RB, a, z)
        pts = [c + u * x + n * d + Vector((0, 0, zz)) for x in (-w, w) for d in (-0.1, 0.3) for zz in (-h, h)]
        R.cutter("rk_win", f"w{i}", pts)
        mtx = R.frame_matrix(c, u, Vector((0, 0, 1)), n)
        E = R.empty(f"rkw{i}", mtx)
        R.rbox(f"rkwb{i}", -w, w, -h, h, -0.11, -0.085, M["backlight"], E, radius=0.04, seg=3)
        R.rbox(f"rkwf{i}", -w, w, -h, h, -0.07, -0.05, M["frost"], E, radius=0.04, seg=3)
        R.rbox(f"rkwr{i}", -w - 0.012, w + 0.012, -h - 0.012, h + 0.012, -0.05, -0.04, M["dark"], E, radius=0.05, seg=3)
    for o in parts:
        R.cut(o, "rk_win")


def seams(courses):
    """Flush seams between the plates of each course, staggered from course to course; the hatch outline."""
    for k in range(len(COURSES) - 1):
        z0, z1 = COURSES[k] + 0.03, COURSES[k + 1] - 0.03
        for j in range(6):
            a = j * math.pi / 3 + (math.pi / 6 if k % 2 else 0.0) + 0.21
            if k == 3 and abs(math.remainder(a - HATCH, 2 * math.pi)) < 0.45:
                continue
            u = Vector((-math.sin(a), math.cos(a), 0.0)) * 0.008
            pts = [pol(r, a, z) + s * u for r in (RB - 0.03, RB + 0.05) for s in (-1, 1) for z in (z0, z1)]
            R.cutter(f"rk_seam{k}", f"s{k}{j}", pts)
    # hatch outline: two vertical slots and two arcs
    hw, z0, z1 = 0.5, 11.95, 13.45
    for s in (-1, 1):
        a = HATCH + s * hw / RB
        u = Vector((-math.sin(a), math.cos(a), 0.0)) * 0.009
        R.cutter("rk_seam3", f"hv{s}", [pol(r, a, z) + q * u for r in (RB - 0.04, RB + 0.05) for q in (-1, 1) for z in (z0, z1)])
    for z in (z0, z1):
        pts = []
        for i in range(9):
            a = HATCH - hw / RB + 2 * hw / RB * i / 8
            pts += [pol(RB + 0.05, a, z - 0.009), pol(RB + 0.05, a, z + 0.009), pol(RB - 0.04, a, z - 0.009), pol(RB - 0.04, a, z + 0.009)]
        R.cutter("rk_seam3", f"hh{z}", pts)
    for k, o in enumerate(courses):
        R.cut(o, f"rk_seam{k}")


def rcs_pod(M, i, a, z):
    """A reaction-control pod: a faired block on the barrel with four small nozzles."""
    u = Vector((-math.sin(a), math.cos(a), 0.0))
    n = Vector((math.cos(a), math.sin(a), 0.0))
    E = R.empty(f"rcs{i}", R.frame_matrix(pol(RB - 0.05, a, z), u, Vector((0, 0, 1)), n))
    R.hull(f"rcsb{i}", [(x, y, d) for (x, y) in ((-0.26, -0.34), (0.26, -0.34), (0.26, 0.34), (-0.26, 0.34)) for d in (0.0,)] +
           [(x, y, 0.3) for (x, y) in ((-0.2, -0.26), (0.2, -0.26), (0.2, 0.26), (-0.2, 0.26))], M["dark"], E, bev=0.03, seg=3)
    for k, (p, dvec) in enumerate((((0.2, 0.0, 0.17), (1, 0, 0)), ((-0.2, 0.0, 0.17), (-1, 0, 0)),
                                   ((0.0, 0.26, 0.17), (0, 1, 0)), ((0.0, -0.26, 0.17), (0, -1, 0)))):
        p, dvec = Vector(p), Vector(dvec)
        R.cyl(f"rcsn{i}{k}", p, p + dvec * 0.12, 0.035, M["nozzle"], E, verts=14, r1=0.06, cap=False)
        R.cyl(f"rcsi{i}{k}", p + dvec * 0.02, p + dvec * 0.115, 0.025, M["black"], E, verts=14, r1=0.05, cap=True)


def engine(M, i, c):
    """One engine: chamber, throat and a thin bell, with its feed lines and a turbopump."""
    c = Vector(c)
    zt, ze = 2.95, 1.45
    prof = []
    n = 14
    for k in range(n + 1):
        t = k / n
        prof.append((0.16 + 0.47 * (1 - (1 - t) ** 1.8), zt - (zt - ze) * t))
    inner = [(r - 0.022, z) for (r, z) in reversed(prof)]
    R.lathe(f"bell{i}", prof + inner, M["nozzle"], centre=c, verts=40, closed=True)
    R.lathe(f"bellr{i}", [(0.635, ze + 0.02), (0.655, ze + 0.02), (0.655, ze - 0.03), (0.6, ze - 0.03)], M["nozzle"],
            centre=c, verts=40, closed=True)
    R.lathe(f"chamb{i}", [(0.0, 3.42), (0.2, 3.42), (0.24, 3.36), (0.24, 3.12), (0.16, zt - 0.02), (0.0, zt - 0.02)],
            M["steel"], centre=c, verts=28)
    for k in range(8):
        z = zt - 0.12 - k * 0.15
        R.lathe(f"bellh{i}{k}", [(0.17 + 0.47 * (1 - (1 - (zt - z) / (zt - ze)) ** 1.8) + 0.003, z - 0.012),
                                  (0.17 + 0.47 * (1 - (1 - (zt - z) / (zt - ze)) ** 1.8) + 0.012, z),
                                  (0.17 + 0.47 * (1 - (1 - (zt - z) / (zt - ze)) ** 1.8) + 0.003, z + 0.012)],
                M["nozzle"], centre=c, verts=40)
    out = Vector((c.x, c.y, 0.0)).normalized()
    side = Vector((-out.y, out.x, 0.0))
    tp = c + out * 0.36 + side * 0.12 + Vector((0, 0, 3.18))
    R.cyl(f"tp{i}", tp + Vector((0, 0, -0.16)), tp + Vector((0, 0, 0.2)), 0.085, M["steel"], verts=16, bev=0.01)
    R.cyl(f"tpc{i}", tp + Vector((0, 0, -0.2)), tp + Vector((0, 0, -0.16)), 0.06, M["dark"], verts=16)
    R.tube(f"fl{i}", [tp + Vector((0, 0, -0.1)), c + out * 0.2 + side * 0.12 + Vector((0, 0, 3.0)), c + out * 0.16 + Vector((0, 0, 3.05))],
           0.032, M["steel"], bend=0.08)
    R.tube(f"fm{i}", [tp + Vector((0, 0, 0.15)), tp + Vector((0, 0, 0.24)) - side * 0.25, c - side * 0.24 + Vector((0, 0, 3.3))],
           0.026, M["steel"], bend=0.06)


def leg(M, i, a):
    """A telescoping landing leg: clevis on the skirt, outer sleeve, piston, two side braces and a footpad."""
    H = pol(2.24, a, 5.15)
    Fp = pol(5.05, a, 0.42)
    d = Fp - H
    R.hull(f"lgc{i}", [pol(r, a + s * 0.07, z) for r in (2.1, 2.42) for s in (-1, 1) for z in (4.82, 5.5)], M["dark"],
           bev=0.03, seg=2)
    R.cyl(f"lgpin{i}", H - Vector((-math.sin(a), math.cos(a), 0)) * 0.19, H + Vector((-math.sin(a), math.cos(a), 0)) * 0.19,
          0.06, M["steel"], verts=16)
    S = H + d * 0.6
    R.cyl(f"lgo{i}", H + d.normalized() * 0.1, S, 0.17, M["truss"], verts=24, r1=0.15, bev=0.01)
    R.cyl(f"lgk{i}", S - d.normalized() * 0.04, S + d.normalized() * 0.06, 0.185, M["dark"], verts=24, bev=0.008)
    R.cyl(f"lgp{i}", S, Fp, 0.105, M["chrome"], verts=20)
    R.cyl(f"lgb{i}", Fp - d.normalized() * 0.5, Fp, 0.13, M["truss"], verts=20, bev=0.01)
    R.sphere(f"lgball{i}", 0.15, Fp, M["steel"], segs=16)
    R.cyl(f"lgpad{i}", pol(5.05, a, 0.0), pol(5.05, a, 0.17), 0.7, M["truss"], verts=8, r1=0.6, bev=0.02)
    R.cyl(f"lgpadt{i}", pol(5.05, a, 0.17), pol(5.05, a, 0.3), 0.3, M["dark"], verts=8, r1=0.18, bev=0.01)
    B = H + d * 0.46
    for s in (-1, 1):
        P = pol(2.36, a + s * 0.42, 3.35)
        R.hull(f"lgbc{i}{s}", [pol(r, a + s * 0.42 + q * 0.05, z) for r in (2.28, 2.45) for q in (-1, 1) for z in (3.2, 3.55)],
               M["dark"], bev=0.02, seg=2)
        R.cyl(f"lgs{i}{s}", P, B, 0.065, M["truss"], verts=14, bev=0.005)
        R.sphere(f"lgse{i}{s}", 0.085, B, M["steel"], segs=12)
    # a hydraulic line along the sleeve
    off = Vector((-math.sin(a), math.cos(a), 0)) * 0.2
    R.tube(f"lgh{i}", [H + off + Vector((0, 0, 0.3)), H + off + d * 0.1, S + off * 0.75 - d.normalized() * 0.15], 0.018,
           M["black"])


def build(M, umbilical=True):
    R.lathe("rk_aft", aft_profile(), M["rocket"], verts=96, sharp=30)
    courses = [R.lathe(f"rk_course{k}", course_profile(COURSES[k], COURSES[k + 1]), M["rocket"], verts=96, sharp=30)
               for k in range(len(COURSES) - 1)]
    R.lathe("rk_nose", nose_profile(), M["rocket"], verts=96, sharp=30)
    seams(courses)
    windows(M, courses[3:5])
    body = courses[3]
    # the aft skirt (dark, heat-resistant) as a skin over the body below the joint
    sk = [(2.245, Z_LIP - 0.005), (2.385, Z_LIP - 0.005), (2.395, 3.1)]
    for i in range(1, 9):
        t = i / 8
        sk.append((2.395 - (2.395 - 2.155) * t * t, 3.1 + (Z_SK - 0.08 - 3.1) * t))
    sk += [(2.13, Z_SK - 0.06), (2.1, Z_SK - 0.06)]
    sk += [(r - 0.012, z) for (r, z) in reversed(sk[1:-1])]
    R.lathe("rk_skirt", sk, M["dark"], verts=96, closed=True, sharp=30)
    # stringers inside the lip, visible from below
    for k in range(24):
        a = k * math.pi / 12
        R.hull(f"str{k}", [pol(r, a + s * 0.012, z) for r in (2.06, 2.22) for s in (-1, 1) for z in (Z_LIP + 0.05, 3.4)],
               M["truss"], bev=0)
    # nose tip
    zt = Z_BARREL + NOSE * 0.93
    R.lathe("rk_tip", [(0.0, zt + 0.22), (0.12, zt + 0.19), (0.2, zt + 0.1), (ogive(NOSE * 0.93) + 0.004, zt - 0.02),
                       (ogive(NOSE * 0.86) + 0.004, zt - NOSE * 0.07), (0.0, zt - NOSE * 0.07)], M["dark"], verts=48)
    R.cyl("rk_ant", (0.0, 0.0, zt + 0.2), (0.0, 0.0, zt + 1.3), 0.012, M["steel"], verts=8)
    R.sphere("rk_antb", 0.03, (0.0, 0.0, zt + 1.3), M["red"], segs=10)
    # RCS pods at the top of the barrel
    for i in range(4):
        rcs_pod(M, i, math.pi / 4 + i * math.pi / 2, Z_BARREL - 0.75)
    # the cable raceway
    a = HATCH + 0.75
    R.hull("raceway", [pol(r, a + s * (0.05 if r > RB else 0.07), z) for r in (RB - 0.04, RB + 0.07) for s in (-1, 1)
                       for z in (Z_SK + 0.1, Z_BARREL - 0.3)], M["dark"], bev=0.02, seg=3)
    for z in (Z_SK + 0.1, Z_BARREL - 0.3):
        R.hull(f"racee{z}", [pol(r, a + s * 0.07, z + q) for r in (RB - 0.04, RB + 0.04) for s in (-1, 1) for q in (0.0, 0.25 if z < 10 else -0.25)],
               M["dark"], bev=0.01)
    # hatch hardware: a recessed grip, hinge knuckles, a status light
    c = pol(RB, HATCH, 12.4)
    R.cutter("rk_grip", "g", [c + Vector((x, y, z)) for x in (-0.12, 0.12) for y in (-0.2, 0.06) for z in (-0.05, 0.05)])
    R.cut(body, "rk_grip")
    for z in (12.15, 13.2):
        R.cyl(f"hk{z}", pol(RB + 0.02, HATCH - 0.55 / RB, z - 0.09), pol(RB + 0.02, HATCH - 0.55 / RB, z + 0.09), 0.035,
              M["dark"], verts=12)
    R.box("hst", c.x + 0.62, c.x + 0.7, c.y - 0.03, c.y + 0.02, 13.0, 13.25, M["status"])
    # docking/umbilical plate on the skirt and the base heat shield
    R.lathe("rk_shield", [(0.0, 3.4), (1.85, 3.4), (1.85, 3.36), (0.0, 3.36)], M["black"], verts=64, closed=True)
    for i in range(4):
        aa = math.pi / 4 + i * math.pi / 2
        engine(M, i, pol(0.98, aa, 0.0))
    for i in range(4):
        leg(M, i, i * math.pi / 2)
    # a strobe and two running lights on the shoulder
    for k, aa in enumerate((HATCH + 1.2, HATCH - 1.2 + math.pi)):
        p = pol(RB + 0.01, aa, Z_BARREL - 0.25)
        R.sphere(f"rkl{k}", 0.045, p, M["edge"], segs=12)
    if umbilical:
        a = HATCH + 1.05
        p = pol(2.24, a, 4.2)
        R.hull("umbp", [pol(r, a + s * 0.12, z) for r in (2.2, 2.36) for s in (-1, 1) for z in (3.9, 4.5)], M["truss"], bev=0.02)
        g = pol(4.2, a + 0.25, 0.0)
        R.box("umbb", g.x - 0.35, g.x + 0.35, g.y - 0.25, g.y + 0.25, 0.0, 0.9, M["dark"], bev=0.03)
        R.box("umbl", g.x - 0.08, g.x + 0.08, g.y - 0.26, g.y - 0.25, 0.7, 0.78, M["status"])
        for k, off in enumerate((-0.06, 0.06)):
            q = pol(2.38, a + off, 4.2)
            out = Vector((q.x, q.y, 0.0)).normalized()
            top = Vector((g.x + off * 2, g.y, 0.9))
            R.tube(f"umbh{k}", [q, q + out * 0.45 + Vector((0, 0, -0.35)), q.lerp(top, 0.55) + Vector((0, 0, -1.2)),
                                top + Vector((0, 0, 0.35)), top],
                   0.06 if k == 0 else 0.045, M["black"], bend=0.5)
    # landing lamps under the skirt, lighting the legs and the ground
    for k in range(4):
        aa = math.pi / 4 + k * math.pi / 2
        p = pol(2.42, aa, 3.7)
        F.floodlamp(f"rkf{k}", p, (math.cos(aa) * 0.6, math.sin(aa) * 0.6, -0.8), M, energy=260, size_deg=120)
