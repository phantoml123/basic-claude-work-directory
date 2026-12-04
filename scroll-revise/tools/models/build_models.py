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
import asteroids  # noqa: E402,F401  (registers the asteroids, the mining charge and their pieces)
from sb import BUILDINGS4, SHAPES, LEVELS  # noqa: E402
import sb_batch1, sb_batch2, sb_batch3, sb_batch4, sb_projects  # noqa: E402,F401  (register the Star Birds style buildings)
SINGLES.update(sb_batch4.SINGLES)  # the cargo rocket
import environment as env  # noqa: E402
import scenery  # noqa: E402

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
    if name in BUILDINGS4:
        BUILDINGS4[name](root, tier)
    elif name in SINGLES:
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
        ("terrain", lambda: scenery.terrain(TEX, "moon")),
        ("terrain_mercury", lambda: scenery.terrain(TEX, "mercury")),
        ("terrain_venus", lambda: scenery.terrain(TEX, "venus")),
        ("terrain_mars", lambda: scenery.terrain(TEX, "mars")),
        ("terrain_ceres", lambda: scenery.terrain(TEX, "ceres")),
        ("terrain_callisto", lambda: scenery.terrain(TEX, "callisto")),
        ("sky", lambda: scenery.sky(TEX, "moon")),
        ("sky_mercury", lambda: scenery.sky(TEX, "mercury")),
        ("sky_venus", lambda: scenery.sky(TEX, "venus")),
        ("sky_mars", lambda: scenery.sky(TEX, "mars")),
        ("sky_ceres", lambda: scenery.sky(TEX, "ceres")),
        ("sky_callisto", lambda: scenery.sky(TEX, "callisto")),
        ("earth", lambda: env.earth(TEX, NASA)),
        ("jupiter", lambda: scenery.jupiter(TEX, NASA)),
        ("sun", env.sun),
        ("sun_halo", lambda: env.sun_halo(TEX)),
        ("tile", lambda: env.tile_marker("tile", "tile_line")),
        ("select", env.selection_marker),
        ("select_round", env.selection_round),
        ("boundary", env.boundary),
        ("levelup_ring", env.levelup_ring),
        ("venus_platform", lambda: __import__("venus").platform()),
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
    if name in BUILDINGS4:
        return tuple(range(1, LEVELS[name] + 1))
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
    if name in SHAPES:
        s = SHAPES[name]
        return (2 * s[1], 2 * s[1]) if s[0] == "circle" else (s[1], s[2])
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


# A small base for each world's scene preview: (model, x, y, turned). x, y are the footprint's centre.
SCENE_BASES = {
    "moon": [("lander_2", 0, 0, False), ("solar_2", 2, 0, False), ("solar_2", 2, 1, False), ("drill_2", -1, 1, False),
             ("storage_1", 0, -2, False), ("lab_2", -2, -1, False), ("battery_2", 1, -1, False), ("drone_bay_2", -1.5, -3, False)],
    "mercury": [("lander_2", 0, 0, False), ("solar_2", 2, 1, False), ("radiator_2", -1.5, 1, False), ("thermal_storage_2", 1, -1, False),
                ("drill_2", -2, -1, False), ("smelter_1", 0, -2, False), ("lab_1", 2, -2, False)],
    "venus": [("lander_2", 0, 0, False), ("lift_cell_2", 2, 0, False), ("lift_cell_2", -2, 0, False), ("solar_2", 1, 2, False),
              ("solar_2", 2, 2, False), ("acid_condenser_2", -1, 2, False), ("carbon_cracker_2", -2, -2, False),
              ("dredge_2", 2, -2, False), ("sky_foundry_1", 0, -2.5, False), ("battery_2", -2, 2, False)],
    "mars": [("lander_2", 0, 0, False), ("solar_2", 2, 0, False), ("fuel_cell_2", -2, 0, False), ("sabatier_1", 1, -2, False),
             ("ice_miner_2", -1, 2, False), ("battery_2", 1, 1, False), ("lab_1", -2, -2, False)],
    "ceres": [("lander_2", 0, 0, False), ("cryo_vault_2", 2, 0, False), ("defence_2", -2, 1, False), ("fission_2", 1, -2, False),
              ("drill_2", -1, -1, False), ("ice_miner_1", 2, 2, False), ("lab_1", -2, -2, False)],
    "callisto": [("lander_2", 0, 0, False), ("fission_2", 2, 0, False), ("ice_miner_2", -1, 1, False), ("observatory_2", -2.5, -1.5, False),
                 ("battery_2", 1, -2, False), ("fuel_refinery_1", 2, 2, False)],
}
# Per world: sky body (model, scale), sun (Cycles strength, colour, elevation, azimuth, disc scale), ambient colour, camera yaw.
SCENE_LIGHT = {
    "moon": (("earth", 4.0), (6.0, (1.0, 0.9, 0.76), 42, 250, 2.4), (0.45, 0.5, 0.7), 38.5),
    "mercury": (None, (6.0, (1.0, 0.88, 0.7), 45, 240, 6.5), (0.6, 0.45, 0.5), 150),
    "venus": (None, (5.2, (1.0, 0.92, 0.78), 40, 250, 3.2), (0.85, 0.7, 0.55), 120),
    "mars": (None, (4.6, (1.0, 0.85, 0.68), 42, 250, 1.6), (0.75, 0.55, 0.5), 120),
    "ceres": (None, (4.4, (1.0, 0.92, 0.82), 40, 250, 0.8), (0.4, 0.42, 0.65), 70),
    "callisto": (("jupiter", 18.0), (4.0, (1.0, 0.9, 0.75), 38, 200, 0.5), (0.5, 0.42, 0.6), 38.5),
}
# The preview shots: (time of day, camera pitch, distance, height of the point looked at). "base" is the
# usual view over the base; "horizon" is zoomed right in, looking out at the horizon and the sky.
SCENE_VIEWS = {"day": ("day", 22, 11.5, 0.4), "night": ("night", 22, 11.5, 0.4), "horizon": ("day", 9, 5.0, 0.9)}
# At night: no sun, a dim cool ambient light, and the sky a little dimmer (Mars's dusty sky much dimmer).
NIGHT_AMBIENT = 0.3
NIGHT_SKY = {"mars": 0.15, "venus": 0.25}
# The biggest grid on each world, outlined in the preview to show the ground under it is clear.
SCENE_GRID = {"moon": 11, "mercury": 9, "venus": 9, "mars": 9, "ceres": 9, "callisto": 9}


def scene_preview(world, path, samples=40, res=(1600, 900)):
    """Render a world roughly as the game shows it: its ground, sky, rocks, sky body and a small base,
    lit by its sun, with the game's camera and colour look (AgX, punchy)."""
    import math
    kit.reset()
    kit.EMISSION_SCALE = EXPORT_EMISSION
    make_textures()
    scenery.terrain(TEX, world)
    scenery.sky(TEX, world)
    body, (sun_e, sun_c, sun_el, sun_az, sun_scale), amb, yaw = SCENE_LIGHT[world]

    def imp(name, loc, scale=1.0, rot=0.0):
        before = set(bpy.data.objects)
        bpy.ops.import_scene.gltf(filepath=os.path.join(OUT, f"{name}.glb"))
        new = [o for o in bpy.data.objects if o not in before and o.parent is None]
        for o in new:
            o.location = loc
            o.scale = (scale, scale, scale)
            o.rotation_euler = (0, 0, rot)
        return new
    for name, x, y, turned in SCENE_BASES[world]:
        if os.path.exists(os.path.join(OUT, f"{name}.glb")):
            imp(name, (x, y, 0), rot=math.pi / 2 if turned else 0.0)
    # The biggest build grid, as the game draws its tiles.
    n = SCENE_GRID[world]
    before = set(bpy.data.objects)
    bpy.ops.import_scene.gltf(filepath=os.path.join(OUT, "tile.glb"))
    tile = [o for o in bpy.data.objects if o not in before and o.parent is None][0]
    k = n // 2
    for i in range(-k, k + 1):
        for j in range(-k, k + 1):
            t = tile if (i, j) == (-k, -k) else tile.copy()
            if t is not tile:
                bpy.context.scene.collection.objects.link(t)
            t.location = (i, j, 0.004)
    if body:
        bname, s = body
        far = min(70 + s * 2.5, 86 - s)
        gx, gy, gz = -0.62 * far, 0.03 * far + s * 0.5, -0.78 * far   # the game's placement (y up)
        parts = env.earth(TEX, NASA) if bname == "earth" else scenery.jupiter(TEX, NASA)
        for o in parts:
            o.location = (gx, -gz, gy)
            o.scale = (s, s, s)
    el, az = math.radians(sun_el), math.radians(sun_az)
    sd = (math.cos(el) * math.cos(az), math.cos(el) * math.sin(az), math.sin(el))
    sun_disc = imp("sun", (sd[0] * 80, sd[1] * 80, sd[2] * 80), sun_scale)
    # As in the game, the sky, the sun's disc and Earth or Jupiter are only seen: they don't block the
    # sunlight or light the ground (the game lights it with its own ambient light).
    for o in bpy.data.objects:
        if o.name.startswith(("sky", "sun", "earth", "jupiter")) and o.type == "MESH":
            o.visible_shadow = False
            o.visible_diffuse = False
            o.visible_glossy = False
            o.visible_transmission = False
    # Tiles drawn faintly, as the game draws them when you're not placing a building.
    for m in bpy.data.materials:
        if m.name.startswith("tile"):
            b = m.node_tree.nodes.get("Principled BSDF")
            if b:
                b.inputs["Alpha"].default_value = 0.22
                b.inputs["Emission Strength"].default_value = 0.4
                m.surface_render_method = "BLENDED"

    scene = bpy.context.scene
    scene.render.engine = "CYCLES"
    scene.cycles.samples = samples
    scene.cycles.use_denoising = True
    scene.render.resolution_x, scene.render.resolution_y = res
    scene.view_settings.view_transform = "AgX"
    scene.view_settings.look = "AgX - Punchy"
    w = bpy.data.worlds.new("ambient")
    w.use_nodes = True
    bg = w.node_tree.nodes["Background"]
    bg.inputs["Color"].default_value = (*amb, 1)
    bg.inputs["Strength"].default_value = 0.9
    scene.world = w
    ld = bpy.data.lights.new("sun", "SUN")
    ld.energy, ld.color, ld.angle = sun_e, sun_c, 0.03
    sun = bpy.data.objects.new("sun_light", ld)
    sky_mats = [m for m in bpy.data.materials if m.name.startswith("sky")]
    scene.collection.objects.link(sun)
    sun.rotation_mode = "QUATERNION"
    sun.rotation_quaternion = kit.Vector((-sd[0], -sd[1], -sd[2])).to_track_quat("-Z", "Y")
    cd = bpy.data.cameras.new("cam")
    cd.sensor_fit = "VERTICAL"
    cd.angle = math.radians(34)
    cd.clip_end = 600
    cam = bpy.data.objects.new("cam", cd)
    scene.collection.objects.link(cam)
    scene.camera = cam
    for view, (time, pitch, dist, lift) in SCENE_VIEWS.items():
        night = time == "night"
        ld.energy = 0.0 if night else sun_e
        for o in sun_disc:
            o.hide_render = night
        bg.inputs["Strength"].default_value = NIGHT_AMBIENT if night else 0.9
        bg.inputs["Color"].default_value = (amb[0] * 0.8, amb[1] * 0.85, amb[2], 1) if night else (*amb, 1)
        for m in sky_mats:
            b = m.node_tree.nodes["Principled BSDF"]
            if "day" not in m:
                m["day"] = b.inputs["Emission Strength"].default_value
            b.inputs["Emission Strength"].default_value = m["day"] * (NIGHT_SKY.get(world, 0.75) if night else 1.0)
        yw, pt = math.radians(yaw), math.radians(pitch)
        ex, ey, ez = dist * math.cos(pt) * math.sin(yw), dist * math.sin(pt), dist * math.cos(pt) * math.cos(yw)
        cam.location = (ex, -ez, ey + lift)
        cam.rotation_mode = "QUATERNION"
        cam.rotation_quaternion = (kit.Vector((0, 0, lift)) - cam.location).to_track_quat("-Z", "Y")
        scene.render.filepath = path.replace(".png", f"_{view}.png")
        if world == "venus":
            sun_col = [0.0, 0.0, 0.0] if night else [c * sun_e / math.pi for c in sun_c]
            import venus_clouds as vc
            k = bg.inputs["Strength"].default_value
            _venus_view(scene, cam, scene.render.filepath, (sd[0], sd[2], -sd[1]), sun_col,
                        [a * k for a in vc.CLOUD["sky_top"]], [a * k for a in vc.CLOUD["sky_bottom"]])
        else:
            bpy.ops.render.render(write_still=True)


def _venus_view(scene, cam, path, sun_dir, sun_col, amb_top, amb_bottom):
    """A Venus preview with its clouds drawn the way the game draws them: render the scene (linear)
    and how far away each pixel's surface is, then march every pixel's ray through the cloud volume
    with venus_clouds.march (the shader's own steps) and lay the clouds over it."""
    import math
    import numpy as np
    import venus_clouds as vc
    w, h = scene.render.resolution_x, scene.render.resolution_y
    tmp = os.path.dirname(path)
    fmt = scene.render.image_settings
    old_fmt = (fmt.file_format, fmt.color_depth)
    fmt.file_format, fmt.color_depth = "OPEN_EXR", "32"
    colour = os.path.join(tmp, "_venus_colour.exr")
    scene.render.filepath = colour
    bpy.ops.render.render(write_still=True)
    # The distance to the nearest surface (sky and sun hidden; empty pixels are infinitely far).
    dm = bpy.data.materials.get("_distance") or bpy.data.materials.new("_distance")
    dm.use_nodes = True
    nt = dm.node_tree
    nt.nodes.clear()
    cd = nt.nodes.new("ShaderNodeCameraData")
    em = nt.nodes.new("ShaderNodeEmission")
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    nt.links.new(cd.outputs["View Distance"], em.inputs["Color"])
    nt.links.new(em.outputs["Emission"], out.inputs["Surface"])
    hidden = [o for o in bpy.data.objects if o.name.startswith(("sky", "sun")) and not o.hide_render]
    for o in hidden:
        o.hide_render = True
    vl = scene.view_layers[0]
    keep = (scene.cycles.samples, scene.cycles.use_denoising, scene.render.film_transparent, scene.cycles.filter_width,
            scene.cycles.max_bounces)
    scene.cycles.samples, scene.cycles.use_denoising, scene.render.film_transparent = 1, False, True
    scene.cycles.filter_width, scene.cycles.max_bounces = 0.01, 0
    vl.material_override = dm
    distance = os.path.join(tmp, "_venus_distance.exr")
    scene.render.filepath = distance
    bpy.ops.render.render(write_still=True)
    vl.material_override = None
    for o in hidden:
        o.hide_render = False
    (scene.cycles.samples, scene.cycles.use_denoising, scene.render.film_transparent, scene.cycles.filter_width,
     scene.cycles.max_bounces) = keep
    fmt.file_format, fmt.color_depth = old_fmt

    def pixels(p):
        img = bpy.data.images.load(p)
        a = np.array(img.pixels[:], dtype=np.float32).reshape(h, w, 4)   # rows from the bottom
        bpy.data.images.remove(img)
        return a
    col = pixels(colour)
    dist = pixels(distance)
    far = np.where(dist[..., 3] > 0.5, dist[..., 0], np.inf)
    # Each pixel's ray, in the game's coordinates (y up): Blender (x, y, z) is the game's (x, z, -y).
    half = math.tan(cam.data.angle / 2)
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32) + 0.5
    rx = (xs / w * 2 - 1) * half * w / h
    ry = (ys / h * 2 - 1) * half
    local = np.stack([rx, ry, -np.ones_like(rx)], axis=-1)
    local /= np.linalg.norm(local, axis=-1, keepdims=True)
    m = np.array(cam.matrix_world.to_3x3(), dtype=np.float32)
    world = local @ m.T
    dirs = np.stack([world[..., 0], world[..., 2], -world[..., 1]], axis=-1)
    loc = cam.matrix_world.translation
    eye = np.array([loc.x, loc.z, -loc.y], dtype=np.float32)
    jit = vc.jitter(xs.astype(np.float64), ys.astype(np.float64))
    vol = vc.load_noise()
    cloud, cover = vc.march(vol, eye, dirs, far, np.array(sun_dir) / np.linalg.norm(sun_dir), sun_col, amb_top,
                            amb_bottom, jitter=jit)
    rgb = cloud + (1 - cover[..., None]) * col[..., :3]
    img = bpy.data.images.new("_venus_final", w, h, alpha=True, float_buffer=True)
    img.pixels[:] = np.concatenate([rgb, np.ones((h, w, 1), np.float32)], axis=-1).ravel()
    img.save_render(path, scene=scene)
    bpy.data.images.remove(img)
    for p in (colour, distance):
        os.remove(p)
    scene.render.filepath = path


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--only", nargs="*", help="just these buildings")
    ap.add_argument("--preview", help="also render a contact sheet to this PNG")
    ap.add_argument("--samples", type=int, default=48)
    ap.add_argument("--no-export", action="store_true")
    ap.add_argument("--env", action="store_true", help="also export the scenery")
    ap.add_argument("--env-only", action="store_true")
    ap.add_argument("--scene", nargs="*", help="render these worlds' scenery previews (moon mercury mars ceres callisto)")
    ap.add_argument("--scene-dir", help="where the scene previews go")
    args = ap.parse_args()
    if args.scene:
        for w in args.scene:
            scene_preview(w, os.path.join(os.path.abspath(args.scene_dir or "."), f"scene_{w}.png"), args.samples)
            print("scene:", w, flush=True)
        return
    names = args.only or list(BUILDINGS4) + list(sb_batch4.SINGLES)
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
