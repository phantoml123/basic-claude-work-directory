"""Make the Assembler's robot arms really pick parts off their racks and put them on the turntable.

Before, the arms swung between the racks and the turntable by fixed angles and never touched anything: the grippers
stopped in mid-air, and on level 1 the racks were twice as far away as an arm can reach. For each arm this works out
(by searching the arm's own joints, as the game moves them) the poses that put its gripper:

    table      down on the turntable, on the arm's side of the work gear (where it sets its part down)
    tableUp    straight above that, clear of everything (where it waits, and swings from)
    racks      for each rack it fetches from: down on the top part of the stack, and straight above it

and stores them in the arm's node as glTF extras, which the game reads (WorldRenderer.arms, ArmMoves). Each arm gets a
held_<k> part in its gripper (a little gear, like the ones on the racks) that the game shows only while it's carrying
one. On level 1 the two racks are moved round to where the arms can reach them (one each). Arms never share a rack, so
two can't reach into the same one at once.

    python3 tools/models/assembler_reach.py app/src/main/assets/game/models
"""
import json
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
from glbedit import Glb, Prim, pieces  # noqa: E402
from building_frames import rock_z, rot_y  # noqa: E402

PART_R = 0.022
PART_H = 0.018
#: How high above its "down" pose an arm lifts before swinging (clear of the racks with a part in its gripper).
LIFT = 0.07


def gear(material):
    """A little gear blank (a flat hexagonal prism, in the racks' gold), its top at y = 0, hanging below."""
    sides = 6
    pos, nrm, tris = [], [], []
    top, bottom = 0.0, -PART_H
    ring = [(math.cos(2 * math.pi * k / sides + math.pi / 6) * PART_R, math.sin(2 * math.pi * k / sides + math.pi / 6) * PART_R)
            for k in range(sides)]
    for k in range(sides):
        (x0, z0), (x1, z1) = ring[k], ring[(k + 1) % sides]
        n = np.array([x0 + x1, 0, z0 + z1])
        n /= np.linalg.norm(n)
        b = len(pos)
        pos += [[x0, top, z0], [x1, top, z1], [x0, bottom, z0], [x1, bottom, z1]]
        nrm += [n] * 4
        tris += [[b, b + 2, b + 1], [b + 1, b + 2, b + 3]]
    for y, sign in ((top, 1), (bottom, -1)):
        c = len(pos)
        pos.append([0, y, 0])
        nrm.append([0, sign, 0])
        for x, z in ring:
            pos.append([x, y, z])
            nrm.append([0, sign, 0])
        for k in range(sides):
            t = [c, c + 1 + k, c + 1 + (k + 1) % sides]
            tris.append(t if sign < 0 else [t[0], t[2], t[1]])
    return Prim(material, {"POSITION": np.array(pos, np.float32), "NORMAL": np.array(nrm, np.float32)}, np.array(tris, np.int64))


class Arm:
    """Arm k's joints, and where its gripper's tip is for any pose (the game's: yaw about Y, elbow and wrist about Z)."""

    def __init__(self, m, k):
        self.m = m
        self.k = k
        names = {n.get("name", ""): i for i, n in enumerate(m.g["nodes"])}
        self.arm, self.elbow, self.wrist = names[f"arm_{k}"], names[f"elbow_{k}"], names[f"wrist_{k}"]
        self.par = m.parents()
        # The gripper's tip: the bottom of the wrist's own pieces, in the wrist's frame.
        w = m.world(self.wrist)
        pts = np.concatenate([p.attrs["POSITION"] for p in m.meshes[m.g["nodes"][self.wrist]["mesh"]]])
        world = pts @ w[:3, :3].T + w[:3, 3]
        low = world[:, 1] < world[:, 1].min() + 0.008
        tip_world = np.array([world[low, 0].mean(), world[low, 1].min(), world[low, 2].mean()])
        inv = np.linalg.inv(w)
        self.tip = inv[:3, :3] @ tip_world + inv[:3, 3]
        self.base = m.world(self.arm)

    def tip_at(self, yaw, elbow, wrist):
        a = self.base @ rot_y(yaw)
        e = a @ self.m.local(self.elbow) @ rock_z(elbow)
        w = e @ self.m.local(self.wrist) @ rock_z(wrist)
        return w[:3, :3] @ self.tip + w[:3, 3], w[:3, :3] @ np.array([0, -1.0, 0])

    def yaw_to(self, point):
        """The arm's turn that points it at [point] (its X axis is along the arm)."""
        rel = np.linalg.inv(self.base)[:3, :3] @ (point - self.base[:3, 3])
        return math.atan2(-rel[2], rel[0])

    def reach(self, point):
        """(yaw, elbow, wrist) putting the gripper's tip on [point], gripper as near upright as it can; and the miss."""
        yaw = self.yaw_to(point)
        best = None
        for e in np.linspace(-1.2, 0.8, 101):
            for w in np.linspace(-1.4, 1.4, 113):
                tip, down = self.tip_at(yaw, e, w)
                miss = np.linalg.norm(tip - point)
                cost = miss + 0.01 * (1 - max(0.0, -down[1]))
                if best is None or cost < best[0]:
                    best = (cost, e, w, miss)
        _, e, w, miss = best
        # Refine.
        step = 0.02
        for _ in range(60):
            improved = False
            for de, dw in ((step, 0), (-step, 0), (0, step), (0, -step)):
                tip, down = self.tip_at(yaw, e + de, w + dw)
                m2 = np.linalg.norm(tip - point)
                c2 = m2 + 0.01 * (1 - max(0.0, -down[1]))
                if c2 < best[0]:
                    best = (c2, e + de, w + dw, m2)
                    e, w = e + de, w + dw
                    improved = True
            if not improved:
                step /= 2
        return [round(yaw, 4), round(float(e), 4), round(float(w), 4)], float(best[3])


def static_points(m, near, radius, below):
    """Every static vertex (not on a moving part) within [radius] of [near] horizontally and below [below]."""
    par = m.parents()

    def moving(i):
        while True:
            if m.g["nodes"][i].get("name", "").startswith(("arm_", "elbow_", "wrist_", "spin_", "held_")):
                return True
            if i not in par:
                return False
            i = par[i]

    out = []
    for i, w in m.mesh_nodes():
        if moving(i):
            continue
        for p in m.meshes[m.g["nodes"][i]["mesh"]]:
            v = p.attrs["POSITION"] @ w[:3, :3].T + w[:3, 3]
            d = np.hypot(v[:, 0] - near[0], v[:, 2] - near[2])
            out.append(v[(d < radius) & (v[:, 1] < below)])
    return np.concatenate(out)


def move_racks(m, moves):
    """Level 1: turn each rack's pieces round the middle by an angle (keeping it facing the turntable)."""
    par = m.parents()
    for i, w in m.mesh_nodes():
        n = m.g["nodes"][i]
        under = i
        skip = False
        while under in par:
            under = par[under]
            if m.g["nodes"][under].get("name", "").startswith(("arm_", "spin_")):
                skip = True
        if skip or n.get("name", "").startswith(("arm_", "elbow_", "wrist_")):
            continue
        inv = np.linalg.inv(w)
        for p in m.meshes[n["mesh"]]:
            v = p.attrs["POSITION"] @ w[:3, :3].T + w[:3, 3]
            nr = p.attrs["NORMAL"] @ w[:3, :3].T
            lab = pieces(v, p.tris)
            for piece in np.unique(lab):
                sel = lab == piece
                idx = np.unique(p.tris[sel].ravel())
                pts = v[idx]
                ext = pts.max(0) - pts.min(0)
                c = pts.mean(0)
                for at, angle in moves:
                    if np.hypot(c[0] - at[0], c[2] - at[1]) < 0.085 and ext.max() < 0.17:
                        cs, sn = math.cos(angle), math.sin(angle)
                        r = np.array([[cs, 0, sn], [0, 1, 0], [-sn, 0, cs]])
                        v[idx] = v[idx] @ r.T
                        nr[idx] = nr[idx] @ r.T
                        break
            p.attrs["POSITION"] = (v @ inv[:3, :3].T + inv[:3, 3]).astype(np.float32)
            p.attrs["NORMAL"] = (nr @ inv[:3, :3].T).astype(np.float32)
    # Where the racks are now (their nodes stay put: other pieces hang under them).
    out = []
    for at, angle in moves:
        cs, sn = math.cos(angle), math.sin(angle)
        out.append(np.array([at[0] * cs + at[1] * sn, 0.125, -at[0] * sn + at[1] * cs]))
    return out


def fix(path, level):
    m = Glb(path)
    names = {n.get("name", ""): i for i, n in enumerate(m.g["nodes"])}
    if any(n.startswith("held_") for n in names):
        return "already done"
    if level == 1:
        # Each rack round by 45 degrees, to the arm beside it.
        racks = move_racks(m, [((0.33, 0.0), math.pi / 4), ((-0.33, 0.0), math.pi / 4)])
    else:
        racks = [m.world(i)[:3, 3] for n, i in sorted(names.items()) if n.startswith("rack") and n.endswith("_g")]
    arms = sorted(int(n[4:]) for n in names if n.startswith("arm_"))
    accent = next(i for i, mt in enumerate(m.g["materials"]) if mt.get("name") == "assembler_trim")
    # The work gear on the turntable is on a moving part (spin_table): its top, from its own nodes.
    gear_top = max((m.world(i)[1, 3] for n, i in names.items() if n.startswith("work_gear")), default=0.165) + 0.012
    report = {}
    used = set()
    for k in arms:
        arm = Arm(m, k)
        base = arm.base[:3, 3]
        # On the work gear, on the arm's side of the middle.
        side = base[[0, 2]] / np.linalg.norm(base[[0, 2]])
        drop = np.array([side[0] * 0.07, gear_top + PART_H, side[1] * 0.07])
        table, miss_t = arm.reach(drop)
        table_up, _ = arm.reach(drop + [0, LIFT, 0])
        # The racks this arm fetches from: the nearest ones nobody else uses (both sides when there's room).
        by_dist = sorted(range(len(racks)), key=lambda r: np.hypot(*(racks[r] - base)[[0, 2]]))
        mine = [r for r in by_dist if r not in used and np.hypot(*(racks[r] - base)[[0, 2]]) < 0.3]
        mine = mine[:2] if len(arms) * 2 <= len(racks) else mine[:1]
        used.update(mine)
        rack_poses = []
        for r in mine:
            pts = static_points(m, racks[r], 0.045, 0.4)
            top = pts[:, 1].max()
            pick = np.array([racks[r][0], top + 0.002, racks[r][2]])
            down, miss_r = arm.reach(pick)
            up, _ = arm.reach(pick + [0, LIFT, 0])
            rack_poses.append(down + up)
            report[f"arm {k} rack {r}"] = round(miss_r, 4)
        report[f"arm {k} table"] = round(miss_t, 4)
        m.g["nodes"][arm.arm]["extras"] = {"table": table, "tableUp": table_up, "racks": rack_poses}
        held = m.add_node(f"held_{k}", arm.wrist, translation=arm.tip.tolist())
        m.add_mesh(held, [gear(accent)], name=f"held_{k}")
    m.save(path)
    return report


if __name__ == "__main__":
    folder = sys.argv[1]
    for lv in (1, 2, 3, 4):
        print(f"assembler_{lv}:", json.dumps(fix(os.path.join(folder, f"assembler_{lv}.glb"), lv)))
