"""Realistic parts for the planet version (docs/planet/14-art-direction.md): materials that behave like real
surfaces, and helpers for modelling real construction detail. Used by the tools/models/part_*.py scripts, which
build one building part at a time, close up, for approval.

Materials (all in world space, so neighbouring parts match):
  paint     painted cladding: large soft mottling, orange-peel micro-bump, roughness variation, chipped edges,
            grime in the corners, regolith dust low down and on upward-facing surfaces.
  steel     galvanised steel: spangled roughness, darker in the corners, dusty on top.
  sinter    sintered regolith (the pads buildings stand on): pitted, mottled, dusty.
  regolith  the ground: lunar soil with flat (Oren-Nayar) reflection, fine grain, darker where disturbed.
  glass, rubber, interior paint, light panels, LEDs.
Emitters that are only on at night register themselves in NIGHT; render() switches them.

Modelling: extrude (a 2D outline swept along an axis), hull (convex solids), box, cyl (between two points), tube
(a cable or conduit along a path with rounded bends), bolt (washer and hex head), bevel (rounded edges via a
modifier, so every edge catches the light the way real edges do), cut (boolean holes).
"""
import math
import random

import bmesh
import bpy
from mathutils import Matrix, Vector

MATS = {}
NIGHT = []      # (socket, day value, night value)
CUTTERS = {}    # collection name -> collection of boolean cutters


def lin(h):
    h = h.lstrip("#")
    c = [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    return tuple(x / 12.92 if x <= 0.04045 else ((x + 0.055) / 1.055) ** 2.4 for x in c) + (1.0,)


def scale_col(c, f):
    return (c[0] * f, c[1] * f, c[2] * f, 1.0)


def reset():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    MATS.clear()
    NIGHT.clear()
    CUTTERS.clear()
    GROUPS.clear()


# ---------------------------------------------------------------------------------------------------- node helpers
class Tree:
    """A material's node tree with small helpers; `out` is the Principled BSDF."""

    def __init__(self, name):
        m = bpy.data.materials.new(name)
        try:
            m.use_nodes = True
        except Exception:
            pass
        nt = m.node_tree
        for n in list(nt.nodes):
            nt.nodes.remove(n)
        self.m, self.nt = m, nt
        self.output = nt.nodes.new("ShaderNodeOutputMaterial")
        self.b = nt.nodes.new("ShaderNodeBsdfPrincipled")
        nt.links.new(self.b.outputs[0], self.output.inputs["Surface"])
        self._geo = None

    def set(self, sock, v):
        if isinstance(v, (int, float, tuple, list)):
            sock.default_value = v
        else:
            self.nt.links.new(v, sock)

    def node(self, kind, **kw):
        n = self.nt.nodes.new(kind)
        for k, v in kw.items():
            if k in n.inputs:
                self.set(n.inputs[k], v)
            else:
                setattr(n, k, v)
        return n

    @property
    def geo(self):
        if self._geo is None:
            self._geo = self.nt.nodes.new("ShaderNodeNewGeometry")
        return self._geo

    def pos(self):
        return self.geo.outputs["Position"]

    def math(self, op, a, b=None, clamp=False):
        n = self.nt.nodes.new("ShaderNodeMath")
        n.operation = op
        n.use_clamp = clamp
        for i, v in enumerate((a, b)):
            if v is not None:
                self.set(n.inputs[i], v)
        return n.outputs[0]

    def remap(self, v, a, b, c=0.0, d=1.0, smooth=False):
        n = self.nt.nodes.new("ShaderNodeMapRange")
        if smooth:
            n.interpolation_type = "SMOOTHSTEP"
        self.set(n.inputs["Value"], v)
        n.inputs["From Min"].default_value = a
        n.inputs["From Max"].default_value = b
        n.inputs["To Min"].default_value = c
        n.inputs["To Max"].default_value = d
        return n.outputs["Result"]

    def mix(self, fac, a, b):
        mx = self.nt.nodes.new("ShaderNodeMix")
        mx.data_type = "RGBA"
        mx.clamp_factor = True
        self.set(mx.inputs["Factor"], fac)
        for slot, v in (("A", a), ("B", b)):
            sock = [s for s in mx.inputs if s.identifier == f"{slot}_Color"][0]
            self.set(sock, v)
        return [s for s in mx.outputs if s.identifier == "Result_Color"][0]

    def noise(self, scale, detail=4.0, rough=0.55, vec=None, distortion=0.0, stretch=None):
        n = self.nt.nodes.new("ShaderNodeTexNoise")
        n.inputs["Scale"].default_value = scale
        n.inputs["Detail"].default_value = detail
        n.inputs["Roughness"].default_value = rough
        n.inputs["Distortion"].default_value = distortion
        v = vec if vec is not None else self.pos()
        if stretch is not None:
            mp = self.nt.nodes.new("ShaderNodeMapping")
            mp.inputs["Scale"].default_value = stretch
            self.nt.links.new(v, mp.inputs["Vector"])
            v = mp.outputs["Vector"]
        self.nt.links.new(v, n.inputs["Vector"])
        return n.outputs["Fac"]

    def voronoi(self, scale, vec=None, feature="F1", out="Distance"):
        n = self.nt.nodes.new("ShaderNodeTexVoronoi")
        n.feature = feature
        n.inputs["Scale"].default_value = scale
        self.nt.links.new(vec if vec is not None else self.pos(), n.inputs["Vector"])
        return n.outputs[out]

    def bump(self, height, strength, distance, normal=None):
        n = self.nt.nodes.new("ShaderNodeBump")
        n.inputs["Strength"].default_value = strength
        n.inputs["Distance"].default_value = distance
        self.set(n.inputs["Height"], height)
        if normal is not None:
            self.nt.links.new(normal, n.inputs["Normal"])
        return n.outputs["Normal"]

    def up(self):
        """How much the surface faces up (normal z)."""
        sep = self.nt.nodes.new("ShaderNodeSeparateXYZ")
        self.nt.links.new(self.geo.outputs["Normal"], sep.inputs["Vector"])
        return sep.outputs["Z"]

    def height(self):
        sep = self.nt.nodes.new("ShaderNodeSeparateXYZ")
        self.nt.links.new(self.pos(), sep.inputs["Vector"])
        return sep.outputs["Z"]

    def edges(self, radius=0.015):
        """1 on rounded edges, 0 on flat faces."""
        bev = self.nt.nodes.new("ShaderNodeBevel")
        bev.inputs["Radius"].default_value = radius
        dot = self.nt.nodes.new("ShaderNodeVectorMath")
        dot.operation = "DOT_PRODUCT"
        self.nt.links.new(bev.outputs["Normal"], dot.inputs[0])
        self.nt.links.new(self.geo.outputs["Normal"], dot.inputs[1])
        return self.remap(dot.outputs["Value"], 0.995, 0.93)

    def ao(self, distance=0.4):
        n = self.nt.nodes.new("ShaderNodeAmbientOcclusion")
        n.inputs["Distance"].default_value = distance
        n.samples = 8
        return n.outputs["AO"]

    def dust(self, ground=0.3, reach=1.8, top=0.6, amount=1.0):
        """Regolith dust: thick at the ground, fading by `reach` metres up; also on upward-facing surfaces;
        broken up the way dust lies."""
        h = self.remap(self.height(), ground + reach, ground, 0.0, 1.0, smooth=True)
        h = self.math("POWER", h, 1.6)
        u = self.remap(self.up(), 0.3, 0.95, 0.0, top * 0.6, smooth=True)
        d = self.math("MAXIMUM", h, u)
        brk = self.remap(self.noise(1.6, 8.0, 0.6), 0.36, 0.66, 0.25, 1.0)
        fine = self.remap(self.noise(14.0, 4.0, 0.6), 0.3, 0.7, 0.7, 1.0)
        d = self.math("MULTIPLY", d, brk)
        d = self.math("MULTIPLY", d, fine)
        return self.math("MULTIPLY", d, amount, clamp=True)

    def done(self, key):
        MATS[key] = self.m
        return self.m


DUST = lin("#65625d")


# ---------------------------------------------------------------------------------------------------- materials
def seams(t, w, h, mortar=0.008):
    """Flush seams between cladding sections (cut-in lines, nothing raised), projected from whichever axis the
    surface faces, and a slight tone difference from one section to the next. Returns (seam 0..1, tone ~0.5)."""
    sep = t.nt.nodes.new("ShaderNodeSeparateXYZ")
    t.nt.links.new(t.pos(), sep.inputs["Vector"])
    nrm = t.nt.nodes.new("ShaderNodeSeparateXYZ")
    t.nt.links.new(t.geo.outputs["Normal"], nrm.inputs["Vector"])

    def brick(a, b):
        comb = t.nt.nodes.new("ShaderNodeCombineXYZ")
        t.nt.links.new(sep.outputs[a], comb.inputs["X"])
        t.nt.links.new(sep.outputs[b], comb.inputs["Y"])
        br = t.nt.nodes.new("ShaderNodeTexBrick")
        br.offset = 0.5
        br.offset_frequency = 2
        br.inputs["Scale"].default_value = 1.0
        br.inputs["Mortar Size"].default_value = mortar
        br.inputs["Mortar Smooth"].default_value = 0.2
        br.inputs["Brick Width"].default_value = w
        br.inputs["Row Height"].default_value = h
        br.inputs["Color1"].default_value = (0.36, 0.36, 0.36, 1.0)
        br.inputs["Color2"].default_value = (0.56, 0.56, 0.56, 1.0)
        br.inputs["Mortar"].default_value = (0.5, 0.5, 0.5, 1.0)
        t.nt.links.new(comb.outputs[0], br.inputs["Vector"])
        return br

    bxz, byz, bxy = brick("X", "Z"), brick("Y", "Z"), brick("X", "Y")
    ax = t.math("ABSOLUTE", nrm.outputs["X"])
    ay = t.math("ABSOLUTE", nrm.outputs["Y"])
    az = t.math("ABSOLUTE", nrm.outputs["Z"])
    sx = t.math("GREATER_THAN", ax, ay)
    sz = t.math("GREATER_THAN", az, t.math("MAXIMUM", ax, ay))
    sz = t.math("MULTIPLY", sz, t.math("GREATER_THAN", az, 0.75))
    f = t.math("ADD", t.math("MULTIPLY", bxz.outputs["Fac"], t.math("SUBTRACT", 1.0, sx)), t.math("MULTIPLY", byz.outputs["Fac"], sx))
    f = t.math("ADD", t.math("MULTIPLY", f, t.math("SUBTRACT", 1.0, sz)), t.math("MULTIPLY", bxy.outputs["Fac"], sz))
    tone = t.mix(sx, bxz.outputs["Color"], byz.outputs["Color"])
    tone = t.mix(sz, tone, bxy.outputs["Color"])
    return f, tone


def paint(name, colour, rough=0.5, chip="#6e7276", chip_metal=0.0, metal=0.0, dust=1.0, mottle=0.05, ground=0.3,
          seam=None):
    """Painted cladding (see the module docstring). seam=(width, height) adds flush seams every so many metres."""
    if name in MATS:
        return MATS[name]
    t = Tree(name)
    base = lin(colour)
    big = t.remap(t.noise(0.22, 3.0, 0.5), 0.3, 0.7)
    col = t.mix(big, scale_col(base, 1 - mottle), scale_col(base, 1 + mottle * 0.6))
    mid = t.remap(t.noise(2.6, 6.0, 0.55), 0.35, 0.65)
    col = t.mix(t.math("MULTIPLY", mid, 0.5), col, scale_col(base, 0.94))
    # faint vertical weathering (dust settling and UV bleaching are not uniform)
    streak = t.remap(t.noise(1.0, 5.0, 0.6, stretch=(5.0, 5.0, 0.4)), 0.5, 0.8, 0.0, 0.18)
    col = t.mix(streak, col, scale_col(base, 0.86))
    # each part a slightly different shade, as real parts are
    oi = t.nt.nodes.new("ShaderNodeObjectInfo")
    col = t.mix(t.remap(oi.outputs["Random"], 0.0, 1.0, 0.0, 1.0), scale_col(base, 0.95), col)
    sm = None
    if seam:
        sm, tone = seams(t, seam[0], seam[1])
        vm = t.nt.nodes.new("ShaderNodeVectorMath")
        vm.operation = "MULTIPLY"
        t.nt.links.new(col, vm.inputs[0])
        sc2 = t.nt.nodes.new("ShaderNodeVectorMath")
        sc2.operation = "SCALE"
        t.nt.links.new(tone, sc2.inputs[0])
        sc2.inputs["Scale"].default_value = 2.0
        t.nt.links.new(sc2.outputs[0], vm.inputs[1])
        col = vm.outputs[0]
        col = t.mix(t.math("MULTIPLY", sm, 0.7), col, scale_col(base, 0.45))
    # chipped edges
    chips = t.math("MULTIPLY", t.edges(0.02), t.remap(t.noise(9.0, 12.0, 0.7), 0.48, 0.6), clamp=True)
    col = t.mix(chips, col, lin(chip))
    # grime in the corners
    grime = t.remap(t.ao(0.5), 0.35, 1.0, 0.45, 0.0)
    col = t.mix(grime, col, lin("#3c3a37"))
    # dust
    d = t.dust(ground=ground, amount=dust)
    col = t.mix(d, col, DUST)
    t.set(t.b.inputs["Base Color"], col)
    r = t.math("ADD", rough, t.remap(t.noise(3.0, 5.0, 0.5), 0.3, 0.7, -0.08, 0.08))
    r = t.math("ADD", r, t.math("MULTIPLY", d, 0.95 - rough))
    r = t.math("ADD", r, t.math("MULTIPLY", chips, -0.15), clamp=True)
    t.set(t.b.inputs["Roughness"], r)
    t.set(t.b.inputs["Metallic"], t.math("ADD", metal, t.math("MULTIPLY", chips, chip_metal - metal), clamp=True))
    nrm = t.bump(t.noise(160.0, 2.0, 0.5), 0.05, 0.0015)
    nrm = t.bump(t.noise(0.7, 2.0, 0.4), 0.05, 0.03, nrm)
    if sm is not None:
        nrm = t.bump(t.math("SUBTRACT", 1.0, sm), 0.6, 0.004, nrm)
    t.set(t.b.inputs["Normal"], nrm)
    return t.done(name)


def steel(name="steel", colour="#a1a5a9", rough=0.38):
    if name in MATS:
        return MATS[name]
    t = Tree(name)
    base = lin(colour)
    spang = t.voronoi(28.0, out="Color")
    sep = t.nt.nodes.new("ShaderNodeSeparateColor")
    t.nt.links.new(spang, sep.inputs[0])
    col = t.mix(t.math("MULTIPLY", sep.outputs[0], 0.5), base, scale_col(base, 0.82))
    grime = t.remap(t.ao(0.3), 0.3, 1.0, 0.5, 0.0)
    col = t.mix(grime, col, lin("#3a3936"))
    d = t.dust(amount=0.8)
    col = t.mix(d, col, DUST)
    t.set(t.b.inputs["Base Color"], col)
    t.b.inputs["Metallic"].default_value = 1.0
    r = t.math("ADD", rough, t.math("MULTIPLY", sep.outputs[1], 0.16))
    r = t.math("ADD", r, t.math("MULTIPLY", d, 0.5), clamp=True)
    t.set(t.b.inputs["Roughness"], r)
    t.set(t.b.inputs["Normal"], t.bump(t.noise(90.0, 3.0, 0.5), 0.04, 0.001))
    return t.done(name)


def sinter(name="sinter", colour="#6e6a63"):
    """Sintered regolith: the pads and footings buildings stand on."""
    if name in MATS:
        return MATS[name]
    t = Tree(name)
    base = lin(colour)
    col = t.mix(t.remap(t.noise(0.35, 4.0, 0.6), 0.3, 0.7), scale_col(base, 0.86), scale_col(base, 1.1))
    col = t.mix(t.math("MULTIPLY", t.remap(t.noise(5.0, 8.0, 0.6), 0.4, 0.7), 0.6), col, scale_col(base, 0.8))
    pits = t.remap(t.voronoi(22.0), 0.0, 0.12, 1.0, 0.0)
    pits = t.math("MULTIPLY", pits, t.remap(t.noise(3.0), 0.45, 0.6))
    col = t.mix(t.math("MULTIPLY", pits, 0.5), col, scale_col(base, 0.55))
    d = t.dust(ground=0.0, reach=0.6, top=0.9, amount=0.9)
    col = t.mix(d, col, DUST)
    t.set(t.b.inputs["Base Color"], col)
    t.b.inputs["Roughness"].default_value = 0.93
    if "Diffuse Roughness" in t.b.inputs:
        t.b.inputs["Diffuse Roughness"].default_value = 1.0
    nrm = t.bump(t.math("SUBTRACT", t.noise(30.0, 8.0, 0.6), pits), 0.35, 0.006)
    nrm = t.bump(t.noise(2.0, 3.0, 0.5), 0.1, 0.02, nrm)
    t.set(t.b.inputs["Normal"], nrm)
    return t.done(name)


def printed(name="printed", colour="#57534e", layer=0.032, scorch=False):
    """Regolith printed in layers (sintered walls laid down by a printer): sinter with horizontal layer beads, each
    layer a slightly different shade and not quite level. scorch=True darkens the faces that look along the
    object's -y (a blast wall's pad side) in rising streaks, as engine exhaust leaves them."""
    if name in MATS:
        return MATS[name]
    t = Tree(name)
    base = lin(colour)
    z = t.height()
    zz = t.math("ADD", z, t.math("MULTIPLY", t.math("SUBTRACT", t.noise(0.9, 2.0, 0.5), 0.5), layer * 0.5))
    q = t.math("DIVIDE", zz, layer)
    ph = t.math("FRACT", q)
    bead = t.math("SINE", t.math("MULTIPLY", ph, math.pi))           # 0 at a layer joint, 1 mid-bead
    joint = t.remap(bead, 0.0, 0.45, 1.0, 0.0, smooth=True)
    wn = t.nt.nodes.new("ShaderNodeTexWhiteNoise")
    wn.noise_dimensions = "1D"
    t.nt.links.new(t.math("FLOOR", q), wn.inputs["W"])
    col = t.mix(t.remap(t.noise(0.35, 4.0, 0.6), 0.3, 0.7), scale_col(base, 0.88), scale_col(base, 1.08))
    col = t.mix(t.math("MULTIPLY", wn.outputs["Value"], 0.5), col, scale_col(base, 0.9))
    col = t.mix(t.math("MULTIPLY", joint, 0.45), col, scale_col(base, 0.62))
    pits = t.remap(t.voronoi(26.0), 0.0, 0.1, 1.0, 0.0)
    pits = t.math("MULTIPLY", pits, t.remap(t.noise(3.0), 0.45, 0.6))
    col = t.mix(t.math("MULTIPLY", pits, 0.4), col, scale_col(base, 0.55))
    if scorch:
        vt = t.nt.nodes.new("ShaderNodeVectorTransform")
        vt.vector_type = "NORMAL"
        vt.convert_from = "WORLD"
        vt.convert_to = "OBJECT"
        t.nt.links.new(t.geo.outputs["Normal"], vt.inputs["Vector"])
        sep = t.nt.nodes.new("ShaderNodeSeparateXYZ")
        t.nt.links.new(vt.outputs["Vector"], sep.inputs["Vector"])
        face = t.remap(sep.outputs["Y"], -0.4, -0.85, 0.0, 1.0, smooth=True)
        tc = t.nt.nodes.new("ShaderNodeTexCoord")
        blot = t.remap(t.noise(0.7, 6.0, 0.62, vec=tc.outputs["Object"], stretch=(1.4, 1.4, 0.75)), 0.4, 0.66)
        fine = t.remap(t.noise(6.0, 4.0, 0.6, vec=tc.outputs["Object"]), 0.3, 0.7, 0.75, 1.0)
        rise = t.remap(t.height(), 0.5, 4.8, 1.0, 0.2, smooth=True)
        s = t.math("MULTIPLY", t.math("MULTIPLY", t.math("MULTIPLY", face, blot), rise), fine, clamp=True)
        col = t.mix(t.math("MULTIPLY", s, 0.7), col, lin("#2a2a29"))
    d = t.dust(ground=0.0, reach=0.7, top=0.9, amount=0.9)
    col = t.mix(d, col, DUST)
    t.set(t.b.inputs["Base Color"], col)
    t.b.inputs["Roughness"].default_value = 0.92
    if "Diffuse Roughness" in t.b.inputs:
        t.b.inputs["Diffuse Roughness"].default_value = 1.0
    h = t.math("SUBTRACT", t.math("POWER", bead, 0.5), t.math("MULTIPLY", pits, 0.5))
    nrm = t.bump(h, 0.55, 0.006)
    nrm = t.bump(t.noise(30.0, 8.0, 0.6), 0.25, 0.004, nrm)
    nrm = t.bump(t.noise(1.5, 3.0, 0.5), 0.1, 0.02, nrm)
    t.set(t.b.inputs["Normal"], nrm)
    return t.done(name)


def apron(name="apron", colour="#4b4a49", scorch=9.0):
    """A landing apron's sintered slabs, ground flat: sinter grain, and round the origin of the object's frame (the
    touchdown point) exhaust scorch in rays, swept clean of dust. Give the slabs and the flush markings on them
    the same `scorch` so the markings are burnt with the slabs."""
    if name in MATS:
        return MATS[name]
    t = Tree(name)
    base = lin(colour)
    tc = t.nt.nodes.new("ShaderNodeTexCoord")
    ob = tc.outputs["Object"]
    sep = t.nt.nodes.new("ShaderNodeSeparateXYZ")
    t.nt.links.new(ob, sep.inputs["Vector"])
    x, y = sep.outputs["X"], sep.outputs["Y"]
    r = t.math("SQRT", t.math("ADD", t.math("MULTIPLY", x, x), t.math("MULTIPLY", y, y)))
    ang = t.math("ARCTAN2", y, x)
    pol = t.nt.nodes.new("ShaderNodeCombineXYZ")
    t.nt.links.new(t.math("MULTIPLY", ang, 2.5), pol.inputs["X"])
    t.nt.links.new(t.math("MULTIPLY", r, 0.06), pol.inputs["Y"])
    rays = t.remap(t.noise(3.0, 4.0, 0.55, vec=pol.outputs[0]), 0.4, 0.68)
    fall = t.remap(r, scorch * 0.2, scorch * 1.3, 1.0, 0.0, smooth=True)
    blot = t.remap(t.noise(0.4, 5.0, 0.6, vec=ob), 0.35, 0.65, 0.7, 1.0)
    s = t.math("MULTIPLY", t.math("POWER", fall, 0.7), t.math("ADD", 0.6, t.math("MULTIPLY", rays, 0.4)))
    s = t.math("MULTIPLY", s, blot, clamp=True)
    col = t.mix(t.remap(t.noise(0.25, 4.0, 0.6), 0.3, 0.7), scale_col(base, 0.9), scale_col(base, 1.07))
    col = t.mix(t.math("MULTIPLY", t.remap(t.noise(4.0, 6.0, 0.6), 0.4, 0.7), 0.5), col, scale_col(base, 0.86))
    pits = t.math("MULTIPLY", t.remap(t.voronoi(30.0), 0.0, 0.08, 1.0, 0.0), t.remap(t.noise(3.0), 0.5, 0.62))
    col = t.mix(t.math("MULTIPLY", pits, 0.35), col, scale_col(base, 0.6))
    col = t.mix(s, col, lin("#1b1b1a"))
    d = t.dust(ground=0.0, reach=0.3, top=0.55, amount=0.75)
    d = t.math("MULTIPLY", d, t.math("SUBTRACT", 1.0, t.math("MULTIPLY", fall, 0.85)))
    col = t.mix(d, col, DUST)
    t.set(t.b.inputs["Base Color"], col)
    t.set(t.b.inputs["Roughness"], t.math("ADD", 0.86, t.math("MULTIPLY", s, -0.12)))
    if "Diffuse Roughness" in t.b.inputs:
        t.b.inputs["Diffuse Roughness"].default_value = 1.0
    nrm = t.bump(t.math("SUBTRACT", t.noise(40.0, 6.0, 0.6), pits), 0.25, 0.004)
    nrm = t.bump(t.noise(1.2, 3.0, 0.5), 0.06, 0.02, nrm)
    t.set(t.b.inputs["Normal"], nrm)
    return t.done(name)


def pv(name="pv_cells", cell=0.156, colour="#0f151d"):
    """Solar cells under a glass cover, for a module built in the x-z plane of its object's frame: square cells
    with thin light gaps between them, three faint busbars each, a slightly different shade per cell, and a glossy
    coat that mirrors the sky (black) and the Sun."""
    if name in MATS:
        return MATS[name]
    t = Tree(name)
    base = lin(colour)
    tc = t.nt.nodes.new("ShaderNodeTexCoord")
    sep = t.nt.nodes.new("ShaderNodeSeparateXYZ")
    t.nt.links.new(tc.outputs["Object"], sep.inputs["Vector"])
    u = t.math("DIVIDE", sep.outputs["X"], cell)
    v = t.math("DIVIDE", sep.outputs["Z"], cell)
    fu, fv = t.math("FRACT", u), t.math("FRACT", v)

    def near_edge(f, w):
        return t.math("LESS_THAN", t.math("MINIMUM", f, t.math("SUBTRACT", 1.0, f)), w)

    gap = t.math("MAXIMUM", near_edge(fu, 0.018), near_edge(fv, 0.018))
    bus = t.math("LESS_THAN", t.math("ABSOLUTE", t.math("SUBTRACT", t.math("FRACT", t.math("MULTIPLY", fu, 3.0)), 0.5)), 0.012)
    wn = t.nt.nodes.new("ShaderNodeTexWhiteNoise")
    wn.noise_dimensions = "3D"
    cc = t.nt.nodes.new("ShaderNodeCombineXYZ")
    t.nt.links.new(t.math("FLOOR", u), cc.inputs["X"])
    t.nt.links.new(t.math("FLOOR", v), cc.inputs["Y"])
    t.nt.links.new(cc.outputs[0], wn.inputs["Vector"])
    col = t.mix(t.math("MULTIPLY", wn.outputs["Value"], 0.6), scale_col(base, 0.85), scale_col(base, 1.2))
    col = t.mix(t.math("MULTIPLY", bus, 0.35), col, lin("#4a5058"))
    col = t.mix(gap, col, lin("#2e3339"))
    d = t.dust(ground=0.0, reach=0.2, top=0.8, amount=0.5)
    col = t.mix(t.math("MULTIPLY", d, 0.5), col, DUST)
    t.set(t.b.inputs["Base Color"], col)
    t.b.inputs["Roughness"].default_value = 0.55
    t.b.inputs["Metallic"].default_value = 0.0
    if "Specular IOR Level" in t.b.inputs:
        t.b.inputs["Specular IOR Level"].default_value = 0.25
    if "Coat Weight" in t.b.inputs:
        t.b.inputs["Coat Weight"].default_value = 0.5
        t.b.inputs["Coat Roughness"].default_value = 0.02
    t.set(t.b.inputs["Normal"], t.bump(t.math("MULTIPLY", gap, -1.0), 0.2, 0.002))
    return t.done(name)


def frosted(name="frosted", colour="#3a3d40", frost="#8d959c", reach=2.4, above=None):
    """A dark insulated skin that frosts near the cold ground: a crystalline cool-grey rime, thickest at the bottom
    and thinning upward in patches, slightly sparkly (never white)."""
    if name in MATS:
        return MATS[name]
    t = Tree(name)
    base = lin(colour)
    col = t.mix(t.remap(t.noise(0.6, 4.0, 0.6), 0.3, 0.7), scale_col(base, 0.9), scale_col(base, 1.1))
    if above is None:
        f = t.remap(t.height(), reach, 0.2, 0.0, 1.0, smooth=True)
    else:
        f = t.remap(t.height(), above, above + reach, 0.0, 1.0, smooth=True)
    f = t.math("MULTIPLY", f, t.remap(t.noise(1.8, 6.0, 0.65), 0.3, 0.62, 0.35, 1.0))
    grain = t.remap(t.voronoi(90.0), 0.0, 0.3, 1.0, 0.6)
    col = t.mix(t.math("MULTIPLY", f, 0.9), col, lin(frost))
    col = t.mix(t.math("MULTIPLY", t.math("MULTIPLY", f, grain), 0.3), col, scale_col(lin(frost), 1.15))
    t.set(t.b.inputs["Base Color"], col)
    t.set(t.b.inputs["Roughness"], t.math("SUBTRACT", 0.8, t.math("MULTIPLY", f, 0.35)))
    nrm = t.bump(t.math("MULTIPLY", f, t.noise(40.0, 6.0, 0.7)), 0.6, 0.004)
    nrm = t.bump(t.noise(0.9, 3.0, 0.5), 0.08, 0.02, nrm)
    t.set(t.b.inputs["Normal"], nrm)
    return t.done(name)


def regolith(name="regolith", colour="#6c6964"):
    """Lunar soil. Flat, dusty reflection; fine grain; darker and smoother where tracks have disturbed it."""
    if name in MATS:
        return MATS[name]
    t = Tree(name)
    base = lin(colour)
    col = t.mix(t.remap(t.noise(0.08, 4.0, 0.6), 0.3, 0.7), scale_col(base, 0.9), scale_col(base, 1.08))
    col = t.mix(t.remap(t.noise(1.2, 6.0, 0.6), 0.35, 0.65), scale_col(base, 0.93), col)
    at = t.nt.nodes.new("ShaderNodeAttribute")
    at.attribute_type = "GEOMETRY"
    at.attribute_name = "disturb"
    col = t.mix(t.math("MULTIPLY", at.outputs["Fac"], 0.75), col, scale_col(base, 0.72))
    t.set(t.b.inputs["Base Color"], col)
    t.b.inputs["Roughness"].default_value = 1.0
    if "Specular IOR Level" in t.b.inputs:
        t.b.inputs["Specular IOR Level"].default_value = 0.25
    if "Diffuse Roughness" in t.b.inputs:
        t.b.inputs["Diffuse Roughness"].default_value = 1.0
    grain = t.noise(22.0, 10.0, 0.65)
    pebbles = t.remap(t.voronoi(70.0), 0.0, 0.2, 1.0, 0.0)
    h = t.math("ADD", grain, t.math("MULTIPLY", pebbles, 0.6))
    nrm = t.bump(h, 0.45, 0.012)
    nrm = t.bump(t.noise(3.0, 6.0, 0.6), 0.25, 0.03, nrm)
    t.set(t.b.inputs["Normal"], nrm)
    return t.done(name)


def rock(name="rock", colour="#77736c"):
    if name in MATS:
        return MATS[name]
    t = Tree(name)
    tc = t.nt.nodes.new("ShaderNodeTexCoord")
    v = tc.outputs["Object"]
    base = lin(colour)
    col = t.mix(t.remap(t.noise(2.0, 6.0, 0.6, vec=v), 0.3, 0.7), scale_col(base, 0.75), scale_col(base, 1.15))
    d = t.remap(t.up(), 0.4, 0.95, 0.0, 0.6)
    col = t.mix(d, col, DUST)
    t.set(t.b.inputs["Base Color"], col)
    t.b.inputs["Roughness"].default_value = 0.92
    if "Diffuse Roughness" in t.b.inputs:
        t.b.inputs["Diffuse Roughness"].default_value = 1.0
    t.set(t.b.inputs["Normal"], t.bump(t.noise(6.0, 10.0, 0.7, vec=v), 0.8, 0.05))
    return t.done(name)


def glass(name="glass", tint=(0.9, 0.97, 0.97, 1.0), rough=0.015):
    if name in MATS:
        return MATS[name]
    t = Tree(name)
    t.b.inputs["Base Color"].default_value = tint
    t.b.inputs["Roughness"].default_value = rough
    t.b.inputs["IOR"].default_value = 1.52
    t.b.inputs["Transmission Weight"].default_value = 1.0
    return t.done(name)


def plain(name, colour, rough=0.5, metal=0.0, bump=0.0):
    if name in MATS:
        return MATS[name]
    t = Tree(name)
    t.b.inputs["Base Color"].default_value = lin(colour)
    t.b.inputs["Roughness"].default_value = rough
    t.b.inputs["Metallic"].default_value = metal
    if bump:
        t.set(t.b.inputs["Normal"], t.bump(t.noise(60.0, 3.0), bump, 0.002))
    return t.done(name)


def emitter(name, colour, day=0.0, night=10.0, base="#202224"):
    """A surface that glows: `day` and `night` strengths (an interior light is on in both)."""
    if name in MATS:
        return MATS[name]
    t = Tree(name)
    t.b.inputs["Base Color"].default_value = lin(base)
    t.b.inputs["Roughness"].default_value = 0.3
    t.b.inputs["Emission Color"].default_value = colour
    t.b.inputs["Emission Strength"].default_value = day
    NIGHT.append((t.b.inputs["Emission Strength"], day, night))
    return t.done(name)


# ---------------------------------------------------------------------------------------------------- objects
def link(o, parent=None):
    bpy.context.scene.collection.objects.link(o)
    if parent is not None:
        o.parent = parent
    return o


def empty(name, matrix=None, parent=None, loc=None):
    e = bpy.data.objects.new(name, None)
    link(e, parent)
    if matrix is not None:
        e.matrix_basis = matrix
    if loc is not None:
        e.location = loc
    return e


GROUPS = []     # the components being built, innermost last


def place_matrix(loc=(0.0, 0.0, 0.0), rot=0.0, scale=1.0):
    """A placement: turned `rot` degrees about z, then moved to `loc`."""
    return Matrix.Translation(Vector(loc)) @ Matrix.Rotation(math.radians(rot), 4, "Z") @ Matrix.Scale(scale, 4)


class group:
    """Build a component in its own frame:

        with R.group("tank1", loc=(10, 4, 0), rot=30):
            comp_tank.build(M, height=12)

    The component is built at its own origin; every object made inside without a parent (meshes, lights,
    cutters, inner groups) is parented to an empty at the placement, so it all moves together."""

    def __init__(self, name, loc=(0.0, 0.0, 0.0), rot=0.0, matrix=None):
        self.name = name
        self.prefix = name + ":"
        self.matrix = matrix if matrix is not None else place_matrix(loc, rot)

    def __enter__(self):
        self.before = set(bpy.data.objects)
        self.empty = empty(self.name, self.matrix)
        GROUPS.append(self)
        return self.empty

    def __exit__(self, *exc):
        GROUPS.pop()
        for o in bpy.data.objects:
            if o.parent is None and o is not self.empty and o not in self.before:
                o.parent = self.empty
        return False


def frame_matrix(origin, u, v, n):
    """A local frame: x along u, y along v, z along n, at origin."""
    m = Matrix.Identity(4)
    for i, c in enumerate((u, v, n)):
        for r in range(3):
            m[r][i] = c[r]
    for r in range(3):
        m[r][3] = origin[r]
    return m


def from_bm(name, bm, mat, parent=None, smooth=True, sharp=35.0):
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    if smooth:
        for p in me.polygons:
            p.use_smooth = True
        try:
            me.set_sharp_from_angle(angle=math.radians(sharp))
        except Exception:
            pass
    for m in (mat if isinstance(mat, (list, tuple)) else [mat]):
        me.materials.append(m)
    return link(bpy.data.objects.new(name, me), parent)


def bevel(o, w=0.02, seg=3, angle=35.0):
    """Round the object's edges (a modifier, applied at render time)."""
    m = o.modifiers.new("bevel", "BEVEL")
    m.width = w
    m.segments = seg
    m.limit_method = "ANGLE"
    m.angle_limit = math.radians(angle)
    m.harden_normals = True
    try:
        m.miter_outer = "MITER_ARC"
    except Exception:
        pass
    for p in o.data.polygons:
        p.use_smooth = True
    return o


def extrude(name, poly, a0, a1, mat, axis="x", parent=None, bev=0.02, seg=3):
    """A solid from a 2D outline swept from a0 to a1 along `axis`. Outline coordinates: for x (y, z); for y
    (x, z); for z (x, y)."""
    bm = bmesh.new()

    def P(c, a):
        return (a, c[0], c[1]) if axis == "x" else (c[0], a, c[1]) if axis == "y" else (c[0], c[1], a)

    r0 = [bm.verts.new(P(c, a0)) for c in poly]
    r1 = [bm.verts.new(P(c, a1)) for c in poly]
    bm.faces.new(r0[::-1])
    bm.faces.new(r1)
    n = len(poly)
    for i in range(n):
        j = (i + 1) % n
        bm.faces.new((r0[i], r0[j], r1[j], r1[i]))
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])
    o = from_bm(name, bm, mat, parent, smooth=False)
    if bev:
        bevel(o, bev, seg)
    return o


def sweep(name, section, p0, p1, mat, up=(0, 0, 1), parent=None, bev=0.01, seg=2):
    """A straight member from p0 to p1 with the given cross-section [(a, b), ...]: a across, b along `up`."""
    p0, p1 = Vector(p0), Vector(p1)
    ax = (p1 - p0).normalized()
    upv = Vector(up)
    if abs(ax.dot(upv.normalized())) > 0.99:
        upv = Vector((0, 1, 0)) if abs(ax.y) < 0.9 else Vector((1, 0, 0))
    side = ax.cross(upv).normalized()
    upn = side.cross(ax).normalized()
    bm = bmesh.new()
    r0 = [bm.verts.new(p0 + side * a + upn * b) for (a, b) in section]
    r1 = [bm.verts.new(p1 + side * a + upn * b) for (a, b) in section]
    bm.faces.new(r0[::-1])
    bm.faces.new(r1)
    n = len(section)
    for i in range(n):
        j = (i + 1) % n
        bm.faces.new((r0[i], r0[j], r1[j], r1[i]))
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])
    o = from_bm(name, bm, mat, parent, smooth=False)
    if bev:
        bevel(o, bev, seg)
    return o


def chamfered_rect(w, h, c):
    a, b = w / 2, h / 2
    return [(-a + c, -b), (a - c, -b), (a, -b + c), (a, b - c), (a - c, b), (-a + c, b), (-a, b - c), (-a, -b + c)]


def ibeam_section(h, w, tf, tw):
    a, b, c = w / 2, h / 2, tw / 2
    return [(-a, -b), (a, -b), (a, -b + tf), (c, -b + tf), (c, b - tf), (a, b - tf), (a, b), (-a, b), (-a, b - tf),
            (-c, b - tf), (-c, -b + tf), (-a, -b + tf)]


def hull_bm(pts):
    bm = bmesh.new()
    for q in pts:
        bm.verts.new(tuple(q))
    bmesh.ops.convex_hull(bm, input=bm.verts[:])
    bmesh.ops.dissolve_limit(bm, angle_limit=math.radians(0.5), verts=bm.verts[:], edges=bm.edges[:])
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])
    return bm


def hull(name, pts, mat, parent=None, bev=0.015, seg=2):
    o = from_bm(name, hull_bm(pts), mat, parent, smooth=False)
    if bev:
        bevel(o, bev, seg)
    return o


def box(name, x0, x1, y0, y1, z0, z1, mat, parent=None, bev=0.01, seg=2):
    return hull(name, [(x, y, z) for x in (x0, x1) for y in (y0, y1) for z in (z0, z1)], mat, parent, bev, seg)


def rbox(name, x0, x1, y0, y1, z0, z1, mat, parent=None, radius=0.04, seg=4):
    """A box with well-rounded edges (housings, enclosures)."""
    o = box(name, x0, x1, y0, y1, z0, z1, mat, parent, bev=0)
    return bevel(o, radius, seg, 30)


def cyl(name, p0, p1, r, mat, parent=None, verts=24, r1=None, bev=0.0, cap=True):
    p0, p1 = Vector(p0), Vector(p1)
    d = p1 - p0
    bm = bmesh.new()
    bmesh.ops.create_cone(bm, cap_ends=cap, cap_tris=False, segments=verts, radius1=r, radius2=r if r1 is None else r1,
                          depth=d.length)
    q = d.normalized().to_track_quat("Z", "Y")
    bmesh.ops.transform(bm, matrix=Matrix.Translation((p0 + p1) / 2) @ q.to_matrix().to_4x4(), verts=bm.verts[:])
    o = from_bm(name, bm, mat, parent, smooth=True, sharp=40 if verts > 8 else 50)
    if bev:
        bevel(o, bev, 2, 40 if verts > 8 else 50)
    return o


def lathe(name, profile, mat, centre=(0.0, 0.0, 0.0), parent=None, verts=48, closed=False, sharp=40.0, a0=0.0, a1=None):
    """A solid of revolution about the vertical axis through `centre`: `profile` is [(r, z), ...] (r = 0 ends on
    the axis); closed joins its last point to its first (for rings)."""
    bm = bmesh.new()
    vs = [bm.verts.new((max(r, 0.0), 0.0, z)) for (r, z) in profile]
    es = [bm.edges.new((vs[i], vs[i + 1])) for i in range(len(vs) - 1)]
    if closed:
        es.append(bm.edges.new((vs[-1], vs[0])))
    full = a1 is None
    ang = 2 * math.pi if full else (a1 - a0)
    if a0:
        bmesh.ops.rotate(bm, verts=vs, cent=(0, 0, 0), matrix=Matrix.Rotation(a0, 3, "Z"))
    bmesh.ops.spin(bm, geom=vs + es, cent=(0, 0, 0), axis=(0, 0, 1), steps=verts, angle=ang, use_merge=full)
    bmesh.ops.remove_doubles(bm, verts=bm.verts[:], dist=1e-5)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])
    bmesh.ops.translate(bm, vec=Vector(centre), verts=bm.verts[:])
    return from_bm(name, bm, mat, parent, smooth=True, sharp=sharp)


def sphere(name, r, loc, mat, parent=None, segs=24, half=False):
    bm = bmesh.new()
    bmesh.ops.create_uvsphere(bm, u_segments=segs, v_segments=segs // 2, radius=r)
    if half:
        bmesh.ops.delete(bm, geom=[v for v in bm.verts if v.co.z < -1e-4], context="VERTS")
    bmesh.ops.translate(bm, vec=Vector(loc), verts=bm.verts[:])
    return from_bm(name, bm, mat, parent, smooth=True, sharp=80)


def tube(name, pts, r, mat, parent=None, bend=0.15):
    """A cable or conduit along a path, with rounded bends."""
    pts = [Vector(p) for p in pts]
    path = [pts[0]]
    for i in range(1, len(pts) - 1):
        a, b, c = pts[i - 1], pts[i], pts[i + 1]
        rr = min(bend, (b - a).length * 0.45, (c - b).length * 0.45)
        p_in = b - (b - a).normalized() * rr
        p_out = b + (c - b).normalized() * rr
        for k in range(9):
            t = k / 8
            path.append((1 - t) ** 2 * p_in + 2 * (1 - t) * t * b + t * t * p_out)
    path.append(pts[-1])
    cu = bpy.data.curves.new(name, "CURVE")
    cu.dimensions = "3D"
    cu.bevel_depth = r
    cu.bevel_resolution = 4
    cu.use_fill_caps = True
    sp = cu.splines.new("POLY")
    sp.points.add(len(path) - 1)
    for p, q in zip(sp.points, path):
        p.co = (q.x, q.y, q.z, 1.0)
    sp.use_smooth = True
    cu.materials.append(mat)
    return link(bpy.data.objects.new(name, cu), parent)


def bolt(name, at, normal, M, size=0.022, parent=None):
    """A hex bolt head on a washer, standing on a surface with the given normal."""
    n = Vector(normal).normalized()
    at = Vector(at)
    cyl(name + "_w", at, at + n * 0.005, size * 1.7, M["steel"], parent, verts=16)
    cyl(name + "_h", at + n * 0.005, at + n * (0.005 + size * 0.75), size, M["steel"], parent, verts=6, bev=0.002)
    cyl(name + "_t", at + n * (0.005 + size * 0.75), at + n * (0.005 + size * 1.25), size * 0.45, M["steel"], parent,
        verts=12)


def cutters(coll):
    """The collection of boolean cutters called `coll` (hidden from the render). Inside a `group`, each instance
    has its own collections, so one component's cutters never touch another's."""
    coll = "".join(g.prefix for g in GROUPS) + coll
    if coll not in CUTTERS:
        c = bpy.data.collections.new(coll)
        bpy.context.scene.collection.children.link(c)
        c.hide_render = True
        CUTTERS[coll] = c
    return CUTTERS[coll]


def cutter(coll, name, pts, parent=None):
    """A convex cutter added to a collection."""
    bm = hull_bm(pts)
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    o = bpy.data.objects.new(name, me)
    cutters(coll).objects.link(o)
    if parent is not None:
        o.parent = parent
    o.display_type = "WIRE"
    return o


def cut(o, coll):
    """Cut every cutter in a collection out of o (before its bevel, so the cut edges are rounded too)."""
    m = o.modifiers.new("cut", "BOOLEAN")
    m.operation = "DIFFERENCE"
    m.operand_type = "COLLECTION"
    m.collection = cutters(coll)
    m.solver = "EXACT"
    # keep the bevel last
    bev = [x for x in o.modifiers if x.type == "BEVEL"]
    if bev:
        o.modifiers.move(len(o.modifiers) - 1, 0)
    return o


# ---------------------------------------------------------------------------------------------------- ground
def ground(height, x0, x1, y0, y1, step, M, disturb=None):
    """A grid of the given extent and spacing, raised by height(x, y); `disturb(x, y)` in 0..1 marks
    disturbed soil (tracks)."""
    nx, ny = int((x1 - x0) / step) + 1, int((y1 - y0) / step) + 1
    me = bpy.data.meshes.new("ground")
    verts = []
    for j in range(ny):
        y = y0 + j * step
        for i in range(nx):
            x = x0 + i * step
            verts.append((x, y, height(x, y)))
    faces = []
    for j in range(ny - 1):
        for i in range(nx - 1):
            a = j * nx + i
            faces.append((a, a + 1, a + nx + 1, a + nx))
    me.from_pydata(verts, [], faces)
    for p in me.polygons:
        p.use_smooth = True
    if disturb is not None:
        at = me.attributes.new("disturb", "FLOAT", "POINT")
        at.data.foreach_set("value", [disturb(v[0], v[1]) for v in verts])
    me.materials.append(M["regolith"])
    return link(bpy.data.objects.new("ground", me))


def axis(a0, a1, fine, coarse, near):
    """Grid lines from a0 to a1: `fine` apart inside any (b0, b1) range in `near`, `coarse` apart elsewhere."""
    xs, x = [], a0
    while x < a1:
        xs.append(x)
        x += fine if any(b0 <= x <= b1 for (b0, b1) in near) else coarse
    return xs + [a1]


def ground_grid(height, xs, ys, M, disturb=None, name="ground"):
    """Ground on an uneven grid (fine where the camera looks closely, coarse far off)."""
    me = bpy.data.meshes.new(name)
    verts = [(x, y, height(x, y)) for y in ys for x in xs]
    nx = len(xs)
    me.from_pydata(verts, [], [(j * nx + i, j * nx + i + 1, (j + 1) * nx + i + 1, (j + 1) * nx + i)
                               for j in range(len(ys) - 1) for i in range(nx - 1)])
    for p in me.polygons:
        p.use_smooth = True
    at = me.attributes.new("disturb", "FLOAT", "POINT")
    at.data.foreach_set("value", [disturb(v[0], v[1]) if disturb else 0.0 for v in verts])
    me.materials.append(M["regolith"])
    return link(bpy.data.objects.new(name, me))


def rocks(height, n, area, avoid, M, seed=3, max_size=0.35):
    """Scatter rocks: many small, few large, partly buried."""
    rnd = random.Random(seed)
    from mathutils import noise as mn
    shapes = []
    for k in range(7):
        bm = bmesh.new()
        bmesh.ops.create_icosphere(bm, subdivisions=3, radius=1.0)
        off = Vector((rnd.random() * 50, rnd.random() * 50, rnd.random() * 50))
        sq = (1.0 + rnd.random() * 0.5, 0.8 + rnd.random() * 0.4, 0.55 + rnd.random() * 0.3)
        for v in bm.verts:
            d = mn.fractal(v.co * 1.3 + off, 0.8, 2.0, 3) * 0.28 + mn.noise(v.co * 3.5 + off) * 0.06
            v.co = v.co * (1 + d)
            v.co.x *= sq[0]
            v.co.y *= sq[1]
            v.co.z *= sq[2]
        me = bpy.data.meshes.new(f"rockshape{k}")
        bm.to_mesh(me)
        bm.free()
        for p in me.polygons:
            p.use_smooth = True
        try:
            me.set_sharp_from_angle(angle=math.radians(55))
        except Exception:
            pass
        me.materials.append(M["rock"])
        shapes.append(me)
    (ax0, ax1, ay0, ay1) = area
    placed = 0
    tries = 0
    while placed < n and tries < n * 6:
        tries += 1
        x, y = ax0 + rnd.random() * (ax1 - ax0), ay0 + rnd.random() * (ay1 - ay0)
        if avoid(x, y):
            continue
        s = min(max_size, 0.018 * (1 - rnd.random()) ** -0.85)
        o = bpy.data.objects.new(f"rock{placed}", shapes[rnd.randrange(len(shapes))])
        o.location = (x, y, height(x, y) - s * 0.3)
        o.rotation_euler = (rnd.uniform(-.4, .4), rnd.uniform(-.4, .4), rnd.uniform(0, 6.3))
        o.scale = (s, s, s)
        link(o)
        placed += 1


# ---------------------------------------------------------------------------------------------------- scene
def world_black():
    w = bpy.data.worlds.new("space")
    try:
        w.use_nodes = True
    except Exception:
        pass
    bg = [n for n in w.node_tree.nodes if n.type == "BACKGROUND"]
    if bg:
        bg[0].inputs["Color"].default_value = (0, 0, 0, 1)
        bg[0].inputs["Strength"].default_value = 0.0
    bpy.context.scene.world = w


def sun(elev, azim, strength=6.0, name="sun", colour=(1.0, 0.98, 0.95), angle=0.53):
    ld = bpy.data.lights.new(name, "SUN")
    ld.energy = strength
    ld.angle = math.radians(angle)
    ld.color = colour
    o = link(bpy.data.objects.new(name, ld))
    e, a = math.radians(elev), math.radians(azim)
    d = Vector((math.cos(e) * math.cos(a), math.cos(e) * math.sin(a), math.sin(e)))
    o.rotation_mode = "QUATERNION"
    o.rotation_quaternion = Vector((0, 0, -1)).rotation_difference(-d)
    return o


def spot(name, loc, direction, energy, size_deg=110, blend=0.5, radius=0.1, colour=(1.0, 0.95, 0.88), parent=None):
    ld = bpy.data.lights.new(name, "SPOT")
    ld.energy = energy
    ld.spot_size = math.radians(size_deg)
    ld.spot_blend = blend
    ld.shadow_soft_size = radius
    ld.color = colour
    o = link(bpy.data.objects.new(name, ld), parent)
    o.location = loc
    o.rotation_mode = "QUATERNION"
    o.rotation_quaternion = Vector((0, 0, -1)).rotation_difference(Vector(direction).normalized())
    o["night"] = True
    return o


def camera(loc, target, lens=35.0, name="cam"):
    cd = bpy.data.cameras.new(name)
    cd.lens = lens
    cd.sensor_width = 36.0
    cd.clip_start = 0.05
    cd.clip_end = 3000
    c = link(bpy.data.objects.new(name, cd))
    c.location = loc
    c.rotation_mode = "QUATERNION"
    c.rotation_quaternion = (Vector(target) - Vector(loc)).to_track_quat("-Z", "Y")
    return c


def post(bloom=0.5):
    """A light photographic finish: bloom on bright lights and a touch of lens dispersion."""
    sc = bpy.context.scene
    try:
        t = bpy.data.node_groups.new("post", "CompositorNodeTree")
        t.interface.new_socket("Image", in_out="OUTPUT", socket_type="NodeSocketColor")
        rl = t.nodes.new("CompositorNodeRLayers")
        gl = t.nodes.new("CompositorNodeGlare")
        gl.inputs["Type"].default_value = "Bloom"
        gl.inputs["Threshold"].default_value = 1.2
        gl.inputs["Strength"].default_value = bloom
        gl.inputs["Size"].default_value = 0.6
        ld = t.nodes.new("CompositorNodeLensdist")
        ld.inputs["Dispersion"].default_value = 0.004
        out = t.nodes.new("NodeGroupOutput")
        t.links.new(rl.outputs["Image"], gl.inputs["Image"])
        t.links.new(gl.outputs[0], ld.inputs["Image"])
        t.links.new(ld.outputs["Image"], out.inputs[0])
        sc.compositing_node_group = t
        sc.render.compositor_device = "CPU"   # no GPU here
    except Exception as e:  # the finish is optional
        print("post-processing skipped:", e)


def render(path, cam, res=(1280, 800), samples=128, night=False, exposure=0.0):
    sc = bpy.context.scene
    sc.render.engine = "CYCLES"
    sc.cycles.device = "CPU"
    sc.cycles.samples = samples
    sc.cycles.use_denoising = True
    sc.cycles.max_bounces = 8
    sc.cycles.glossy_bounces = 4
    sc.cycles.transmission_bounces = 8
    sc.cycles.blur_glossy = 1.0
    sc.cycles.caustics_reflective = False
    sc.cycles.caustics_refractive = False
    sc.render.resolution_x, sc.render.resolution_y = res
    sc.render.resolution_percentage = 100
    sc.view_settings.view_transform = "AgX"
    try:
        sc.view_settings.look = "AgX - Medium High Contrast"
    except Exception:
        pass
    sc.view_settings.exposure = exposure
    for sock, day, nite in NIGHT:
        sock.default_value = nite if night else day
    for o in sc.objects:
        if o.type == "LIGHT":
            if o.get("night"):
                o.hide_render = not night
            elif o.get("day"):
                o.hide_render = night
            elif o.name == "sun":
                o.hide_render = night
            elif o.name == "earthshine":
                o.hide_render = not night
    sc.camera = cam
    sc.render.filepath = path
    bpy.ops.render.render(write_still=True)
