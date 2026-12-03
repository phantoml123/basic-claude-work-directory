"""L16, blast wall (docs/planet/17-buildings-by-component.md).

A run of printed regolith units that shield buildings from a landing rocket's spray. Each unit is cast as one
piece: a base slab with a toe, a panel leaning back from the pad and thinning to the top, a haunch where they meet,
and two buttresses behind. The pad face carries exhaust scorch in rising streaks. Units stand a hand's width
apart, the joints closed by a dark filler set back from the face; steel tie plates cross the joints behind. Each
unit has two lifting anchors in its top, a hooded marker lamp on its pad face fed by a conduit that climbs the back
and crosses the top, and anchor bolts along its toe. With ends=True the last unit at each end turns in toward
the pad.

Local frame: the wall runs along x, centred on the origin; the pad is toward -y; the ground is z = 0.
"""
import math

from mathutils import Vector

import real as R
import fittings as F

U = 3.0         # a unit's length along the wall
GAP = 0.06      # between units
ZB = 0.3        # top of the base slab
T0, T1 = 0.45, 0.28     # panel thickness at the foot and the top
HEEL = 2.55     # the base slab's back edge
TOE = -0.4      # its front edge


def _length(units):
    return units * U


def FOOT(units=6, ends=True, **_):
    L = _length(units)
    return (-L / 2 - 0.5, L / 2 + 0.5, -2.6 if ends else -0.8, HEEL + 0.3)


EXTENT = 30.0


def VIEWS(units=6, height=4.2, **_):
    return {"day": ((11.0, -17.0, 2.2), (0.0, 0.6, 2.2), 26, False),
            "night": ((11.0, -17.0, 2.2), (0.0, 0.6, 2.2), 26, True),
            "close": ((2.9, -4.3, 2.1), (0.8, 0.5, 3.3), 30, False),
            "high": ((9.0, -8.0, 8.5), (0.5, 1.6, 1.5), 26, False)}


def unit(M, k, height=4.2, lean=16.0, tie=True, lamp=True):
    """One unit, centred on its own origin. The pad face is a deflector: nearly upright at the foot, curving back
    to `lean` degrees overall at the top, so the spray is turned upward."""
    hw = (U - GAP) / 2
    H = height
    t0 = math.tan(math.radians(6.0))
    c = (H * math.tan(math.radians(lean)) - t0 * H) / (H * H)

    def yf(z):
        q = z - ZB
        return t0 * q + c * q * q

    def thick(z):
        return T0 + (T1 - T0) * (z - ZB) / H

    def yb(z):
        return yf(z) + thick(z)

    def slope_f(z):
        return t0 + 2 * c * (z - ZB)

    def slope_b(z):
        return slope_f(z) + (T1 - T0) / H

    zt = ZB + H
    ytf = yf(zt)
    R.extrude(f"base{k}", [(TOE, -0.3), (HEEL, -0.3), (HEEL, ZB - 0.04), (HEEL - 0.04, ZB), (TOE + 0.04, ZB), (TOE, ZB - 0.04)],
              -hw, hw, M["sinter"], bev=0.02)
    N = 12
    front = [(yf(ZB + (H - 0.07) * i / N), ZB + (H - 0.07) * i / N) for i in range(N + 1)]
    back = [(yb(ZB + 0.36 + (H - 0.36) * i / N), ZB + 0.36 + (H - 0.36) * i / N) for i in range(N, -1, -1)]
    panel = front + [(ytf + 0.07, zt)] + back + [(T0 + 0.38, ZB)]
    R.extrude(f"panel{k}", panel, -hw, hw, M["printed_blast"], bev=0.025)
    # buttresses
    zb2 = ZB + 0.72 * H
    for j, x in enumerate((-U * 0.27, U * 0.27)):
        along = [(yb(ZB + (zb2 - ZB) * i / 8) - 0.05, ZB + (zb2 - ZB) * i / 8) for i in range(9)]
        R.extrude(f"butt{k}{j}", along + [(yb(zb2) + 0.22, zb2), (HEEL - 0.2, ZB + 0.42), (HEEL - 0.2, ZB)],
                  x - 0.16, x + 0.16, M["printed"], bev=0.02)
    # anchor bolts along the toe
    for x in (-hw + 0.35, 0.0, hw - 0.35):
        R.bolt(f"ab{k}{x:.1f}", (x, TOE + 0.18, ZB), (0, 0, 1), M, size=0.03)
    # lifting anchors cast into the top
    for x in (-U * 0.3, U * 0.3):
        y = ytf + (0.07 + T1) / 2
        R.cyl(f"lift{k}{x:.1f}", (x, y, zt - 0.01), (x, y, zt + 0.002), 0.055, M["dark"], verts=20)
        R.cyl(f"lifti{k}{x:.1f}", (x, y, zt - 0.01), (x, y, zt + 0.004), 0.022, M["steel"], verts=12)
    if tie:
        # joint filler set back from the face, and tie plates across the joint behind
        zs = [ZB + (H - 0.03) * i / N for i in range(N + 1)]
        inset = [(yf(z) + 0.06, z) for z in zs] + [(yb(z) - 0.08, z) for z in zs[::-1]]
        R.extrude(f"fill{k}", inset, hw - 0.01, hw + GAP + 0.01, M["rubber"], bev=0.0)
        for s in (0.42, 0.86):
            z = ZB + s * H
            v = Vector((0.0, slope_b(z), 1.0)).normalized()
            n = Vector((0.0, 1.0, -slope_b(z))).normalized()
            o = Vector((hw + GAP / 2, yb(z), z))
            with R.group(f"tie{k}{s}", matrix=R.frame_matrix(o, Vector((1, 0, 0)), v, n)):
                R.box(f"tp{k}{s}", -0.34, 0.34, -0.15, 0.15, -0.005, 0.022, M["truss"], bev=0.006)
                for (bx, by) in ((-0.26, -0.08), (-0.26, 0.08), (0.26, -0.08), (0.26, 0.08), (-0.12, 0.0), (0.12, 0.0)):
                    R.bolt(f"tb{k}{s}{bx}{by}", (bx, by, 0.022), (0, 0, 1), M, size=0.02)
    # conduit along the back of the base
    zc = ZB + 0.09
    R.tube(f"cond{k}", [(-U / 2, 1.0, zc), (U / 2, 1.0, zc)], 0.035, M["dark"])
    for x in (-1.1, 0.35, 1.1):
        R.box(f"cs{k}{x}", x - 0.04, x + 0.04, 0.95, 1.05, ZB, zc + 0.045, M["truss"], bev=0.004)
    if lamp:
        # a hooded marker lamp high on the pad face, fed over the top
        zl = zt - 0.42
        v = Vector((0.0, slope_f(zl), 1.0)).normalized()
        n = Vector((0.0, -1.0, slope_f(zl))).normalized()
        o = Vector((0.0, yf(zl), zl))
        with R.group(f"lamp{k}", matrix=R.frame_matrix(o, Vector((1, 0, 0)), v, n)):
            R.rbox(f"lh{k}", -0.17, 0.17, -0.065, 0.065, -0.01, 0.085, M["dark"], radius=0.014, seg=3)
            R.box(f"lhood{k}", -0.185, 0.185, 0.06, 0.075, -0.01, 0.15, M["dark"], bev=0.004)
            R.box(f"llens{k}", -0.13, 0.13, -0.035, 0.03, 0.084, 0.09, M["edge"], bev=0.002)
            for x in (-0.15, 0.15):
                R.cyl(f"lsc{k}{x}", (x, -0.05, 0.085), (x, -0.05, 0.09), 0.009, M["steel"], verts=8)
            R.spot(f"lsp{k}", (0, 0, 0.1), (0, -0.55, 1.0), 40, size_deg=120, blend=0.8, radius=0.08, colour=(0.85, 0.95, 1.0))
        top = o + v * 0.075 + n * 0.05
        up = [(0.12, yb(z) + 0.05, z) for z in (ZB + 0.55 + (H - 0.75) * i / 6 for i in range(7))]
        R.tube(f"riser{k}", [(0.12, 1.0, zc)] + up + [(0.12, ytf + T1 + 0.05, zt + 0.04),
                             (0.12, ytf + 0.02, zt + 0.04), (0.12, yf(zt - 0.12) - 0.05, zt - 0.12), (0.0, top.y, top.z)],
               0.022, M["dark"], bend=0.12)
        for s in (0.3, 0.65):
            z = ZB + s * H
            R.box(f"rsd{k}{s}", 0.07, 0.17, yb(z) - 0.02, yb(z) + 0.075, z - 0.03, z + 0.03, M["truss"], bev=0.004)


def build(M, units=6, height=4.2, lean=16.0, ends=True, turn=28.0, lamps=True):
    straight = units - 2 if ends else units
    xs1 = straight * U / 2
    for i in range(straight):
        cx = -xs1 + U / 2 + i * U
        with R.group(f"bw{i}", loc=(cx, 0.0, 0.0)):
            unit(M, i, height, lean, tie=(i < straight - 1), lamp=lamps)
    if ends:
        a = math.radians(turn)
        for side in (-1, 1):
            d = Vector((side * math.cos(a), -math.sin(a), 0.0))     # along the end unit, outward and toward the pad
            p = Vector((side * (xs1 + GAP), 0.0, 0.0))
            c = p + d * (U / 2)
            rot = -turn if side > 0 else turn
            with R.group(f"bwe{side}", loc=tuple(c), rot=rot):
                unit(M, 10 + side, height, lean, tie=False, lamp=lamps)


def backdrop(M):
    F.floodlamp("bdl", (14.0, -22.0, 7.0), (-14.0, 22.0, -5.0), M, energy=6000, size_deg=50)
