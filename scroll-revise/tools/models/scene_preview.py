"""Preview the game's 3D scene off the phone, to try a look (or check a building's animation) before it goes in the app.

It draws what WorldRenderer draws, from the same .glb files and with the same light: the world's ground, sky dome, Sun,
Earth and a base of buildings; the Sun as a directional light with a shadow map, the ambient light as the same spherical
harmonics (sky colour above, ground colour below), Filament's camera exposure (f/16, 1/125 s, ISO 100), emissive parts
added after exposure, and AgX tone mapping (punchy look, saturation 1.08). It's WebGL in the bundled Chromium (headless),
so it's close to the game but not identical (no ambient occlusion, bloom or multisampling).

    python3 tools/models/scene_preview.py scene.json out.png

scene.json says what to draw and how it's lit (anything left out takes the game's values for the Moon):

    {"time": 0, "elevation": 30, "azimuth": 200, "daylight": 1,
     "buildings": [{"model": "solar_1", "x": 1.2, "y": 0.5, "angle": 0}],
     "camera": {"yaw": 0.785, "pitch": 38, "distance": 10}, "width": 540, "height": 960}

A building can have "pose": {"node name": 4x4 matrix} to move its parts (see building_frames.py).
"""
import json
import math
import os
import shutil
import subprocess
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
from glbedit import Glb  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))
MODELS = os.path.join(HERE, "..", "..", "app", "src", "main", "assets", "game", "models")

MOON = {
    "terrain": "terrain", "sky": "sky", "skyBody": "earth", "skyBodyScale": 4.0, "sunScale": 2.4,
    "ambientUp": [0.45, 0.5, 0.7], "ambientDown": [0.27, 0.26, 0.3], "sunColour": [1.0, 0.9, 0.76],
    "nightSky": 0.75, "ambientDay": 34000.0, "ambientNight": 13000.0, "sunLux": 110000.0, "iso": 100.0,
}


def irradiance_sh(up, down, f=1.0, extra=None):
    """WorldRenderer.buildAmbient's spherical harmonics (Filament's form: cosine-convolved, over pi, constants folded in)."""
    u = np.array(up) * f
    d = np.array(down) * f
    horizon = (u + d) / 2 * 1.05
    n = 4096
    i = np.arange(n) + 0.5
    y = 1 - 2 * i / n
    r = np.sqrt(1 - y * y)
    phi = math.pi * (3 - math.sqrt(5)) * np.arange(n)
    x, z = np.cos(phi) * r, np.sin(phi) * r
    t = y[:, None]
    rad = np.where(t >= 0, horizon + (u - horizon) * t, horizon + (d - horizon) * (-t))
    if extra is not None:
        rad = rad + extra(x, y, z)
    basis = np.stack([0.282095 * np.ones(n), 0.488603 * y, 0.488603 * z, 0.488603 * x, 1.092548 * x * y, 1.092548 * y * z,
                      0.315392 * (3 * z * z - 1), 1.092548 * x * z, 0.546274 * (x * x - y * y)], 1)
    coeffs = basis.T @ rad * 4 * math.pi / n
    band = np.array([math.pi] + [2 * math.pi / 3] * 3 + [math.pi / 4] * 5)
    norm = np.array([0.282095, 0.488603, 0.488603, 0.488603, 1.092548, 1.092548, 0.315392, 1.092548, 0.546274])
    return (coeffs * (band / math.pi * norm)[:, None]).ravel().tolist()


class Pack:
    """Every mesh to draw, as typed arrays in one binary file, with its material and where it is."""

    def __init__(self, out):
        self.out = out
        self.bin = bytearray()
        self.batches = []
        self.textures = {}

    def _put(self, arr):
        off = len(self.bin)
        self.bin.extend(np.ascontiguousarray(arr).tobytes())
        while len(self.bin) % 4:
            self.bin.append(0)
        return off

    def _texture(self, m, name, tex_index):
        key = (name, tex_index)
        if key in self.textures:
            return self.textures[key]
        src = m.g["textures"][tex_index]["source"]
        img = m.images[src]
        mime = m.g["images"][src].get("mimeType", "image/png")
        fn = f"tex_{len(self.textures)}.{'jpg' if 'jpeg' in mime else 'png'}"
        with open(os.path.join(self.out, fn), "wb") as f:
            f.write(bytes(img))
        self.textures[key] = fn
        return fn

    def add(self, name, matrix, pose=None, tag=None, override=None, frames=None):
        """Model [name] placed by [matrix]; [pose] moves named nodes (a 4x4 to multiply their own transform by).
        [frames]: a list of poses, one per frame of an animation (each frame then has its own matrices)."""
        m = Glb(name if name.endswith(".glb") else os.path.join(MODELS, name + ".glb"))
        pose = pose or {}
        nodes = m.g["nodes"]
        parents = {}
        for i, nd in enumerate(nodes):
            for c in nd.get("children", []):
                parents[c] = i

        def world(i, pose):
            local = m.local(i)
            nm = nodes[i].get("name", "")
            if nm in pose:
                local = local @ np.array(pose[nm])
            return world(parents[i], pose) @ local if i in parents else local

        for i, nd in enumerate(nodes):
            if "mesh" not in nd:
                continue
            w = matrix @ world(i, pose)
            per_frame = [(matrix @ world(i, f)).T.ravel().tolist() for f in frames] if frames else None
            for p in m.meshes[nd["mesh"]]:
                mat = m.g["materials"][p.material] if p.material is not None else {}
                pbr = mat.get("pbrMetallicRoughness", {})
                strength = mat.get("extensions", {}).get("KHR_materials_emissive_strength", {}).get("emissiveStrength", 1.0)
                pos = p.attrs["POSITION"].astype(np.float32)
                nrm = p.attrs.get("NORMAL")
                if nrm is None:
                    nrm = np.zeros_like(pos)
                    f = np.cross(pos[p.tris[:, 1]] - pos[p.tris[:, 0]], pos[p.tris[:, 2]] - pos[p.tris[:, 0]])
                    for k in range(3):
                        np.add.at(nrm, p.tris[:, k], f)
                uv = p.attrs.get("TEXCOORD_0")
                col = p.attrs.get("COLOR_0")
                b = {
                    "name": name, "node": nd.get("name", ""), "tag": tag,
                    "matrix": w.T.ravel().tolist(),
                    "count": int(p.tris.size), "verts": int(len(pos)),
                    "pos": self._put(pos), "nrm": self._put(nrm.astype(np.float32)),
                    "idx": self._put(p.tris.astype(np.uint32).ravel()),
                    "base": pbr.get("baseColorFactor", [1, 1, 1, 1]),
                    "metal": pbr.get("metallicFactor", 1.0), "rough": pbr.get("roughnessFactor", 1.0),
                    "emissive": [c * strength for c in mat.get("emissiveFactor", [0, 0, 0])],
                    "alpha": {"OPAQUE": 0, "MASK": 1, "BLEND": 2}[mat.get("alphaMode", "OPAQUE")],
                    "doubleSided": bool(mat.get("doubleSided", False)),
                    "unlit": "KHR_materials_unlit" in mat.get("extensions", {}),
                }
                if uv is not None:
                    b["uv"] = self._put(uv.astype(np.float32))
                if col is not None:
                    c4 = col.astype(np.float32)
                    if c4.shape[1] == 3:
                        c4 = np.concatenate([c4, np.ones((len(c4), 1), np.float32)], 1)
                    b["col"] = self._put(c4)
                if "baseColorTexture" in pbr:
                    b["baseTex"] = self._texture(m, name, pbr["baseColorTexture"]["index"])
                if "emissiveTexture" in mat:
                    b["emiTex"] = self._texture(m, name, mat["emissiveTexture"]["index"])
                if per_frame:
                    b["frames"] = per_frame
                if override:
                    b.update(override)
                self.batches.append(b)

    def write(self, meta):
        with open(os.path.join(self.out, "scene.bin"), "wb") as f:
            f.write(self.bin)
        meta["batches"] = self.batches
        with open(os.path.join(self.out, "scene.json"), "w") as f:
            json.dump(meta, f)


def root(x, y, z, scale=1.0, rot_y=0.0, sx=None, sy=None, sz=None):
    """WorldRenderer.setRoot as a matrix (column vectors)."""
    c, s = math.cos(rot_y), math.sin(rot_y)
    kx, ky, kz = sx or scale, sy or scale, sz or scale
    return np.array([[c * kx, 0, s * kz, x], [0, ky, 0, y], [-s * kx, 0, c * kz, z], [0, 0, 0, 1.0]])


def build(scene, out):
    look = dict(MOON)
    look.update(scene.get("look", {}))
    os.makedirs(out, exist_ok=True)
    pack = Pack(out)
    e = math.radians(scene.get("elevation", 30.0))
    a = math.radians(scene.get("azimuth", 200.0))
    daylight = scene.get("daylight", 1.0)
    t = scene.get("time", 0.0)
    sx, sy, sz = math.cos(e) * math.cos(a), math.sin(e), math.cos(e) * math.sin(a)

    pack.add(look["terrain"], np.eye(4), tag="terrain")
    sky_level = look["nightSky"] + (1 - look["nightSky"]) * daylight
    pack.add(look["sky"], np.eye(4), tag="sky", override={"emissiveScale": sky_level})
    if look.get("skyBody"):
        s = look["skyBodyScale"]
        far = min(70.0 + s * 2.5, 86.0 - s)
        pack.add(look["skyBody"], root(-0.62 * far, 0.03 * far + s * 0.5, -0.78 * far, scale=s, rot_y=t * 0.02), tag="sky")
    pack.add("sun", root(sx * 80, sy * 80, sz * 80, scale=look["sunScale"]), tag="sky")
    for b in scene.get("buildings", []):
        pack.add(b["model"], root(b["x"], b.get("lift", 0.0), b["y"], scale=b.get("scale", 1.0), rot_y=-b.get("angle", 0.0)),
                 pose=b.get("pose"), tag="building", override=b.get("override"))
    pack.write(lighting(scene))


def lighting(scene):
    """The light, camera and exposure for [scene], as WorldRenderer.update sets them."""
    look = dict(MOON)
    look.update(scene.get("look", {}))
    e = math.radians(scene.get("elevation", 30.0))
    a = math.radians(scene.get("azimuth", 200.0))
    daylight = scene.get("daylight", 1.0)
    sx, sy, sz = math.cos(e) * math.cos(a), math.sin(e), math.cos(e) * math.sin(a)
    warm = 1 - min(max((daylight - 0.15) / 0.55, 0), 1)
    sc = look["sunColour"]
    sun_colour = [sc[0], sc[1] * (1 - 0.3 * warm), sc[2] * (1 - 0.55 * warm)]
    ambient_i = look["ambientNight"] + (look["ambientDay"] - look["ambientNight"]) * daylight
    extra = None
    es = look.get("earthshine")
    if es:
        # A soft glow from the Earth's side of the sky (night only, fading in as the Sun goes).
        ed = np.array([-0.62, 0.12, -0.78])
        ed /= np.linalg.norm(ed)
        col = np.array(es["colour"]) * es["strength"] * (1 - daylight)

        def extra(x, y, z):
            c = np.clip(x * ed[0] + y * ed[1] + z * ed[2], 0, None) ** es.get("power", 2.0)
            return c[:, None] * col[None, :]
    cam = {"yaw": math.pi / 4, "pitch": 38.0, "distance": 10.0, "target": [0.0, 0.0]}
    cam.update(scene.get("camera", {}))
    exposure = 1.0 / (1.2 * 256 * 125 * 100 / look["iso"])
    meta = {
        "width": scene.get("width", 540), "height": scene.get("height", 960),
        "sunDir": [sx, sy, sz], "sunColour": sun_colour,
        "sunLux": look["sunLux"] * daylight * scene.get("sunScale", 1.0),
        "sh": irradiance_sh(look["ambientUp"], look["ambientDown"], 1.0, extra), "ambient": ambient_i,
        "exposure": exposure, "saturation": 1.08, "camera": cam, "fov": 34.0,
    }
    return meta


def shoot(out_dir, png):
    js = os.path.join(HERE, "scene_preview_shot.js")
    subprocess.run(["node", js, os.path.abspath(out_dir), os.path.abspath(png)], check=True)


if __name__ == "__main__":
    scene = json.load(open(sys.argv[1]))
    out = os.path.splitext(sys.argv[2])[0] + "_scene"
    shutil.rmtree(out, ignore_errors=True)
    build(scene, out)
    shoot(out, sys.argv[2])
