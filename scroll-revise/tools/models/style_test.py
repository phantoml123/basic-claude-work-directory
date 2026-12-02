"""The planet version's style test: three buildings in the new look (the Outpost Hub, the Ore Mine and a Solar
Array), each on a patch of lunar ground, rendered by day (low Sun, long shadows) and by night (floodlights and lit
interiors), for approval before the rest are made (docs/planet/14-art-direction.md).

The look is industrial (tools/models/industrial.py): big plain dark blocks with a few large light-grey faces and
painted ID marks; the detail is in the structure (open steel frames over lit floors, trusses, tanks, pipes, stairs,
walkways, red warning lights), not on the surfaces.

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

import industrial as I  # noqa: E402
import scifi_kit as K  # noqa: E402

FACE_X = (math.pi / 2, 0, math.pi / 2)    # a label on a face looking along +x
FACE_NY = (math.pi / 2, 0, 0)             # a label on a face looking along -y


# ---------------------------------------------------------------------------------------------------- the hub
def command_tower(M, loc, H=30.0):
    """A tall block: an open, X-braced front over lit floors, flared buttresses at its front corners, a light-grey
    side face with the base's number, roof plant, a lattice mast and red lights."""
    W, D = 12.0, 10.0
    hw, hd = W / 2, D / 2
    p = I.part("tower", loc)
    I.hull("tw_plinth", [(-hw - 1.6, -hd - 1.6, 0), (hw + 1.6, -hd - 1.6, 0), (-hw - 1.6, hd + 1.6, 0), (hw + 1.6, hd + 1.6, 0),
                         (-hw - .7, -hd - .7, 1.4), (hw + .7, -hd - .7, 1.4), (-hw - .7, hd + .7, 1.4), (hw + .7, hd + .7, 1.4)], M["body"], p)
    bw, dep, zb0, zb1 = 3.4, 3.0, 1.4, H - 3.4
    I.blk("tw_l", -hw, -bw, -hd, hd, 1.4, H, M["body"], p)
    I.blk("tw_r", bw, hw, -hd, hd, 1.4, H, M["body"], p)
    I.blk("tw_core", -bw, bw, -hd + dep, hd, 1.4, H, M["body"], p)
    I.blk("tw_lintel", -bw, bw, -hd, -hd + dep, zb1, H, M["body"], p)
    I.open_bay("tw_bay", p, -bw, bw, zb0, zb1, -hd, dep, M, floor_h=3.6, bays=2, seed=3)
    # flared buttresses on the front corners
    for s, (x0, x1) in ((-1, (-hw - .2, -hw + 1.4)), (1, (hw - 1.4, hw + .2))):
        I.hull(f"tw_fin{s}", [(x, y, z) for x in (x0, x1) for (y, z) in
                              ((-hd + .1, 1.4), (-hd - 2.8, 1.4), (-hd - 1.1, 7.0), (-hd - 1.1, H - 1.0), (-hd + .1, H - 1.0))], M["body"], p)
    # a column of small lit windows down the left pier
    for k in range(5):
        z = 4.0 + k * 3.8
        I.blk(f"tw_sw{k}", -bw - 1.9, -bw - .9, -hd - .04, -hd + .02, z, z + 1.5, M["interior"], p, ch=0)
    # the light side face with the base's number
    I.blk("tw_face", hw, hw + .14, -hd + .9, hd - .9, 12.2, H - 2.2, M["light"], p, ch=.02)
    K.label("01", (hw + .16, 0, H - 9.4), FACE_X, 5.2, M["ink"], parent=p)
    K.label("SHACKLETON", (hw + .16, 0, H - 11.0), FACE_X, .8, M["ink"], parent=p)
    # roof: plant, a lattice mast, a dish, red lights on the corners
    I.blk("tw_plant1", -4.5, -.5, -1, 3.5, H, H + 2.2, M["body"], p)
    I.blk("tw_plant2", .5, 3.2, -3.5, -.5, H, H + 1.4, M["light"], p)
    K.lattice("tw_mast", (3.0, 2.6, H), 10.0, 1.1, M["frame"], bay=2.0, chord=.12, brace=.05, parent=p)
    I.red_light("tw_mastl", (3.0, 2.6, H + 10.2), p, r=.22)
    dish = K.sphere("tw_dish", 1.5, (-3.0, -3.0, H + 1.6), M["white"], parent=p, segs=24, half=True)
    dish.rotation_euler = (math.radians(-55), 0, math.radians(-30))
    for sx in (-1, 1):
        for sy in (-1, 1):
            I.red_light(f"tw_rl{sx}{sy}", (sx * (hw - .3), sy * (hd - .3), H + .2), p)
    # a lower wing on the left: a lit window band under a deep roof, plant on top, a light-grey stair core
    wx0, wx1, wy0, wy1, wh = -hw - 9.0, -hw, -hd + 1.0, hd - 1.0, 13.0
    I.blk("wg_low", wx0, wx1, wy0, wy1, 1.4, 7.6, M["body"], p)
    I.blk("wg_up", wx0, wx1, wy0, wy1, 10.0, wh, M["body"], p)
    I.blk("wg_core", wx0, wx1, wy0 + 2.2, wy1, 7.6, 10.0, M["body"], p)
    I.blk("wg_endl", wx0, wx0 + .5, wy0, wy0 + 2.2, 7.6, 10.0, M["body"], p)
    I.open_bay("wg_win", p, wx0 + .5, wx1, 7.6, 10.0, wy0, 2.2, M, floor_h=10, braces=False, mullion=1.4, seed=11)
    I.blk("wg_roof", wx0 - .6, wx1, wy0 - .8, wy1, wh, wh + .4, M["body"], p, ch=.04)
    I.blk("wg_plant", wx0 + 1.0, wx0 + 5.0, wy0 + 1.0, wy0 + 5.0, wh + .4, wh + 2.4, M["light"], p)
    I.blk("wg_stair", wx0 + 5.6, wx0 + 8.4, wy0 - 1.2, wy0 + .2, 1.4, wh + 3.0, M["light"], p)
    for k in range(4):
        z = 2.8 + k * 3.2
        I.blk(f"wg_slot{k}", wx0 + 6.6, wx0 + 7.4, wy0 - 1.26, wy0 - 1.18, z, z + 1.6, M["interior"], p, ch=0)
    I.red_light("wg_rl", (wx0 + 7.0, wy0 - .5, wh + 3.2), p)
    return p, hw, hd


def ops_deck(M, x0, y0, L=34.0):
    """A long building raised on legs beside the tower: a glazed control room, a truss along the rest of its
    front, a walkway with railings and stairs, tanks on its roof, and a light-grey hangar block at the far end."""
    p = I.part("deck", (x0, y0, 0))
    zu, zt = 6.0, 11.0
    w0, w1 = 7.2, 9.7          # the window band
    gx1 = 17.0                 # where the glazing ends
    for k, x in enumerate((1.5, 8.0, 14.5, 21.0, 27.5, 33.0)):
        for s in (-3.0, 3.0):
            I.blk(f"dk_leg{k}{s}", x - .45, x + .45, s - .45, s + .45, 0, zu, M["body"], p)
        K.beam(f"dk_br{k}a", (x, -3.0, .6), (x, 3.0, zu - .4), .18, M["frame"], parent=p, round_=False)
        K.beam(f"dk_br{k}b", (x, 3.0, .6), (x, -3.0, zu - .4), .18, M["frame"], parent=p, round_=False)
    I.blk("dk_low", 0, L, -4, 4, zu, w0, M["body"], p)
    I.blk("dk_up", 0, L, -4, 4, w1, zt, M["body"], p)
    I.blk("dk_end0", 0, 2.0, -4, 4, w0, w1, M["body"], p)
    I.blk("dk_mid", gx1, L, -4, 4, w0, w1, M["body"], p)
    I.blk("dk_core", 2.0, gx1, -1.4, 4, w0, w1, M["body"], p)
    I.open_bay("dk_win", p, 2.0, gx1, w0, w1, -4.0, 2.6, M, floor_h=10, braces=False, mullion=1.5, seed=5)
    # a truss standing in front of the solid part of the front
    I.warren("dk_truss", (gx1 + .4, -4.5, zu), (L - .4, -4.5, zu), zt - zu, M["frame"], n=8, chord=.32, web=.2)
    # walkway at deck level with a railing and stairs down
    I.blk("dk_walk", 0, L, -5.8, -4.0, zu - .2, zu, M["grate"], p, ch=0)
    K.railing("dk_rail", [(0, -5.75, zu), (L, -5.75, zu)], M["steel"], post_gap=2.0, parent=p)
    K.stairs("dk_stair", (L - 9.5, -6.8, 0), zu - .2, 8.0, 1.1, M["grate"], M["steel"], parent=p)
    I.blk("dk_door", 3.5, 5.3, -4.05, -3.95, zu, zu + 2.3, M["dark"], p, ch=.02)
    I.blk("dk_doorl", 3.7, 5.1, -4.12, -4.0, zu + 2.4, zu + 2.52, M["light_w"], p, ch=0)
    # roof: two pressure tanks on saddles, plant, red lights at the ends
    for k, y in enumerate((-1.6, 1.8)):
        I.capsule_tank(f"dk_tank{k}", (26.0, y, zt + 2.2), 9.0, 1.55, M, p=p)
    I.blk("dk_plant", 4, 9, -1.5, 2.5, zt, zt + 1.6, M["light"], p)
    I.blk("dk_plant2", 10, 13, 0, 3, zt, zt + 1.0, M["body"], p)
    for x in (.4, L - .4):
        I.red_light(f"dk_rl{x}", (x, -3.6, zt + .2), p)
    # under the deck: machinery and a lit ground-floor entrance
    I.blk("dk_mach1", 9.0, 13.0, -1.5, 2.5, 0, 2.4, M["light"], p)
    I.blk("dk_mach2", 22.5, 26.0, -2.0, 1.0, 0, 3.0, M["body"], p)
    I.blk("dk_lobby", 2.0, 7.5, -3.0, 3.0, 0, 4.0, M["body"], p)
    I.open_bay("dk_lobbyw", p, 2.6, 6.9, .2, 3.4, -3.0, 1.4, M, floor_h=10, braces=False, mullion=1.4, props=False)
    # the hangar block at the far end: light grey, a sloped roof, a big door and a lit window band
    hx = L + .2
    I.hull("dk_hangar", [(hx, -5, 0), (hx + 13, -5, 0), (hx, 6, 0), (hx + 13, 6, 0), (hx, -5, 7.5), (hx + 13, -5, 7.5),
                         (hx, 6, 11.5), (hx + 13, 6, 11.5)], M["light"], p, chamfer=.08)
    I.blk("dk_hdoor", hx + 2.0, hx + 11.0, -5.12, -4.98, 0, 5.6, M["body"], p, ch=.03)
    for k in range(10):
        I.blk(f"dk_hrib{k}", hx + 2.2, hx + 10.8, -5.2, -5.1, .3 + k * .55, .36 + k * .55, M["dark"], p, ch=0)
    I.blk("dk_hlamp", hx + 2.2, hx + 10.8, -5.22, -5.1, 5.8, 5.95, M["light_w"], p, ch=0)
    I.blk("dk_hwin", hx + 1.0, hx + 12.0, -5.08, -4.98, 6.2, 7.0, M["interior"], p, ch=0)
    # lit glazing along the sloped roof, between steel ribs
    slope = math.atan2(4.0, 11.0)
    for k in range(6):
        x = hx + 1.2 + k * 1.9
        g = I.blk(f"dk_hgl{k}", x, x + 1.5, -1.5, 3.5, 0, .06, M["interior"], p, ch=0)
        g.location = (x + .75, 1.0, 9.0 + .12)
        g.rotation_euler = (slope, 0, 0)
    for k in range(7):
        x = hx + .9 + k * 1.9
        r_ = I.blk(f"dk_hrb{k}", x, x + .25, -1.9, 3.9, 0, .25, M["frame"], p, ch=0)
        r_.location = (x + .12, 1.0, 9.0 + .1)
        r_.rotation_euler = (slope, 0, 0)
    K.label("02", (hx + 10.0, -5.14, 6.0), FACE_NY, 1.0, M["ink"], parent=p)
    I.red_light("dk_hrl", (hx + 12.6, 5.6, 11.7), p)
    return p


def process_plant(M, x, y):
    """Two process columns and a spherical tank, piped into the tower; a pipe rack along the ground."""
    I.column("col_a", x, y, 1.5, 13.0, M, platforms=(6.5, 12.5))
    I.column("col_b", x + .5, y + 4.5, 1.2, 10.0, M, platforms=(9.6,))
    K.sphere("sph", 3.2, (x - 3.5, y - 9.5, 5.6), M["white"], segs=32)
    K.ring("sph_eq", 3.22, .1, (x - 3.5, y - 9.5, 5.6), M["light"])
    for k in range(8):
        a = k * math.pi / 4
        c, s_ = math.cos(a), math.sin(a)
        K.beam(f"sph_leg{k}", (x - 3.5 + 3.6 * c, y - 9.5 + 3.6 * s_, 0), (x - 3.5 + 3.0 * c, y - 9.5 + 3.0 * s_, 5.6), .28, M["frame"])
    # pipes into the tower's side wall (x + 10.2 is just inside it)
    I.pipe_run("pp_duct", [(x, y, 13.6), (x, y, 15.8), (x + 10.2, y, 15.8)], .55, M["steel"], bend=1.6)
    I.pipe_run("pp_b", [(x + .5, y + 4.5, 10.6), (x + .5, y + 4.5, 12.0), (x + 10.2, y + 4.5, 12.0)], .4, M["steel"], bend=1.2)
    I.pipe_run("pp_c", [(x - 3.5, y - 9.5, 8.6), (x - 3.5, y - 9.5, 10.0), (x - 3.5, y - 2.0, 10.0), (x + 10.2, y - 2.0, 10.0)], .35, M["steel"], bend=1.2)
    # pipe rack to the deck
    for k in range(7):
        xx = x + 10 + k * 6.0
        K.beam(f"rack{k}", (xx, y - 13, 0), (xx, y - 13, 2.2), .22, M["frame"], round_=False)
        K.beam(f"rackt{k}", (xx, y - 13.9, 2.2), (xx, y - 12.1, 2.2), .2, M["frame"], round_=False)
    for k, (dy, r) in enumerate(((-.6, .22), (0, .3), (.65, .2))):
        I.pipe_run(f"rackp{k}", [(x + 9, y - 13 + dy, 2.4 + r), (x + 47, y - 13 + dy, 2.4 + r)], r, M["steel"], flanges=False)


def landing_pad(M, sx, sy):
    """A sintered slab with pale edge stripes and blue-white edge lights, blast walls and light masts; a marked
    square where the rocket stands."""
    K.box("strip", (46, 30, .5), (sx, sy, -.1), M["slab"], chamfer=.1)
    for (dx, dy, w, h) in ((0, 14.6, 46, .5), (0, -14.6, 46, .5), (22.6, 0, .5, 30), (-22.6, 0, .5, 30)):
        K.box(f"edge{dx}{dy}", (w, h, .05), (sx + dx, sy + dy, .4), M["hazard"], chamfer=0)
    for k in range(12):
        for yy in (-15.2, 15.2):
            K.box(f"elight{k}{yy}", (.35, .35, .15), (sx - 22 + k * 4, sy + yy, .4), M["light_c"], chamfer=0)
    rx, ry = sx + 6, sy + 6
    for (dx, dy, w, h) in ((0, 7, 14, .35), (0, -7, 14, .35), (7, 0, .35, 14), (-7, 0, .35, 14)):
        K.box(f"mark{dx}{dy}", (w, h, .04), (rx + dx, ry + dy, .41), M["decal"], chamfer=0)
    K.label("PAD 1", (sx - 18, sy - 12.5, .42), (0, 0, 0), 2.0, M["decal"])
    for k in range(4):
        I.blk(f"blast{k}", sx - 27.2, sx - 25.2, sy - 14 + k * 7.1, sy - 7.4 + k * 7.1, 0, 3.4, M["body"], ch=.08)
    for (cx, cy) in ((sx - 24, sy + 16), (sx + 24, sy + 16), (sx - 24, sy - 16), (sx + 24, sy - 16)):
        K.lattice(f"pole{cx}{cy}", (cx, cy, 0), 12.0, .7, M["frame"], bay=2.0, chord=.1, brace=.04)
        K.floodlight(f"flood{cx}{cy}", (cx, cy, 12.4), (rx, ry, 0), energy=260000, mats=M, pole_from=None)
        I.red_light(f"poler{cx}{cy}", (cx, cy, 12.9), r=.14)
    return rx, ry


def rocket(M, x, y, face=-0.6):
    """A lunar transport rocket on its legs: a smooth white body with a dark band and skirt, an ogive nose, crew
    windows, three engine bells, four landing legs, and a lattice service tower with a crew walkway."""
    base, R = 2.6, 2.0
    I.revolve("rkt_body", [(base, R), (base + 12.0, R), (base + 14.0, R * .86), (base + 15.6, R * .6), (base + 16.6, R * .3),
                           (base + 17.1, .12), (base + 17.15, 0)], M["white"], loc=(x, y, 0))
    I.revolve("rkt_band", [(base + 6.8, R + .03), (base + 8.0, R + .03)], M["body"], loc=(x, y, 0))
    I.revolve("rkt_top", [(base + 11.0, R + .03), (base + 11.5, R + .03)], M["body"], loc=(x, y, 0))
    I.revolve("rkt_skirt", [(base - 1.1, R * .9), (base + .25, R + .04)], M["body"], loc=(x, y, 0))
    for k in range(3):
        a = k * 2 * math.pi / 3 + math.pi / 6
        I.revolve(f"bell{k}", [(base - 2.3, .7), (base - 1.9, .52), (base - 1.4, .34), (base - 1.05, .26)], M["steel"],
                  loc=(x + .9 * math.cos(a), y + .9 * math.sin(a), 0), cap=False, n=24)
    for k in range(4):
        a = k * math.pi / 2 + math.pi / 4
        c, s_ = math.cos(a), math.sin(a)
        foot = (x + 5.0 * c, y + 5.0 * s_, .3)
        K.beam(f"leg{k}", (x + 1.9 * c, y + 1.9 * s_, base + 4.5), foot, .26, M["body"], round_=False)
        K.beam(f"legb{k}", (x + 1.95 * c, y + 1.95 * s_, base + .3), (x + 4.0 * c, y + 4.0 * s_, 1.4), .16, M["steel"])
        K.prism(f"foot{k}", 12, .75, .55, .3, (foot[0], foot[1], 0), M["body"])
    for k in range(4):
        a = face + (k - 1.5) * .3
        K.box(f"rwin{k}", (.34, .1, .55), (x + (R + .01) * math.cos(a), y + (R + .01) * math.sin(a), base + 9.8),
              M["interior"], chamfer=0, rot=(0, 0, a + math.pi / 2))
    K.label("LT-4", (x + (R + .03) * math.cos(face), y + (R + .03) * math.sin(face), base + 3.2),
            (math.pi / 2, 0, face + math.pi / 2), .9, M["ink"])
    I.red_light("rkt_strobe", (x, y, base + 17.3), r=.15)
    # service tower behind it, with a walkway to the hatch
    tx, ty = x - 5.5, y + 1.0
    K.lattice("svc_tower", (tx, ty, 0), base + 12.0, 1.8, M["frame"], bay=2.0, chord=.14, brace=.06)
    h = base + 12.0
    I.blk("svc_cab", tx - 1.1, tx + 1.1, ty - 1.1, ty + 1.1, h, h + 2.0, M["body"])
    I.blk("svc_cabw", tx - .8, tx + .8, ty - 1.14, ty - 1.08, h + .7, h + 1.5, M["interior"], ch=0)
    I.bar("walkway", (tx + .9, ty - .3, base + 9.4), (x - 1.6, y + .5, base + 9.4), .9, .2, M["grate"])
    I.red_light("svc_light", (tx, ty, h + 2.15), r=.15)


def hub(M):
    """The Outpost Hub: a command tower over a raised operations deck, a small process plant, a landing pad with a
    rocket on it, and a rover."""
    tw, hw, hd = command_tower(M, (-8.0, 4.0, 0))
    ops_deck(M, -8.0 + hw, 3.0)
    process_plant(M, -24.0, 3.0)
    rx, ry = landing_pad(M, -2, -50)
    rocket(M, rx, ry)
    I.rover("rover", (14.0, -22.0, 0), math.radians(200), M)
    K.box("track", (5.0, 60, .06), (12, -40, -.02), M["slab"], chamfer=0).rotation_euler = (0, 0, math.radians(-12))
    for (nm, loc, tgt, en) in (("hubflood1", (16, -16, 11), (2, -12, 0), 160000), ("hubflood2", (-20, -12, 11), (-10, -4, 4), 140000),
                               ("hubflood3", (34, -12, 10), (36, -4, 3), 120000)):
        K.floodlight(nm, loc, tgt, energy=en, mats=M)
    K.point_light("tw_glow", (-8.0, -3.0, 10), 2500, (1.0, .92, .8))


# ---------------------------------------------------------------------------------------------------- the mine
def gantry_end(name, x, y, M, cab=False):
    """One end of the mining gantry: a bogie on two rails, an A-frame of box trusses, a cross-head under the
    bridge, a machinery house, and (on one end) the operator's cab."""
    I.blk(f"{name}_bogie", x - 2.6, x + 2.6, y - 6.2, y + 6.2, 1.0, 2.9, M["body"])
    for sx in (-.8, .8):
        for k in (-4.2, 0.0, 4.2):
            K.cyl(f"{name}_wh{sx}{k}", .62, .5, (x + sx, y + k, .62), M["steel"], axis="X", verts=16)
    for s in (-1, 1):
        K.truss_beam(f"{name}_leg{s}", (x, y + s * 5.0, 2.9), (x, y + s * 2.4, 16.6), 1.6, M["frame"], chord=.2, brace=.09)
    K.truss_beam(f"{name}_tie", (x, y - 3.9, 9.0), (x, y + 3.9, 9.0), 1.0, M["frame"], chord=.15, brace=.07)
    I.blk(f"{name}_head", x - 2.2, x + 2.2, y - 3.6, y + 3.6, 16.2, 17.6, M["body"])
    I.blk(f"{name}_house", x - 2.2, x + 2.2, y - 2.0, y + 2.0, 2.9, 5.8, M["light"])
    I.blk(f"{name}_hdoor", x - .7, x + .7, y - 2.06, y - 1.98, 2.9, 5.0, M["body"], ch=.02)
    I.red_light(f"{name}_rl", (x, y - 3.4, 17.8))
    if cab:
        p = I.part(f"{name}_cab", (x + 4.6, y - 1.0, 14.6))
        I.blk("cab_low", -2.2, 2.2, -2.4, 2.4, 0, 1.2, M["body"], p)
        I.blk("cab_up", -2.2, 2.2, -2.4, 2.4, 2.9, 3.6, M["body"], p)
        I.blk("cab_core", -2.2, 2.2, -.8, 2.4, 1.2, 2.9, M["body"], p)
        I.blk("cab_l", -2.2, -1.9, -2.4, -.8, 1.2, 2.9, M["body"], p)
        I.blk("cab_r", 1.9, 2.2, -2.4, -.8, 1.2, 2.9, M["body"], p)
        I.open_bay("cab_win", p, -1.9, 1.9, 1.2, 2.9, -2.4, 1.6, M, floor_h=10, braces=False, mullion=.95, props=False)
        K.beam(f"{name}_cabst", (-2.2, 0, 0), (-4.4, 0, 2.6), .3, M["frame"], parent=p, round_=False)


def mine(M, pit=(-18.0, 6.0)):
    """The Ore Mine: a truss bridge spanning the pit on two A-frame ends that ride rails; a trolley on the bridge
    lowers a telescopic mast to a cutter head on the pit floor. Ore goes up a covered truss conveyor to a process
    plant: an open-fronted block, a hopper house, process columns, silos and an apron of ore canisters."""
    px, py = pit
    xl, xr = -56.0, 21.0
    for xx in (xl, xr):
        I.blk(f"bed{xx}", xx - 1.7, xx + 1.7, py - 36, py + 28, -.6, .1, M["body"], ch=.06)
        for s in (-.8, .8):
            I.blk(f"rail{xx}{s}", xx + s - .12, xx + s + .12, py - 36, py + 28, .1, .35, M["steel"], ch=.02)
    gantry_end("twl", xl, py, M)
    gantry_end("twr", xr, py, M, cab=True)
    zb, dz = 17.6, 3.6
    for s in (-2.4, 2.4):
        I.warren(f"brg{s}", (xl, py + s, zb), (xr, py + s, zb), dz, M["frame"], n=22, chord=.38, web=.22)
    for k in range(12):
        xx = xl + k * (xr - xl) / 11
        K.beam(f"brx{k}", (xx, py - 2.4, zb), (xx, py + 2.4, zb), .24, M["frame"], round_=False)
    I.blk("brdeck", xl, xr, py - 2.7, py + 2.7, zb + dz, zb + dz + .2, M["grate"], ch=0)
    for s in (-2.6, 2.6):
        K.railing(f"brrail{s}", [(xl, py + s, zb + dz + .2), (xr, py + s, zb + dz + .2)], M["steel"], post_gap=3.0)
    for k in range(5):
        xx = xl + 6 + k * (xr - xl - 12) / 4
        K.box(f"brl{k}", (.6, .12, .16), (xx, py - 2.62, zb + .4), M["light_w"], chamfer=0)
    # the trolley and its telescopic mast down to the cutter head
    tx = px - 4
    zt = zb + dz + .2
    I.blk("trolley", tx - 3.6, tx + 3.6, py - 3.2, py + 3.2, zt, zt + 4.4, M["body"])
    I.blk("trolley_face", tx - 3.1, tx + 3.1, py - 3.34, py - 3.2, zt + .8, zt + 3.9, M["light"], ch=.02)
    K.label("M-02", (tx, py - 3.36, zt + 1.7), FACE_NY, 1.3, M["ink"])
    I.red_light("trolley_rl", (tx + 3.2, py, zt + 4.6))
    for (r, z0, z1, mat) in ((1.25, 8.2, zb + .1, "white"), (.95, .6, 8.6, "steel"), (.7, -6.4, 1.0, "white")):
        I.revolve(f"mast{r}", [(z0, r), (z1, r)], M[mat], loc=(tx, py, 0))
        I.revolve(f"collar{r}", [(z1 - .6, r + .22), (z1, r + .22)], M["body"], loc=(tx, py, 0))
    I.revolve("cutter", [(-8.7, .3), (-8.7, 1.5), (-8.2, 2.1), (-6.9, 2.1), (-6.3, 1.0), (-6.2, 0)], M["body"], loc=(tx, py, 0), n=24)
    K.ring("cut_ring", 1.55, .08, (tx, py, -8.72), M["light_c"])
    K.point_light("cut_glow", (tx, py, -7.4), 5000, (.8, .9, 1.0))
    # covered truss conveyor up to the hopper house
    c0 = Vector((xr + 3.4, py - 4.0, 3.0))
    c1 = Vector((31.0, -2.5, 12.6))
    K.truss_beam("conv", c0, c1, 2.0, M["frame"], chord=.18, brace=.08)
    I.bar("conv_cover", c0 + Vector((0, 0, 1.25)), c1 + Vector((0, 0, 1.25)), 2.4, .45, M["light"])
    for k in (1, 2):
        q = c0 + (c1 - c0) * (k / 3)
        for s in (-.9, .9):
            K.beam(f"conv_leg{k}{s}", (q.x, q.y + s, 0), (q.x, q.y + s, q.z - 1.0), .3, M["frame"], round_=False)
    # the process plant
    rx, ry = 46.0, 6.0
    p = I.part("ref", (rx, ry, 0))
    W, D, H = 16.0, 12.0, 15.0
    hw, hd = W / 2, D / 2
    I.blk("ref_plinth", -hw - 1, hw + 1, -hd - 1, hd + 1, 0, 1.0, M["body"], p, ch=.08)
    # the front: an open lit bay on the left, a light-grey face with the plant's name on the right
    b0, b1 = -7.0, 1.0
    I.blk("ref_l", -hw, b0, -hd, hd, 1.0, H, M["body"], p)
    I.blk("ref_r", b1, hw, -hd, hd, 1.0, H, M["body"], p)
    I.blk("ref_core", b0, b1, -hd + 3, hd, 1.0, H, M["body"], p)
    I.blk("ref_lintel", b0, b1, -hd, -hd + 3, H - 2.6, H, M["body"], p)
    I.open_bay("ref_bay", p, b0, b1, 1.0, H - 2.6, -hd, 3.0, M, floor_h=3.8, bays=3, seed=9)
    I.blk("ref_face", b1 + .6, hw - .5, -hd - .14, -hd, 3.0, H - 1.4, M["light"], p, ch=.02)
    K.label("ORE", ((b1 + hw) / 2, -hd - .16, H - 5.4), FACE_NY, 2.2, M["ink"], parent=p)
    K.label("02", ((b1 + hw) / 2, -hd - .16, H - 10.2), FACE_NY, 3.8, M["ink"], parent=p)
    I.blk("ref_door", b1 + 1.6, b1 + 4.6, -hd - .1, -hd + .02, 0, 2.4, M["dark"], p, ch=.02)
    I.blk("ref_plant", -6, -1, -2, 4, H, H + 2.4, M["light"], p)
    for sx in (-1, 1):
        for sy in (-1, 1):
            I.red_light(f"ref_rl{sx}{sy}", (sx * (hw - .3), sy * (hd - .3), H + .2), p)
    # hopper house on legs where the conveyor arrives, with a chute down into the block
    for (lx, ly) in ((29.0, -5.0), (34.5, -5.0), (29.0, .0), (34.5, .0)):
        I.blk(f"hop_leg{lx}{ly}", lx - .35, lx + .35, ly - .35, ly + .35, 0, 10.4, M["body"])
    I.blk("hopper", 28.4, 35.2, -5.6, .6, 10.4, 15.0, M["light"])
    I.blk("hop_win", 29.0, 34.6, -5.66, -5.58, 13.2, 14.0, M["interior"], ch=0)
    I.bar("chute", (34.6, -2.5, 11.0), (38.4, .8, 7.0), 1.2, 1.0, M["body"])
    # process columns, a duct into the roof, silos with a gallery over them, an apron of ore canisters
    for k, (cx, cy, h) in enumerate(((60.0, 0.0, 17.0), (60.5, 6.5, 14.0), (60.0, 13.0, 11.0))):
        I.column(f"col{k}", cx, cy, 1.7 - k * .2, h, M, platforms=(h - .6,))
    I.pipe_run("duct", [(60.0, 0.0, 17.6), (60.0, 0.0, 19.4), (50.0, 0.0, 19.4), (50.0, 3.0, 15.0)], .7, M["steel"], bend=2.0)
    I.pipe_run("duct2", [(60.5, 6.5, 14.6), (60.5, 6.5, 16.2), (54.0, 6.5, 16.2), (54.0, 6.5, 13.0)], .45, M["steel"], bend=1.4)
    for k in range(3):
        sx_, sy_ = 34.0 + k * 8.0, 22.0
        I.revolve(f"silo{k}", [(0, 3.1), (11.0, 3.1), (13.0, .6), (13.2, 0)], M["white"], loc=(sx_, sy_, 0))
        for z in (3.0, 7.0):
            I.revolve(f"silo{k}_r{z}", [(z, 3.16), (z + .25, 3.16)], M["light"], loc=(sx_, sy_, 0))
        for a in range(4):
            aa = a * math.pi / 2 + math.pi / 4
            K.beam(f"silo{k}_leg{a}", (sx_ + 3.3 * math.cos(aa), sy_ + 3.3 * math.sin(aa), 0),
                   (sx_ + 3.15 * math.cos(aa), sy_ + 3.15 * math.sin(aa), 2.0), .3, M["frame"], round_=False)
    K.truss_beam("silo_gal", (30.0, 22.0, 13.9), (54.0, 22.0, 13.9), 1.4, M["frame"], chord=.14, brace=.06)
    K.box("apron", (16, 10, .3), (rx - 4, ry - 19, -.1), M["slab"], chamfer=.05)
    for k in range(7):
        cx = rx - 10 + (k % 4) * 3.4 + (1.7 if k >= 4 else 0)
        cz = 0.2 if k < 4 else 2.6
        I.revolve(f"can{k}", [(cz, 1.3), (cz + 2.3, 1.3)], M["white" if k % 3 else "body"], loc=(cx, ry - 19, 0), n=24)
        I.revolve(f"canr{k}", [(cz + 1.0, 1.34), (cz + 1.3, 1.34)], M["light"], loc=(cx, ry - 19, 0), n=24)
    K.floodlight("gflood", (xr - 2.5, py - 3.2, 19.0), (tx, py, -7), energy=260000, mats=M, pole_from=None)
    K.floodlight("rflood", (rx - 14, ry - 14, 10), (rx - 4, ry - 18, 0), energy=160000, mats=M)
    K.floodlight("rflood2", (rx + 12, ry - 12, 10), (rx + 8, ry - 4, 4), energy=140000, mats=M)
    K.point_light("ref_glow", (rx, ry - 9, 6), 2200, (1.0, .92, .8))


# ---------------------------------------------------------------------------------------------------- solar
def solar(M):
    """A vertical tracking solar array: a sloped base with stairs and railings, a turning head, a lattice mast
    and two tall panel wings on steel arms; an equipment house with the array's number."""
    I.blk("sp_plinth", -6.5, 6.5, -6.5, 6.5, -.3, .8, M["body"], ch=.1)
    I.hull("sp_base", [(x, y, .8) for x in (-4.6, 4.6) for y in (-4.6, 4.6)] + [(x, y, 4.2) for x in (-3.4, 3.4) for y in (-3.4, 3.4)], M["body"])
    K.railing("sp_rail", [(-.8, -3.3, 4.2), (3.3, -3.3, 4.2), (3.3, 3.3, 4.2), (-3.3, 3.3, 4.2), (-3.3, -3.3, 4.2), (-2.0, -3.3, 4.2)], M["steel"], post_gap=1.6)
    K.stairs("sp_stair", (-6.2, -5.5, .8), 3.4, 4.2, 1.0, M["grate"], M["steel"])
    I.blk("sp_land", -2.0, -.8, -6.0, -3.4, 4.0, 4.2, M["grate"], ch=0)
    head = I.part("sun_head", (0, 0, 4.2), math.radians(160))
    I.revolve("turret", [(0, 2.5), (1.6, 2.5), (1.6, 2.1), (2.3, 1.8), (2.3, 0)], M["body"], p=head)
    I.revolve("turret_band", [(.6, 2.55), (.9, 2.55)], M["light"], p=head)
    K.lattice("mast", (0, 0, 2.3), 31.6, 1.5, M["frame"], bay=2.2, chord=.2, brace=.08, parent=head)
    for side in (-1, 1):
        x0 = side * 1.1
        for row in range(10):
            z = 6.4 + row * 2.85
            K.box(f"arm{side}{row}", (11, .22, .22), (x0 + side * 5.5, -.2, z - .1), M["frame"], chamfer=0, parent=head)
            for col in range(4):
                cx = x0 + side * (1.4 + col * 2.6)
                K.box(f"pan{side}{row}{col}", (2.5, .1, 2.75), (cx, .1, z - 1.38), M["cells"], chamfer=0, parent=head)
        xe = x0 + side * 11.2
        for (nm, sz, loc) in (("O", (.4, .4, 29.3), (xe, -.05, 4.6)), ("T", (11.2, .4, .4), (x0 + side * 5.6, -.05, 33.5)),
                              ("B", (11.2, .4, .4), (x0 + side * 5.6, -.05, 4.6))):
            K.box(f"frame{nm}{side}", sz, loc, M["frame"], chamfer=.03, parent=head)
        I.red_light(f"tip{side}", (xe, -.3, 34.1), head, r=.22)
    I.red_light("beacon", (0, 0, 34.1), head, r=.26)
    I.blk("sp_house", 6.0, 10.0, -6.2, -3.4, 0, 2.8, M["body"])
    I.blk("sp_face", 6.3, 9.7, -6.34, -6.2, .9, 2.5, M["light"], ch=.02)
    K.label("SA-07", (8.0, -6.36, 1.4), FACE_NY, .55, M["ink"])
    for k in range(4):
        I.blk(f"sp_led{k}", 6.5 + k * .3, 6.7 + k * .3, -6.38, -6.32, 2.2, 2.3, M["light_g"], ch=0)
    K.pipe("cable", [(6.0, -4.8, .3), (4.6, -3.6, .2), (3.6, -2.4, .9)], .15, M["rubber"])
    for k in range(6):
        K.box(f"trayleg{k}", (.16, .16, .7), (11.5 + k * 5, -4.8, 0), M["steel"], chamfer=0)
    K.box("tray", (26, .6, .18), (23, -4.8, .7), M["body"], chamfer=0)
    for (nm, x, y, z, tgt, en) in (("solflood", 9, -9, 7, (0, 0, 2), 160000), ("solflood2", -8, -10, 6, (0, 2, 12), 120000)):
        K.floodlight(nm, (x, y, z), tgt, energy=en, mats=M)


SCENES = {
    # name: (builder, ground spec, camera, target, sun elevation, sun azimuth, lens)
    "hub": (hub, dict(flats=[(4, -20, 54, 46, 0.0, 22)], craters=[(80, 70, 30, 6), (-110, 40, 18, 3.5)], seed=5),
            (46, -62, 16), (-4, -8, 10), 14, -35, 24),
    "solar": (solar, dict(flats=[(10, -3, 24, 9, 0.0, 14)], craters=[(-70, 60, 25, 5), (50, 80, 14, 3)], seed=8, amp=2.5),
              (21, -33, 5), (0, 0, 15), 7, -110, 22),
    "mine": (mine, dict(flats=[(40, 6, 34, 26, 0.0, 22), (-56, 6, 4, 34, 0.0, 10), (21, 6, 4, 34, 0.0, 10)], pits=[(-18, 6, 34, 9, 3)],
                        heaps=[(-80, -30, 16, 7)], craters=[(-120, -90, 24, 5)], seed=11),
             (78, -62, 30), (8, 6, 6), 20, -70, 24),
}


def build_scene(name, quick=False):
    K.reset()
    builder, ground, cam, target, el, az, lens = SCENES[name]
    g = K.terrain(size=700, res=160 if quick else 220, **ground)
    K.rocks(g, n=35 if quick else 80, seed=7, flats=ground.get("flats", ()), size=700)
    M = I.materials(ground=0.0)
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
