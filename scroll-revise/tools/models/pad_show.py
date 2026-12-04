"""Renders the rocket pads' show to a video, with the game's own timings (PadShow.kt), to see how it looks: a Launch Pad
(final level) sending off two cargo rockets, one at a time through its one bay, then a Landing Pad taking a visiting
rocket in, unloading it and sending it home.

    venv/bin/python tools/models/pad_show.py --out DIR [--fps 12] [--samples 16] [--res 960 540] [--level 4]
    venv/bin/python tools/models/pad_show.py --out DIR --still 3 6 25   # just these moments, as pictures

Writes DIR/frames/*.png, DIR/pad_show.mp4 and DIR/pad_show.gif.
"""
import argparse
import math
import os
import shutil
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import build_models as bm  # noqa: E402  (registers every model)
import bpy  # noqa: E402
import kit  # noqa: E402
from sb_batch4 import LIFT_REST  # noqa: E402

# ---- The game's timings (keep in step with PadShow.kt) ----
DEPART, ARRIVE, UNLOAD, STOWED, SKY = 9.0, 9.0, 4.0, -0.9, 14.0


def smooth(x):
    u = min(1.0, max(0.0, x))
    return u * u * (3 - 2 * u)


def departure(u):
    """(rocket height, doors open 0..1, firing, lift height) u seconds into a take-off."""
    if u < 1.5:
        return STOWED, smooth(u / 1.5), False, STOWED
    if u < 3.5:
        z = STOWED * (1 - smooth((u - 1.5) / 2.0))
        return z, 1.0, False, z
    if u < 4.5:
        return 0.0, 1.0, True, 0.0
    a = u - 4.5
    return 0.65 * a * a, (1.0 if u < 6.5 else 1 - smooth((u - 6.5) / 1.5)), True, STOWED * smooth((u - 4.9) / 1.5)


def arrival(u):
    """(rocket height, doors open 0..1, firing, lift height) u seconds into a landing."""
    if u < 5.0:
        v = 1 - u / 5.0
        return SKY * v * v, smooth((u - 2.0) / 1.2), True, STOWED * (1 - smooth((u - 3.2) / 1.5))
    if u < 6.0:
        return 0.0, 1.0, False, 0.0
    if u < 8.0:
        z = STOWED * smooth((u - 6.0) / 2.0)
        return z, 1.0, False, z
    return STOWED, 1 - smooth((u - 8.0) / 1.0), False, STOWED


IDLE = (STOWED, 0.0, False, LIFT_REST)

# ---- The show ----
LAUNCH_AT = (0.0, 0.0)
LANDING_AT = (40.0, 0.0)   # far off, so each shot has its pad alone
# Two rockets set going together from the Launch Pad: the second waits for the first to clear the bay.
LAUNCHES = (1.0, 1.0 + DEPART)
VISIT = 20.0               # when the visitor starts coming down on the Landing Pad
# (start, length, shot): the launch pad's shot, then the landing pad's.
SHOTS = [(0.0, 19.5, "launch"), (19.5, ARRIVE + UNLOAD + DEPART + 1.0, "landing")]


def bay_state(pad, t):
    """What a pad's bay is doing t seconds into the show."""
    if pad == "launch":
        for start in LAUNCHES:
            if 0 <= t - start < DEPART:
                return departure(t - start)
        return IDLE
    u = t - VISIT
    if 0 <= u < ARRIVE:
        return arrival(u)
    u -= ARRIVE + UNLOAD
    if 0 <= u < DEPART:
        return departure(u)
    return IDLE


def build_scene(samples, res, level):
    kit.reset()
    kit.EMISSION_SCALE = 1.0
    bm.make_textures()
    pads = {}
    for pad, model, tier, at in (("launch", "launch_pad", level, LAUNCH_AT), ("landing", "landing_pad", 1, LANDING_AT)):
        root = bm.build(model, tier)
        root.location = (at[0], at[1], 0)
        bpy.context.view_layer.update()
        b = {"doors": []}
        for o in root.children:
            if o.name.startswith("bay_"):
                b["pos"], b["slide"] = o.matrix_world.translation.copy(), int(o.name.split("_r")[1][:2]) / 100.0
            elif o.name.startswith("door_"):
                b["doors"].append((o, -1.0 if o.name.split("_")[2].startswith("a") else 1.0, o.location.copy()))
            elif o.name.startswith("lift_"):
                b["lift"], b["lift_base"] = o, o.location.copy()
        rocket = bm.build("rocket", 1)
        b["rocket"] = rocket
        b["plume"] = [o for o in rocket.children if o.name.startswith("plume") and o.type == "EMPTY"][0]
        pads[pad] = b

    bpy.ops.mesh.primitive_plane_add(size=1, location=(20, 0, 0))
    floor = bpy.context.active_object
    floor.scale = (120, 60, 1)
    floor.data.materials.append(kit.material("regolith"))

    scene = bpy.context.scene
    scene.render.engine = "CYCLES"
    scene.cycles.samples = samples
    scene.cycles.use_denoising = True
    scene.render.use_persistent_data = True
    scene.render.resolution_x, scene.render.resolution_y = res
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

    # The game's lens (34 degrees of view), looking down a little lower than its usual 38 degrees so the rocket's
    # climb stays in shot longer.
    cam_data = bpy.data.cameras.new("cam")
    cam_data.sensor_fit = "VERTICAL"
    cam_data.angle = math.radians(34)
    cam = bpy.data.objects.new("cam", cam_data)
    scene.collection.objects.link(cam)
    scene.camera = cam
    return scene, cam, pads


def aim(cam, at, pitch=28, yaw=-35, dist=4.4, lift=0.75):
    target = kit.Vector((at[0], at[1], lift))
    p, y = math.radians(pitch), math.radians(yaw)
    cam.location = target + kit.Vector((math.sin(y) * math.cos(p), -math.cos(y) * math.cos(p), math.sin(p))) * dist
    cam.rotation_mode = "QUATERNION"
    cam.rotation_quaternion = (target - cam.location).to_track_quat("-Z", "Y")


def pose(pads, t):
    """Set every door, lift, rocket and exhaust as they are t seconds into the show; returns a key for the pose."""
    key = []
    for pad, b in pads.items():
        z, doors, thrust, lift = bay_state(pad, t)
        for obj, side, base in b["doors"]:
            obj.location = (base.x + side * doors * b["slide"], base.y, base.z)
        lb = b["lift_base"]
        b["lift"].location = (lb.x, lb.y, lb.z + (lift - LIFT_REST))
        rocket = b["rocket"]
        shown = z > STOWED + 0.02
        for o in [rocket] + list(rocket.children_recursive):
            o.hide_render = not shown
        rocket.location = (b["pos"].x, b["pos"].y, b["pos"].z + z)
        for o in b["plume"].children_recursive:
            o.hide_render = not (shown and thrust)
        key.append((round(z, 4), round(doors, 4), round(lift, 4), thrust and shown))
    return tuple(key)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", required=True)
    ap.add_argument("--fps", type=int, default=12)
    ap.add_argument("--samples", type=int, default=16)
    ap.add_argument("--res", type=int, nargs=2, default=(960, 540))
    ap.add_argument("--level", type=int, default=4, help="the Launch Pad's level")
    ap.add_argument("--still", type=float, nargs="*", help="just render these moments (seconds into the show)")
    args = ap.parse_args()
    out = os.path.abspath(args.out)
    os.makedirs(out, exist_ok=True)
    scene, cam, pads = build_scene(args.samples, tuple(args.res), args.level)
    if args.still:
        for t in args.still:
            shot = [s for s in SHOTS if s[0] <= t][-1][2]
            aim(cam, LAUNCH_AT if shot == "launch" else LANDING_AT)
            pose(pads, t)
            scene.render.filepath = os.path.join(out, f"still_{t:05.2f}.png")
            bpy.ops.render.render(write_still=True)
            print("still:", scene.render.filepath, flush=True)
        return
    frames = os.path.join(out, "frames")
    shutil.rmtree(frames, ignore_errors=True)
    os.makedirs(frames)
    done = {}
    n = 0
    for start, length, shot in SHOTS:
        aim(cam, LAUNCH_AT if shot == "launch" else LANDING_AT)
        for i in range(int(length * args.fps)):
            t = start + i / args.fps
            key = (shot, pose(pads, t))
            path = os.path.join(frames, f"f{n:04d}.png")
            if key in done:
                shutil.copyfile(done[key], path)   # nothing moved: the same picture again
            else:
                scene.render.filepath = path
                bpy.ops.render.render(write_still=True)
                done[key] = path
            n += 1
            print(f"frame {n} t={t:.2f}", flush=True)
    mp4 = os.path.join(out, "pad_show.mp4")
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-framerate", str(args.fps), "-i", os.path.join(frames, "f%04d.png"),
                    "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "20", mp4], check=True)
    gif = os.path.join(out, "pad_show.gif")
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", mp4, "-vf",
                    "scale=640:-1:flags=lanczos,split[a][b];[a]palettegen=max_colors=128[p];[b][p]paletteuse=dither=bayer:bayer_scale=4",
                    gif], check=True)
    print("video:", mp4, gif)


if __name__ == "__main__":
    main()
