import math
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
pen_len        = 148.0   # BIC Cristal-style clear pen barrel, back end to tip (MEASURE)
pen_barrel_d   = 8.0     # barrel OD (MEASURE)
pen_tip_d      = 2.3     # diameter where the nose cone ends at the tip (MEASURE)
pen_nose_half_angle = 13.5   # half-angle of the pen's nose cone in degrees (MEASURE: ~ atan((barrel-tip)/2 / nose_length))
pen_mass_g     = 6.0
pen_bore_d     = 8.7     # sleeve bore: barrel + clearance
seat_hole_d    = 6.4     # bottom hole; the pen nose sits on its edge, which sets how far the tip sticks out
lip_flat       = 0.6     # height of the straight part of the seat hole
# derived: how far the tip sticks out below the sleeve bottom, from the nose-cone geometry
import math
tip_protrusion = (seat_hole_d - pen_tip_d)/(2*math.tan(math.radians(pen_nose_half_angle))) - lip_flat
# spring from a click pen (MEASURE wire dia / coil dia / free length / count coils)
spring_free    = 28.0
spring_preload = 3.0
spring_wire_d  = 0.5
spring_mean_D  = 6.0
spring_active_coils = 15
spring_G       = 79000.0  # N/mm^2 music wire
spring_k       = spring_G*spring_wire_d**4/(8*spring_mean_D**3*spring_active_coils)   # N/mm
spring_solid   = (spring_active_coils+2)*spring_wire_d
spring_od      = spring_mean_D + spring_wire_d
cap_plug_len   = 14.0
cap_boss_d     = 4.4
pin_d          = 2.0
wall           = 2.4
head_d, head_depth = 6.2, 3.5   # M3 cap head counterbore on outer face
# --------------------------------------------
