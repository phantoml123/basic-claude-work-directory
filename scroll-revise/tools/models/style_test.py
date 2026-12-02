"""The planet version's style test: three buildings in the new realistic sci-fi look (the Outpost Hub, the Ore
Mine and a Solar Array), each on a patch of lunar ground, rendered by day (low Sun, long shadows) and by night
(floodlights and lit windows), for approval before the rest are made (docs/planet/14-art-direction.md).

    <venv>/bin/python tools/models/style_test.py OUT_DIR [--only hub|mine|solar] [--samples 64] [--quick]
"""
import argparse
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import bpy  # noqa: E402
from mathutils import Vector  # noqa: E402

import scifi_kit as K  # noqa: E402


def hub(M):
    """The Outpost Hub: an armoured octagonal command block with a glazed control deck, two modules, a comms
    mast, airlocks, stairs, and a landing strip with blast walls beside it."""
    # --- the command block
    K.prism("hub_skirt", 8, 14.2, 12.4, 2.6, (0, 0, 0), M["gunmetal"])
    K.prism("hub_body", 8, 12.4, 12.4, 2.2, (0, 0, 2.6), M["hull"])
    K.prism("hub_glass", 8, 12.25, 12.25, 1.3, (0, 0, 4.8), M["glass"])
    for i in range(16):  # window mullions
        a = math.pi / 8 + i * math.pi / 8
        if i % 2:
            continue
        K.box(f"mull{i}", (.35, .35, 1.3), (12.35 * math.cos(a), 12.35 * math.sin(a), 4.8), M["gunmetal"], chamfer=0)
    for i in range(8):
        a = math.pi / 8 + i * math.pi / 4 + math.pi / 8
        r = 12.3 * math.cos(math.pi / 8)
        K.box(f"mullc{i}", (.3, .3, 1.3), (r * math.cos(a), r * math.sin(a), 4.8), M["gunmetal"], chamfer=0)
    K.prism("hub_upper", 8, 12.4, 11.2, 1.6, (0, 0, 6.1), M["hull"])
    K.prism("hub_roof", 8, 11.2, 10.6, .6, (0, 0, 7.7), M["gunmetal"])
    K.prism("hub_band", 8, 12.45, 12.45, .35, (0, 0, 2.45), M["hazard"])
    # roof equipment: radiator fins, plant boxes, vents
    for k in range(6):
        K.box(f"fin{k}", (.12, 4.5, 2.6), (-5 + k * .9, 3.5, 8.3), M["hull_alt"], chamfer=0)
    K.box("plant1", (4, 3, 1.6), (4, -2, 8.3), M["gunmetal"])
    K.box("plant2", (2.5, 2.5, 1.2), (-2, -5, 8.3), M["hull_alt"])
    K.vents("vents1", (5.6, -2, 8.6), 0, 5, M["dark"])
    # comms mast with a dish and a beacon
    K.lattice("mast", (6, 5, 8.3), 22, 1.4, M["steel"], bay=2.5, chord=.16, brace=.07, taper=.55)
    dish = K.sphere("dish", 2.2, (6.6, 5, 22), M["hull"], half=True, segs=28)
    dish.rotation_euler = (0, math.radians(-110), 0)
    dish.scale = (1, 1, .45)
    K.beam("dishfeed", (6.6, 5, 22), (8.6, 5, 22.6), .08, M["steel"])
    K.sphere("beacon", .35, (6, 5, 30.6), M["light_r"], segs=10)
    # painted ID and markings
    K.label("SHK-01", (0, -12.48, 3.4), (math.pi / 2, 0, 0), 1.3, M["paint"])
    K.label("OUTPOST HUB", (0, -12.48, 2.75), (math.pi / 2, 0, 0), .45, M["paint"])
    # --- east module: a long pressurised module in ring frames, foil end cap, on saddles
    K.cyl("modE", 3.2, 16, (24, 0, 3.6), M["hull"], axis="X", verts=40)
    for k in range(6):
        K.ring(f"modE_ring{k}", 3.25, .18, (17.5 + k * 2.6, 0, 3.6), M["gunmetal"], axis="X", segs=40)
    K.cyl("modE_cap", 3.1, .8, (32.3, 0, 3.6), M["foil"], axis="X", verts=40)
    K.box("modE_strip", (12, .15, .25), (24, -3.1, 4.9), M["light_c"], chamfer=0)
    for x in (19, 29):
        K.box(f"saddle{x}", (1.2, 5.4, 1.2), (x, 0, 0), M["gunmetal"])
    K.box("tunnel", (5.5, 4.2, 4.2), (14.5, 0, .6), M["hull_alt"])
    K.door("doorE", (12.8, -2.4, .6), -math.pi / 2, M["gunmetal"], M["dark"], M["light_a"])
    K.pipe("pipeE", [(13, 2.2, 1.2), (20, 2.9, 1.0), (31, 2.9, 1.0)], .22, M["foil"])
    K.pipe("pipeE2", [(13, 2.0, .7), (20, 2.6, .5), (31, 2.6, .5)], .14, M["steel"])
    # --- west: a vehicle bay with a ribbed roll door and hazard frame
    K.box("bay", (12, 11, 6.5), (-19, 0, 0), M["hull_alt"])
    K.box("bay_roof", (12.4, 11.4, .5), (-19, 0, 6.5), M["gunmetal"])
    K.box("bay_frame", (.6, 8, 5.4), (-25.2, 0, 0), M["hazard"], chamfer=0)
    K.box("bay_door", (.3, 7, 4.8), (-25.45, 0, 0), M["gunmetal"], chamfer=0)
    for k in range(10):
        K.box(f"bay_rib{k}", (.1, 7, .08), (-25.62, 0, .3 + k * .47), M["dark"], chamfer=0)
    K.box("bay_lamp", (.3, 3, .2), (-25.6, 0, 5.7), M["light_w"], chamfer=0)
    K.label("02", (-25.65, -2.6, 2.5), (math.pi / 2, 0, -math.pi / 2), 1.6, M["paint"])
    # --- a walkway with railings and stairs to the deck door
    K.box("walk", (8, 2.2, .25), (0, -14.1, 2.35), M["steel"], chamfer=0)
    for x in (-3.6, 3.6):
        K.beam(f"walkleg{x}", (x, -14.9, 0), (x, -14.9, 2.35), .2, M["steel"])
    K.railing("walkrail", [(-4, -15.15, 2.6), (4, -15.15, 2.6)], M["steel"])
    K.stairs("stair", (4.0, -14.1, 0.05), 2.4, 3.6, 1.4, M["steel"], M["steel"], heading=0)
    K.door("doorS", (0, -12.55, 2.6), -math.pi / 2, M["gunmetal"], M["dark"], M["light_c"], width=1.8, height=2.3)
    # cable trays to the solar field (off camera) and the strip
    for k in range(5):
        K.box(f"tray_leg{k}", (.2, .2, .9), (-6 + k * -6, -16, 0), M["steel"], chamfer=0)
    K.box("tray", (26, .7, .2), (-18, -16, .9), M["gunmetal"], chamfer=0)
    # --- the landing strip: a sintered slab with markings and angled blast walls
    sx, sy = -2, -44
    K.box("strip", (46, 30, .5), (sx, sy, -.1), M["slab"], chamfer=.1)
    for (dx, dy, w, h) in ((0, 14.6, 46, .5), (0, -14.6, 46, .5), (22.6, 0, .5, 30), (-22.6, 0, .5, 30)):
        K.box(f"edge{dx}{dy}", (w, h, .05), (sx + dx, sy + dy, .4), M["hazard"], chamfer=0)
    for (dx, dy, w, h) in ((0, 7, 24, .35), (0, -7, 24, .35), (12, 0, .35, 14), (-12, 0, .35, 14)):
        K.box(f"mark{dx}{dy}", (w, h, .04), (sx + dx, sy + dy, .41), M["hull"], chamfer=0)
    K.label("01", (sx, sy - 1.5, .42), (0, 0, 0), 5, M["hull"], extrude=0)
    for k in range(4):  # angled blast walls on the strip's far (west) side
        w = K.box(f"blast{k}", (1.8, 7, 3.2), (sx - 26.2, sy - 10.5 + k * 7.1, 0), M["slab"], chamfer=.12)
        w.rotation_euler = (0, math.radians(14), 0)
    for (cx, cy) in ((sx - 24, sy + 16), (sx + 24, sy + 16), (sx - 24, sy - 16), (sx + 24, sy - 16)):
        K.beam(f"pole{cx}{cy}", (cx, cy, 0), (cx, cy, 12), .3, M["steel"])
        K.floodlight(f"flood{cx}{cy}", (cx, cy, 12.2), (sx, sy, 0), energy=260000, mats=M)
    # a cargo lander parked on the strip: an octagonal stage on four legs, two tanks, an engine below
    lx, ly = sx + 9, sy + 3
    K.prism("lander_stage", 8, 3.0, 3.0, 1.6, (lx, ly, 2.2), M["hull"])
    K.prism("lander_band", 8, 3.05, 3.05, .3, (lx, ly, 3.0), M["accent_o"])
    K.prism("lander_top", 8, 3.0, 2.2, .8, (lx, ly, 3.8), M["gunmetal"])
    for t in (-1, 1):
        K.sphere(f"lander_tank{t}", 1.15, (lx + t * 1.3, ly, 5.4), M["hull_alt"], segs=20)
    K.cyl("lander_bell", .7, 1.4, (lx, ly, 1.6), M["dark"], r2=.35)
    for k in range(4):
        a = k * math.pi / 2 + math.pi / 4
        K.beam(f"lleg{k}", (lx + 2.4 * math.cos(a), ly + 2.4 * math.sin(a), 2.6), (lx + 4.2 * math.cos(a), ly + 4.2 * math.sin(a), .25), .22, M["steel"])
        K.cyl(f"lpad{k}", .55, .12, (lx + 4.3 * math.cos(a), ly + 4.3 * math.sin(a), .3), M["gunmetal"])
    K.box("lander_lamp", (.12, 1.2, .12), (lx + 3.05, ly, 3.4), M["light_c"], chamfer=0)
    # armour ribs round the skirt, pipework, a roof railing
    for i in range(16):
        a = i * math.pi / 8
        K.box(f"rib{i}", (.5, .7, 2.4), (13.4 * math.cos(a), 13.4 * math.sin(a), 0), M["gunmetal"], chamfer=.08,
              rot=(0, 0, a))
    K.pipe("ring_pipe", [(13.2 * math.cos(a), 13.2 * math.sin(a), 2.1) for a in [k * math.pi / 8 for k in range(5, 13)]], .18, M["foil"])
    K.railing("roofrail", [(10.6 * math.cos(a), 10.6 * math.sin(a), 8.3) for a in [math.pi / 8 + k * math.pi / 4 for k in range(5)]], M["steel"], height=.9)
    for k in range(6):
        a = -math.pi / 2 + (k - 2.5) * .22
        K.box(f"roofant{k}", (.08, .08, 1.6 + (k % 3) * .7), (9.5 * math.cos(a), 9.5 * math.sin(a), 8.3), M["steel"], chamfer=0)
    # a radiator array on a frame behind the hub
    for k in range(9):
        K.box(f"rad{k}", (.12, 7.5, 4.2), (-6 + k * 1.3, 19, 1.4), M["hull_alt"], chamfer=0)
    K.box("rad_frame", (12.5, 8, .4), (-.8, 19, 1.0), M["gunmetal"], chamfer=.05)
    for (dx, dy) in ((-6.5, -3.5), (5, -3.5), (-6.5, 3.5), (5, 3.5)):
        K.beam(f"radleg{dx}{dy}", (dx, 19 + dy, 0), (dx, 19 + dy, 1.0), .25, M["steel"])
    K.pipe("rad_pipe", [(-1, 12.6, 3.5), (-1, 15, 3.0), (-1, 15.2, 1.6)], .25, M["steel"])
    # a parked pressurised rover by the bay
    rv = (-30, 9, 0)
    for s_ in (-1, 1):
        for k in range(3):
            K.cyl(f"wheel{s_}{k}", .75, .6, (rv[0] - 2.4 + k * 2.4, rv[1] + s_ * 1.7, .75), M["rubber"], axis="Y", verts=20)
    K.box("rover_body", (7.4, 3.0, 2.2), (rv[0], rv[1], 1.0), M["hull"], chamfer=.35)
    K.box("rover_cab", (2.0, 2.6, 1.2), (rv[0] + 2.6, rv[1], 3.2), M["glass"], chamfer=.3)
    K.box("rover_band", (7.45, 3.05, .25), (rv[0], rv[1], 1.7), M["accent_o"], chamfer=0)
    K.box("rover_lamp", (.1, 2.2, .15), (rv[0] + 3.75, rv[1], 2.4), M["light_w"], chamfer=0)
    # night lights round the hub
    K.floodlight("hubflood1", (12, -14, 10), (2, -20, 0), energy=180000, mats=M)
    K.floodlight("hubflood2", (-14, -10, 10), (-20, -4, 0), energy=180000, mats=M)
    K.point_light("glow_in", (0, 0, 5.4), 4000, (1, .8, .55))


def solar(M):
    """A vertical tracking solar array for the polar rims: a lattice mast on a heavy turning base, carrying two
    tall wings of panels that face the low Sun."""
    K.prism("plinth", 8, 5.2, 4.6, 1.4, (0, 0, 0), M["slab"])
    K.prism("plinth_band", 8, 4.65, 4.65, .25, (0, 0, 1.3), M["hazard"])
    K.cyl("slew", 2.8, .9, (0, 0, 1.85), M["gunmetal"], verts=40)
    K.cyl("slew_ring", 2.95, .25, (0, 0, 1.55), M["steel"], verts=40)
    head = bpy.data.objects.new("sun_head", None)
    bpy.context.scene.collection.objects.link(head)
    head.location = (0, 0, 2.3)
    head.rotation_euler = (0, 0, math.radians(160))
    K.box("turret", (3.6, 3.6, 2.2), (0, 0, 0), M["hull"], parent=head)
    K.box("turret_motor", (1.6, 1.2, 1.4), (-2.2, 0, .2), M["gunmetal"], parent=head)
    K.lattice("mast", (0, 0, 2.2), 32, 2.0, M["steel"], bay=2.6, chord=.2, brace=.08, parent=head)
    # the two wings: panel modules on a back frame, hung from arms off the mast
    for side in (-1, 1):
        x0 = side * 1.4
        for row in range(10):
            z = 5.0 + row * 2.85
            K.beam(f"arm{side}{row}", (x0, -.2, z), (x0 + side * 11.0, -.2, z), .14, M["steel"], parent=head, round_=False)
            for col in range(4):
                cx = x0 + side * (1.4 + col * 2.6)
                K.box(f"pan{side}{row}{col}", (2.5, .1, 2.75), (cx, .1, z - 1.38), M["cells"], chamfer=0, parent=head)
        for col in range(5):
            cx = x0 + side * (.15 + col * 2.6)
            K.beam(f"rib{side}{col}", (cx, -.25, 3.6), (cx, -.25, 33.3), .12, M["gunmetal"], parent=head, round_=False)
        K.beam(f"stay{side}", (0, -.4, 34), (x0 + side * 10.5, -.4, 18), .08, M["steel"], parent=head)
        K.beam(f"stay2{side}", (0, -.4, 34), (x0 + side * 10.5, -.4, 32), .08, M["steel"], parent=head)
    K.box("cap", (2.4, 2.4, .6), (0, 0, 34.2), M["gunmetal"], parent=head)
    K.sphere("beacon", .3, (0, 0, 35.2), M["light_r"], segs=10, parent=head)
    # equipment cabinet and the cable run to the outpost
    K.box("cabinet", (2.4, 1.4, 2.2), (6.5, -4.5, 0), M["hull_alt"])
    K.box("cabinet_lights", (.5, .05, .8), (6.0, -5.23, 1.0), M["screen"], chamfer=0)
    K.vents("cab_vents", (7.3, -5.22, .5), 0, 4, M["dark"])
    K.label("SA-07", (6.5, -5.22, 1.7), (math.pi / 2, 0, 0), .35, M["paint"])
    K.pipe("cable", [(5.4, -4.5, .3), (3.5, -3.0, .2), (2.2, -1.6, 1.0)], .15, M["rubber"])
    for k in range(6):
        K.box(f"trayleg{k}", (.16, .16, .7), (8 + k * 5, -4.5, 0), M["steel"], chamfer=0)
    K.box("tray", (28, .6, .18), (20.5, -4.5, .7), M["gunmetal"], chamfer=0)
    K.floodlight("solflood", (9, -9, 7), (0, 0, 2), energy=160000, mats=M)
    K.floodlight("solflood2", (-8, -10, 6), (0, 2, 12), energy=120000, mats=M)
    for side in (-1, 1):
        K.sphere(f"tip{side}", .22, (side * 12.6, -.3, 33.2), M["light_a"], segs=8, parent=head)
        K.sphere(f"tipb{side}", .22, (side * 12.6, -.3, 3.8), M["light_a"], segs=8, parent=head)
    K.box("turret_lights", (3.62, .05, .18), (0, -1.82, 1.6), M["light_c"], chamfer=0, parent=head)


def mine(M, pit=(-18.0, 6.0)):
    """The Ore Mine: a terraced pit worked by a bucket-wheel excavator, an overland conveyor up to a hopper
    and loading shed, and an ore stockpile."""
    px, py = pit
    # --- the excavator, on the first bench, facing the pit wall
    ex = (px + 17 * math.cos(math.radians(130)), py + 17 * math.sin(math.radians(130)), -3.0)
    base = Vector(ex)
    for s in (-1, 1):
        K.box(f"track{s}", (13, 2.8, 2.2), (base.x, base.y + s * 3.6, base.z), M["dark"], chamfer=.4)
        for k in range(14):
            K.box(f"plate{s}{k}", (.75, 2.9, .12), (base.x - 6.2 + k * .95, base.y + s * 3.6, base.z + 2.15), M["gunmetal"], chamfer=0)
    K.cyl("turntable", 4.6, 1.2, (base.x, base.y, base.z + 2.8), M["steel"], verts=40)
    upper = bpy.data.objects.new("roll_upper", None)
    bpy.context.scene.collection.objects.link(upper)
    upper.location = (base.x, base.y, base.z + 3.4)
    upper.rotation_euler = (0, 0, math.radians(130))
    K.box("house", (11, 7.5, 5.5), (0, 0, 0), M["hull"], parent=upper)
    K.box("house_skirt", (11.4, 7.9, 1.2), (0, 0, 0), M["gunmetal"], parent=upper)
    K.box("house_band", (11.45, 7.95, .3), (0, 0, 1.2), M["accent_o"], chamfer=0, parent=upper)
    K.box("cab", (3, 3.2, 2.6), (6.5, -2.4, 3.0), M["hull_alt"], parent=upper)
    K.box("cab_glass", (.1, 2.8, 1.2), (8.02, -2.4, 4.1), M["glass"], chamfer=0, parent=upper)
    K.vents("house_vents", (-5.52, 1.5, 1.8), math.pi, 8, M["dark"], parent=upper)
    K.label("EX-3", (0, -3.78, 3.2), (math.pi / 2, 0, 0), 1.2, M["paint"], parent=upper)
    # counterweight boom and block
    K.truss_beam("cwboom", (-4, 0, 5.5), (-15, 0, 7.5), 1.6, M["steel"], parent=upper)
    K.box("cw", (4.5, 4, 3.5), (-16.5, 0, 5.2), M["slab"], parent=upper)
    # the main boom down to the wheel, with its conveyor
    wheel_c = Vector((10.5, 0, 0.3))
    K.truss_beam("boom", (5, 0, 5), wheel_c + Vector((-1.5, 0, 1.0)), 2.0, M["steel"], parent=upper)
    K.beam("boom_belt", (5, 0, 4.4), wheel_c + Vector((-2, 0, 0.6)), .5, M["rubber"], parent=upper, round_=False)
    K.lattice("pylon", (2, 0, 5.5), 9, 1.6, M["steel"], bay=2.2, chord=.16, brace=.07, parent=upper, taper=.6)
    K.beam("stay_a", (2, 0, 14.5), wheel_c + Vector((-1.5, 0, 1.6)), .1, M["steel"], parent=upper)
    K.beam("stay_b", (2, 0, 14.5), (-15, 0, 9.2), .1, M["steel"], parent=upper)
    wheel = bpy.data.objects.new("roll_wheel", None)
    bpy.context.scene.collection.objects.link(wheel)
    wheel.parent = upper
    wheel.location = wheel_c
    K.ring("wheel_rim", 4.2, .35, (0, 0, 0), M["accent_o"], axis="Y", parent=wheel, segs=48)
    K.ring("wheel_rim2", 3.6, .2, (0, 0, 0), M["steel"], axis="Y", parent=wheel, segs=48)
    for k in range(12):
        a = k * math.pi / 6
        bk = K.box(f"bucket{k}", (1.5, 1.6, 1.2), (4.5 * math.cos(a), 0, 4.5 * math.sin(a) - .6), M["gunmetal"], chamfer=.15, parent=wheel)
        bk.rotation_euler = (0, -a, 0)
        K.beam(f"spoke{k}", (0, 0, 0), (3.6 * math.cos(a), 0, 3.6 * math.sin(a)), .18, M["steel"], parent=wheel)
    K.cyl("hub_w", .9, 1.8, (0, 0, 0), M["dark"], axis="Y", parent=wheel)
    K.floodlight("boomflood", (base.x + 6, base.y - 4, base.z + 13), (base.x - 6, base.y + 7, -1), energy=220000, mats=M)
    K.floodlight("pitflood", (base.x - 6, base.y + 2, base.z + 14), (px, py, -6), energy=200000, mats=M)
    # --- overland conveyor from the pit up to the hopper
    c0 = Vector((px + 17.9, py + 6.5, -1.6))
    c1 = Vector((20, 4, 12))
    n = 6
    for k in range(n + 1):
        p = c0 + (c1 - c0) * (k / n)
        inside = math.hypot(p.x - px, p.y - py) < 24
        for s in (-1, 1):
            K.beam(f"cleg{k}{s}", (p.x, p.y + s * 1.4, -5.0 if inside else -1.5), (p.x, p.y + s * .6, p.z), .22, M["steel"])
    K.truss_beam("gallery", c0, c1, 1.6, M["steel"], chord=.16, brace=.07)
    K.beam("gallery_roof", c0 + Vector((0, 0, 1.2)), c1 + Vector((0, 0, 1.2)), .2, M["hull_alt"], round_=False)
    g = K.beam("belt", c0 + Vector((0, 0, -.2)), c1 + Vector((0, 0, -.2)), .9, M["rubber"], round_=False)
    g.scale = (1, .35, 1)
    # --- the hopper and loading shed
    hx, hy = 26, 4
    K.prism("hopper", 4, 6.5, 2.0, 7, (hx, hy, 7.5), M["gunmetal"], rot=(math.pi, 0, 0), phase=math.pi / 4)
    K.box("hopper_top", (9.6, 9.6, 1.0), (hx, hy, 7.5), M["hull"])
    for (dx, dy) in ((-4, -4), (4, -4), (-4, 4), (4, 4)):
        K.beam(f"hleg{dx}{dy}", (hx + dx, hy + dy, -1), (hx + dx, hy + dy, 7.6), .45, M["steel"], round_=False)
    K.box("shed", (22, 14, 9), (hx + 15, hy - 2, -.5), M["hull"])
    K.box("shed_skirt", (22.4, 14.4, 2.2), (hx + 15, hy - 2, -.5), M["gunmetal"])
    for k in range(5):
        r = K.box(f"shed_roof{k}", (22.6, 3.1, .5), (hx + 15, hy - 7.5 + k * 2.9, 8.5 + (k % 2) * .4), M["hull_alt"], chamfer=.04)
    K.box("shed_door", (.3, 7, 5.5), (hx + 3.85, hy - 2, -.5), M["gunmetal"], chamfer=0)
    K.box("shed_frame", (.4, 7.8, 6.2), (hx + 3.95, hy - 2, -.5), M["hazard"], chamfer=0)
    K.box("shed_lights", (.15, 6, .25), (hx + 3.7, hy - 2, 5.9), M["light_w"], chamfer=0)
    K.box("shed_windows", (14, .1, .7), (hx + 15, hy - 9.06, 6.0), M["glass"], chamfer=0)
    K.label("ORE-02", (hx + 20, hy - 9.08, 3.0), (math.pi / 2, 0, 0), 1.6, M["paint"])
    for k in range(4):
        K.box(f"shed_fin{k}", (.15, 4, 3), (hx + 21 + k * 1.2, hy + 7, 8.6), M["hull_alt"], chamfer=0)
    K.floodlight("shedflood", (hx - 2, hy - 12, 12), (hx - 6, hy - 4, 0), energy=200000, mats=M)
    K.point_light("shed_glow", (hx + 15, hy - 2, 4), 3000, (1, .85, .6))


SCENES = {
    # name: (builder, ground spec, camera, target, sun elevation, sun azimuth, lens)
    "hub": (hub, dict(flats=[(0, -14, 36, 32, 0.0, 22)], craters=[(80, 70, 30, 6), (-110, 40, 18, 3.5)], seed=5),
            (44, -58, 15), (-3, -4, 4.5), 14, -35, 28),
    "solar": (solar, dict(flats=[(10, -3, 24, 9, 0.0, 14)], craters=[(-70, 60, 25, 5), (50, 80, 14, 3)], seed=8, amp=2.5),
              (21, -33, 5), (0, 0, 15), 7, -110, 22),
    "mine": (mine, dict(flats=[(38, 2, 24, 14, 0.0, 22)], pits=[(-18, 6, 34, 9, 3)], heaps=[(-62, -24, 16, 7), (20, -9, 6, 3.0)],
                        craters=[(-120, -90, 24, 5)], seed=11),
             (24, -50, 22), (-14, 8, -3), 22, -60, 26),
}


def build_scene(name, quick=False):
    K.reset()
    builder, ground, cam, target, el, az, lens = SCENES[name]
    g = K.terrain(size=700, res=160 if quick else 220, **ground)
    K.rocks(g, n=35 if quick else 80, seed=7, flats=ground.get("flats", ()), size=700)
    M = K.palette(ground=0.0)
    builder(M)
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
    ap.add_argument("--res", default="1280x800")
    args = ap.parse_args(sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:])
    os.makedirs(args.out, exist_ok=True)
    res = tuple(int(v) for v in args.res.split("x"))
    for name in ([args.only] if args.only else SCENES):
        build_scene(name, args.quick)
        K.render(os.path.join(args.out, f"{name}_day.png"), res, args.samples, night=False)
        K.render(os.path.join(args.out, f"{name}_night.png"), res, args.samples, night=True, exposure=1.2)
        print("rendered", name, flush=True)


if __name__ == "__main__":
    main()
