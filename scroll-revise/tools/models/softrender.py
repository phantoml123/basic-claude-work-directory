"""Render a building thumbnail from its exported .glb without Blender, in the same view and light as ui_icons.py's.

A small software renderer (numpy): orthographic three-quarter view (elevation 28°, azimuth 35°), the three sun
lights, a soft sky light, smooth shading, a shadow on the ground, transparent background, 3x supersampled.

    python3 tools/models/softrender.py app/src/main/assets/game/models/defence_1.glb app/src/main/res/drawable-nodpi/thumb_defence.png
"""
import math
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(__file__))
from glbedit import Glb  # noqa: E402

ELEV, AZIM = math.radians(28.0), math.radians(35.0)
# Blender's (x, y, z up) is glTF's (x, z up, -y).
TOWARD_CAMERA = np.array([math.cos(ELEV) * math.sin(AZIM), math.sin(ELEV), math.cos(ELEV) * math.cos(AZIM)])
RIGHT = np.array([math.cos(AZIM), 0.0, -math.sin(AZIM)])
UP = np.cross(TOWARD_CAMERA, RIGHT)
UP = -UP if UP[1] < 0 else UP


def _sun(rx, ry, rz):
    """The direction a Blender sun lamp with this XYZ rotation (degrees) shines from, in glTF axes."""
    rx, ry, rz = map(math.radians, (rx, ry, rz))
    cx, sx, cy, sy, cz, sz = math.cos(rx), math.sin(rx), math.cos(ry), math.sin(ry), math.cos(rz), math.sin(rz)
    rxm = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    rym = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    rzm = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    d = rzm @ rym @ rxm @ np.array([0, 0, 1.0])  # towards the lamp (it shines along -Z)
    return np.array([d[0], d[2], -d[1]])


LIGHTS = [(_sun(40, -25, 30), 4.2), (_sun(-55, 35, 205), 2.2), (_sun(65, 20, -60), 0.8)]
SKY = np.array([0.55, 0.6, 0.78]) * 0.55


def load(path):
    """Every triangle (world positions and normals) with its colour, emission and metalness."""
    m = Glb(path)
    pos, nrm, col, emi = [], [], [], []
    for i, w in m.mesh_nodes():
        rot = w[:3, :3]
        for p in m.meshes[m.g["nodes"][i]["mesh"]]:
            mat = m.g["materials"][p.material] if p.material is not None else {}
            pbr = mat.get("pbrMetallicRoughness", {})
            base = np.array(pbr.get("baseColorFactor", [0.8, 0.8, 0.8, 1])[:3])
            strength = mat.get("extensions", {}).get("KHR_materials_emissive_strength", {}).get("emissiveStrength", 1.0)
            e = np.array(mat.get("emissiveFactor", [0, 0, 0])) * min(strength, 1.5)
            metal = pbr.get("metallicFactor", 1.0)
            v = p.attrs["POSITION"] @ rot.T + w[:3, 3]
            n = p.attrs["NORMAL"] @ rot.T if "NORMAL" in p.attrs else None
            t = p.tris
            pos.append(v[t])
            if n is None:
                f = np.cross(v[t[:, 1]] - v[t[:, 0]], v[t[:, 2]] - v[t[:, 0]])
                n3 = np.repeat(f[:, None, :], 3, 1)
            else:
                n3 = n[t]
            nrm.append(n3)
            # Metal reads darker and cooler under these lights in Cycles.
            c = base * (0.75 if metal > 0.5 else 1.0)
            if "COLOR_0" in p.attrs:
                # Vertex colours: each triangle takes the average of its corners.
                col.append(c[None, None, :] * p.attrs["COLOR_0"][:, :3][t])
            else:
                col.append(np.tile(c, (len(t), 3, 1)))
            emi.append(np.tile(e, (len(t), 1)))
    nrm = np.concatenate(nrm)
    nrm /= np.maximum(np.linalg.norm(nrm, axis=2, keepdims=True), 1e-9)
    return np.concatenate(pos), nrm, np.concatenate(col), np.concatenate(emi)


def _raster(sx, sy, depth, w, h, attrs=None):
    """Z-buffer the triangles (screen x, y and depth per corner): the nearest triangle and its barycentrics per pixel."""
    zb = np.full((h, w), np.inf)
    tri = np.full((h, w), -1, dtype=np.int64)
    bary = np.zeros((h, w, 3))
    for k in range(len(sx)):
        xs, ys, zs = sx[k], sy[k], depth[k]
        x0, x1 = max(0, int(math.floor(xs.min()))), min(w - 1, int(math.ceil(xs.max())))
        y0, y1 = max(0, int(math.floor(ys.min()))), min(h - 1, int(math.ceil(ys.max())))
        if x0 > x1 or y0 > y1:
            continue
        d = (ys[1] - ys[2]) * (xs[0] - xs[2]) + (xs[2] - xs[1]) * (ys[0] - ys[2])
        if abs(d) < 1e-12:
            continue
        X, Y = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
        a = ((ys[1] - ys[2]) * (X - xs[2]) + (xs[2] - xs[1]) * (Y - ys[2])) / d
        b = ((ys[2] - ys[0]) * (X - xs[2]) + (xs[0] - xs[2]) * (Y - ys[2])) / d
        c = 1 - a - b
        inside = (a >= -1e-6) & (b >= -1e-6) & (c >= -1e-6)
        if not inside.any():
            continue
        z = a * zs[0] + b * zs[1] + c * zs[2]
        sub = zb[y0:y1 + 1, x0:x1 + 1]
        m = inside & (z < sub)
        sub[m] = z[m]
        tri[y0:y1 + 1, x0:x1 + 1][m] = k
        bary[y0:y1 + 1, x0:x1 + 1][m] = np.stack([a[m], b[m], c[m]], -1)
    return zb, tri, bary


#: The mining screen's light (AsteroidRenderer): hard sunlight from the upper left, a little in front, and a dim cool glow.
SPACE = [(np.array([-0.6, 0.45, 0.66]), 9.0)]
SPACE_SKY = np.array([0.30, 0.34, 0.46]) * 0.35


def render(path, out, size=256, ss=3, space=False):
    lights = SPACE if space else LIGHTS
    sky_colour = SPACE_SKY if space else SKY
    pos, nrm, col, emi = load(path)
    pts = pos.reshape(-1, 3)
    lo, hi = pts.min(0), pts.max(0)
    centre = (lo + hi) / 2
    corners = np.array([[x, y, z] for x in (lo[0], hi[0]) for y in (lo[1], hi[1]) for z in (lo[2], hi[2])]) - centre
    half = max(np.abs(corners @ RIGHT).max(), np.abs(corners @ UP).max()) * 1.12
    W = size * ss
    scale = W / (2 * half)
    rel = pos - centre
    sx = W / 2 + scale * (rel @ RIGHT)
    sy = W / 2 - scale * (rel @ UP)
    depth = -(rel @ TOWARD_CAMERA)
    zb, tri, bary = _raster(sx, sy, depth, W, W)
    hit = tri >= 0

    # The key light's shadow map (orthographic, along the light).
    key = lights[0][0] / np.linalg.norm(lights[0][0])
    lr = np.cross([0, 1, 0], key)
    lr /= np.linalg.norm(lr)
    lu = np.cross(key, lr)
    S = 1024
    ext = np.abs(corners @ lr).max() * 2.5 + 1e-6
    ext = max(ext, np.abs(corners @ lu).max() * 2.5)
    lscale = S / (2 * ext)
    lsx = S / 2 + lscale * (rel @ lr)
    lsy = S / 2 - lscale * (rel @ lu)
    ldepth = -(rel @ key)
    lzb, _, _ = _raster(lsx, lsy, ldepth, S, S)

    def lit_by_key(p):
        q = p - centre
        x = (S / 2 + lscale * (q @ lr)).astype(int).clip(0, S - 1)
        y = (S / 2 - lscale * (q @ lu)).astype(int).clip(0, S - 1)
        return -(q @ key) <= lzb[y, x] + 0.01 * (hi - lo).max()

    img = np.zeros((W, W, 3))
    alpha = np.zeros((W, W))
    ys, xs = np.nonzero(hit)
    t = tri[ys, xs]
    b = bary[ys, xs]
    n = (nrm[t] * b[:, :, None]).sum(1)
    n /= np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-9)
    # Two-sided: a normal facing away from the camera is flipped.
    n[(n @ TOWARD_CAMERA) < 0] *= -1
    p = (pos[t] * b[:, :, None]).sum(1)
    shade = np.zeros((len(t), 3))
    sky = 0.5 + 0.5 * n[:, 1]
    shade += sky_colour[None, :] * (0.55 + 0.45 * sky)[:, None]
    for k, (d, e) in enumerate(lights):
        dd = d / np.linalg.norm(d)
        lam = np.clip(n @ dd, 0, None) * e * 0.33
        if k == 0:
            lam *= np.where(lit_by_key(p), 1.0, 0.15)
        shade += lam[:, None]
    # (Vertex colours blended across each triangle, as the GPU does.)
    c = (col[t] * b[:, :, None]).sum(1) * shade + emi[t] * 0.45
    # A filmic curve close to AgX's, then sRGB.
    c = c / (c + 0.6) * 1.22
    lum = (c @ np.array([0.2126, 0.7152, 0.0722]))[:, None]
    c = lum + (c - lum) * 0.85
    img[ys, xs] = np.clip(c, 0, 1) ** (1 / 1.25)
    alpha[ys, xs] = 1

    # The shadow on the ground (a shadow catcher): ground points the key light can't see, softened.
    gy = lo[1] + 1e-3
    Y, X = np.mgrid[0:W, 0:W] + 0.5
    # Each screen pixel's point on the ground plane.
    o = centre + (X - W / 2)[..., None] / scale * RIGHT + (W / 2 - Y)[..., None] / scale * UP
    tcam = (gy - o[..., 1]) / -TOWARD_CAMERA[1]
    g = o - tcam[..., None] * TOWARD_CAMERA
    shadow = (~lit_by_key(g.reshape(-1, 3))).reshape(W, W).astype(float)
    k = ss * 3
    pad = np.pad(shadow, k, mode="edge")
    cs = pad.cumsum(0).cumsum(1)
    box = (cs[2 * k:, 2 * k:] - cs[:-2 * k, 2 * k:] - cs[2 * k:, :-2 * k] + cs[:-2 * k, :-2 * k]) / (2 * k) ** 2
    box = box[:W, :W]
    sh_alpha = np.where(alpha > 0, 0, box * 0.55)

    rgba = np.zeros((W, W, 4))
    rgba[..., :3] = img
    rgba[..., 3] = np.maximum(alpha, sh_alpha)
    small = Image.fromarray((rgba * 255).astype(np.uint8), "RGBA").resize((size, size), Image.LANCZOS)
    small.save(out)


if __name__ == "__main__":
    render(sys.argv[1], sys.argv[2])
