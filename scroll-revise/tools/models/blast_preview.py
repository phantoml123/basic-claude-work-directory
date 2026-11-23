"""Preview a mined asteroid being blown apart, as the game shows it, without the game: frames (and a video with ffmpeg).

It mirrors AsteroidRenderer.blowUp/updateChunks and Blast.update (same timings, motions and colours; its own random
draws), renders the pieces, grit and sparks with a small z-buffer, and lays the fire, smoke, ring and flash sprites
over them back to front with their textures, the way Filament blends them (glow fading with the alpha), then adds a
bloom and a filmic curve. An approximation of the phone's renderer, close enough to judge the look and timing.

    python3 tools/models/blast_preview.py <models folder> math 0 <out folder> [width height fps]
"""
import io
import math
import os
import sys

import numpy as np
from PIL import Image, ImageFilter

sys.path.insert(0, os.path.dirname(__file__))
from glbedit import Glb, quat_matrix  # noqa: E402
from softrender import _raster  # noqa: E402

FOV = math.radians(34.0)
DIST = 15.0
ROCK_RADIUS = 1.15
SUN = -np.array([0.6, -0.45, -0.66]) / np.linalg.norm([0.6, -0.45, -0.66])   # towards the Sun
SUN_LIGHT = np.array([1.0, 0.96, 0.9]) * 0.81                                # (100 000 lux after exposure, over pi)
AMBIENT = np.array([0.30, 0.34, 0.46]) * 0.16
SKY = np.array([0.006, 0.007, 0.016])   # the starry dark behind (the game has stars too)
GLOW = {"math": (0.434, 0.150, 1.0), "phys": (1.0, 0.195, 0.023), "comp": (0.061, 0.745, 1.0)}
DUST = {"math": (0.431, 0.395, 0.458), "phys": (0.413, 0.361, 0.327), "comp": (0.355, 0.369, 0.402)}
FIRE = np.array([[1, 0.95, 0.85], [1, 0.8, 0.4], [1, 0.45, 0.12], [0.55, 0.13, 0.04], [0.1, 0.05, 0.04]])
FIRE_AT = [0.0, 0.12, 0.35, 0.7, 1.0]
HOT = np.array([1, 0.75, 0.4])


def fire_colour(u):
    for i in range(1, len(FIRE_AT)):
        if u <= FIRE_AT[i] or i == len(FIRE_AT) - 1:
            k = min(max((u - FIRE_AT[i - 1]) / (FIRE_AT[i] - FIRE_AT[i - 1]), 0), 1)
            return FIRE[i - 1] * (1 - k) + FIRE[i] * k


def axis_angle(axis, a, s=1.0):
    x, y, z = axis
    c, si, t = math.cos(a), math.sin(a), 1 - math.cos(a)
    return np.array([[t * x * x + c, t * x * y - si * z, t * x * z + si * y],
                     [t * x * y + si * z, t * y * y + c, t * y * z - si * x],
                     [t * x * z - si * y, t * y * z + si * x, t * z * z + c]]) * s


def unit(rng):
    while True:
        v = rng.uniform(-1, 1, 3)
        n = np.linalg.norm(v)
        if 0.2 <= n <= 1:
            return v / n


def meshes(glb):
    """Each node's triangles in its own frame: name -> list of (pos, nrm, col, base colour, emissive, strength, material name)."""
    out = {}
    for i, node in enumerate(glb.g["nodes"]):
        if "mesh" not in node:
            continue
        parts = []
        for p in glb.meshes[node["mesh"]]:
            mat = glb.g["materials"][p.material]
            pbr = mat.get("pbrMetallicRoughness", {})
            base = np.array(pbr.get("baseColorFactor", [1, 1, 1, 1])[:3])
            emi = np.array(mat.get("emissiveFactor", [0, 0, 0]))
            strength = mat.get("extensions", {}).get("KHR_materials_emissive_strength", {}).get("emissiveStrength", 1.0)
            t = p.tris
            col = p.attrs["COLOR_0"][:, :3][t] if "COLOR_0" in p.attrs else np.ones((len(t), 3, 3))
            parts.append((p.attrs["POSITION"][t], p.attrs["NORMAL"][t], col, base, emi, strength, mat["name"]))
        out[node["name"]] = parts
    return out


def local(node):
    m = np.eye(4)
    if "rotation" in node:
        m[:3, :3] = quat_matrix(node["rotation"])
    m[:3, 3] = node.get("translation", [0, 0, 0])
    return m


class Scene:
    def __init__(self, folder, kind, variant, w, h):
        self.kind, self.w, self.h = kind, w, h
        self.rock = Glb(os.path.join(folder, f"asteroid_{kind}_{variant}.glb"))
        self.chunks = Glb(os.path.join(folder, f"asteroid_chunks_{kind}_{variant}.glb"))
        self.blast = Glb(os.path.join(folder, f"blast_{kind}.glb"))
        self.rock_mesh = meshes(self.rock)
        self.chunk_mesh = meshes(self.chunks)
        self.blast_mesh = meshes(self.blast)
        self.tex = {img["name"]: Image.open(io.BytesIO(b)).convert("RGBA") for img, b in zip(self.blast.g["images"], self.blast.images)}
        rng = np.random.default_rng(4)
        self.scale = 1.3
        self.R = ROCK_RADIUS * self.scale
        nodes = self.chunks.g["nodes"]
        self.children = {i: n.get("children", []) for i, n in enumerate(nodes)}
        self.pieces = []
        for i, n in enumerate(nodes):
            if not n.get("name", "").startswith("chunk_"):
                continue
            base = np.array(n.get("translation", [0, 0, 0]))
            out = np.linalg.norm(base)
            d = base + rng.uniform(-0.15, 0.15, 3)
            self.pieces.append((i, base, d / np.linalg.norm(d), rng.uniform(0.9, 1.5) * (0.45 + out), unit(rng), rng.uniform(1.0, 4.0)))
        names = [n.get("name", "") for n in self.blast.g["nodes"]]
        self.fires = [(nm, k * 0.03, rng.uniform(0.9, 1.3), rng.uniform(0.75, 1.05),
                       (*(unit(rng)[:2] * rng.uniform(0.1, 0.4)), 0.35), rng.uniform(0, 6.28), rng.uniform(-0.6, 0.6))
                      for k, nm in enumerate(n for n in names if n.startswith("fire_"))]
        self.smokes = []
        for k, nm in enumerate(n for n in names if n.startswith("smoke_")):
            o = unit(rng)
            o = o * np.array([1, 1, 0.35])
            self.smokes.append((nm, 0.06 + k * 0.035, rng.uniform(2.6, 3.4), rng.uniform(0.8, 1.2), o / np.linalg.norm(o),
                                rng.uniform(0.35, 0.8), rng.uniform(0, 6.28), rng.uniform(-0.25, 0.25)))
        self.sparks = [(nm, unit(rng), rng.uniform(3, 8), rng.uniform(0.35, 0.85), rng.uniform(0.25, 0.6)) for nm in names if nm.startswith("spark_")]
        self.bits = [(nm, unit(rng), rng.uniform(1.2, 4.0), rng.uniform(0.2, 0.8), rng.uniform(0.035, 0.11), unit(rng), rng.uniform(3, 12))
                     for nm in names if nm.startswith("bit_")]

    # ---- the camera ----
    def camera(self, t):
        jolt = max(0.0, 1 - t / 0.55) ** 2 if t >= 0 else 0.0
        jx, jy = jolt * DIST * 0.03 * math.sin(t * 71), jolt * DIST * 0.03 * math.sin(t * 53 + 1)
        self.eye = np.array([jx, jy, DIST])
        f = np.array([jx * 0.4, jy * 0.4, 0]) - self.eye
        self.fwd = f / np.linalg.norm(f)
        self.right = np.cross(self.fwd, [0, 1, 0])
        self.right /= np.linalg.norm(self.right)
        self.up = np.cross(self.right, self.fwd)
        self.focal = (self.h / 2) / math.tan(FOV / 2)

    def project(self, p):
        q = p - self.eye
        z = q @ self.fwd
        return self.w / 2 + (q @ self.right) / z * self.focal, self.h / 2 - (q @ self.up) / z * self.focal, z

    # ---- one frame ----
    def frame(self, t):
        self.camera(t)
        tris, nrms, cols, emis = [], [], [], []

        def put(parts, M, glow_override=None):
            R3, T3 = M[:3, :3], M[:3, 3]
            nm = np.linalg.inv(R3).T
            for pos, nrm, col, base, emi, strength, mname in parts:
                tris.append(pos @ R3.T + T3)
                n = nrm @ nm.T
                nrms.append(n / np.maximum(np.linalg.norm(n, axis=2, keepdims=True), 1e-9))
                cols.append(col * base)
                e = emi * strength
                if glow_override is not None and mname in glow_override:
                    e = glow_override[mname]
                emis.append(np.tile(e, (len(pos), 1)))

        S = np.eye(4)
        S[:3, :3] *= self.scale
        if t < 0:
            # The fuse: the rock shudders harder and harder.
            u = min(1.0, (t + 1.6) / 1.6)
            sh = 0.05 * u * u
            M = S.copy()
            M[:3, 3] = [sh * math.sin(t * 61), sh * math.sin(t * 47 + 1), 0]
            for nm, parts in self.rock_mesh.items():
                put(parts, M)
        else:
            age = t
            shrink = 1.0 if age < 2.0 else max(0.001, 1 - (age - 2.0) / 0.8)
            heat = max(0.0, 1 - age / 0.4) ** 2 * 0.5
            glow = {f"fracture_{self.kind}": np.array([1, 0.3, 0.05]) * heat * 3.0}
            nodes = self.chunks.g["nodes"]
            for i, base, d, speed, axis, spin in self.pieces:
                if age > 2.8:
                    break
                dist = speed * (age + 0.25 * (1 - math.exp(-age * 10)))
                M = np.eye(4)
                M[:3, :3] = axis_angle(axis, spin * age, shrink)
                M[:3, 3] = base + d * dist
                W = S @ M
                put(self.chunk_mesh.get(nodes[i]["name"], []), W, glow)
                for c in self.children[i]:
                    put(self.chunk_mesh.get(nodes[c]["name"], []), W @ local(nodes[c]), glow)
            # Grit and sparks.
            r = self.R
            bshrink = 1.0 if t < 2.0 else max(0.0, 1 - (t - 2.0) / 0.8)
            for nm, d, speed, start, size, axis, spinr in self.bits:
                if bshrink <= 0:
                    break
                M = np.eye(4)
                M[:3, :3] = axis_angle(axis, spinr * t, r * size * bshrink)
                M[:3, 3] = d * r * (start + speed * t)
                put(self.blast_mesh[nm], M)
            fade = max(0.0, 1 - t / 0.9) ** 1.2
            for nm, d, speed, life, length in self.sparks:
                u = t / life
                if u >= 1:
                    continue
                ln = r * length * math.sqrt(1 - u)
                head = r * 0.3 + r * speed * t
                tail = max(0.0, head - ln)
                a = np.array([1.0, 0, 0]) if abs(d[0]) < 0.9 else np.array([0, 1.0, 0])
                x = np.cross(a, d)
                x /= np.linalg.norm(x)
                z = np.cross(x, d)
                width = r * 0.035 * (1 - u)
                M = np.eye(4)
                M[:3, 0], M[:3, 1], M[:3, 2] = x * width, d * (head - tail), z * width
                M[:3, 3] = d * tail
                colour = np.array(GLOW[self.kind]) if "glow" in nm else HOT
                put(self.blast_mesh[nm], M, {"spark_hot": HOT * fade * 40, "spark_glow": colour * fade * 30})
        W, H = self.w, self.h
        img = np.tile(SKY, (H, W, 1))
        depth_buf = np.full((H, W), np.inf)
        if tris:
            P = np.concatenate(tris)
            N = np.concatenate(nrms)
            C = np.concatenate(cols)
            E = np.concatenate(emis)
            sx, sy, sz = self.project(P.reshape(-1, 3))
            sx, sy, sz = sx.reshape(-1, 3), sy.reshape(-1, 3), sz.reshape(-1, 3)
            zb, tri, bary = _raster(sx, sy, sz, W, H)
            hit = tri >= 0
            ys, xs = np.nonzero(hit)
            k = tri[ys, xs]
            b = bary[ys, xs]
            n = (N[k] * b[:, :, None]).sum(1)
            n /= np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-9)
            n[(n @ -self.fwd) < 0] *= -1
            c = (C[k] * b[:, :, None]).sum(1)
            lit = c * (SUN_LIGHT * np.clip(n @ SUN, 0, None)[:, None] + AMBIENT * (0.6 + 0.4 * n[:, 1:2]))
            img[ys, xs] = lit + E[k]
            depth_buf = zb
        # The sprites, back to front.
        sprites = []
        r = self.R
        if t >= 0:
            u = t / 0.25
            if u < 1:
                f = (1 - u) ** 2
                size = r * (1.6 + 2.5 * u)
                sprites.append(("glow", (0, 0, 0.8 * r), 0.0, size, size, np.array([1, 0.97, 0.9]), f, np.array([1, 0.95, 0.85]) * f * 30))
            for nm, delay, life, sz, off, roll, turn in self.fires:
                u = (t - delay) / life
                if not 0 <= u < 1:
                    continue
                grow = 1 - (1 - u) ** 3
                size = r * sz * (0.45 + 1.5 * grow)
                kk = 1 + 1.2 * grow
                c = fire_colour(u)
                heat = (1 - u) ** 1.8
                sprites.append(("fire", (off[0] * r * kk, off[1] * r * kk, off[2] * r), roll + turn * t, size, size, c,
                                0.95 * (1 - u) ** 1.2, c * heat * 24))
            for nm, delay, life, sz, off, drift, roll, turn in self.smokes:
                age = t - delay
                u = age / life
                if not 0 <= u < 1:
                    continue
                out = r * (0.4 + drift * age)
                size = r * sz * (0.8 + 1.6 * (1 - (1 - u) ** 2))
                warm = min(max(1 - t / 0.5, 0), 1)
                c = np.array(DUST[self.kind]) * (1 - warm) + FIRE[2] * warm
                a = 0.55 * (lambda x: x * x * (3 - 2 * x))(min(max(u / 0.1, 0), 1)) * (1 - u) ** 1.5
                e = 0.35 * (1 - u) + 2.5 * warm * warm
                sprites.append(("smoke", tuple(off * out), roll + turn * t, size, size, c, a, c * e * 1.0))
            u = t / 0.5
            if u < 1:
                size = r * (1.2 + 5.5 * (1 - (1 - u) ** 2))
                g = np.array(GLOW[self.kind])
                sprites.append(("ring", (0, 0, 0.2 * r), 0.0, size, size * 0.62, g, 0.85 * (1 - u) ** 2, g * (1 - u) ** 1.5 * 16))
        sprites.sort(key=lambda s: -float((np.array(s[1]) - self.eye) @ self.fwd))
        for tex, p, roll, w, h, c, a, e in sprites:
            self.sprite(img, depth_buf, tex, np.array(p, float), roll, w, h, np.asarray(c), a, np.asarray(e))
        return img

    def sprite(self, img, depth_buf, tex, p, roll, w, h, colour, alpha, emissive):
        sx, sy, z = self.project(p[None, :])
        sx, sy, z = float(sx[0]), float(sy[0]), float(z[0])
        pw, ph = max(2, int(w / z * self.focal)), max(2, int(h / z * self.focal))
        im = self.tex[tex].resize((pw, ph), Image.BILINEAR).rotate(math.degrees(roll), resample=Image.BILINEAR, expand=True)
        a = np.asarray(im, np.float64) / 255
        H, W = img.shape[:2]
        x0, y0 = int(sx - a.shape[1] / 2), int(sy - a.shape[0] / 2)
        xa, ya = max(0, x0), max(0, y0)
        xb, yb = min(W, x0 + a.shape[1]), min(H, y0 + a.shape[0])
        if xa >= xb or ya >= yb:
            return
        sub = a[ya - y0:yb - y0, xa - x0:xb - x0]
        cover = sub[..., 3:4] * alpha * (depth_buf[ya:yb, xa:xb, None] > z)
        # Lit (it faces the camera, the Sun is in front) and glowing, both in proportion to how solid it is there.
        lit = sub[..., :3] * colour * (SUN_LIGHT * max(0.0, float(np.array([0, 0, 1.0]) @ SUN)) + AMBIENT)
        src = (lit + sub[..., :3] * emissive) * cover
        img[ya:yb, xa:xb] = src + img[ya:yb, xa:xb] * (1 - cover)


def finish(img):
    """Bloom, the filmic curve and sRGB, as a picture."""
    bright = np.clip(img - 1.0, 0, None)
    bloom = np.zeros_like(img)
    for radius, k in ((4, 0.5), (14, 0.35), (36, 0.25)):
        b = Image.fromarray(np.clip(bright / 8 * 255, 0, 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(radius))
        bloom += np.asarray(b, np.float64) / 255 * 8 * k
    c = img + bloom * 0.6
    c = c / (c + 0.6) * 1.22
    lum = (c @ np.array([0.2126, 0.7152, 0.0722]))[..., None]
    c = lum + (c - lum) * 0.95
    c = np.clip(c, 0, 1) ** (1 / 1.25)
    return Image.fromarray((c * 255).astype(np.uint8), "RGB")


if __name__ == "__main__":
    folder, kind, variant, out = sys.argv[1], sys.argv[2], int(sys.argv[3]), sys.argv[4]
    w, h, fps = (int(sys.argv[5]), int(sys.argv[6]), int(sys.argv[7])) if len(sys.argv) > 7 else (400, 560, 24)
    os.makedirs(out, exist_ok=True)
    sc = Scene(folder, kind, variant, w, h)
    n = 0
    for t in np.arange(-0.5, 3.4, 1 / fps):
        finish(sc.frame(float(t))).save(os.path.join(out, f"f{n:04d}.png"))
        n += 1
    print(n, "frames")
