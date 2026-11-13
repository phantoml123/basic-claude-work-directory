"""Parametric spring-loaded pen holder for a Creality K1C toolhead.
Generates pen_holder_body.stl and pen_holder_cap.stl (both print upright, no supports).
All dimensions in mm. Edit the PARAMETERS block, then: python3 make_pen_mount.py
Requires: pip install numpy trimesh manifold3d
"""
import numpy as np, trimesh
from trimesh.creation import cylinder, box, revolve

# ---------------- PARAMETERS ----------------
# Toolhead numbers below come from Creality's K1 assembly STEP (Alpha v0.01), nozzle-relative:
#   X right, Y back, Z up, origin = nozzle axis at nozzle-tip height.
SIDE           = +1      # +1 = mount on printer's right side, -1 = left (mirror)
wall_x         = 24.0    # flat outer face of the toolhead cover side wall (|x|)
screw_y, screw_z = -2.2, 35.6   # stock M3 side screw (axis along X) holding the cover: swap the M3x4 for an M3x10
gap            = 0.5     # clearance between wall and holder plate
plate_t        = 6.0
plate_y0, plate_y1 = -49.0, 1.5   # plate extent along Y (cover wall spans y -51..+4)
plate_z0, plate_z1 = 19.3, 42.3   # stays below belts/X rod (they start at z=46)
boss_d, boss_h = 6.0, 0.55  # washer-like pad pressing the cover wall around the screw hole (stock screw head does this)
pen_x, pen_y   = 36.0, -31.35     # pen axis relative to nozzle: 36 mm sideways, 31 mm toward the front
tip_below_nozzle = 7.0   # pen tip hangs this far below nozzle tip at rest
# pen / spring (measure yours)
pen_len        = 148.0
tip_protrusion = 8.0
pen_bore_d     = 8.7
seat_hole_d    = 4.4
spring_free    = 28.0
spring_preload = 3.0
spring_od      = 6.5
cap_plug_len   = 14.0
cap_boss_d     = 4.4
pin_d          = 2.0
wall           = 2.4
head_d, head_depth = 6.2, 3.5   # M3 cap head counterbore on outer face
# --------------------------------------------
R   = pen_bore_d/2 + wall
T   = pen_len - tip_protrusion + (spring_free - spring_preload) + cap_plug_len
body_z0 = -tip_below_nozzle + tip_protrusion      # body bottom z (nozzle frame) = +1.0
cx, cy = SIDE*pen_x, pen_y

def cyl(r, z0, z1, x=0, y=0, sections=96):
    c = cylinder(radius=r, height=z1-z0, sections=sections); c.apply_translation([x, y, (z0+z1)/2]); return c
def xcyl(r, x0, x1, y, z):
    c = cylinder(radius=r, height=abs(x1-x0), sections=48)
    c.apply_transform(trimesh.transformations.rotation_matrix(np.pi/2, [0,1,0])); c.apply_translation([(x0+x1)/2, y, z]); return c
def bx(x0,x1,y0,y1,z0,z1):
    b = box(extents=[abs(x1-x0), y1-y0, z1-z0]); b.apply_translation([(x0+x1)/2,(y0+y1)/2,(z0+z1)/2]); return b
union = lambda L: trimesh.boolean.union(L, engine="manifold")
diff  = lambda a,*b: trimesh.boolean.difference([a,*b], engine="manifold")

xi = SIDE*(wall_x+gap); xo = SIDE*(wall_x+gap+plate_t)       # plate inner / outer face x
solid = union([
    cyl(R, body_z0, body_z0+T, cx, cy),                                           # pen sleeve
    bx(xi, xo, plate_y0, plate_y1, plate_z0, plate_z1),                            # plate on cover wall
    bx(xi, cx, cy-R*0.55, cy+R*0.55, body_z0, plate_z1),                           # spine: plate -> sleeve, down to sleeve base
    xcyl(boss_d/2, xi, xi-SIDE*boss_h, screw_y, screw_z),                          # boss into stock screw recess
])
rb, rs = pen_bore_d/2, seat_hole_d/2
cone_h = rb - rs
prof = [(0,-1),(rs,-1),(rs,0.6),(rb,0.6+cone_h),(rb,T+1),(0,T+1)]
bore = revolve(np.array(prof), sections=96); bore.apply_translation([cx, cy, body_z0])
cuts = [bore, xcyl(pin_d/2+0.1, cx-2*R, cx+2*R, cy, body_z0+T-7),
        xcyl(1.7, xi-SIDE*(boss_h+1), xo+SIDE*1, screw_y, screw_z),                # M3 clearance through plate+boss
        xcyl(head_d/2, xo-SIDE*head_depth, xo+SIDE*1, screw_y, screw_z)]           # screw-head counterbore
body = diff(solid, *cuts)
body.apply_translation([0,0,-body_z0])      # print frame: sleeve bottom at z=0
body.export("pen_holder_body.stl")

# ---------------- cap (printed flange-down) ----------------
fl = 4.0
cap = union([
    cyl(R, 0, fl, 0, 0),                                        # flange sits on top of tube
    cyl(rb-0.25, fl, fl+cap_plug_len, 0, 0),                    # plug slides into bore
    cyl(cap_boss_d/2, fl+cap_plug_len, fl+cap_plug_len+4, 0, 0) # spring centring boss
])
cap = diff(cap, xcyl(pin_d/2+0.1, -2*R, 2*R, 0, fl+7))
cap.export("pen_holder_cap.stl")

for n,m in (("body",body),("cap",cap)):
    print(n, "watertight:", m.is_watertight, "bbox mm:", np.round(m.extents,1), "vol cm3:", round(m.volume/1000,1))
print(f"tube height {T:.1f} mm; spring OD {spring_od} vs bore {pen_bore_d} ok:", spring_od < pen_bore_d-0.5)
