"""Recolour the Moon's ground (terrain.glb) from the lavender-blue it was painted in to lunar regolith: a neutral grey with
a faint warm cast, keeping every crater, track and speck of its texture (only the colour changes, and the brightness a
little). The scattered rocks get the same treatment.

    python3 tools/models/moon_regolith.py app/src/main/assets/game/models/terrain.glb out.glb [brightness] [warmth]

brightness scales the ground's mean (1 = as it was); warmth tints it (0 = neutral grey, 1 = sandy).
"""
import io
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(__file__))
from glbedit import Glb  # noqa: E402


def to_linear(c):
    return np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4)


def to_srgb(c):
    c = np.clip(c, 0, 1)
    return np.where(c <= 0.0031308, c * 12.92, 1.055 * c ** (1 / 2.4) - 0.055)


def regolith_tint(warmth):
    """Linear RGB multipliers (luminance 1): grey with a little brown in it, as lunar soil photographs."""
    t = np.array([1.0 + 0.07 * warmth, 1.0 + 0.005 * warmth, 1.0 - 0.13 * warmth])
    return t / (t @ np.array([0.2126, 0.7152, 0.0722]))


def recolour(src, out, brightness=1.0, warmth=0.6):
    m = Glb(src)
    tint = regolith_tint(warmth)
    for k, img in enumerate(m.images):
        if img is None:
            continue
        a = np.asarray(Image.open(io.BytesIO(bytes(img))).convert("RGB")).astype(np.float32) / 255
        lin = to_linear(a)
        y = lin @ np.array([0.2126, 0.7152, 0.0722], dtype=np.float32)
        lin = y[..., None] * brightness * tint[None, None, :]
        rgb = (to_srgb(lin) * 255 + 0.5).astype(np.uint8)
        buf = io.BytesIO()
        fmt = "PNG" if m.g["images"][k].get("mimeType", "image/png") == "image/png" else "JPEG"
        Image.fromarray(rgb).save(buf, fmt, **({"optimize": True} if fmt == "PNG" else {"quality": 92}))
        m.images[k] = buf.getvalue()
    for mat in m.g["materials"]:
        pbr = mat.get("pbrMetallicRoughness", {})
        c = pbr.get("baseColorFactor")
        if c and mat.get("name", "").startswith("moon_rock"):
            y = np.array(c[:3]) @ np.array([0.2126, 0.7152, 0.0722])
            pbr["baseColorFactor"] = [float(v) for v in y * tint] + [c[3]]
    m.save(out)


if __name__ == "__main__":
    recolour(sys.argv[1], sys.argv[2], float(sys.argv[3]) if len(sys.argv) > 3 else 1.0,
             float(sys.argv[4]) if len(sys.argv) > 4 else 0.6)
