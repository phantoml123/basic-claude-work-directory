"""Give the Assembler's robot arms joints the game can move, in place.

The arms were exported joined into the building's static meshes (one per material). This picks each arm's pieces out
by where they are (see sb_batch3.robot_arm for the arm's shape) and moves them onto three new pivots:

    arm_<i>    the arm's turning base, its X axis pointing along the arm (towards the turntable)
    elbow_<i>  the joint at the top of the upper arm: the forearm, wrist and gripper bend about its Z axis
    wrist_<i>  the joint at the end of the forearm: the wrist and gripper bend about its Z axis

The base's foot stays where it is. The game (WorldRenderer) moves the arms between the racks and the turntable.

    python3 tools/models/fix_arms.py app/src/main/assets/game/models
"""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
from glbedit import Glb, Prim, matrix_quat, pieces  # noqa: E402

REACH = 0.2


def fix(path, k):
    m = Glb(path)
    par = m.parents()
    if any(n.get("name", "").startswith("arm_") for n in m.g["nodes"]):
        return "already done"
    root = m.roots()[0]

    def under_pivot(i):
        while i in par:
            i = par[i]
            if m.g["nodes"][i].get("name", "").startswith(("spin_", "bob_", "roll_", "sun_")):
                return True
        return False

    arms = sorted((n["name"], i) for i, n in enumerate(m.g["nodes"]) if n.get("name", "").endswith("_pivot") and n["name"].startswith("arm"))
    # Each arm's frame: where it stands and which way it faces.
    frames = []
    for name, i in arms:
        p = m.world(i)[:3, 3]
        f = -np.array([p[0], 0, p[2]])
        f /= np.linalg.norm(f)
        side = np.cross(f, [0, 1, 0])
        frames.append((int(name[3:-6]), p, f, side))
    j1 = np.array([-0.02 * k, 0.22 * k])
    j2 = np.array([REACH * 0.7, 0.27 * k])
    # The pieces of each link, by arm, in world space.
    links = {(a, link): [] for a, *_ in frames for link in ("arm", "elbow", "wrist")}
    for node, w in m.mesh_nodes():
        if under_pivot(node):
            continue
        mi = m.g["nodes"][node]["mesh"]
        for pk, prim in enumerate(m.meshes[mi]):
            v = prim.attrs["POSITION"] @ w[:3, :3].T + w[:3, 3]
            n = prim.attrs["NORMAL"] @ w[:3, :3].T
            lab = pieces(v, prim.tris)
            take = np.zeros(len(prim.tris), dtype=bool)
            for piece in np.unique(lab):
                sel = lab == piece
                pts = v[prim.tris[sel].ravel()]
                for a, p, f, side in frames:
                    rel = pts - p
                    d, h, lat = rel @ f, rel[:, 1], rel @ side
                    if np.abs(lat).max() > 0.065 or d.min() < -0.09 or d.max() > REACH + 0.06 or h.min() < -0.005 or h.max() > 0.32 * k:
                        continue
                    cd, ch = d.mean(), h.mean()
                    if ch < 0.04 * k:
                        break  # the foot: stays
                    link = "arm" if cd < 0.025 else "elbow" if cd < 0.115 else "wrist"
                    sub = Prim(prim.material, {"POSITION": v, "NORMAL": n, **{kk: vv for kk, vv in prim.attrs.items() if kk not in ("POSITION", "NORMAL")}}, prim.tris).keep(sel)
                    links[(a, link)].append(sub)
                    take |= sel
                    break
            m.meshes[mi][pk] = prim.keep(~take)
    # The new pivots, and each link's pieces moved into its pivot's own space.
    for a, p, f, side in frames:
        turn = math.atan2(-f[2], f[0])
        c, s = math.cos(turn), math.sin(turn)
        rot = np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
        base = m.add_node(f"arm_{a}", root, translation=p - m.world(root)[:3, 3], rotation=matrix_quat(rot))
        elbow = m.add_node(f"elbow_{a}", base, translation=(j1[0], j1[1], 0))
        wrist = m.add_node(f"wrist_{a}", elbow, translation=(j2[0] - j1[0], j2[1] - j1[1], 0))
        for link, node in (("arm", base), ("elbow", elbow), ("wrist", wrist)):
            got = links[(a, link)]
            if not got:
                continue
            inv = np.linalg.inv(m.world(node))
            prims = []
            for g in got:
                attrs = dict(g.attrs)
                attrs["POSITION"] = (g.attrs["POSITION"] @ inv[:3, :3].T + inv[:3, 3]).astype(np.float32)
                attrs["NORMAL"] = (g.attrs["NORMAL"] @ inv[:3, :3].T).astype(np.float32)
                prims.append(Prim(g.material, attrs, g.tris))
            # One primitive per material.
            by_mat = {}
            for pr in prims:
                by_mat.setdefault(pr.material, []).append(pr)
            merged = []
            for mat, ps in by_mat.items():
                offs = np.cumsum([0] + [len(pp.attrs["POSITION"]) for pp in ps[:-1]])
                attrs = {kk: np.concatenate([pp.attrs[kk] for pp in ps]) for kk in ps[0].attrs}
                merged.append(Prim(mat, attrs, np.concatenate([pp.tris + o for pp, o in zip(ps, offs)])))
            m.add_mesh(node, merged, name=f"{link}_{a}")
    m.save(path)
    return {f"{a}:{link}": sum(len(g.tris) for g in v) for (a, link), v in links.items()}


if __name__ == "__main__":
    folder = sys.argv[1]
    for lv in (1, 2, 3, 4):
        print(f"assembler_{lv}:", fix(os.path.join(folder, f"assembler_{lv}.glb"), 1.1 if lv <= 2 else 1.0))
