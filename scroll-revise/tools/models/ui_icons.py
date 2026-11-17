"""The game's icons, as little 3D models in the same toy style as the buildings: every material, the three kinds of
research, power, upkeep and the other things the HUD shows, the buttons, and a picture of every building (for the
build tray and the tech tree). Each has its own textures (rock grain, carbon weave, a wafer's grid of chips, craters,
swirling plasma) and sits on a soft contact shadow. Rendered with Cycles on a transparent background.

    venv/bin/python tools/models/ui_icons.py [icons | thumbs | name...]
        # -> app/src/main/res/drawable-nodpi/icon_*.png and thumb_*.png (256 px)
"""
import math
import os
import random
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import bpy  # noqa: E402
import bmesh  # noqa: E402  (importable once bpy is)
from mathutils import Euler, Vector  # noqa: E402

import kit  # noqa: E402
from kit import box, cyl, sphere, torus, pipe, ico, label, srgb  # noqa: E402

OUT = os.path.join(HERE, "..", "..", "app", "src", "main", "res", "drawable-nodpi")
R = math.radians

# The camera: the same three-quarter view as the buildings.
ELEV, AZIM = 28.0, 35.0
TOWARD_CAMERA = Vector((math.cos(R(ELEV)) * math.sin(R(AZIM)), -math.cos(R(ELEV)) * math.cos(R(AZIM)), math.sin(R(ELEV))))
SCREEN_RIGHT = Vector((math.cos(R(AZIM)), math.sin(R(AZIM)), 0)).normalized()
SCREEN_UP = (-TOWARD_CAMERA).cross(SCREEN_RIGHT).normalized() * -1
if SCREEN_UP.z < 0:
    SCREEN_UP = -SCREEN_UP
FRONT = Vector((TOWARD_CAMERA.x, TOWARD_CAMERA.y, 0)).normalized()  # the side of a thing that faces you


def rotated(v, rot):
    v = Vector(v)
    v.rotate(Euler(rot))
    return v


# ---------------------------------------------------------------------------------------------
# Materials

def _register(name, m):
    kit._materials[name] = m
    return name


def plain(name, colour, metallic=0.0, rough=0.4, emit=0.0, coat=0.0):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    b = m.node_tree.nodes["Principled BSDF"]
    b.inputs["Base Color"].default_value = srgb(colour)
    b.inputs["Metallic"].default_value = metallic
    b.inputs["Roughness"].default_value = rough
    b.inputs["Coat Weight"].default_value = coat
    b.inputs["Coat Roughness"].default_value = 0.05
    if emit:
        b.inputs["Emission Color"].default_value = srgb(colour)
        b.inputs["Emission Strength"].default_value = emit
    return _register(name, m)


def _nodes(name):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    return m, nt, nt.nodes["Principled BSDF"]


def _coords(nt, scale=(1, 1, 1)):
    tc = nt.nodes.new("ShaderNodeTexCoord")
    mp = nt.nodes.new("ShaderNodeMapping")
    mp.inputs["Scale"].default_value = scale
    nt.links.new(tc.outputs["Object"], mp.inputs["Vector"])
    return mp.outputs["Vector"]


def _ramp(nt, fac, stops):
    r = nt.nodes.new("ShaderNodeValToRGB")
    els = r.color_ramp.elements
    while len(els) < len(stops):
        els.new(0.5)
    for el, (pos, colour) in zip(els, stops):
        el.position = pos
        el.color = srgb(colour)
    nt.links.new(fac, r.inputs["Fac"])
    return r.outputs["Color"]


def _bump(nt, b, height, strength=0.5, distance=0.03):
    bump = nt.nodes.new("ShaderNodeBump")
    bump.inputs["Strength"].default_value = strength
    bump.inputs["Distance"].default_value = distance
    nt.links.new(height, bump.inputs["Height"])
    nt.links.new(bump.outputs["Normal"], b.inputs["Normal"])


def _noise(nt, vec, scale, detail=6.0, rough=0.55):
    n = nt.nodes.new("ShaderNodeTexNoise")
    n.inputs["Scale"].default_value = scale
    n.inputs["Detail"].default_value = detail
    n.inputs["Roughness"].default_value = rough
    nt.links.new(vec, n.inputs["Vector"])
    return n.outputs["Fac"]


def rock(name, dark, light, scale=5.0):
    """Mottled rock with a gritty surface."""
    m, nt, b = _nodes(name)
    v = _coords(nt)
    nt.links.new(_ramp(nt, _noise(nt, v, scale), [(0.3, dark), (0.7, light)]), b.inputs["Base Color"])
    _bump(nt, b, _noise(nt, v, 28.0, 10), 0.7, 0.02)
    b.inputs["Roughness"].default_value = 0.88
    return _register(name, m)


def glowing(name, deep, bright, strength=3.0, scale=4.0):
    """A glow that swirls between two colours (plasma, gas, liquid)."""
    m, nt, b = _nodes(name)
    v = _coords(nt, (1, 1, 2.5))
    col = _ramp(nt, _noise(nt, v, scale, 4, 0.6), [(0.35, deep), (0.75, bright)])
    nt.links.new(col, b.inputs["Base Color"])
    nt.links.new(col, b.inputs["Emission Color"])
    b.inputs["Emission Strength"].default_value = strength
    b.inputs["Roughness"].default_value = 0.2
    b.inputs["Coat Weight"].default_value = 1.0
    return _register(name, m)


def weave(name):
    """Carbon fibre: a tight two-tone checker weave under a glossy coat."""
    m, nt, b = _nodes(name)
    v = _coords(nt)
    ck = nt.nodes.new("ShaderNodeTexChecker")
    ck.inputs["Scale"].default_value = 22.0
    ck.inputs["Color1"].default_value = srgb("#2a2d35")
    ck.inputs["Color2"].default_value = srgb("#111217")
    nt.links.new(v, ck.inputs["Vector"])
    nt.links.new(ck.outputs["Color"], b.inputs["Base Color"])
    _bump(nt, b, ck.outputs["Fac"], 0.25, 0.01)
    b.inputs["Metallic"].default_value = 0.35
    b.inputs["Roughness"].default_value = 0.35
    b.inputs["Coat Weight"].default_value = 1.0
    return _register(name, m)


def wafer(name):
    """A silicon wafer: a grid of chips with fine gold lines between them, and a blue-violet sheen."""
    m, nt, b = _nodes(name)
    v = _coords(nt)
    br = nt.nodes.new("ShaderNodeTexBrick")
    br.offset = 0.0
    br.squash = 1.0
    br.inputs["Scale"].default_value = 9.0
    br.inputs["Mortar Size"].default_value = 0.035
    br.inputs["Brick Width"].default_value = 0.5
    br.inputs["Row Height"].default_value = 0.5
    br.inputs["Color1"].default_value = srgb("#3a5fd6")
    br.inputs["Color2"].default_value = srgb("#6a3fd0")
    br.inputs["Mortar"].default_value = srgb("#d9b25c")
    nt.links.new(v, br.inputs["Vector"])
    nt.links.new(br.outputs["Color"], b.inputs["Base Color"])
    b.inputs["Metallic"].default_value = 0.7
    b.inputs["Roughness"].default_value = 0.18
    b.inputs["Coat Weight"].default_value = 0.6
    return _register(name, m)


def cratered(name, light, dark):
    """A pale moon, pocked with craters."""
    m, nt, b = _nodes(name)
    v = _coords(nt)
    vor = nt.nodes.new("ShaderNodeTexVoronoi")
    vor.inputs["Scale"].default_value = 5.0
    nt.links.new(v, vor.inputs["Vector"])
    col = _ramp(nt, vor.outputs["Distance"], [(0.05, dark), (0.35, light)])
    nt.links.new(col, b.inputs["Base Color"])
    nt.links.new(col, b.inputs["Emission Color"])
    b.inputs["Emission Strength"].default_value = 0.35
    _bump(nt, b, vor.outputs["Distance"], 0.5, 0.04)
    b.inputs["Roughness"].default_value = 0.7
    return _register(name, m)


def earth(name):
    """Blue sea and green land, from noise."""
    m, nt, b = _nodes(name)
    v = _coords(nt)
    col = _ramp(nt, _noise(nt, v, 2.2, 6, 0.5), [(0.48, "#2f6fe0"), (0.52, "#4fc06a"), (0.68, "#d8c27a")])
    nt.links.new(col, b.inputs["Base Color"])
    b.inputs["Roughness"].default_value = 0.35
    b.inputs["Coat Weight"].default_value = 0.6
    return _register(name, m)


def brushed(name, colour, rough=0.22):
    """Polished metal with fine brush marks."""
    m, nt, b = _nodes(name)
    v = _coords(nt, (1, 30, 1))
    b.inputs["Base Color"].default_value = srgb(colour)
    b.inputs["Metallic"].default_value = 1.0
    b.inputs["Roughness"].default_value = rough
    _bump(nt, b, _noise(nt, v, 40.0, 2), 0.08, 0.005)
    return _register(name, m)


def make_materials():
    rock("m_rock", "#6d6b68", "#a6a39e")
    rock("m_rock_dark", "#4f4c4a", "#7c7873")
    rock("m_rock_warm", "#6e655c", "#a89c8e")
    plain("m_ice", "#bfe8ff", rough=0.06, coat=1.0, emit=0.15)
    plain("m_ice_deep", "#6cc4ff", rough=0.08, coat=1.0, emit=0.25)
    plain("m_frost", "#ffffff", rough=0.3, emit=1.5)
    plain("m_water", "#2f8dff", rough=0.03, coat=1.0, emit=0.12)
    plain("m_white_glint", "#ffffff", rough=0.1, emit=2.0)
    brushed("m_silver", "#d6dce5")
    brushed("m_steel", "#9aa3b0", 0.32)
    brushed("m_gold", "#ffbf3a", 0.2)
    glowing("m_he3", "#d83aa8", "#ffb3ec", 3.5)
    glowing("m_argon", "#7a5cff", "#e3d6ff", 2.4)
    glowing("m_flask", "#7b3dff", "#e0c4ff", 2.2, 3.0)
    glowing("m_core", "#ff8a00", "#ffd04a", 2.2, 3.0)
    plain("m_cyan_glow", "#56f0ff", rough=0.3, emit=5.0)
    plain("m_violet_glow", "#c2a4ff", rough=0.3, emit=4.0)
    plain("m_gold_glow", "#ffd36a", rough=0.3, emit=4.0)
    plain("m_green_glow", "#5dff9c", rough=0.3, emit=4.0)
    plain("m_red_glow", "#ff4040", rough=0.25, emit=1.2, coat=1.0)
    plain("m_white", "#f3f1ea", rough=0.35)
    plain("m_cream", "#f6efe0", rough=0.45)
    plain("m_navy", "#1b2440", rough=0.3, coat=0.8)
    plain("m_teal", "#1fb7c9", rough=0.25, coat=0.8)
    plain("m_violet", "#8d63ff", rough=0.12, coat=1.0, emit=0.4)
    plain("m_violet_dark", "#5b33c9", rough=0.12, coat=1.0, emit=0.3)
    plain("m_orange", "#ff7a2a", rough=0.32, coat=0.6)
    plain("m_orange_dark", "#c4531c", rough=0.35)
    plain("m_yellow", "#ffbf00", rough=0.28, coat=0.8)
    plain("m_lavender", "#b8a2f5", rough=0.25, coat=0.9)
    plain("m_dark", "#2c313c", rough=0.45)
    plain("m_black", "#14161b", rough=0.4)
    plain("m_glass", "#e9f5ff", rough=0.04, coat=1.0, emit=0.08)
    plain("m_red", "#e8434d", rough=0.3, coat=0.6)
    plain("m_blue", "#2e63d9", rough=0.35, coat=0.4)
    plain("m_page", "#fbf8f0", rough=0.6)
    plain("m_wood", "#b9804a", rough=0.6)
    plain("m_wood_dark", "#8a5a30", rough=0.65)
    plain("m_rubber", "#22252b", rough=0.75)
    plain("m_star", "#fff3c4", rough=0.3, emit=6.0)
    # The three epic materials (from asteroids).
    plain("m_axiomite", "#c45cff", rough=0.04, coat=1.0, emit=1.1)
    plain("m_axiomite_dark", "#7a2fd6", rough=0.05, coat=1.0, emit=0.7)
    plain("m_magenta_glow", "#ff8af2", rough=0.3, emit=5.0)
    glowing("m_quantium", "#ff6a00", "#fff3b0", 4.5, 3.5)
    plain("m_logicite", "#14b8d6", rough=0.04, coat=1.0, emit=0.6)
    plain("m_logicite_dark", "#0b4f6b", rough=0.08, coat=1.0, emit=0.3)
    # The newer materials: components (brass and steel), titanium, lithium and platinum.
    brushed("m_brass", "#d9a95c", 0.25)
    brushed("m_titanium", "#9fb6cf", 0.2)
    brushed("m_platinum", "#ecebe6", 0.12)
    plain("m_lithium", "#eef3d2", rough=0.35, coat=0.5)
    plain("m_lithium_cut", "#cfd8a8", rough=0.2, coat=0.8)
    weave("m_carbon")
    wafer("m_wafer")
    cratered("m_moon", "#e7ecff", "#9ea8c8")
    earth("m_earth")


# ---------------------------------------------------------------------------------------------
# Shapes

def flat(obj):
    """Crisp facets (no smoothing)."""
    for p in obj.data.polygons:
        p.use_smooth = False
    return obj


def point_along(obj, direction):
    obj.rotation_mode = "QUATERNION"
    obj.rotation_quaternion = Vector(direction).normalized().to_track_quat("Z", "Y")
    return obj


def prism(name, r, h, base, mat, tip=1.0, sides=6, rot=(0, 0, 0)):
    """A crystal: a prism standing on [base], leaning by [rot], with a pointed tip."""
    axis = rotated((0, 0, 1), rot)
    body = cyl(name, r, h, tuple(Vector(base) + axis * (h / 2)), mat=mat, verts=sides, bevel=0.008, rot=rot)
    flat(body)
    t = cyl(name + "_tip", r, r * tip, tuple(Vector(base) + axis * (h + r * tip / 2)), mat=mat, verts=sides, bevel=0.0, r2=0.0, rot=rot)
    return flat(t)


def frustum_bar(name, w0, d0, w1, d1, h, loc, mat):
    """A bar narrower at the top than the bottom (an ingot), standing on [loc]."""
    mesh = bpy.data.meshes.new(name)
    bm = bmesh.new()
    bot = [bm.verts.new((x, y, 0)) for x, y in [(-w0, -d0), (w0, -d0), (w0, d0), (-w0, d0)]]
    top = [bm.verts.new((x, y, h)) for x, y in [(-w1, -d1), (w1, -d1), (w1, d1), (-w1, d1)]]
    bm.faces.new(list(reversed(bot)))
    bm.faces.new(top)
    for i in range(4):
        bm.faces.new([bot[i], bot[(i + 1) % 4], top[(i + 1) % 4], top[i]])
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bm.to_mesh(mesh)
    bm.free()
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.scene.collection.objects.link(obj)
    obj.location = loc
    obj.data.materials.append(kit.material(mat))
    mod = obj.modifiers.new("bevel", "BEVEL")
    mod.width = 0.03
    mod.segments = 4
    mod.harden_normals = True
    return obj


def cutout(name, pts, depth, mat, loc=(0, 0, 0), bevel=0.03, facing=None):
    """A flat shape cut out and given thickness, turned to face [facing] (the camera, by default)."""
    mesh = bpy.data.meshes.new(name)
    bm = bmesh.new()
    verts = [bm.verts.new((x, 0, y)) for x, y in pts]
    face = bm.faces.new(verts)
    ext = bmesh.ops.extrude_face_region(bm, geom=[face])
    for v in [e for e in ext["geom"] if isinstance(e, bmesh.types.BMVert)]:
        v.co.y += depth
    for v in bm.verts:
        v.co.y -= depth / 2
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bm.to_mesh(mesh)
    bm.free()
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.scene.collection.objects.link(obj)
    obj.location = loc
    f = Vector(facing or TOWARD_CAMERA)
    obj.rotation_mode = "QUATERNION"
    obj.rotation_quaternion = (-f).to_track_quat("Y", "Z")
    obj.data.materials.append(kit.material(mat))
    mod = obj.modifiers.new("bevel", "BEVEL")
    mod.width = bevel
    mod.segments = 4
    return obj


def bite(obj, cutter):
    mod = obj.modifiers.new("bite", "BOOLEAN")
    mod.operation = "DIFFERENCE"
    mod.object = cutter
    cutter.hide_render = True
    return obj


def valve_wheel(prefix, loc, r=0.1, mat="m_red"):
    torus(prefix + "_rim", r, 0.022, loc, mat=mat)
    for k in range(3):
        a = R(60 * k)
        d = Vector((math.cos(a), math.sin(a), 0))
        pipe(f"{prefix}_spoke{k}", tuple(Vector(loc) - d * r), tuple(Vector(loc) + d * r), r=0.012, mat=mat)
    sphere(prefix + "_hub", 0.03, loc, mat="m_steel", segments=16)


def gauge(prefix, loc, r=0.08, facing=None):
    """A round dial: steel rim, white face, red needle."""
    f = Vector(facing or TOWARD_CAMERA).normalized()
    point_along(cyl(prefix + "_rim", r, 0.04, loc, mat="m_steel", verts=32, bevel=0.01), f)
    point_along(cyl(prefix + "_face", r * 0.8, 0.044, loc, mat="m_white", verts=32, bevel=0.0), f)
    c = Vector(loc) + f * 0.024
    pipe(prefix + "_needle", tuple(c), tuple(c + (SCREEN_RIGHT * 0.6 + SCREEN_UP * 0.8).normalized() * r * 0.65), r=0.008, mat="m_red")


# ---------------------------------------------------------------------------------------------
# The icons

def regolith():
    """A heap of moon rock: big stones at the bottom, smaller ones on top, pebbles round the edge, and a fleck of ore."""
    rnd = random.Random(7)
    mats = ["m_rock", "m_rock_dark", "m_rock_warm"]
    k = 0
    for n, rad, z, size in [(7, 0.36, 0.11, 0.17), (5, 0.2, 0.27, 0.15), (2, 0.07, 0.42, 0.13)]:
        for i in range(n):
            a = 2 * math.pi * i / n + rnd.uniform(-0.3, 0.3)
            ico(f"rock{k}", size * rnd.uniform(0.8, 1.2), (rad * math.cos(a), rad * math.sin(a), z), mat=mats[k % 3], subdiv=1,
                scale=(rnd.uniform(0.85, 1.25), rnd.uniform(0.85, 1.2), rnd.uniform(0.7, 0.95)),
                rot=(rnd.random() * 3, rnd.random() * 3, rnd.random() * 3))
            k += 1
    for i in range(10):
        a = rnd.random() * 2 * math.pi
        rad = rnd.uniform(0.5, 0.62)
        ico(f"pebble{i}", rnd.uniform(0.03, 0.05), (rad * math.cos(a), rad * math.sin(a), 0.02), mat=mats[i % 3], subdiv=1)
    ico("ore", 0.06, tuple(Vector((0.02, 0.0, 0.46)) + FRONT * 0.14), mat="m_gold", subdiv=1, rot=(0.4, 0.2, 0.9))


def ice():
    """A cluster of ice crystals growing out of a frosty chunk, with a few frost glints."""
    ico("chunk", 0.38, (0, 0, 0.1), mat="m_ice", subdiv=2, scale=(1.25, 1.1, 0.5))
    for i, (r, h, base, rot, mat) in enumerate([
        (0.14, 0.62, (0, 0.02, 0.08), (0, 0, R(10)), "m_ice_deep"),
        (0.1, 0.42, (-0.2, 0.08, 0.06), (R(-8), R(-26), 0), "m_ice"),
        (0.11, 0.5, (0.2, -0.04, 0.06), (R(10), R(24), 0), "m_ice"),
        (0.08, 0.3, (0.07, -0.22, 0.06), (R(30), R(6), 0), "m_ice_deep"),
        (0.07, 0.26, (-0.15, -0.17, 0.05), (R(22), R(-30), 0), "m_ice"),
    ]):
        prism(f"crystal{i}", r, h, base, mat, tip=1.3, rot=rot)
    for i, p in enumerate([(-0.04, -0.14, 0.58), (0.25, -0.12, 0.48), (-0.26, -0.04, 0.42)]):
        sphere(f"glint{i}", 0.022, p, mat="m_frost", segments=12)


def water():
    """A fat droplet with a glint, two little drops splashing off it and a ripple."""
    sphere("drop", 0.34, (0, 0, 0.34), mat="m_water", segments=64)
    cyl("drop_tip", 0.335, 0.52, (0, 0, 0.79), mat="m_water", verts=64, bevel=0.0, r2=0.0)
    sphere("glint", 0.05, tuple(Vector((0, 0, 0.5)) + TOWARD_CAMERA * 0.3 - SCREEN_RIGHT * 0.12), mat="m_white_glint",
           scale=(1, 1, 2.2), segments=16)
    sphere("splash1", 0.07, (0.4, -0.12, 0.08), mat="m_water", segments=24)
    sphere("splash2", 0.045, (-0.36, -0.2, 0.05), mat="m_water", segments=24)
    torus("ripple", 0.42, 0.018, (0, 0, 0.01), mat="m_water")


def metal():
    """Three polished ingots stacked, the top one stamped Fe."""
    for i, (x, z) in enumerate([(-0.16, 0.0), (0.16, 0.0), (0.0, 0.16)]):
        frustum_bar(f"ingot{i}", 0.15, 0.3, 0.115, 0.255, 0.16, (x, 0.0, z), "m_silver")
    label("stamp", "Fe", (0.0, 0.0, 0.322), size=0.14, rot=(0, 0, R(AZIM)), mat="m_steel")


def helium3():
    """A canister of glowing helium-3 plasma in a steel cage, with a carry handle and a hazard band."""
    cyl("plasma", 0.19, 0.52, (0, 0, 0.42), mat="m_he3", verts=48, bevel=0.0)
    for k in range(6):
        a = R(60 * k + 15)
        pipe(f"bar{k}", (0.205 * math.cos(a), 0.205 * math.sin(a), 0.16), (0.205 * math.cos(a), 0.205 * math.sin(a), 0.68),
             r=0.016, mat="m_steel")
    for z in (0.1, 0.74):
        cyl(f"cap{z}", 0.25, 0.14, (0, 0, z), mat="m_white", verts=48, bevel=0.035)
        torus(f"cap_ring{z}", 0.25, 0.018, (0, 0, z), mat="m_steel")
    kit.rivets("bolts", (0, 0), 0.252, 0.1, n=10, r=0.012, mat="m_steel")
    kit.rivets("bolts_top", (0, 0), 0.252, 0.74, n=10, r=0.012, mat="m_steel")
    for k in range(5):
        c = Vector((0, 0, 0.1)) + FRONT * 0.252 + SCREEN_RIGHT * (-0.13 + 0.065 * k)
        box(f"haz{k}", (0.05, 0.02, 0.07), tuple(c), mat="m_yellow" if k % 2 == 0 else "m_black", bevel=0.004,
            rot=(0, R(20), math.atan2(FRONT.y, FRONT.x) + R(90)))
    for end in (-1, 1):
        pipe(f"handle{end}", (end * 0.12, 0, 0.81), (end * 0.12, 0, 0.93), r=0.022, mat="m_steel")
    pipe("handle_top", (-0.12, 0, 0.93), (0.12, 0, 0.93), r=0.026, mat="m_dark")


def fuel():
    """A rocket-fuel tank: orange, banded, with a valve wheel, a pressure gauge and a flame mark."""
    cyl("tank", 0.31, 0.56, (0, 0, 0.4), mat="m_orange", verts=64, bevel=0.06)
    sphere("tank_top", 0.31, (0, 0, 0.68), mat="m_orange", scale=(1, 1, 0.42), segments=48)
    sphere("tank_bottom", 0.31, (0, 0, 0.12), mat="m_orange", scale=(1, 1, 0.3), segments=48)
    for z in (0.26, 0.55):
        torus(f"band{z}", 0.312, 0.025, (0, 0, z), mat="m_dark")
    cyl("neck", 0.06, 0.12, (0, 0, 0.84), mat="m_steel", verts=24)
    valve_wheel("valve", (0, 0, 0.91), r=0.1, mat="m_red")
    gauge("gauge", tuple(Vector((0, 0, 0.4)) + FRONT * 0.315 + SCREEN_RIGHT * 0.12), r=0.07, facing=FRONT)
    flame = [(0, 0.16), (0.07, 0.04), (0.05, -0.08), (0, -0.12), (-0.05, -0.08), (-0.07, 0.04), (-0.02, 0.0)]
    cutout("flame", flame, 0.02, "m_yellow", loc=tuple(Vector((0, 0, 0.42)) + FRONT * 0.31 - SCREEN_RIGHT * 0.12), bevel=0.008,
           facing=FRONT)
    for k in range(4):
        a = R(90 * k + 45)
        box(f"foot{k}", (0.08, 0.08, 0.06), (0.22 * math.cos(a), 0.22 * math.sin(a), 0.03), mat="m_dark", bevel=0.015)


def carbon():
    """Carbon-fibre bricks, woven and glossy, with a rolled sheet leaning on them."""
    for i, (x, z, r) in enumerate([(-0.17, 0.0, 0), (0.17, 0.0, 5), (0.0, 0.2, -7)]):
        box(f"brick{i}", (0.32, 0.52, 0.2), (x, 0.0, z + 0.1), mat="m_carbon", bevel=0.035, rot=(0, 0, R(r)))
    rot = (R(90), 0, R(30))
    cyl("roll", 0.1, 0.5, (0.38, -0.3, 0.1), mat="m_carbon", verts=32, bevel=0.02, rot=rot)
    cyl("roll_core", 0.04, 0.505, (0.38, -0.3, 0.1), mat="m_steel", verts=16, bevel=0.0, rot=rot)
    label("c_mark", "C", tuple(Vector((0.0, 0.0, 0.3)) + FRONT * 0.2), size=0.12, rot=(R(90), 0, math.atan2(FRONT.y, FRONT.x) + R(90)),
          mat="m_white")


def silicon():
    """A silicon wafer covered in chips, standing in front of the crystal it was cut from."""
    along = rotated((1, 0, 0), (0, 0, R(-30)))
    boule_c = Vector((0.05, 0.2, 0.16))
    point_along(cyl("boule", 0.15, 0.62, tuple(boule_c), mat="m_silver", verts=48, bevel=0.03), along)
    point_along(cyl("boule_tip", 0.15, 0.16, tuple(boule_c + along * 0.39), mat="m_silver", verts=48, bevel=0.0, r2=0.03), along)
    face = (TOWARD_CAMERA + Vector((0, 0, 0.3))).normalized()
    wc = (-0.05, -0.14, 0.4)
    point_along(cyl("wafer", 0.36, 0.035, wc, mat="m_wafer", verts=64, bevel=0.008), face)
    point_along(torus("wafer_rim", 0.36, 0.012, wc, mat="m_steel"), face)
    box("stand", (0.36, 0.14, 0.06), (-0.05, -0.14, 0.03), mat="m_dark", bevel=0.02)


def argon():
    """A gas bottle of argon: lavender, with a glowing window, a gauge and a valve wheel."""
    cyl("bottle", 0.22, 0.56, (0, 0, 0.32), mat="m_lavender", verts=64, bevel=0.06)
    sphere("shoulder", 0.22, (0, 0, 0.6), mat="m_lavender", scale=(1, 1, 0.55), segments=48)
    cyl("window", 0.225, 0.26, (0, 0, 0.34), mat="m_argon", verts=64, bevel=0.0)
    torus("win_top", 0.226, 0.016, (0, 0, 0.47), mat="m_steel")
    torus("win_bottom", 0.226, 0.016, (0, 0, 0.21), mat="m_steel")
    cyl("base", 0.23, 0.06, (0, 0, 0.03), mat="m_dark", verts=48, bevel=0.015)
    cyl("neck", 0.06, 0.1, (0, 0, 0.77), mat="m_steel", verts=24)
    valve_wheel("valve", (0, 0, 0.84), r=0.09, mat="m_dark")
    pipe("gauge_pipe", (0.03, 0, 0.8), (0.1, -0.06, 0.83), r=0.012, mat="m_steel")
    gauge("gauge", (0.12, -0.08, 0.86), r=0.065)
    label("ar", "Ar", tuple(Vector((0, 0, 0.6)) + FRONT * 0.2), size=0.1, rot=(R(90), 0, math.atan2(FRONT.y, FRONT.x) + R(90)),
          mat="m_white")


def components():
    """A crate of machined parts: a gear, a bearing and a little circuit board, in brass and steel."""
    box("tray", (0.62, 0.46, 0.12), (0, 0, 0.06), mat="m_dark", bevel=0.03)
    box("tray_in", (0.56, 0.4, 0.1), (0, 0, 0.1), mat="m_navy", bevel=0.02)
    # A gear standing up at the back.
    face = (TOWARD_CAMERA + Vector((0, 0, 0.2))).normalized()
    gc = (-0.1, 0.06, 0.36)
    point_along(cyl("gear", 0.22, 0.07, gc, mat="m_brass", verts=48, bevel=0.01), face)
    for k in range(12):
        a = 2 * math.pi * k / 12
        tooth = box(f"tooth{k}", (0.06, 0.05, 0.07), gc, mat="m_brass", bevel=0.008)
        point_along(tooth, face)
        off = (rotated((math.cos(a), 0, math.sin(a)), (0, 0, math.atan2(face.y, face.x) + R(90))) * 0.24)
        tooth.location = (gc[0] + off.x, gc[1] + off.y, gc[2] + off.z)
    point_along(cyl("hub", 0.07, 0.09, gc, mat="m_steel", verts=32, bevel=0.01), face)
    # A bearing lying in front, and a circuit board leaning on the gear.
    torus("bearing", 0.11, 0.035, (0.2, -0.1, 0.17), mat="m_steel")
    torus("bearing_in", 0.06, 0.02, (0.2, -0.1, 0.17), mat="m_silver")
    box("board", (0.22, 0.02, 0.16), (0.16, 0.12, 0.24), mat="m_teal", bevel=0.006, rot=(R(-15), 0, R(20)))
    for k in range(3):
        box(f"chip{k}", (0.05, 0.022, 0.035), (0.11 + 0.05 * k, 0.11, 0.25), mat="m_black", bevel=0.004, rot=(R(-15), 0, R(20)))


def titanium():
    """Two blue-grey titanium bars and a polished sphere, stamped Ti."""
    for i, (x, z) in enumerate([(-0.15, 0.0), (0.15, 0.0)]):
        frustum_bar(f"bar{i}", 0.15, 0.36, 0.12, 0.32, 0.17, (x, 0.0, z), "m_titanium")
    sphere("ball", 0.15, (0.0, -0.05, 0.32), mat="m_titanium", segments=48)
    label("stamp", "Ti", (-0.15, 0.0, 0.18), size=0.11, rot=(0, 0, R(AZIM)), mat="m_steel")


def lithium():
    """A pale, soft lithium block with a freshly cut corner, beside a battery cell."""
    box("block", (0.42, 0.34, 0.26), (-0.08, 0.04, 0.13), mat="m_lithium", bevel=0.05)
    box("cut", (0.16, 0.34, 0.12), (0.06, 0.04, 0.27), mat="m_lithium_cut", bevel=0.01, rot=(0, R(35), 0))
    cyl("cell", 0.1, 0.36, (0.26, -0.16, 0.18), mat="m_teal", verts=40, bevel=0.02)
    cyl("cell_cap", 0.05, 0.04, (0.26, -0.16, 0.38), mat="m_silver", verts=24, bevel=0.01)
    torus("cell_band", 0.102, 0.012, (0.26, -0.16, 0.12), mat="m_white")
    label("li", "Li", tuple(Vector((-0.08, 0.04, 0.16)) + FRONT * 0.18), size=0.1,
          rot=(R(90), 0, math.atan2(FRONT.y, FRONT.x) + R(90)), mat="m_navy")


def platinum():
    """Bright platinum nuggets and a small stamped ingot."""
    frustum_bar("ingot", 0.18, 0.34, 0.14, 0.3, 0.13, (0.05, 0.08, 0.0), "m_platinum")
    label("stamp", "Pt", (0.05, 0.08, 0.135), size=0.1, rot=(0, 0, R(AZIM)), mat="m_steel")
    for i, (p, s) in enumerate([((-0.22, -0.12, 0.08), 0.11), ((0.2, -0.2, 0.06), 0.08), ((-0.05, -0.25, 0.05), 0.065)]):
        ico(f"nugget{i}", s, p, mat="m_platinum", scale=(1.2, 1.0, 0.8), subdiv=2, rot=(i * 0.7, i * 0.3, i * 1.1))


def bits():
    """A data cube: glowing circuit traces and chips on every face, with little bits breaking off."""
    box("cube", (0.56, 0.56, 0.56), (0, 0, 0.32), mat="m_navy", bevel=0.07)
    for i, (x, y, z) in enumerate([(sx * 0.28, sy * 0.28, sz) for sx in (-1, 1) for sy in (-1, 1) for sz in (0.04, 0.6)]):
        sphere(f"corner{i}", 0.035, (x, y, z), mat="m_cyan_glow", segments=12)
    rnd = random.Random(3)

    def on(face, u, v):
        return {"front": (u, -0.284, v), "side": (0.284, u, v), "top": (u, v, 0.604)}[face]
    for face in ("front", "side", "top"):
        top = face == "top"
        for t in range(4):
            u0 = rnd.uniform(-0.2, 0.2)
            v0 = rnd.uniform(-0.2, 0.2) if top else rnd.uniform(0.12, 0.52)
            u1 = max(-0.22, min(0.22, u0 + rnd.choice([-1, 1]) * rnd.uniform(0.08, 0.16)))
            v1 = max(-0.22 if top else 0.1, min(0.22 if top else 0.54, v0 + rnd.choice([-1, 1]) * rnd.uniform(0.06, 0.14)))
            a, b, c = on(face, u0, v0), on(face, u1, v0), on(face, u1, v1)
            pipe(f"tr_{face}{t}a", a, b, r=0.009, mat="m_cyan_glow")
            pipe(f"tr_{face}{t}b", b, c, r=0.009, mat="m_cyan_glow")
            sphere(f"pad_{face}{t}", 0.022, c, mat="m_cyan_glow", segments=10)
        box(f"chip_{face}", (0.12, 0.12, 0.12), on(face, 0.0, 0.0 if top else 0.32), mat="m_teal", bevel=0.02)
    for i, (p, s) in enumerate([((0.4, -0.22, 0.78), 0.1), ((0.5, -0.04, 0.62), 0.07), ((0.3, -0.38, 0.92), 0.05)]):
        box(f"bit{i}", (s, s, s), p, mat="m_teal" if i % 2 else "m_cyan_glow", bevel=s * 0.2, rot=(i * 0.5, i * 0.7, i * 0.3))


def sparks():
    """An energy orb: a white-hot core, two golden rings and sparks riding round them."""
    sphere("core", 0.3, (0, 0, 0.5), mat="m_core", segments=64)
    for i, rot in enumerate([(R(70), R(20), 0), (R(110), R(-35), 0)]):
        torus(f"ring{i}", 0.47, 0.03, (0, 0, 0.5), mat="m_gold", rot=rot)
        for j, a in enumerate((30, 210) if i == 0 else (120, 300)):
            p = rotated((0.47 * math.cos(R(a)), 0.47 * math.sin(R(a)), 0), rot)
            sphere(f"spark{i}{j}", 0.05, tuple(p + Vector((0, 0, 0.5))), mat="m_gold_glow", segments=16)


def proofs():
    """A violet crystal with two smaller ones at its feet, all faceted and glowing from inside."""
    def gem(name, r, h_top, h_bot, centre, rot, mat):
        axis = rotated((0, 0, 1), rot)
        flat(point_along(cyl(name + "_top", r, h_top, tuple(Vector(centre) + axis * h_top / 2), mat=mat, verts=6, bevel=0.0, r2=0.0), axis))
        flat(point_along(cyl(name + "_bot", r, h_bot, tuple(Vector(centre) - axis * h_bot / 2), mat=mat, verts=6, bevel=0.0, r2=0.0), -axis))
    gem("main", 0.26, 0.52, 0.3, (0, 0, 0.36), (0, 0, R(15)), "m_violet")
    gem("small1", 0.12, 0.24, 0.12, (-0.27, -0.06, 0.13), (R(-10), R(-28), 0), "m_violet_dark")
    gem("small2", 0.1, 0.2, 0.1, (0.25, -0.12, 0.11), (R(14), R(30), 0), "m_violet")
    for i, p in enumerate([(-0.12, -0.25, 0.7), (0.2, -0.2, 0.62)]):
        sphere(f"glint{i}", 0.02, p, mat="m_star", segments=10)


def power():
    """A chunky lightning bolt with a darker orange edge behind it."""
    pts = [(0.1, 0.62), (-0.24, 0.02), (-0.03, 0.02), (-0.14, -0.62), (0.26, 0.06), (0.04, 0.06), (0.2, 0.62)]
    cutout("bolt", pts, 0.16, "m_yellow", loc=(0, 0, 0.62), bevel=0.035)
    cutout("bolt_edge", [(x * 1.12, y * 1.08) for x, y in pts], 0.1, "m_orange_dark",
           loc=tuple(Vector((0, 0, 0.62)) - TOWARD_CAMERA * 0.09), bevel=0.03)
    sphere("spark", 0.04, tuple(Vector((0, 0, 0.62)) + SCREEN_RIGHT * 0.3 + SCREEN_UP * 0.5), mat="m_star", segments=12)


def battery():
    """A battery cell with three charge bars lit and a plus on its terminal."""
    cyl("cell", 0.26, 0.64, (0, 0, 0.36), mat="m_white", verts=64, bevel=0.06)
    cyl("cap_b", 0.27, 0.08, (0, 0, 0.05), mat="m_dark", verts=64, bevel=0.02)
    cyl("cap_t", 0.27, 0.06, (0, 0, 0.67), mat="m_dark", verts=64, bevel=0.02)
    cyl("terminal", 0.09, 0.08, (0, 0, 0.74), mat="m_silver", verts=32, bevel=0.015)
    turn = (0, 0, math.atan2(FRONT.y, FRONT.x) - R(90))
    win_c = Vector((0, 0, 0.36)) + FRONT * 0.25
    box("window", (0.26, 0.05, 0.42), tuple(win_c), mat="m_dark", bevel=0.02, rot=turn)
    for k in range(3):
        box(f"bar{k}", (0.2, 0.05, 0.1), tuple(win_c + FRONT * 0.02 + Vector((0, 0, -0.13 + 0.13 * k))), mat="m_green_glow",
            bevel=0.015, rot=turn)
    box("plus_h", (0.1, 0.03, 0.02), (0, 0, 0.79), mat="m_dark", bevel=0.005)
    box("plus_v", (0.03, 0.1, 0.02), (0, 0, 0.79), mat="m_dark", bevel=0.005)


def upkeep():
    """Spare parts and repairs: a steel cog with an orange spanner across it and a loose nut."""
    cog = cyl("cog", 0.3, 0.12, (0, 0, 0.07), mat="m_steel", verts=64, bevel=0.02)
    for i in range(10):
        a = R(36 * i)
        box(f"tooth{i}", (0.09, 0.1, 0.12), (0.335 * math.cos(a), 0.335 * math.sin(a), 0.07), mat="m_steel", bevel=0.018, rot=(0, 0, a))
    bite(cog, cyl("hole", 0.1, 0.3, (0, 0, 0.07), mat="m_steel", verts=32, bevel=0.0))
    for i in range(5):
        a = R(72 * i + 18)
        bite(cog, cyl(f"window{i}", 0.055, 0.3, (0.2 * math.cos(a), 0.2 * math.sin(a), 0.07), mat="m_steel", verts=24, bevel=0.0))
    rz = R(-35)
    box("handle", (0.1, 0.7, 0.06), (0, 0, 0.18), mat="m_orange", bevel=0.025, rot=(0, 0, rz))
    for end in (-1, 1):
        c = rotated((0, end * 0.4, 0), (0, 0, rz))
        head = cyl(f"head{end}", 0.12, 0.06, (c.x, c.y, 0.18), mat="m_orange", verts=48, bevel=0.02)
        j = rotated((0, end * 0.5, 0), (0, 0, rz))
        bite(head, box(f"jaw{end}", (0.1, 0.18, 0.2), (j.x, j.y, 0.18), mat="m_orange", bevel=0.0, rot=(0, 0, rz)))
    nut = cyl("nut", 0.07, 0.05, tuple(Vector((0.22, 0.0, 0.025)) + FRONT * 0.3), mat="m_silver", verts=6, bevel=0.01)
    flat(nut)
    bite(nut, cyl("nut_hole", 0.03, 0.2, tuple(nut.location), mat="m_silver", verts=16, bevel=0.0))


def heat():
    """A thermometer: a glass tube with the red rising, a scale, a steel cap, and heat shimmering off the bulb."""
    cyl("tube", 0.085, 0.72, (0, 0, 0.5), mat="m_glass", verts=32, bevel=0.04)
    cyl("column", 0.042, 0.55, (0, 0, 0.42), mat="m_red_glow", verts=24, bevel=0.0)
    sphere("bulb", 0.16, (0, 0, 0.15), mat="m_red_glow", segments=48)
    sphere("bulb_glint", 0.035, tuple(Vector((0, 0, 0.2)) + TOWARD_CAMERA * 0.14 - SCREEN_RIGHT * 0.05), mat="m_white_glint", segments=12)
    cyl("cap", 0.09, 0.06, (0, 0, 0.88), mat="m_steel", verts=32, bevel=0.02)
    for i in range(6):
        box(f"tick{i}", (0.07 if i % 2 == 0 else 0.045, 0.012, 0.014), tuple(Vector((0, 0, 0.34 + 0.09 * i)) + FRONT * 0.08 + SCREEN_RIGHT * 0.05),
            mat="m_dark", bevel=0.003, rot=(0, 0, math.atan2(FRONT.y, FRONT.x) + R(90)))
    for i in range(3):
        base = SCREEN_RIGHT * (0.22 + 0.1 * i)
        pts = [base + Vector((0, 0, 0.1 + 0.07 * t)) + SCREEN_RIGHT * (0.035 * math.sin(t * 1.7 + i)) for t in range(6)]
        for j in range(len(pts) - 1):
            pipe(f"wave{i}_{j}", tuple(pts[j]), tuple(pts[j + 1]), r=0.013, mat="m_orange")


def lift():
    """A balloon with cream and orange panels, ropes down to a wicker basket, and a little burner flame."""
    env = sphere("envelope", 0.4, (0, 0, 0.66), mat="m_cream", scale=(1, 1, 1.12), segments=32)
    env.data.materials.append(kit.material("m_orange"))
    for poly in env.data.polygons:
        c = poly.center
        poly.material_index = int(((math.atan2(c.y, c.x) + math.pi) / (2 * math.pi)) * 10) % 2
    cyl("skirt", 0.16, 0.14, (0, 0, 0.27), mat="m_orange", verts=32, bevel=0.0, r2=0.24)
    for i in range(4):
        a = R(90 * i + 45)
        pipe(f"rope{i}", (0.15 * math.cos(a), 0.15 * math.sin(a), 0.21), (0.09 * math.cos(a), 0.09 * math.sin(a), 0.11), r=0.007, mat="m_dark")
    box("basket", (0.2, 0.2, 0.13), (0, 0, 0.055), mat="m_wood", bevel=0.025)
    box("basket_rim", (0.22, 0.22, 0.025), (0, 0, 0.12), mat="m_wood_dark", bevel=0.01)
    cyl("flame", 0.035, 0.08, (0, 0, 0.2), mat="m_gold_glow", verts=16, bevel=0.0, r2=0.0)


def day():
    """The Sun: a white-hot core and rounded golden rays all round, turned to face you."""
    centre = Vector((0, 0, 0.5))
    sphere("core", 0.28, tuple(centre), mat="m_core", segments=64)
    for i in range(12):
        a = R(30 * i)
        d = SCREEN_RIGHT * math.cos(a) + SCREEN_UP * math.sin(a)
        long = i % 2 == 0
        point_along(cyl(f"ray{i}", 0.06 if long else 0.045, 0.17 if long else 0.12, tuple(centre + d * (0.42 if long else 0.385)),
                        mat="m_gold", verts=16, bevel=0.0, r2=0.012), d)
        sphere(f"ray_tip{i}", 0.014, tuple(centre + d * (0.505 if long else 0.445)), mat="m_gold", segments=10)


def night():
    """A crescent moon, cratered, with two little stars."""
    c = Vector((0, 0, 0.5))
    bite(sphere("moon", 0.42, tuple(c), mat="m_moon", segments=64),
         sphere("bite", 0.4, tuple(c + SCREEN_RIGHT * 0.24 + SCREEN_UP * 0.12 + TOWARD_CAMERA * 0.3), mat="m_moon", segments=64))
    star = [(0, 0.12), (0.03, 0.03), (0.12, 0), (0.03, -0.03), (0, -0.12), (-0.03, -0.03), (-0.12, 0), (-0.03, 0.03)]
    cutout("star1", star, 0.03, "m_star", loc=tuple(c + SCREEN_RIGHT * 0.36 + SCREEN_UP * 0.3), bevel=0.01)
    cutout("star2", [(x * 0.6, y * 0.6) for x, y in star], 0.025, "m_star", loc=tuple(c + SCREEN_RIGHT * 0.48 - SCREEN_UP * 0.04), bevel=0.008)


def build():
    """Building: a hammer resting on stacked toy blocks."""
    box("block1", (0.34, 0.34, 0.26), (-0.1, 0.06, 0.13), mat="m_orange", bevel=0.04)
    box("block2", (0.26, 0.26, 0.2), (-0.08, 0.04, 0.36), mat="m_white", bevel=0.035, rot=(0, 0, R(12)))
    box("block3", (0.2, 0.32, 0.18), (0.24, -0.16, 0.09), mat="m_blue", bevel=0.03, rot=(0, 0, R(-20)))
    rot = (0, R(-28), R(-25))
    axis = rotated((0, 0, 1), rot)
    hc = Vector((0.16, -0.12, 0.42))
    cyl("handle", 0.045, 0.78, tuple(hc), mat="m_wood", verts=24, bevel=0.02, rot=rot)
    cyl("grip", 0.053, 0.22, tuple(hc - axis * 0.26), mat="m_rubber", verts=24, bevel=0.015, rot=rot)
    head = hc + axis * 0.4
    box("head", (0.36, 0.13, 0.13), tuple(head), mat="m_steel", bevel=0.03, rot=rot)
    side = rotated((1, 0, 0), rot)
    point_along(cyl("face", 0.075, 0.08, tuple(head + side * 0.2), mat="m_silver", verts=24, bevel=0.015), side)
    point_along(cyl("claw", 0.05, 0.12, tuple(head - side * 0.22), mat="m_steel", verts=24, bevel=0.01, r2=0.02), -side)


def research():
    """A round flask of glowing violet liquid with bubbles rising out of it, and a cork."""
    sphere("liquid", 0.32, (0, 0, 0.32), mat="m_flask", segments=64)
    torus("level", 0.3, 0.018, (0, 0, 0.44), mat="m_glass")
    cyl("neck", 0.1, 0.32, (0, 0, 0.74), mat="m_glass", verts=32, bevel=0.03)
    torus("lip", 0.11, 0.022, (0, 0, 0.9), mat="m_glass")
    cyl("cork", 0.095, 0.1, (0, 0, 0.94), mat="m_wood", verts=32, bevel=0.025)
    sphere("glint", 0.05, tuple(Vector((0, 0, 0.42)) + TOWARD_CAMERA * 0.28 - SCREEN_RIGHT * 0.12), mat="m_white_glint",
           scale=(1, 1, 1.8), segments=16)
    for i, (p, r) in enumerate([((0.16, -0.1, 1.08), 0.045), ((0.04, -0.06, 1.2), 0.03), ((0.2, -0.02, 1.28), 0.022)]):
        sphere(f"bubble{i}", r, p, mat="m_violet_glow", segments=16)


def worldmap():
    """A little planet of sea and land, a golden orbit, and a moon riding round it."""
    sphere("planet", 0.36, (0, 0, 0.5), mat="m_earth", segments=64)
    rot = (R(72), R(18), 0)
    torus("orbit", 0.56, 0.022, (0, 0, 0.5), mat="m_gold", rot=rot)
    p = rotated((0.56 * math.cos(R(210)), 0.56 * math.sin(R(210)), 0), rot)
    sphere("moonlet", 0.075, tuple(p + Vector((0, 0, 0.5))), mat="m_moon", segments=24)
    sphere("glint", 0.04, tuple(Vector((0, 0, 0.62)) + TOWARD_CAMERA * 0.3 - SCREEN_RIGHT * 0.12), mat="m_white_glint", segments=12)


def study():
    """An open book with lines of text, a red ribbon, and a spark of an idea above it."""
    for side in (-1, 1):
        box(f"cover{side}", (0.42, 0.6, 0.035), (side * 0.22, 0, 0.04), mat="m_blue", bevel=0.012, rot=(0, R(-side * 9), 0))
        for k in range(3):
            box(f"pages{side}{k}", (0.38 - 0.01 * k, 0.55, 0.02), (side * (0.205 - 0.004 * k), 0, 0.075 + 0.02 * k), mat="m_page",
                bevel=0.008, rot=(0, R(-side * (9 - k * 2)), 0))
        for k in range(5):
            w = 0.26 if k % 3 else 0.18
            box(f"line{side}{k}", (w, 0.022, 0.006), (side * (0.2 - (0.26 - w) / 2), -0.18 + 0.085 * k, 0.142), mat="m_dark",
                bevel=0.002, rot=(0, R(-side * 5), 0))
    box("spine", (0.05, 0.6, 0.05), (0, 0, 0.05), mat="m_blue", bevel=0.02)
    box("ribbon", (0.04, 0.02, 0.3), (0.08, -0.31, 0.0), mat="m_red", bevel=0.008, rot=(R(12), 0, 0))
    c = Vector((0.04, -0.06, 0.44))
    sphere("idea", 0.07, tuple(c), mat="m_gold_glow", segments=24)
    for i in range(6):
        d = SCREEN_RIGHT * math.cos(R(60 * i)) + SCREEN_UP * math.sin(R(60 * i))
        pipe(f"idea_ray{i}", tuple(c + d * 0.1), tuple(c + d * 0.15), r=0.012, mat="m_gold")


def bipyramid(name, r, h_top, h_bot, centre, rot, mat, sides=6):
    """A crystal: a pointed prism both ways from its middle, faceted."""
    axis = rotated((0, 0, 1), rot)
    flat(point_along(cyl(name + "_top", r, h_top, tuple(Vector(centre) + axis * h_top / 2), mat=mat, verts=sides, bevel=0.0, r2=0.0), axis))
    flat(point_along(cyl(name + "_bot", r, h_bot, tuple(Vector(centre) - axis * h_bot / 2), mat=mat, verts=sides, bevel=0.0, r2=0.0), -axis))


def axiomite():
    """Axiomite (from Mathsteroids): magenta crystals grown on a perfect lattice of glowing nodes."""
    c = Vector((0, 0, 0.42))
    pts = [c + Vector((x, y, z)) * 0.3 for x in (-1, 1) for y in (-1, 1) for z in (-1, 1)]
    for i, p in enumerate(pts):
        sphere(f"node{i}", 0.04, tuple(p), mat="m_magenta_glow", segments=14)
    for i, a in enumerate(pts):
        for j, b in enumerate(pts):
            if j > i and sum(1 for k in range(3) if abs(a[k] - b[k]) > 1e-6) == 1:
                pipe(f"edge{i}_{j}", tuple(a), tuple(b), r=0.01, mat="m_axiomite_dark")
    bipyramid("main", 0.2, 0.36, 0.26, tuple(c), (0, 0, R(15)), "m_axiomite", sides=4)
    bipyramid("side1", 0.09, 0.18, 0.1, tuple(c + Vector((-0.22, -0.1, -0.14))), (R(-20), R(-35), 0), "m_axiomite_dark", sides=4)
    bipyramid("side2", 0.08, 0.16, 0.09, tuple(c + Vector((0.22, -0.14, -0.16))), (R(18), R(32), 0), "m_axiomite", sides=4)
    sphere("glint", 0.022, tuple(c + Vector((-0.08, -0.16, 0.24))), mat="m_star", segments=10)


def quantium():
    """Quantium (from Physicoids): a seething orb of strange matter, held in three orbital rings."""
    sphere("core", 0.26, (0, 0, 0.5), mat="m_quantium", segments=64)
    sphere("halo", 0.31, (0, 0, 0.5), mat="m_gold_glow", segments=32, scale=(1, 1, 1)).hide_render = True
    for i, rot in enumerate([(R(75), 0, R(10)), (R(75), 0, R(130)), (R(75), 0, R(250))]):
        torus(f"orbit{i}", 0.44, 0.014, (0, 0, 0.5), mat="m_gold", rot=rot)
        p = rotated((0.44, 0, 0), rot)
        sphere(f"particle{i}", 0.045, tuple(p + Vector((0, 0, 0.5))), mat="m_white_glint", segments=14)
    cyl("cradle", 0.2, 0.06, (0, 0, 0.05), mat="m_dark", verts=6, bevel=0.015)


def logicite():
    """Logicite (from Computoids): a teal crystal with glowing circuit traces grown right through it."""
    cyl("body", 0.2, 0.5, (0, 0, 0.3), mat="m_logicite", verts=6, bevel=0.0)
    flat(point_along(cyl("tip", 0.2, 0.22, (0, 0, 0.66), mat="m_logicite", verts=6, bevel=0.0, r2=0.0), Vector((0, 0, 1))))
    rnd = random.Random(7)
    for f in range(3):
        ang = R(30 + 60 * f) - math.atan2(-FRONT.y, -FRONT.x) * 0
        n = Vector((math.cos(ang + R(-90)), math.sin(ang + R(-90)), 0))
        u = Vector((-n.y, n.x, 0))
        base = n * 0.175
        for t in range(3):
            z0 = rnd.uniform(0.12, 0.45)
            u0 = rnd.uniform(-0.06, 0.06)
            a = base + u * u0 + Vector((0, 0, z0))
            b = base + u * (u0 + rnd.choice([-1, 1]) * 0.05) + Vector((0, 0, z0))
            c = Vector((b.x, b.y, z0 + rnd.uniform(0.06, 0.12)))
            pipe(f"tr{f}{t}a", tuple(a), tuple(b), r=0.008, mat="m_cyan_glow")
            pipe(f"tr{f}{t}b", tuple(b), tuple(c), r=0.008, mat="m_cyan_glow")
            sphere(f"pad{f}{t}", 0.018, tuple(c), mat="m_cyan_glow", segments=10)
    for i, (p, s) in enumerate([((0.3, -0.2, 0.12), 0.08), ((-0.28, -0.16, 0.08), 0.06)]):
        box(f"shard{i}", (s, s, s), p, mat="m_logicite_dark", bevel=s * 0.2, rot=(i * 0.6, i * 0.4, i * 0.9))


ICONS = {
    "regolith": regolith, "ice": ice, "water": water, "metal": metal, "helium3": helium3, "fuel": fuel, "carbon": carbon,
    "silicon": silicon, "argon": argon, "axiomite": axiomite, "quantium": quantium, "logicite": logicite,
    "components": components, "titanium": titanium, "lithium": lithium, "platinum": platinum,
    "bits": bits, "sparks": sparks, "proofs": proofs,
    "power": power, "battery": battery, "upkeep": upkeep, "heat": heat, "lift": lift, "day": day, "night": night,
    "build": build, "research": research, "map": worldmap, "study": study,
}

# Buildings shown finished (great projects) rather than at their first stage.
FINISHED = {"mass_driver", "helios", "sky_foundry", "data_core", "shipyard", "ring_station"}


# ---------------------------------------------------------------------------------------------
# Rendering

def frame_and_render(path, size, samples, shadow=True):
    scene = bpy.context.scene
    bpy.context.view_layer.update()
    objs = [o for o in scene.objects if o.type in ("MESH", "FONT") and not o.hide_render]
    lo = Vector((1e9, 1e9, 1e9))
    hi = Vector((-1e9, -1e9, -1e9))
    for o in objs:
        for c in o.bound_box:
            w = o.matrix_world @ Vector(c)
            lo = Vector((min(lo.x, w.x), min(lo.y, w.y), min(lo.z, w.z)))
            hi = Vector((max(hi.x, w.x), max(hi.y, w.y), max(hi.z, w.z)))
    centre = (lo + hi) / 2
    # Frame by what the camera sees: the box's corners on the screen.
    corners = [Vector((x, y, z)) for x in (lo.x, hi.x) for y in (lo.y, hi.y) for z in (lo.z, hi.z)]
    half = max(max(abs((c - centre).dot(SCREEN_RIGHT)) for c in corners), max(abs((c - centre).dot(SCREEN_UP)) for c in corners))
    if shadow:
        bpy.ops.mesh.primitive_plane_add(size=40, location=(centre.x, centre.y, lo.z + 0.001))
        ground = bpy.context.active_object
        ground.name = "ground"
        ground.is_shadow_catcher = True
    scene.render.engine = "CYCLES"
    scene.cycles.samples = samples
    scene.cycles.use_denoising = True
    scene.render.film_transparent = True
    scene.render.resolution_x = scene.render.resolution_y = size
    scene.view_settings.view_transform = "AgX"
    scene.view_settings.look = "AgX - Punchy"
    w = bpy.data.worlds.new("space")
    w.use_nodes = True
    w.node_tree.nodes["Background"].inputs["Color"].default_value = (0.55, 0.6, 0.78, 1)
    w.node_tree.nodes["Background"].inputs["Strength"].default_value = 0.55
    scene.world = w
    for name, energy, angle, rot in (("key", 4.2, 6, (40, -25, 30)), ("rim", 2.2, 3, (-55, 35, 205)), ("fill", 0.8, 20, (65, 20, -60))):
        ld = bpy.data.lights.new(name, "SUN")
        ld.energy, ld.angle = energy, R(angle)
        lobj = bpy.data.objects.new(name, ld)
        scene.collection.objects.link(lobj)
        lobj.rotation_euler = (R(rot[0]), R(rot[1]), R(rot[2]))
    cd = bpy.data.cameras.new("cam")
    cd.type = "ORTHO"
    cd.ortho_scale = half * 2 * 1.12
    cam = bpy.data.objects.new("cam", cd)
    scene.collection.objects.link(cam)
    dist = (hi - lo).length * 3 + 5
    cam.location = centre + TOWARD_CAMERA * dist
    cam.rotation_mode = "QUATERNION"
    cam.rotation_quaternion = (-TOWARD_CAMERA).to_track_quat("-Z", "Y")
    cd.clip_end = dist * 3
    scene.camera = cam
    scene.render.filepath = path
    bpy.ops.render.render(write_still=True)


def main():
    os.makedirs(OUT, exist_ok=True)
    args = set(sys.argv[1:])
    for name, make in ICONS.items():
        if args and "icons" not in args and name not in args:
            continue
        kit.reset()
        make_materials()
        make()
        frame_and_render(os.path.join(OUT, f"icon_{name}.png"), 256, 96)
        print("icon:", name, flush=True)
    if args and "thumbs" not in args and not any(a.startswith("thumb_") for a in args):
        return
    import build_models  # noqa: E402  (the building builders and their textures)
    from buildings import BUILDINGS  # noqa: E402
    from sb import BUILDINGS4  # noqa: E402
    # The new buildings, and the old ones only for buildings that haven't a new look yet.
    for name in list(BUILDINGS4) + [n for n in BUILDINGS if n not in BUILDINGS4 and n not in ("lander", "observatory", "repair_hub")]:
        if args and "thumbs" not in args and f"thumb_{name}" not in args:
            continue
        kit.reset()
        build_models.make_textures()
        build_models.build(name, 3 if name in FINISHED else 1)
        frame_and_render(os.path.join(OUT, f"thumb_{name}.png"), 256, 64)
        print("thumb:", name, flush=True)


if __name__ == "__main__":
    main()
