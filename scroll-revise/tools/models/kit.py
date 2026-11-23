"""Building blocks for the game's 3D models, made with Blender's Python module (bpy).

The style is cosy and toy-like: chunky shapes with big rounded edges, off-white hulls with bright
accent colours, and glowing windows. Everything is made from a few primitives here, so the whole set
shares one look. Units: one grid tile is 1 x 1; Blender's Z is up (the glTF export turns it into Y).

Parts that the game animates (only while the building is working) are parented to empties with special names:
    spin_*    turns round and round about its own up axis (drill bits, dishes, fans, radar)
    roll_*    turns round and round about its own X axis: lying down, like a roller, drum or rotary kiln
    bob_*     moves up and down a little (pistons, a drill bit plunging, a crane's bucket)
    swing_*   rocks to and fro about its own Y axis (a robot arm)
    sun_*     turns to face the sun (solar panels)
"""
import math

import bpy
from mathutils import Vector


def srgb(hex_colour):
    """'#ff8a3d' -> linear RGBA (Blender's colour inputs are linear)."""
    h = hex_colour.lstrip("#")
    c = [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    lin = [x / 12.92 if x <= 0.04045 else ((x + 0.055) / 1.055) ** 2.4 for x in c]
    return (*lin, 1.0)


# name: (colour, metallic, roughness, emission strength)
PALETTE = {
    "hull": ("#f1eee6", 0.0, 0.42, 0),
    "hull_warm": ("#e9e1d2", 0.0, 0.45, 0),
    "panel": ("#c9ccd2", 0.0, 0.5, 0),
    "dark": ("#3b4049", 0.0, 0.55, 0),
    "metal": ("#9aa1ab", 0.7, 0.32, 0),
    "rubber": ("#25272c", 0.0, 0.7, 0),
    "orange": ("#ff7f32", 0.0, 0.38, 0),
    "red": ("#f2545b", 0.0, 0.4, 0),
    "teal": ("#22c3b0", 0.0, 0.4, 0),
    "yellow": ("#ffd23f", 0.0, 0.4, 0),
    "bits": ("#4fdcf0", 0.0, 0.35, 0),            # Computer Science
    "sparks": ("#ffbb47", 0.0, 0.35, 0),          # Physics
    "proofs": ("#ad8cff", 0.0, 0.35, 0),          # Maths
    "glow_bits": ("#59e6ff", 0.0, 0.3, 4.0),
    "glow_sparks": ("#ffc55c", 0.0, 0.3, 4.0),
    "glow_proofs": ("#b99bff", 0.0, 0.3, 4.0),
    "window": ("#ffd79a", 0.0, 0.2, 3.0),
    "hot": ("#ff6a1a", 0.0, 0.3, 6.0),
    "ice": ("#bfe9ff", 0.0, 0.12, 0.6),
    "water": ("#3fa9ff", 0.0, 0.1, 1.5),
    "regolith": ("#8c8a86", 0.0, 0.92, 0),
    "regolith_dark": ("#6e6c69", 0.0, 0.95, 0),
    "glass": ("#a9d8ff", 0.0, 0.08, 0.4),
    # Fireballs (meteors streaking in, and the flash when one hits or is shot down).
    "fire_core": ("#fff2c2", 0.0, 0.3, 7.0),
    "fire_mid": ("#ffa040", 0.0, 0.3, 5.0),
    "fire_outer": ("#ff4d1f", 0.0, 0.3, 3.5),
    "core_blue": ("#4aa8ff", 0.0, 0.3, 5.0),
    "plasma": ("#ff5fa8", 0.0, 0.3, 5.5),
    "frost": ("#e6f5ff", 0.0, 0.3, 0.12),
    "blue": ("#3d7be0", 0.0, 0.38, 0),
    # Venus
    "envelope": ("#f7f1e3", 0.0, 0.35, 0.05),
    "envelope_band": ("#f0b45a", 0.0, 0.4, 0),
    "acid": ("#d9ec5c", 0.0, 0.2, 2.5),
    "carbon": ("#25262c", 0.3, 0.25, 0),
    "carbon_sheet": ("#1c1d22", 0.6, 0.15, 0),
    "silicon": ("#7d8db0", 0.85, 0.16, 0),       # a polished silicon ingot
    "wafer": ("#3552b8", 0.6, 0.1, 0.15),        # blue solar wafers
    "deck": ("#ddd6c6", 0.0, 0.55, 0),
}

_materials = {}
_images = {}

# Level-of-detail caps. The defaults leave the original buildings exactly as they were; build_models.py
# switches the caps on (lod(True)) while it builds the newer, busier models so they stay phone-friendly.
LOD = {"on": False, "verts": 18, "pipe": 8, "torus": (20, 6), "sphere": 16, "bevel": 2}


def lod(on):
    LOD["on"] = bool(on)

# Filament shows emissive colours much dimmer than Blender's renderer, so the export turns glows up.
EMISSION_SCALE = 1.0


def material(name):
    if name in _materials:
        return _materials[name]
    if name.startswith("img:"):
        return _image_material(name)
    colour, metallic, rough, emit = PALETTE[name]
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    bsdf = m.node_tree.nodes["Principled BSDF"]
    bsdf.inputs["Base Color"].default_value = srgb(colour)
    bsdf.inputs["Metallic"].default_value = metallic
    bsdf.inputs["Roughness"].default_value = rough
    if emit:
        bsdf.inputs["Emission Color"].default_value = srgb(colour)
        bsdf.inputs["Emission Strength"].default_value = emit * EMISSION_SCALE
    _materials[name] = m
    return m


def register_image(name, path, metallic=0.0, rough=0.4, emit=0.0):
    _images[name] = (path, metallic, rough, emit)


def _image_material(name):
    path, metallic, rough, emit = _images[name[4:]]
    m = bpy.data.materials.new(name[4:])
    m.use_nodes = True
    nodes = m.node_tree.nodes
    bsdf = nodes["Principled BSDF"]
    tex = nodes.new("ShaderNodeTexImage")
    tex.image = bpy.data.images.load(path)
    m.node_tree.links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])
    bsdf.inputs["Metallic"].default_value = metallic
    bsdf.inputs["Roughness"].default_value = rough
    if emit:
        m.node_tree.links.new(tex.outputs["Color"], bsdf.inputs["Emission Color"])
        bsdf.inputs["Emission Strength"].default_value = emit * EMISSION_SCALE
        bsdf.inputs["Base Color"].default_value = (0, 0, 0, 1)
        m.node_tree.links.remove(m.node_tree.nodes["Principled BSDF"].inputs["Base Color"].links[0])
    _materials[name] = m
    return m


def reset():
    """Start a new, empty file."""
    bpy.ops.wm.read_factory_settings(use_empty=True)
    _materials.clear()


def _finish(obj, mat, bevel, segments=3, smooth=True, parent=None):
    obj.data.materials.clear()
    obj.data.materials.append(material(mat))
    if bevel:
        mod = obj.modifiers.new("bevel", "BEVEL")
        mod.width = bevel
        mod.segments = segments if bevel >= 0.02 else 2
        if LOD["on"]:
            mod.segments = min(mod.segments, LOD["bevel"])
        mod.limit_method = "ANGLE"
        mod.angle_limit = math.radians(40)
        mod.harden_normals = True
    if smooth:
        for poly in obj.data.polygons:
            poly.use_smooth = True
    if parent is not None:
        set_parent(obj, parent)
    return obj


def set_parent(obj, parent):
    """Parent without moving: everything here is placed in world coordinates."""
    bpy.context.view_layer.update()
    obj.parent = parent
    obj.matrix_parent_inverse = parent.matrix_world.inverted()


def _new(name, mesh_op, **kw):
    mesh_op(**kw)
    obj = bpy.context.active_object
    obj.name = name
    return obj


def box(name, size, loc=(0, 0, 0), mat="hull", bevel=0.04, rot=(0, 0, 0), parent=None, segments=3):
    """A box with rounded edges. size = (x, y, z); loc is its centre."""
    obj = _new(name, bpy.ops.mesh.primitive_cube_add, size=1, location=loc, rotation=rot)
    obj.scale = size
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    if LOD["on"]:
        if min(size) < 0.03:
            bevel = 0
        elif min(size) < 0.07:
            segments = 1
    return _finish(obj, mat, min(bevel, min(size) * 0.45), segments, parent=parent)


def cyl(name, r, h, loc=(0, 0, 0), mat="hull", bevel=0.03, verts=32, rot=(0, 0, 0), parent=None, r2=None):
    """A cylinder (or cone/frustum if r2 is given) standing on Z, centred on loc."""
    if LOD["on"]:
        verts = min(verts, LOD["verts"])
    if r2 is None:
        obj = _new(name, bpy.ops.mesh.primitive_cylinder_add, radius=r, depth=h, vertices=verts, location=loc, rotation=rot)
    else:
        obj = _new(name, bpy.ops.mesh.primitive_cone_add, radius1=r, radius2=r2, depth=h, vertices=verts,
                   location=loc, rotation=rot)
    return _finish(obj, mat, min(bevel, r * 0.4, h * 0.45), parent=parent)


def sphere(name, r, loc=(0, 0, 0), mat="hull", scale=(1, 1, 1), parent=None, segments=32):
    if LOD["on"]:
        segments = min(segments, LOD["sphere"])
    obj = _new(name, bpy.ops.mesh.primitive_uv_sphere_add, radius=r, location=loc, segments=segments,
               ring_count=segments // 2)
    obj.scale = scale
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    return _finish(obj, mat, 0, parent=parent)


def dome(name, r, loc=(0, 0, 0), mat="hull", height=1.0, parent=None):
    """Upper half of a sphere sitting on loc (its flat side down)."""
    obj = sphere(name, r, loc, mat, scale=(1, 1, height), parent=parent)
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="DESELECT")
    bpy.ops.object.mode_set(mode="OBJECT")
    for v in obj.data.vertices:
        v.select = v.co.z < -1e-4
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.delete(type="VERT")
    bpy.ops.object.mode_set(mode="OBJECT")
    return obj


def torus(name, r, thickness, loc=(0, 0, 0), mat="hull", rot=(0, 0, 0), parent=None, segments=None):
    obj = _new(name, bpy.ops.mesh.primitive_torus_add, major_radius=r, minor_radius=thickness, location=loc,
               rotation=rot, major_segments=segments or (LOD["torus"][0] if LOD["on"] else 36),
               minor_segments=LOD["torus"][1] if LOD["on"] else 8)
    return _finish(obj, mat, 0, parent=parent)


def pipe(name, a, b, r=0.03, mat="metal", parent=None):
    """A tube from point a to point b."""
    a, b = Vector(a), Vector(b)
    d = b - a
    obj = cyl(name, r, d.length, loc=(a + b) / 2, mat=mat, bevel=0 if LOD["on"] else r * 0.3, verts=LOD["pipe"] if LOD["on"] else 20, parent=parent)
    obj.rotation_mode = "QUATERNION"
    obj.rotation_quaternion = Vector((0, 0, 1)).rotation_difference(d.normalized())
    return obj


def empty(name, loc=(0, 0, 0), parent=None):
    """A named pivot: children of 'spin_*', 'roll_*', 'bob_*', 'swing_*' and 'sun_*' empties are animated by the game."""
    obj = bpy.data.objects.new(name, None)
    bpy.context.scene.collection.objects.link(obj)
    obj.location = loc
    if parent is not None:
        set_parent(obj, parent)
    return obj


def legs(prefix, radius, height, n=4, loc=(0, 0, 0), foot=0.06, mat="metal", parent=None, angle0=45):
    """Splayed landing legs with round feet."""
    out = []
    cx, cy, cz = loc
    for i in range(n):
        ang = math.radians(angle0 + 360 * i / n)
        top = (cx + math.cos(ang) * radius * 0.55, cy + math.sin(ang) * radius * 0.55, cz + height)
        bottom = (cx + math.cos(ang) * radius, cy + math.sin(ang) * radius, cz + foot * 0.5)
        out.append(pipe(f"{prefix}_leg{i}", top, bottom, r=0.025, mat=mat, parent=parent))
        out.append(cyl(f"{prefix}_foot{i}", foot, foot * 0.5, loc=bottom, mat="dark", bevel=0.01, parent=parent))
    return out


def pad(name="pad", size=0.94, mat="panel", parent=None):
    """The foundation plate every building stands on."""
    p = box(name, (size, size, 0.07), (0, 0, 0.035), mat=mat, bevel=0.03, parent=parent)
    # Little corner bolts and a hazard stripe make it read as a landing pad.
    for i, (sx, sy) in enumerate(((1, 1), (1, -1), (-1, 1), (-1, -1))):
        cyl(f"{name}_bolt{i}", 0.03, 0.02, (sx * size * 0.4, sy * size * 0.4, 0.075), mat="dark", bevel=0.005, parent=parent)
    return p


def window_strip(name, length, loc, rot=(0, 0, 0), height=0.05, mat="window", parent=None):
    return box(name, (length, 0.02, height), loc, mat=mat, bevel=0.01, rot=rot, parent=parent)


# Empties the game moves (or reads): everything under them stays as it is when the static parts are joined.
ANIMATED = ("spin_", "roll_", "bob_", "swing_", "sun_", "door_", "lift_", "plume", "bay_")


def join_static(root):
    """Merge every plain mesh under root (not under animated pivots) into one object per material,
    which keeps draw calls low in the game."""
    animated = [o for o in root.children_recursive if o.type == "EMPTY" and o.name.startswith(ANIMATED)]
    skip = set()
    for e in animated:
        skip.update(e.children_recursive)
    # Parts built under a plain grouping empty are static too: join them along with the rest.
    meshes = [o for o in root.children_recursive if o.type == "MESH" and o not in skip]
    if len(meshes) < 2:
        return
    # Apply modifiers first so bevels survive the join.
    by_mat = {}
    for o in meshes:
        by_mat.setdefault(o.data.materials[0].name, []).append(o)
    for mat, objs in by_mat.items():
        if len(objs) < 2:
            continue
        bpy.ops.object.select_all(action="DESELECT")
        for o in objs:
            o.select_set(True)
            bpy.context.view_layer.objects.active = o
            for m in list(o.modifiers):
                bpy.ops.object.modifier_apply(modifier=m.name)
        bpy.ops.object.join()
        bpy.context.active_object.name = f"{root.name}_{mat}"


def dish(name, r, depth, loc=(0, 0, 0), mat="hull", rot=(0, 0, 0), parent=None):
    """A shallow dish (open cone, smoothed), facing up before rotation."""
    obj = _new(name, bpy.ops.mesh.primitive_cone_add, radius1=r * 0.12, radius2=r, depth=depth, vertices=24 if LOD["on"] else 48,
               location=loc, rotation=rot, end_fill_type="NOTHING")
    obj.data.materials.append(material(mat))
    solid = obj.modifiers.new("thick", "SOLIDIFY")
    solid.thickness = 0.015
    sub = obj.modifiers.new("smooth", "SUBSURF")
    sub.levels = 1 if LOD["on"] else 2
    sub.render_levels = sub.levels
    for poly in obj.data.polygons:
        poly.use_smooth = True
    if parent is not None:
        set_parent(obj, parent)
    return obj


def ico(name, r, loc=(0, 0, 0), mat="regolith", scale=(1, 1, 1), subdiv=2, parent=None, rot=(0, 0, 0)):
    """A faceted rock / crystal."""
    obj = _new(name, bpy.ops.mesh.primitive_ico_sphere_add, radius=r, subdivisions=subdiv, location=loc, rotation=rot)
    obj.scale = scale
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    return _finish(obj, mat, 0, smooth=False, parent=parent)


# ---------------------------------------------------------------------------------------------
# Details: the small parts that make a model read as a real machine.

def rivets(prefix, centre, radius, z, n=16, r=0.008, mat="metal", parent=None):
    """A ring of little bolt heads around a cylinder."""
    for i in range(n):
        a = 2 * math.pi * i / n
        sphere(f"{prefix}{i}", r, (centre[0] + math.cos(a) * radius, centre[1] + math.sin(a) * radius, z), mat=mat,
               parent=parent, segments=8)


def vent(name, loc, w=0.1, h=0.06, slats=4, facing="y", mat="dark", parent=None):
    """A grille: a dark frame with horizontal slats, on a wall facing +/-x or +/-y."""
    x, y, z = loc
    sign = -1 if facing.startswith("-") else 1
    axis = facing[-1]
    if axis == "y":
        box(f"{name}_frame", (w, 0.012, h), (x, y, z), mat="panel", bevel=0.004, parent=parent)
        for i in range(slats):
            box(f"{name}_slat{i}", (w * 0.86, 0.014, h * 0.09), (x, y + sign * 0.004, z - h * 0.35 + i * h * 0.7 / max(1, slats - 1)),
                mat=mat, bevel=0.002, parent=parent)
    else:
        box(f"{name}_frame", (0.012, w, h), (x, y, z), mat="panel", bevel=0.004, parent=parent)
        for i in range(slats):
            box(f"{name}_slat{i}", (0.014, w * 0.86, h * 0.09), (x + sign * 0.004, y, z - h * 0.35 + i * h * 0.7 / max(1, slats - 1)),
                mat=mat, bevel=0.002, parent=parent)


def fins(prefix, centre, r, z0, z1, n=10, depth=0.03, mat="metal", parent=None):
    """Cooling fins around a cylinder."""
    for i in range(n):
        a = 2 * math.pi * i / n
        box(f"{prefix}{i}", (depth, 0.008, z1 - z0), (centre[0] + math.cos(a) * (r + depth / 2), centre[1] + math.sin(a) * (r + depth / 2),
            (z0 + z1) / 2), mat=mat, bevel=0.002, rot=(0, 0, a), parent=parent)


def rail(prefix, points, z, post_every=0.18, mat="yellow", parent=None):
    """A handrail along a path of (x, y) points at height z, with posts."""
    for i in range(len(points) - 1):
        a, b = points[i], points[i + 1]
        pipe(f"{prefix}_bar{i}", (a[0], a[1], z), (b[0], b[1], z), r=0.007, mat=mat, parent=parent)
        pipe(f"{prefix}_mid{i}", (a[0], a[1], z - 0.035), (b[0], b[1], z - 0.035), r=0.005, mat=mat, parent=parent)
        seg = Vector((b[0] - a[0], b[1] - a[1]))
        n = max(1, int(seg.length / post_every))
        for k in range(n + 1):
            t = k / n
            px, py = a[0] + seg.x * t, a[1] + seg.y * t
            pipe(f"{prefix}_post{i}_{k}", (px, py, z - 0.075), (px, py, z), r=0.006, mat=mat, parent=parent)


def ladder(prefix, x, y, z0, z1, facing=0.0, width=0.07, mat="metal", parent=None):
    """A ladder up the side of something, its rails along the given facing angle (radians)."""
    dx, dy = -math.sin(facing) * width / 2, math.cos(facing) * width / 2
    pipe(f"{prefix}_l", (x - dx, y - dy, z0), (x - dx, y - dy, z1), r=0.006, mat=mat, parent=parent)
    pipe(f"{prefix}_r", (x + dx, y + dy, z0), (x + dx, y + dy, z1), r=0.006, mat=mat, parent=parent)
    k = 0
    z = z0 + 0.03
    while z < z1 - 0.01:
        pipe(f"{prefix}_rung{k}", (x - dx, y - dy, z), (x + dx, y + dy, z), r=0.005, mat=mat, parent=parent)
        z += 0.045
        k += 1


def lamp(name, loc, mat="glow_sparks", r=0.018, parent=None):
    """A little status light in a dark cup."""
    cyl(f"{name}_cup", r * 1.4, r * 1.2, (loc[0], loc[1], loc[2] - r * 0.4), mat="dark", bevel=0.003, verts=16, parent=parent)
    sphere(name, r, loc, mat=mat, parent=parent, segments=12)


def cable(name, a, b, sag=0.06, r=0.006, segments=6, mat="rubber", parent=None):
    """A drooping cable from a to b."""
    a, b = Vector(a), Vector(b)
    pts = []
    for i in range(segments + 1):
        t = i / segments
        p = a.lerp(b, t)
        p.z -= sag * 4 * t * (1 - t)
        pts.append(p)
    for i in range(segments):
        pipe(f"{name}{i}", pts[i], pts[i + 1], r=r, mat=mat, parent=parent)


def barrel(name, loc, r=0.04, h=0.09, mat="orange", parent=None):
    cyl(name, r, h, (loc[0], loc[1], loc[2] + h / 2), mat=mat, bevel=0.008, verts=20, parent=parent)
    for k, f in enumerate((0.25, 0.75)):
        torus(f"{name}_hoop{k}", r * 1.01, 0.004, (loc[0], loc[1], loc[2] + h * f), mat="dark", parent=parent)
    cyl(f"{name}_lid", r * 0.35, 0.006, (loc[0] + r * 0.4, loc[1], loc[2] + h + 0.003), mat="dark", bevel=0.001, verts=10,
        parent=parent)


def crate(name, loc, s=0.07, mat="hull_warm", parent=None, rot=0.0):
    box(name, (s, s, s * 0.8), (loc[0], loc[1], loc[2] + s * 0.4), mat=mat, bevel=0.008, rot=(0, 0, rot), parent=parent)
    box(f"{name}_strap", (s * 1.02, s * 0.18, s * 0.82), (loc[0], loc[1], loc[2] + s * 0.4), mat="dark", bevel=0.003,
        rot=(0, 0, rot), parent=parent)


def rocks(prefix, spots, parent=None):
    """A few pebbles of regolith on the ground."""
    for i, (x, y, s) in enumerate(spots):
        ico(f"{prefix}{i}", s, (x, y, s * 0.4), mat="regolith_dark" if i % 2 else "regolith", scale=(1.2, 1.0, 0.7), subdiv=1,
            rot=(0, 0, i * 1.3), parent=parent)


def hazard(prefix, x0, x1, y, z, n=8, h=0.012, d=0.03, parent=None):
    """A yellow and black hazard stripe along x at (y, z)."""
    w = (x1 - x0) / n
    for i in range(n):
        box(f"{prefix}{i}", (w * 0.98, d, h), (x0 + w * (i + 0.5), y, z), mat="yellow" if i % 2 == 0 else "dark",
            bevel=0.002, rot=(0, 0, math.radians(0)), parent=parent)


def label(name, text, loc, size=0.05, rot=(math.pi / 2, 0, 0), mat="dark", parent=None):
    """Raised lettering, e.g. a building's name plate."""
    bpy.ops.object.text_add(location=loc, rotation=rot)
    obj = bpy.context.active_object
    obj.name = name
    obj.data.body = text
    obj.data.size = size
    obj.data.extrude = 0.002
    obj.data.align_x = "CENTER"
    obj.data.align_y = "CENTER"
    bpy.ops.object.convert(target="MESH")
    obj = bpy.context.active_object
    obj.data.materials.clear()
    obj.data.materials.append(material(mat))
    if parent is not None:
        set_parent(obj, parent)
    return obj


def seam(name, size, loc, rot=(0, 0, 0), parent=None):
    """A thin dark panel seam on a surface."""
    return box(name, size, loc, mat="dark", bevel=0.001, rot=rot, parent=parent, segments=1)


def detailed_pad(name="pad", size=0.94, parent=None, stripe_side=-1):
    """Foundation plate with bolts, edge lights, a hazard stripe and a grate."""
    pad(name, size, parent=parent)
    s = size / 2
    for i, (sx, sy) in enumerate(((1, 1), (1, -1), (-1, 1), (-1, -1))):
        lamp(f"{name}_edge{i}", (sx * (s - 0.03), sy * (s - 0.03), 0.085), mat="glow_bits" if i % 2 else "glow_sparks",
             r=0.012, parent=parent)
    hazard(f"{name}_haz", -s * 0.6, s * 0.6, stripe_side * (s - 0.035), 0.072, n=10, parent=parent)
    for k in range(4):  # a floor grate
        box(f"{name}_grate{k}", (0.012, 0.12, 0.004), (s - 0.12 + k * 0.022, s - 0.14, 0.072), mat="dark", bevel=0.001,
            parent=parent)


def detailed_rect_pad(w, h, name="pad", parent=None, stripe_side=-1):
    """A w x h foundation plate (a little smaller than the footprint) with bolts, edge lights and a
    hazard stripe: the bigger-footprint version of detailed_pad."""
    sx_, sy_ = w - 0.06, h - 0.06
    box(name, (sx_, sy_, 0.07), (0, 0, 0.035), mat="panel", bevel=0.03, parent=parent)
    hx, hy = sx_ / 2, sy_ / 2
    n = 0
    for sx in (1, -1):
        for sy in (1, -1):
            cyl(f"{name}_bolt{n}", 0.03, 0.02, (sx * (hx - 0.06), sy * (hy - 0.06), 0.075), mat="dark", bevel=0.005,
                parent=parent)
            lamp(f"{name}_edge{n}", (sx * (hx - 0.03), sy * (hy - 0.03), 0.085), mat="glow_bits" if n % 2 else "glow_sparks",
                 r=0.012, parent=parent)
            n += 1
    # Extra edge lights along the long sides.
    for k in range(1, int(w)):
        for sy in (1, -1):
            lamp(f"{name}_mid{k}{sy}", (-hx + sx_ * k / int(w), sy * (hy - 0.03), 0.082), mat="glow_bits" if sy > 0 else "glow_sparks",
                 r=0.01, parent=parent)
    hazard(f"{name}_haz", -hx * 0.7, hx * 0.7, stripe_side * (hy - 0.035), 0.072, n=max(10, int(w * 8)), parent=parent)
