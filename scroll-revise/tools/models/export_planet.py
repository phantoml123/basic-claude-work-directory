"""Export a Moon building (docs/planet/17-buildings-by-component.md) for the phone, looking as it does in the renders.

    <venv>/bin/python tools/models/export_planet.py bld_fission OUT_DIR/fission [--texel 0.03] [--samples 8]

Builds the building exactly as its script does (without the ground, lights or cameras), then:

1. Applies every modifier (bevels, cuts) and joins the parts into one mesh. What the materials read from each part's
   own frame (its random shade, the scorch round an apron's origin, the cell grid on a solar panel) is kept on the
   mesh as attributes first, so it bakes the same after the join.
2. Takes out only triangles that can't be seen: faces lying flat in one plane are merged. Nothing curved is touched.
3. Unwraps it and bakes the procedural materials into textures: colour (with the dust, grime, seams and chipped
   edges), roughness and metal, and the fine bumps as a normal map. Glows, glass and frosted windows stay as plain
   materials (their brightness is set on the phone, by day and at night).
4. Writes OUT.glb (near), OUT_far.glb (the same building with about a fifth of the triangles, for far away, using the
   same textures), OUT_base.png, OUT_orm.png and OUT_normal.png (full size; pack_textures.py compresses them for the
   phone) and OUT.json (footprint and sizes). The GLBs carry small copies of the textures; the phone swaps in the
   full ones.
"""
import argparse
import importlib
import json
import math
import os
import random
import re
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import bpy  # noqa: E402
import bmesh  # noqa: E402
import numpy as np  # noqa: E402

import real as R  # noqa: E402
import palette  # noqa: E402

# Materials that stay plain (not baked): name -> (colour, roughness, metal, glow colour or None). Glass is opaque
# (there are no interiors); frosted glass glows a little, as the light behind it shows through.
PLAIN = {
    "glass": ("#1b2226", 0.1, 0.0, None),
    "frost": ("#4a5856", 0.35, 0.0, (0.55, 1.0, 0.9)),
    "backlight": ("#0a0d0c", 0.3, 0.0, (0.55, 1.0, 0.9)),
    "led": ("#d6d6d0", 0.3, 0.0, (1.0, 0.96, 0.9)),
    "red": ("#5a0f0c", 0.3, 0.0, (1.0, 0.08, 0.05)),
    "status": ("#0c2a20", 0.3, 0.0, (0.2, 1.0, 0.75)),
    "downlight": ("#d8d8d4", 0.3, 0.0, (1.0, 0.96, 0.9)),
    "strip": ("#1a2226", 0.3, 0.0, (0.75, 0.95, 1.0)),
    "edge": ("#20262a", 0.3, 0.0, (0.85, 0.95, 1.0)),
    "glow": ("#1c2830", 0.3, 0.0, (0.7, 0.9, 1.0)),
}


PACK_MARGIN = 0.0006
PACK_SHAPE = "AABB"


def log(*a):
    print(time.strftime("%H:%M:%S"), *a, flush=True)


def assembly(module):
    """The function in a bld_ script that places its components (the one main() calls as `rects = name(M)`)."""
    src = open(os.path.join(HERE, module + ".py")).read()
    return re.search(r"rects = (\w+)\(M\)", src.split("def main")[1]).group(1)


def base_name(mat):
    return re.sub(r"\.\d+$", "", mat.name) if mat else "wall"


def override(obj, objs=None):
    objs = objs if objs is not None else [obj]
    return bpy.context.temp_override(active_object=obj, object=obj, selected_objects=objs, selected_editable_objects=objs,
                                     view_layer=bpy.context.view_layer, scene=bpy.context.scene)


# ------------------------------------------------------------------------------------------------ 1. one mesh

def realise():
    """Every visible mesh as a plain mesh (modifiers applied), keeping each part's own coordinates and random shade as
    attributes, joined into one object at the origin."""
    dg = bpy.context.evaluated_depsgraph_get()
    sc = bpy.context.scene
    keep = []
    rnd = random.Random(11)
    originals = list(bpy.data.objects)
    for o in list(sc.objects):
        if o.type != "MESH" or o.hide_render or o.display_type in ("WIRE", "BOUNDS"):
            continue
        if any(c.hide_render for c in o.users_collection):
            continue
        ev = o.evaluated_get(dg)
        me = bpy.data.meshes.new_from_object(ev)
        if not me.polygons:
            bpy.data.meshes.remove(me)
            continue
        co = [0.0] * (len(me.vertices) * 3)
        me.vertices.foreach_get("co", co)
        me.attributes.new("ocoord", "FLOAT_VECTOR", "POINT").data.foreach_set("vector", co)
        me.attributes.new("orand", "FLOAT", "POINT").data.foreach_set("value", [rnd.random()] * len(me.vertices))
        n = bpy.data.objects.new(o.name + "~", me)
        n.matrix_world = o.matrix_world.copy()
        keep.append(n)
    for o in originals:
        bpy.data.objects.remove(o, do_unlink=True)
    for o in keep:
        sc.collection.objects.link(o)
    root = bpy.data.objects.new("building", bpy.data.meshes.new("building"))
    sc.collection.objects.link(root)
    with override(root, [root] + keep):
        bpy.ops.object.join()
    return root


def relink_frames():
    """Point what read each part's own frame (Object Info random, Texture Coordinate object) at the attributes."""
    for m in bpy.data.materials:
        if not m.node_tree:
            continue
        nt = m.node_tree
        for l in list(nt.links):
            fn, fs = l.from_node, l.from_socket
            if fn.type == "OBJECT_INFO" and fs.name == "Random":
                a = nt.nodes.new("ShaderNodeAttribute")
                a.attribute_name = "orand"
                nt.links.new(a.outputs["Fac"], l.to_socket)
            elif fn.type == "TEX_COORD" and fs.name == "Object":
                a = nt.nodes.new("ShaderNodeAttribute")
                a.attribute_name = "ocoord"
                nt.links.new(a.outputs["Vector"], l.to_socket)


def split_plain(obj):
    """Two objects: the baked part (obj) and the plain part (glows, glass), split by material."""
    me = obj.data
    plain_slots = {i for i, s in enumerate(obj.material_slots) if base_name(s.material) in PLAIN}
    p = obj.copy()
    p.data = me.copy()
    p.name = "plain"
    bpy.context.scene.collection.objects.link(p)
    for o, drop in ((obj, lambda f: f.material_index in plain_slots), (p, lambda f: f.material_index not in plain_slots)):
        bm = bmesh.new()
        bm.from_mesh(o.data)
        bmesh.ops.delete(bm, geom=[f for f in bm.faces if drop(f)], context="FACES")
        bm.to_mesh(o.data)
        bm.free()
    return p if p.data.polygons else None


# ------------------------------------------------------------------------------------------------ 2. flat faces

def tris(o):
    return sum(len(p.vertices) - 2 for p in o.data.polygons)


def merge_flat(o):
    """Merge faces that lie in one plane (same material, same part), then triangulate. Curved surfaces are left alone."""
    bm = bmesh.new()
    bm.from_mesh(o.data)
    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-5)
    bmesh.ops.dissolve_limit(bm, angle_limit=math.radians(0.2), use_dissolve_boundaries=False, verts=bm.verts,
                             edges=bm.edges, delimit={"MATERIAL"})
    bmesh.ops.triangulate(bm, faces=bm.faces, quad_method="BEAUTY", ngon_method="BEAUTY")
    bm.to_mesh(o.data)
    bm.free()


def smooth_by_angle(o, deg=35.0):
    me = o.data
    me.polygons.foreach_set("use_smooth", [True] * len(me.polygons))
    with override(o):
        bpy.ops.object.shade_smooth_by_angle(angle=math.radians(deg), keep_sharp_edges=True)


# ------------------------------------------------------------------------------------------------ 3. bake

def uv_stats(o):
    """How much of the texture the islands fill, and the texel size (m per pixel at 4096) on the biggest faces."""
    me = o.data
    uv = me.uv_layers.active.data
    fill = 0.0
    ratios = []
    for p in me.polygons:
        pts = [uv[i].uv for i in p.loop_indices]
        a = 0.0
        for k in range(1, len(pts) - 1):
            a += abs((pts[k].x - pts[0].x) * (pts[k + 1].y - pts[0].y) - (pts[k + 1].x - pts[0].x) * (pts[k].y - pts[0].y)) / 2
        fill += a
        if p.area > 1.0:
            ratios.append(a / p.area)
    ratios.sort()
    mid = ratios[len(ratios) // 2] if ratios else 0.0
    texel = (1.0 / math.sqrt(mid)) / 4096 if mid > 0 else 0.0
    return fill, texel


def unwrap(o):
    me = o.data
    me.polygons.foreach_set("select", [True] * len(me.polygons))
    me.vertices.foreach_set("select", [True] * len(me.vertices))
    me.edges.foreach_set("select", [True] * len(me.edges))
    bpy.context.view_layer.objects.active = o
    for x in bpy.context.scene.objects:
        x.select_set(x == o)
    bpy.ops.object.mode_set(mode="EDIT")
    with bpy.context.temp_override(active_object=o, object=o, edit_object=o, selected_objects=[o], selected_editable_objects=[o]):
        bpy.ops.uv.smart_project(angle_limit=math.radians(66.0), island_margin=0.0015, area_weight=0.0,
                                 correct_aspect=True, scale_to_bounds=False)
        # the same pixels per metre everywhere, then packed tightly
        bpy.ops.uv.select_all(action="SELECT")
        bpy.ops.uv.average_islands_scale()
        bpy.ops.uv.pack_islands(udim_source="CLOSEST_UDIM", rotate=True, rotate_method="CARDINAL", scale=True,
                                merge_overlap=False, margin_method="FRACTION", margin=PACK_MARGIN, shape_method=PACK_SHAPE)
    bpy.ops.object.mode_set(mode="OBJECT")


def area(o):
    return sum(p.area for p in o.data.polygons)


def texture_size(o, texel):
    """A power of two giving about `texel` metres per pixel (the packing fills roughly half), 2048 to 8192."""
    side = math.sqrt(area(o) / 0.5) / texel
    s = 2048
    while s < side and s < 8192:
        s *= 2
    return s


def principled(nt):
    return next(n for n in nt.nodes if n.type == "BSDF_PRINCIPLED")


def output(nt):
    return next(n for n in nt.nodes if n.type == "OUTPUT_MATERIAL")


def source(sock):
    """What feeds a socket: (linked socket, None) or (None, its value)."""
    if sock.is_linked:
        return sock.links[0].from_socket, None
    v = sock.default_value
    return None, (tuple(v) if hasattr(v, "__len__") else v)


def bake(o, img, kind, samples):
    """Bake one map into `img`. kind: base (colour), orm (1, roughness, metal) or normal."""
    sc = bpy.context.scene
    sc.cycles.samples = samples
    mats = {s.material for s in o.material_slots if s.material}
    restore = []
    for m in mats:
        nt = m.node_tree
        tex = nt.nodes.new("ShaderNodeTexImage")
        tex.image = img
        nt.nodes.active = tex
        out = output(nt)
        b = principled(nt)
        surf = out.inputs["Surface"]
        was = surf.links[0].from_socket if surf.is_linked else None
        restore.append((nt, tex, surf, was))
        if kind == "normal":
            continue
        em = nt.nodes.new("ShaderNodeEmission")
        em.inputs["Strength"].default_value = 1.0
        if kind == "base":
            s, v = source(b.inputs["Base Color"])
            if s is not None:
                nt.links.new(s, em.inputs["Color"])
            else:
                em.inputs["Color"].default_value = v
        else:
            cc = nt.nodes.new("ShaderNodeCombineColor")
            cc.inputs["Red"].default_value = 1.0
            for name, ch in (("Roughness", "Green"), ("Metallic", "Blue")):
                s, v = source(b.inputs[name])
                if s is not None:
                    nt.links.new(s, cc.inputs[ch])
                else:
                    cc.inputs[ch].default_value = v
            nt.links.new(cc.outputs["Color"], em.inputs["Color"])
        nt.links.new(em.outputs["Emission"], surf)
    with override(o):
        if kind == "normal":
            bpy.ops.object.bake(type="NORMAL", normal_space="TANGENT", margin=6, margin_type="EXTEND", use_clear=True)
        else:
            bpy.ops.object.bake(type="EMIT", margin=6, margin_type="EXTEND", use_clear=True)
    for nt, tex, surf, was in restore:
        nt.nodes.remove(tex)
        if was is not None:
            nt.links.new(was, surf)


TILE = 4096


def bake_tiled(o, kind, size, samples, path):
    """
    Bake one map of `size` pixels to `path`. Above TILE pixels it's baked a square at a time (the UVs are scaled so each
    square in turn fills 0..1, and the squares are put together after): the same picture, in a quarter of the memory, as
    a whole 8192 bake needs more than the machine has.
    """
    from PIL import Image
    colour = kind == "base"
    n = max(1, size // TILE)
    if n == 1:
        img = new_image(kind, size, colour)
        bake(o, img, kind, samples)
        save(img, path)
        bpy.data.images.remove(img)
        return
    part = size // n
    uv = o.data.uv_layers.active.data
    orig = np.empty(len(uv) * 2, dtype=np.float32)
    uv.foreach_get("uv", orig)
    canvas = Image.new("RGB", (size, size))
    try:
        for i in range(n):
            for j in range(n):
                uv.foreach_set("uv", (orig.reshape(-1, 2) * n - np.array([i, j], dtype=np.float32)).ravel())
                o.data.update()
                img = new_image(f"{kind}_{i}{j}", part, colour)
                bake(o, img, kind, samples)
                tmp = f"{path}.{i}{j}.png"
                save(img, tmp)
                bpy.data.images.remove(img)
                # UV v runs up the picture: square (i, j) is i across, j up from the bottom
                canvas.paste(Image.open(tmp).convert("RGB"), (i * part, (n - 1 - j) * part))
                os.remove(tmp)
    finally:
        uv.foreach_set("uv", orig)
        o.data.update()
    canvas.save(path)


def new_image(name, size, colour):
    img = bpy.data.images.new(name, size, size, alpha=False, float_buffer=False)
    img.colorspace_settings.name = "sRGB" if colour else "Non-Color"
    return img


def save(img, path):
    img.filepath_raw = path
    img.file_format = "PNG"
    img.save()


# ------------------------------------------------------------------------------------------------ 4. export

def baked_material(small):
    """The material the phone draws the baked part with (its textures are swapped for the full ones there)."""
    m = bpy.data.materials.new("baked")
    m.use_nodes = True
    nt = m.node_tree
    b = principled(nt)
    tb = nt.nodes.new("ShaderNodeTexImage")
    tb.image = small["base"]
    nt.links.new(tb.outputs["Color"], b.inputs["Base Color"])
    to = nt.nodes.new("ShaderNodeTexImage")
    to.image = small["orm"]
    sep = nt.nodes.new("ShaderNodeSeparateColor")
    nt.links.new(to.outputs["Color"], sep.inputs["Color"])
    nt.links.new(sep.outputs["Green"], b.inputs["Roughness"])
    nt.links.new(sep.outputs["Blue"], b.inputs["Metallic"])
    tn = nt.nodes.new("ShaderNodeTexImage")
    tn.image = small["normal"]
    nm = nt.nodes.new("ShaderNodeNormalMap")
    nt.links.new(tn.outputs["Color"], nm.inputs["Color"])
    nt.links.new(nm.outputs["Normal"], b.inputs["Normal"])
    return m


def plain_material(name):
    colour, rough, metal, glow = PLAIN[name]
    m = bpy.data.materials.new("p_" + name)
    m.use_nodes = True
    b = principled(m.node_tree)
    b.inputs["Base Color"].default_value = R.lin(colour)
    b.inputs["Roughness"].default_value = rough
    b.inputs["Metallic"].default_value = metal
    if glow is not None:
        b.inputs["Emission Color"].default_value = (glow[0], glow[1], glow[2], 1.0)
        b.inputs["Emission Strength"].default_value = 1.0
    return m


def set_plain_materials(p):
    for s in p.material_slots:
        n = base_name(s.material)
        s.material = plain_material(n if n in PLAIN else "glass")


def thin(o, ratio):
    d = o.modifiers.new("thin", "DECIMATE")
    d.decimate_type = "COLLAPSE"
    d.ratio = ratio
    d.use_collapse_triangulate = True
    with override(o):
        bpy.ops.object.modifier_apply(modifier="thin")


def export(objs, path, tangents):
    for o in bpy.context.scene.objects:
        o.hide_set(o not in objs)
        o.hide_render = o not in objs
    with override(objs[0], objs):
        bpy.ops.export_scene.gltf(
            filepath=path, export_format="GLB", export_yup=True, export_apply=True, export_texcoords=True,
            export_normals=True, export_tangents=tangents, export_materials="EXPORT", export_cameras=False,
            export_lights=False, export_extras=False, export_animations=False, use_visible=True,
            export_image_format="JPEG", export_jpeg_quality=80,
        )


def main():
    argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:]
    ap = argparse.ArgumentParser()
    ap.add_argument("module")
    ap.add_argument("out", help="path without extension")
    ap.add_argument("--texel", type=float, default=0.02)
    ap.add_argument("--samples", type=int, default=8)
    ap.add_argument("--far", type=float, default=0.2)
    ap.add_argument("--unwrap-only", action="store_true")
    ap.add_argument("--shape", default="AABB")
    ap.add_argument("--margin", type=float, default=0.0006)
    a = ap.parse_args(argv)
    global PACK_MARGIN, PACK_SHAPE
    PACK_MARGIN, PACK_SHAPE = a.margin, a.shape
    os.makedirs(os.path.dirname(a.out) or ".", exist_ok=True)

    R.reset()
    M = palette.materials()
    mod = importlib.import_module(a.module)
    getattr(mod, assembly(a.module))(M)
    log(a.module, "built")

    o = realise()
    relink_frames()
    before = tris(o)
    p = split_plain(o)
    merge_flat(o)
    smooth_by_angle(o)
    if p is not None:
        merge_flat(p)
        smooth_by_angle(p)
    after = tris(o) + (tris(p) if p else 0)
    log(a.module, f"{before} triangles; {after} after merging flat faces")

    none_slots = [i for i, s in enumerate(o.material_slots) if s.material is None]
    if none_slots:
        n = sum(1 for p in o.data.polygons if p.material_index in none_slots)
        log(a.module, f"{n} faces have no material; drawn as wall")
        for i in none_slots:
            o.material_slots[i].material = M["wall"]
    unwrap(o)
    size = texture_size(o, a.texel)
    fill, texel = uv_stats(o)
    log(a.module, f"unwrapped; {area(o):.0f} m2, textures {size}px; islands fill {fill:.0%}, big faces {texel * 100:.1f} cm/px at 4096")
    if a.unwrap_only:
        return

    sc = bpy.context.scene
    sc.render.engine = "CYCLES"
    sc.cycles.device = "CPU"
    sc.cycles.use_denoising = False
    R.world_black()
    sizes = {"base": size, "orm": size // 2, "normal": size}
    imgs = {}
    for kind, n in (("base", a.samples), ("orm", max(2, a.samples // 2)), ("normal", max(2, a.samples // 2))):
        t0 = time.time()
        path = f"{a.out}_{kind}.png"
        bake_tiled(o, kind, sizes[kind], n, path)
        imgs[kind] = bpy.data.images.load(path)
        log(a.module, f"baked {kind} in {time.time() - t0:.0f}s")

    # small copies for the GLB (the phone loads the full ones)
    small = {}
    for k, img in imgs.items():
        c = img.copy()
        c.scale(64, 64)
        c.name = k + "_s"
        small[k] = c
    mat = baked_material(small)
    o.data.materials.clear()
    o.data.materials.append(mat)
    if p is not None:
        set_plain_materials(p)
    near = [o] + ([p] if p else [])
    export(near, a.out + ".glb", tangents=True)

    # far: the same, thinned
    fo = o.copy()
    fo.data = o.data.copy()
    sc.collection.objects.link(fo)
    thin(fo, a.far)
    far = [fo]
    if p is not None:
        fp = p.copy()
        fp.data = p.data.copy()
        sc.collection.objects.link(fp)
        thin(fp, min(1.0, a.far * 2))
        far.append(fp)
    export(far, a.out + "_far.glb", tangents=True)

    xs, ys, zs = [], [], []
    for ob in near:
        for v in ob.data.vertices:
            xs.append(v.co.x)
            ys.append(v.co.y)
            zs.append(v.co.z)
    info = {"x0": min(xs), "x1": max(xs), "y0": min(ys), "y1": max(ys), "z0": min(zs), "z1": max(zs),
            "tris": tris(o) + (tris(p) if p else 0), "far_tris": sum(tris(x) for x in far), "texture": size}
    with open(a.out + ".json", "w") as f:
        json.dump(info, f)
    log(a.module, f"done: {info}; {os.path.getsize(a.out + '.glb') / 1e6:.1f} MB near, "
                  f"{os.path.getsize(a.out + '_far.glb') / 1e6:.1f} MB far")


if __name__ == "__main__":
    main()
