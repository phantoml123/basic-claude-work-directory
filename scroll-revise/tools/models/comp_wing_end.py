"""L2, wing end (docs/planet/17-buildings-by-component.md).

The block that closes a main wing: taller than the wing and standing a little proud of it, so the long building
ends in a strong mass instead of a cut section. From the ground up:
- a skirt of separate angled plates over a darker inner skirt, wrapping three sides with hipped corners;
- a lower service wall (vents, an enclosure, a hatch, a camera) with chamfered corners carrying piers;
- a chamfered cornice;
- an upper block whose end face leans back like armour, with three tall slot windows and dark ribs, and recessed
  window strips along its sides at the wing's window heights;
- a dark coping, floodlamps at the corners, beacons on top;
- an airlock and stair (L5) on the end face.

Local frame: the wing ends at x = 0 and runs toward -x; its front face is y = 0 and its back face y = depth. The
block stands on x = 0..width.
"""
import math

from mathutils import Vector

import real as R
import fittings as F
import comp_airlock
import part_wall_bay as WB

W, D, H = 9.0, 16.0, 18.5        # width (along the wing), wing depth between its faces, height
OUT = 0.5                        # how far the block stands proud of the wing's faces
K = 0.8                          # plan chamfer at the outer corners
SET = 0.4                        # the upper block is set back this much from the lower wall
LEAN = 2.6                       # how far the end face leans back over the upper block's height


def FOOT(width=W, depth=D, **_):
    return (0.0, width, -OUT, depth + OUT)


def VIEWS(width=W, depth=D, **_):
    c = (width + 9.0, -15.0, 1.8)
    t = (width * 0.4, depth * 0.35, 7.5)
    return {
        "day": (c, t, 24, False),
        "night": (c, t, 24, True),
        "end": ((width + 16.0, depth * 0.5 + 6.0, 4.0), (width, depth * 0.5, 7.0), 30, False),
    }


def plan(e, width, depth, top=False):
    """The block's plan grown outward by e (CCW from the front inner corner). With top, the end face is pulled
    back by LEAN (the upper block's top)."""
    y0, y1 = -OUT - e, depth + OUT + e
    k = K + e * (2 - math.sqrt(2))
    xe = width + e - (LEAN if top else 0.0)
    return [(0.0, y0), (xe - k, y0), (xe, y0 + k), (xe, y1 - k), (xe - k, y1), (0.0, y1)]


def faces(width, depth, e=0.0):
    """The block's outer faces as (name, origin, along, outward, length), skipping the side against the wing."""
    p = plan(e, width, depth)
    out = []
    for i, nm in zip(range(5), ("front", "chf", "end", "chb", "back")):
        a, b = Vector((*p[i], 0.0)), Vector((*p[i + 1], 0.0))
        u = (b - a).normalized()
        out.append((nm, a, u, Vector((u.y, -u.x, 0.0)), (b - a).length))
    return out


def face_matrix(origin, u, n, z=0.0):
    """A face's own frame, in the convention the wall components use: x along the face, y into the wall, z up."""
    return R.frame_matrix(origin + Vector((0, 0, z)), u, -n, Vector((0, 0, 1)))


def ring(e, z, width, depth, top=False):
    return [(x, y, z) for (x, y) in plan(e, width, depth, top)]


def build(M, width=W, depth=D, height=H, airlock=True):
    # ------------------------------------------------------------------ skirt
    sk = R.hull("skirt", ring(1.0, -0.3, width, depth) + ring(1.0, 0.06, width, depth) + ring(0.92, 0.16, width, depth) +
                ring(0.3, 1.38, width, depth) + ring(0.16, 1.6, width, depth) + ring(-0.3, 1.6, width, depth) +
                ring(-0.3, -0.3, width, depth), M["skirt"], bev=0.025, seg=3)
    R.hull("skirt_in", ring(0.86, -0.3, width, depth) + ring(0.86, 0.1, width, depth) + ring(0.14, 1.56, width, depth) +
           ring(-0.3, 1.56, width, depth) + ring(-0.3, -0.3, width, depth), M["dark"], bev=0.02, seg=2)
    for (nm, o, u, n, ln) in faces(width, depth):
        if ln < 2.0:
            continue
        cuts = [s for s in [ln * f for f in (0.25, 0.5, 0.75)]] if nm == "end" else [ln * f for f in (0.34, 0.67)]
        S = R.empty(f"skf_{nm}", face_matrix(o, u, n))
        for s in cuts:
            R.cutter("skirt_gap", f"gap{nm}{s:.1f}", [(x, y, z) for x in (s - 0.05, s + 0.05) for y in (-1.4, 0.05)
                                                       for z in (-0.5, 1.75)], S)
    R.cut(sk, "skirt_gap")
    # ------------------------------------------------------------------ lower wall, face by face, with its services
    rnd = __import__("random").Random(11)
    for (nm, o, u, n, ln) in faces(width, depth):
        with R.group(f"lw_{nm}", matrix=face_matrix(o, u, n)):
            wall = R.box(f"lwall_{nm}", 0.0, ln, 0.0, 0.6, 1.6, 5.86, M["wall"], bev=0.02)
            if ln >= 2.0:
                channel(M, ln)
            R.cutter("wall_cut", "groove", [(x, y, z) for x in (-1, ln + 1) for y in (-0.1, 0.035) for z in (4.66, 4.70)])
            if ln < 2.0:
                corner_pier(ln / 2, M)
            elif nm == "end":
                services(M, ln, avoid=(ln / 2 - 2.2, ln / 2 + 4.2) if airlock else None, rnd=rnd)
            else:
                services(M, ln, rnd=rnd, flip=(nm == "back"))
            R.cut(wall, "wall_cut")
    # cornice: one ring all round
    R.hull("cornice", ring(0.0, 5.84, width, depth) + ring(0.14, 5.96, width, depth) + ring(0.14, 6.18, width, depth) +
           ring(0.02, 6.30, width, depth) + ring(-0.6, 6.30, width, depth) + ring(-0.6, 5.84, width, depth),
           M["dark"], bev=0.012, seg=2)
    # ------------------------------------------------------------------ upper block
    up = R.hull("upper", ring(-SET, 6.28, width, depth) + ring(-SET, height, width, depth, top=True), M["slope"], bev=0.03, seg=3)
    xe = lambda z: width - SET - LEAN * (z - 6.28) / (height - 6.28)  # noqa: E731
    # recessed window strips along both sides at the wing's window heights
    xr = xe(height) - K - 0.75          # a duct riser runs up each side here
    for (z0, z1) in ((9.85, 10.85), (13.12, 14.08), (16.3, 17.1)):
        x1 = min(xe(z1) - K - 0.6, xr - 0.55)
        for side, yf in (("f", -OUT + SET), ("b", depth + OUT - SET)):
            s = -1 if side == "f" else 1
            R.cutter("upper_cut", f"strip{side}{z0}", [(x, y, z) for x in (0.5, x1) for y in (yf + s * 0.3, yf - s * 0.5)
                                                         for z in (z0, z1)])
            strip_windows(f"sw{side}{z0}", 0.5, x1, z0, z1, yf, s, M)
    # the leaning end face: three slot windows, ribs between
    a = Vector((width - SET, depth / 2, 6.28))
    b = Vector((width - SET - LEAN, depth / 2, height))
    v = (b - a).normalized()
    uu = Vector((0, 1, 0))
    nn = uu.cross(v)
    S = R.empty("endface", R.frame_matrix(a, uu, v, nn))
    L = (b - a).length
    for k, uc in enumerate((-3.2, 0.0, 3.2)):
        slot_window(f"slot{k}", uc, 2.2, L - 2.0, S, M)
    for k, uc in enumerate((-4.8, -1.6, 1.6, 4.8)):
        R.hull(f"erib{k}", [(uc + du, s, m) for du in (-0.16, 0.16) for s in (0.4, L - 0.3) for m in (-0.05, 0.1)] +
               [(uc + du, s, 0.14) for du in (-0.11, 0.11) for s in (0.45, L - 0.35)], M["dark"], S, bev=0.01, seg=2)
    # shadow-line grooves, louvred vents and the duct risers on both sides
    for side, yf in (("f", -OUT + SET), ("b", depth + OUT - SET)):
        s = -1 if side == "f" else 1
        for zg in (8.6, 11.95, 15.4):
            R.cutter("upper_cut", f"gr{side}{zg}", [(x, y, z) for x in (-0.1, xe(zg) - K + 0.05) for y in (yf + s * 0.3, yf - s * 0.035)
                                                     for z in (zg, zg + 0.045)])
        for k, xv in enumerate((1.4, 3.0)):
            louvre(f"uv{side}{k}", xv, 7.35, 0.5, 0.55, yf, s, M)
            louvre(f"uw{side}{k}", xv + 0.2, 12.4, 0.4, 0.4, yf, s, M)
        riser(f"rs{side}", xr, yf, s, 6.32, height - 0.25, M)
    R.cut(up, "upper_cut")
    # side ribs on the upper block at the junction and the middle
    for side, yf in (("f", -OUT + SET), ("b", depth + OUT - SET)):
        s = -1 if side == "f" else 1
        for xr in (0.25, (xe(height) - K) / 2 + 0.3):
            R.hull(f"srib{side}{xr:.1f}", [(xr + dx, yf + s * dy, z) for dx in (-0.17, 0.17) for dy in (-0.05, 0.12)
                                          for z in (6.3, height - 0.4)] +
                   [(xr + dx, yf + s * 0.16, z) for dx in (-0.12, 0.12) for z in (6.35, height - 0.45)], M["dark"], bev=0.01, seg=2)
    # coping and roof edge
    R.hull("coping", ring(-SET + 0.08, height - 0.02, width, depth, top=True) + ring(-SET + 0.08, height + 0.28, width, depth, top=True),
           M["dark"], bev=0.012, seg=2)
    # ------------------------------------------------------------------ lights
    for (nm, o, u, n, ln) in faces(width, depth):
        if ln < 2.0:
            p = o + u * ln / 2 + n * 0.62
            F.floodlamp(f"cl{nm}", (p.x, p.y, 5.55), (n.x * 0.8, n.y * 0.8, -0.6), M, energy=1200, size_deg=110)
            R.sweep(f"clb{nm}", R.chamfered_rect(0.07, 0.07, 0.012), (p.x - n.x * 0.62, p.y - n.y * 0.62, 5.72),
                    (p.x - n.x * 0.05, p.y - n.y * 0.05, 5.72), M["dark"], bev=0.004)
            R.cyl(f"clh{nm}", (p.x - n.x * 0.05, p.y - n.y * 0.05, 5.72), (p.x, p.y, 5.62), 0.025, M["dark"], verts=12)
    for (x, y) in plan(-SET + 0.2, width, depth, top=True)[1:5]:
        F.beacon(f"bcn{x:.1f}{y:.1f}", (x, y, height + 0.28), M)
    # ------------------------------------------------------------------ airlock on the end face
    if airlock:
        with R.group("airlock", loc=(width, depth / 2, 0.0), rot=90.0):
            comp_airlock.build(M)


def corner_pier(x, M):
    """A pier on a chamfered corner, its top sloping back under the cornice."""
    py = -0.26
    prof = [(-0.42, 0.3), (-0.42, -0.15), (-0.3, py), (0.3, py), (0.42, -0.15), (0.42, 0.3)]
    pts = [(x + a, b, z) for (a, b) in prof for z in (1.42, 5.45)] + [(x + a, b, 5.84) for (a, b) in ((-0.42, 0.3), (0.42, 0.3),
                                                                                                     (-0.42, -0.03), (0.42, -0.03))]
    p = R.hull("cpier", pts, M["pier"], bev=0.02, seg=3)
    R.cutter("pier_cut", "cpg", [(x + a, y, z) for a in (-0.6, 0.6) for y in (py - 0.1, py + 0.035) for z in (4.66, 4.70)])
    R.cut(p, "pier_cut")


def services(M, ln, avoid=None, rnd=None, flip=False):
    """Vents, an enclosure, a hatch and a camera along a stretch of lower wall (face frame)."""
    def free(x0, x1):
        return 0.3 < x0 and x1 < ln - 0.3 and (avoid is None or x1 < avoid[0] or x0 > avoid[1])

    slots = []
    x = 0.9
    while x < ln - 0.9:
        slots.append(x)
        x += 1.55
    kinds = ["vent", "enc", "hatch", "vent", "cam", "enc"]
    if flip:
        kinds = kinds[::-1]
    for i, x in enumerate(slots):
        kind = kinds[i % len(kinds)]
        if kind == "vent" and free(x - 0.45, x + 0.45):
            WB.vent(f"e{x:.1f}", x, M)
        elif kind == "enc" and free(x - 0.25, x + 0.25):
            WB.enclosure(f"e{x:.1f}", x, M)
        elif kind == "hatch" and free(x - 0.6, x + 0.6):
            WB.hatch(f"e{x:.1f}", x - 0.55, x + 0.55, 2.45, 4.55, M)
        elif kind == "cam" and free(x - 0.1, x + 0.1):
            WB.camera_mount(f"e{x:.1f}", x, M)


def strip_windows(name, x0, x1, z0, z1, yf, s, M):
    """Continuous glazing set into a recessed strip in a face at y = yf whose outside is toward s (-1: -y)."""
    def y(d0, d1):          # a depth range behind the face
        return sorted((yf - s * d0, yf - s * d1))

    for nm, q in (("b", (z0, z0 + 0.08)), ("t", (z1 - 0.08, z1))):
        R.box(f"{name}{nm}", x0, x1, *y(0.18, 0.3), q[0], q[1], M["dark"], bev=0.004)
    n = max(1, round((x1 - x0) / 1.1))
    for i in range(n + 1):
        x = x0 + (x1 - x0) * i / n
        R.box(f"{name}m{i}", x - 0.035, x + 0.035, *y(0.16, 0.3), z0, z1, M["dark"], bev=0.004)
    R.box(f"{name}g", x0, x1, *y(0.24, 0.25), z0 + 0.05, z1 - 0.05, M["glass"], bev=0)
    R.box(f"{name}f", x0, x1, *y(0.36, 0.37), z0, z1, M["frost"], bev=0)
    R.box(f"{name}l", x0, x1, *y(0.47, 0.48), z0, z1, M["backlight"], bev=0)


def slot_window(name, uc, s0, s1, S, M):
    """A tall slot window in the leaning end face (face frame S: x across, y up the face, z outward)."""
    w = 0.38
    R.cutter("upper_cut", f"{name}c", [(x, s, m) for x in (uc - w, uc + w) for s in (s0, s1) for m in (0.2, -0.45)], S)
    for nm, q in (("l", (uc - w, uc - w + 0.06, s0, s1)), ("r", (uc + w - 0.06, uc + w, s0, s1)),
                  ("b", (uc - w, uc + w, s0, s0 + 0.06)), ("t", (uc - w, uc + w, s1 - 0.06, s1))):
        R.box(f"{name}{nm}", q[0], q[1], q[2], q[3], -0.22, -0.1, M["dark"], S, bev=0.005)
    s = s0 + 1.6
    k = 0
    while s < s1 - 0.5:
        R.box(f"{name}tr{k}", uc - w, uc + w, s - 0.03, s + 0.03, -0.2, -0.12, M["dark"], S, bev=0.004)
        s += 1.6
        k += 1
    R.box(f"{name}g", uc - w + 0.02, uc + w - 0.02, s0 + 0.02, s1 - 0.02, -0.165, -0.155, M["glass"], S, bev=0)
    R.box(f"{name}f", uc - w, uc + w, s0, s1, -0.3, -0.29, M["frost"], S, bev=0)
    R.box(f"{name}l", uc - w - 0.05, uc + w + 0.05, s0 - 0.05, s1 + 0.05, -0.42, -0.41, M["backlight"], S, bev=0)
    # a dark surround on the face
    for nm, q in (("l", (uc - w - 0.08, uc - w, s0 - 0.08, s1 + 0.08)), ("r", (uc + w, uc + w + 0.08, s0 - 0.08, s1 + 0.08)),
                  ("b", (uc - w, uc + w, s0 - 0.08, s0)), ("t", (uc - w, uc + w, s1, s1 + 0.08))):
        R.box(f"{name}s{nm}", q[0], q[1], q[2], q[3], -0.01, 0.014, M["dark"], S, bev=0.004)


def backdrop(M):
    """A short stretch of the wing it closes, for the preview: front and back sides."""
    WB.configure(2)
    with R.group("wing_front", loc=(-WB.X1, 0.0, 0.0)):
        WB.structure(M)
    with R.group("wing_back", loc=(-WB.X1, D, 0.0), rot=180.0):
        WB.structure(M)


def channel(M, ln):
    """The pipe channel along the foot of a lower wall (face frame), with its two pipes on standoffs."""
    R.cutter("wall_cut", "channel", [(x, y, z) for x in (-0.2, ln + 0.2) for y in (-0.1, WB.CH_D) for z in (1.5, WB.CH_Z)])
    R.box("chback", 0.0, ln, WB.CH_D - 0.012, WB.CH_D - 0.004, 1.6, WB.CH_Z, M["dark"], bev=0)
    for (z, r, y) in WB.PIPES:
        R.cyl(f"pipe{z}", (0.0, y, z), (ln, y, z), r, M["steel"], verts=20)
    x = 0.8
    while x < ln - 0.3:
        R.box(f"pso{x:.1f}", x - 0.03, x + 0.03, 0.04, WB.CH_D, 1.86, 2.28, M["dark"], bev=0.004)
        for (z, r, y) in WB.PIPES:
            R.cyl(f"psb{x:.1f}{z}", (x - 0.05, y, z), (x + 0.05, y, z), r + 0.013, M["dark"], verts=16)
        x += 1.6


def louvre(name, xc, zc, w, h, yf, s, M):
    """A louvred vent let into a side face of the upper block (face at y = yf, outside toward s)."""
    def y(d):
        return yf - s * d

    R.cutter("upper_cut", f"{name}c", [(x, yy, z) for x in (xc - w / 2, xc + w / 2) for yy in (y(-0.2), y(0.12))
                                        for z in (zc - h / 2, zc + h / 2)])
    R.box(f"{name}b", xc - w / 2, xc + w / 2, *sorted((y(0.11), y(0.12))), zc - h / 2, zc + h / 2, M["black"], bev=0)
    n = max(3, round(h / 0.09))
    for k in range(n):
        z = zc - h / 2 + (k + 0.5) * h / n
        R.hull(f"{name}l{k}", [(x, y(d), z + dz) for x in (xc - w / 2, xc + w / 2) for (d, dz) in ((0.1, 0.03), (0.0, -0.03))],
               M["dark"], bev=0.002, seg=1)
    for nm, q in (("l", (xc - w / 2 - 0.045, xc - w / 2, zc - h / 2 - 0.045, zc + h / 2 + 0.045)),
                  ("r", (xc + w / 2, xc + w / 2 + 0.045, zc - h / 2 - 0.045, zc + h / 2 + 0.045)),
                  ("b", (xc - w / 2, xc + w / 2, zc - h / 2 - 0.045, zc - h / 2)),
                  ("t", (xc - w / 2, xc + w / 2, zc + h / 2, zc + h / 2 + 0.045))):
        R.box(f"{name}f{nm}", q[0], q[1], *sorted((y(-0.016), y(0.01))), q[2], q[3], M["dark"], bev=0.004)


def riser(name, x, yf, s, z0, z1, M):
    """A rectangular duct running up a side face on brackets, turning into the wall at the bottom."""
    def y(d):
        return yf - s * d

    R.rbox(f"{name}d", x - 0.26, x + 0.26, *sorted((y(-0.12), y(-0.44))), z0 + 0.35, z1, M["dark"], radius=0.03, seg=3)
    R.rbox(f"{name}e", x - 0.26, x + 0.26, *sorted((y(-0.44), y(0.02))), z0, z0 + 0.42, M["dark"], radius=0.03, seg=3)
    z = z0 + 1.2
    k = 0
    while z < z1 - 0.4:
        R.box(f"{name}bk{k}", x - 0.3, x + 0.3, *sorted((y(-0.47), y(0.0))), z, z + 0.06, M["truss"], bev=0.004)
        for dx in (-0.22, 0.22):
            R.bolt(f"{name}bt{k}{dx}", (x + dx, y(-0.47), z + 0.03), (0, s, 0), M, size=0.014)
        z += 2.2
        k += 1
    R.rbox(f"{name}cap", x - 0.3, x + 0.3, *sorted((y(-0.1), y(-0.48))), z1 - 0.05, z1 + 0.12, M["dark"], radius=0.02, seg=2)
