"""The game's icons, as little 3D models in the same toy style as the buildings: every material, the three kinds of
research, power, upkeep and the other things the HUD shows, the buttons, and a picture of every building (for the
build tray and the tech tree). Rendered with Cycles on a transparent background.

    venv/bin/python tools/models/ui_icons.py [names...]   # -> app/src/main/res/drawable-nodpi/icon_*.png, thumb_*.png
"""
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import bpy  # noqa: E402
import bmesh  # noqa: E402  (importable once bpy is)
from mathutils import Vector  # noqa: E402

import kit  # noqa: E402
from kit import box, cyl, sphere, torus, pipe, ico, dome  # noqa: E402

OUT = os.path.join(HERE, "..", "..", "app", "src", "main", "res", "drawable-nodpi")
R = math.radians

kit.PALETTE.update({
    "icon_water": ("#3c9dff", 0.0, 0.06, 0.35),
    "icon_ice": ("#cdeeff", 0.0, 0.08, 0.25),
    "icon_metal": ("#c9d1dc", 0.9, 0.22, 0),
    "icon_metal_dark": ("#8c95a3", 0.9, 0.3, 0),
    "icon_he3": ("#ff7ad0", 0.0, 0.2, 2.5),
    "icon_argon": ("#c9b2ff", 0.0, 0.1, 1.6),
    "icon_glass": ("#e8f4ff", 0.0, 0.05, 0.1),
    "icon_red": ("#ff4d4d", 0.0, 0.3, 1.2),
    "icon_bolt": ("#ffc21a", 0.0, 0.3, 0.25),
    "icon_gold": ("#ffb21f", 0.3, 0.25, 0.35),
    "icon_gold_glow": ("#ffcf4a", 0.0, 0.3, 1.2),
    "icon_flask": ("#a77bff", 0.0, 0.1, 0.9),
    "icon_green": ("#58d68d", 0.0, 0.35, 0),
    "icon_blue": ("#3d7be0", 0.0, 0.35, 0),
    "icon_page": ("#fbf7ee", 0.0, 0.6, 0),
    "icon_wood": ("#b07a4a", 0.0, 0.6, 0),
    "icon_moon": ("#dfe6ff", 0.0, 0.5, 0.6),
    "silicon": ("#7d8db0", 0.85, 0.16, 0),
    "wafer": ("#3552b8", 0.6, 0.1, 0.15),
})


def bolt(name, mat="icon_bolt", depth=0.16):
    """A lightning bolt, extruded from its outline."""
    pts = [(0.12, 0.62), (-0.26, 0.02), (-0.02, 0.02), (-0.14, -0.62), (0.28, 0.06), (0.03, 0.06), (0.2, 0.62)]
    mesh = bpy.data.meshes.new(name)
    bm = bmesh.new()
    verts = [bm.verts.new((x, 0, y)) for x, y in pts]
    face = bm.faces.new(verts)
    ext = bmesh.ops.extrude_face_region(bm, geom=[face])
    for v in [e for e in ext["geom"] if isinstance(e, bmesh.types.BMVert)]:
        v.co.y += depth
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bm.to_mesh(mesh)
    bm.free()
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.scene.collection.objects.link(obj)
    obj.location = (0, -depth / 2, 0)
    obj.data.materials.append(kit.material(mat))
    mod = obj.modifiers.new("bevel", "BEVEL")
    mod.width = 0.025
    mod.segments = 3
    return obj


def crescent(name):
    """A crescent moon: a ball with a bite taken out of it, the bite to one side as the camera sees it."""
    a = sphere(name, 0.45, (0, 0, 0), mat="icon_moon", segments=48)
    right = Vector((math.cos(R(35)), math.sin(R(35)), 0))
    cut = sphere(name + "_cut", 0.4, tuple(right * 0.3 + Vector((0, 0, 0.14))), mat="icon_moon", segments=48)
    mod = a.modifiers.new("bite", "BOOLEAN")
    mod.operation = "DIFFERENCE"
    mod.object = cut
    cut.hide_render = True
    return a


# ---- materials ----

def regolith():
    # A heap of grey rocks and pebbles.
    dome("mound", 0.5, (0, 0, 0), mat="regolith", height=0.3)
    for i, (x, y, z, r) in enumerate([(-0.2, -0.15, 0.2, 0.2), (0.2, -0.2, 0.15, 0.17), (0.02, 0.1, 0.3, 0.22),
                                      (0.3, 0.15, 0.1, 0.13), (-0.32, 0.15, 0.08, 0.12), (-0.02, -0.38, 0.06, 0.1),
                                      (0.1, -0.05, 0.42, 0.13)]):
        ico(f"rock{i}", r, (x, y, z), mat="regolith_dark" if i % 2 else "regolith", subdiv=1, rot=(i * 0.7, i * 0.3, i))


def ice():
    for i, (x, y, h, tilt) in enumerate([(0, 0, 0.75, 0), (-0.22, 0.08, 0.5, -18), (0.2, -0.05, 0.55, 16), (0.05, -0.22, 0.38, 8)]):
        cyl(f"crystal{i}", 0.13, h, (x, y, h / 2), mat="icon_ice", verts=6, bevel=0.01, rot=(R(tilt * 0.4), R(tilt), 0), r2=0.04)


def water():
    sphere("drop", 0.36, (0, 0, 0.36), mat="icon_water", segments=48)
    cyl("tip", 0.355, 0.5, (0, 0, 0.83), mat="icon_water", verts=48, bevel=0.0, r2=0.0)
    sphere("shine", 0.07, (-0.14, -0.28, 0.5), mat="icon_glass", segments=16)


def metal():
    for i, (x, y, z) in enumerate([(-0.2, 0, 0.1), (0.2, 0, 0.1), (0, 0, 0.3)]):
        o = cyl(f"ingot{i}", 0.26, 0.2, (x, y, z), mat="icon_metal", verts=4, bevel=0.02, r2=0.19, rot=(0, 0, R(45)))
        o.scale = (1.0, 1.7, 1.0)
        o.rotation_euler = (0, 0, R(45))


def helium3():
    cyl("he3_glow", 0.2, 0.56, (0, 0, 0.42), mat="icon_he3", verts=32, bevel=0.0)
    for z in (0.12, 0.72):
        cyl(f"he3_cap{z}", 0.24, 0.12, (0, 0, z), mat="hull", verts=32, bevel=0.03)
    for z in (0.3, 0.54):
        torus(f"he3_ring{z}", 0.21, 0.02, (0, 0, z), mat="icon_metal")
    cyl("he3_valve", 0.07, 0.1, (0, 0, 0.82), mat="icon_metal_dark", verts=16)


def fuel():
    cyl("tank", 0.3, 0.6, (0, 0, 0.42), mat="orange", verts=40, bevel=0.06)
    sphere("tank_top", 0.3, (0, 0, 0.72), mat="orange", scale=(1, 1, 0.45))
    torus("band", 0.305, 0.03, (0, 0, 0.32), mat="dark")
    torus("band2", 0.305, 0.03, (0, 0, 0.56), mat="dark")
    cyl("nozzle", 0.06, 0.12, (0, 0, 0.9), mat="icon_metal", verts=16)
    box("stripe", (0.02, 0.2, 0.12), (0, -0.3, 0.44), mat="yellow", bevel=0.005)


def carbon():
    for i, (x, y, z, r) in enumerate([(-0.17, 0, 0.1, 0), (0.17, 0.02, 0.1, 6), (0, -0.01, 0.3, -8)]):
        box(f"brick{i}", (0.32, 0.5, 0.2), (x, y, z), mat="carbon", bevel=0.03, rot=(0, 0, R(r)))
    box("sheen", (0.3, 0.46, 0.01), (0, -0.01, 0.405), mat="carbon_sheet", bevel=0.005, rot=(0, 0, R(-8)))


def silicon():
    cyl("wafer", 0.4, 0.04, (0.05, 0.05, 0.1), mat="wafer", verts=48, bevel=0.01, rot=(R(12), R(-8), 0))
    cyl("ingot", 0.13, 0.62, (-0.18, -0.1, 0.35), mat="silicon", verts=32, bevel=0.03)
    cyl("ingot_tip", 0.13, 0.12, (-0.18, -0.1, 0.72), mat="silicon", verts=32, bevel=0.0, r2=0.03)


def argon():
    cyl("bottle", 0.22, 0.55, (0, 0, 0.32), mat="icon_argon", verts=40, bevel=0.05)
    sphere("bottle_top", 0.22, (0, 0, 0.6), mat="icon_argon", scale=(1, 1, 0.6))
    cyl("neck", 0.07, 0.12, (0, 0, 0.78), mat="icon_metal", verts=16)
    box("valve", (0.18, 0.06, 0.06), (0, 0, 0.85), mat="icon_metal_dark", bevel=0.01)
    torus("ring", 0.225, 0.02, (0, 0, 0.2), mat="icon_metal")


# ---- research ----

def bits():
    box("cube", (0.6, 0.6, 0.6), (0, 0, 0.3), mat="bits", bevel=0.06)
    for i, (x, y, z, sx, sy, sz) in enumerate([
        (-0.31, -0.08, 0.38, 0.01, 0.28, 0.03), (-0.31, 0.06, 0.2, 0.01, 0.03, 0.22), (-0.31, -0.18, 0.18, 0.01, 0.18, 0.03),
        (0.08, -0.31, 0.4, 0.3, 0.01, 0.03), (-0.1, -0.31, 0.22, 0.03, 0.01, 0.22), (0.12, -0.31, 0.16, 0.22, 0.01, 0.03),
        (0.02, 0.0, 0.61, 0.32, 0.03, 0.01), (-0.12, 0.1, 0.61, 0.03, 0.22, 0.01)]):
        box(f"trace{i}", (sx, sy, sz), (x, y, z), mat="glow_bits", bevel=0.004)
    for i, (x, y, z) in enumerate([(-0.31, 0.06, 0.38), (0.08, -0.31, 0.22), (0.14, 0.1, 0.61)]):
        sphere(f"node{i}", 0.04, (x, y, z), mat="glow_bits", segments=12)


def sparks():
    sphere("orb", 0.34, (0, 0, 0.45), mat="icon_gold_glow", segments=48)
    torus("ring", 0.5, 0.035, (0, 0, 0.45), mat="icon_gold", rot=(R(70), R(20), 0))
    for i in range(3):
        a = R(120 * i + 30)
        sphere(f"spark{i}", 0.05, (0.48 * math.cos(a), 0.48 * math.sin(a) * 0.35, 0.45 + 0.46 * math.sin(a)), mat="icon_gold_glow", segments=12)


def proofs():
    cyl("gem_top", 0.32, 0.36, (0, 0, 0.62), mat="proofs", verts=6, bevel=0.01, r2=0.0)
    cyl("gem_bottom", 0.32, 0.5, (0, 0, 0.19), mat="proofs", verts=6, bevel=0.01, r2=0.0, rot=(R(180), 0, 0))
    cyl("gem_glow", 0.2, 0.2, (0, 0, 0.44), mat="glow_proofs", verts=6, bevel=0.0)


# ---- the HUD and buttons ----

def power():
    bolt("bolt")


def battery():
    cyl("cell", 0.26, 0.7, (0, 0, 0.35), mat="hull", verts=40, bevel=0.05)
    cyl("charge", 0.265, 0.36, (0, 0, 0.27), mat="glow_bits", verts=40, bevel=0.0)
    cyl("terminal", 0.09, 0.08, (0, 0, 0.74), mat="icon_metal", verts=20)
    torus("rim", 0.262, 0.015, (0, 0, 0.45), mat="dark")


def upkeep():
    # A cog with a spanner across it: spare parts and repairs.
    cyl("cog", 0.3, 0.14, (0, 0, 0.07), mat="icon_metal", verts=48, bevel=0.02)
    cyl("cog_hole", 0.1, 0.16, (0, 0, 0.07), mat="dark", verts=24, bevel=0.0)
    for i in range(8):
        a = R(45 * i)
        box(f"tooth{i}", (0.1, 0.12, 0.13), (0.34 * math.cos(a), 0.34 * math.sin(a), 0.07), mat="icon_metal", bevel=0.015,
            rot=(0, 0, a))
    box("spanner", (0.1, 0.8, 0.06), (0.0, 0.0, 0.2), mat="orange", bevel=0.025, rot=(0, 0, R(-40)))
    torus("spanner_head", 0.11, 0.04, (0.26, 0.31, 0.2), mat="orange", rot=(0, 0, 0))


def heat():
    cyl("tube", 0.09, 0.7, (0, 0, 0.5), mat="icon_glass", verts=24, bevel=0.03)
    cyl("column", 0.045, 0.5, (0, 0, 0.42), mat="icon_red", verts=16, bevel=0.0)
    sphere("bulb", 0.16, (0, 0, 0.14), mat="icon_red", segments=32)
    for i in range(4):
        box(f"tick{i}", (0.06, 0.01, 0.015), (0.11, -0.05, 0.4 + 0.12 * i), mat="dark", bevel=0.002)


def lift():
    sphere("envelope", 0.4, (0, 0, 0.65), mat="envelope", scale=(1, 1, 1.1))
    for i in range(4):
        a = R(90 * i + 45)
        pipe(f"line{i}", (0.25 * math.cos(a), 0.25 * math.sin(a), 0.36), (0.1 * math.cos(a), 0.1 * math.sin(a), 0.1),
             r=0.008, mat="dark")
    torus("band", 0.41, 0.03, (0, 0, 0.65), mat="envelope_band")
    box("basket", (0.2, 0.2, 0.14), (0, 0, 0.06), mat="icon_wood", bevel=0.02)


def day():
    sphere("sun", 0.3, (0, 0, 0.45), mat="icon_gold_glow", segments=48)
    for i in range(8):
        a = R(45 * i)
        cyl(f"ray{i}", 0.05, 0.16, (0.45 * math.cos(a), 0, 0.45 + 0.45 * math.sin(a)), mat="icon_gold", verts=12, bevel=0.0,
            r2=0.0, rot=(0, R(90) - a, 0))


def night():
    crescent("moon")


def build():
    # A hammer.
    cyl("handle", 0.05, 0.8, (0, 0, 0.4), mat="icon_wood", verts=16, bevel=0.02, rot=(0, R(35), 0))
    box("head", (0.42, 0.16, 0.16), (0.24, 0, 0.73), mat="icon_metal", bevel=0.03, rot=(0, R(35), 0))


def research():
    # A flask of glowing liquid.
    sphere("flask", 0.32, (0, 0, 0.32), mat="icon_flask", segments=40)
    torus("flask_rim", 0.24, 0.025, (0, 0, 0.5), mat="icon_glass")
    sphere("bubble", 0.05, (-0.1, -0.27, 0.36), mat="icon_glass", segments=12)
    sphere("bubble2", 0.03, (0.06, -0.3, 0.24), mat="icon_glass", segments=12)
    cyl("neck", 0.1, 0.32, (0, 0, 0.74), mat="icon_glass", verts=24, bevel=0.02)
    cyl("stopper", 0.11, 0.08, (0, 0, 0.93), mat="icon_wood", verts=24, bevel=0.02)


def worldmap():
    sphere("planet", 0.36, (0, 0, 0.45), mat="icon_blue", segments=48)
    sphere("land", 0.2, (-0.12, -0.24, 0.55), mat="icon_green", scale=(1, 0.6, 0.8), segments=24)
    torus("orbit", 0.56, 0.025, (0, 0, 0.45), mat="sparks", rot=(R(72), R(15), 0))


def study():
    # An open book.
    for side in (-1, 1):
        box(f"cover{side}", (0.4, 0.55, 0.03), (side * 0.21, 0, 0.06), mat="icon_blue", bevel=0.01, rot=(0, R(-side * 10), 0))
        box(f"pages{side}", (0.37, 0.5, 0.06), (side * 0.2, 0, 0.11), mat="icon_page", bevel=0.01, rot=(0, R(-side * 10), 0))
        for k in range(3):
            box(f"line{side}{k}", (0.24, 0.02, 0.005), (side * 0.2, -0.12 + 0.11 * k, 0.145 + 0.01), mat="dark", bevel=0.002,
                rot=(0, R(-side * 10), 0))


ICONS = {
    "regolith": regolith, "ice": ice, "water": water, "metal": metal, "helium3": helium3, "fuel": fuel, "carbon": carbon,
    "silicon": silicon, "argon": argon,
    "bits": bits, "sparks": sparks, "proofs": proofs,
    "power": power, "battery": battery, "upkeep": upkeep, "heat": heat, "lift": lift, "day": day, "night": night,
    "build": build, "research": research, "map": worldmap, "study": study,
}

# Buildings shown finished (great projects) rather than at their first stage.
FINISHED = {"mass_driver", "helios", "sky_foundry", "data_core", "shipyard", "ring_station"}


def frame_and_render(path, size, samples):
    scene = bpy.context.scene
    objs = [o for o in scene.objects if o.type == "MESH" and not o.hide_render]
    bpy.context.view_layer.update()
    lo = Vector((1e9, 1e9, 1e9))
    hi = Vector((-1e9, -1e9, -1e9))
    for o in objs:
        for c in o.bound_box:
            w = o.matrix_world @ Vector(c)
            lo = Vector((min(lo.x, w.x), min(lo.y, w.y), min(lo.z, w.z)))
            hi = Vector((max(hi.x, w.x), max(hi.y, w.y), max(hi.z, w.z)))
    centre = (lo + hi) / 2
    radius = (hi - lo).length / 2
    scene.render.engine = "CYCLES"
    scene.cycles.samples = samples
    scene.cycles.use_denoising = True
    scene.render.film_transparent = True
    scene.render.resolution_x = scene.render.resolution_y = size
    scene.view_settings.view_transform = "AgX"
    scene.view_settings.look = "AgX - Punchy"
    w = bpy.data.worlds.new("space")
    w.use_nodes = True
    w.node_tree.nodes["Background"].inputs["Color"].default_value = (0.62, 0.66, 0.8, 1)
    w.node_tree.nodes["Background"].inputs["Strength"].default_value = 0.75
    scene.world = w
    ld = bpy.data.lights.new("sun", "SUN")
    ld.energy, ld.angle = 4.0, 0.1
    sun = bpy.data.objects.new("sun", ld)
    scene.collection.objects.link(sun)
    sun.rotation_euler = (math.radians(40), math.radians(-25), math.radians(30))
    rim = bpy.data.lights.new("rim", "SUN")
    rim.energy = 1.5
    rim_o = bpy.data.objects.new("rim", rim)
    scene.collection.objects.link(rim_o)
    rim_o.rotation_euler = (math.radians(-60), math.radians(30), math.radians(200))
    cd = bpy.data.cameras.new("cam")
    cd.type = "ORTHO"
    cd.ortho_scale = radius * 2 * 1.04
    cam = bpy.data.objects.new("cam", cd)
    scene.collection.objects.link(cam)
    d = Vector((math.cos(math.radians(28)) * math.sin(math.radians(35)), -math.cos(math.radians(28)) * math.cos(math.radians(35)),
                math.sin(math.radians(28))))
    cam.location = centre + d * (radius * 4 + 5)
    cam.rotation_mode = "QUATERNION"
    cam.rotation_quaternion = (-d).to_track_quat("-Z", "Y")
    cd.clip_end = radius * 10 + 20
    scene.camera = cam
    scene.render.filepath = path
    bpy.ops.render.render(write_still=True)


def main():
    os.makedirs(OUT, exist_ok=True)
    only = set(sys.argv[1:])
    for name, make in ICONS.items():
        if only and name not in only and "icons" not in only:
            continue
        kit.reset()
        make()
        frame_and_render(os.path.join(OUT, f"icon_{name}.png"), 192, 48)
        print("icon:", name, flush=True)
    if only and "thumbs" not in only and not any(n.startswith("thumb_") for n in only):
        return
    import build_models  # noqa: E402  (the building builders and their textures)
    from buildings import BUILDINGS  # noqa: E402
    for name in BUILDINGS:
        if only and "thumbs" not in only and f"thumb_{name}" not in only:
            continue
        kit.reset()
        build_models.make_textures()
        build_models.build(name, 3 if name in FINISHED else 1)
        frame_and_render(os.path.join(OUT, f"thumb_{name}.png"), 256, 40)
        print("thumb:", name, flush=True)


if __name__ == "__main__":
    main()
