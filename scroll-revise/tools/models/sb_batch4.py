"""Star Birds style buildings, fourth batch: logistics (Launch Pad and Landing Pad with their animated bays, Drone Bay,
Power Transmitter and Receiver), special buildings (Research Lab, Radiator Fins, Venus's Lift Cell), and the cargo
rocket.

A pad's bay is a round hatch over a dark shaft: an empty named bay_<k>_r<NN> marks the middle of the shaft at deck
height (NN is the hatch's radius in hundredths: how far each door slides), and its two half-round doors hang off
empties door_<k>_a and door_<k>_b, which the game slides apart (a towards -x, b towards +x) as a rocket rises out of
the shaft or sinks into it."""
import math

import bpy
import kit
from kit import box, cyl, sphere, dome, torus, pipe, empty
from sb import (R, TAU, building, Colours, group, place, drum, cap_dome, band, clamps, dashes, slots, studs, coil_stack,
                hex_panel, arm, ring_of, seam, panel_lines, rivets, grilles, window_strip, manifold, fins_round)
from sb_batch2 import liquid_window

SINGLES = {}


def single(name):
    """Register a one-off model that isn't a building (the rocket)."""
    def wrap(fn):
        SINGLES[name] = fn
        return fn
    return wrap


# The rocket show's depths (keep in step with PadShow.kt): how deep the lift takes a rocket, and where it waits.
STOWED = -0.9
LIFT_REST = -0.025

kit.PALETTE.update({
    "pad_void": ("#05060a", 0.0, 1.0, 0),
    "pad_shaft": ("#2a2f3a", 0.5, 0.45, 0),
    "rocket_flame": ("#ff8a2a", 0.0, 0.5, 3.0),
    "rocket_core": ("#fff2c2", 0.0, 0.5, 6.0),
})


def half_disc(name, r, t, loc, side, mat, parent, verts=24):
    """Half of a disc [t] thick centred on loc: the side where x has the sign of [side] (a solid slab, top and bottom)."""
    import bmesh
    me = bpy.data.meshes.new(name)
    bmo = bmesh.new()
    pts = [(side * r * math.cos(a), r * math.sin(a)) for a in (math.pi * (i / verts - 0.5) for i in range(verts + 1))]
    bot = [bmo.verts.new((loc[0] + x, loc[1] + y, loc[2] - t / 2)) for x, y in pts]
    top = [bmo.verts.new((loc[0] + x, loc[1] + y, loc[2] + t / 2)) for x, y in pts]
    bmo.faces.new(top)
    bmo.faces.new(list(reversed(bot)))
    for i in range(len(pts)):
        j = (i + 1) % len(pts)
        bmo.faces.new((bot[i], bot[j], top[j], top[i]))
    bmesh.ops.recalc_face_normals(bmo, faces=bmo.faces)
    bmo.to_mesh(me)
    bmo.free()
    obj = bpy.data.objects.new(name, me)
    bpy.context.scene.collection.objects.link(obj)
    return kit._finish(obj, mat, 0.0, smooth=False, parent=parent)


def drill_hole(objs, x, y, r):
    """Cut a round hole straight down through a pad's skirt, rim and deck (its walls in shaft metal)."""
    cutter = cyl("hole_cutter", r, 1.0, (x, y, 0.3), mat="pad_shaft", bevel=0.0, verts=64)
    for o in objs:
        m = o.modifiers.new("hole", "BOOLEAN")
        m.operation = "DIFFERENCE"
        m.object = cutter
        m.solver = "EXACT"
        m.material_mode = "TRANSFER"
        bpy.context.view_layer.objects.active = o
        bpy.ops.object.modifier_move_to_index(modifier="hole", index=0)
        bpy.ops.object.modifier_apply(modifier="hole")
    bpy.data.objects.remove(cutter, do_unlink=True)


def bay(k, x, y, r, z, root, c, cut):
    """A pad's bay: a shaft straight down through the pad (cut out of [cut]) with a dark floor, a lift in it that brings
    the rocket up, and two flush half-round doors over it that slide apart under the deck; a raised frame and a ring of
    lights round it. The empty bay_<k>_r<NN> marks the shaft's middle at deck height (NN: how far each door slides)."""
    drill_hole(cut, x, y, r)
    drum(f"bay{k}_floor", r + 0.01, 0.004, 0.002, "pad_void", root, x=x, y=y, bevel=0.0)
    torus(f"bay{k}_frame", r + 0.022, 0.02, (x, y, z + 0.004), mat=c.accent, parent=root)
    studs(f"bay{k}_light", r + 0.06, z + 0.006, 12, c.trim, root, s=0.009, a0=R(15), x=x, y=y)
    slide = r + 0.016
    empty(f"bay_{k}_r{int(round(slide * 100)):02d}", (x, y, z), parent=root)
    for side, sx in (("a", -1), ("b", 1)):
        g = empty(f"door_{k}_{side}", (0, 0, 0), parent=root)
        half_disc(f"bay{k}_door_{side}", r + 0.012, 0.016, (0, 0, 0), sx, c.body, g)
        box(f"bay{k}_door_{side}_seam", (0.008, r * 1.7, 0.002), (sx * 0.012, 0, 0.0075), mat=c.dark, bevel=0.0, parent=g)
        for j, off in enumerate((0.05, 0.085)):
            box(f"bay{k}_door_{side}_stripe{j}", (0.016, r * 1.3, 0.002), (sx * off, 0, 0.0075), mat=c.accent, bevel=0.0, parent=g)
        place(g, (x, y, z - 0.01))
    # The lift: a round platform on a ram, waiting just under the doors (its top is the empty's height).
    lift = empty(f"lift_{k}", (0, 0, 0), parent=root)
    drum(f"bay{k}_lift", r - 0.012, 0.03, -0.03, "pad_shaft", lift, bevel=0.006)
    torus(f"bay{k}_lift_ring", (r - 0.012) * 0.62, 0.006, (0, 0, 0.0), mat=c.trim, parent=lift)
    for i, (a, lx, ly) in enumerate(ring_of(4, (r - 0.012) * 0.62, a0=R(45))):
        drum(f"bay{k}_lift_pad{i}", 0.026, 0.006, 0.0, c.dark, lift, x=lx, y=ly, verts=20, bevel=0.002)
    drum(f"bay{k}_ram", 0.07, 0.11, -0.14, "sb_metal", lift, verts=32)
    place(lift, (x, y, z + LIFT_REST))


def tube(name, r_out, r_in, h, z0, mat, root, verts=128, bevel=0.0):
    """A hollow ring standing on z0: outer and inner walls with flat top and bottom."""
    import bmesh
    me = bpy.data.meshes.new(name)
    bmo = bmesh.new()
    rings = [[bmo.verts.new((rr * math.cos(TAU * i / verts), rr * math.sin(TAU * i / verts), zz)) for i in range(verts)]
             for rr, zz in ((r_out, z0), (r_out, z0 + h), (r_in, z0 + h), (r_in, z0))]
    for k in range(4):
        a, b = rings[k], rings[(k + 1) % 4]
        for i in range(verts):
            j = (i + 1) % verts
            bmo.faces.new((a[i], a[j], b[j], b[i]))
    bmesh.ops.recalc_face_normals(bmo, faces=bmo.faces)
    bmo.to_mesh(me)
    bmo.free()
    obj = bpy.data.objects.new(name, me)
    bpy.context.scene.collection.objects.link(obj)
    return kit._finish(obj, mat, bevel, parent=root)


def platform(p, r, h, c, root, n_clamps=8, parts=None):
    """A round pad standing on the ground: a dark skirt, a deck with a rim wall of slots, clamps and lights round it.
    The skirt, rim and deck go into [parts] (for cutting the bay's shaft through)."""
    made = [drum(f"{p}skirt", r, 0.04, 0.0, c.dark, root), drum(f"{p}rim", r * 0.97, h, 0.04, c.body, root)]
    slots(f"{p}slot", r * 0.972, 0.04 + h * 0.5, 24, c.dark, root, w=0.05, h=0.022)
    seam(f"{p}seam", r * 0.971, 0.04 + h * 0.85, root)
    clamps(f"{p}clamp", r * 0.985, 0.04 + h * 0.5, n_clamps, c.accent, root, size=0.04, a0=TAU / (2 * n_clamps))
    made.append(drum(f"{p}deck", r * 0.93, 0.012, 0.04 + h, c.dark, root, bevel=0.003))
    dashes(f"{p}dash", r * 0.86, 0.04 + h + 0.013, 32, c.trim, root)
    if parts is not None:
        parts.extend(made)
    return 0.04 + h + 0.012


# ---------------------------------------------------------------------------------------------
# Launch Pad: one bay in the middle at every level (its rockets take turns in it), fuelled from a ring main.
# Level 2 adds propellant spheres on the main, level 3 a blast collar and floodlight masts, and the final level makes the
# masts tall lightning masts with wires strung between them.

LAUNCH = Colours("launch_pad", body="#efe8f8", accent="#e5484d", dark="#2e2a55", trim="#f2c14e", glass="#9fe3ff")


@building("launch_pad", 1.0)
def launch_pad(root, lv):
    c = LAUNCH
    parts = []
    z = platform("p_", 0.96, 0.08, c, root, parts=parts)
    r = 0.3
    bay(0, 0.0, 0.0, r, z, root, c, parts)
    # The fuel main round the bay, fed into the bay from either side (the doors slide the other way).
    torus("fuel_main", 0.72, 0.014, (0, 0, z + 0.014), mat=c.trim, parent=root)
    for j, sy in enumerate((-1, 1)):
        pipe(f"fuel_feed{j}", (0, sy * (r + 0.075), z + 0.014), (0, sy * 0.72, z + 0.014), r=0.012, mat=c.trim, parent=root)
        drum(f"fuel_valve{j}", 0.03, 0.034, z, c.dark, root, x=0.0, y=sy * (r + 0.075), verts=24)
        drum(f"fuel_valve{j}_cap", 0.018, 0.012, z + 0.034, c.trim, root, x=0.0, y=sy * (r + 0.075), verts=20)
    if lv >= 2:
        # Propellant spheres sitting on the main.
        for i, (a, tx, ty) in enumerate(ring_of(4, 0.68, a0=R(45))):
            drum(f"tank{i}_saddle", 0.07, 0.03, z, c.dark, root, x=tx, y=ty, verts=32)
            sphere(f"tank{i}", 0.092, (tx, ty, z + 0.115), mat=c.body, parent=root, segments=32)
            torus(f"tank{i}_belt", 0.092, 0.007, (tx, ty, z + 0.115), mat=c.accent, parent=root)
            if lv >= 3:
                drum(f"tank{i}_valve", 0.022, 0.03, z + 0.2, c.trim, root, x=tx, y=ty, verts=20)
    if lv >= 3:
        # A blast collar round the bay, vented.
        torus("collar", r + 0.14, 0.03, (0, 0, z + 0.012), mat="sb_gunmetal", parent=root)
        for i, (a, vx, vy) in enumerate(ring_of(8, r + 0.14, a0=R(22.5))):
            box(f"collar_vent{i}", (0.02, 0.04, 0.012), (vx, vy, z + 0.04), mat="sb_metal", bevel=0.003, rot=(0, 0, a), parent=root)
    if lv >= 3:
        # Floodlight masts at the four quarters, their lamps turned on the bay; at the final level they're tall
        # lightning masts with a second lamp and a warning beacon on top, and the collar gets deluge nozzles.
        top = z + (1.0 if lv == 4 else 0.42)
        for i, (a, mx, my) in enumerate(ring_of(4, 0.84)):
            drum(f"mast{i}_base", 0.04, 0.03, z, c.dark, root, x=mx, y=my, verts=24)
            drum(f"mast{i}", 0.017, top - z - 0.03, z + 0.03, "sb_metal", root, x=mx, y=my, verts=16, r2=0.011 if lv == 4 else None)
            for j, lz in enumerate((0.4, 0.74) if lv == 4 else (0.4,)):
                g = group(f"lamp{i}_{j}_g", root)
                box(f"lamp{i}_{j}", (0.036, 0.09, 0.05), (0, 0, 0), mat=c.dark, bevel=0.01, parent=g)
                box(f"lamp{i}_{j}_glass", (0.004, 0.076, 0.036), (-0.019, 0, 0), mat=c.light, bevel=0.0, parent=g)
                place(g, (mx - math.cos(a) * 0.022, my - math.sin(a) * 0.022, z + lz), (0, R(-25), a))
            if lv == 4:
                band(f"mast{i}_band", 0.016, z + 0.58, c.accent, root, t=0.006, x=mx, y=my)
                sphere(f"mast{i}_beacon", 0.018, (mx, my, top + 0.012), mat=c.accent, parent=root, segments=12)
        if lv == 4:
            studs("deluge", r + 0.14, z + 0.045, 16, "sb_metal", root, s=0.008, a0=R(11.25))


# ---------------------------------------------------------------------------------------------
# Landing Pad: one bay inside a landing target, chevrons pointing in, cargo hatches in the rim

LAND = Colours("landing_pad", body="#2a9d96", accent="#f08a3a", dark="#173b45", trim="#f6efe4", glass="#9fe3ff")


@building("landing_pad", 0.8, levels=1)
def landing_pad(root, lv):
    c = LAND
    parts = []
    z = platform("p_", 0.78, 0.07, c, root, n_clamps=6, parts=parts)
    torus("target", 0.44, 0.012, (0, 0, z + 0.006), mat=c.trim, parent=root)
    torus("target2", 0.56, 0.008, (0, 0, z + 0.004), mat=c.accent, parent=root)
    for i, (a, x, y) in enumerate(ring_of(6, 0.5, a0=TAU / 12)):
        g = group(f"chevron{i}_g", root)
        cyl(f"chevron{i}", 0.04, 0.008, (0, 0, 0), mat=c.accent, bevel=0.0, verts=3, parent=g)
        place(g, (x, y, z + 0.006), (0, 0, a + math.pi))
    hatch_c = Colours("landing_pad_hatch", body="#f6efe4", accent="#f08a3a", dark="#173b45", trim="#f6efe4")
    bay(0, 0.0, 0.0, 0.3, z, root, hatch_c, parts)
    # Cargo hatches in the rim where what's unloaded goes, evenly round.
    for i, (a, x, y) in enumerate(ring_of(3, 0.66, a0=R(90))):
        g = group(f"cargo{i}_g", root)
        box(f"cargo{i}", (0.12, 0.16, 0.018), (0, 0, 0), mat=c.dark, bevel=0.005, parent=g)
        box(f"cargo{i}_door", (0.1, 0.13, 0.02), (0, 0, 0.002), mat=c.trim, bevel=0.005, parent=g)
        box(f"cargo{i}_stripe", (0.02, 0.13, 0.022), (0, 0, 0.003), mat=c.accent, bevel=0.003, parent=g)
        place(g, (x, y, z + 0.005), (0, 0, a))


# ---------------------------------------------------------------------------------------------
# The cargo rocket: a slim two-section booster on four deployed landing legs. Its origin is the bottom of its feet; an
# empty named plume holds its exhaust (hidden while the engine's off).

ROCKET = Colours("rocket", body="#eef0f3", accent="#d64545", dark="#2c313c", trim="#c9ced8", glass="#7fd8ff", rough=0.35)


@single("rocket")
def rocket(root):
    c = ROCKET
    r = 0.062
    # The engine: a metal bell under a flared skirt.
    cyl("bell", r * 0.6, 0.05, (0, 0, 0.055), mat="sb_metal", bevel=0.0, verts=32, parent=root, r2=r * 0.3)
    drum("bell_exit", r * 0.56, 0.003, 0.0295, "pad_void", root, bevel=0.0, verts=32)
    drum("skirt", r * 1.1, 0.06, 0.075, c.dark, root, verts=48, r2=r, bevel=0.004)
    # The booster: white, with panel seams, the leg housings and a dark interstage.
    drum("body_low", r, 0.33, 0.135, c.body, root, verts=48, bevel=0.004)
    for j, zz in enumerate((0.25, 0.36)):
        seam(f"seam{j}", r * 1.001, zz, root)
    drum("interstage", r * 1.004, 0.04, 0.465, c.dark, root, verts=48, bevel=0.003)
    band("stripe", r * 1.008, 0.512, c.accent, root, t=0.0045)
    # The cargo section: a long fairing with its doors' seams, thrusters and grid fins, and a pointed nose.
    drum("body_high", r, 0.17, 0.505, c.body, root, verts=48, bevel=0.004)
    seam("seam2", r * 1.001, 0.6, root)
    for i, (a, x, y) in enumerate(ring_of(4, r * 1.002)):
        box(f"door_seam{i}", (0.003, 0.003, 0.15), (x, y, 0.59), mat="sb_gunmetal", bevel=0.0, rot=(0, 0, a), parent=root)
    dome("nose", r, (0, 0, 0.675), mat=c.body, height=2.4, parent=root)
    band("nose_band", r * 1.004, 0.678, c.accent, root, t=0.0045)
    for i, (a, x, y) in enumerate(ring_of(4, r, a0=R(45))):
        g = group(f"rcs{i}_g", root)
        box(f"rcs{i}", (0.012, 0.016, 0.016), (0.004, 0, 0), mat=c.dark, bevel=0.003, parent=g)
        place(g, (x, y, 0.655), (0, 0, a))
    for i, (a, x, y) in enumerate(ring_of(4, r)):
        g = group(f"gridfin{i}_g", root)
        box(f"gridfin{i}", (0.03, 0.005, 0.028), (0.016, 0, 0), mat="sb_metal", bevel=0.001, parent=g)
        box(f"gridfin{i}_root", (0.008, 0.012, 0.02), (0.002, 0, 0), mat=c.dark, bevel=0.002, parent=g)
        place(g, (0, 0, 0.44), (0, 0, a))
    # Four landing legs, splayed out from housings on the booster, with braces and round feet.
    for i, (a, x, y) in enumerate(ring_of(4, r, a0=R(45))):
        ca, sa = math.cos(a), math.sin(a)
        g = group(f"housing{i}_g", root)
        box(f"housing{i}", (0.008, 0.016, 0.14), (0.002, 0, 0), mat=c.dark, bevel=0.003, parent=g)
        place(g, (x, y, 0.2), (0, 0, a))
        top = (ca * r * 1.02, sa * r * 1.02, 0.25)
        foot = (ca * (r + 0.085), sa * (r + 0.085), 0.012)
        pipe(f"leg{i}", top, foot, r=0.0065, mat=c.dark, parent=root)
        mid = ((top[0] + foot[0]) / 2, (top[1] + foot[1]) / 2, (top[2] + foot[2]) / 2)
        pipe(f"brace{i}", (ca * r * 1.02, sa * r * 1.02, 0.11), mid, r=0.0042, mat="sb_metal", parent=root)
        drum(f"foot{i}", 0.018, 0.01, 0.0, c.dark, root, x=foot[0], y=foot[1], verts=20, bevel=0.003)
    # The exhaust: a glowing flame, widest at the nozzle and tapering away, with a hotter core inside it.
    plume = empty("plume", (0, 0, 0.03), parent=root)
    cyl("plume_flame", 0.012, 0.3, (0, 0, 0.03 - 0.15), mat="rocket_flame", bevel=0.0, verts=24, parent=plume, r2=r * 0.6)
    cyl("plume_core", 0.006, 0.17, (0, 0, 0.03 - 0.085), mat="rocket_core", bevel=0.0, verts=20, parent=plume, r2=r * 0.4)
    sphere("plume_glow", r * 0.5, (0, 0, 0.03), mat="rocket_core", scale=(1, 1, 0.4), parent=plume, segments=16)


# ---------------------------------------------------------------------------------------------
# Drone Bay: a hangar dome with archways, the maintenance drones' landing spots round it, charging posts

DRONE = Colours("drone_bay", body="#f0f4f7", accent="#2ccf8f", dark="#1f3a3a", trim="#f2c14e", glass="#9fe3ff")


def landing_spot(name, x, y, z, root, c, r=0.085):
    drum(name, r, 0.02, z, c.dark, root, x=x, y=y, verts=32)
    torus(f"{name}_ring", r * 0.78, 0.006, (x, y, z + 0.021), mat=c.trim, parent=root)
    for k, (dx, w, l) in enumerate(((-r * 0.25, 0.012, r * 0.8), (r * 0.25, 0.012, r * 0.8))):
        box(f"{name}_h{k}", (w, l, 0.004), (x + dx, y, z + 0.022), mat=c.trim, bevel=0.0, parent=root)
    box(f"{name}_hbar", (r * 0.5, 0.012, 0.004), (x, y, z + 0.022), mat=c.trim, bevel=0.0, parent=root)


@building("drone_bay", 0.65)
def drone_bay(root, lv):
    c = DRONE
    drum("foot", 0.36, 0.04, 0.0, c.dark, root)
    hr = (0, 0.24, 0.27, 0.29, 0.3)[lv]
    drum("wall", hr + 0.02, 0.08, 0.04, c.body, root)
    seam("wall_seam", hr + 0.021, 0.1, root)
    cap_dome("hangar", hr, 0.12, c.body, root, height=0.75)
    band("hangar_band", hr * 0.98, 0.12 + hr * 0.75 * 0.25, c.accent, root, t=0.012)
    # Archways for the drones, evenly round the hangar.
    n = (0, 2, 3, 4, 4)[lv]
    for i, (a, x, y) in enumerate(ring_of(n, hr + 0.015, a0=0)):
        g = group(f"arch{i}_g", root)
        box(f"arch{i}", (0.03, 0.12, 0.1), (0, 0, 0.05), mat="sb_gunmetal", bevel=0.01, parent=g)
        cyl(f"arch{i}_top", 0.06, 0.03, (0, 0, 0.1), mat="sb_gunmetal", bevel=0.0, verts=24, rot=(0, R(90), 0), parent=g)
        torus(f"arch{i}_frame", 0.07, 0.008, (0.006, 0, 0.1), mat=c.accent, rot=(0, R(90), 0), parent=g)
        place(g, (x, y, 0.04), (0, 0, a))
    # Landing spots out from each archway on short arms.
    for i, (a, x, y) in enumerate(ring_of(n, 0.52)):
        arm(f"spot_arm{i}", a, hr, 0.46, 0.05, c.dark, root, t=0.025)
        landing_spot(f"spot{i}", x, y, 0.04, root, c)
        drum(f"charger{i}", 0.012, 0.1, 0.06, "sb_metal", root, x=x + math.cos(a + R(90)) * 0.1, y=y + math.sin(a + R(90)) * 0.1, verts=12)
        sphere(f"charger_lamp{i}", 0.014, (x + math.cos(a + R(90)) * 0.1, y + math.sin(a + R(90)) * 0.1, 0.165), mat=c.accent, parent=root,
               segments=10)
    top = 0.12 + hr * 0.75
    if lv >= 3:
        drum("cupola", 0.08, 0.05, top - 0.02, c.dark, root, verts=32)
        cap_dome("cupola_glass", 0.07, top + 0.03, c.glass, root, height=0.8)
    if lv == 4:
        spin = empty("spin_dish", (0, 0, top + 0.1), parent=root)
        drum("dish_mast", 0.012, 0.08, top + 0.08, "sb_metal", root, verts=12)
        kit.dish("dish", 0.07, 0.03, (0, 0, top + 0.17), mat=c.body, rot=(R(35), 0, 0), parent=spin)


# ---------------------------------------------------------------------------------------------
# Power Transmitter: a beam dish aimed at the sky on a turret, over a ring of capacitor banks

TX = Colours("transmitter", body="#f3eefb", accent="#c548e8", dark="#2a2050", trim="#58d8f0", glass="#e0c8ff")


@building("transmitter", 0.6)
def transmitter(root, lv):
    c = TX
    drum("foot", 0.3, 0.04, 0.0, c.dark, root)
    th = (0, 0.24, 0.28, 0.32, 0.36)[lv]
    drum("turret_base", 0.16, 0.08, 0.04, c.accent, root)
    grilles("turret_vent", 0.162, 0.08, 4, root, c.dark, slat="sb_metal", w=0.05, h=0.04, k=3, a0=R(45))
    drum("turret", 0.1, th - 0.08, 0.12, c.body, root)
    for k in range(3):
        seam(f"turret_seam{k}", 0.101, 0.12 + (th - 0.08) * (k + 1) / 4, root)
    dr = (0, 0.22, 0.26, 0.28, 0.3)[lv]
    spin = empty("spin_dish", (0, 0, 0.04 + th), parent=root)
    drum("dish_mount", 0.08, 0.04, 0.04 + th, c.dark, spin, verts=32)
    kit.dish("dish", dr, 0.12, (0, 0, 0.04 + th + 0.09), mat=c.body, parent=spin)
    torus("dish_rim", dr, 0.014, (0, 0, 0.04 + th + 0.15), mat=c.accent, parent=spin)
    for i, (a, x, y) in enumerate(ring_of(3, dr * 0.9, a0=R(90))):
        pipe(f"emitter_arm{i}", (x, y, 0.04 + th + 0.14), (0, 0, 0.04 + th + 0.32), r=0.007, mat="sb_metal", parent=spin)
    coil_stack("emitter", 0.035, 0.04 + th + 0.26, 0.04 + th + 0.38, 4, c.trim, c.dark, spin)
    # Capacitor banks round the turret.
    n = (0, 8, 10, 12, 14)[lv]
    for i, (a, x, y) in enumerate(ring_of(n, 0.24)):
        drum(f"cap{i}", 0.032, 0.13, 0.04, c.body, root, x=x, y=y, verts=20)
        band(f"cap_band{i}", 0.033, 0.12, c.accent, root, t=0.006, x=x, y=y)
        sphere(f"cap_top{i}", 0.02, (x, y, 0.175), mat="sb_metal", parent=root, segments=10)
    torus("cap_bus", 0.24, 0.008, (0, 0, 0.185), mat="sb_metal", parent=root)
    if lv >= 3:
        manifold("waveguide", 0.13, 0.15, 4, root, c.trim, t=0.012)
    if lv == 4:
        clamps("turret_clamp", 0.11, 0.04 + th * 0.8, 4, c.accent, root, size=0.026, a0=R(45))


# ---------------------------------------------------------------------------------------------
# Power Receiver: a field of tilted rectenna panels round a converter, cabled in

RX = Colours("receiver", body="#eef7ee", accent="#f2c14e", dark="#244a3a", trim="#58d8a0", glass="#2f5a4a")


@building("receiver", 0.75)
def receiver(root, lv):
    c = RX
    drum("foot", 0.2, 0.04, 0.0, c.dark, root)
    ch = (0, 0.18, 0.22, 0.26, 0.3)[lv]
    drum("converter", 0.14, ch, 0.04, c.body, root)
    grilles("converter_vent", 0.142, 0.04 + ch * 0.4, 4, root, c.accent, w=0.05, h=0.05, k=4, a0=R(45))
    cap_dome("converter_cap", 0.14, 0.04 + ch, c.dark, root, height=0.4)
    coil_stack("converter_coil", 0.05, 0.04 + ch + 0.04, 0.04 + ch + 0.16, 4, c.accent, c.dark, root)
    n = (0, 6, 8, 10, 12)[lv]
    for i, (a, x, y) in enumerate(ring_of(n, 0.47)):
        g = group(f"panel{i}_g", root)
        w = TAU * 0.47 / n * 0.86
        box(f"panel{i}", (0.24, w, 0.012), (0, 0, 0), mat=c.glass, bevel=0.003, parent=g)
        box(f"panel{i}_frame", (0.26, w + 0.02, 0.008), (0, 0, -0.008), mat=c.body, bevel=0.003, parent=g)
        for k in range(4):
            box(f"panel{i}_dipole{k}", (0.22, 0.006, 0.006), (0, -w * 0.38 + k * w * 0.25, 0.008), mat=c.accent, bevel=0.0, parent=g)
        place(g, (x, y, 0.12), (0, R(-30), a))
        drum(f"panel_post{i}", 0.015, 0.1, 0.0, c.dark, root, x=x, y=y, verts=12)
        pipe(f"panel_cable{i}", (math.cos(a) * 0.32, math.sin(a) * 0.32, 0.02), (math.cos(a) * 0.15, math.sin(a) * 0.15, 0.02), r=0.008, mat=c.dark,
             parent=root)
    if lv == 4:
        spin = empty("spin_dish", (0, 0, 0.04 + ch + 0.2), parent=root)
        kit.dish("dish", 0.1, 0.04, (0, 0, 0.04 + ch + 0.22), mat=c.body, rot=(R(25), 0, 0), parent=spin)


# ---------------------------------------------------------------------------------------------
# Research Lab: an observatory dome that turns, a telescope looking out of its slit, lab wings round it

LAB = Colours("lab", body="#f5f2fb", accent="#8b5cf6", dark="#2a2550", trim="#5ee0c8", glass="#bfe9ff")


@building("lab", 0.6)
def lab(root, lv):
    c = LAB
    dr = (0, 0.18, 0.2, 0.22, 0.24)[lv]
    drum("foot", dr + 0.06, 0.04, 0.0, c.dark, root)
    drum("drum", dr + 0.02, 0.12, 0.04, c.accent, root)
    window_strip("drum_win", dr + 0.022, 0.11, 0.035, 12, root, "sb_gunmetal", c.dark)
    spin = empty("spin_dome", (0, 0, 0.16), parent=root)
    cap_dome("dome", dr, 0.16, c.body, spin, height=0.95)
    g = group("slit_g", spin)
    box("slit", (0.06, dr * 1.1, dr * 0.8), (0, 0, 0), mat="sb_gunmetal", bevel=0.01, parent=g)
    place(g, (0, -dr * 0.4, 0.16 + dr * 0.6), (R(-35), 0, 0))
    pipe("scope", (0, 0, 0.16 + dr * 0.3), (0, -dr * 0.9, 0.16 + dr * 0.95), r=0.03, mat=c.body, parent=spin)
    torus("scope_ring", 0.032, 0.008, (0, -dr * 0.9, 0.16 + dr * 0.95), mat=c.accent, rot=(R(55), 0, 0), parent=spin)
    # Lab wings round it: rounded pods with windows, joined to the drum.
    n = (0, 2, 3, 4, 4)[lv]
    for i, (a, x, y) in enumerate(ring_of(n, dr + 0.2, a0=R(90))):
        drum(f"wing{i}", 0.1, 0.12, 0.0, c.body, root, x=x, y=y, verts=32)
        window_strip(f"wing_win{i}", 0.102, 0.08, 0.03, 6, root, "sb_gunmetal", c.dark, x=x, y=y)
        cap_dome(f"wing_roof{i}", 0.1, 0.12, c.accent, root, height=0.4, x=x, y=y)
        arm(f"wing_link{i}", a, dr, dr + 0.12, 0.08, c.body, root, t=0.05)
        if lv >= 3:
            drum(f"wing_mast{i}", 0.008, 0.08, 0.16, "sb_metal", root, x=x, y=y, verts=10)
            sphere(f"wing_dish{i}", 0.03, (x, y, 0.25), mat=c.body, scale=(1, 1, 0.4), parent=root, segments=16)
    if lv == 4:
        band("halo", dr + 0.08, 0.2, c.trim, root, t=0.012)
        clamps("halo_clamp", dr + 0.08, 0.2, 4, c.accent, root, size=0.026)


# ---------------------------------------------------------------------------------------------
# Radiator Fins (Mercury): tall fins standing out in a star round a coolant column, hot at their roots

RAD = Colours("radiator", body="#eef3f8", accent="#ff6b6b", dark="#26324a", trim="#7fd8f0", glass="#bfe9ff")


@building("radiator", 0.55)
def radiator(root, lv):
    c = RAD
    drum("foot", 0.18, 0.04, 0.0, c.dark, root)
    ch = (0, 0.42, 0.5, 0.56, 0.64)[lv]
    drum("column", 0.08, ch, 0.04, c.body, root)
    for k in range(4):
        band(f"column_band{k}", 0.082, 0.04 + ch * (k + 1) / 5, c.trim, root, t=0.008)
    cap_dome("column_cap", 0.08, 0.04 + ch, c.dark, root, height=0.6)
    n = (0, 6, 8, 10, 12)[lv]
    fh = ch * 0.85
    for i, (a, x, y) in enumerate(ring_of(n, 0.27)):
        g = group(f"fin{i}_g", root)
        box(f"fin{i}", (0.36, 0.014, fh), (0, 0, fh / 2), mat=c.body, bevel=0.004, parent=g)
        box(f"fin{i}_hot", (0.36, 0.016, fh * 0.18), (0, 0, fh * 0.09), mat=c.accent, bevel=0.004, parent=g)
        for k in range(3):
            box(f"fin{i}_chan{k}", (0.36, 0.018, 0.006), (0, 0, fh * (0.35 + 0.2 * k)), mat=c.trim, bevel=0.0, parent=g)
        box(f"fin{i}_edge", (0.02, 0.022, fh), (0.18, 0, fh / 2), mat=c.dark, bevel=0.006, parent=g)
        place(g, (x, y, 0.04), (0, 0, a))
    if lv >= 3:
        band("header", 0.45, 0.04 + fh, c.dark, root, t=0.012)
    if lv == 4:
        clamps("crown_clamp", 0.085, 0.04 + ch * 0.85, 4, c.accent, root, size=0.024, a0=R(45))


# ---------------------------------------------------------------------------------------------
# Lift Cell (Venus): buoyant envelopes tethered over a winch drum, holding the floating base up

LIFT = Colours("lift_cell", body="#fff5f8", accent="#ff7fb0", dark="#3a2550", trim="#ffd23f", glass="#ffe0ec")


def envelope(name, x, y, z, r, root, c):
    bob = empty(f"bob_{name}", (x, y, z), parent=root)
    sphere(name, r, (x, y, z), mat=c.body, scale=(1, 1, 0.85), parent=bob)
    for k in range(6):
        g = group(f"{name}_gore{k}_g", bob)
        torus(f"{name}_gore{k}", r * 1.003, 0.004, (0, 0, 0), mat=c.accent, rot=(R(90), 0, 0), parent=g)
        place(g, (x, y, z), (0, 0, TAU * k / 12))
    band(f"{name}_belt", r, z, c.dark, bob, t=max(0.008, r * 0.04), x=x, y=y)
    drum(f"{name}_valve", r * 0.16, 0.03, z + r * 0.85 - 0.01, c.accent, bob, x=x, y=y, verts=16)
    drum(f"{name}_basket", r * 0.25, 0.05, z - r * 0.85 - 0.05, c.dark, bob, x=x, y=y, verts=20)


@building("lift_cell", 0.6)
def lift_cell(root, lv):
    c = LIFT
    drum("foot", 0.3, 0.04, 0.0, c.dark, root)
    drum("winch", 0.18, 0.1, 0.04, c.accent, root)
    grilles("winch_vent", 0.182, 0.09, 4, root, c.dark, slat="sb_metal", w=0.05, h=0.04, k=3, a0=R(45))
    drum("winch_top", 0.15, 0.03, 0.14, c.body, root)
    spots = {1: [(0, 0, 0.26)], 2: [(0, 0, 0.3)], 3: [(math.cos(a) * 0.18, math.sin(a) * 0.18, 0.18) for a in (R(90), R(210), R(330))],
             4: [(0, 0, 0.26)] + [(math.cos(a) * 0.32, math.sin(a) * 0.32, 0.15) for a in (R(90), R(210), R(330))]}[lv]
    for k, (x, y, r) in enumerate(spots):
        z = 0.62 + r + 0.05 * lv - (0.12 if (lv == 4 and k > 0) else 0)
        envelope(f"cell{k}", x, y, z, r, root, c)
        bz = z - r * 0.85 - 0.05
        for i, (a, tx, ty) in enumerate(ring_of(3, 0.06)):
            pipe(f"tether{k}_{i}", (tx * (1.5 if (x or y) else 1), ty * (1.5 if (x or y) else 1), 0.17), (x + tx * 0.6, y + ty * 0.6, bz),
                 r=0.004, mat="sb_metal", parent=root)
    if lv >= 2:
        clamps("winch_clamp", 0.19, 0.08, 4, c.trim, root, a0=R(45))
    if lv >= 3:
        for i, (a, x, y) in enumerate(ring_of(3, 0.26, a0=R(30))):
            drum(f"bottle{i}", 0.035, 0.14, 0.04, c.body, root, x=x, y=y, verts=16)
            cap_dome(f"bottle_cap{i}", 0.034, 0.18, c.accent, root, height=0.6, x=x, y=y)
