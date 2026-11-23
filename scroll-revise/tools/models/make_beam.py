"""Write beam.glb: a power beam for WorldRenderer to stretch from a Transmitter up into the sky (or down into a Receiver).

    beam_core   a thin, white-hot line: a unit cylinder up +Y (radius 1, 0 to 1), scaled by the game to its length
    beam_glow   the soft cyan glow round it, also a unit cylinder
    pulse_<k>   bursts of energy riding along it (in tiles: the game moves them along)
    flare       the bright point where the beam leaves the dish (or arrives)

    python3 tools/models/make_beam.py app/src/main/assets/game/models/beam.glb
"""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
from glbedit import Glb, Prim  # noqa: E402


def cylinder(r, y0, y1, seg=16):
    a = np.linspace(0, 2 * math.pi, seg, endpoint=False)
    ring = np.stack([np.cos(a), np.zeros(seg), np.sin(a)], 1)
    pos = np.concatenate([ring * r + [0, y0, 0], ring * r + [0, y1, 0]])
    nrm = np.concatenate([ring, ring])
    uv = np.concatenate([np.stack([a / (2 * math.pi), np.zeros(seg)], 1), np.stack([a / (2 * math.pi), np.ones(seg)], 1)])
    tris = []
    for i in range(seg):
        j = (i + 1) % seg
        tris += [[i, j, seg + i], [j, seg + j, seg + i]]
    return pos, nrm, uv, np.array(tris)


def sphere(r, seg=12, rings=8):
    pos, nrm, uv = [], [], []
    for i in range(rings + 1):
        th = math.pi * i / rings
        for j in range(seg + 1):
            ph = 2 * math.pi * j / seg
            n = [math.sin(th) * math.cos(ph), math.cos(th), math.sin(th) * math.sin(ph)]
            nrm.append(n)
            pos.append([r * c for c in n])
            uv.append([j / seg, i / rings])
    tris = []
    for i in range(rings):
        for j in range(seg):
            a, b = i * (seg + 1) + j, (i + 1) * (seg + 1) + j
            tris += [[a, b, a + 1], [a + 1, b, b + 1]]
    return np.array(pos), np.array(nrm), np.array(uv), np.array(tris)


def material(name, colour, alpha, strength):
    return {
        "name": name, "alphaMode": "BLEND", "doubleSided": True,
        "emissiveFactor": list(colour),
        "extensions": {"KHR_materials_emissive_strength": {"emissiveStrength": strength}},
        "pbrMetallicRoughness": {"baseColorFactor": list(colour) + [alpha], "metallicFactor": 0, "roughnessFactor": 0.5},
    }


def main(out):
    m = Glb.__new__(Glb)
    m.g = {
        "asset": {"version": "2.0", "generator": "make_beam.py"},
        "extensionsUsed": ["KHR_materials_emissive_strength"],
        "scene": 0, "scenes": [{"nodes": [0]}],
        "nodes": [{"name": "beam", "children": []}],
        "materials": [
            material("beam_core", (0.85, 1.0, 1.0), 0.95, 40),
            material("beam_glow", (0.25, 0.85, 1.0), 0.22, 8),
            material("beam_pulse", (0.7, 1.0, 1.0), 0.9, 60),
        ],
        "meshes": [],
    }
    m.meshes = []
    m.images = []

    def part(name, geo, mat):
        pos, nrm, uv, tris = geo
        node = len(m.g["nodes"])
        m.g["nodes"].append({"name": name})
        m.g["nodes"][0]["children"].append(node)
        m.add_mesh(node, [Prim(mat, {"POSITION": pos.astype(np.float32), "NORMAL": nrm.astype(np.float32),
                                     "TEXCOORD_0": uv.astype(np.float32)}, tris)], name=name)

    part("beam_core", cylinder(1.0, 0.0, 1.0, 12), 0)
    part("beam_glow", cylinder(1.0, 0.0, 1.0, 20), 1)
    for k in range(3):
        part(f"pulse_{k}", cylinder(0.075, -0.6, 0.6, 12), 2)
    part("flare", sphere(0.09), 2)
    m.save(out)


if __name__ == "__main__":
    main(sys.argv[1])
