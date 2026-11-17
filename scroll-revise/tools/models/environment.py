"""Shared scenery bits: Earth (from NASA's Blue Marble), the sun's disc, the markers drawn on grid tiles,
and helpers for skies and see-through materials. Each world's ground and sky are made in scenery.py."""
import math
import os
import random

import bpy
import numpy as np
from PIL import Image, ImageEnhance, ImageFilter

import kit

def _equirect_uvs(obj, flip=False):
    uv = obj.data.uv_layers.active.data
    for poly in obj.data.polygons:
        lons = []
        for li in poly.loop_indices:
            p = obj.data.vertices[obj.data.loops[li].vertex_index].co.normalized()
            lon = math.atan2(p.y, p.x)
            lat = math.asin(max(-1, min(1, p.z)))
            u = 0.5 + lon / (2 * math.pi)
            lons.append(u)
            uv[li].uv = ((1 - u) if flip else u, 0.5 + lat / math.pi)
        # Mend the seam: keep each face's u values on the same side.
        us = [uv[li].uv[0] for li in poly.loop_indices]
        if max(us) - min(us) > 0.5:
            for li in poly.loop_indices:
                if uv[li].uv[0] < 0.5:
                    uv[li].uv = (uv[li].uv[0] + 1, uv[li].uv[1])


def stylise(src, dst, size=(1024, 512), saturation=1.35, contrast=1.1, posterise=None):
    img = Image.open(src).convert("RGB").resize(size, Image.LANCZOS)
    img = ImageEnhance.Color(img).enhance(saturation)
    img = ImageEnhance.Contrast(img).enhance(contrast)
    img.save(dst, optimize=True)


def earth(texdir, nasa_dir):
    """Earth, from NASA's Blue Marble (4096 x 2048), very lightly brightened to suit the style."""
    tex = os.path.join(texdir, "earth.png")
    src = os.path.join(nasa_dir, "earth.png")
    stylise(src, tex, size=Image.open(src).size, saturation=1.15, contrast=1.05)   # at full size, nearly as NASA took it
    kit.register_image("earth", tex, rough=0.6)
    obj = kit.sphere("earth", 1.0, (0, 0, 0), mat="img:earth", segments=128)
    _equirect_uvs(obj)
    # A thin, see-through atmosphere shell.
    atmo = kit.sphere("earth_air", 1.045, (0, 0, 0), mat="air", segments=48)
    return obj, atmo


def sun():
    return kit.sphere("sun", 1.0, (0, 0, 0), mat="sun_disc", segments=32)


def sun_halo(texdir):
    """The Sun's glow: a square the game turns to face the camera, bright in the middle and fading out, with faint rays.
    See-through and glowing; the game tints and fades it with the time of day."""
    import numpy as np
    size = 256
    y, x = np.mgrid[0:size, 0:size].astype(np.float64)
    c = (size - 1) / 2
    r = np.hypot(x - c, y - c) / c
    a = np.arctan2(y - c, x - c)
    glow = 0.95 * np.exp(-r * 5.5) + 0.35 * np.exp(-r * 2.2)
    rays = (0.5 + 0.5 * np.cos(a * 10)) ** 10 * np.exp(-r * 3.2) * 0.22 + (0.5 + 0.5 * np.cos(a * 6 + 0.4)) ** 14 * np.exp(-r * 2.4) * 0.12
    alpha = np.clip(glow + rays, 0, 1) * np.clip((1 - r) * 4, 0, 1)
    warm = np.clip(r * 1.4, 0, 1)
    rgb = np.stack([np.ones_like(r), 0.95 - 0.25 * warm, 0.85 - 0.5 * warm], axis=-1)
    img = np.concatenate([rgb, alpha[..., None]], axis=-1)
    path = os.path.join(texdir, "sun_halo.png")
    Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8), "RGBA").save(path)
    m = bpy.data.materials.new("sun_halo")
    m.use_nodes = True
    nodes = m.node_tree.nodes
    bsdf = nodes["Principled BSDF"]
    tex = nodes.new("ShaderNodeTexImage")
    tex.image = bpy.data.images.load(path)
    m.node_tree.links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])
    m.node_tree.links.new(tex.outputs["Color"], bsdf.inputs["Emission Color"])
    m.node_tree.links.new(tex.outputs["Alpha"], bsdf.inputs["Alpha"])
    # About as strong as the buildings' brightest glows (the disc itself is far brighter): with bloom, a soft corona.
    bsdf.inputs["Emission Strength"].default_value = 30.0
    m.surface_render_method = "BLENDED"
    kit._materials["sun_halo"] = m
    bpy.ops.mesh.primitive_plane_add(size=1, location=(0, 0, 0))
    plane = bpy.context.active_object
    plane.name = "sun_halo"
    plane.data.materials.append(m)
    return plane


def tile_marker(name, mat):
    """A rounded square outline the size of a tile, lying flat."""
    outer = kit.box(f"{name}_o", (0.94, 0.94, 0.01), (0, 0, 0.006), mat=mat, bevel=0.12, segments=4)
    inner = kit.box(f"{name}_i", (0.84, 0.84, 0.05), (0, 0, 0.006), mat=mat, bevel=0.08, segments=4)
    mod = outer.modifiers.new("cut", "BOOLEAN")
    mod.operation = "DIFFERENCE"
    mod.object = inner
    bpy.context.view_layer.objects.active = outer
    for m in list(outer.modifiers):
        bpy.ops.object.modifier_apply(modifier=m.name)
    bpy.data.objects.remove(inner)
    return outer


def selection_marker():
    """Four glowing corner brackets around a tile."""
    parts = []
    for i, (sx, sy) in enumerate(((1, 1), (1, -1), (-1, 1), (-1, -1))):
        parts.append(kit.box(f"sel_a{i}", (0.22, 0.05, 0.03), (sx * 0.39, sy * 0.47, 0.02), mat="select", bevel=0.015))
        parts.append(kit.box(f"sel_b{i}", (0.05, 0.22, 0.03), (sx * 0.47, sy * 0.39, 0.02), mat="select", bevel=0.015))
    return parts


def boundary():
    """The edge of the base: a dashed ring of radius 1, lying flat (the game scales it to the base's radius)."""
    parts = []
    n = 120
    for i in range(n):
        a = 2 * math.pi * (i + 0.5) / n
        parts.append(kit.box(f"edge{i}", (0.026, 0.006, 0.006), (math.cos(a), math.sin(a), 0.004), mat="boundary", bevel=0.0,
                             rot=(0, 0, a + math.pi / 2)))
    return parts


def selection_round():
    """Four glowing arcs round a circle of radius 1 (the game scales it to the building's footprint)."""
    parts = []
    for q in range(4):
        for k in range(10):
            a = q * math.pi / 2 + math.pi / 8 + k * (math.pi / 4) / 10
            parts.append(kit.box(f"sel_arc{q}_{k}", (0.09, 0.05, 0.03), (math.cos(a) * 1.04, math.sin(a) * 1.04, 0.02), mat="select",
                                 bevel=0.01, rot=(0, 0, a + math.pi / 2)))
    return parts


def levelup_ring():
    """A soft ring that puffs out round a building as it levels up (radius 1; the game grows and fades it)."""
    return [kit.torus("levelup", 1.0, 0.05, (0, 0, 0), mat="levelup")]


EXTRA_PALETTE = {
    "air": ("#8fc8ff", 0.0, 0.5, 0.25),
    "sun_disc": ("#fff4dc", 0.0, 0.5, 30.0),
    "tile_line": ("#ffffff", 0.0, 0.5, 0.15),
    "select": ("#59e6ff", 0.0, 0.3, 3.0),
    "boundary": ("#ffffff", 0.0, 0.5, 0.2),
    "levelup": ("#fff6e6", 0.0, 0.6, 0.6),
}
kit.PALETTE.update(EXTRA_PALETTE)
TRANSPARENT = {"air": 0.14, "tile_line": 0.35, "boundary": 0.5, "levelup": 0.8}


def make_transparent(name, alpha):
    m = kit.material(name)
    bsdf = m.node_tree.nodes["Principled BSDF"]
    bsdf.inputs["Alpha"].default_value = alpha
    m.surface_render_method = "BLENDED"
