"""Render a building's moving parts frame by frame, the way WorldRenderer moves them, to check them by eye: parts that
pass through others, float free, or move in ways that don't make sense.

    python3 tools/models/building_frames.py assembler_2 out_dir [seconds] [frames] [yaw] [distance]

It writes out_dir/<model>_NNN.png for each frame and out_dir/<model>_sheet.png with them all. The poses copy
WorldRenderer.update: spin_ parts turn about their upright axis (drill bores also plunge, cranes slew), roll_ parts turn
about their X, bob_ parts move up and down, swing_ parts rock, arm_/elbow_/wrist_ follow ArmMoves, and sun_ parts turn
and tilt towards the Sun.
"""
import json
import math
import os
import re
import shutil
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
from glbedit import Glb  # noqa: E402
import scene_preview  # noqa: E402

# ---- WorldRenderer's rules ----


def spin_speed(name):
    if "table" in name:
        return 0.5
    if "bore" in name:
        return 10.0
    if "string" in name:
        return 8.0
    if "bit" in name:
        return 9.0
    if any(k in name for k in ("fan", "rotor", "vent")):
        return 7.0
    if "beacon" in name:
        return 4.0
    if "loom" in name or "pulley" in name:
        return 3.0
    if "drum" in name:
        return 1.5
    if any(k in name for k in ("radar", "scope", "dome", "dish")):
        return 0.9
    return 2.0


def bob_stroke(name):
    if "bit" in name:
        return 0.07, 1.6
    if "crane" in name:
        return 0.12, 0.8
    if "piston" in name:
        return 0.05, 3.0
    return 0.04, 2.0


def rot_y(a, squash=1.0, dy=0.0):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c * squash, 0, s, 0], [0, 1, 0, dy], [-s * squash, 0, c, 0], [0, 0, 0, 1.0]])


def roll_x(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0, 0], [0, c, -s, 0], [0, s, c, 0], [0, 0, 0, 1.0]])


def rock_z(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s, 0, 0], [s, c, 0, 0], [0, 0, 1, 0], [0, 0, 0, 1.0]])


def move_y(dy):
    m = np.eye(4)
    m[1, 3] = dy
    return m


def sun_part(yaw, tilt, squash=1.0):
    c, s = math.cos(yaw), math.sin(yaw)
    ct, st = math.cos(tilt), math.sin(tilt)
    turn = np.array([[c, 0, s, 0], [0, 1, 0, 0], [-s, 0, c, 0], [0, 0, 0, 1.0]])
    lean = np.array([[squash, 0, 0, 0], [0, ct, -st, 0], [0, st, ct, 0], [0, 0, 0, 1.0]])
    return turn @ lean


ARM_KEYS = [(0.0, 0.0, 0.0, 0.0), (0.8, 0.0, -0.28, 0.12), (1.4, 0.0, 0.0, 0.0), (2.6, 1.0, 0.12, -0.1),
            (3.3, 1.0, -0.16, 0.08), (4.0, 1.0, 0.1, 0.0), (5.2, 0.0, 0.0, 0.0), (5.9, 0.0, -0.24, 0.1),
            (6.3, 0.0, -0.18, 0.2), (6.7, 0.0, -0.24, 0.1), (7.3, 0.0, 0.0, 0.0), (8.0, 0.0, 0.0, 0.0)]


def arm_pose(t, k, swing=1.3, round_=8.0):
    tt = t + k * 2.3
    n = math.floor(tt / round_)
    u = tt - n * round_
    side = 1.0 if (int(n) + k) % 2 == 0 else -1.0
    for a, b in zip(ARM_KEYS, ARM_KEYS[1:]):
        if u <= b[0]:
            x = (u - a[0]) / (b[0] - a[0])
            x = x * x * (3 - 2 * x)
            return ((a[1] + (b[1] - a[1]) * x) * swing * side, a[2] + (b[2] - a[2]) * x, a[3] + (b[3] - a[3]) * x)
    return 0.0, 0.0, 0.0


#: An arm's round with reach poses (see assembler_reach.py and WorldRenderer's ArmMoves): (seconds, where, holding).
REACH_KEYS = [(0.0, "tableUp", 0), (1.2, "rackUp", 0), (1.7, "rack", 0), (1.8, "rack", 1), (2.3, "rackUp", 1),
              (3.5, "tableUp", 1), (4.0, "table", 1), (4.35, "fitA", 1), (4.7, "fitB", 1), (5.0, "table", 1),
              (5.05, "table", 0), (5.5, "tableUp", 0), (8.0, "tableUp", 0)]
FIT = 0.12


def reach_pose(t, k, reach):
    """(yaw, elbow, wrist, holding) for arm k at time t, going between the poses in its [reach] (from its extras)."""
    tt = t + k * 2.3
    n = math.floor(tt / 8.0)
    u = tt - n * 8.0
    racks = reach["racks"]
    side = racks[int(n + k) % len(racks)] if racks else None

    def at(where):
        if where.startswith("rack") and side is None:
            where = "table" if where == "rack" else "tableUp"
        if where == "rack":
            return side[:3]
        if where == "rackUp":
            return side[3:]
        if where in ("fitA", "fitB"):
            y, e, w = reach["table"]
            return [y, e, w + (FIT if where == "fitA" else -FIT)]
        return reach[where]

    for a, b in zip(REACH_KEYS, REACH_KEYS[1:]):
        if u <= b[0]:
            x = (u - a[0]) / (b[0] - a[0])
            x = x * x * (3 - 2 * x)
            pa, pb = at(a[1]), at(b[1])
            return tuple(pa[i] + (pb[i] - pa[i]) * x for i in range(3)) + (a[2],)
    return tuple(reach["tableUp"]) + (0,)


def pose_at(names, t, sun_elev_deg=35.0, sun_az=200.0, angle=0.0, daylight=1.0, fold=0.0, extras=None):
    """Every moving node's pose (name -> 4x4 to post-multiply) at time t, as WorldRenderer.update sets it."""
    pose = {}
    spins = [n for n in names if n.startswith("spin_")]
    for i, n in enumerate(spins):
        plunge = -0.025 * (0.5 - 0.5 * math.cos(t * 3.2 + i)) if ("bore" in n or "string" in n) else 0.0
        a = 1.1 * math.sin(t * 0.35 + i * 1.7) if "crane" in n else 0.5 * math.sin(t * 0.3 + i) if "gantry" in n else t * spin_speed(n) + i
        pose[n] = rot_y(a, dy=plunge)
    arms = sorted(n for n in names if n.startswith("arm_"))
    for k, n in enumerate(arms):
        reach = (extras or {}).get(n)
        key = n[len("arm_"):]
        if reach:
            yaw, elbow, wrist, held = reach_pose(t, k, reach)
            s = 1.0 if held else 1e-4
            pose["held_" + key] = np.diag([s, s, s, 1.0])
        else:
            yaw, elbow, wrist = arm_pose(t, k)
        pose[n] = rot_y(yaw)
        if "elbow_" + key in names:
            pose["elbow_" + key] = rock_z(elbow)
        if "wrist_" + key in names:
            pose["wrist_" + key] = rock_z(wrist)
    for i, n in enumerate(n for n in names if n.startswith("roll_")):
        pose[n] = roll_x(t * spin_speed(n) + i)
    for i, n in enumerate(n for n in names if n.startswith("bob_")):
        depth, speed = bob_stroke(n)
        pose[n] = move_y(-depth * (0.5 - 0.5 * math.cos(t * speed + i * 1.3)))
    for i, n in enumerate(n for n in names if n.startswith("swing_")):
        pose[n] = rock_z(0.35 * math.sin(t * 0.9 + i))
    e = math.radians(sun_elev_deg)
    a = math.radians(sun_az)
    sx, sz = math.cos(e) * math.cos(a), math.cos(e) * math.sin(a)
    sun_angle = math.atan2(-sz, sx)
    for n in names:
        if n.startswith("sun_"):
            m = re.search(r"_t(\d+)$", n)
            most = float(m.group(1)) if m else 0.0
            want = min(max(90.0 - sun_elev_deg - 20.0, 0.0), most) * daylight * (1 - fold)
            pose[n] = sun_part(sun_angle + angle + math.pi / 2, math.radians(want), 1 - 0.85 * fold)
    return {k: v.tolist() for k, v in pose.items()}


def frames(model, out, seconds=8.0, count=16, yaw=0.785, distance=2.6, pitch=28.0, sun_moves=False, width=480, height=480,
           lift=None):
    os.makedirs(out, exist_ok=True)
    path = model if model.endswith(".glb") else os.path.join(scene_preview.MODELS, model + ".glb")
    m = Glb(path)
    model_name = os.path.basename(path)[:-4]
    names = [n.get("name", "") for n in m.g["nodes"]]
    if lift is None:
        # Aim at the middle of the building's height.
        ys = [m.world(i)[1, 3] for i, _ in enumerate(m.g["nodes"])]
        top = max(float((p.attrs["POSITION"] @ w[:3, :3].T + w[:3, 3])[:, 1].max())
                  for i, w in m.mesh_nodes() for p in m.meshes[m.g["nodes"][i]["mesh"]])
        lift = top * 0.45
    times = [seconds * k / count for k in range(count)]
    poses = []
    extras = {n.get("name", ""): n["extras"] for n in m.g["nodes"] if "extras" in n}
    for k, t in enumerate(times):
        elev = 10 + 50 * k / max(1, count - 1) if sun_moves else 35.0
        poses.append(pose_at(names, t, sun_elev_deg=elev, extras=extras))
    scene = {"elevation": 35.0, "azimuth": 200.0, "daylight": 1.0, "width": width, "height": height,
             "camera": {"yaw": yaw, "pitch": pitch, "distance": distance, "lift": lift},
             "buildings": [{"model": model, "x": 0.0, "y": 0.0, "angle": 0.0, "frames": poses}]}
    work = os.path.join(out, model_name + "_scene")
    shutil.rmtree(work, ignore_errors=True)
    os.makedirs(work)
    pack = scene_preview.Pack(work)
    pack.add("terrain", np.eye(4), tag="terrain")
    pack.add("sky", np.eye(4), tag="sky")
    pack.add(path, scene_preview.root(0, 0, 0), tag="building", frames=poses)
    meta = scene_preview.lighting(scene)
    meta["frameCount"] = count
    pack.write(meta)
    png = os.path.join(out, model_name + ".png")
    scene_preview.shoot(work, png)
    from PIL import Image, ImageDraw
    cols = 4
    rows = (count + cols - 1) // cols
    tw, th = width // 2, height // 2
    sheet = Image.new("RGB", (cols * tw, rows * th), (255, 255, 255))
    for k in range(count):
        im = Image.open(png.replace(".png", f"_{k:03d}.png")).convert("RGB").resize((tw, th))
        ImageDraw.Draw(im).text((6, 4), f"t={times[k]:.2f}s", fill=(255, 255, 0))
        sheet.paste(im, ((k % cols) * tw, (k // cols) * th))
    sheet.save(os.path.join(out, model_name + "_sheet.png"))
    return os.path.join(out, model_name + "_sheet.png")


if __name__ == "__main__":
    a = sys.argv
    print(frames(a[1], a[2], float(a[3]) if len(a) > 3 else 8.0, int(a[4]) if len(a) > 4 else 16,
                 float(a[5]) if len(a) > 5 else 0.785, float(a[6]) if len(a) > 6 else 2.6))
