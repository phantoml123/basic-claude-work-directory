"""Parametric spring-loaded pen holder for a Creality K1C toolhead.
Generates pen_holder_body.stl and pen_holder_cap.stl (both print upright, no supports).
All dimensions in mm. Edit the PARAMETERS block, then: python3 make_pen_mount.py
Requires: pip install numpy trimesh manifold3d
"""
import numpy as np, trimesh
from trimesh.creation import cylinder, box, revolve

# ---------------- PARAMETERS (measure your own parts!) ----------------
pen_len        = 148.0  # clear pen barrel length, back end to tip (no cap)
tip_protrusion = 8.0    # how far the pen's tip sticks out below the holder when seated
pen_bore_d     = 8.7    # pen barrel OD (~8.0-8.3) + clearance so it slides freely
seat_hole_d    = 4.4    # bottom hole the pen nose pokes through (nose cone seats on its 45deg edge)
spring_free    = 28.0   # free length of the spring from a clicky pen
spring_preload = 3.0    # how much the spring is pre-compressed when pen sits at rest
spring_od      = 6.5    # (just for the check below)
cap_plug_len   = 14.0
cap_boss_d     = 4.4    # centring boss that goes inside the spring
pin_d          = 2.0    # hole for a snipped piece of 1.75 mm filament used as the retaining pin
wall           = 2.4
# mounting wing (slots are vertical so you can adjust pen height by +-7 mm)
wing_w, wing_h, wing_t = 50.0, 42.0, 6.0
wing_z0        = 14.0   # wing bottom above the holder's bottom face
slot_dx        = 15.0   # screw slots at x = +-slot_dx
slot_w, slot_len = 3.5, 14.0   # M3 clearance slots
head_d, head_depth = 6.4, 3.0  # M3 cap-head counterbore, on the front face
# ----------------------------------------------------------------------

R   = pen_bore_d/2 + wall
T   = pen_len - tip_protrusion + (spring_free - spring_preload) + cap_plug_len  # tube height
cy  = -(R - 1.5)           # pen axis sits in front of the mounting plate (y<0 = toward printer front)

def cyl(r, z0, z1, x=0, y=0, sections=96):
    c = cylinder(radius=r, height=z1-z0, sections=sections)
    c.apply_translation([x, y, (z0+z1)/2]); return c
def xcyl(r, length, x, y, z):
    c = cylinder(radius=r, height=length, sections=32)
    c.apply_transform(trimesh.transformations.rotation_matrix(np.pi/2, [0,1,0]))
    c.apply_translation([x, y, z]); return c
def ybox(x0,x1,y0,y1,z0,z1):
    b = box(extents=[x1-x0, y1-y0, z1-z0]); b.apply_translation([(x0+x1)/2,(y0+y1)/2,(z0+z1)/2]); return b
def ycyl(r, y0, y1, x, z):
    c = cylinder(radius=r, height=y1-y0, sections=32)
    c.apply_transform(trimesh.transformations.rotation_matrix(-np.pi/2, [1,0,0]))
    c.apply_translation([x,(y0+y1)/2,z]); return c
union = lambda L: trimesh.boolean.union(L, engine="manifold")
diff  = lambda a,*b: trimesh.boolean.difference([a,*b], engine="manifold")

# ---------------- body ----------------
solid = union([
    cyl(R, 0, T, 0, cy),                                   # pen tube
    ybox(-7, 7, cy+R-4, wing_t, 0, T),                     # spine joining tube to plate, full height
    ybox(-wing_w/2, wing_w/2, 0, wing_t, wing_z0, wing_z0+wing_h),   # mounting wing
])
rb, rs = pen_bore_d/2, seat_hole_d/2
cone_h = rb - rs                                           # 45 deg seat -> prints without support
prof = [(0,-1),(rs,-1),(rs,0.6),(rb,0.6+cone_h),(rb,T+1),(0,T+1)]
bore = revolve(np.array(prof), sections=96)                # revolves (r,z) profile about Z
bore.apply_translation([0, cy, 0])
cuts = [bore, xcyl(pin_d/2+0.1, 3*R, 0, cy, T-7)]          # filament retaining-pin hole through tube
zc = wing_z0 + wing_h/2
for sx in (-slot_dx, slot_dx):
    # vertical slot through wing (stadium) + screw-head counterbore on front face (y=0)
    for dz in np.linspace(-(slot_len-slot_w)/2, (slot_len-slot_w)/2, 5):
        cuts.append(ycyl(slot_w/2, -1, wing_t+1, sx, zc+dz))
    cuts.append(ybox(sx-slot_w/2, sx+slot_w/2, -1, wing_t+1, zc-(slot_len-slot_w)/2, zc+(slot_len-slot_w)/2))
    cuts.append(ybox(sx-head_d/2, sx+head_d/2, -1, head_depth, zc-(slot_len-slot_w)/2, zc+(slot_len-slot_w)/2))
    for dz in (-(slot_len-slot_w)/2, (slot_len-slot_w)/2):
        cuts.append(ycyl(head_d/2, -1, head_depth, sx, zc+dz))
body = diff(solid, *cuts)
body.export("pen_holder_body.stl")

# ---------------- cap (printed flange-down) ----------------
fl = 4.0
cap = union([
    cyl(R, 0, fl, 0, 0),                                        # flange sits on top of tube
    cyl(rb-0.25, fl, fl+cap_plug_len, 0, 0),                    # plug slides into bore
    cyl(cap_boss_d/2, fl+cap_plug_len, fl+cap_plug_len+4, 0, 0) # spring centring boss
])
cap = diff(cap, xcyl(pin_d/2+0.1, 3*R, 0, 0, fl+7))
cap.export("pen_holder_cap.stl")

for n,m in (("body",body),("cap",cap)):
    print(n, "watertight:", m.is_watertight, "bbox mm:", np.round(m.extents,1), "vol cm3:", round(m.volume/1000,1))
print(f"tube height {T:.1f} mm; spring OD {spring_od} vs bore {pen_bore_d} ok:", spring_od < pen_bore_d-0.5)
