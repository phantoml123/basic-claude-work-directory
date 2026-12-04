"""The planet version's building kit: realistic sci-fi, in the spirit of heavy industrial surface settlements
(see docs/planet/14-art-direction.md). Units are metres and Blender's Z is up. Buildings are made at real scale,
with doors, stairs and railings that make sense, from three layers of detail:

1. big shapes: chamfered blocks, octagonal prisms, cylinders in ring frames, lattice masts;
2. middle detail: panel seams (in the materials), ribs, doors, stairs, railings, pipes, radiators;
3. fine detail: vents, lights, hazard stripes, painted ID codes, and dust settled on the lower panels.

Parts the game animates go under empties named as in kit.py (spin_*, roll_*, sun_*...).
"""
import math

import bpy
import bmesh
from mathutils import Vector, Matrix, Quaternion, noise

_mats = {}


def lin(hexc):
    h = hexc.lstrip("#")
    c = [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    return tuple(x / 12.92 if x <= 0.04045 else ((x + 0.055) / 1.055) ** 2.4 for x in c) + (1.0,)


def reset():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    _mats.clear()


# ---------------------------------------------------------------------------------------------------- materials
def _new(name):
    m = bpy.data.materials.new(name)
    try:
        m.use_nodes = True
    except Exception:
        pass
    nt = m.node_tree
    for n in list(nt.nodes):
        nt.nodes.remove(n)
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    nt.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])
    return m, nt, bsdf


def _seams(nt, scale, width=0.012):
    """A 3D grid of panel lines (Voronoi distance-to-edge with no randomness: cells are boxes)."""
    tc = nt.nodes.new("ShaderNodeTexCoord")
    mp = nt.nodes.new("ShaderNodeMapping")
    mp.inputs["Scale"].default_value = scale
    nt.links.new(tc.outputs["Object"], mp.inputs["Vector"])
    vo = nt.nodes.new("ShaderNodeTexVoronoi")
    vo.feature = "DISTANCE_TO_EDGE"
    vo.inputs["Randomness"].default_value = 0.0
    vo.inputs["Scale"].default_value = 1.0
    nt.links.new(mp.outputs["Vector"], vo.inputs["Vector"])
    mr = nt.nodes.new("ShaderNodeMapRange")
    mr.inputs["From Min"].default_value = 0.0
    mr.inputs["From Max"].default_value = width
    nt.links.new(vo.outputs["Distance"], mr.inputs["Value"])
    cellv = nt.nodes.new("ShaderNodeTexVoronoi")  # the same cells, for a per-panel colour
    cellv.inputs["Randomness"].default_value = 0.0
    nt.links.new(mp.outputs["Vector"], cellv.inputs["Vector"])
    return mr.outputs["Result"], cellv  # 0 in a seam, 1 on a panel


def _mix(nt, fac, a, b):
    mx = nt.nodes.new("ShaderNodeMix")
    mx.data_type = "RGBA"
    if isinstance(fac, (int, float)):
        mx.inputs["Factor"].default_value = fac
    else:
        nt.links.new(fac, mx.inputs["Factor"])
    for slot, v in (("A", a), ("B", b)):
        sock = [s for s in mx.inputs if s.identifier == f"{slot}_Color"][0]
        if isinstance(v, tuple):
            sock.default_value = v
        else:
            nt.links.new(v, sock)
    return [s for s in mx.outputs if s.identifier == "Result_Color"][0]


def _dust(nt, colour, ground=0.0, height=2.2):
    """How dusty a point is: 1 at the ground, fading to 0 by `height` metres up, mottled."""
    geo = nt.nodes.new("ShaderNodeNewGeometry")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    nt.links.new(geo.outputs["Position"], sep.inputs["Vector"])
    mr = nt.nodes.new("ShaderNodeMapRange")
    mr.inputs["From Min"].default_value = ground + height
    mr.inputs["From Max"].default_value = ground
    nt.links.new(sep.outputs["Z"], mr.inputs["Value"])
    nz = nt.nodes.new("ShaderNodeTexNoise")
    nz.inputs["Scale"].default_value = 1.3
    nt.links.new(geo.outputs["Position"], nz.inputs["Vector"])
    mul = nt.nodes.new("ShaderNodeMath")
    mul.operation = "MULTIPLY"
    nt.links.new(mr.outputs["Result"], mul.inputs[0])
    nt.links.new(nz.outputs["Fac"], mul.inputs[1])
    mul2 = nt.nodes.new("ShaderNodeMath")
    mul2.operation = "MULTIPLY"
    mul2.inputs[1].default_value = 1.4
    mul2.use_clamp = True
    nt.links.new(mul.outputs[0], mul2.inputs[0])
    return mul2.outputs[0]


def panel(name, colour, metal=0.1, rough=0.5, cell=(0.55, 0.55, 0.55), dust=True, ground=0.0, vary=0.06):
    """Hull panels: a colour with panel seams, slightly varied from panel to panel, and dust low down."""
    key = (name, ground)
    if key in _mats:
        return _mats[key]
    m, nt, b = _new(name)
    seam, vo = _seams(nt, cell)
    base = lin(colour)
    darker = tuple(max(0, c * (1 - vary * 2)) for c in base[:3]) + (1,)
    # per-panel shade (Voronoi colour of the cell drives a small variation)
    sep = nt.nodes.new("ShaderNodeSeparateColor")
    nt.links.new(vo.outputs["Color"], sep.inputs["Color"])
    col = _mix(nt, sep.outputs["Red"], base, darker)
    seam_col = _mix(nt, seam, (base[0] * .35, base[1] * .35, base[2] * .35, 1), col)
    if dust:
        col2 = _mix(nt, _dust(nt, None, ground), seam_col, lin("#77736d"))
    else:
        col2 = seam_col
    nt.links.new(col2, b.inputs["Base Color"])
    b.inputs["Metallic"].default_value = metal
    b.inputs["Roughness"].default_value = rough
    bump = nt.nodes.new("ShaderNodeBump")
    bump.inputs["Strength"].default_value = 0.6
    bump.inputs["Distance"].default_value = 0.02
    nt.links.new(seam, bump.inputs["Height"])
    nt.links.new(bump.outputs["Normal"], b.inputs["Normal"])
    _mats[key] = m
    return m


def plain(name, colour, metal=0.0, rough=0.5, emit=0.0, emit_colour=None):
    if name in _mats:
        return _mats[name]
    m, nt, b = _new(name)
    b.inputs["Base Color"].default_value = lin(colour)
    b.inputs["Metallic"].default_value = metal
    b.inputs["Roughness"].default_value = rough
    if emit:
        b.inputs["Emission Color"].default_value = lin(emit_colour or colour)
        b.inputs["Emission Strength"].default_value = emit
    _mats[name] = m
    return m


def hazard(name="hazard"):
    """Pale grey and black chevron stripes, at 45° in any direction."""
    if name in _mats:
        return _mats[name]
    m, nt, b = _new(name)
    tc = nt.nodes.new("ShaderNodeTexCoord")
    wave = nt.nodes.new("ShaderNodeTexWave")
    wave.wave_type = "BANDS"
    wave.bands_direction = "DIAGONAL"
    wave.inputs["Scale"].default_value = 1.6
    wave.inputs["Distortion"].default_value = 0.0
    nt.links.new(tc.outputs["Object"], wave.inputs["Vector"])
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.interpolation = "CONSTANT"
    ramp.color_ramp.elements[0].color = lin("#c9ccd0")
    ramp.color_ramp.elements[1].position = 0.5
    ramp.color_ramp.elements[1].color = lin("#151515")
    nt.links.new(wave.outputs["Fac"], ramp.inputs["Fac"])
    nt.links.new(ramp.outputs["Color"], b.inputs["Base Color"])
    b.inputs["Roughness"].default_value = 0.55
    _mats[name] = m
    return m


def cells(name="cells"):
    """Solar cells: deep blue with silver grid lines and a slight sheen."""
    if name in _mats:
        return _mats[name]
    m, nt, b = _new(name)
    seam, vo = _seams(nt, (0.9, 0.9, 0.9), width=0.02)
    col = _mix(nt, seam, lin("#9aa4b4"), lin("#0d1a3c"))
    nt.links.new(col, b.inputs["Base Color"])
    b.inputs["Metallic"].default_value = 0.5
    b.inputs["Roughness"].default_value = 0.18
    _mats[name] = m
    return m


def foil(name="foil"):
    """Gold insulation foil, crinkled."""
    if name in _mats:
        return _mats[name]
    m, nt, b = _new(name)
    b.inputs["Base Color"].default_value = lin("#d6a845")
    b.inputs["Metallic"].default_value = 1.0
    b.inputs["Roughness"].default_value = 0.28
    nz = nt.nodes.new("ShaderNodeTexNoise")
    nz.inputs["Scale"].default_value = 6.0
    nz.inputs["Detail"].default_value = 8.0
    bump = nt.nodes.new("ShaderNodeBump")
    bump.inputs["Strength"].default_value = 0.35
    nt.links.new(nz.outputs["Fac"], bump.inputs["Height"])
    nt.links.new(bump.outputs["Normal"], b.inputs["Normal"])
    _mats[name] = m
    return m


def sintered(name="sintered", ground=0.0):
    """Sintered regolith slabs and blast walls: grey blocks with seams and grit."""
    key = (name, ground)
    if key in _mats:
        return _mats[key]
    m, nt, b = _new(name)
    seam, vo = _seams(nt, (0.25, 0.25, 0.5), width=0.01)
    nz = nt.nodes.new("ShaderNodeTexNoise")
    nz.inputs["Scale"].default_value = 3.0
    nz.inputs["Detail"].default_value = 10.0
    base = _mix(nt, nz.outputs["Fac"], lin("#5f5c57"), lin("#7c7872"))
    col = _mix(nt, seam, lin("#3a3835"), base)
    nt.links.new(col, b.inputs["Base Color"])
    b.inputs["Roughness"].default_value = 0.92
    bump = nt.nodes.new("ShaderNodeBump")
    bump.inputs["Strength"].default_value = 0.5
    nt.links.new(nz.outputs["Fac"], bump.inputs["Height"])
    nt.links.new(bump.outputs["Normal"], b.inputs["Normal"])
    _mats[key] = m
    return m


def regolith(name="regolith"):
    if name in _mats:
        return _mats[name]
    m, nt, b = _new(name)
    nz = nt.nodes.new("ShaderNodeTexNoise")
    nz.inputs["Scale"].default_value = 0.05
    nz.inputs["Detail"].default_value = 12.0
    nz2 = nt.nodes.new("ShaderNodeTexNoise")
    nz2.inputs["Scale"].default_value = 3.0 if name == "regolith" else 1.2
    nz2.inputs["Detail"].default_value = 14.0
    nz2.inputs["Roughness"].default_value = 0.65
    dark, light = ("#5a5854", "#86827c") if name == "regolith" else ("#46443f", "#6d6a64")
    col = _mix(nt, nz.outputs["Fac"], lin(dark), lin(light))
    nt.links.new(col, b.inputs["Base Color"])
    b.inputs["Roughness"].default_value = 0.97
    bump = nt.nodes.new("ShaderNodeBump")
    bump.inputs["Strength"].default_value = 0.35 if name == "regolith" else 0.8
    nt.links.new(nz2.outputs["Fac"], bump.inputs["Height"])
    nt.links.new(bump.outputs["Normal"], b.inputs["Normal"])
    _mats[name] = m
    return m


def _math(nt, op, a, b=None, clamp=False):
    n = nt.nodes.new("ShaderNodeMath")
    n.operation = op
    n.use_clamp = clamp
    for i, v in enumerate((a, b)):
        if v is None:
            continue
        if isinstance(v, (int, float)):
            n.inputs[i].default_value = v
        else:
            nt.links.new(v, n.inputs[i])
    return n.outputs[0]


def _crater_layer(nt, pos, cell, density, seed):
    """Height (metres) of one size of crater: a Voronoi cell grid of `cell` metres, each cell holding a crater
    (with chance `density`) of random size, as a bowl with a raised rim."""
    mp = nt.nodes.new("ShaderNodeMapping")
    mp.inputs["Scale"].default_value = (1 / cell, 1 / cell, 0)
    mp.inputs["Location"].default_value = (seed * 13.1, seed * 7.7, 0)
    nt.links.new(pos, mp.inputs["Vector"])
    vo = nt.nodes.new("ShaderNodeTexVoronoi")
    vo.voronoi_dimensions = "2D"
    vo.inputs["Randomness"].default_value = 0.5
    nt.links.new(mp.outputs["Vector"], vo.inputs["Vector"])
    edge = nt.nodes.new("ShaderNodeTexVoronoi")   # distance to the cell's edge, to fade craters out before it
    edge.voronoi_dimensions = "2D"
    edge.feature = "DISTANCE_TO_EDGE"
    edge.inputs["Randomness"].default_value = 0.5
    nt.links.new(mp.outputs["Vector"], edge.inputs["Vector"])
    sep = nt.nodes.new("ShaderNodeSeparateColor")
    nt.links.new(vo.outputs["Color"], sep.inputs["Color"])
    r = _math(nt, "MULTIPLY_ADD", sep.outputs["Red"], 0.15)          # radius in cells: 0.08 .. 0.23
    r.node.inputs[2].default_value = 0.08
    present = _math(nt, "LESS_THAN", sep.outputs["Green"], density)
    t = _math(nt, "DIVIDE", vo.outputs["Distance"], r)
    t2 = _math(nt, "MULTIPLY", t, t)
    # a real crater's profile: a bowl below the ground rising to a low rim (0.15 of the depth) at its edge, then a
    # gentle outer slope fading back to the ground
    inside = _math(nt, "SUBTRACT", _math(nt, "MULTIPLY", t2, 1.15), 1.0)
    outside = _math(nt, "MULTIPLY", _math(nt, "EXPONENT", _math(nt, "MULTIPLY", _math(nt, "SUBTRACT", t, 1.0), -4.0)), 0.15)
    is_in = _math(nt, "LESS_THAN", t, 1.0)
    shape = _math(nt, "ADD", _math(nt, "MULTIPLY", inside, is_in), _math(nt, "MULTIPLY", outside, _math(nt, "SUBTRACT", 1.0, is_in)))
    rim = _math(nt, "EXPONENT", _math(nt, "MULTIPLY", _math(nt, "ABSOLUTE", _math(nt, "SUBTRACT", t, 1.0)), -6.0))
    depth = _math(nt, "MULTIPLY", r, cell * 0.4)                    # depth about a fifth of the diameter
    fade = nt.nodes.new("ShaderNodeMapRange")
    fade.interpolation_type = "SMOOTHSTEP"
    fade.inputs["From Min"].default_value = 0.0
    fade.inputs["From Max"].default_value = 0.14
    nt.links.new(edge.outputs["Distance"], fade.inputs["Value"])
    present = _math(nt, "MULTIPLY", present, fade.outputs["Result"])
    return _math(nt, "MULTIPLY", _math(nt, "MULTIPLY", shape, depth), present), _math(nt, "MULTIPLY", rim, present)


def lunar_ground(name="lunar_ground"):
    """Regolith whose small-scale shape is generated as it renders: craters inside craters down to a metre and a
    half, rolling ground, and pebbles, displaced for real and finer the closer they are to the camera (with
    the ground's adaptive subdivision). A "detail" attribute on the mesh turns it down on building sites."""
    if name in _mats:
        return _mats[name]
    m, nt, b = _new(name)
    m.displacement_method = "DISPLACEMENT"
    try:
        m.max_vertex_displacement = 2.0
    except Exception:
        pass
    out = [n for n in nt.nodes if n.bl_idname == "ShaderNodeOutputMaterial"][0]
    tc = nt.nodes.new("ShaderNodeTexCoord")
    pos = tc.outputs["Object"]
    h = None
    rims = None
    for k, (cell, dens) in enumerate(((70.0, .22), (22.0, .16), (6.0, .1), (1.8, .07))):
        hh, rr = _crater_layer(nt, pos, cell, dens, k + 1)
        h = hh if h is None else _math(nt, "ADD", h, hh)
        rims = rr if rims is None else _math(nt, "MAXIMUM", rims, rr)
    nz = nt.nodes.new("ShaderNodeTexNoise")
    nz.inputs["Scale"].default_value = 0.12
    nz.inputs["Detail"].default_value = 8.0
    nz.inputs["Roughness"].default_value = 0.55
    nt.links.new(pos, nz.inputs["Vector"])
    h = _math(nt, "ADD", h, _math(nt, "MULTIPLY", _math(nt, "SUBTRACT", nz.outputs["Fac"], .5), 0.5))
    # pebbles: little rounded bumps scattered on a half-metre grid
    mp = nt.nodes.new("ShaderNodeMapping")
    mp.inputs["Scale"].default_value = (1 / 0.55, 1 / 0.55, 0)
    nt.links.new(pos, mp.inputs["Vector"])
    pv = nt.nodes.new("ShaderNodeTexVoronoi")
    pv.voronoi_dimensions = "2D"
    nt.links.new(mp.outputs["Vector"], pv.inputs["Vector"])
    psep = nt.nodes.new("ShaderNodeSeparateColor")
    nt.links.new(pv.outputs["Color"], psep.inputs["Color"])
    bump = _math(nt, "MAXIMUM", _math(nt, "SUBTRACT", 1.0, _math(nt, "DIVIDE", pv.outputs["Distance"], 0.32)), 0.0)
    peb = _math(nt, "MULTIPLY", _math(nt, "MULTIPLY", bump, 0.05), _math(nt, "LESS_THAN", psep.outputs["Red"], 0.1))
    h = _math(nt, "ADD", h, peb)
    attr = nt.nodes.new("ShaderNodeAttribute")
    attr.attribute_type = "GEOMETRY"
    attr.attribute_name = "detail"
    h = _math(nt, "MULTIPLY", h, attr.outputs["Fac"])
    disp = nt.nodes.new("ShaderNodeDisplacement")
    disp.inputs["Midlevel"].default_value = 0.0
    disp.inputs["Scale"].default_value = 1.0
    nt.links.new(h, disp.inputs["Height"])
    nt.links.new(disp.outputs["Displacement"], out.inputs["Displacement"])
    # colour: grey regolith, mottled, fresh crater rims a little brighter
    nz2 = nt.nodes.new("ShaderNodeTexNoise")
    nz2.inputs["Scale"].default_value = 0.04
    nz2.inputs["Detail"].default_value = 10.0
    nt.links.new(pos, nz2.inputs["Vector"])
    col = _mix(nt, nz2.outputs["Fac"], lin("#55534f"), lin("#86827b"))
    col = _mix(nt, _math(nt, "MULTIPLY", rims, 0.12), col, lin("#9a968f"))
    nt.links.new(col, b.inputs["Base Color"])
    b.inputs["Roughness"].default_value = 0.97
    fine = nt.nodes.new("ShaderNodeTexNoise")
    fine.inputs["Scale"].default_value = 9.0
    fine.inputs["Detail"].default_value = 6.0
    nt.links.new(pos, fine.inputs["Vector"])
    bp = nt.nodes.new("ShaderNodeBump")
    bp.inputs["Strength"].default_value = 0.3
    nt.links.new(fine.outputs["Fac"], bp.inputs["Height"])
    nt.links.new(bp.outputs["Normal"], b.inputs["Normal"])
    _mats[name] = m
    return m


def hull(name, base="#3d4147", plate2="#575c63", rough=0.42, metal=0.55, cell=(0.42, 0.42, 0.42), ground=0.0):
    """Ship-style armour plating: dark metal plates in two tones with recessed seams, worn bright on the edges
    (Cycles' bevel normal against the true one), dirt in the recesses (ambient occlusion) and dust low down."""
    key = (name, ground)
    if key in _mats:
        return _mats[key]
    m, nt, b = _new(name)
    seam, cellv = _seams(nt, cell, width=0.014)
    sep = nt.nodes.new("ShaderNodeSeparateColor")
    nt.links.new(cellv.outputs["Color"], sep.inputs["Color"])
    tone = _math(nt, "GREATER_THAN", sep.outputs["Green"], 0.62)
    shade = _math(nt, "MULTIPLY_ADD", sep.outputs["Red"], 0.12)
    shade.node.inputs[2].default_value = 0.94
    col = _mix(nt, tone, lin(base), lin(plate2))
    col = _mix(nt, seam, lin("#15171a"), col)
    # edge wear: where the rounded (bevel) normal leaves the true normal, the paint is worn to bare metal
    bev = nt.nodes.new("ShaderNodeBevel")
    bev.inputs["Radius"].default_value = 0.06
    geo = nt.nodes.new("ShaderNodeNewGeometry")
    dot = nt.nodes.new("ShaderNodeVectorMath")
    dot.operation = "DOT_PRODUCT"
    nt.links.new(bev.outputs["Normal"], dot.inputs[0])
    nt.links.new(geo.outputs["Normal"], dot.inputs[1])
    wear = nt.nodes.new("ShaderNodeMapRange")
    wear.inputs["From Min"].default_value = 0.995
    wear.inputs["From Max"].default_value = 0.93
    nt.links.new(dot.outputs["Value"], wear.inputs["Value"])
    nz = nt.nodes.new("ShaderNodeTexNoise")
    nz.inputs["Scale"].default_value = 3.0
    wearn = _math(nt, "MULTIPLY", wear.outputs["Result"], nz.outputs["Fac"])
    wearc = _math(nt, "MULTIPLY", wearn, 1.6, clamp=True)
    col = _mix(nt, wearc, col, lin("#9aa0a6"))
    # dirt in the recesses
    ao = nt.nodes.new("ShaderNodeAmbientOcclusion")
    ao.inputs["Distance"].default_value = 0.8
    dirt = nt.nodes.new("ShaderNodeMapRange")
    dirt.inputs["From Min"].default_value = 0.35
    dirt.inputs["From Max"].default_value = 1.0
    dirt.inputs["To Min"].default_value = 0.55
    nt.links.new(ao.outputs["AO"], dirt.inputs["Value"])
    col = _mix(nt, dirt.outputs["Result"], lin("#1a1a1a"), col)
    col = _mix(nt, _dust(nt, None, ground, 1.6), col, lin("#77736d"))
    nt.links.new(col, b.inputs["Base Color"])
    b.inputs["Metallic"].default_value = metal
    rr = _math(nt, "MULTIPLY_ADD", wearc, -0.15)
    rr.node.inputs[2].default_value = rough
    nt.links.new(rr, b.inputs["Roughness"])
    bump = nt.nodes.new("ShaderNodeBump")
    bump.inputs["Strength"].default_value = 0.7
    bump.inputs["Distance"].default_value = 0.025
    nt.links.new(seam, bump.inputs["Height"])
    nt.links.new(bump.outputs["Normal"], b.inputs["Normal"])
    _mats[key] = m
    return m


def plate_paint(name, mid, light, rough=0.4, metal=0.3, ground=0.0):
    """Painted metal: a shade between `mid` and `light` (by a "tone" face attribute, if the mesh has one), paint
    worn to bare metal on the edges, faint grime streaks, dirt in the corners and dust low down. With mid == light
    it is a plain paint (tools/models/industrial.py)."""
    key = (name, ground)
    if key in _mats:
        return _mats[key]
    m, nt, b = _new(name)
    at = nt.nodes.new("ShaderNodeAttribute")
    at.attribute_type = "GEOMETRY"
    at.attribute_name = "tone"
    col = _mix(nt, at.outputs["Fac"], lin(mid), lin(light))
    # faint streaks of grime down the plates
    geo = nt.nodes.new("ShaderNodeNewGeometry")
    mp = nt.nodes.new("ShaderNodeMapping")
    mp.inputs["Scale"].default_value = (4.0, 4.0, 0.35)
    nt.links.new(geo.outputs["Position"], mp.inputs["Vector"])
    nz = nt.nodes.new("ShaderNodeTexNoise")
    nz.inputs["Scale"].default_value = 1.8
    nz.inputs["Detail"].default_value = 6.0
    nt.links.new(mp.outputs["Vector"], nz.inputs["Vector"])
    streak = nt.nodes.new("ShaderNodeMapRange")
    streak.inputs["From Min"].default_value = 0.45
    streak.inputs["From Max"].default_value = 0.75
    streak.inputs["To Max"].default_value = 0.22
    nt.links.new(nz.outputs["Fac"], streak.inputs["Value"])
    col = _mix(nt, streak.outputs["Result"], col, lin("#3a3c3f"))
    # edge wear: where the rounded (bevel) normal leaves the true normal, the paint is worn to bare metal
    bev = nt.nodes.new("ShaderNodeBevel")
    bev.inputs["Radius"].default_value = 0.03
    dot = nt.nodes.new("ShaderNodeVectorMath")
    dot.operation = "DOT_PRODUCT"
    nt.links.new(bev.outputs["Normal"], dot.inputs[0])
    nt.links.new(geo.outputs["Normal"], dot.inputs[1])
    wear = nt.nodes.new("ShaderNodeMapRange")
    wear.inputs["From Min"].default_value = 0.998
    wear.inputs["From Max"].default_value = 0.95
    nt.links.new(dot.outputs["Value"], wear.inputs["Value"])
    wn = nt.nodes.new("ShaderNodeTexNoise")
    wn.inputs["Scale"].default_value = 6.0
    wearc = _math(nt, "MULTIPLY", wear.outputs["Result"], wn.outputs["Fac"])
    wearc = _math(nt, "MULTIPLY", wearc, 1.5, clamp=True)
    col = _mix(nt, wearc, col, lin("#b8bcc0"))
    ao = nt.nodes.new("ShaderNodeAmbientOcclusion")
    ao.inputs["Distance"].default_value = 0.5
    dirt = nt.nodes.new("ShaderNodeMapRange")
    dirt.inputs["From Min"].default_value = 0.3
    dirt.inputs["From Max"].default_value = 1.0
    dirt.inputs["To Min"].default_value = 0.45
    nt.links.new(ao.outputs["AO"], dirt.inputs["Value"])
    col = _mix(nt, dirt.outputs["Result"], lin("#151618"), col)
    col = _mix(nt, _math(nt, "MULTIPLY", _dust(nt, None, ground, 1.4), 0.8), col, lin("#7a766f"))
    nt.links.new(col, b.inputs["Base Color"])
    mt = _math(nt, "MULTIPLY_ADD", wearc, 0.5)
    mt.node.inputs[2].default_value = metal
    nt.links.new(mt, b.inputs["Metallic"])
    rr = _math(nt, "MULTIPLY_ADD", streak.outputs["Result"], 0.6)
    rr.node.inputs[2].default_value = rough
    nt.links.new(rr, b.inputs["Roughness"])
    _mats[key] = m
    return m


def loft(name, sections, mat, loc=(0, 0, 0), rot=(0, 0, 0), parent=None, chamfer=0.12, cap=True):
    """A faceted hull through cross-sections [(z, [(x, y), ...]), ...] (each with the same number of corners),
    like a ship's armoured hull: flat plates meeting at sharp, slightly chamfered edges."""
    bm = bmesh.new()
    rings = []
    for z, pts in sections:
        rings.append([bm.verts.new((x, y, z)) for (x, y) in pts])
    n = len(rings[0])
    for a, b2 in zip(rings, rings[1:]):
        for i in range(n):
            j = (i + 1) % n
            bm.faces.new((a[i], a[j], b2[j], b2[i]))
    if cap:
        bm.faces.new(list(reversed(rings[0])))
        bm.faces.new(rings[-1])
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])
    if chamfer > 0:
        bmesh.ops.bevel(bm, geom=bm.edges[:], offset=chamfer, segments=1, affect="EDGES", profile=0.5, clamp_overlap=True)
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    return _obj(name, me, mat, loc, rot, parent)


def poly(n, r, rot=0.0, sx=1.0, sy=1.0, cut=0.0):
    """n corners on a circle of radius r (squashed by sx, sy); with cut > 0, every corner chamfered off (2n corners)."""
    pts = []
    for i in range(n):
        a = rot + i * 2 * math.pi / n
        if cut > 0:
            for d in (-cut, cut):
                pts.append((r * math.cos(a + d) * sx, r * math.sin(a + d) * sy))
        else:
            pts.append((r * math.cos(a) * sx, r * math.sin(a) * sy))
    return pts


def greebles(name, centre, normal, u, v, w, h, count, mats, seed=1, parent=None, tall=0.6):
    """Hard-surface detail scattered on a flat face: boxes, vents, pipes and little lights, all aligned to it."""
    import random
    r = random.Random(seed)
    c, nrm, uu, vv = Vector(centre), Vector(normal).normalized(), Vector(u).normalized(), Vector(v).normalized()
    rot = Matrix((uu, vv, nrm)).transposed().to_quaternion()
    for k in range(count):
        a, b2 = (r.random() - .5) * w * .9, (r.random() - .5) * h * .9
        p = c + uu * a + vv * b2
        kind = r.random()
        if kind < 0.6:
            sz = (0.3 + r.random() * 1.6, 0.3 + r.random() * 1.2, 0.1 + r.random() * tall)
            o = box(f"{name}_g{k}", sz, (0, 0, 0), mats["hull_d"] if r.random() < .6 else mats["hull_l"], chamfer=.04, parent=parent)
        elif kind < 0.8:
            o = cyl(f"{name}_g{k}", 0.12 + r.random() * .3, 0.3 + r.random() * 1.2, (0, 0, 0), mats["steel"], verts=10, parent=parent)
        elif kind < 0.93:
            o = box(f"{name}_g{k}", (1.2, .5, .08), (0, 0, 0), mats["dark"], chamfer=0, parent=parent)
        else:
            o = box(f"{name}_g{k}", (.25, .25, .1), (0, 0, 0), mats["light_c"] if r.random() < .4 else mats["light_w"], chamfer=0, parent=parent)
        o.rotation_mode = "QUATERNION"
        o.rotation_quaternion = rot @ Quaternion((0, 0, 1), r.choice((0, math.pi / 2)))
        o.location = p


def palette(ground=0.0):
    """The standard set: hull white, gunmetal, steel, dark, accents and lights."""
    return {
        "hull": panel("hull", "#d8d6d0", 0.05, 0.55, (0.5, 0.5, 0.42), ground=ground),
        "hull_alt": panel("hull_alt", "#b9bcbf", 0.1, 0.5, (0.42, 0.42, 0.6), ground=ground),
        "gunmetal": panel("gunmetal", "#4a4f56", 0.35, 0.45, (0.33, 0.33, 0.5), ground=ground, vary=0.1),
        "dark": plain("dark", "#26292e", 0.3, 0.55),
        "under": plain("under", "#1d1f22", 0.55, 0.5),
        "steel": plain("steel", "#8d939a", 0.85, 0.35),
        "rubber": plain("rubber", "#1c1d20", 0.0, 0.8),
        "hazard": hazard(),
        "foil": foil(),
        "cells": cells(),
        "slab": sintered(ground=ground),
        "glass": plain("glass", "#0e1419", 0.2, 0.08, emit=1.3, emit_colour="#cfe2ff"),
        "screen": plain("screen", "#0f1d24", 0.0, 0.2, emit=3.0, emit_colour="#9fd8ff"),
        "light_w": plain("light_w", "#ffffff", 0, 0.3, emit=12.0, emit_colour="#f2f6ff"),
        "light_c": plain("light_c", "#9fdcff", 0, 0.3, emit=9.0),
        "light_r": plain("light_r", "#ff3b2f", 0, 0.3, emit=10.0),
        "light_g": plain("light_g", "#38ff7a", 0, 0.3, emit=10.0),
        "paint": plain("paint", "#2b2e33", 0.0, 0.6),
        # armour plates: a light grey and a dark grey scheme (each plate its own shade)
        "hull_l": plate_paint("hull_l", "#868b91", "#979ca1", ground=ground),
        "hull_d": plate_paint("hull_d", "#44484e", "#4f545a", rough=0.45, metal=0.35, ground=ground),
        "slit": plain("slit", "#0e1419", 0.0, 0.2, emit=5.0, emit_colour="#dcebff"),
        "thrust": plain("thrust", "#8fd0ff", 0, 0.2, emit=16.0),
        "decal": plain("decal", "#d9dcdf", 0.0, 0.55),
    }


# ---------------------------------------------------------------------------------------------------- shapes
def _obj(name, mesh, mat, loc=(0, 0, 0), rot=(0, 0, 0), parent=None):
    o = bpy.data.objects.new(name, mesh)
    bpy.context.scene.collection.objects.link(o)
    o.location = loc
    o.rotation_euler = rot
    if mat is not None:
        o.data.materials.append(mat)
    if parent is not None:
        o.parent = parent
    return o


def box(name, size, loc, mat, chamfer=0.06, rot=(0, 0, 0), parent=None, base=True):
    """A box of exact size (x, y, z) in metres. With base=True, loc is the centre of its bottom face."""
    bm = bmesh.new()
    bmesh.ops.create_cube(bm, size=1.0)
    bmesh.ops.scale(bm, vec=Vector(size), verts=bm.verts)
    if base:
        bmesh.ops.translate(bm, vec=Vector((0, 0, size[2] / 2)), verts=bm.verts)
    if chamfer > 0:
        bmesh.ops.bevel(bm, geom=bm.edges[:], offset=min(chamfer, min(size) * 0.3), segments=1, affect="EDGES",
                        profile=0.5)
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    return _obj(name, me, mat, loc, rot, parent)


def prism(name, sides, r_bottom, r_top, height, loc, mat, rot=(0, 0, 0), parent=None, cap=True, phase=None):
    """A prism or frustum with `sides` flat sides (an octagon by default), base at loc."""
    bm = bmesh.new()
    ph = math.pi / sides if phase is None else phase
    bot = [bm.verts.new((r_bottom * math.cos(ph + i * 2 * math.pi / sides), r_bottom * math.sin(ph + i * 2 * math.pi / sides), 0)) for i in range(sides)]
    top = [bm.verts.new((r_top * math.cos(ph + i * 2 * math.pi / sides), r_top * math.sin(ph + i * 2 * math.pi / sides), height)) for i in range(sides)]
    for i in range(sides):
        j = (i + 1) % sides
        bm.faces.new((bot[i], bot[j], top[j], top[i]))
    if cap:
        bm.faces.new(list(reversed(bot)))
        bm.faces.new(top)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    return _obj(name, me, mat, loc, rot, parent)


def cyl(name, r, length, loc, mat, axis="Z", verts=32, parent=None, r2=None):
    """A cylinder (or cone with r2) of length along axis, centred at loc."""
    bm = bmesh.new()
    bmesh.ops.create_cone(bm, cap_ends=True, segments=verts, radius1=r, radius2=r if r2 is None else r2, depth=length)
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    rot = {"Z": (0, 0, 0), "X": (0, math.pi / 2, 0), "Y": (math.pi / 2, 0, 0)}[axis]
    o = _obj(name, me, mat, loc, rot, parent)
    for p in o.data.polygons:
        p.use_smooth = True
    return o


def ring(name, r, thickness, loc, mat, axis="Z", parent=None, segs=32):
    bpy.ops.mesh.primitive_torus_add(major_radius=r, minor_radius=thickness, major_segments=segs, minor_segments=6)
    t = bpy.context.active_object
    t.name = name
    t.location = loc
    t.rotation_euler = {"Z": (0, 0, 0), "X": (0, math.pi / 2, 0), "Y": (math.pi / 2, 0, 0)}[axis]
    t.data.materials.append(mat)
    if parent is not None:
        t.parent = parent
    for p in t.data.polygons:
        p.use_smooth = True
    return t


def sphere(name, r, loc, mat, parent=None, segs=24, half=False):
    bpy.ops.mesh.primitive_uv_sphere_add(radius=r, segments=segs, ring_count=segs // 2, location=loc)
    o = bpy.context.active_object
    o.name = name
    if half:
        bm = bmesh.new()
        bm.from_mesh(o.data)
        bmesh.ops.delete(bm, geom=[v for v in bm.verts if v.co.z < -1e-4], context="VERTS")
        bm.to_mesh(o.data)
        bm.free()
    o.data.materials.append(mat)
    for p in o.data.polygons:
        p.use_smooth = True
    if parent is not None:
        o.parent = parent
    return o


def beam(name, p0, p1, w, mat, parent=None, round_=True):
    """A strut from p0 to p1 (a thin cylinder, or a square bar)."""
    p0, p1 = Vector(p0), Vector(p1)
    d = p1 - p0
    L = d.length
    if round_:
        o = cyl(name, w / 2, L, (0, 0, 0), mat, verts=8, parent=parent)
    else:
        o = box(name, (w, w, L), (0, 0, 0), mat, chamfer=0, parent=parent, base=False)
    o.rotation_mode = "QUATERNION"
    o.rotation_quaternion = Vector((0, 0, 1)).rotation_difference(d.normalized())
    o.location = (p0 + p1) / 2
    return o


def lattice(name, base, height, width, mat, bay=3.0, chord=0.22, brace=0.1, parent=None, taper=1.0):
    """A square lattice mast: four chords, rings every `bay` metres and X braces on each face."""
    bx, by, bz = base
    out = []
    n = max(1, round(height / bay))
    def corner(i, z):
        s = width / 2 * (1 - (1 - taper) * z / height)
        return Vector((bx + s * (1 if i in (0, 3) else -1), by + s * (1 if i in (0, 1) else -1), bz + z))
    for i in range(4):
        out.append(beam(f"{name}_c{i}", corner(i, 0), corner(i, height), chord, mat, parent))
    for k in range(n + 1):
        z = k * height / n
        for i in range(4):
            out.append(beam(f"{name}_r{k}{i}", corner(i, z), corner((i + 1) % 4, z), brace, mat, parent))
    for k in range(n):
        z0, z1 = k * height / n, (k + 1) * height / n
        for i in range(4):
            j = (i + 1) % 4
            out.append(beam(f"{name}_x{k}{i}", corner(i, z0), corner(j, z1), brace * 0.8, mat, parent))
    return out


def truss_beam(name, p0, p1, width, mat, bays=None, chord=0.2, brace=0.09, parent=None):
    """A horizontal-ish box truss between two points (a crane boom, a conveyor gallery)."""
    p0, p1 = Vector(p0), Vector(p1)
    d = (p1 - p0)
    L = d.length
    u = d.normalized()
    side = u.cross(Vector((0, 0, 1)))
    if side.length < 1e-6:
        side = Vector((1, 0, 0))
    side.normalize()
    up = side.cross(u).normalized()
    n = bays or max(2, round(L / (width * 1.2)))
    h = width / 2
    offs = [side * h + up * h, -side * h + up * h, -side * h - up * h, side * h - up * h]
    for i, o in enumerate(offs):
        beam(f"{name}_c{i}", p0 + o, p1 + o, chord, mat, parent)
    for k in range(n + 1):
        c = p0 + d * (k / n)
        for i in range(4):
            beam(f"{name}_r{k}{i}", c + offs[i], c + offs[(i + 1) % 4], brace, mat, parent)
    for k in range(n):
        c0, c1 = p0 + d * (k / n), p0 + d * ((k + 1) / n)
        for i in range(4):
            beam(f"{name}_x{k}{i}", c0 + offs[i], c1 + offs[(i + 1) % 4], brace * 0.8, mat, parent)


def stairs(name, base, rise, run, width, mat, steel, heading=0.0, parent=None):
    """A steel stair with treads and two railings, climbing `rise` over `run` metres."""
    n = max(3, round(rise / 0.2))
    rot = Matrix.Rotation(heading, 4, "Z")
    b = Vector(base)
    for k in range(n):
        p = b + rot @ Vector((run * (k + .5) / n, 0, rise * (k + 1) / n - 0.03))
        box(f"{name}_t{k}", (run / n + .02, width, .05), p, steel, chamfer=0, rot=(0, 0, heading), parent=parent)
    for s in (-1, 1):
        a = b + rot @ Vector((0, s * width / 2, 1.0))
        c = b + rot @ Vector((run, s * width / 2, rise + 1.0))
        beam(f"{name}_h{s}", a, c, .05, steel, parent)
        for k in range(0, n + 1, 3):
            q = b + rot @ Vector((run * k / n, s * width / 2, rise * k / n))
            beam(f"{name}_p{s}{k}", q, q + Vector((0, 0, 1.0)), .04, steel, parent)


def railing(name, pts, mat, height=1.05, post_gap=1.5, parent=None):
    pts = [Vector(p) for p in pts]
    for i in range(len(pts) - 1):
        a, b = pts[i], pts[i + 1]
        beam(f"{name}_top{i}", a + Vector((0, 0, height)), b + Vector((0, 0, height)), .05, mat, parent)
        beam(f"{name}_mid{i}", a + Vector((0, 0, height / 2)), b + Vector((0, 0, height / 2)), .035, mat, parent)
        n = max(1, round((b - a).length / post_gap))
        for k in range(n + 1):
            q = a + (b - a) * (k / n)
            beam(f"{name}_post{i}_{k}", q, q + Vector((0, 0, height)), .045, mat, parent)


def pipe(name, pts, r, mat, parent=None):
    cu = bpy.data.curves.new(name, "CURVE")
    cu.dimensions = "3D"
    cu.bevel_depth = r
    cu.bevel_resolution = 3
    sp = cu.splines.new("POLY")
    sp.points.add(len(pts) - 1)
    for i, p in enumerate(pts):
        sp.points[i].co = (*p, 1)
    o = bpy.data.objects.new(name, cu)
    bpy.context.scene.collection.objects.link(o)
    o.data.materials.append(mat)
    if parent is not None:
        o.parent = parent
    return o


def label(text, loc, rot, size, mat, parent=None, extrude=0.01):
    cu = bpy.data.curves.new(f"txt_{text}", "FONT")
    cu.body = text
    cu.size = size
    cu.extrude = extrude
    cu.align_x = "CENTER"
    o = bpy.data.objects.new(f"txt_{text}", cu)
    bpy.context.scene.collection.objects.link(o)
    o.location = loc
    o.rotation_euler = rot
    o.data.materials.append(mat)
    if parent is not None:
        o.parent = parent
    return o


def door(name, loc, heading, mat_frame, mat_door, light, width=2.0, height=2.4, parent=None):
    """A personnel airlock door: a recessed door in a frame with a light above."""
    rot = (0, 0, heading)
    box(f"{name}_frame", (0.5, width + .5, height + .4), loc, mat_frame, chamfer=.05, rot=rot, parent=parent)
    v = Matrix.Rotation(heading, 4, "Z") @ Vector((0.2, 0, 0))
    box(f"{name}_door", (0.2, width, height), (loc[0] + v.x, loc[1] + v.y, loc[2] + .1), mat_door, chamfer=.02, rot=rot, parent=parent)
    box(f"{name}_lamp", (0.15, .6, .12), (loc[0] + v.x * 1.4, loc[1] + v.y * 1.4, loc[2] + height + .5), light, chamfer=0, rot=rot, parent=parent)


def vents(name, loc, heading, n, mat, parent=None):
    rot = Matrix.Rotation(heading, 4, "Z")
    for k in range(n):
        p = Vector(loc) + rot @ Vector((0, 0, k * .18))
        box(f"{name}_{k}", (.12, 1.2, .06), p, mat, chamfer=0, rot=(0, 0, heading), parent=parent)


def floodlight(name, loc, target, energy=60000, colour=(1, .98, .95), spot=1.2, parent=None, mats=None, pole_from=0.0):
    """A light mast's lamp head (with a real spot light for night renders), on a pole from height pole_from
    (None: no pole, for a lamp fixed to something)."""
    ld = bpy.data.lights.new(name, "SPOT")
    ld.energy = energy
    ld.color = colour
    ld.spot_size = spot
    ld.spot_blend = 0.4
    ld.shadow_soft_size = 0.2
    lo = bpy.data.objects.new(name, ld)
    bpy.context.scene.collection.objects.link(lo)
    lo.location = loc
    d = Vector(target) - Vector(loc)
    lo.rotation_mode = "QUATERNION"
    lo.rotation_quaternion = Vector((0, 0, -1)).rotation_difference(d.normalized())
    lo["night"] = True
    if mats:
        if pole_from is not None and parent is None and loc[2] - pole_from > 0.6:
            beam(f"{name}_pole", (loc[0], loc[1], pole_from), (loc[0], loc[1], loc[2] - .1), .2, mats["steel"])
        box(f"{name}_head", (.8, .5, .35), (loc[0], loc[1], loc[2] - .1), mats["dark"], chamfer=.04, parent=parent)
        box(f"{name}_lens", (.7, .45, .05), (loc[0], loc[1], loc[2] - .14), mats["light_w"], chamfer=0, parent=parent)
    return lo


def point_light(name, loc, energy, colour):
    ld = bpy.data.lights.new(name, "POINT")
    ld.energy = energy
    ld.color = colour
    ld.shadow_soft_size = .3
    lo = bpy.data.objects.new(name, ld)
    bpy.context.scene.collection.objects.link(lo)
    lo.location = loc
    lo["night"] = True
    return lo


# ---------------------------------------------------------------------------------------------------- ground
def _in_flats(x, y, flats, pad=6.0):
    return any(abs(x - cx) < hx + pad and abs(y - cy) < hy + pad for (cx, cy, hx, hy, _z, _e) in flats)


def crater_field(seed, size, n, flats, pits=()):
    """Random craters (x, y, radius, depth), many small and few big, kept off the building sites."""
    import random
    r = random.Random(seed)
    out = []
    while len(out) < n:
        rad = 2.5 * (1 / max(0.02, r.random())) ** 0.55
        rad = min(rad, 45)
        x, y = (r.random() - .5) * size * .95, (r.random() - .5) * size * .95
        if _in_flats(x, y, flats, pad=rad * 1.6) or any(math.hypot(x - c[0], y - c[1]) < c[2] + rad * 1.5 for c in pits):
            continue
        out.append((x, y, rad, rad * (0.16 + 0.06 * r.random())))
    return out


def terrain(size=600.0, res=300, seed=3, flats=(), pits=(), heaps=(), craters=(), amp=1.6, field=40, adaptive=True):
    """A patch of lunar ground: gentle rolling noise, a field of craters, and levelled areas (cut and fill with a
    soft edge) where buildings stand, terraced pits and heaps. flats: (cx, cy, half_x, half_y, z, edge)."""
    craters = list(craters) + crater_field(seed, size, field, flats, pits)
    bpy.ops.mesh.primitive_grid_add(x_subdivisions=res, y_subdivisions=res, size=size)
    g = bpy.context.active_object
    g.name = "ground"
    off = Vector((seed * 17.3, seed * 5.1, 0))
    for v in g.data.vertices:
        x, y = v.co.x, v.co.y
        z = amp * noise.fractal(Vector((x / 160, y / 160, 0)) + off, 0.5, 2.0, 5) + 0.18 * noise.noise(Vector((x / 7, y / 7, 1.3))) \
            + 0.06 * noise.noise(Vector((x / 2.2, y / 2.2, 4.1)))
        for (cx, cy, r, d) in craters:
            q = math.hypot(x - cx, y - cy) / r
            if q < 1.0:
                z += d * (q * q - 1)
            elif q < 1.6:
                z += d * 0.25 * math.exp(-((q - 1.0) / 0.18) ** 2) + d * .05 * (1.6 - q)
        for (cx, cy, hx, hy, fz, edge) in flats:
            dx = max(0.0, abs(x - cx) - hx)
            dy = max(0.0, abs(y - cy) - hy)
            dd = math.hypot(dx, dy)
            w = 1.0 if dd <= 0 else max(0.0, 1 - dd / edge)
            w = w * w * (3 - 2 * w)
            z = z * (1 - w) + fz * w
        for (cx, cy, r0, depth, steps) in pits:
            q = math.hypot(x - cx, y - cy)
            if q < r0:
                k = min(steps, int((r0 - q) / (r0 / (steps + .5))))
                z = min(z, -depth * k / steps + (0.0 if k else z))
        for (cx, cy, r, h) in heaps:
            q = math.hypot(x - cx, y - cy) / r
            if q < 1:
                z += h * (1 - q) ** 1.3
        v.co.z = z
    for p in g.data.polygons:
        p.use_smooth = True
    # how much generated detail each point gets: none on the levelled building sites, a little in pits
    att = g.data.attributes.new("detail", "FLOAT", "POINT")
    for i, v in enumerate(g.data.vertices):
        x, y = v.co.x, v.co.y
        d = 1.0
        for (cx, cy, hx, hy, _fz, edge) in flats:
            dx = max(0.0, abs(x - cx) - hx)
            dy = max(0.0, abs(y - cy) - hy)
            dd = math.hypot(dx, dy)
            d = min(d, min(1.0, dd / max(edge, 1e-3)))
        for (cx, cy, r0, _depth, _steps) in pits:
            if math.hypot(x - cx, y - cy) < r0 + 2:
                d = min(d, 0.25)
        att.data[i].value = d
    if adaptive:
        g.data.materials.append(lunar_ground())
        mod = g.modifiers.new("detail", "SUBSURF")
        mod.subdivision_type = "SIMPLE"
        mod.use_adaptive_subdivision = True
        mod.adaptive_space = "PIXEL"
        mod.adaptive_pixel_size = 1.0
        sc = bpy.context.scene
        sc.cycles.dicing_rate = 1.0
        sc.cycles.max_subdivisions = 12
        sc.cycles.offscreen_dicing_scale = 8.0
    else:
        g.data.materials.append(regolith())
    g["craters"] = [list(c) for c in craters]
    return g


def rocks(ground, n=260, seed=1, flats=(), size=600.0):
    """Boulders scattered over the ground, thickest round crater rims, half buried, none on building sites."""
    import random
    r = random.Random(seed)
    bases = []
    for k in range(5):
        bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=2, radius=1.0)
        o = bpy.context.active_object
        for v in o.data.vertices:
            v.co *= 0.75 + 0.5 * noise.noise(v.co * 1.7 + Vector((k * 3.1, k, 0)))
        o.data.materials.append(regolith("rock"))
        bases.append(o.data)
        bpy.data.objects.remove(o)
    craters = ground.get("craters", [])
    placed = 0
    mesh = ground.data
    res = int(round(math.sqrt(len(mesh.vertices)))) - 1
    def h(x, y):
        i = min(res, max(0, int(round((x / size + .5) * res))))
        j = min(res, max(0, int(round((y / size + .5) * res))))
        return mesh.vertices[j * (res + 1) + i].co.z
    while placed < n:
        if craters and r.random() < .6:
            c = craters[r.randrange(len(craters))]
            a = r.random() * 6.283
            d = c[2] * (1.0 + .5 * r.random())
            x, y = c[0] + d * math.cos(a), c[1] + d * math.sin(a)
        else:
            x, y = (r.random() - .5) * size * .9, (r.random() - .5) * size * .9
        if _in_flats(x, y, flats, pad=3.0):
            continue
        s_ = 0.3 + 2.4 * r.random() ** 3 + (3.0 if r.random() < .03 else 0)
        o = bpy.data.objects.new(f"rock{placed}", bases[r.randrange(len(bases))])
        bpy.context.scene.collection.objects.link(o)
        o.location = (x, y, h(x, y) - s_ * .35)
        o.scale = (s_ * (0.8 + .5 * r.random()), s_ * (0.8 + .5 * r.random()), s_ * (0.5 + .3 * r.random()))
        o.rotation_euler = (r.random(), r.random(), r.random() * 6.28)
        placed += 1


def height_at(x, y, seed=3, amp=3.0):
    off = Vector((seed * 17.3, seed * 5.1, 0))
    return amp * noise.fractal(Vector((x / 160, y / 160, 0)) + off, 0.5, 2.0, 5)


# ---------------------------------------------------------------------------------------------------- rendering
def stars_world(strength=1.0):
    w = bpy.data.worlds.new("space")
    try:
        w.use_nodes = True
    except Exception:
        pass
    nt = w.node_tree
    for n in list(nt.nodes):
        nt.nodes.remove(n)
    out = nt.nodes.new("ShaderNodeOutputWorld")
    bg = nt.nodes.new("ShaderNodeBackground")
    tc = nt.nodes.new("ShaderNodeTexCoord")
    vo = nt.nodes.new("ShaderNodeTexVoronoi")
    vo.inputs["Scale"].default_value = 260
    nt.links.new(tc.outputs["Generated"], vo.inputs["Vector"])
    mr = nt.nodes.new("ShaderNodeMapRange")
    mr.inputs["From Min"].default_value = 0.035
    mr.inputs["From Max"].default_value = 0.0
    mr.inputs["To Max"].default_value = 6.0
    nt.links.new(vo.outputs["Distance"], mr.inputs["Value"])
    lp = nt.nodes.new("ShaderNodeLightPath")
    mul = nt.nodes.new("ShaderNodeMath")
    mul.operation = "MULTIPLY"
    nt.links.new(mr.outputs["Result"], mul.inputs[0])
    nt.links.new(lp.outputs["Is Camera Ray"], mul.inputs[1])
    add = nt.nodes.new("ShaderNodeMath")
    add.operation = "ADD"
    add.inputs[1].default_value = 0.0015 * strength
    nt.links.new(mul.outputs[0], add.inputs[0])
    nt.links.new(add.outputs[0], bg.inputs["Strength"])
    bg.inputs["Color"].default_value = (0.85, 0.9, 1.0, 1)
    nt.links.new(bg.outputs["Background"], out.inputs["Surface"])
    bpy.context.scene.world = w


def sun(elev_deg, azim_deg, strength=5.0, colour=(1.0, 0.97, 0.92)):
    ld = bpy.data.lights.new("sun", "SUN")
    ld.energy = strength
    ld.angle = math.radians(0.53)
    ld.color = colour
    o = bpy.data.objects.new("sun", ld)
    bpy.context.scene.collection.objects.link(o)
    e, a = math.radians(elev_deg), math.radians(azim_deg)
    d = Vector((math.cos(e) * math.cos(a), math.cos(e) * math.sin(a), math.sin(e)))
    o.rotation_mode = "QUATERNION"
    o.rotation_quaternion = Vector((0, 0, -1)).rotation_difference(-d)
    return o


def camera(loc, target, lens=35):
    cd = bpy.data.cameras.new("cam")
    cd.lens = lens
    cd.clip_start = 0.5
    cd.clip_end = 5000
    c = bpy.data.objects.new("cam", cd)
    bpy.context.scene.collection.objects.link(c)
    c.location = loc
    d = Vector(target) - Vector(loc)
    c.rotation_mode = "QUATERNION"
    c.rotation_quaternion = d.to_track_quat("-Z", "Y")
    bpy.context.scene.camera = c
    return c


def render(path, res=(1280, 800), samples=64, night=False, exposure=0.0):
    sc = bpy.context.scene
    sc.render.engine = "CYCLES"
    sc.cycles.device = "CPU"
    sc.cycles.samples = samples
    sc.cycles.use_denoising = True
    sc.render.resolution_x, sc.render.resolution_y = res
    sc.render.resolution_percentage = 100
    sc.view_settings.view_transform = "AgX"
    try:
        sc.view_settings.look = "AgX - Medium High Contrast"
    except Exception:
        pass
    sc.view_settings.exposure = exposure
    for o in sc.objects:
        if o.type == "LIGHT":
            if o.get("night"):
                o.hide_render = not night
            elif o.name == "sun":
                o.hide_render = night
            elif o.name == "earthshine":
                o.hide_render = not night
    sc.render.filepath = path
    bpy.ops.render.render(write_still=True)
