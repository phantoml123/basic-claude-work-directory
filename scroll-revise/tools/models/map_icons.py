"""Icons for the system projects on the game's Solar System map, in the same toy style as the
buildings: a Relay Network satellite, a cluster of Dyson Swarm collectors, a Fusion Torch ship and the
Interstellar Starship. Rendered with a transparent background.

    venv/bin/python tools/models/map_icons.py   # -> app/src/main/assets/game/map/icon_*.png"""
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import bpy  # noqa: E402
from mathutils import Vector  # noqa: E402

import kit  # noqa: E402

OUT = os.path.join(HERE, "..", "..", "app", "src", "main", "assets", "game", "map")
kit.PALETTE["mirror"] = ("#ffdf8f", 0.35, 0.22, 0.55)
kit.PALETTE["solar_cell"] = ("#2f5fd0", 0.3, 0.22, 0.05)


def relay():
    kit.box("bus", (0.55, 0.55, 0.62), mat="hull", bevel=0.05)
    kit.box("foil", (0.57, 0.57, 0.18), loc=(0, 0, -0.12), mat="sparks", bevel=0.02)
    for side in (-1, 1):
        kit.pipe(f"boom{side}", (side * 0.28, 0, 0.05), (side * 0.55, 0, 0.05), r=0.03, mat="metal")
        for k in range(3):
            x = side * (0.62 + 0.36 * k)
            kit.box(f"wing{side}{k}", (0.33, 0.62, 0.03), loc=(x, 0, 0.05), mat="solar_cell", bevel=0.01)
            kit.box(f"frame{side}{k}", (0.34, 0.64, 0.015), loc=(x, 0, 0.03), mat="metal", bevel=0.005)
    kit.dish("dish", 0.36, 0.14, loc=(0, -0.05, 0.52), mat="hull", rot=(math.radians(-25), 0, 0))
    kit.pipe("feed", (0, -0.05, 0.45), (0, -0.2, 0.78), r=0.018, mat="metal")
    kit.sphere("feed_tip", 0.04, loc=(0, -0.2, 0.8), mat="glow_bits")
    kit.lamp("beacon", (0.2, 0.28, 0.33), mat="glow_bits", r=0.035)


def dyson():
    # Seven hexagonal mirrors in a gently curved honeycomb, on a little hub.
    r = 0.42
    spots = [(0, 0)] + [(1.75 * r * math.cos(a), 1.75 * r * math.sin(a)) for a in (i * math.pi / 3 + math.pi / 6 for i in range(6))]
    for i, (x, y) in enumerate(spots):
        z = -0.12 * (x * x + y * y)
        tilt_x, tilt_y = -0.25 * y, 0.25 * x
        kit.cyl(f"mirror{i}", r, 0.04, loc=(x, y, z), mat="mirror", verts=6, bevel=0.01, rot=(tilt_x, tilt_y, math.pi / 6))
        kit.cyl(f"back{i}", r * 0.96, 0.03, loc=(x, y, z - 0.035), mat="dark", verts=6, bevel=0.005, rot=(tilt_x, tilt_y, math.pi / 6))
    kit.cyl("hub", 0.13, 0.35, loc=(0, 0, -0.22), mat="hull", verts=24)
    kit.lamp("hub_light", (0, 0, -0.42), mat="glow_sparks", r=0.05)


def torch():
    # A long spine with a crew module at the front, fuel tanks, radiators, and a fusion torch at the back.
    ax = (0, math.pi / 2, 0)
    kit.cyl("spine", 0.09, 2.6, loc=(0, 0, 0), mat="panel", rot=ax, verts=16)
    kit.sphere("crew", 0.3, loc=(1.3, 0, 0), mat="hull", scale=(1.3, 1, 1))
    kit.window_strip("crew_win", 0.3, (1.46, 0, 0.12), rot=(0, 0, math.pi / 2))
    for i in range(4):
        a = i * math.pi / 2 + math.pi / 4
        kit.cyl(f"tank{i}", 0.13, 0.9, loc=(0.3, 0.2 * math.cos(a), 0.2 * math.sin(a)), mat="hull_warm", rot=ax, verts=16)
    for side in (-1, 1):
        kit.box(f"radiator{side}", (1.0, 0.03, 0.42), loc=(-0.45, side * 0.32, 0), mat="dark", bevel=0.01)
    kit.cyl("bell", 0.26, 0.4, loc=(-1.4, 0, 0), mat="metal", rot=ax, r2=0.1, verts=24)
    kit.cyl("plume", 0.22, 1.3, loc=(-2.2, 0, 0), mat="fire_core", rot=ax, r2=0.02, verts=24)
    kit.cyl("plume_glow", 0.34, 1.6, loc=(-2.3, 0, 0), mat="fire_outer", rot=ax, r2=0.05, verts=24)


def starship():
    # A shield at the front, a long truss, a spinning habitat ring, and a big engine at the back.
    ax = (0, math.pi / 2, 0)
    kit.cyl("shield", 0.75, 0.12, loc=(1.6, 0, 0), mat="hull_warm", rot=ax, verts=48, r2=0.65)
    kit.cyl("truss", 0.08, 3.0, loc=(0, 0, 0), mat="metal", rot=ax, verts=12)
    ring = kit.torus("ring", 0.62, 0.11, loc=(0.6, 0, 0), mat="hull", rot=ax)
    for k in range(4):
        a = k * math.pi / 2
        kit.pipe(f"spoke{k}", (0.6, 0, 0), (0.6, 0.6 * math.cos(a), 0.6 * math.sin(a)), r=0.025, mat="metal")
    kit.torus("ring_lights", 0.62, 0.035, loc=(0.6, 0, 0), mat="window", rot=ax)
    for i in range(3):
        kit.cyl(f"module{i}", 0.2, 0.32, loc=(-0.2 - 0.36 * i, 0, 0), mat="panel" if i % 2 else "hull", rot=ax, verts=20)
    kit.cyl("engine", 0.32, 0.5, loc=(-1.45, 0, 0), mat="metal", rot=ax, r2=0.16, verts=32)
    kit.cyl("drive", 0.26, 1.4, loc=(-2.3, 0, 0), mat="glow_proofs", rot=ax, r2=0.02, verts=24)
    _ = ring


# Each icon: how to build it, how much of the scene to frame, and the point to centre on.
ICONS = {
    "relay": (relay, 3.3, (0, 0, 0.15)),
    "dyson": (dyson, 2.4, (0, 0, -0.1)),
    "torch": (torch, 6.4, (-0.7, 0, 0)),
    "starship": (starship, 6.4, (-0.45, 0, 0)),
}


def render(name, make, extent, centre, size=512, samples=64):
    kit.reset()
    make()
    scene = bpy.context.scene
    scene.render.engine = "CYCLES"
    scene.cycles.samples = samples
    scene.cycles.use_denoising = True
    scene.render.film_transparent = True
    scene.render.resolution_x = scene.render.resolution_y = size
    scene.view_settings.view_transform = "AgX"
    scene.view_settings.look = "AgX - Punchy"
    w = bpy.data.worlds.new("space")
    w.use_nodes = True
    w.node_tree.nodes["Background"].inputs["Color"].default_value = (0.55, 0.6, 0.75, 1)
    w.node_tree.nodes["Background"].inputs["Strength"].default_value = 0.6
    scene.world = w
    ld = bpy.data.lights.new("sun", "SUN")
    ld.energy, ld.angle = 4.5, 0.05
    sun = bpy.data.objects.new("sun", ld)
    scene.collection.objects.link(sun)
    sun.rotation_euler = (math.radians(40), math.radians(-25), math.radians(30))
    cd = bpy.data.cameras.new("cam")
    cd.type = "ORTHO"
    cd.ortho_scale = extent
    cam = bpy.data.objects.new("cam", cd)
    scene.collection.objects.link(cam)
    d = Vector((math.cos(math.radians(30)) * math.sin(math.radians(35)), -math.cos(math.radians(30)) * math.cos(math.radians(35)),
                math.sin(math.radians(30))))
    cam.location = Vector(centre) + d * 10
    cam.rotation_mode = "QUATERNION"
    cam.rotation_quaternion = (-d).to_track_quat("-Z", "Y")
    scene.camera = cam
    scene.render.filepath = os.path.join(OUT, f"icon_{name}.png")
    bpy.ops.render.render(write_still=True)


def main():
    os.makedirs(OUT, exist_ok=True)
    only = sys.argv[1:]
    for name, (make, extent, centre) in ICONS.items():
        if only and name not in only:
            continue
        render(name, make, extent, centre)
        print("icon:", name, flush=True)


if __name__ == "__main__":
    main()
