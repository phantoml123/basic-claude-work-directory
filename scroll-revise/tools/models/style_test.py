"""The planet version's style test: three buildings in the new look (the Outpost Hub, the Ore Mine and a Solar
Array), each on a patch of lunar ground, rendered by day (low Sun, long shadows) and by night (floodlights and lit
windows), for approval before the rest are made (docs/planet/14-art-direction.md).

The look follows the user's references (Elite Dangerous surface settlements and concept art): long light-grey
buildings whose lower walls slope out to the ground, buttress fins with slanted cyan window slots between them, a
recessed middle band with a truss and a row of windows, an upper tier with an angled top edge, lamp clusters along
the walls, square towers, lattice masts with red lights, rows of tank modules (tools/models/industrial.py). No
surface panelling and no text.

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


def frange(a, b, step):
    out = []
    x = a
    while x <= b + 1e-6:
        out.append(x)
        x += step
    return out


# ---------------------------------------------------------------------------------------------------- shared pieces
def bastion(name, x0, x1, y0, y1, M, h1=7.0, h2=3.6, h3=5.0, front=3.0, ends=2.0, pitch=4.5, skip=(), lamp_gap=9.0):
    """The main building type: a sloped lower wall with buttress fins and slanted cyan windows, a recessed band
    with a row of windows behind a truss (and a railing on the ledge), an overhanging upper tier with an angled top
    edge and a row of small windows, lamp clusters under the overhang. Front faces -y. Returns the roof height."""
    z1, z2, z3 = h1, h1 + h2, h1 + h2 + h3
    I.batter_block(f"{name}_t1", x0, x1, y0, y1, 0, z1, M["conc"], front=front, ends=ends)
    xs = [x for x in frange(x0 + 1.6, x1 - 1.6, pitch) if not any(a <= x <= b for a, b in skip)]
    I.fins(f"{name}_fin", xs, y0, 0, z1, front, M)
    mids = [(a + b) / 2 for a, b in zip(xs, xs[1:]) if b - a < pitch * 1.5]
    I.slope_windows(f"{name}_sw", mids, y0, 0, z1, front, 1.9, z1 - 1.5, M, w=min(1.9, pitch - 2.0))
    yb = y0 + 1.6
    I.blk(f"{name}_t2", x0, x1, yb, y1, z1, z2, M["conc_d"])
    I.window_row(f"{name}_bw", x0 + 1.0, x1 - 1.0, yb, z1 + .9, z2 - .8, M, w=1.3, gap=.7)
    I.warren(f"{name}_tr", (x0 + .5, y0 + 1.05, z1), (x1 - .5, y0 + 1.05, z1), h2, M["frame"], n=max(2, int((x1 - x0) / 3.2)),
             chord=.26, web=.16)
    K.railing(f"{name}_rail", [(x0, y0 + .25, z1), (x1, y0 + .25, z1)], M["steel"], post_gap=2.5)
    yu = y0 + .6
    I.batter_block(f"{name}_t3", x0 + .5, x1 - .5, yu, y1, z2, z3, M["conc_l"], top_chamfer=2.0)
    # dark ribs over every other fin divide the upper tier into bays, each with a few small windows
    ribs = [x0 + 1.0] + xs[::2] + [x1 - 1.0]
    for k, x in enumerate(xs[::2]):
        I.blk(f"{name}_rib{k}", x - .35, x + .35, yu - .3, yu + .05, z2, z3 - 2.0, M["conc_d"], ch=.04)
    for k, (a, b) in enumerate(zip(ribs, ribs[1:])):
        if b - a > 3.0:
            I.window_row(f"{name}_uw{k}", a + .9, b - .9, yu, z2 + .8, z2 + 1.7, M, w=.9, gap=1.0)
    for x in frange(x0 + 4.0, x1 - 3.0, lamp_gap):
        I.lamp_cluster(f"{name}_lc{x:.0f}", (x, yu + .3, z2 - .4), (0, -1, 0), M, n=3, energy=22000)
    return z3


def landing_pad(M, sx, sy):
    """A sintered slab with pale edge stripes and blue-white edge lights, blast walls and lattice light masts; a
    marked square where the rocket stands."""
    K.box("strip", (40, 30, .5), (sx, sy, -.1), M["slab"], chamfer=.1)
    for (dx, dy, w, h) in ((0, 14.6, 40, .5), (0, -14.6, 40, .5), (19.6, 0, .5, 30), (-19.6, 0, .5, 30)):
        K.box(f"edge{dx}{dy}", (w, h, .05), (sx + dx, sy + dy, .4), M["hazard"], chamfer=0)
    for k in range(10):
        for yy in (-15.2, 15.2):
            K.box(f"elight{k}{yy}", (.35, .35, .15), (sx - 18 + k * 4, sy + yy, .4), M["light_c"], chamfer=0)
    rx, ry = sx + 3, sy + 3
    for (dx, dy, w, h) in ((0, 7, 14, .35), (0, -7, 14, .35), (7, 0, .35, 14), (-7, 0, .35, 14)):
        K.box(f"mark{dx}{dy}", (w, h, .04), (rx + dx, ry + dy, .41), M["decal"], chamfer=0)
    for k in range(4):
        I.batter_block(f"blast{k}", sx - 23.6, sx - 22.4, sy - 13.5 + k * 7.0, sy - 7.5 + k * 7.0, 0, 3.4, M["conc"])
    for (cx, cy) in ((sx - 21, sy + 16), (sx + 21, sy - 16)):
        K.lattice(f"pole{cx}{cy}", (cx, cy, 0), 12.0, .8, M["frame"], bay=2.0, chord=.1, brace=.04)
        K.floodlight(f"flood{cx}{cy}", (cx, cy, 12.4), (rx, ry, 0), energy=240000, mats=M, pole_from=None)
        I.red_light(f"poler{cx}{cy}", (cx, cy, 12.9), r=.14)
    return rx, ry


def rocket(M, x, y, face=-0.6):
    """A lunar transport rocket on its legs: a smooth white body with dark bands and skirt, an ogive nose, crew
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
              M["glass_c"], chamfer=0, rot=(0, 0, a + math.pi / 2))
    I.red_light("rkt_strobe", (x, y, base + 17.3), r=.15)
    tx, ty = x - 5.5, y + 1.0
    K.lattice("svc_tower", (tx, ty, 0), base + 12.0, 1.8, M["frame"], bay=2.0, chord=.14, brace=.06)
    h = base + 12.0
    I.batter_block("svc_cab", tx - 1.1, tx + 1.1, ty - 1.1, ty + 1.1, h, h + 2.0, M["conc_l"], top_chamfer=.5)
    I.blk("svc_cabw", tx - .8, tx + .8, ty - 1.14, ty - 1.08, h + .5, h + 1.2, M["glass_c"], ch=0)
    I.bar("walkway", (tx + .9, ty - .3, base + 9.4), (x - 1.6, y + .5, base + 9.4), .9, .2, M["grate"])
    I.red_light("svc_light", (tx, ty, h + 2.15), r=.15)


# ---------------------------------------------------------------------------------------------------- the hub
def gate(M, xc, wall_y, w=10.0, h=6.6):
    """A hangar entrance standing out of the sloped wall: posts with hazard edges, a lintel, a sloped roof back
    into the wall, and the lit hangar inside."""
    x0, x1 = xc - w / 2, xc + w / 2
    yf, yb = wall_y - 6.6, wall_y - 1.0
    I.blk("gt_l", x0 - 1.0, x0, yf, yb, 0, h, M["conc_d"])
    I.blk("gt_r", x1, x1 + 1.0, yf, yb, 0, h, M["conc_d"])
    I.blk("gt_lin", x0 - 1.0, x1 + 1.0, yf, yb, h - 1.2, h, M["conc_d"])
    I.hull("gt_roof", [(x, y, z) for x in (x0 - 1.0, x1 + 1.0) for (y, z) in ((yf - .3, h), (yf - .3, h + .5), (wall_y + .5, h + 2.6), (wall_y + .5, h))],
           M["conc"], chamfer=.05)
    for x in (x0 - .5, x1 + .5):
        I.blk(f"gt_hz{x}", x - .5, x + .5, yf - .06, yf, 0, h - 1.2, M["hazard"], ch=0)
    # inside: a lit back wall, lamps, machinery and crates
    I.blk("gt_back", x0, x1, wall_y - 3.15, wall_y - 3.05, 0, h - 1.2, M["interior"], ch=0)
    for k in range(3):
        xx = x0 + (k + .5) * w / 3
        I.blk(f"gt_lamp{k}", xx - .8, xx + .8, yf + .6, wall_y - 3.4, h - 1.28, h - 1.2, M["lamp_in"], ch=0)
    for (a, b, c, d, e) in ((x0 + .6, x0 + 2.6, -5.8, -4.0, 2.2), (x0 + 3.4, x0 + 4.6, -5.0, -3.9, 1.2), (x1 - 3.0, x1 - .6, -6.0, -4.2, 3.0)):
        I.blk(f"gt_prop{a:.0f}", a, b, wall_y + c, wall_y + d, 0, e, M["body"], ch=.03)
    I.blk("gt_lampo", x0 + 1.0, x1 - 1.0, yf - .12, yf - .02, h - .9, h - .75, M["light_w"], ch=0)
    K.point_light("gt_glow", (xc, wall_y - 4.0, 3.0), 1800, (.9, .95, 1.0))


def hub(M):
    """The Outpost Hub: a long fortress-like main building with a hangar gate, a square command tower rising
    behind it, a lattice tower, roof masts, a row of tank modules and an end block, a sphere-tank frame, a landing
    pad with a rocket on it, and a rover."""
    z3 = bastion("hb", -30, 30, 0, 14, M, skip=((-15.5, -2.5),))
    gate(M, -9.0, 0.0)
    I.square_tower("htw", 17.0, 9.5, 7.0, 40.0, M, lattice_side=-1)
    K.lattice("hlat", (-22, 10, 0), 30.0, 2.8, M["frame"], bay=2.4, chord=.16, brace=.07, taper=.55)
    I.red_light("hlat_rl", (-22, 10, 30.3), r=.22)
    for (nm, x, y, h) in (("hm1", -27, 9, 6), ("hm2", -3, 11, 9), ("hm3", 6, 6, 5), ("hm4", 27, 12, 7)):
        I.mast(nm, x, y, z3, h, M)
    I.blk("hb_roof1", -16, -8, 5, 12, z3, z3 + 2.2, M["conc_d"])
    I.blk("hb_roof2", 0, 4, 4, 9, z3, z3 + 1.5, M["conc"])
    I.blk("hb_roof3", 22, 28, 4, 8, z3, z3 + 1.2, M["conc_d"])
    I.tank_modules("htm", 33.0, 2.0, 4, M)
    I.batter_block("hend", 56.5, 66, 0, 12, 0, 9.5, M["conc_l"], front=2.4, ends=1.6, top_chamfer=1.6)
    I.fins("hend_fin", [57.6, 61.25, 64.9], 0, 0, 7.9, 2.4, M, out=1.0, rise=.4)
    I.slope_windows("hend_sw", [59.4, 63.1], 0, 0, 7.9, 2.4, 2.0, 6.4, M, w=1.6)
    I.lamp_cluster("hend_lc", (61.25, -.4, 9.9), (0, -1, 0), M, n=3, energy=20000)
    I.mast("hend_m", 64, 8, 9.5, 5, M)
    I.sphere_frame("hsf", 72.0, 6.0, M)
    rx, ry = landing_pad(M, -40, -34)
    rocket(M, rx, ry)
    I.rover("rover", (-5.0, -15.0, 0), math.radians(105), M)
    K.box("track", (5.0, 40, .06), (-6, -30, -.02), M["slab"], chamfer=0).rotation_euler = (0, 0, math.radians(8))
    # site floodlights on the lattice tower and the command tower
    K.floodlight("hubflood1", (-21.2, 8.8, 24.0), (-8, -12, 0), energy=260000, mats=M, pole_from=None)
    K.floodlight("hubflood2", (19.0, 5.6, 26.0), (40, -12, 0), energy=260000, mats=M, pole_from=None)


# ---------------------------------------------------------------------------------------------------- the mine
def gantry_end(name, x, y, M, cab=False):
    """One end of the mining gantry: a sloped bogie on two rails, an A-frame of box trusses, a head under the
    bridge, a small rounded machinery house, and (on one end) the operator's cab."""
    I.batter_block(f"{name}_bogie", x - 2.2, x + 2.2, y - 5.8, y + 5.8, .9, 3.2, M["conc_d"], front=.5, back=.5, ends=.4)
    for sx in (-.8, .8):
        for k in (-4.2, 0.0, 4.2):
            K.cyl(f"{name}_wh{sx}{k}", .62, .5, (x + sx, y + k, .62), M["steel"], axis="X", verts=16)
    for s in (-1, 1):
        K.truss_beam(f"{name}_leg{s}", (x, y + s * 5.0, 3.2), (x, y + s * 2.4, 16.2), 1.6, M["frame"], chord=.2, brace=.09)
    K.truss_beam(f"{name}_tie", (x, y - 3.9, 9.0), (x, y + 3.9, 9.0), 1.0, M["frame"], chord=.15, brace=.07)
    I.batter_block(f"{name}_head", x - 2.2, x + 2.2, y - 3.6, y + 3.6, 16.0, 17.6, M["conc"], front=.4, back=.4, ends=.3)
    I.rbox(f"{name}_house", x - 1.9, x + 1.9, y - 2.0, y + 2.0, 3.2, 5.9, M["conc_l"], radius=.5)
    I.window_row(f"{name}_hw", x - 1.4, x + 1.4, y - 2.0, 4.4, 5.1, M, w=.7, gap=.4)
    I.red_light(f"{name}_rl", (x, y - 3.4, 17.8))
    if cab:
        I.rbox(f"{name}_cab", x + 2.5, x + 6.7, y - 3.4, y + 1.0, 14.2, 17.2, M["conc_l"], radius=.6)
        I.window_row(f"{name}_cw", x + 3.0, x + 6.2, y - 3.4, 15.4, 16.6, M, w=.8, gap=.25)
        K.beam(f"{name}_cabst", (x + 2.5, y - 1.2, 14.6), (x + 1.4, y - 1.2, 16.2), .3, M["frame"], round_=False)


def mine(M, pit=(-18.0, 6.0)):
    """The Ore Mine: a truss bridge spanning the pit on two A-frame ends that ride rails; a trolley on the bridge
    lowers a telescopic mast to a cutter head on the pit floor. Ore goes from a hopper at the pit's edge up a
    covered truss conveyor to a square tower, and into a fortress-style process plant with tank modules and a
    sphere-tank frame beside it."""
    px, py = pit
    xl, xr = -56.0, 21.0
    for xx in (xl, xr):
        I.blk(f"bed{xx}", xx - 1.7, xx + 1.7, py - 36, py + 28, -.6, .1, M["conc_d"], ch=.06)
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
    tx = px - 4
    zt = zb + dz + .2
    I.rbox("trolley", tx - 3.6, tx + 3.6, py - 3.2, py + 3.2, zt, zt + 4.2, M["conc_l"], radius=.7)
    I.window_row("trolley_w", tx - 2.8, tx + 2.8, py - 3.2, zt + 2.2, zt + 3.2, M, w=.9, gap=.4)
    I.red_light("trolley_rl", (tx + 3.0, py, zt + 4.4))
    I.lamp_cluster("trolley_lc", (tx + 2.6, py - 3.0, zb - .3), (0, -.2, -1), M, n=2, energy=40000, down=20, reach=2)
    for (r, z0, z1, mat) in ((1.25, 8.2, zb + .1, "white"), (.95, .6, 8.6, "steel"), (.7, -6.4, 1.0, "white")):
        I.revolve(f"mast{r}", [(z0, r), (z1, r)], M[mat], loc=(tx, py, 0))
        I.revolve(f"collar{r}", [(z1 - .6, r + .22), (z1, r + .22)], M["conc_d"], loc=(tx, py, 0))
    I.revolve("cutter", [(-8.7, .3), (-8.7, 1.5), (-8.2, 2.1), (-6.9, 2.1), (-6.3, 1.0), (-6.2, 0)], M["conc_d"], loc=(tx, py, 0), n=24)
    K.ring("cut_ring", 1.55, .08, (tx, py, -8.72), M["light_c"])
    K.point_light("cut_glow", (tx, py, -7.4), 5000, (.8, .9, 1.0))
    # hopper at the pit's edge, a covered conveyor up to the tower
    I.batter_block("hopper", 5.5, 10.5, -12.5, -7.5, 0, 4.0, M["conc"], front=1.0, back=1.0, ends=1.0)
    I.revolve("hopper_f", [(4.0, 1.2), (5.6, 2.4), (5.8, 2.4)], M["conc_d"], loc=(8.0, -10.0, 0), n=4, cap=False)
    c0 = Vector((9.0, -10.0, 5.4))
    c1 = Vector((33.0, -6.0, 17.0))
    K.truss_beam("conv", c0, c1, 2.0, M["frame"], chord=.18, brace=.08)
    I.bar("conv_cover", c0 + Vector((0, 0, 1.25)), c1 + Vector((0, 0, 1.25)), 2.4, .45, M["conc_l"])
    for k in (1, 2, 3):
        q = c0 + (c1 - c0) * (k / 4)
        for s in (-.9, .9):
            K.beam(f"conv_leg{k}{s}", (q.x, q.y + s, 0), (q.x, q.y + s, q.z - 1.0), .3, M["frame"], round_=False)
    I.square_tower("mtw", 36.0, -6.0, 5.6, 26.0, M, lattice_side=0)
    # the process plant, its tank modules and a sphere-tank frame
    z3 = bastion("mp", 42, 70, 0, 13, M, h1=6.0, h2=3.2, h3=4.4, front=2.6, ends=1.8, pitch=4.0, lamp_gap=8.0)
    for (nm, x, y, h) in (("mm1", 46, 9, 6), ("mm2", 60, 10, 8)):
        I.mast(nm, x, y, z3, h, M)
    I.blk("mp_roof", 50, 57, 5, 11, z3, z3 + 1.8, M["conc_d"])
    I.pipe_run("mp_duct", [(38.5, -4.0, 20.0), (44.0, -4.0, 20.0), (44.0, 6.0, 20.0), (44.0, 6.0, z3)], .55, M["steel"], bend=1.6)
    I.tank_modules("mtm", 73.0, 1.0, 3, M)
    I.sphere_frame("msf", 62.0, 22.0, M)
    K.floodlight("gflood", (xr - 2.5, py - 3.2, 19.0), (tx, py, -7), energy=260000, mats=M, pole_from=None)
    K.floodlight("rflood", (30, -20, 10), (40, -6, 2), energy=150000, mats=M)


# ---------------------------------------------------------------------------------------------------- solar
def solar(M):
    """A vertical tracking solar array: a sloped base with buttress fins, a cyan window, stairs and railings, a
    turning head, a lattice mast and two tall panel wings on steel arms; a rounded equipment module beside it."""
    I.blk("sp_plinth", -6.8, 6.8, -6.8, 6.8, -.3, .6, M["conc_d"], ch=.1)
    I.batter_block("sp_base", -3.6, 3.6, -3.6, 3.6, .6, 5.0, M["conc"], front=1.8, back=1.8, ends=1.8)
    I.fins("sp_fin", [-2.4, 2.4], -3.6, .6, 5.0, 1.8, M, out=.8, rise=.3)
    I.slope_windows("sp_sw", [0.0], -3.6, .6, 5.0, 1.8, 1.8, 4.1, M, w=1.8, mullions=1)
    K.railing("sp_rail", [(-.8, -3.5, 5.0), (3.5, -3.5, 5.0), (3.5, 3.5, 5.0), (-3.5, 3.5, 5.0), (-3.5, -3.5, 5.0), (-2.2, -3.5, 5.0)],
              M["steel"], post_gap=1.6)
    K.stairs("sp_stair", (-6.6, -6.4, .6), 4.4, 4.2, 1.0, M["grate"], M["steel"])
    I.blk("sp_land", -2.4, -.9, -6.9, -3.5, 4.8, 5.0, M["grate"], ch=0)
    for (x, y, f) in ((3.2, -3.4, (0, -1, 0)), (-3.4, 3.2, (-1, 0, 0))):
        I.lamp_cluster(f"sp_lc{x}", (x, y, 5.6), f, M, n=2, energy=20000)
    head = I.part("sun_head", (0, 0, 5.0), math.radians(160))
    I.revolve("turret", [(0, 2.5), (1.6, 2.5), (1.6, 2.1), (2.3, 1.8), (2.3, 0)], M["conc_d"], p=head)
    I.revolve("turret_band", [(.6, 2.55), (.9, 2.55)], M["conc_l"], p=head)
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
    I.rbox("sp_mod", 7.0, 11.6, -6.8, -4.0, 0, 2.8, M["conc_l"], radius=.6)
    I.window_row("sp_modw", 7.6, 11.0, -6.8, 1.3, 2.0, M, w=.7, gap=.35)
    for k in range(4):
        I.blk(f"sp_led{k}", 7.6 + k * .3, 7.8 + k * .3, -6.86, -6.8, .7, .8, M["light_g"], ch=0)
    I.red_light("sp_modrl", (11.0, -4.6, 2.95), r=.12)
    K.pipe("cable", [(7.0, -5.4, .3), (4.6, -4.4, .2), (3.6, -3.0, 1.0)], .15, M["rubber"])
    for k in range(6):
        K.box(f"trayleg{k}", (.16, .16, .7), (13.0 + k * 5, -5.4, 0), M["steel"], chamfer=0)
    K.box("tray", (26, .6, .18), (24.5, -5.4, .7), M["conc_d"], chamfer=0)
    for (nm, x, y, z, tgt, en) in (("solflood", 9, -11, 7, (0, 0, 2), 160000), ("solflood2", -8, -10, 6, (0, 2, 12), 120000)):
        K.floodlight(nm, (x, y, z), tgt, energy=en, mats=M)


SCENES = {
    # name: (builder, ground spec, camera, target, sun elevation, sun azimuth, lens)
    "hub": (hub, dict(flats=[(10, -12, 66, 40, 0.0, 22)], craters=[(80, 90, 30, 6), (-110, 40, 18, 3.5)], seed=5),
            (66, -74, 22), (6, 2, 8), 14, -35, 24),
    "solar": (solar, dict(flats=[(10, -3, 24, 9, 0.0, 14)], craters=[(-70, 60, 25, 5), (50, 80, 14, 3)], seed=8, amp=2.5),
              (21, -33, 5), (0, 0, 15), 7, -110, 22),
    "mine": (mine, dict(flats=[(50, 4, 36, 26, 0.0, 22), (-56, 6, 4, 34, 0.0, 10), (21, 6, 4, 34, 0.0, 10)], pits=[(-18, 6, 34, 9, 3)],
                        heaps=[(-80, -30, 16, 7)], craters=[(-120, -90, 24, 5)], seed=11),
             (86, -62, 30), (14, 6, 6), 20, -70, 24),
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
