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
    and a landing pad with a rocket standing on it."""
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
    rx, ry = sx + 6, sy + 6   # where the rocket stands, inside a marked square
    for (dx, dy, w, h) in ((0, 7, 14, .35), (0, -7, 14, .35), (7, 0, .35, 14), (-7, 0, .35, 14)):
        K.box(f"mark{dx}{dy}", (w, h, .04), (rx + dx, ry + dy, .41), M["decal"], chamfer=0)
    K.label("PAD 1", (sx - 18, sy - 12.5, .42), (0, 0, 0), 2.0, M["decal"])
    for k in range(4):
        w = K.box(f"blast{k}", (1.8, 7, 3.2), (sx - 26.2, sy - 10.5 + k * 7.1, 0), M["hull_d"], chamfer=.12)
        w.rotation_euler = (0, math.radians(14), 0)
    for (cx, cy) in ((sx - 24, sy + 16), (sx + 24, sy + 16), (sx - 24, sy - 16), (sx + 24, sy - 16)):
        K.beam(f"pole{cx}{cy}", (cx, cy, 0), (cx, cy, 12), .3, M["steel"])
        K.floodlight(f"flood{cx}{cy}", (cx, cy, 12.2), (rx, ry, 0), energy=260000, mats=M)
    rocket(M, rx, ry)
    K.floodlight("hubflood1", (14, -20, 11), (2, -24, 0), energy=180000, mats=M)
    K.floodlight("hubflood2", (-18, -14, 11), (-30, -8, 0), energy=180000, mats=M)
    K.point_light("glow_in", (0, -10, 4), 2500, (.85, .92, 1.0))
    K.point_light("glow_hg", (-35, -8, 7.5), 1500, (.85, .92, 1.0))


def rocket(M, x, y):
    """A lunar transport rocket standing on the pad: a plated round body (its sixteen flat sides carry long,
    calm plates) with a crew deck near the top, a dark interstage band, an ogive nose, three engine bells under
    a thrust skirt, four landing legs, and a service tower with a crew walkway on the far side."""
    ring = lambda r: K.poly(16, r, math.pi / 16)
    base, R = 2.6, 2.0
    body = K.loft("rkt_body", [(base, ring(R)), (base + 12.0, ring(R)), (base + 14.0, ring(R * .86)), (base + 15.6, ring(R * .6)),
                               (base + 16.6, ring(R * .3)), (base + 17.1, ring(.12))], M["hull_l"], loc=(x, y, 0), chamfer=.03)
    P.options(body, windows=[(base + 10.4, base + 11.0)], window_w=.55, size=(1.2, 3.6), accent=0, recess=0, vent=0, double=.03)
    K.loft("rkt_band", [(base + 6.8, ring(R + .05)), (base + 7.8, ring(R + .05))], M["hull_d"], loc=(x, y, 0), chamfer=.02)
    K.loft("rkt_skirt", [(base - 1.1, ring(R * .92)), (base + .2, ring(R + .05))], M["hull_d"], loc=(x, y, 0), chamfer=.03)
    P.options(bpy.data.objects["rkt_band"], off=True)
    P.options(bpy.data.objects["rkt_skirt"], off=True)
    for k in range(3):
        a = k * 2 * math.pi / 3 + math.pi / 6
        K.prism(f"bell{k}", 20, .72, .26, 1.2, (x + .9 * math.cos(a), y + .9 * math.sin(a), base - 2.3), M["steel"])
    # four landing legs: a strut from the body down to a foot, and a brace back to the skirt
    for k in range(4):
        a = k * math.pi / 2 + math.pi / 4
        c, s_ = math.cos(a), math.sin(a)
        foot = (x + 5.0 * c, y + 5.0 * s_, .3)
        K.beam(f"leg{k}", (x + 1.95 * c, y + 1.95 * s_, base + 4.5), foot, .26, M["hull_d"], round_=False)
        K.beam(f"legb{k}", (x + 2.0 * c, y + 2.0 * s_, base + .3), (x + 4.0 * c, y + 4.0 * s_, 1.4), .16, M["steel"])
        K.prism(f"foot{k}", 8, .75, .55, .3, (foot[0], foot[1], 0), M["hull_d"])
    # small thruster pods near the top, a strobe on the nose, a name on the side
    for k in range(4):
        a = k * math.pi / 2
        K.box(f"rcs{k}", (.4, .4, .6), (x + (R + .05) * math.cos(a), y + (R + .05) * math.sin(a), base + 12.4), M["hull_d"], chamfer=.04)
    K.sphere("rkt_strobe", .16, (x, y, base + 17.2), M["light_r"], segs=8)
    K.label("LT-4", (x + 1.45, y - 1.45, base + 4.6), (math.pi / 2, 0, math.radians(45)), .8, M["decal"])
    # service tower behind it (from the camera) with a walkway to the hatch
    tx, ty = x - 5.5, y + 1.0
    K.lattice("svc_tower", (tx, ty, 0), base + 12.0, 1.8, M["steel"], bay=2.0, chord=.14, brace=.06)
    h = base + 12.0
    hull("svc_cab", [(tx - 1.1, ty - 1.1, h), (tx + 1.1, ty - 1.1, h), (tx - 1.1, ty + 1.1, h), (tx + 1.1, ty + 1.1, h),
                     (tx - .85, ty - .85, h + 1.7), (tx + .85, ty - .85, h + 1.7), (tx - .85, ty + .85, h + 1.7), (tx + .85, ty + .85, h + 1.7)],
         M["hull_d"], chamfer=.05)
    K.beam("walkway", (tx + .8, ty - .7, base + 9.6), (x - 1.4, y + 1.2, base + 9.6), .8, M["steel"], round_=False)
    K.sphere("svc_light", .16, (tx, ty, h + 1.85), M["light_r"], segs=8)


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
            P.options(fr, size=(.7, 2.0), lift=(.012, .018))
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
    for (nm, x, y, z, tgt, en) in (("solflood", 9, -9, 7, (0, 0, 2), 160000), ("solflood2", -8, -10, 6, (0, 2, 12), 120000)):
        K.floodlight(nm, (x, y, z), tgt, energy=en, mats=M)


def tower(name, x, y, M, cab=False):
    """One end of the mining gantry: a bogie on a magnetic rail, an armoured A-frame and a machinery house."""
    K.box(f"{name}_found", (6, 12, 3.2), (x, y, -2.7), M["hull_d"], chamfer=.1)
    K.box(f"{name}_bogie", (5.4, 11, 2.2), (x, y, .5), M["hull_d"], chamfer=.12)
    for s_ in (-1, 1):
        hull(f"{name}_leg{s_}", [(x - 2.2, y + s_ * 5.2, 2.6), (x + 2.2, y + s_ * 5.2, 2.6), (x - 2.2, y + s_ * 2.8, 2.6), (x + 2.2, y + s_ * 2.8, 2.6),
                                 (x - 1.5, y + s_ * 2.0, 17.5), (x + 1.5, y + s_ * 2.0, 17.5), (x - 1.5, y + s_ * .6, 17.5), (x + 1.5, y + s_ * .6, 17.5)],
             M["hull_l"], chamfer=.06)
    hull(f"{name}_brace", [(x - 1.2, y - 4.0, 8.4), (x + 1.2, y - 4.0, 8.4), (x - 1.2, y + 4.0, 8.4), (x + 1.2, y + 4.0, 8.4),
                           (x - 1.2, y - 3.6, 9.6), (x + 1.2, y - 3.6, 9.6), (x - 1.2, y + 3.6, 9.6), (x + 1.2, y + 3.6, 9.6)], M["hull_d"], chamfer=.05)
    hs = [(-3.4, -4.2), (3.4, -4.2), (4.2, -3.0), (4.2, 3.0), (3.4, 4.2), (-3.4, 4.2), (-4.2, 3.0), (-4.2, -3.0)]
    h = K.loft(f"{name}_house", [(0, [(a * .9, b * .9) for a, b in hs]), (.8, hs), (3.4, hs), (4.4, [(a * .72, b * .78) for a, b in hs])],
               M["hull_d" if cab else "hull_l"], loc=(x, y, 17.5), chamfer=.06)
    if cab:
        P.options(h, windows=[(19.0, 20.3)], window_w=1.1)
    K.sphere(f"{name}_strobe", .25, (x, y, 22.2), M["light_r"], segs=8)


def mine(M, pit=(-18.0, 6.0)):
    """The Ore Mine: a gantry spanning the pit on two towers that ride magnetic rails; a trolley on the bridge
    lowers a telescopic mast to a cutter head working the pit floor. Ore goes up a covered conveyor to a refinery
    with silos and stacked ore canisters."""
    px, py = pit
    xl, xr = -56.0, 21.0
    # magnetic rails both sides of the pit
    for xx in (xl, xr):
        K.box(f"rail{xx}", (2.4, 64, .9), (xx, py - 4, -.3), M["hull_d"], chamfer=.1)
        for k in range(8):
            K.box(f"rail_l{xx}{k}", (.12, 2.2, .1), (xx + 1.21, py - 34 + k * 8, .25), M["light_c"], chamfer=0)
    tower("twl", xl, py, M)
    tower("twr", xr, py, M, cab=True)
    # the bridge: a plated box girder with a truss underneath
    sec = [(0, -2.2), (0, 2.2), (2.4, 2.9), (3.6, 2.0), (3.6, -2.0), (2.4, -2.9)]
    br = along_x("bridge", xl + 2, xr - xl - 4, py, 18.2, [(0, sec), (xr - xl - 4, sec)], M["hull_l"], chamfer=.06)
    n = 18
    for k in range(n):
        xa = xl + 3 + k * (xr - xl - 6) / n
        xb = xa + (xr - xl - 6) / n
        for s_ in (-1, 1):
            K.beam(f"tr{k}{s_}", (xa, py + s_ * 1.8, 18.2), (xb, py + s_ * 1.8, 16.6), .14, M["steel"], round_=False)
            K.beam(f"trb{k}{s_}", (xb, py + s_ * 1.8, 16.6), (xb, py + s_ * 1.8, 18.2), .12, M["steel"], round_=False)
        K.beam(f"trc{k}", (xb, py - 1.8, 16.6), (xb, py + 1.8, 16.6), .12, M["steel"], round_=False)
    for k in range(9):
        K.box(f"brl{k}", (.5, .1, .14), (xl + 6 + k * 8, py - 2.95, 20.4), M["light_w"], chamfer=0)
    # the trolley and its telescopic mast down to the cutter head
    tx = px - 4
    hull("trolley", [(tx - 3.5, py - 3.6, 21.6), (tx + 3.5, py - 3.6, 21.6), (tx - 3.5, py + 3.6, 21.6), (tx + 3.5, py + 3.6, 21.6),
                     (tx - 3.0, py - 3.0, 24.4), (tx + 3.0, py - 3.0, 24.4), (tx - 3.0, py + 3.0, 24.4), (tx + 3.0, py + 3.0, 24.4),
                     (tx - 3.5, py - 3.6, 16.0), (tx + 3.5, py - 3.6, 16.0), (tx - 3.5, py + 3.6, 16.0), (tx + 3.5, py + 3.6, 16.0)],
         M["hull_d"], chamfer=.08)
    sq = lambda r: K.poly(4, r, math.pi / 4, 1.0, 1.0, 0.22)
    for (r, z0, z1, mat) in ((1.6, 9.0, 16.2, "hull_l"), (1.25, 1.0, 9.4, "hull_d"), (.95, -6.2, 1.4, "hull_l")):
        K.loft(f"mast{r}", [(z0, sq(r)), (z1, sq(r))], M[mat], loc=(tx, py, 0), chamfer=.05)
        K.loft(f"collar{r}", [(z1 - .5, sq(r + .25)), (z1, sq(r + .25))], M["hull_d"], loc=(tx, py, 0), chamfer=.04)
    hexs = lambda rr: K.poly(6, rr, 0.0)
    K.loft("cutter", [(-8.4, hexs(1.0)), (-7.4, hexs(2.4)), (-6.2, hexs(2.2))], M["hull_d"], loc=(tx, py, 0), chamfer=.06)
    for k in range(6):
        a = k * math.pi / 3 + math.pi / 6
        K.box(f"emit{k}", (.5, .5, .12), (tx + 2.0 * math.cos(a), py + 2.0 * math.sin(a), -8.15), M["light_c"], chamfer=0)
    K.cyl("beam_glow", .9, .1, (tx, py, -8.95), M["thrust"], verts=24)
    K.point_light("cut_glow", (tx, py, -7.0), 6000, (.75, .88, 1.0))
    # covered conveyor from the right tower to the refinery
    c0 = Vector((xr + 3, py - 3, 2.6))
    c1 = Vector((33.0, -2.0, 9.0))
    d = c1 - c0
    gsec = [(-1.2, -1.0), (1.2, -1.0), (1.2, .6), (.7, 1.1), (-.7, 1.1), (-1.2, .6)]
    gal = K.loft("gallery", [(0, gsec), (d.length, gsec)], M["hull_l"], chamfer=.05)
    fwd = d.normalized()
    side = fwd.cross(Vector((0, 0, 1))).normalized()
    from mathutils import Matrix
    gal.rotation_mode = "QUATERNION"
    gal.rotation_quaternion = Matrix((side, side.cross(fwd), fwd)).transposed().to_quaternion()
    gal.location = c0
    for k in range(1, 4):
        p = c0 + d * (k / 4)
        hull(f"gleg{k}", [(p.x - .5, p.y - .9, 0), (p.x + .5, p.y - .9, 0), (p.x - .5, p.y + .9, 0), (p.x + .5, p.y + .9, 0),
                          (p.x - .35, p.y - .6, p.z - 1), (p.x + .35, p.y - .6, p.z - 1), (p.x - .35, p.y + .6, p.z - 1), (p.x + .35, p.y + .6, p.z - 1)],
             M["hull_d"], chamfer=.04)
    # the refinery: sloped armoured walls, a lit window band, roof plant
    rx, ry = 44, 2
    plan = lambda f: [(x * f, y * f) for x, y in [(-10, -7), (10, -7), (12, -4), (12, 4), (10, 7), (-10, 7), (-12, 4), (-12, -4)]]
    rf = K.loft("refinery", [(0, plan(1.0)), (2.2, plan(.96)), (2.2, plan(.92)), (4.6, plan(.92)), (4.6, plan(.98)), (5.4, plan(.98)), (8.6, plan(.74))],
                M["hull_l"], loc=(rx, ry, 0), chamfer=.06)
    P.options(rf, windows=[(2.7, 4.1)], window_w=1.5)
    K.greebles("ref_roof", (rx, ry, 8.65), (0, 0, 1), (1, 0, 0), (0, 1, 0), 12, 7, 14, M, seed=8)
    K.box("ref_door", (.3, 6.0, 4.0), (rx - 12.1, ry, 0), M["dark"], chamfer=0)
    K.box("ref_frame", (.4, 6.6, 4.4), (rx - 11.95, ry, 0), M["hazard"], chamfer=0)
    K.box("ref_lamp", (.1, 5.6, .14), (rx - 12.35, ry, 4.15), M["light_w"], chamfer=0)
    K.label("ORE-02", (rx - 4, ry - 7.2, 5.55), (math.pi / 2, 0, 0), 1.0, M["decal"])
    # silos: tall hexagonal tanks with faceted tops
    for k, (sx_, sy_) in enumerate(((rx - 6, ry + 13), (rx + 2, ry + 13), (rx + 10, ry + 13))):
        K.loft(f"silo{k}", [(0, K.poly(6, 3.6, 0.0)), (12, K.poly(6, 3.6, 0.0)), (14.2, K.poly(6, 1.4, 0.0))], M["hull_d"], loc=(sx_, sy_, 0), chamfer=.06)
        K.loft(f"siloband{k}", [(3.0, K.poly(6, 3.75, 0.0)), (3.6, K.poly(6, 3.75, 0.0))], M["hull_l"], loc=(sx_, sy_, 0), chamfer=.03)
    K.beam("silo_pipe", (rx - 6, ry + 13, 14.6), (rx + 10, ry + 13, 14.6), .35, M["steel"])
    # loading apron with stacked ore canisters
    K.box("apron", (16, 10, .3), (rx - 2, ry - 15, -.1), M["slab"], chamfer=.05)
    for k in range(7):
        cx = rx - 8 + (k % 4) * 3.4 + (1.7 if k >= 4 else 0)
        cz = 0.2 if k < 4 else 2.4
        K.loft(f"can{k}", [(cz, K.poly(6, 1.5, 0.0)), (cz + 2.2, K.poly(6, 1.5, 0.0))], M["hull_l" if k % 3 else "hull_d"], loc=(cx, ry - 15, 0), chamfer=.08)
    K.floodlight("gflood", (xr - 2.5, py - 2.5, 23.2), (tx, py, -7), energy=260000, mats=M, pole_from=21.8)
    K.floodlight("rflood", (rx - 14, ry - 12, 10), (rx - 6, ry - 14, 0), energy=160000, mats=M)
    K.point_light("ref_glow", (rx - 13, ry, 2.5), 1500, (.85, .92, 1.0))


SCENES = {
    # name: (builder, ground spec, camera, target, sun elevation, sun azimuth, lens)
    "hub": (hub, dict(flats=[(-2, -16, 46, 38, 0.0, 22)], craters=[(80, 70, 30, 6), (-110, 40, 18, 3.5)], seed=5),
            (50, -66, 17), (-6, -8, 4.5), 14, -35, 28),
    "solar": (solar, dict(flats=[(10, -3, 24, 9, 0.0, 14)], craters=[(-70, 60, 25, 5), (50, 80, 14, 3)], seed=8, amp=2.5),
              (21, -33, 5), (0, 0, 15), 7, -110, 22),
    "mine": (mine, dict(flats=[(36, 2, 32, 22, 0.0, 22), (-56, 6, 4, 34, 0.0, 10), (21, 6, 4, 34, 0.0, 10)], pits=[(-18, 6, 34, 9, 3)],
                        heaps=[(-80, -30, 16, 7)], craters=[(-120, -90, 24, 5)], seed=11),
             (48, -60, 26), (-8, 2, 6), 20, -70, 26),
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
