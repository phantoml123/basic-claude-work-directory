"""Builds the game's 3D models with Blender and exports them as .glb files for the app.

Needs Blender's Python module:  python3 -m venv venv && venv/bin/pip install bpy numpy pillow
Then:
    venv/bin/python tools/models/build_models.py                 # export every model
    venv/bin/python tools/models/build_models.py --preview out.png  # also render a contact sheet
    venv/bin/python tools/models/build_models.py --only drill --preview out.png
"""
import argparse
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import bpy  # noqa: E402
from PIL import Image, ImageDraw  # noqa: E402

import kit  # noqa: E402
from buildings import BUILDINGS  # noqa: E402
from buildings2 import SINGLES, FOOTPRINTS, MORE  # noqa: E402
import environment as env  # noqa: E402

ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "game", "models")
TEX = os.path.join(HERE, "textures")
TIERS = (1, 2, 3)
NASA = os.environ.get("NASA_DIR", os.path.join(HERE, "nasa"))
# Filament draws emissive colours far dimmer than Blender does: brighten glows in the exported files.
EXPORT_EMISSION = 8.0


def make_textures():
    os.makedirs(TEX, exist_ok=True)
    path = os.path.join(TEX, "solar.png")
    # Solar cells: deep blue squares with thin light grid lines and a soft sheen.
    w, h = 256, 160
    img = Image.new("RGB", (w, h), (24, 52, 120))
    d = ImageDraw.Draw(img)
    for y in range(h):
        shade = int(18 * (1 - y / h))
        d.line([(0, y), (w, y)], fill=(24 + shade, 52 + shade, 120 + shade * 2))
    for x in range(0, w, 32):
        d.line([(x, 0), (x, h)], fill=(150, 175, 215), width=2)
    for y in range(0, h, 32):
        d.line([(0, y), (w, y)], fill=(150, 175, 215), width=2)
    img.save(path)
    kit.register_image("solar", path, metallic=0.2, rough=0.25)


def build(name, tier, offset=(0, 0, 0)):
    kit.lod(name in MORE or name in SINGLES)
    root = kit.empty(f"{name}_{tier}", offset)
    if name in SINGLES:
        SINGLES[name](root)
    else:
        BUILDINGS[name](root, tier)
    if offset != (0, 0, 0):
        # Builders work around the origin; move the finished model into its slot on the sheet.
        for o in root.children:
            o.location = (o.location[0] + offset[0], o.location[1] + offset[1], o.location[2] + offset[2])
    return root


def _write(path):
    os.makedirs(OUT, exist_ok=True)
    bpy.ops.export_scene.gltf(
        filepath=path,
        export_format="GLB",
        export_apply=True,
        export_yup=True,
        export_lights=False,
        export_cameras=False,
        export_animations=False,
    )
    return path


def export_env(only=None):
    """The scenery: each world's ground, the skies, Earth and Jupiter, the sun and tile markers."""
    out = []
    for name, make in (
        ("terrain", lambda: env.terrain(TEX)),
        ("terrain_mercury", lambda: env.terrain(TEX, "mercury")),
        ("terrain_mars", lambda: env.terrain(TEX, "mars")),
        ("terrain_ceres", lambda: env.terrain(TEX, "ceres")),
        ("terrain_callisto", lambda: env.terrain(TEX, "callisto")),
        ("sky", lambda: env.sky(TEX)),
        ("sky_mars", lambda: env.sky_mars(TEX)),
        ("earth", lambda: env.earth(TEX, NASA)),
        ("jupiter", lambda: env.jupiter(TEX)),
        ("sun", env.sun),
        ("tile", lambda: env.tile_marker("tile", "tile_line")),
        ("select", env.selection_marker),
    ):
        if only and name not in only:
            continue
        kit.reset()
        kit.EMISSION_SCALE = EXPORT_EMISSION
        for m, a in env.TRANSPARENT.items():
            env.make_transparent(m, a)
        make()
        out.append(_write(os.path.join(OUT, f"{name}.glb")))
    return out


def tiers_of(name):
    return (1,) if name in SINGLES else TIERS


def export(name, tier):
    kit.reset()
    kit.EMISSION_SCALE = EXPORT_EMISSION
    make_textures()
    root = build(name, tier)
    kit.join_static(root)  # fewer, bigger meshes: far fewer draw calls in the game
    fname = f"{name}.glb" if name in SINGLES else f"{name}_{tier}.glb"
    return _write(os.path.join(OUT, fname))


def footprint(name):
    return FOOTPRINTS.get(name, (1, 1))


def preview(names, path, samples=48):
    """Every model at every tier, side by side on a moon-grey floor, lit like the game. Columns and
    rows are spaced by each model's footprint so big buildings never overlap."""
    kit.reset()
    kit.EMISSION_SCALE = 1.0
    make_textures()
    GAP = 0.45
    y = 0.0
    xmax = 0.0
    for name in names:
        w, h = footprint(name)
        y -= h / 2
        x = 0.0
        for tier in tiers_of(name):
            build(name, tier, (x + w / 2, y, 0))
            x += w + GAP
        xmax = max(xmax, x - GAP)
        y -= h / 2 + GAP
    ytot = -(y + GAP)
    rows = len(names)
    x0, x1, y0, y1 = -0.5, xmax + 0.5, -ytot - 0.5, 0.5
    cxm, cym = (x0 + x1) / 2, (y0 + y1) / 2
    bpy.ops.mesh.primitive_plane_add(size=1, location=(cxm, cym, 0))
    floor = bpy.context.active_object
    floor.scale = (x1 - x0 + 14, y1 - y0 + 14, 1)
    floor.data.materials.append(kit.material("regolith"))

    scene = bpy.context.scene
    scene.render.engine = "CYCLES"
    scene.cycles.samples = samples
    scene.cycles.use_denoising = True
    scene.render.resolution_percentage = 100
    scene.view_settings.view_transform = "AgX"
    scene.view_settings.look = "AgX - Punchy"

    world = bpy.data.worlds.new("space")
    world.use_nodes = True
    bg = world.node_tree.nodes["Background"]
    bg.inputs["Color"].default_value = (0.16, 0.18, 0.26, 1)
    bg.inputs["Strength"].default_value = 0.8
    scene.world = world

    sun_data = bpy.data.lights.new("sun", "SUN")
    sun_data.energy = 4.5
    sun_data.angle = 0.05
    sun_data.color = (1.0, 0.96, 0.9)
    sun = bpy.data.objects.new("sun", sun_data)
    scene.collection.objects.link(sun)
    sun.rotation_euler = (0.9, 0.25, 0.8)

    cam_data = bpy.data.cameras.new("cam")
    cam_data.type = "ORTHO"
    cam = bpy.data.objects.new("cam", cam_data)
    scene.collection.objects.link(cam)
    centre = kit.Vector((cxm, cym, 0.5))
    cam.location = centre + kit.Vector((4.2, -6.0, 5.6)) * 3
    cam.rotation_mode = "QUATERNION"
    cam.rotation_quaternion = (centre - cam.location).to_track_quat("-Z", "Y")
    bpy.context.view_layer.update()
    inv = cam.matrix_world.inverted()
    pts = [inv @ kit.Vector((px, py, pz)) for px in (x0, x1) for py in (y0, y1) for pz in (0.0, 1.3)]
    wspan = max(p.x for p in pts) - min(p.x for p in pts)
    hspan = max(p.y for p in pts) - min(p.y for p in pts)
    mx = (max(p.x for p in pts) + min(p.x for p in pts)) / 2
    my = (max(p.y for p in pts) + min(p.y for p in pts)) / 2
    cam.location = cam.location + cam.matrix_world.to_3x3() @ kit.Vector((mx, my, 0))
    cam_data.ortho_scale = max(wspan, hspan) * 1.04
    scale = 1500 / max(wspan, hspan * 1.0)
    scene.render.resolution_x = int(min(2200, max(900, wspan * 330)))
    scene.render.resolution_y = int(scene.render.resolution_x * hspan / wspan)
    scene.camera = cam

    scene.render.filepath = path
    bpy.ops.render.render(write_still=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--only", nargs="*", help="just these buildings")
    ap.add_argument("--preview", help="also render a contact sheet to this PNG")
    ap.add_argument("--samples", type=int, default=48)
    ap.add_argument("--no-export", action="store_true")
    ap.add_argument("--env", action="store_true", help="also export the scenery")
    ap.add_argument("--env-only", action="store_true")
    args = ap.parse_args()
    names = args.only or list(BUILDINGS)
    if args.env or args.env_only:
        for p in export_env(args.only if args.env_only else None):
            print(f"{os.path.relpath(p, ROOT)}  {os.path.getsize(p) // 1024} KB")
        if args.env_only:
            return
    if not args.no_export:
        for name in names:
            for tier in tiers_of(name):
                p = export(name, tier)
                print(f"{os.path.relpath(p, ROOT)}  {os.path.getsize(p) // 1024} KB")
    if args.preview:
        preview(names, os.path.abspath(args.preview), args.samples)
        print("preview:", args.preview)


if __name__ == "__main__":
    main()
