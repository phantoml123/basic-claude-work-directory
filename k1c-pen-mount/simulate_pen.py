"""Quick simulation of the spring-loaded pen: stack-up, writing force window, homing, and a bump (tape/page edge) test.
Uses params.py (same numbers as the STL generator). Run: python3 simulate_pen.py  -> prints report, writes sim_results.png
"""
import numpy as np, matplotlib; matplotlib.use("Agg")
import matplotlib.pyplot as plt
from params import *

k = spring_k                      # N/mm
F0 = k*spring_preload             # N pushing the pen onto its seat at rest
stroke_max = spring_free - spring_preload - spring_solid   # mm the pen can retract before the spring goes solid
T = pen_len - tip_protrusion + (spring_free - spring_preload) + cap_plug_len
rep=[]
def P(*a): 
    s=" ".join(str(x) for x in a); print(s); rep.append(s)

P("=== STACK-UP CHECK ===")
rest_len = (T - cap_plug_len) - (pen_len - tip_protrusion)
P(f"pen tip sticks out below sleeve: {tip_protrusion:.2f} mm (from nose cone {pen_nose_half_angle} deg, tip {pen_tip_d} mm, seat hole {seat_hole_d} mm)")
P(f"spring length installed: {rest_len:.2f} mm (free {spring_free}, preload {spring_preload})  -> OK" if abs(rest_len-(spring_free-spring_preload))<1e-6 else "spring length MISMATCH")
P(f"spring rate k = {k:.3f} N/mm, solid height {spring_solid:.1f} mm, rest force {F0:.2f} N")
P(f"spring OD {spring_od:.1f} < bore {pen_bore_d} mm: {spring_od < pen_bore_d-0.4};  spring ID {spring_mean_D-spring_wire_d:.1f} > boss {cap_boss_d} mm: {spring_mean_D-spring_wire_d > cap_boss_d+0.3}")
P(f"max pen retraction before spring is solid: {stroke_max:.1f} mm; pen tip hangs {tip_below_nozzle} mm below nozzle tip")
P(f"sleeve height {T:.0f} mm, top reaches {tip_below_nozzle*-1 + tip_protrusion + T:.0f} mm above nozzle tip (lid clears at ~99 mm -> remove lid)")

P("\n=== WRITING FORCE WINDOW (ballpoint on paper: ~0.4-1.2 N good, >3 N risks tearing - assumed) ===")
F_lo, F_hi, F_tear = 0.4, 1.2, 3.0
st_hi = max(0, F_hi/k - spring_preload); st_tear = F_tear/k - spring_preload
g = np.linspace(14, 0, 1401)
stroke = np.clip(tip_below_nozzle - g, 0, None)
force = np.where(stroke>0, k*(spring_preload+stroke), np.where(g<tip_below_nozzle, F0, 0))
P(f"pen touches paper at nozzle gap {tip_below_nozzle:.1f} mm; force jumps to {F0:.2f} N (preload), then +{k:.2f} N per mm of travel")
P(f"good-force window (<= {F_hi} N): gap {tip_below_nozzle:.1f} down to {tip_below_nozzle-st_hi:.1f} mm  (= {st_hi:.1f} mm of Z tolerance)")
gp = tip_below_nozzle - st_hi/2
P(f"RECOMMENDED pen-down nozzle gap: {gp:.1f} mm (force {k*(spring_preload+st_hi/2):.2f} N); pen-up gap: {tip_below_nozzle+3:.1f} mm")
P(f"paper-tear zone starts at gap {tip_below_nozzle-st_tear:.1f} mm; bed unevenness +-0.3 mm changes force by only +-{k*0.3:.2f} N")

P("\n=== HOMING (nozzle touches bed; pen hangs below nozzle) ===")
fh = k*(spring_preload+tip_below_nozzle); st_h = tip_below_nozzle
P(f"by the time the nozzle touches the bed the pen has retracted {st_h:.1f} mm of {stroke_max:.1f} mm available (margin {stroke_max-st_h:.1f} mm) -> no bottoming out")
P(f"pen pushes on the bed with {fh:.2f} N at nozzle contact; spring length {spring_free-spring_preload-st_h:.1f} mm vs solid {spring_solid:.1f} mm")
P("  Mechanically survivable, but the K1's Z-home sensing may react to this extra force -> still home WITHOUT the pen the first time.")

P("\n=== BUMP TEST (tape/page edge) ===")
m = (pen_mass_g + 0.3)/1000.0          # kg (pen + 1/3 spring)
def bump(v, step=0.3, ramp_len=0.6, gap=gp):
    kN=k*1000; kc=50e3; cc=2*0.3*np.sqrt(kc*m); cs=2*0.15*np.sqrt(kN*m)   # N/m, N/m, damping
    p0=(tip_below_nozzle-gap)*1e-3; dt=2e-6; T_end=0.12; n=int(T_end/dt)
    t0=0.03; tr=ramp_len/v; hold=0.025
    ps=np.zeros(n); Ns=np.zeros(n); p=p0; vel=0.0
    for i in range(n):
        t=i*dt
        s = step*1e-3*np.clip((t-t0)/tr,0,1) - step*1e-3*np.clip((t-t0-tr-hold)/tr,0,1)
        surf=p0+s
        N=0.0
        if p<=surf: N=max(0.0,kc*(surf-p)+cc*(0-vel) if vel<0 else kc*(surf-p))
        F_spring=-kN*(spring_preload*1e-3+p) 
        Fseat = -5e5*p if p<0 else 0.0
        a=(F_spring - m*9.81 + N + Fseat - cs*vel)/m
        vel+=a*dt; p+=vel*dt; ps[i]=p; Ns[i]=N
    contact=(Ns>0.02)
    air=1000*np.sum(~contact[int(t0/dt):int((t0+2*tr+hold+0.03)/dt)])*dt
    return np.arange(n)*dt, Ns, ps, air
res={}
for v in (30,60,100,150):
    tt,N,p,air=bump(v); res[v]=(tt,N,p,air)
    P(f"speed {v:3d} mm/s over a 0.3 mm step: peak force {N.max():.2f} N, pen off the paper for ~{air:.0f} ms (~{air*v/1000:.2f} mm of skipped line)")
P("  (assumes: pen mass 6 g, 50 N/mm paper contact stiffness; rough numbers, but shows speed vs skipping)")

fig,ax=plt.subplots(1,3,figsize=(18,5))
a=ax[0]; a.plot(g,force,lw=2); a.axvspan(tip_below_nozzle-st_hi,tip_below_nozzle,color='g',alpha=.15,label='good force window')
a.axvspan(0,tip_below_nozzle-st_tear,color='r',alpha=.15,label='tear risk'); a.axvline(gp,color='g',ls='--',label=f'pen-down gap {gp:.1f} mm')
a.axvline(0,color='k',ls=':',label=f'homing: {fh:.1f} N'); a.invert_xaxis(); a.set_xlabel("nozzle-to-bed gap (mm)"); a.set_ylabel("force on paper (N)"); a.legend(fontsize=8); a.set_title("Force vs Z height"); a.grid(alpha=.3)
a=ax[1]
for v,(tt,N,p,air) in res.items(): a.plot(tt*1000,N,label=f"{v} mm/s")
a.set_xlim(20,100); a.set_xlabel("ms"); a.set_ylabel("contact force (N)"); a.legend(); a.set_title("Pen crossing a 0.3 mm step"); a.grid(alpha=.3)
a=ax[2]; labels=["tip out\n(mm)","spring\nrest (mm)","retract avail\n(mm)","homing\nretract (mm)"]; vals=[tip_protrusion,spring_free-spring_preload,stroke_max,st_h]
a.bar(labels,vals,color=['#59a','#9a5','#5a9','#c85']); [a.text(i,v+.3,f"{v:.1f}",ha='center') for i,v in enumerate(vals)]; a.set_title("Pen / spring sizes"); a.grid(alpha=.3,axis='y')
plt.tight_layout(); plt.savefig("sim_results.png",dpi=90)
open("sim_report.txt","w").write("\n".join(rep)+"\n")
