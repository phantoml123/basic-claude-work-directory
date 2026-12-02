"""The planet version's building language (docs/planet/14-art-direction.md): big plain blocks, dark grey with a
few large light-grey faces and big painted ID marks, and all the detail in the structure: open steel frames in front
of lit interiors (floors, lamps and equipment seen through them), trusses, tanks, pipes with real bends, stairs,
walkways and railings, red warning lights on the tops. No surface panelling.

Every helper takes an optional parent `p` (an Empty from `part`), so a building is laid out in its own coordinates
and then placed and turned as a whole.
"""
import math
import random

import bmesh
import bpy
from mathutils import Matrix, Vector

import scifi_kit as K


# ---------------------------------------------------------------------------------------------------- materials
def interior(name="interior", colour="#ffe6c8", strength=1.5):
    """A lit interior seen from outside: warm-white light, brighter and dimmer from room to room."""
    if name in K._mats:
        return K._mats[name]
    m, nt, b = K._new(name)
    b.inputs["Base Color"].default_value = K.lin("#2a2826")
    b.inputs["Roughness"].default_value = 0.6
    b.inputs["Emission Color"].default_value = K.lin(colour)
    geo = nt.nodes.new("ShaderNodeNewGeometry")
    nz = nt.nodes.new("ShaderNodeTexNoise")
    nz.inputs["Scale"].default_value = 0.35
    nz.inputs["Detail"].default_value = 1.0
    nt.links.new(geo.outputs["Position"], nz.inputs["Vector"])
    rng = nt.nodes.new("ShaderNodeMapRange")
    rng.inputs["From Min"].default_value = 0.35
    rng.inputs["From Max"].default_value = 0.65
    rng.inputs["To Min"].default_value = 0.5 * strength
    rng.inputs["To Max"].default_value = strength
    nt.links.new(nz.outputs["Fac"], rng.inputs["Value"])
    nt.links.new(rng.outputs["Result"], b.inputs["Emission Strength"])
    K._mats[name] = m
    return m


def materials(ground=0.0):
    """The kit's standard set plus the plain paints of this language."""
    M = K.palette(ground)
    M.update({
        "body": K.plate_paint("body", "#2d3034", "#2d3034", rough=0.55, metal=0.3, ground=ground),
        "light": K.plate_paint("light", "#a7abb0", "#a7abb0", rough=0.5, metal=0.15, ground=ground),
        "white": K.plate_paint("white", "#c4c7ca", "#c4c7ca", rough=0.38, metal=0.1, ground=ground),
        "frame": K.plain("frame", "#3c4046", 0.7, 0.45),
        "grate": K.plain("grate", "#34373b", 0.6, 0.55),
        "floor": K.plain("floor", "#141517", 0.2, 0.7),
        "ink": K.plain("ink", "#222529", 0.0, 0.6),
        "interior": interior(),
        "lamp_in": K.plain("lamp_in", "#fff3e2", 0.0, 0.3, emit=7.0),
    })
    return M


# ---------------------------------------------------------------------------------------------------- shapes
def part(name, loc, heading=0.0, parent=None):
    """An Empty to build a building (or a piece of one) in its own coordinates."""
    e = bpy.data.objects.new(name, None)
    bpy.context.scene.collection.objects.link(e)
    e.location = loc
    e.rotation_euler = (0, 0, heading)
    if parent is not None:
        e.parent = parent
    return e


def blk(name, x0, x1, y0, y1, z0, z1, mat, p=None, ch=0.05):
    """A box from its extents."""
    return K.box(name, (x1 - x0, y1 - y0, z1 - z0), ((x0 + x1) / 2, (y0 + y1) / 2, z0), mat, chamfer=ch, parent=p)


def hull(name, pts, mat, p=None, chamfer=0.06):
    """An angular solid: the convex hull of the points, its flat sides merged, edges chamfered."""
    bm = bmesh.new()
    for q in pts:
        bm.verts.new(q)
    bmesh.ops.convex_hull(bm, input=bm.verts[:])
    bmesh.ops.dissolve_limit(bm, angle_limit=math.radians(1.0), verts=bm.verts[:], edges=bm.edges[:])
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])
    if chamfer > 0:
        bmesh.ops.bevel(bm, geom=bm.edges[:], offset=chamfer, segments=1, affect="EDGES", profile=0.5, clamp_overlap=True)
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    return K._obj(name, me, mat, parent=p)


def revolve(name, profile, mat, loc=(0, 0, 0), rot=(0, 0, 0), n=40, p=None, cap=True, sharp=35):
    """A smooth round body: the profile [(z, r), ...] turned about the local z axis (r = 0 closes it to a point).
    Corners in the profile sharper than `sharp` degrees stay crisp."""
    bm = bmesh.new()
    rings = []
    for z, r in profile:
        if r < 1e-4:
            rings.append(bm.verts.new((0, 0, z)))
        else:
            rings.append([bm.verts.new((r * math.cos(2 * math.pi * i / n), r * math.sin(2 * math.pi * i / n), z)) for i in range(n)])
    for a, b in zip(rings, rings[1:]):
        for i in range(n):
            j = (i + 1) % n
            if isinstance(a, list) and isinstance(b, list):
                bm.faces.new((a[i], a[j], b[j], b[i]))
            elif isinstance(a, list):
                bm.faces.new((a[i], a[j], b))
            elif isinstance(b, list):
                bm.faces.new((a, b[j], b[i]))
    caps = []
    if cap and isinstance(rings[0], list):
        caps.append(bm.faces.new(list(reversed(rings[0]))))
    if cap and isinstance(rings[-1], list):
        caps.append(bm.faces.new(rings[-1]))
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])
    for f in bm.faces:
        f.smooth = f not in caps
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    try:
        me.set_sharp_from_angle(angle=math.radians(sharp))
    except Exception:
        pass
    return K._obj(name, me, mat, loc, rot, p)


def bar(name, p0, p1, w, h, mat, p=None, ch=0.03):
    """A rectangular bar from p0 to p1, w wide and h deep, kept level across its width."""
    p0, p1 = Vector(p0), Vector(p1)
    d = p1 - p0
    fwd = d.normalized()
    side = fwd.cross(Vector((0, 0, 1)))
    side = side.normalized() if side.length > 1e-6 else Vector((1, 0, 0))
    up = side.cross(fwd).normalized()
    o = K.box(name, (w, d.length, h), (0, 0, 0), mat, chamfer=ch, parent=p, base=False)
    o.rotation_mode = "QUATERNION"
    o.rotation_quaternion = Matrix((side, fwd, up)).transposed().to_quaternion()
    o.location = (p0 + p1) / 2
    return o


def pipe_run(name, pts, r, mat, p=None, bend=None, flanges=True):
    """A pipe through the points with smooth bends at the corners (radius `bend`) and flanges at the ends."""
    bend = bend or r * 3
    pts = [Vector(q) for q in pts]
    out = [pts[0]]
    for i in range(1, len(pts) - 1):
        a, b, c = pts[i - 1], pts[i], pts[i + 1]
        d1, d2 = (b - a).normalized(), (c - b).normalized()
        ang = d1.angle(d2)
        if ang < 1e-3:
            out.append(b)
            continue
        t = min(bend * math.tan(ang / 2), (b - a).length * 0.45, (c - b).length * 0.45)
        s, e = b - d1 * t, b + d2 * t
        for k in range(11):
            u = k / 10
            out.append(s * (1 - u) ** 2 + b * (2 * (1 - u) * u) + e * (u * u))
    out.append(pts[-1])
    o = K.pipe(name, [tuple(q) for q in out], r, mat, parent=p)
    o.data.use_fill_caps = True
    o.data.bevel_resolution = 4
    if flanges:
        for k, (q, q2) in enumerate(((pts[0], pts[1]), (pts[-1], pts[-2]))):
            d = (q2 - q).normalized()
            K.beam(f"{name}_fl{k}", q, q + d * 0.18, r * 2.7, mat, parent=p)
    return o


def warren(name, p0, p1, depth, mat, n=10, chord=0.3, web=0.16, p=None, verticals=False):
    """A flat Warren truss: bottom chord p0-p1, top chord `depth` above, zig-zag diagonals between."""
    p0, p1 = Vector(p0), Vector(p1)
    up = Vector((0, 0, depth))
    K.beam(f"{name}_bot", p0, p1, chord, mat, parent=p, round_=False)
    K.beam(f"{name}_top", p0 + up, p1 + up, chord, mat, parent=p, round_=False)
    for k in range(n):
        a = p0 + (p1 - p0) * (k / n)
        b = p0 + (p1 - p0) * ((k + 1) / n)
        if k % 2 == 0:
            K.beam(f"{name}_d{k}", a, b + up, web, mat, parent=p, round_=False)
        else:
            K.beam(f"{name}_d{k}", a + up, b, web, mat, parent=p, round_=False)
        if verticals or k == 0:
            K.beam(f"{name}_v{k}", a, a + up, web, mat, parent=p, round_=False)
    K.beam(f"{name}_v{n}", p1, p1 + up, web, mat, parent=p, round_=False)


def red_light(name, loc, p=None, r=0.18):
    return K.sphere(name, r, loc, K._mats["light_r"], parent=p, segs=8)


# ---------------------------------------------------------------------------------------------------- pieces
def open_bay(name, p, x0, x1, z0, z1, yf, depth, M, floor_h=3.6, bays=None, braces=True, mullion=None, seed=1,
             props=True):
    """An opening in a front face (the plane y = yf, facing -y) showing a lit interior `depth` deep: floors with
    lamps under them and equipment on them, and a steel frame across the front (X-braced, or window mullions)."""
    r = random.Random(seed)
    W = x1 - x0
    blk(f"{name}_back", x0, x1, yf + depth - 0.05, yf + depth + 0.05, z0, z1, M["interior"], p, ch=0)
    nfl = max(1, round((z1 - z0) / floor_h))
    fh = (z1 - z0) / nfl
    nl = max(1, int(W / 3.0))
    for k in range(nfl):
        zb = z0 + k * fh
        if k > 0:
            blk(f"{name}_fl{k}", x0, x1, yf + 0.3, yf + depth, zb - 0.3, zb, M["floor"], p, ch=0)
        zt = zb + fh - (0.3 if k < nfl - 1 else 0.0)
        for j in range(nl):
            xx = x0 + (j + 0.5) * W / nl
            blk(f"{name}_lamp{k}_{j}", xx - 0.6, xx + 0.6, yf + 0.8, yf + depth - 0.5, zt - 0.06, zt, M["lamp_in"], p, ch=0)
        if props and depth > 1.6:
            for j in range(r.randint(2, 4)):
                w_ = r.uniform(0.6, 1.8)
                xx = r.uniform(x0 + 0.3, x1 - 0.3 - w_)
                yy = r.uniform(yf + 0.9, yf + depth - 1.3)
                blk(f"{name}_prop{k}_{j}", xx, xx + w_, yy, yy + r.uniform(0.4, 1.0), zb, zb + r.uniform(0.7, fh * 0.55),
                    M["floor"], p, ch=0.02)
    nb = bays or max(1, round(W / 3.2))
    bw = W / nb
    fy0, fy1 = yf - 0.28, yf + 0.04
    for j in range(nb + 1):
        xx = x0 + j * bw
        blk(f"{name}_post{j}", xx - 0.18, xx + 0.18, fy0, fy1, z0, z1, M["frame"], p, ch=0.02)
    for k in range(nfl + 1):
        zz = z0 + k * fh
        blk(f"{name}_beam{k}", x0, x1, fy0, fy1, zz - (0.2 if k else 0), zz + (0.2 if k < nfl else 0), M["frame"], p, ch=0.02)
    if braces:
        yy = yf - 0.14
        for j in range(nb):
            for k in range(nfl):
                xa, xb = x0 + j * bw, x0 + (j + 1) * bw
                za, zb = z0 + k * fh, z0 + (k + 1) * fh
                K.beam(f"{name}_xa{j}_{k}", (xa, yy, za), (xb, yy, zb), 0.13, M["frame"], parent=p, round_=False)
                K.beam(f"{name}_xb{j}_{k}", (xb, yy, za), (xa, yy, zb), 0.13, M["frame"], parent=p, round_=False)
    if mullion:
        n = max(1, round(W / mullion))
        for j in range(1, n):
            xx = x0 + j * W / n
            blk(f"{name}_mul{j}", xx - 0.06, xx + 0.06, yf - 0.06, yf + 0.04, z0, z1, M["frame"], p, ch=0)


def capsule_tank(name, centre, length, r, M, heading=0.0, p=None, saddles=2, mat="white"):
    """A horizontal pressure tank with rounded ends, stiffening rings and saddles."""
    q = part(f"{name}_at", centre, heading, p)
    prof = []
    for k in range(9):
        a = -math.pi / 2 + k * math.pi / 16
        prof.append((-length / 2 + 0.55 * r * math.sin(a), r * math.cos(a)))
    for k in range(9):
        a = k * math.pi / 16
        prof.append((length / 2 + 0.55 * r * math.sin(a), r * math.cos(a)))
    revolve(name, prof, M[mat], rot=(0, math.pi / 2, 0), p=q)
    for k in (-1, 1):
        revolve(f"{name}_ring{k}", [(-0.12, r + 0.05), (0.12, r + 0.05)], M["light"], loc=(k * length * 0.3, 0, 0),
                rot=(0, math.pi / 2, 0), p=q)
    for k in range(saddles):
        x = (-0.3 + 0.6 * k / max(1, saddles - 1)) * length if saddles > 1 else 0.0
        blk(f"{name}_sad{k}", x - 0.35, x + 0.35, -r * 0.8, r * 0.8, -r - 0.6, -r * 0.45, M["body"], q, ch=0.04)
    return q


def column(name, x, y, r, h, M, p=None, platforms=(), mat="white"):
    """A vertical process column: a tall tank with a domed top, platforms with railings and a ladder."""
    revolve(name, [(0, r + 0.35), (0.7, r + 0.35), (0.7, r), (h, r), (h + r * 0.35, r * 0.65), (h + r * 0.5, 0)],
            M[mat], loc=(x, y, 0), p=p)
    for k, z in enumerate(platforms):
        revolve(f"{name}_pl{k}", [(z - 0.12, r + 1.1), (z, r + 1.1)], M["grate"], loc=(x, y, 0), p=p, n=24)
        ring = [(x + (r + 1.05) * math.cos(a), y + (r + 1.05) * math.sin(a), z) for a in
                [i * 2 * math.pi / 12 for i in range(13)]]
        K.railing(f"{name}_rl{k}", ring, M["steel"], post_gap=1.4, parent=p)
    for s in (-0.25, 0.25):
        K.beam(f"{name}_lad{s}", (x - r - 0.25, y + s, 0.7), (x - r - 0.25, y + s, h), 0.06, M["steel"], parent=p)


def rover(name, loc, heading, M):
    """A six-wheeled surface rover: a cab with lit windows, a cargo body, headlamps."""
    p = part(name, loc, heading)
    blk(f"{name}_chassis", -2.7, 2.7, -1.1, 1.1, 0.75, 1.25, M["body"], p)
    blk(f"{name}_cargo", -2.7, 0.2, -1.2, 1.2, 1.25, 2.6, M["light"], p)
    hull(f"{name}_cab", [(0.4, -1.2, 1.25), (2.8, -1.2, 1.25), (0.4, 1.2, 1.25), (2.8, 1.2, 1.25),
                         (0.4, -1.1, 2.7), (1.9, -1.1, 2.7), (0.4, 1.1, 2.7), (1.9, 1.1, 2.7), (2.8, -1.2, 1.9), (2.8, 1.2, 1.9)],
         M["body"], p, chamfer=0.05)
    for s in (-1, 1):
        blk(f"{name}_win{s}", 0.7, 1.7, s * 1.13 - 0.03, s * 1.13 + 0.03, 1.9, 2.45, M["interior"], p, ch=0)
    blk(f"{name}_wsc", 2.2, 2.42, -0.9, 0.9, 2.0, 2.35, M["interior"], p, ch=0).rotation_euler = (0, math.radians(-32), 0)
    for x in (-1.9, 0.0, 1.9):
        for s in (-1, 1):
            K.cyl(f"{name}_wh{x}{s}", 0.55, 0.45, (x, s * 1.35, 0.55), M["rubber"], axis="Y", verts=20, parent=p)
            K.cyl(f"{name}_hub{x}{s}", 0.28, 0.5, (x, s * 1.35, 0.55), M["steel"], axis="Y", verts=12, parent=p)
    for s in (-0.7, 0.7):
        blk(f"{name}_hl{s}", 2.8, 2.86, s - 0.2, s + 0.2, 1.4, 1.6, M["light_w"], p, ch=0)
        blk(f"{name}_tl{s}", -2.76, -2.7, s - 0.15, s + 0.15, 1.5, 1.65, M["light_r"], p, ch=0)
    K.beam(f"{name}_ant", (-2.2, 0.8, 2.6), (-2.2, 0.8, 4.0), 0.05, M["steel"], parent=p)
    red_light(f"{name}_antl", (-2.2, 0.8, 4.05), p, r=0.08)
    return p
