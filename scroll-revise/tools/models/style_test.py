"""The planet version's style test: three buildings in the new look (the Outpost Hub, the Ore Mine and a Solar
Array), each on a patch of lunar ground, rendered by day (low Sun, long shadows) and by night (floodlights and lit
windows), for approval before the rest are made (docs/planet/14-art-direction.md).

The look is a spaceship's: angular hulls covered in real armour plates (tools/models/plating.py) with grooves,
recessed bays and vents between them; rows of small lit windows; greys only, with white and blue-white lights.

    <venv>/bin/python tools/models/style_test.py OUT_DIR [--only hub|mine|solar] [--samples 64] [--quick]
"""
import argparse
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import bpy  # noqa: E402
import bmesh  # noqa: E402
from mathutils import Vector  # noqa: E402

import plating as P  # noqa: E402
import scifi_kit as K  # noqa: E402


def hull(name, pts, mat, chamfer=0.1, parent=None):
    """An angular solid: the convex hull of the points, its flat sides merged, edges chamfered."""
    bm = bmesh.new()
    for p in pts:
        bm.verts.new(p)
    bmesh.ops.convex_hull(bm, input=bm.verts[:])
    bmesh.ops.dissolve_limit(bm, angle_limit=math.radians(1.0), verts=bm.verts[:], edges=bm.edges[:])
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])
    if chamfer > 0:
        bmesh.ops.bevel(bm, geom=bm.edges[:], offset=chamfer, segments=1, affect="EDGES", profile=0.5, clamp_overlap=True)
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    return K._obj(name, me, mat, parent=parent)


def along_x(name, x0, length, y, z, sections, mat, chamfer=0.1, parent=None):
    """A loft lying along +x from x0: sections [(distance, [(up, side), ...])]."""
    o = K.loft(name, [(d, [(-u, s) for (u, s) in pts]) for d, pts in sections], mat, chamfer=chamfer, parent=parent)
    o.rotation_euler = (0, math.pi / 2, 0)
    o.location = (x0, y, z)
    return o


def module(name, x0, x1, y, z, r, M, mat="hull_l", ribs=3, windows=None):
    """A habitat module lying along x: a flattened hexagonal hull with a tapered nose, armoured rib frames."""
    L = x1 - x0
    hexs = lambda rr: [(rr * math.cos(a) * .82, rr * math.sin(a)) for a in [math.radians(30 + 60 * k) for k in range(6)]]
    o = along_x(name, x0, L, y, z, [(0, hexs(r)), (L - 2.8, hexs(r)), (L, hexs(r * .55))], M[mat], chamfer=.12)
    if windows:
        P.options(o, windows=windows, window_w=1.4)
    for k in range(ribs):
        d = (k + .5) * (L - 2.8) / ribs
        along_x(f"{name}_rib{k}", x0 + d - .35, .7, y, z, [(0, hexs(r + .3)), (.7, hexs(r + .3))], M["hull_d"], chamfer=.08)
    K.box(f"{name}_lamp", (.06, r * .5, .14), (x1 + .02, y, z - .1), M["light_w"], chamfer=0)
    return o


def hub(M):
    """The Outpost Hub: an armoured command hull (sloped base, a lit window gallery under an overhang, a sloped
    crown with a wedge-shaped bridge), corner buttresses, an airlock, habitat modules, heat-sink fins, a hangar,
    and a landing pad with an angular ship on it."""
    sec = lambda r: K.poly(4, r, math.pi / 4, 1.3, 1.0, 0.3)
    body = K.loft("cmd_hull", [(0, sec(17.6)), (2.4, sec(16.9)), (2.4, sec(16.0)), (5.2, sec(16.0)), (5.2, sec(17.3)),
                               (6.2, sec(17.3)), (8.6, sec(13.6)), (9.2, sec(12.8))], M["hull_l"], chamfer=.08)
    P.options(body, windows=[(3.2, 4.5)], window_w=1.5)
    # buttresses on the four diagonal corners
    base = sec(17.6)
    for k in range(4):
        a, b = Vector((*base[2 * k], 0)), Vector((*base[2 * k + 1], 0))
        mid = (a + b) / 2
        out = Vector((b.y - a.y, a.x - b.x, 0)).normalized()
        if out.dot(mid) < 0:
            out = -out
        side = (b - a).normalized()
        pts = []
        for s in (-.6, .6):
            pts += [mid + side * s - out * .6, mid + side * s + out * 3.4, mid + side * s - out * .6 + Vector((0, 0, 6.0)),
                    mid + side * s + out * 1.4 + Vector((0, 0, 1.4))]
        hull(f"buttress{k}", pts, M["hull_d"], chamfer=.08)
        K.sphere(f"btl{k}", .2, mid + out * 0.9 + Vector((0, 0, 4.6)), M["light_r" if k % 2 else "light_g"], segs=8)
    # the bridge: a wedge on the crown, glazed all round
    plan = [(-6.5, 4.0), (-6.5, -1.0), (-3.2, -5.0), (3.2, -5.0), (6.5, -1.0), (6.5, 4.0)]
    sc = lambda f, dz=0: [(x * f, y * f + dz) for x, y in plan]
    br = K.loft("bridge", [(0, sc(1.0)), (1.0, sc(1.08)), (2.6, sc(1.0)), (3.5, sc(.78, .4))], M["hull_d"], loc=(-4.5, -2.0, 9.2), chamfer=.08)
    P.options(br, windows=[(10.45, 11.6)], window_w=1.1)
    # mast with a radar bar, a dish and a strobe
    K.loft("mast", [(0, K.poly(4, 1.2, math.pi / 4)), (5, K.poly(4, .85, math.pi / 4)), (13, K.poly(4, .4, math.pi / 4))], M["hull_l"], loc=(8, 4.5, 9.2), chamfer=.04)
    K.box("radar", (5.2, .5, .45), (8, 4.5, 15.6), M["hull_d"], chamfer=.06)
    K.sphere("strobe", .28, (8, 4.5, 22.3), M["light_w"], segs=10)
    dish = K.sphere("dish", 1.8, (12.5, 7.5, 10.2), M["steel"], segs=24, half=True)
    dish.rotation_euler = (math.radians(-60), 0, math.radians(40))
    K.greebles("deck", (3, 3, 9.25), (0, 0, 1), (1, 0, 0), (0, 1, 0), 18, 12, 26, M, seed=3, tall=.5)
    # the airlock on the front, with a ramp
    al = hull("airlock", [(-3.2, -13.6, 0), (3.2, -13.6, 0), (-3.2, -19.2, 0), (3.2, -19.2, 0), (-3.2, -13.6, 5.6), (3.2, -13.6, 5.6),
                          (-2.6, -18.4, 4.6), (2.6, -18.4, 4.6), (-3.2, -19.2, 3.6), (3.2, -19.2, 3.6)], M["hull_d"], chamfer=.08)
    K.box("al_frame", (3.4, .3, 3.2), (0, -19.3, .2), M["hazard"], chamfer=.03)
    K.box("al_door", (2.6, .3, 2.7), (0, -19.4, .25), M["dark"], chamfer=.02)
    K.box("al_lamp", (2.4, .1, .12), (0, -19.6, 3.15), M["light_w"], chamfer=0)
    K.box("ramp", (3.0, 4.0, .25), (0, -21.3, 0), M["steel"], chamfer=0).rotation_euler = (math.radians(-3.5), 0, 0)
    K.label("SHK-01", (-9.5, -15.55, 5.4), (math.pi / 2, 0, 0), .75, M["decal"])
    # east: two habitat modules on saddles
    module("modE", 18.0, 38, 0, 3.6, 3.4, M, windows=[(4.0, 5.0)])
    module("modE2", 18.0, 30, 8.6, 2.7, 2.4, M, mat="hull_d", ribs=2)
    for x in (24, 33):
        K.box(f"saddle{x}", (1.6, 6.4, .9), (x, 0, 0), M["hull_d"], chamfer=.1)
    # north: heat-sink fins on a plinth
    K.box("fin_base", (17, 3.4, 1.0), (-1.6, 19.0, 0), M["hull_d"], chamfer=.1)
    for k in range(10):
        f = K.box(f"fin{k}", (.2, 6.5, 5.0), (-9.4 + k * 1.75, 19.6, .9), M["hull_l"], chamfer=.03)
        f.rotation_euler = (math.radians(-16), 0, 0)
        P.options(f, size=(.7, 1.8))
    # west: a hangar with sloped walls; its door faces the pad
    hg = K.loft("hangar", [(0, [(-11, -8), (11, -8), (11, 8), (-11, 8)]), (6.8, [(-10, -7), (10, -7), (10, 7), (-10, 7)]),
                           (8.6, [(-6.5, -4.5), (6.5, -4.5), (6.5, 4.5), (-6.5, 4.5)])], M["hull_d"], loc=(-35, 3, 0), chamfer=.1)
    K.box("hg_frame", (11, .5, 6.6), (-35, -5.1, 0), M["hazard"], chamfer=0)
    K.box("hg_door", (10, .4, 6.0), (-35, -5.3, 0), M["hull_l"], chamfer=0)
    for k in range(12):
        K.box(f"hg_rib{k}", (9.6, .1, .07), (-35, -5.52, .3 + k * .5), M["dark"], chamfer=0)
    K.box("hg_lamp", (9.0, .1, .16), (-35, -5.4, 6.75), M["light_w"], chamfer=0)
    K.label("02", (-39.4, -5.55, 4.3), (math.pi / 2, 0, 0), 1.1, M["decal"])
    K.greebles("hg_roof", (-35, 3, 8.65), (0, 0, 1), (1, 0, 0), (0, 1, 0), 11, 7, 12, M, seed=5)
    # cable tray
    for k in range(5):
        K.box(f"tray_leg{k}", (.2, .2, .9), (-6 + k * -4.5, -19.5, 0), M["steel"], chamfer=0)
    K.box("tray", (20, .7, .2), (-15, -19.5, .9), M["hull_d"], chamfer=0)
    # --- the landing pad: a sintered slab, pale edge markings, blue-white edge lights
    sx, sy = -2, -50
    K.box("strip", (46, 30, .5), (sx, sy, -.1), M["slab"], chamfer=.1)
    for (dx, dy, w, h) in ((0, 14.6, 46, .5), (0, -14.6, 46, .5), (22.6, 0, .5, 30), (-22.6, 0, .5, 30)):
        K.box(f"edge{dx}{dy}", (w, h, .05), (sx + dx, sy + dy, .4), M["hazard"], chamfer=0)
    for k in range(12):
        for yy in (-15.2, 15.2):
            K.box(f"elight{k}{yy}", (.35, .35, .15), (sx - 22 + k * 4, sy + yy, .4), M["light_c"], chamfer=0)
    for (dx, dy, w, h) in ((0, 7, 24, .35), (0, -7, 24, .35), (12, 0, .35, 14), (-12, 0, .35, 14)):
        K.box(f"mark{dx}{dy}", (w, h, .04), (sx + dx, sy + dy, .41), M["decal"], chamfer=0)
    K.label("PAD 1", (sx - 18, sy - 12.5, .42), (0, 0, 0), 2.0, M["decal"])
    for k in range(4):
        w = K.box(f"blast{k}", (1.8, 7, 3.2), (sx - 26.2, sy - 10.5 + k * 7.1, 0), M["hull_d"], chamfer=.12)
        w.rotation_euler = (0, math.radians(14), 0)
    for (cx, cy) in ((sx - 24, sy + 16), (sx + 24, sy + 16), (sx - 24, sy - 16), (sx + 24, sy - 16)):
        K.beam(f"pole{cx}{cy}", (cx, cy, 0), (cx, cy, 12), .3, M["steel"])
        K.floodlight(f"flood{cx}{cy}", (cx, cy, 12.2), (sx, sy, 0), energy=260000, mats=M)
    ship(M, sx + 7, sy + 1, math.radians(-30))
    K.floodlight("hubflood1", (14, -20, 11), (2, -24, 0), energy=180000, mats=M)
    K.floodlight("hubflood2", (-18, -14, 11), (-30, -8, 0), energy=180000, mats=M)
    K.point_light("glow_in", (0, -10, 4), 2500, (.85, .92, 1.0))
    K.point_light("glow_hg", (-35, -8, 7.5), 1500, (.85, .92, 1.0))


def ship(M, x, y, heading):
    """A medium cargo ship: a flat angular wedge hull with a raised spine, a framed canopy, side engine pods and
    landing legs, nose pointing along `heading`."""
    root = bpy.data.objects.new("ship", None)
    bpy.context.scene.collection.objects.link(root)
    root.location = (x, y, 2.0)
    root.rotation_euler = (0, 0, heading)
    # plan outline at a few heights: (x along the ship, y across)
    hullpts = []
    for (z, sh, nose) in ((0.0, .7, 8.0), (.9, 1.0, 11.0), (1.7, .78, 9.0), (2.1, .45, 5.0)):
        for (px, py) in ((-8.0, -5.6), (-8.0, 5.6), (-2.0, 6.2), (4.5, 2.6), (nose, .5), (nose, -.5), (4.5, -2.6), (-2.0, -6.2)):
            hullpts.append((px, py * sh, z))
    h = hull("ship_hull", hullpts, M["hull_l"], chamfer=.06, parent=root)
    P.options(h, size=(.5, 1.6), lift=(.04, .06, .08), recess=.08)
    spine = hull("ship_spine", [(-7.8, -1.8, 1.9), (-7.8, 1.8, 1.9), (2.0, -1.2, 1.9), (2.0, 1.2, 1.9),
                                (-7.4, -1.1, 2.8), (-7.4, 1.1, 2.8), (-.5, -.7, 2.6), (-.5, .7, 2.6)], M["hull_d"], chamfer=.05, parent=root)
    P.options(spine, size=(.4, 1.2))
    # canopy: dark glass with frame struts
    cpts = [(3.2, -1.5, 1.95), (3.2, 1.5, 1.95), (7.0, -.7, 1.45), (7.0, .7, 1.45), (3.6, -1.1, 2.6), (3.6, 1.1, 2.6), (5.4, -.6, 2.15), (5.4, .6, 2.15)]
    hull("ship_canopy", cpts, M["glass"], chamfer=.03, parent=root)
    for (a, b) in (((3.6, 0, 2.65), (7.05, 0, 1.5)), ((3.6, -1.12, 2.62), (7.05, -.72, 1.48)), ((3.6, 1.12, 2.62), (7.05, .72, 1.48)),
                   ((5.4, -1.3, 2.25), (5.4, 1.3, 2.25))):
        K.beam(f"cstrut{a}{b}", a, b, .09, M["hull_d"], parent=root, round_=False)
    # engine pods on the flanks, glowing at the back
    for s in (-1, 1):
        pod = hull(f"pod{s}", [(-8.6, s * 4.4, .2), (-8.6, s * 7.0, .2), (-8.6, s * 4.4, 1.5), (-8.6, s * 6.8, 1.4),
                               (-2.5, s * 5.0, .4), (-2.5, s * 6.6, .4), (-2.5, s * 5.0, 1.2), (-2.5, s * 6.4, 1.15)], M["hull_d"], chamfer=.06, parent=root)
        P.options(pod, size=(.4, 1.1))
        K.box(f"thr{s}", (.08, 2.0, .9), (-8.7, s * 5.7, .85), M["thrust"], chamfer=0, parent=root, base=False)
        K.sphere(f"wing_nav{s}", .14, (-2.6, s * 6.9, .8), M["light_r" if s < 0 else "light_g"], segs=8, parent=root)
    for (fx, fy) in ((-5, -3.6), (-5, 3.6), (4, -2.2), (4, 2.2)):
        K.beam(f"leg{fx}{fy}", (fx, fy, .2), (fx * 1.05, fy * 1.12, -1.8), .24, M["steel"], parent=root, round_=False)
        K.box(f"foot{fx}{fy}", (1.1, .9, .14), (fx * 1.05, fy * 1.12, -1.95), M["hull_d"], chamfer=0, parent=root)
    K.box("ship_lamp", (.4, .4, .1), (-2, 0, -.05), M["light_w"], chamfer=0, parent=root, base=False)


def solar(M):
    """A vertical tracking solar array: an armoured turret on a heavy plinth, an angular mast, and two tall panel
    wings in armoured frames."""
    pl = K.loft("plinth", [(0, K.poly(8, 5.6, math.pi / 8)), (1.1, K.poly(8, 5.3, math.pi / 8)), (1.7, K.poly(8, 4.4, math.pi / 8))], M["hull_d"], chamfer=.08)
    P.options(pl, size=(.6, 1.8))
    for k in range(8):
        a = math.pi / 8 + k * math.pi / 4 + math.pi / 8
        c = Vector((math.cos(a), math.sin(a), 0))
        s = Vector((-c.y, c.x, 0))
        pts = [c * 5.0 + s * t + Vector((0, 0, z)) for t in (-.35, .35) for z in (0, 1.4)] + [c * 6.6 + s * t for t in (-.35, .35)]
        hull(f"anchor{k}", pts, M["hull_l"], chamfer=.04)
    head = bpy.data.objects.new("sun_head", None)
    bpy.context.scene.collection.objects.link(head)
    head.location = (0, 0, 1.7)
    head.rotation_euler = (0, 0, math.radians(160))
    sq = lambda r: K.poly(4, r, math.pi / 4, 1.0, 1.0, 0.28)
    tu = K.loft("turret", [(0, sq(3.4)), (2.4, sq(3.2)), (3.4, sq(2.3))], M["hull_l"], parent=head, chamfer=.06)
    P.options(tu, size=(.5, 1.5))
    K.greebles("tur", (0, 0, 3.46), (0, 0, 1), (1, 0, 0), (0, 1, 0), 3, 3, 6, M, seed=9, parent=head, tall=.4)
    ms = K.loft("mast", [(3.4, sq(1.2)), (34, sq(.8))], M["hull_d"], parent=head, chamfer=.05)
    P.options(ms, size=(.6, 2.2))
    for side in (-1, 1):
        x0 = side * 1.1
        for row in range(10):
            z = 5.0 + row * 2.85
            K.box(f"arm{side}{row}", (11, .22, .22), (x0 + side * 5.5, -.2, z - .1), M["dark"], chamfer=0, parent=head)
            for col in range(4):
                cx = x0 + side * (1.4 + col * 2.6)
                K.box(f"pan{side}{row}{col}", (2.5, .1, 2.75), (cx, .1, z - 1.38), M["cells"], chamfer=0, parent=head)
        xe = x0 + side * 11.2
        for (nm, sz, loc) in (("O", (.6, .6, 30.4), (xe, -.05, 3.4)), ("T", (11.2, .6, .6), (x0 + side * 5.6, -.05, 33.5)),
                              ("B", (11.2, .6, .6), (x0 + side * 5.6, -.05, 3.0))):
            fr = K.box(f"frame{nm}{side}", sz, loc, M["hull_d"], chamfer=.05, parent=head)
            P.options(fr, size=(.5, 1.4), lift=(.03, .05))
        K.sphere(f"tip{side}", .25, (xe, -.4, 34.3), M["light_r"], segs=8, parent=head)
    K.sphere("beacon", .3, (0, 0, 34.6), M["light_w"], segs=10, parent=head)
    cab = K.loft("cabinet", [(0, sq(1.3)), (1.8, sq(1.2)), (2.3, sq(.8))], M["hull_l"], loc=(6.8, -4.8, 0), chamfer=.04)
    P.options(cab, size=(.35, .9))
    K.box("cab_screen", (.9, .05, .5), (6.8, -5.62, 1.0), M["screen"], chamfer=0)
    K.label("SA-07", (6.8, -5.65, 1.68), (math.pi / 2, 0, 0), .3, M["decal"])
    K.pipe("cable", [(5.7, -4.8, .3), (4.4, -3.4, .2), (3.6, -2.2, .9)], .15, M["rubber"])
    for k in range(6):
        K.box(f"trayleg{k}", (.16, .16, .7), (8.5 + k * 5, -4.8, 0), M["steel"], chamfer=0)
    K.box("tray", (28, .6, .18), (21, -4.8, .7), M["hull_d"], chamfer=0)
    K.floodlight("solflood", (9, -9, 7), (0, 0, 2), energy=160000, mats=M)
    K.floodlight("solflood2", (-8, -10, 6), (0, 2, 12), energy=120000, mats=M)


def mine(M, pit=(-18.0, 6.0)):
    """The Ore Mine: a terraced pit worked by an armoured bucket-wheel excavator, an armoured conveyor up to a
    hopper and an angular loading hangar."""
    px, py = pit
    ang = math.radians(210)
    base = Vector((px + 17 * math.cos(ang), py + 17 * math.sin(ang), -3.0))
    for s_ in (-1, 1):
        o = Vector((-math.sin(ang), math.cos(ang), 0)) * (s_ * 3.6)
        tr = K.box(f"track{s_}", (13, 2.8, 2.2), (base.x + o.x, base.y + o.y, base.z), M["hull_d"], chamfer=.5)
        tr.rotation_euler = (0, 0, ang)
        P.options(tr, size=(.6, 1.4), lift=(.05, .08))
    K.cyl("turntable", 4.6, 1.2, (base.x, base.y, base.z + 2.8), M["steel"], verts=40)
    upper = bpy.data.objects.new("roll_upper", None)
    bpy.context.scene.collection.objects.link(upper)
    upper.location = (base.x, base.y, base.z + 3.4)
    upper.rotation_euler = (0, 0, ang)
    hs = [(-6, -4), (5, -4), (6.5, -2.5), (6.5, 2.5), (5, 4), (-6, 4)]
    K.loft("house", [(0, [(x * .94, y * .9) for x, y in hs]), (1.2, hs), (4.5, hs), (6.0, [(x * .85, y * .8) for x, y in hs])], M["hull_l"], parent=upper, chamfer=.1)
    cab = K.loft("cab", [(0, [(-1.5, -1.6), (1.5, -1.6), (1.9, 0), (1.5, 1.6), (-1.5, 1.6)]), (2.4, [(-1.3, -1.4), (1.3, -1.4), (1.6, 0), (1.3, 1.4), (-1.3, 1.4)]),
                         (2.9, [(-1.0, -1.1), (.9, -1.1), (1.1, 0), (.9, 1.1), (-1.0, 1.1)])], M["hull_d"], loc=(6.6, -2.4, 3.0), parent=upper, chamfer=.06)
    P.options(cab, windows=[(4.15, 5.05)], window_w=.9, size=(.4, 1.0))
    K.greebles("house_top", (0, 0, 6.06), (0, 0, 1), (1, 0, 0), (0, 1, 0), 8, 5, 14, M, seed=4, parent=upper)
    K.label("EX-3", (-1.0, -4.25, 2.6), (math.pi / 2, 0, 0), 1.1, M["decal"], parent=upper)
    K.truss_beam("cwboom", (-4, 0, 5.5), (-15, 0, 7.5), 1.6, M["steel"], parent=upper)
    K.loft("cw", [(0, [(-2.4, -2), (2.4, -2), (2.4, 2), (-2.4, 2)]), (3.4, [(-2.0, -1.6), (2.0, -1.6), (2.0, 1.6), (-2.0, 1.6)])], M["hull_d"], loc=(-16.5, 0, 5.2), parent=upper, chamfer=.1)
    wheel_c = Vector((10.5, 0, 0.3))
    K.truss_beam("boom", (5, 0, 5), wheel_c + Vector((-1.5, 0, 1.0)), 2.0, M["steel"], parent=upper)
    K.beam("boom_belt", (5, 0, 4.4), wheel_c + Vector((-2, 0, 0.6)), .5, M["rubber"], parent=upper, round_=False)
    K.lattice("pylon", (2, 0, 6.0), 8.5, 1.6, M["steel"], bay=2.2, chord=.16, brace=.07, parent=upper, taper=.6)
    K.beam("stay_a", (2, 0, 14.5), wheel_c + Vector((-1.5, 0, 1.6)), .1, M["steel"], parent=upper)
    K.beam("stay_b", (2, 0, 14.5), (-15, 0, 9.2), .1, M["steel"], parent=upper)
    K.sphere("pylon_strobe", .25, (2, 0, 14.8), M["light_r"], segs=8, parent=upper)
    wheel = bpy.data.objects.new("roll_wheel", None)
    bpy.context.scene.collection.objects.link(wheel)
    wheel.parent = upper
    wheel.location = wheel_c
    K.ring("wheel_rim", 4.2, .35, (0, 0, 0), M["hull_d"], axis="Y", parent=wheel, segs=48)
    K.ring("wheel_rim2", 3.6, .2, (0, 0, 0), M["steel"], axis="Y", parent=wheel, segs=48)
    for k in range(12):
        a = k * math.pi / 6
        bk = K.box(f"bucket{k}", (1.5, 1.6, 1.2), (4.5 * math.cos(a), 0, 4.5 * math.sin(a) - .6), M["hull_l"], chamfer=.15, parent=wheel)
        bk.rotation_euler = (0, -a, 0)
        K.beam(f"spoke{k}", (0, 0, 0), (3.6 * math.cos(a), 0, 3.6 * math.sin(a)), .18, M["steel"], parent=wheel)
    K.cyl("hub_w", .9, 1.8, (0, 0, 0), M["hull_d"], axis="Y", parent=wheel)
    K.floodlight("boomflood", (base.x + 4, base.y - 7, base.z + 13), (base.x - 8, base.y - 6, -1), energy=220000, mats=M)
    K.floodlight("pitflood", (base.x + 8, base.y + 2, base.z + 14), (px, py, -6), energy=200000, mats=M)
    # --- armoured conveyor gallery from the pit up to the hopper
    c0 = Vector((px + 17.9, py + 6.5, -1.6))
    c1 = Vector((20, 4, 12))
    n = 6
    for k in range(n + 1):
        p = c0 + (c1 - c0) * (k / n)
        inside = math.hypot(p.x - px, p.y - py) < 24
        for s_ in (-1, 1):
            K.beam(f"cleg{k}{s_}", (p.x - s_ * .5, p.y + s_ * 1.4, -5.0 if inside else -1.5), (p.x, p.y + s_ * .6, p.z), .26, M["dark"], round_=False)
    d = c1 - c0
    gal = K.loft("gallery", [(0, [(-1.2, -1.0), (1.2, -1.0), (1.2, .6), (.7, 1.1), (-.7, 1.1), (-1.2, .6)]),
                             (d.length, [(-1.2, -1.0), (1.2, -1.0), (1.2, .6), (.7, 1.1), (-.7, 1.1), (-1.2, .6)])], M["hull_l"], chamfer=.06)
    gal.rotation_mode = "QUATERNION"
    gal.rotation_quaternion = Vector((0, 0, 1)).rotation_difference(d.normalized()) @ Vector((0, 0, 1)).rotation_difference(Vector((0, 0, 1)))
    # keep the gallery's flat side down: turn it so its local y is up
    fwd = d.normalized()
    up = Vector((0, 0, 1))
    side = fwd.cross(up).normalized()
    up2 = side.cross(fwd)
    from mathutils import Matrix
    gal.rotation_quaternion = Matrix((side, up2, fwd)).transposed().to_quaternion()
    gal.location = c0 + Vector((0, 0, .6))
    P.options(gal, size=(.7, 2.2))
    # --- hopper and an angular loading hangar
    hx, hy = 26, 4
    K.prism("hopper", 4, 6.5, 2.0, 7, (hx, hy, 7.5), M["hull_d"], rot=(math.pi, 0, 0), phase=math.pi / 4)
    K.box("hopper_top", (9.6, 9.6, 1.0), (hx, hy, 7.5), M["hull_l"])
    for (dx, dy) in ((-4, -4), (4, -4), (-4, 4), (4, 4)):
        K.beam(f"hleg{dx}{dy}", (hx + dx, hy + dy, -1), (hx + dx, hy + dy, 7.6), .45, M["dark"], round_=False)
    sh = K.loft("shed", [(0, [(-11, -8), (11, -8), (11, 8), (-11, 8)]), (1.6, [(-10.6, -7.6), (10.6, -7.6), (10.6, 7.6), (-10.6, 7.6)]),
                         (8, [(-10, -7), (10, -7), (10, 7), (-10, 7)]), (10.5, [(-6, -4), (6, -4), (6, 4), (-6, 4)])], M["hull_l"], loc=(hx + 16, hy - 2, -.5), chamfer=.1)
    P.options(sh, windows=[(5.6, 6.6)], window_w=1.5)
    K.box("shed_frame", (.5, 9, 6.6), (hx + 4.8, hy - 2, -.5), M["hazard"], chamfer=0)
    K.box("shed_door", (.3, 8, 6.0), (hx + 4.6, hy - 2, -.5), M["hull_d"], chamfer=0)
    K.box("shed_lamp", (.1, 7.5, .16), (hx + 4.9, hy - 2, 6.4), M["light_w"], chamfer=0)
    K.label("ORE-02", (hx + 18, hy - 10.25, 2.4), (math.pi / 2, 0, 0), 1.3, M["decal"])
    K.greebles("shed_roof", (hx + 16, hy - 2, 10.12), (0, 0, 1), (1, 0, 0), (0, 1, 0), 11, 7, 16, M, seed=8)
    K.floodlight("shedflood", (hx - 2, hy - 12, 12), (hx - 6, hy - 4, 0), energy=200000, mats=M)
    K.point_light("shed_glow", (hx + 16, hy - 2, 4), 2000, (.85, .92, 1.0))


SCENES = {
    # name: (builder, ground spec, camera, target, sun elevation, sun azimuth, lens)
    "hub": (hub, dict(flats=[(-2, -16, 46, 38, 0.0, 22)], craters=[(80, 70, 30, 6), (-110, 40, 18, 3.5)], seed=5),
            (50, -66, 17), (-6, -8, 4.5), 14, -35, 28),
    "solar": (solar, dict(flats=[(10, -3, 24, 9, 0.0, 14)], craters=[(-70, 60, 25, 5), (50, 80, 14, 3)], seed=8, amp=2.5),
              (21, -33, 5), (0, 0, 15), 7, -110, 22),
    "mine": (mine, dict(flats=[(40, 2, 26, 14, 0.0, 22)], pits=[(-18, 6, 34, 9, 3)], heaps=[(-62, -24, 16, 7), (20, -9, 6, 3.0)],
                        craters=[(-120, -90, 24, 5)], seed=11),
             (14, -46, 18), (-22, 0, -1), 20, -70, 26),
}


def build_scene(name, quick=False):
    K.reset()
    P._opts.clear()
    builder, ground, cam, target, el, az, lens = SCENES[name]
    g = K.terrain(size=700, res=160 if quick else 220, **ground)
    K.rocks(g, n=35 if quick else 80, seed=7, flats=ground.get("flats", ()), size=700)
    M = K.palette(ground=0.0)
    builder(M)
    P.plate_all(M, seed=len(name))
    K.stars_world()
    K.sun(el, az, strength=5.5)
    es = bpy.data.lights.new("earthshine", "SUN")
    es.energy = 0.06
    es.color = (0.7, 0.8, 1.0)
    eo = bpy.data.objects.new("earthshine", es)
    bpy.context.scene.collection.objects.link(eo)
    eo.rotation_euler = (math.radians(50), 0, math.radians(30))
    K.camera(cam, target, lens)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("out")
    ap.add_argument("--only")
    ap.add_argument("--samples", type=int, default=64)
    ap.add_argument("--quick", action="store_true")
    ap.add_argument("--day", action="store_true", help="day renders only")
    ap.add_argument("--res", default="1280x800")
    ap.add_argument("--cam", help="override camera: x,y,z,tx,ty,tz,lens")
    args = ap.parse_args(sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:])
    os.makedirs(args.out, exist_ok=True)
    res = tuple(int(v) for v in args.res.split("x"))
    for name in ([args.only] if args.only else SCENES):
        build_scene(name, args.quick)
        if args.cam:
            v = [float(t) for t in args.cam.split(",")]
            bpy.data.objects.remove(bpy.context.scene.camera)
            K.camera(tuple(v[:3]), tuple(v[3:6]), v[6])
        K.render(os.path.join(args.out, f"{name}_day.png"), res, args.samples, night=False)
        if not args.day:
            K.render(os.path.join(args.out, f"{name}_night.png"), res, args.samples, night=True, exposure=1.2)
        print("rendered", name, flush=True)


if __name__ == "__main__":
    main()
