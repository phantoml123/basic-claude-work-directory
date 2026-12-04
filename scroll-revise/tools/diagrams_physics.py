"""Animated diagrams for Physics A (H556)."""
import math
import random

from diagramkit import (BLUE, DIM, GREEN, GREY, MINT, MUTED, ORANGE, PINK, PURPLE, RED, WHITE, YELLOW,
                        Axes, Frame, angles, ease, fade, lerp, loop_fade, mix, pulse, window)


# --- atoms (kept from the original sample diagrams) -------------------------------------------

def cluster(n, ball_r):
    golden = math.pi * (3 - math.sqrt(5))
    c = 1.08 * ball_r
    return [(c * math.sqrt(k + 0.4) * math.cos(k * golden), c * math.sqrt(k + 0.4) * math.sin(k * golden)) for k in range(n)]


def nucleus(f, cx, cy, protons, neutrons, r=12, highlight=(), glow=0.0, seed=1):
    kinds = ["p"] * protons + ["n"] * neutrons
    random.Random(seed).shuffle(kinds)
    pos = cluster(len(kinds), r)
    for k in sorted(range(len(kinds)), key=lambda k: -math.hypot(*pos[k])):
        x, y = cx + pos[k][0], cy + pos[k][1]
        if kinds[k] == "p":
            f.circle(x, y, r, fill=(150, 52, 52), outline=RED, width=2)
        else:
            f.circle(x, y, r, fill=(70, 73, 82), outline=GREY, width=2)
    for k in highlight:
        f.circle(cx + pos[k][0], cy + pos[k][1], r + 3 + 2 * glow, outline=YELLOW, width=3)
    return kinds, pos


def electron(f, x, y, color=BLUE, r=7, halo=0.0):
    if halo > 0:
        f.circle(x, y, r + 4 + 4 * halo, outline=fade(color, 0.5), width=2)
    f.circle(x, y, r, fill=color)


def atom():
    n, frames = 60, []
    cx, cy = 360, 200
    for i in range(n):
        t = i / n
        f = Frame()
        f.circle(cx, cy, 78, outline=DIM, width=2)
        f.circle(cx, cy, 140, outline=DIM, width=2)
        nucleus(f, cx, cy, 3, 4, r=12, seed=2)
        for k in range(2):
            a = 2 * math.pi * (t + k / 2)
            electron(f, cx + 78 * math.cos(a), cy + 78 * math.sin(a))
        a = -2 * math.pi * t + 1.0
        electron(f, cx + 140 * math.cos(a), cy + 140 * math.sin(a))
        for k, (outline, fill, name) in enumerate([(RED, (150, 52, 52), "proton"), (GREY, (70, 73, 82), "neutron"), (BLUE, BLUE, "electron")]):
            x = 190 + k * 150
            f.circle(x, 400, 9, fill=fill, outline=outline, width=2)
            f.text(x + 18, 400, name, WHITE, 19, "Regular", anchor="lm")
        f.text(600, 120, "shells", MUTED, 19, "Regular")
        f.line([(565, 128), (492, 160)], DIM, 2)
        f.text(130, 120, "nucleus", MUTED, 19, "Regular")
        f.line([(168, 128), (330, 188)], DIM, 2)
        frames.append(f.done())
    return frames, 60, 0.0


def charges():
    n, frames = 64, []
    items = [(170, RED, (110, 38, 38), "+", "proton", "+1"), (360, GREY, (60, 62, 70), "0", "neutron", "0"),
             (550, BLUE, (26, 44, 88), "−", "electron", "−1")]
    for i in range(n):
        t = i / n
        f = Frame()
        for k, (x, outline, fill, sign, name, charge) in enumerate(items):
            y = 135 + 6 * math.sin(2 * math.pi * t * 2 + k * 1.3)
            f.circle(x, y, 46, fill=fill, outline=outline, width=4)
            f.text(x, y - 3, sign, WHITE, 46, "Bold")
            f.text(x, 212, name, WHITE, 22)
            f.text(x, 242, charge, outline, 22)
        a1, a2, a3 = window(t, 0.15, 0.25), window(t, 0.35, 0.45), window(t, 0.55, 0.65)
        f.text(200, 330, "+3", fade(RED, a1), 36, "Bold")
        f.text(200, 365, "3 protons", fade(MUTED, a1), 17, "Regular")
        f.text(280, 330, "and", fade(MUTED, a2), 18, "Regular")
        f.text(360, 330, "−3", fade(BLUE, a2), 36, "Bold")
        f.text(360, 365, "3 electrons", fade(MUTED, a2), 17, "Regular")
        f.text(440, 330, "→", fade(MUTED, a3), 26)
        f.text(520, 330, "0", fade(WHITE, a3), 36, "Bold")
        f.text(520, 365, "no overall charge", fade(MUTED, a3), 17, "Regular")
        f.text(360, 420, "e = 1.60 × 10⁻¹⁹ C", MUTED, 18, "Regular")
        frames.append(f.done(loop_fade(t, 0.03, 0.92)))
    return frames, 65, 0.8


def isotopes():
    n, frames = 48, []
    for i in range(n):
        t = i / n
        f = Frame()
        glow = 0.5 + 0.5 * math.sin(2 * math.pi * t)
        nucleus(f, 210, 185, 6, 6, r=14, seed=6)
        kinds = ["p"] * 6 + ["n"] * 8
        random.Random(6).shuffle(kinds)
        pos = cluster(14, 14)
        outer = sorted(range(14), key=lambda k: -math.hypot(*pos[k]))[:2]
        for k in outer:
            if kinds[k] != "n":
                swap = next(j for j in range(14) if kinds[j] == "n" and j not in outer)
                kinds[k], kinds[swap] = kinds[swap], kinds[k]
        for k in sorted(range(14), key=lambda k: -math.hypot(*pos[k])):
            x, y = 510 + pos[k][0], 185 + pos[k][1]
            if kinds[k] == "p":
                f.circle(x, y, 14, fill=(150, 52, 52), outline=RED, width=2)
            else:
                f.circle(x, y, 14, fill=(70, 73, 82), outline=GREY, width=2)
        for k in outer:
            f.circle(510 + pos[k][0], 185 + pos[k][1], 17 + 2 * glow, outline=YELLOW, width=3)
        f.text(360, 40, "same element, different number of neutrons", MUTED, 19, "Regular")
        f.text(210, 300, "carbon-12", WHITE, 24)
        f.text(210, 330, "6 protons, 6 neutrons", MUTED, 18, "Regular")
        f.text(510, 300, "carbon-14", WHITE, 24)
        f.text(510, 330, "6 protons, 8 neutrons", MUTED, 18, "Regular")
        f.text(510, 375, "2 extra neutrons", fade(YELLOW, 0.6 + 0.4 * glow), 20)
        frames.append(f.done())
    return frames, 60, 0.0


def mass_number():
    n, frames = 64, []
    for i in range(n):
        t = i / n
        f = Frame()
        a1, a2, a3 = window(t, 0.08, 0.18), window(t, 0.36, 0.46), window(t, 0.64, 0.74)
        f.rect(250, 70, 420, 300, fill=(16, 26, 48), outline=BLUE, width=4, r=18)
        f.text(272, 104, "23", mix(WHITE, YELLOW, a1), 30, anchor="lm")
        f.text(335, 190, "Na", WHITE, 68, "Bold")
        f.text(272, 268, "11", mix(WHITE, YELLOW, a2), 30, anchor="lm")
        if a1 > 0.02:
            f.line([(318, 104), (448, 104)], fade(MUTED, a1), 2)
        f.text(460, 96, "nucleon number A", fade(WHITE, a1), 22, anchor="lm")
        f.text(460, 122, "protons + neutrons", fade(MUTED, a1), 18, "Regular", anchor="lm")
        if a2 > 0.02:
            f.line([(318, 268), (448, 268)], fade(MUTED, a2), 2)
        f.text(460, 260, "proton number Z", fade(WHITE, a2), 22, anchor="lm")
        f.text(460, 286, "protons", fade(MUTED, a2), 18, "Regular", anchor="lm")
        f.text(335, 375, "neutrons = 23 − 11 = 12", fade(MINT, a3), 28)
        frames.append(f.done(loop_fade(t, 0.03, 0.92)))
    return frames, 65, 0.8


# --- mechanics ---------------------------------------------------------------------------------

def motion_graphs():
    n, frames = 72, []
    # velocity: accelerate 0→12 over 0-4 s, constant to 7 s, decelerate to 0 at 10 s
    def v(tt):
        if tt < 4: return 3 * tt
        if tt < 7: return 12
        return max(0.0, 12 - 4 * (tt - 7))

    def s(tt):
        if tt < 4: return 1.5 * tt * tt
        if tt < 7: return 24 + 12 * (tt - 4)
        d = tt - 7
        return 60 + 12 * d - 2 * d * d
    for i in range(n):
        t = i / n
        now = window(t, 0.04, 0.85) * 10
        f = Frame()
        a1 = Axes(f, 50, 70, 330, 340, (0, 10), (0, 80))
        a1.draw("t", "s")
        f.text(190, 40, "displacement–time", YELLOW, 18)
        a1.curve(s, YELLOW, 3, 0, max(0.01, now))
        a1.dot(now, s(now), WHITE)
        a2 = Axes(f, 410, 70, 690, 340, (0, 10), (0, 15))
        a2.draw("t", "v")
        f.text(550, 40, "velocity–time", BLUE, 18)
        pts = [a2.px(x / 40 * now, v(x / 40 * now)) for x in range(41)]
        f.poly(pts + [a2.px(now, 0), a2.px(0, 0)], fill=fade(BLUE, 0.25))
        a2.curve(v, BLUE, 3, 0, max(0.01, now))
        a2.dot(now, v(now), WHITE)
        f.text(190, 385, "gradient = velocity", YELLOW, 17, "Regular")
        f.text(550, 385, "gradient = acceleration", BLUE, 17, "Regular")
        f.text(550, 412, "area = displacement", fade(BLUE, 0.85), 17, "Regular")
        frames.append(f.done(loop_fade(t, 0.03, 0.94)))
    return frames, 80, 0.85


def projectile():
    n, frames = 64, []
    u, th, g = 20.0, math.radians(50), 9.8
    tf = 2 * u * math.sin(th) / g
    rng = u * u * math.sin(2 * th) / g
    hmax = (u * math.sin(th)) ** 2 / (2 * g)
    for i in range(n):
        t = i / n
        tt = window(t, 0.05, 0.85) * tf
        f = Frame()
        ax = Axes(f, 70, 80, 650, 380, (0, rng * 1.05), (0, hmax * 1.4))
        f.line([(50, 380), (690, 380)], DIM, 3)
        path = lambda x: x * math.tan(th) - g * x * x / (2 * (u * math.cos(th)) ** 2)
        ax.curve(path, fade(WHITE, 0.25), 2, 0, rng)
        x = u * math.cos(th) * tt
        y = u * math.sin(th) * tt - 0.5 * g * tt * tt
        X, Y = ax.px(x, y)
        vx, vy = u * math.cos(th), u * math.sin(th) - g * tt
        k = 5
        f.arrow(X, Y, X + vx * k, Y, BLUE, 3, 10)
        if abs(vy) > 0.5:
            f.arrow(X, Y, X, Y - vy * k, PINK, 3, 10)
        f.arrow(X, Y, X + vx * k, Y - vy * k, fade(WHITE, 0.6), 2, 9)
        f.circle(X, Y, 10, fill=YELLOW)
        f.text(360, 30, "Horizontal velocity stays the same; vertical velocity changes by g each second", WHITE, 16)
        f.text(170, 420, "horizontal: constant", BLUE, 17)
        f.text(520, 420, "vertical: accelerates down at g", PINK, 17)
        frames.append(f.done(loop_fade(t, 0.03, 0.95)))
    return frames, 75, 0.45


def terminal_velocity():
    n, frames = 72, []
    vt, k = 50.0, 0.2
    for i in range(n):
        t = i / n
        tt = window(t, 0.05, 0.85) * 25
        v = vt * (1 - math.exp(-k * tt))
        drag = (v / vt) ** 2
        f = Frame()
        # skydiver with forces
        x, y = 140, 200
        f.circle(x, y, 22, fill=fade(ORANGE, 0.6), outline=ORANGE, width=3)
        f.arrow(x, y + 25, x, y + 25 + 110, RED, 5, 14)
        f.text(x + 14, y + 130, "weight", RED, 16, anchor="lm")
        if drag > 0.02:
            f.arrow(x, y - 25, x, y - 25 - 110 * drag, BLUE, 5, 14)
            f.text(x + 14, y - 30 - 110 * drag, "drag", BLUE, 16, anchor="lm")
        state = "accelerating (weight > drag)" if drag < 0.95 else "terminal velocity (drag = weight)"
        f.text(140, 400, state, MINT if drag >= 0.95 else WHITE, 15, anchor="mm")
        ax = Axes(f, 300, 60, 680, 360, (0, 25), (0, 60))
        ax.draw("time", "velocity")
        ax.curve(lambda s: vt * (1 - math.exp(-k * s)), MINT, 3, 0, max(0.01, tt))
        ax.dot(tt, v, WHITE)
        X, Y = ax.px(25, vt)
        f.dashed(ax.px(0, vt)[0], Y, X, Y, fade(WHITE, 0.4), 2)
        f.text(X, Y - 14, "terminal velocity", MUTED, 15, "Regular", anchor="rm")
        frames.append(f.done(loop_fade(t, 0.03, 0.95)))
    return frames, 80, 0.88


def stress_strain():
    n, frames = 60, []

    def ductile(e):
        if e < 0.08:
            return 7 * e                                  # elastic: Hooke's law
        if e < 0.12:
            return 0.56 + 0.3 * (e - 0.08)                # yield
        if e < 0.65:
            return 0.572 + 0.18 * (1 - (1 - (e - 0.12) / 0.53) ** 2)   # plastic, work hardening to UTS
        return 0.752 - 0.9 * (e - 0.65) ** 1.3            # necking, then fracture
    curves = [("ductile (copper)", ductile, 0.85, BLUE),
              ("brittle (glass)", lambda e: 9 * e, 0.09, RED),
              ("polymer (rubber)", lambda e: 0.12 * e + 0.25 * e ** 3, 0.95, MINT)]
    for i in range(n):
        t = i / n
        p = window(t, 0.05, 0.8)
        f = Frame()
        ax = Axes(f, 80, 50, 640, 380, (0, 1.0), (0, 0.9))
        ax.draw("strain", "stress")
        for name, fn, end, color in curves:
            e_now = end * p
            ax.curve(fn, color, 4, 0, max(0.001, e_now))
            if p > 0.98:
                X, Y = ax.px(end, fn(end))
                f.text(X + (8 if name.startswith("brittle") else 0), Y - 16, name, color, 16, anchor="lm" if name.startswith("brittle") else "rm")
                f.text(X, Y, "×", color, 20, "Bold")
        f.text(360, 420, "Brittle: breaks with no plastic deformation.  Ductile: yields, then stretches plastically.", MUTED, 14, "Regular")
        frames.append(f.done(loop_fade(t, 0.03, 0.94)))
    return frames, 75, 0.88


# --- electricity -------------------------------------------------------------------------------

def iv_graphs():
    n, frames = 72, []
    panels = [("resistor", lambda v: v, BLUE), ("filament lamp", lambda v: math.copysign(abs(v) ** 0.6 * 1.0, v), YELLOW),
              ("diode", lambda v: 0 if v < 0.6 else min(1.0, (v - 0.6) * 4), MINT)]
    for i in range(n):
        t = i / n
        p = window(t, 0.05, 0.8)
        f = Frame()
        for k, (name, fn, color) in enumerate(panels):
            x0 = 30 + k * 235
            ax = Axes(f, x0 + 10, 90, x0 + 210, 330, (-1, 1), (-1, 1))
            ax.draw("V", "I", origin=(0, 0))
            vnow = -1 + 2 * p
            ax.curve(fn, color, 4, -1, max(-0.999, vnow))
            if p > 0:
                ax.dot(vnow, max(-1, min(1, fn(vnow))), WHITE, 5)
            f.text(x0 + 110, 50, name, color, 19)
        f.text(360, 380, "Resistor: I ∝ V (ohmic).  Lamp: R rises as it heats.", MUTED, 16, "Regular")
        f.text(360, 408, "Diode: current only flows forwards, above a threshold p.d.", MUTED, 16, "Regular")
        frames.append(f.done(loop_fade(t, 0.03, 0.94)))
    return frames, 75, 0.88


def internal_resistance():
    n, frames = 64, []
    E, r = 6.0, 2.0
    for i in range(n):
        t = i / n
        p = window(t, 0.05, 0.8)
        f = Frame()
        ax = Axes(f, 90, 60, 640, 370, (0, 3), (0, 7))
        ax.draw("current I / A", "terminal p.d. V / V")
        ax.curve(lambda I: E - I * r, MINT, 4, 0, max(0.001, 3 * p))
        Inow = 3 * p
        ax.dot(Inow, E - Inow * r, WHITE)
        X0, Y0 = ax.px(0, E)
        f.text(X0 + 12, Y0 - 16, "y-intercept = e.m.f. E = 6.0 V", YELLOW, 17, anchor="lm")
        if p > 0.5:
            Xa, Ya = ax.px(1, E - r)
            Xb, Yb = ax.px(2, E - 2 * r)
            f.line([(Xa, Ya), (Xb, Ya), (Xb, Yb)], PINK, 2)
            f.text(Xb + 10, (Ya + Yb) / 2, "gradient = −r  (r = 2.0 Ω)", PINK, 17, anchor="lm")
        f.text(360, 420, "V = E − Ir: the 'lost volts' Ir grow as more current is drawn", MUTED, 16, "Regular")
        frames.append(f.done(loop_fade(t, 0.03, 0.94)))
    return frames, 75, 0.88


def potential_divider():
    n, frames = 72, []
    Vin, R2 = 9.0, 2.0
    for i in range(n):
        t = i / n
        light = 0.5 + 0.5 * math.sin(2 * math.pi * t)
        R1 = lerp(10.0, 0.5, light)  # LDR resistance (kΩ): low in bright light
        vout = Vin * R2 / (R1 + R2)
        f = Frame()
        f.line([(120, 80), (120, 380)], WHITE, 3)
        f.text(70, 80, "+9 V", WHITE, 18)
        f.text(70, 380, "0 V", WHITE, 18)
        f.line([(120, 80), (300, 80), (300, 120)], WHITE, 3)
        f.line([(300, 200), (300, 260)], WHITE, 3)
        f.line([(300, 340), (300, 380), (120, 380)], WHITE, 3)
        # LDR (R1)
        f.rect(275, 120, 325, 200, fill=fade(YELLOW, 0.15), outline=YELLOW, width=3)
        f.circle(300, 160, 40, outline=fade(YELLOW, 0.5), width=2)
        f.text(345, 160, f"LDR  {R1:.1f} kΩ", YELLOW, 17, anchor="lm")
        for k in range(2):
            f.arrow(220 + k * 20, 110 - k * 5, 262 + k * 20, 140 - k * 5, fade(YELLOW, light), 2, 8)
        # fixed resistor R2
        f.rect(280, 260, 320, 340, fill=fade(BLUE, 0.15), outline=BLUE, width=3)
        f.text(345, 300, "2.0 kΩ", BLUE, 17, anchor="lm")
        # Vout
        f.line([(300, 230), (470, 230)], MINT, 3)
        f.line([(300, 380), (470, 380)], MINT, 3)
        f.text(500, 230, "Vout", MINT, 18, anchor="lm")
        f.rect(560, 380 - vout / Vin * 300, 620, 380, fill=fade(MINT, 0.5), outline=MINT, width=2)
        f.text(590, 365 - vout / Vin * 300, f"{vout:.1f} V", MINT, 18)
        f.text(360, 30, "Brighter light → lower LDR resistance → larger Vout across the fixed resistor", WHITE, 15)
        f.text(360, 420, "Vout = R₂ / (R₁ + R₂) × Vin", MUTED, 18, "Regular")
        frames.append(f.done())
    return frames, 70, 0.0


# --- waves -------------------------------------------------------------------------------------

def wave_types():
    n, frames = 32, []
    for i in range(n):
        t = i / n
        f = Frame()
        f.text(360, 30, "Transverse: oscillations perpendicular to energy transfer", BLUE, 18)
        for k in range(36):
            x = 60 + k * 17
            y = 120 + 45 * math.sin(2 * math.pi * (k / 12 - t))
            f.circle(x, y, 6, fill=BLUE if k != 9 else YELLOW)
        f.arrow(560, 210, 680, 210, MUTED, 2, 10)
        f.text(620, 230, "energy", MUTED, 14, "Regular")
        f.text(360, 265, "Longitudinal: oscillations parallel (compressions and rarefactions)", MINT, 18)
        for k in range(42):
            x0 = 50 + k * 15
            x = x0 + 9 * math.sin(2 * math.pi * (k / 14 - t))
            f.line([(x, 300), (x, 400)], MINT if k != 10 else YELLOW, 3 if k == 10 else 2)
        frames.append(f.done())
    return frames, 80, 0.0


def interference():
    n, frames = 24, []
    s1, s2, lam = (60, 170), (60, 280), 34.0
    for i in range(n):
        t = i / n
        f = Frame()
        for (sx, sy) in (s1, s2):
            for k in range(1, 19):
                f.circle(sx, sy, k * lam, outline=fade(BLUE, 0.35), width=2)
        # lines of constructive interference (path difference = nλ) glow in turn
        d = s2[1] - s1[1]
        for m in range(-2, 3):
            sin_t = m * lam / d
            if abs(sin_t) >= 1:
                continue
            ang = math.asin(sin_t)
            glow = 0.35 + 0.65 * pulse((t * 5) % 5, m + 2, 1.0)
            mx, my = 60, (s1[1] + s2[1]) / 2
            f.line([(mx, my), (mx + 600 * math.cos(ang), my + 600 * math.sin(ang))], fade(MINT, glow), 3)
        for (sx, sy) in (s1, s2):
            f.circle(sx, sy, 7, fill=YELLOW)
        sx_screen = 650
        for y in range(40, 420, 3):
            pd = math.hypot(sx_screen - s1[0], y - s1[1]) - math.hypot(sx_screen - s2[0], y - s2[1])
            f.line([(sx_screen, y), (sx_screen + 40, y)], fade(MINT, math.cos(math.pi * pd / lam) ** 2), 3)
        f.text(360, 22, "Bright where path difference = nλ (constructive), dark where (n + ½)λ", WHITE, 15)
        f.text(360, 430, "green lines: constructive interference (maxima)", MINT, 15, "Regular")
        frames.append(f.done())
    return frames, 120, 0.0


def stationary_wave():
    n, frames = 48, []
    for i in range(n):
        t = i / n
        f = Frame()
        f.text(360, 30, "Stationary wave: nodes don't move, antinodes oscillate most", WHITE, 18)
        L, x0, y0 = 600, 60, 200
        amp = 90 * math.cos(2 * math.pi * t)
        env = [(x0 + L * x / 300, y0 - 90 * math.sin(3 * math.pi * x / 300)) for x in range(301)]
        env2 = [(x0 + L * x / 300, y0 + 90 * math.sin(3 * math.pi * x / 300)) for x in range(301)]
        f.line(env, fade(BLUE, 0.25), 2)
        f.line(env2, fade(BLUE, 0.25), 2)
        f.line([(x0 + L * x / 300, y0 - amp * math.sin(3 * math.pi * x / 300)) for x in range(301)], BLUE, 4)
        for k in range(4):
            x = x0 + L * k / 3
            f.circle(x, y0, 8, fill=YELLOW)
            f.text(x, y0 + 120, "N", YELLOW, 18)
        for k in range(3):
            x = x0 + L * (k + 0.5) / 3
            f.text(x, y0 + 120, "A", MINT, 18)
        f.arrow(x0, 370, x0 + L / 3, 370, MUTED, 2, 9)
        f.arrow(x0 + L / 3, 370, x0, 370, MUTED, 2, 9)
        f.text(x0 + L / 6, 395, "λ/2", MUTED, 18)
        f.text(500, 405, "N = node, A = antinode", MUTED, 16, "Regular")
        frames.append(f.done())
    return frames, 60, 0.0


# --- thermal, circular, oscillations ---------------------------------------------------------------

def maxwell_boltzmann():
    n, frames = 60, []

    def mb(v, T):
        a = T
        return 4 / math.sqrt(math.pi) * (v * v / a ** 1.5) * math.exp(-v * v / a) * 1.0
    for i in range(n):
        t = i / n
        f = Frame()
        ax = Axes(f, 80, 60, 660, 360, (0, 4), (0, 1.0))
        ax.draw("molecular speed", "number of molecules")
        ax.curve(lambda v: mb(v, 1.0), BLUE, 4)
        hot = window(t, 0.2, 0.6)
        if hot > 0:
            ax.curve(lambda v: mb(v, lerp(1.0, 2.2, hot)), ORANGE, 4)
        f.text(250, 85, "lower temperature", BLUE, 17)
        if hot > 0.5:
            f.text(470, 230, "higher temperature", ORANGE, 17)
            f.text(360, 405, "Peak moves to higher speed and is lower and broader; the area stays the same", MUTED, 15, "Regular")
        frames.append(f.done(loop_fade(t, 0.03, 0.94)))
    return frames, 75, 0.75


def circular_motion():
    n, frames = 48, []
    cx, cy, R = 300, 225, 150
    for i in range(n):
        t = i / n
        a = 2 * math.pi * t
        x, y = cx + R * math.cos(a), cy - R * math.sin(a)
        f = Frame()
        f.circle(cx, cy, R, outline=DIM, width=2)
        f.circle(cx, cy, 5, fill=MUTED)
        f.line([(cx, cy), (x, y)], fade(WHITE, 0.3), 2)
        tx, ty = -math.sin(a), -math.cos(a)
        f.arrow(x, y, x + tx * 90, y + ty * 90, BLUE, 4, 12)
        f.arrow(x, y, x + (cx - x) * 0.45, y + (cy - y) * 0.45, PINK, 4, 12)
        f.circle(x, y, 13, fill=YELLOW)
        f.text(560, 150, "velocity v", BLUE, 19)
        f.text(560, 178, "(tangent to the circle)", MUTED, 15, "Regular")
        f.text(560, 250, "force & acceleration", PINK, 19)
        f.text(560, 278, "(towards the centre)", MUTED, 15, "Regular")
        f.text(560, 340, "F = mv²/r = mω²r", WHITE, 19)
        f.text(560, 370, "v = ωr", WHITE, 19)
        frames.append(f.done())
    return frames, 60, 0.0


def shm():
    n, frames = 72, []
    for i in range(n):
        t = i / n
        ph = 2 * math.pi * t
        f = Frame()
        # mass on a spring
        mx = 130
        my = 225 + 110 * math.cos(ph)
        coils = 14
        pts = [(mx + (16 if k % 2 else -16) * (0 < k < coils), 40 + (my - 70) * k / coils) for k in range(coils + 1)]
        f.line([(90, 40), (170, 40)], MUTED, 4)
        f.line(pts, GREY, 3)
        f.rect(mx - 32, my - 30, mx + 32, my + 30, fill=fade(BLUE, 0.4), outline=BLUE, width=3, r=6)
        f.dashed(60, 225, 200, 225, fade(WHITE, 0.4), 2)
        f.text(130, 420, "x = A cos ωt", WHITE, 17)
        # graphs
        graphs = [("displacement x", lambda s: math.cos(s), YELLOW, 70), ("velocity v", lambda s: -math.sin(s), MINT, 200),
                  ("acceleration a = −ω²x", lambda s: -math.cos(s), PINK, 330)]
        for name, fn, color, gy in graphs:
            ax = Axes(f, 280, gy - 50, 690, gy + 50, (0, 2 * math.pi * 1.5), (-1.2, 1.2))
            ax.draw("", "")
            ax.curve(fn, fade(color, 0.3), 2)
            ax.curve(fn, color, 3, 0, max(0.01, ph if ph < 2 * math.pi * 1.5 else ph))
            ax.dot(ph, fn(ph), WHITE, 6)
            f.text(285, gy - 55, name, color, 15, anchor="lm")
        frames.append(f.done())
    return frames, 70, 0.0


def shm_energy():
    n, frames = 60, []
    for i in range(n):
        t = i / n
        x = math.cos(2 * math.pi * t)
        f = Frame()
        ax = Axes(f, 90, 70, 630, 350, (-1.1, 1.1), (0, 1.2))
        ax.draw("displacement x", "energy", origin=(0, 0))
        ax.curve(lambda s: s * s, BLUE, 4, -1, 1)
        ax.curve(lambda s: 1 - s * s, MINT, 4, -1, 1)
        ax.curve(lambda s: 1.0, YELLOW, 4, -1, 1)
        ax.dot(x, x * x, BLUE, 8)
        ax.dot(x, 1 - x * x, MINT, 8)
        X, Y = ax.px(1.05, 1.0)
        f.text(X, Y - 18, "total", YELLOW, 17, anchor="rm")
        f.text(ax.px(-0.95, 0.9)[0], ax.px(-0.95, 0.9)[1], "potential", BLUE, 17, anchor="lm")
        f.text(ax.px(0, 1.0)[0] + 10, ax.px(0, 0.85)[1], "kinetic", MINT, 17, anchor="lm")
        # oscillating mass along the bottom
        bx = 360 + 240 * x / 1.1
        f.line([(100, 400), (620, 400)], DIM, 2)
        f.rect(bx - 22, 382, bx + 22, 418, fill=fade(WHITE, 0.4), outline=WHITE, width=2, r=5)
        frames.append(f.done())
    return frames, 70, 0.0


def resonance():
    n, frames = 60, []

    def amp(fr, c):
        return 1 / math.sqrt((1 - fr * fr) ** 2 + (c * fr) ** 2)
    for i in range(n):
        t = i / n
        p = window(t, 0.05, 0.8)
        f = Frame()
        ax = Axes(f, 90, 50, 650, 370, (0, 2.2), (0, 7))
        ax.draw("driving frequency", "amplitude")
        for c, color, name in [(0.15, RED, "light damping"), (0.4, ORANGE, "more damping"), (1.0, BLUE, "heavy damping")]:
            ax.curve(lambda fr: amp(fr, c), color, 4, 0, max(0.01, 2.2 * p))
            if p > 0.95:
                X, Y = ax.px(1.0, min(6.8, amp(1.0, c)))
                f.text(X + 14, Y, name, color, 16, anchor="lm")
        X, _ = ax.px(1.0, 0)
        f.dashed(X, 50, X, 370, fade(WHITE, 0.35), 2)
        f.text(X, 395, "natural frequency f₀", MUTED, 16, "Regular")
        f.text(360, 428, "Resonance: biggest amplitude when driving frequency = natural frequency", MUTED, 15, "Regular")
        frames.append(f.done(loop_fade(t, 0.03, 0.94)))
    return frames, 75, 0.88


# --- astrophysics ------------------------------------------------------------------------------

def star_life():
    n, frames = 100, []
    low = [("nebula", MUTED, 40), ("main sequence", YELLOW, 22), ("red giant", RED, 44), ("planetary nebula + white dwarf", WHITE, 10)]
    high = [("nebula", MUTED, 40), ("main sequence", BLUE, 30), ("red supergiant", RED, 56), ("supernova", YELLOW, 50), ("neutron star or black hole", PURPLE, 10)]
    for i in range(n):
        t = i / n
        f = Frame()
        f.text(360, 25, "Life cycles of stars", WHITE, 20)
        for row, stages, y, label in [(0, low, 140, "Low mass (like the Sun)"), (1, high, 330, "Massive (> ~10 solar masses)")]:
            f.text(20, y - 82, label, MINT if row == 0 else ORANGE, 17, anchor="lm")
            p = window(t, 0.04, 0.85) * len(stages)
            for k, (name, color, r) in enumerate(stages):
                a = min(1.0, max(0.0, p - k))
                if a <= 0:
                    continue
                x = 80 + k * (560 / (len(stages) - 1))
                if name == "nebula":
                    rnd = random.Random(k + row)
                    for _ in range(18):
                        f.circle(x + rnd.uniform(-35, 35), y + rnd.uniform(-25, 25), rnd.uniform(4, 10), fill=fade(GREY, 0.35 * a))
                elif name == "supernova":
                    for s in range(10):
                        ang = s * math.pi / 5
                        f.line([(x, y), (x + 50 * a * math.cos(ang), y + 50 * a * math.sin(ang))], fade(YELLOW, a), 3)
                    f.circle(x, y, 18, fill=fade(WHITE, a))
                elif name.startswith("planetary"):
                    f.circle(x, y, 36, outline=fade(PINK, 0.6 * a), width=4)
                    f.circle(x, y, 9, fill=fade(WHITE, a))
                elif name.startswith("neutron"):
                    f.circle(x - 22, y, 8, fill=fade(PURPLE, a))
                    f.circle(x + 22, y, 16, fill=(5, 5, 5), outline=fade(ORANGE, a), width=3)
                else:
                    f.circle(x, y, r, fill=fade(color, 0.6 * a), outline=fade(color, a), width=2)
                f.text(x, y + 62, name, fade(WHITE, a), 13, "Regular")
                if k > 0:
                    xp = 80 + (k - 1) * (560 / (len(stages) - 1))
                    f.arrow(xp + 42, y, x - 44, y, fade(MUTED, a), 2, 8)
        frames.append(f.done(loop_fade(t, 0.03, 0.95)))
    return frames, 90, 0.9


def hr_diagram():
    n, frames = 48, []
    rnd = random.Random(4)
    # x = coolness (temperature increases to the LEFT), y = luminosity: main sequence runs from
    # hot & bright (top left) to cool & dim (bottom right).
    ms = [(lerp(0.05, 0.95, s) + rnd.uniform(-0.04, 0.04), lerp(0.92, 0.1, s) + rnd.uniform(-0.05, 0.05)) for s in [rnd.random() for _ in range(70)]]
    giants = [(rnd.uniform(0.65, 0.85), rnd.uniform(0.6, 0.75)) for _ in range(14)]
    super_g = [(rnd.uniform(0.6, 0.9), rnd.uniform(0.86, 0.96)) for _ in range(7)]
    dwarfs = [(rnd.uniform(0.1, 0.35), rnd.uniform(0.08, 0.2)) for _ in range(12)]
    for i in range(n):
        t = i / n
        f = Frame()
        ax = Axes(f, 90, 50, 640, 370, (0, 1), (0, 1))
        ax.draw("", "")
        f.text(365, 395, "surface temperature (hotter ←)", MUTED, 16, "Regular")
        f.text(100, 38, "luminosity ↑", MUTED, 16, "Regular", anchor="lm")
        groups = [(ms, "main sequence", None), (giants, "red giants", RED), (super_g, "red supergiants", RED), (dwarfs, "white dwarfs", WHITE)]
        hi = int(t * 4) % 4
        for g, (pts, name, color) in enumerate(groups):
            on = g == hi
            for (x, y) in pts:
                c = color or mix(BLUE, ORANGE, x)
                X, Y = ax.px(x, y)
                f.circle(X, Y, 5 if not on else 7, fill=fade(c, 1.0 if on else 0.45))
        labels = [("main sequence", 0.36, 0.42, MUTED), ("red giants", 0.78, 0.55, RED), ("red supergiants", 0.75, 0.99, RED), ("white dwarfs", 0.22, 0.02, WHITE)]
        for g, (name, x, y, color) in enumerate(labels):
            X, Y = ax.px(x, y)
            f.text(X, Y, name, color if g == hi else fade(color, 0.6), 17 if g == hi else 15)
        frames.append(f.done())
    return frames, 120, 0.0


def energy_levels():
    n, frames = 64, []
    levels = [(-13.6, "n = 1"), (-3.4, "n = 2"), (-1.5, "n = 3"), (-0.85, "n = 4"), (0.0, "∞ (free)")]
    spacing = {-13.6: 380, -3.4: 220, -1.5: 160, -0.85: 115, -2.5: 190, 0.0: 70}
    ypos = lambda e: spacing[e]
    for i in range(n):
        t = i / n
        f = Frame()
        for e, name in levels:
            y = ypos(e)
            f.line([(150, y), (480, y)], MUTED if e < 0 else DIM, 3)
            f.text(140, y, f"{e} eV", WHITE, 15, anchor="rm")
            f.text(490, y, name, MUTED, 14, "Regular", anchor="lm")
        p = window(t, 0.15, 0.55)
        y = lerp(ypos(-1.5), ypos(-3.4), ease(p))
        f.circle(300, y, 10, fill=BLUE)
        if p >= 1:
            q = window(t, 0.55, 0.9)
            px = lerp(320, 680, q)
            pts = [(x, ypos(-2.5) + 10 * math.sin((x - 320) / 8)) for x in range(320, int(px))]
            f.line(pts, YELLOW, 3)
            f.text(600, ypos(-2.5) - 30, "photon: hf = ΔE", YELLOW, 17)
            f.text(600, ypos(-2.5) + 30, "1.9 eV (red)", YELLOW, 15, "Regular")
        f.text(360, 30, "An electron drops a level and emits a photon", WHITE, 19)
        f.text(360, 420, "(levels not to scale)", MUTED, 14, "Regular")
        frames.append(f.done(loop_fade(t, 0.03, 0.95)))
    return frames, 75, 0.85


# --- capacitors, fields, nuclear -------------------------------------------------------------------

def capacitor_discharge():
    n, frames = 64, []
    tau = 2.0
    for i in range(n):
        t = i / n
        tt = window(t, 0.05, 0.85) * 10
        f = Frame()
        ax = Axes(f, 90, 60, 650, 360, (0, 10), (0, 12))
        ax.draw("time / s", "p.d. V / V")
        ax.curve(lambda s: 12 * math.exp(-s / tau), MINT, 4, 0, max(0.01, tt))
        ax.dot(tt, 12 * math.exp(-tt / tau), WHITE)
        X, Y = ax.px(tau, 12 / math.e)
        if tt > tau:
            f.dashed(X, Y, X, ax.px(0, 0)[1], fade(YELLOW, 0.7), 2)
            f.dashed(ax.px(0, 0)[0], Y, X, Y, fade(YELLOW, 0.7), 2)
            f.text(X + 10, Y - 16, "after one time constant τ = CR: 37% left", YELLOW, 16, anchor="lm")
        f.text(360, 405, "V = V₀ e^(−t/CR): it falls by the same fraction in equal times", MUTED, 16, "Regular")
        frames.append(f.done(loop_fade(t, 0.03, 0.94)))
    return frames, 75, 0.88


def velocity_selector():
    n, frames = 60, []

    def path_y(x, speed):
        """Too fast: magnetic force wins (deflects up). Too slow: electric force wins (down)."""
        inside = min(max(x, 150), 570) - 150
        y = 225 + (1 - speed) * 0.0011 * inside ** 2
        if x > 570:  # straight on after leaving the fields
            slope = (1 - speed) * 0.0022 * 420
            y += slope * (x - 570)
        return y
    for i in range(n):
        t = i / n
        f = Frame()
        f.rect(150, 90, 570, 110, fill=fade(RED, 0.5), outline=RED, width=2)
        f.text(360, 100, "+ + + + + + + + +", WHITE, 14, "Bold")
        f.rect(150, 340, 570, 360, fill=fade(BLUE, 0.5), outline=BLUE, width=2)
        f.text(360, 350, "− − − − − − − − −", WHITE, 14, "Bold")
        for x in range(180, 560, 60):
            for y in range(150, 320, 55):
                f.circle(x, y, 7, outline=fade(GREEN, 0.6), width=2)
                f.circle(x, y, 2, fill=fade(GREEN, 0.6))
        f.text(360, 380, "B field out of the page", GREEN, 14, "Regular")
        head = lerp(40, 690, window(t, 0.03, 0.9))
        for speed, color, label in [(1.0, MINT, "v = E/B"), (0.75, ORANGE, "too slow"), (1.25, PINK, "too fast")]:
            pts = []
            for x in range(40, int(head), 4):
                y = path_y(x, speed)
                if not 95 < y < 355:
                    break
                pts.append((x, y))
            f.line(pts, fade(color, 0.6), 3)
            if pts:
                f.circle(pts[-1][0], pts[-1][1], 8, fill=color)
                if head > 640:
                    f.text(min(pts[-1][0] + 12, 700), pts[-1][1], label, color, 14, anchor="lm" if pts[-1][0] < 640 else "rm")
        f.text(360, 40, "Velocity selector: only v = E/B goes straight (EQ = BQv)", WHITE, 18)
        f.text(360, 420, "Electric force down, magnetic force up: they balance only at one speed", MUTED, 15, "Regular")
        frames.append(f.done(loop_fade(t, 0.03, 0.95)))
    return frames, 70, 0.9


def binding_energy():
    n, frames = 64, []

    def be(A):
        if A < 1:
            return 0
        return 8.8 * (1 - math.exp(-A / 9)) - 0.012 * max(0, A - 56) + (-1.0 if A < 4 else 0) * 0
    for i in range(n):
        t = i / n
        p = window(t, 0.05, 0.75)
        f = Frame()
        ax = Axes(f, 90, 60, 650, 360, (0, 240), (0, 10))
        ax.draw("nucleon number A", "binding energy per nucleon / MeV")
        ax.curve(be, MINT, 4, 1, max(1.01, 240 * p))
        if p > 0.3:
            X, Y = ax.px(56, be(56))
            f.circle(X, Y, 8, fill=YELLOW)
            f.text(X, Y - 22, "iron-56 (most stable)", YELLOW, 16)
        if p > 0.8:
            X1, Y1 = ax.px(20, be(20))
            f.arrow(X1 - 40, Y1 + 40, X1, Y1 + 5, BLUE, 3, 10)
            f.text(X1 - 40, Y1 + 58, "fusion", BLUE, 16)
            X2, Y2 = ax.px(200, be(200))
            f.arrow(X2 + 20, Y2 + 40, X2 - 30, Y2 + 5, PINK, 3, 10)
            f.text(X2 + 30, Y2 + 58, "fission", PINK, 16)
        f.text(360, 405, "Both move nuclei towards iron, increasing binding energy per nucleon → energy released", MUTED, 14, "Regular")
        frames.append(f.done(loop_fade(t, 0.03, 0.94)))
    return frames, 75, 0.85


DIAGRAMS = {
    "atom": atom, "charges": charges, "isotopes": isotopes, "mass_number": mass_number,
    "motion_graphs": motion_graphs, "projectile": projectile, "terminal_velocity": terminal_velocity,
    "stress_strain": stress_strain, "iv_graphs": iv_graphs, "internal_resistance": internal_resistance,
    "potential_divider": potential_divider, "wave_types": wave_types, "interference": interference,
    "stationary_wave": stationary_wave, "maxwell_boltzmann": maxwell_boltzmann, "circular_motion": circular_motion,
    "shm": shm, "shm_energy": shm_energy, "resonance": resonance, "star_life": star_life, "hr_diagram": hr_diagram,
    "energy_levels": energy_levels, "capacitor_discharge": capacitor_discharge, "velocity_selector": velocity_selector,
    "binding_energy": binding_energy,
}
