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


EXTRA_PALETTE = {
    "air": ("#8fc8ff", 0.0, 0.5, 0.25),
    "sun_disc": ("#fff4dc", 0.0, 0.5, 30.0),
    "tile_line": ("#ffffff", 0.0, 0.5, 0.15),
    "select": ("#59e6ff", 0.0, 0.3, 3.0),
}
kit.PALETTE.update(EXTRA_PALETTE)
TRANSPARENT = {"air": 0.14, "tile_line": 0.35}


def make_transparent(name, alpha):
    m = kit.material(name)
    bsdf = m.node_tree.nodes["Principled BSDF"]
    bsdf.inputs["Alpha"].default_value = alpha
    m.surface_render_method = "BLENDED"
