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
        "frame": K.plain("frame", "#5f646a", 0.65, 0.45),
        "grate": K.plain("grate", "#34373b", 0.6, 0.55),
        "floor": K.plain("floor", "#141517", 0.2, 0.7),
        "ink": K.plain("ink", "#222529", 0.0, 0.6),
        "interior": interior(colour="#eef4ff", strength=2.0),
        "lamp_in": K.plain("lamp_in", "#f4f8ff", 0.0, 0.3, emit=7.0),
        # the fortress language: light and mid greys, black recesses, cyan glass
        "conc": K.plate_paint("conc", "#8c9094", "#8c9094", rough=0.62, metal=0.12, ground=ground),
        "conc_l": K.plate_paint("conc_l", "#a9acaf", "#a9acaf", rough=0.6, metal=0.1, ground=ground),
        "conc_d": K.plate_paint("conc_d", "#575b60", "#575b60", rough=0.55, metal=0.25, ground=ground),
        "recess": K.plain("recess", "#0c0d0f", 0.2, 0.8),
        "glass_c": interior("glass_c", colour="#86e8e0", strength=2.2),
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


# ---------------------------------------------------------------------------------------------------- the fortress language
# Long light-grey buildings whose lower walls slope out to the ground, with angled buttress fins and slanted cyan
# window slots between them, a recessed middle band with a truss and a row of windows, an upper tier with an angled
# top edge, lamp clusters along the walls, square towers, lattice masts with red lights, rows of tank modules.

def batter_block(name, x0, x1, y0, y1, z0, z1, mat, p=None, front=0.0, back=0.0, ends=0.0, top_chamfer=0.0, chamfer=0.05):
    """A block whose walls slope out towards the bottom (by `front`, `back` and `ends` metres at z0), with the top
    front edge cut at an angle (`top_chamfer`)."""
    pts = [(x0 - ends, y0 - front, z0), (x1 + ends, y0 - front, z0), (x0 - ends, y1 + back, z0), (x1 + ends, y1 + back, z0)]
    if top_chamfer > 0:
        pts += [(x0, y0, z1 - top_chamfer), (x1, y0, z1 - top_chamfer), (x0, y0 + top_chamfer, z1), (x1, y0 + top_chamfer, z1)]
    else:
        pts += [(x0, y0, z1), (x1, y0, z1)]
    pts += [(x0, y1, z1), (x1, y1, z1)]
    return hull(name, pts, mat, p, chamfer)


def quad(name, pts, mat, p=None):
    """A single flat face (glass in a frame)."""
    bm = bmesh.new()
    vs = [bm.verts.new(tuple(q)) for q in pts]
    bm.faces.new(vs)
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    return K._obj(name, me, mat, parent=p)


def rbox(name, x0, x1, y0, y1, z0, z1, mat, p=None, radius=0.8, segments=4):
    """A box with rounded edges (a habitat module, a cabin)."""
    size = (x1 - x0, y1 - y0, z1 - z0)
    bm = bmesh.new()
    bmesh.ops.create_cube(bm, size=1.0)
    bmesh.ops.scale(bm, vec=Vector(size), verts=bm.verts)
    bmesh.ops.bevel(bm, geom=bm.edges[:], offset=min(radius, min(size) * 0.45), segments=segments, affect="EDGES",
                    profile=0.5, clamp_overlap=True)
    for f in bm.faces:
        f.smooth = True
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    try:
        me.set_sharp_from_angle(angle=math.radians(30))
    except Exception:
        pass
    return K._obj(name, me, mat, ((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), parent=p)


def _slope_point(y0, z0, z1, front, x, z, e):
    """A point on a wall sloping out from (y0, z1) at the top to (y0 - front, z0) at the bottom, pushed out by e."""
    H = z1 - z0
    n = Vector((0, -H, front)).normalized()
    return Vector((x, y0 - front * (z1 - z) / H, z)) + n * e


def fins(name, xs, y0, z0, z1, front, M, p=None, t=0.6, out=1.2, rise=0.6, mat="conc"):
    """Buttress fins standing out of a sloped front wall, rising a little above its top."""
    for k, xf in enumerate(xs):
        pts = []
        for x in (xf - t / 2, xf + t / 2):
            pts += [(x, y0 - front + 0.4, z0), (x, y0 - front - out, z0), (x, y0 - front - out, z0 + 1.2),
                    (x, y0 - 0.5, z1 + rise), (x, y0 + 0.4, z1 + rise), (x, y0 + 0.4, z0 + 0.5)]
        hull(f"{name}{k}", pts, M[mat], p, chamfer=0.05)


def slope_windows(name, xs, y0, z0, z1, front, za, zb, M, p=None, w=1.8, mullions=2):
    """Slanted window slots on a sloped wall: cyan glass in a deep frame, with cross bars."""
    sp = lambda x, z, e: _slope_point(y0, z0, z1, front, x, z, e)
    for k, xc in enumerate(xs):
        xa, xb = xc - w / 2, xc + w / 2
        quad(f"{name}{k}_g", [sp(xa, za, .03), sp(xb, za, .03), sp(xb, zb, .03), sp(xa, zb, .03)], M["glass_c"], p)
        quad(f"{name}{k}_r", [sp(xa - .25, za - .3, .02), sp(xb + .25, za - .3, .02), sp(xb + .25, zb + .3, .02),
                              sp(xa - .25, zb + .3, .02)], M["recess"], p)
        for z in (za, zb):
            bar(f"{name}{k}_h{z}", sp(xa - .2, z, .16), sp(xb + .2, z, .16), .3, .26, M["conc_d"], p)
        for x in (xa, xb):
            bar(f"{name}{k}_v{x}", sp(x, za, .16), sp(x, zb, .16), .26, .3, M["conc_d"], p)
        for j in range(1, mullions + 1):
            z = za + (zb - za) * j / (mullions + 1)
            bar(f"{name}{k}_m{j}", sp(xa, z, .1), sp(xb, z, .1), .1, .1, M["frame"], p)


def window_row(name, x0, x1, y, za, zb, M, p=None, w=1.2, gap=0.6, mat="glass_c"):
    """A row of windows in a vertical face (the plane y, facing -y), each in a dark recess."""
    n = max(1, int((x1 - x0 + gap) / (w + gap)))
    span = n * w + (n - 1) * gap
    xs = x0 + (x1 - x0 - span) / 2
    for k in range(n):
        xa = xs + k * (w + gap)
        blk(f"{name}{k}_r", xa - .15, xa + w + .15, y - .03, y + .01, za - .15, zb + .15, M["recess"], p, ch=0)
        blk(f"{name}{k}", xa, xa + w, y - .06, y - .02, za, zb, M[mat], p, ch=0)


def lamp_cluster(name, loc, facing, M, n=2, energy=30000, down=6.0, reach=8.0):
    """A bracket with `n` floodlamps on a wall (world coordinates), facing out, lighting the ground below at night."""
    f = Vector(facing).normalized()
    q = part(name, loc, math.atan2(f.x, -f.y))
    blk(f"{name}_br", -.28 * n - .08, .28 * n + .08, -.05, .35, -.12, .26, M["body"], q, ch=.02)
    for i in range(n):
        x = (i - (n - 1) / 2) * .56
        blk(f"{name}_l{i}", x - .22, x + .22, -.13, -.05, 0, .2, M["light_w"], q, ch=0)
    tgt = Vector(loc) + f * reach + Vector((0, 0, -down))
    K.floodlight(f"{name}_spot", tuple(loc), tuple(tgt), energy=energy, spot=1.3, mats=None)
    return q


def mast(name, x, y, z, h, M, p=None):
    """A thin antenna mast with cross arms and a red light on top."""
    K.beam(f"{name}_m", (x, y, z), (x, y, z + h), .12, M["steel"], parent=p)
    for k in range(2):
        zz = z + h * (.55 + .25 * k)
        K.beam(f"{name}_a{k}", (x - .6, y, zz), (x + .6, y, zz), .05, M["steel"], parent=p)
    red_light(f"{name}_rl", (x, y, z + h + .1), p, r=.16)


def csq(hw, c):
    """A square of half-width hw with its corners cut by c."""
    return [(-hw + c, -hw), (hw - c, -hw), (hw, -hw + c), (hw, hw - c), (hw - c, hw), (-hw + c, hw), (-hw, hw - c), (-hw, -hw + c)]


def square_tower(name, x, y, w, h, M, lattice_side=-1, windows=True):
    """A tall square tower: a sloped foot, a chamfered shaft with vertical fins and slot windows, a step, a
    narrower light upper shaft, a crown with lamps, a lattice running up one side, a mast with a red light."""
    q = part(name, (x, y, 0))
    hw = w / 2
    batter_block(f"{name}_foot", -hw, hw, -hw, hw, 0, 5.0, M["conc"], q, front=2.0, back=2.0, ends=2.0)
    zs = h * .62
    K.loft(f"{name}_shaft", [(5.0, csq(hw, .8)), (zs, csq(hw, .8))], M["conc"], parent=q, chamfer=.05)
    K.loft(f"{name}_step", [(zs, csq(hw + .45, .95)), (zs + 1.1, csq(hw + .45, .95))], M["conc_d"], parent=q, chamfer=.04)
    K.loft(f"{name}_upper", [(zs + 1.1, csq(hw * .78, .6)), (h, csq(hw * .78, .6))], M["conc_l"], parent=q, chamfer=.05)
    K.loft(f"{name}_crown", [(h, csq(hw * .78 + .35, .7)), (h + 1.3, csq(hw * .78 + .35, .7))], M["conc_d"], parent=q, chamfer=.04)
    for s in (-1, 1):
        blk(f"{name}_fin{s}", s * hw * .55 - .22, s * hw * .55 + .22, -hw - .7, -hw + .1, 5.0, zs, M["conc_d"], q)
        blk(f"{name}_fins{s}", hw - .1, hw + .7, s * hw * .55 - .22, s * hw * .55 + .22, 5.0, zs, M["conc_d"], q)
    if windows:
        for k in range(int((zs - 8.0) / 3.2)):
            z = 7.5 + k * 3.2
            blk(f"{name}_w{k}", -.55, .55, -hw - .06, -hw + .02, z, z + 1.9, M["glass_c"], q, ch=0)
            blk(f"{name}_ws{k}", hw - .02, hw + .06, -.5, .5, z + .6, z + 1.6, M["glass_c"], q, ch=0)
        window_row(f"{name}_uw", -hw * .78 + .5, hw * .78 - .5, -hw * .78, h - 2.4, h - 1.4, M, q, w=.8, gap=.5)
    if lattice_side:
        K.lattice(f"{name}_lat", (lattice_side * (hw + 1.3), 0, 0), zs + 4.0, 2.2, M["frame"], bay=2.2, chord=.14,
                  brace=.06, parent=q)
    mast(f"{name}_mast", hw * .3, hw * .2, h + 1.3, 7.0, M, q)
    for s in (-1, 1):
        red_light(f"{name}_crl{s}", (s * (hw * .78 + .2), -hw * .78 - .2, h + 1.4), q)
    return q


def tank_modules(name, x0, y0, n, M, w=4.4, d=6.0, h=6.0, gap=0.8):
    """A row of tank modules: sloped-front housings, each carrying a pressure tank, with pipes between them."""
    for k in range(n):
        xa = x0 + k * (w + gap)
        batter_block(f"{name}{k}", xa, xa + w, y0, y0 + d, 0, h, M["conc_l"], front=1.6, top_chamfer=1.0)
        capsule_tank(f"{name}{k}_t", (xa + w / 2, y0 + d / 2 + .4, h + .95), d - 1.0, 1.2, M, heading=math.pi / 2)
        # a louvred vent on the sloped front (which runs from y0 - 1.6 at the ground to y0 at h - 1)
        sp = lambda x, z, e: _slope_point(y0, 0, h - 1.0, 1.6, x, z, e)
        quad(f"{name}{k}_vent", [sp(xa + .8, h - 3.0, .02), sp(xa + w - .8, h - 3.0, .02), sp(xa + w - .8, h - 1.8, .02),
                                 sp(xa + .8, h - 1.8, .02)], M["recess"])
        for j in range(4):
            z = h - 2.85 + j * .3
            bar(f"{name}{k}_sl{j}", sp(xa + .8, z, .06), sp(xa + w - .8, z, .06), .1, .08, M["conc_d"])
        if k < n - 1:
            for j, yy in enumerate((y0 + 1.5, y0 + 3.0)):
                K.cyl(f"{name}{k}_p{j}", .22, h - .5, (xa + w + gap / 2, yy, (h - .5) / 2), M["steel"], verts=12)


def sphere_frame(name, x, y, M, r=2.0):
    """Two spherical tanks side by side inside a box frame."""
    ex, ey, ez = 2 * r + .7, r + .5, 2 * r + 1.6
    for s in (-1, 1):
        K.sphere(f"{name}_s{s}", r, (x + s * (r + .3), y, r + .9), M["white"], segs=32)
        blk(f"{name}_sad{s}", x + s * (r + .3) - .9, x + s * (r + .3) + .9, y - r * .7, y + r * .7, 0, 1.0, M["conc_d"], ch=.05)
    c = [(x + sx * ex, y + sy * ey) for sx in (-1, 1) for sy in (-1, 1)]
    for (cx, cy) in c:
        K.beam(f"{name}_c{cx}{cy}", (cx, cy, 0), (cx, cy, ez), .22, M["frame"], round_=False)
    for z in (ez, ez * .5):
        for (a, b) in (((-1, -1), (1, -1)), ((-1, 1), (1, 1)), ((-1, -1), (-1, 1)), ((1, -1), (1, 1))):
            K.beam(f"{name}_b{z}{a}{b}", (x + a[0] * ex, y + a[1] * ey, z), (x + b[0] * ex, y + b[1] * ey, z), .16, M["frame"], round_=False)
