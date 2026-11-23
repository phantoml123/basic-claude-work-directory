"""Edit exported .glb models directly, without Blender: cut triangles out, move parts onto new pivots, shift things.

The models are exported with static parts joined into one mesh per material, so a part that should move (a robot
arm, say) is mixed in with everything else of its colour. These helpers pick triangles out by where they are, move
them onto a new node (a pivot the game animates by name), and write the file back with its buffer rebuilt.

    m = Glb("assembler_2.glb")
    for node, prim in m.mesh_prims(): ...
    m.save("assembler_2.glb")
"""
import json
import struct

import numpy as np

FLOAT, UINT16, UINT32 = 5126, 5123, 5125
_DTYPES = {FLOAT: np.float32, 5121: np.uint8, UINT16: np.uint16, UINT32: np.uint32}
_WIDTH = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4}


def quat_matrix(q):
    x, y, z, w = q
    return np.array([
        [1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
        [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
        [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)],
    ])


def matrix_quat(r):
    """A rotation matrix as a glTF quaternion (x, y, z, w)."""
    t = np.trace(r)
    if t > 0:
        s = np.sqrt(t + 1) * 2
        q = [(r[2, 1] - r[1, 2]) / s, (r[0, 2] - r[2, 0]) / s, (r[1, 0] - r[0, 1]) / s, s / 4]
    elif r[0, 0] > r[1, 1] and r[0, 0] > r[2, 2]:
        s = np.sqrt(1 + r[0, 0] - r[1, 1] - r[2, 2]) * 2
        q = [s / 4, (r[0, 1] + r[1, 0]) / s, (r[0, 2] + r[2, 0]) / s, (r[2, 1] - r[1, 2]) / s]
    elif r[1, 1] > r[2, 2]:
        s = np.sqrt(1 + r[1, 1] - r[0, 0] - r[2, 2]) * 2
        q = [(r[0, 1] + r[1, 0]) / s, s / 4, (r[1, 2] + r[2, 1]) / s, (r[0, 2] - r[2, 0]) / s]
    else:
        s = np.sqrt(1 + r[2, 2] - r[0, 0] - r[1, 1]) * 2
        q = [(r[0, 2] + r[2, 0]) / s, (r[1, 2] + r[2, 1]) / s, s / 4, (r[1, 0] - r[0, 1]) / s]
    return [float(v) for v in q]


class Prim:
    """One primitive's data as arrays (attributes by name, and triangle indices as an (n, 3) array)."""

    def __init__(self, material, attrs, tris):
        self.material = material
        self.attrs = attrs
        self.tris = tris

    def keep(self, mask):
        """Only the triangles where [mask] is true (and only the vertices they use)."""
        tris = self.tris[mask]
        used = np.unique(tris)
        remap = np.full(len(self.attrs["POSITION"]), -1, dtype=np.int64)
        remap[used] = np.arange(len(used))
        return Prim(self.material, {k: v[used] for k, v in self.attrs.items()}, remap[tris])


def pieces(positions, tris):
    """Label each triangle with the separate piece it belongs to (triangles touching at a vertex position share one)."""
    _, inv = np.unique(np.round(positions, 5), axis=0, return_inverse=True)
    inv = inv.ravel()
    parent = np.arange(inv.max() + 1)

    def find(a):
        while parent[a] != a:
            parent[a] = parent[parent[a]]
            a = parent[a]
        return a

    for a, b, c in inv[tris]:
        ra, rb, rc = find(a), find(b), find(c)
        parent[rb] = ra
        parent[find(rc)] = ra
    roots = np.array([find(a) for a in range(len(parent))])
    return roots[inv[tris[:, 0]]]


class Glb:
    def __init__(self, path):
        b = open(path, "rb").read()
        n = struct.unpack("<I", b[12:16])[0]
        self.g = json.loads(b[20:20 + n])
        off = 20 + n
        size = struct.unpack("<I", b[off:off + 4])[0]
        self.bin = b[off + 8:off + 8 + size]
        # Every mesh's primitives as arrays: edited in place, written back by save().
        self.meshes = [[self._read_prim(p) for p in m["primitives"]] for m in self.g["meshes"]]
        self.images = [self._view_bytes(img["bufferView"]) if "bufferView" in img else None for img in self.g.get("images", [])]

    # ---- reading ----

    def _view_bytes(self, i):
        v = self.g["bufferViews"][i]
        return self.bin[v.get("byteOffset", 0):v.get("byteOffset", 0) + v["byteLength"]]

    def _accessor(self, i):
        a = self.g["accessors"][i]
        v = self.g["bufferViews"][a["bufferView"]]
        k = _WIDTH[a["type"]]
        dt = np.dtype(_DTYPES[a["componentType"]])
        start = v.get("byteOffset", 0) + a.get("byteOffset", 0)
        stride = v.get("byteStride", 0)
        if stride and stride != dt.itemsize * k:
            raw = np.frombuffer(self.bin, dtype=np.uint8, count=stride * a["count"], offset=start).reshape(-1, stride)
            arr = raw[:, :dt.itemsize * k].copy().view(dt)
        else:
            arr = np.frombuffer(self.bin, dtype=dt, count=a["count"] * k, offset=start).copy()
        return arr.reshape(-1, k) if k > 1 else arr

    def _read_prim(self, p):
        attrs = {k: self._accessor(i).astype(np.float32) for k, i in p["attributes"].items()}
        tris = self._accessor(p["indices"]).astype(np.int64).reshape(-1, 3)
        return Prim(p.get("material"), attrs, tris)

    # ---- the node tree ----

    def node(self, name):
        return next(i for i, n in enumerate(self.g["nodes"]) if n.get("name") == name)

    def parents(self):
        out = {}
        for i, n in enumerate(self.g["nodes"]):
            for c in n.get("children", []):
                out[c] = i
        return out

    def local(self, i):
        n = self.g["nodes"][i]
        m = np.eye(4)
        if "matrix" in n:
            return np.array(n["matrix"], dtype=float).reshape(4, 4).T
        m[:3, :3] = quat_matrix(n.get("rotation", [0, 0, 0, 1])) * np.array(n.get("scale", [1, 1, 1]))
        m[:3, 3] = n.get("translation", [0, 0, 0])
        return m

    def world(self, i):
        par = self.parents()
        m = self.local(i)
        while i in par:
            i = par[i]
            m = self.local(i) @ m
        return m

    def roots(self):
        return self.g["scenes"][self.g.get("scene", 0)]["nodes"]

    def mesh_nodes(self):
        """(node index, its world matrix) for every node with a mesh."""
        return [(i, self.world(i)) for i, n in enumerate(self.g["nodes"]) if "mesh" in n]

    def add_node(self, name, parent, translation=(0, 0, 0), rotation=None):
        n = {"name": name, "translation": [float(v) for v in translation]}
        if rotation is not None:
            n["rotation"] = [float(v) for v in rotation]
        self.g["nodes"].append(n)
        i = len(self.g["nodes"]) - 1
        self.g["nodes"][parent].setdefault("children", []).append(i)
        return i

    def add_mesh(self, node, prims, name=None):
        """Give [node] a new mesh made of [prims]."""
        self.g["meshes"].append({"name": name or self.g["nodes"][node]["name"], "primitives": [{} for _ in prims]})
        self.meshes.append(list(prims))
        self.g["nodes"][node]["mesh"] = len(self.g["meshes"]) - 1

    def translate(self, i, d):
        n = self.g["nodes"][i]
        t = n.get("translation", [0, 0, 0])
        n["translation"] = [float(t[k] + d[k]) for k in range(3)]

    # ---- writing ----

    def save(self, path):
        g = self.g
        out = bytearray()
        views, accessors = [], []

        def put(data, target=None):
            while len(out) % 4:
                out.append(0)
            v = {"buffer": 0, "byteOffset": len(out), "byteLength": len(data)}
            if target:
                v["target"] = target
            out.extend(data)
            views.append(v)
            return len(views) - 1

        def accessor(arr, ctype, kind, target, minmax=False):
            a = {"bufferView": put(arr.tobytes(), target), "componentType": ctype, "count": len(arr), "type": kind}
            if minmax:
                a["min"] = [float(x) for x in arr.min(0)]
                a["max"] = [float(x) for x in arr.max(0)]
            accessors.append(a)
            return len(accessors) - 1

        for k, img in enumerate(g.get("images", [])):
            if self.images[k] is not None:
                img["bufferView"] = put(self.images[k])
        # Drop primitives with no triangles left, then meshes with no primitives (and their nodes' references).
        keep_mesh = []
        for mi, prims in enumerate(self.meshes):
            prims[:] = [p for p in prims if len(p.tris)]
            keep_mesh.append(bool(prims))
        new_index = {}
        meshes = []
        for mi, prims in enumerate(self.meshes):
            if not keep_mesh[mi]:
                continue
            gp = []
            for p in prims:
                attrs = {}
                for name, arr in p.attrs.items():
                    arr = np.ascontiguousarray(arr, dtype=np.float32)
                    kind = {2: "VEC2", 3: "VEC3", 4: "VEC4"}[arr.shape[1]]
                    attrs[name] = accessor(arr, FLOAT, kind, 34962, minmax=(name == "POSITION"))
                idx = p.tris.reshape(-1)
                big = idx.max() >= 65535
                idx = np.ascontiguousarray(idx, dtype=np.uint32 if big else np.uint16)
                prim = {"attributes": attrs, "indices": accessor(idx, UINT32 if big else UINT16, "SCALAR", 34963)}
                if p.material is not None:
                    prim["material"] = p.material
                gp.append(prim)
            new_index[mi] = len(meshes)
            meshes.append({"name": g["meshes"][mi].get("name", f"mesh{mi}"), "primitives": gp})
        for n in g["nodes"]:
            if "mesh" in n:
                if n["mesh"] in new_index:
                    n["mesh"] = new_index[n["mesh"]]
                else:
                    del n["mesh"]
        self.meshes = [self.meshes[mi] for mi in sorted(new_index)]
        g["meshes"] = meshes
        g["bufferViews"] = views
        g["accessors"] = accessors
        while len(out) % 4:
            out.append(0)
        g["buffers"] = [{"byteLength": len(out)}]
        js = json.dumps(g, separators=(",", ":")).encode()
        js += b" " * ((4 - len(js) % 4) % 4)
        total = 12 + 8 + len(js) + 8 + len(out)
        with open(path, "wb") as f:
            f.write(struct.pack("<III", 0x46546C67, 2, total))
            f.write(struct.pack("<II", len(js), 0x4E4F534A))
            f.write(js)
            f.write(struct.pack("<II", len(out), 0x004E4942))
            f.write(out)
