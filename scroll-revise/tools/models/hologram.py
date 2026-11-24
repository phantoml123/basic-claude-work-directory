"""The hologram material for placing a building: a tiny model whose only job is to carry one see-through, glowing material.

While you drag a building out of the build tray, the game shows a copy of that building's real model on the ground with
every part switched to this material (tinted blue-green where it fits and red where it doesn't), so you see the actual
building, at its real size and turned the way it'll go, as a hologram. The material is lit (so the building's shape
reads) and blended (alpha below 1), with a little emissive glow so it shows up at night too. The game recolours it.

    python3 tools/models/hologram.py app/src/main/assets/game/models/hologram.glb
"""
import json
import struct
import sys

import numpy as np


def write(path):
    # One small triangle, facing up (it's never drawn: the game only borrows its material).
    pos = np.array([[0, 0, 0], [0.01, 0, 0], [0, 0, -0.01]], dtype=np.float32)
    nrm = np.array([[0, 1, 0]] * 3, dtype=np.float32)
    idx = np.array([0, 1, 2], dtype=np.uint16)
    blob = bytearray()

    def put(arr):
        off = len(blob)
        blob.extend(arr.tobytes())
        while len(blob) % 4:
            blob.append(0)
        return off, arr.nbytes

    views = []
    for arr, target in ((pos, 34962), (nrm, 34962), (idx, 34963)):
        off, n = put(arr)
        views.append({"buffer": 0, "byteOffset": off, "byteLength": n, "target": target})
    gltf = {
        "asset": {"version": "2.0", "generator": "scrollrevise hologram.py"},
        "scene": 0,
        "scenes": [{"nodes": [0]}],
        "nodes": [{"name": "hologram", "mesh": 0}],
        "meshes": [{"name": "hologram", "primitives": [{"attributes": {"POSITION": 0, "NORMAL": 1}, "indices": 2, "material": 0}]}],
        "materials": [{
            "name": "hologram",
            "pbrMetallicRoughness": {"baseColorFactor": [0.35, 0.9, 1.0, 0.42], "metallicFactor": 0.0, "roughnessFactor": 0.45},
            "emissiveFactor": [0.2, 0.75, 0.9],
            "alphaMode": "BLEND",
            "doubleSided": False,
        }],
        "accessors": [
            {"bufferView": 0, "componentType": 5126, "count": 3, "type": "VEC3",
             "min": pos.min(0).tolist(), "max": pos.max(0).tolist()},
            {"bufferView": 1, "componentType": 5126, "count": 3, "type": "VEC3"},
            {"bufferView": 2, "componentType": 5123, "count": 3, "type": "SCALAR"},
        ],
        "bufferViews": views,
        "buffers": [{"byteLength": len(blob)}],
    }
    js = json.dumps(gltf, separators=(",", ":")).encode()
    js += b" " * ((4 - len(js) % 4) % 4)
    out = struct.pack("<III", 0x46546C67, 2, 12 + 8 + len(js) + 8 + len(blob))
    out += struct.pack("<II", len(js), 0x4E4F534A) + js
    out += struct.pack("<II", len(blob), 0x004E4942) + bytes(blob)
    with open(path, "wb") as f:
        f.write(out)


if __name__ == "__main__":
    write(sys.argv[1] if len(sys.argv) > 1 else "app/src/main/assets/game/models/hologram.glb")
