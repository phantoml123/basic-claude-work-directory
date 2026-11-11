"""Animated diagrams for Maths B (MEI) (H640)."""
import math

from diagramkit import (BLUE, DIM, GREY, MINT, MUTED, ORANGE, PINK, PURPLE, RED, WHITE, YELLOW,
                        Axes, Frame, ease, fade, lerp, loop_fade, pulse, window)


def trig_graphs():
    n, frames = 72, []
    graphs = [("y = sin θ", math.sin, YELLOW), ("y = cos θ", math.cos, BLUE), ("y = tan θ", math.tan, MINT)]
    for i in range(n):
        t = i / n
        which = min(2, int(t * 3))
        local = t * 3 - which
        name, fn, color = graphs[which]
        f = Frame()
        ymax = 3 if which == 2 else 1.4
        ax = Axes(f, 60, 60, 680, 380, (0, 2 * math.pi), (-ymax, ymax))
        ax.draw("θ", "y", origin=(0, 0))
        for deg in (90, 180, 270, 360):
            X, Y = ax.px(math.radians(deg), 0)
            f.text(X, Y + 18, f"{deg}°", MUTED, 14, "Regular")
        end = 2 * math.pi * window(local, 0.05, 0.85)
        if which == 2:
            for a, b in [(0, math.pi / 2 - 0.03), (math.pi / 2 + 0.03, 3 * math.pi / 2 - 0.03), (3 * math.pi / 2 + 0.03, 2 * math.pi)]:
                if end > a:
                    ax.curve(fn, color, 4, a, min(b, end))
            for deg in (90, 270):
                X, _ = ax.px(math.radians(deg), 0)
                f.dashed(X, 60, X, 380, fade(WHITE, 0.3), 2)
        else:
            ax.curve(fn, color, 4, 0, max(0.01, end))
        f.text(360, 28, name, color, 24)
        note = {0: "period 360°, range −1 to 1", 1: "period 360°, range −1 to 1", 2: "period 180°, asymptotes at 90°, 270°"}[which]
        f.text(360, 420, note, MUTED, 17, "Regular")
        frames.append(f.done())
    return frames, 80, 0.3


def transformations():
    n, frames = 96, []
    base = lambda x: (x - 0) ** 2 / 2
    steps = [
        ("y = f(x) + 2", "translation 2 up", lambda x, s: base(x) + 2 * s),
        ("y = f(x − 3)", "translation 3 right", lambda x, s: base(x - 3 * s)),
        ("y = 2f(x)", "stretch parallel to y-axis, factor 2", lambda x, s: base(x) * (1 + s)),
        ("y = f(2x)", "stretch parallel to x-axis, factor ½", lambda x, s: base(x * (1 + s))),
    ]
    for i in range(n):
        t = i / n
        k = min(3, int(t * 4))
        local = t * 4 - k
        s = window(local, 0.15, 0.6)
        eq, desc, fn = steps[k]
        f = Frame()
        ax = Axes(f, 80, 60, 640, 380, (-4, 5), (-1, 8))
        ax.draw("x", "y", origin=(0, 0))
        ax.curve(base, fade(WHITE, 0.4), 3)
        ax.curve(lambda x: fn(x, s), MINT, 4)
        f.text(200, 28, "y = f(x) = x²/2", fade(WHITE, 0.7), 18)
        f.text(520, 28, eq, MINT, 22)
        f.text(360, 418, desc, YELLOW, 18)
        frames.append(f.done())
    return frames, 70, 0.4


def cobweb():
    n, frames = 64, []
    g = lambda x: math.cos(x)
    xs = [0.2]
    for _ in range(8):
        xs.append(g(xs[-1]))
    for i in range(n):
        t = i / n
        f = Frame()
        ax = Axes(f, 90, 50, 620, 380, (0, 1.2), (0, 1.2))
        ax.draw("x", "y")
        ax.curve(lambda x: x, fade(WHITE, 0.5), 2)
        ax.curve(g, BLUE, 4)
        steps = window(t, 0.05, 0.85) * (len(xs) - 1)
        pts = [ax.px(xs[0], 0)]
        for k in range(int(steps) + 1):
            if k >= len(xs) - 1:
                break
            x0, x1 = xs[k], xs[k + 1]
            pts.append(ax.px(x0, x1))
            pts.append(ax.px(x1, x1))
        f.line(pts, YELLOW, 3)
        root = 0.739085
        X, Y = ax.px(root, root)
        f.circle(X, Y, 6, fill=MINT)
        f.text(X + 10, Y + 22, "root", MINT, 16, anchor="lm")
        f.text(560, 85, "y = x", MUTED, 16)
        f.text(560, 150, "y = g(x)", BLUE, 16)
        f.text(360, 418, "Cobweb diagram: xₙ₊₁ = g(xₙ) spirals in to the root (|g′(x)| < 1)", WHITE, 16)
        frames.append(f.done(loop_fade(t, 0.03, 0.95)))
    return frames, 90, 0.86


def newton_raphson():
    n, frames = 72, []
    fn = lambda x: x * x - 2
    d = lambda x: 2 * x
    xs = [3.0]
    for _ in range(3):
        xs.append(xs[-1] - fn(xs[-1]) / d(xs[-1]))
    for i in range(n):
        t = i / n
        f = Frame()
        ax = Axes(f, 90, 50, 640, 380, (0, 3.3), (-2.5, 8))
        ax.draw("x", "y", origin=(0, 0))
        ax.curve(fn, BLUE, 4)
        steps = window(t, 0.05, 0.85) * 3
        for k in range(min(3, int(steps) + 1)):
            x0 = xs[k]
            q = min(1.0, steps - k)
            if q <= 0:
                break
            X0, Y0 = ax.px(x0, 0)
            Xc, Yc = ax.px(x0, fn(x0))
            f.dashed(X0, Y0, Xc, Yc, fade(WHITE, 0.5), 2)
            x1 = xs[k + 1]
            xe = lerp(x0, x1, ease(q))
            f.line([ax.px(x0, fn(x0)), ax.px(xe, fn(x0) + d(x0) * (xe - x0))], YELLOW, 3)
            f.circle(X0, Y0, 5, fill=YELLOW)
            f.text(X0, Y0 + 18, f"x{k}", YELLOW, 15)
        f.text(360, 28, "Newton–Raphson: follow the tangent down to the x-axis", WHITE, 19)
        f.text(360, 418, "xₙ₊₁ = xₙ − f(xₙ) / f′(xₙ)", MINT, 20)
        frames.append(f.done(loop_fade(t, 0.03, 0.95)))
    return frames, 90, 0.86


def trapezium():
    n, frames = 72, []
    fn = lambda x: 0.5 + 0.18 * x * x
    for i in range(n):
        t = i / n
        strips = [2, 4, 8][min(2, int(t * 3))]
        f = Frame()
        ax = Axes(f, 90, 50, 640, 370, (0, 4.4), (0, 4))
        ax.draw("x", "y")
        h = 4 / strips
        est = 0.0
        for k in range(strips):
            a, b = k * h, (k + 1) * h
            est += h / 2 * (fn(a) + fn(b))
            f.poly([ax.px(a, 0), ax.px(a, fn(a)), ax.px(b, fn(b)), ax.px(b, 0)], fill=fade(YELLOW, 0.25), outline=YELLOW, width=2)
        ax.curve(fn, BLUE, 4, 0, 4.2)
        exact = 4 * 0.5 + 0.18 * 64 / 3
        f.text(360, 28, f"{strips} strips: estimate {est:.3f}   (exact {exact:.3f})", WHITE, 19)
        f.text(360, 405, "Curve is concave upwards, so the trapezium rule over-estimates;", MUTED, 15, "Regular")
        f.text(360, 428, "more strips → a better estimate", MUTED, 15, "Regular")
        frames.append(f.done())
    return frames, 90, 0.0


def normal_curve():
    n, frames = 72, []
    phi = lambda z: math.exp(-z * z / 2) / math.sqrt(2 * math.pi)
    bands = [(1, "68%", MINT), (2, "95%", BLUE), (3, "99.7%", PURPLE)]
    for i in range(n):
        t = i / n
        k = min(2, int(t * 3))
        f = Frame()
        ax = Axes(f, 60, 60, 660, 360, (-3.6, 3.6), (0, 0.45))
        ax.draw("", "")
        width, label, color = bands[k]
        pts = [ax.px(-width + 2 * width * j / 80, phi(-width + 2 * width * j / 80)) for j in range(81)]
        f.poly([ax.px(-width, 0)] + pts + [ax.px(width, 0)], fill=fade(color, 0.35))
        ax.curve(phi, WHITE, 4)
        for z in range(-3, 4):
            X, Y = ax.px(z, 0)
            f.text(X, Y + 18, "μ" if z == 0 else f"μ{'+' if z > 0 else '−'}{abs(z)}σ", MUTED, 14, "Regular")
        for z in (-1, 1):
            X, Y = ax.px(z, phi(z))
            f.circle(X, Y, 5, fill=YELLOW)
        f.text(360, 200, label, color, 30, "Bold")
        f.text(360, 28, f"About {label} of values lie within {width} standard deviation{'s' if width > 1 else ''} of the mean", WHITE, 18)
        f.text(360, 418, "points of inflection (yellow) at μ ± σ", YELLOW, 16, "Regular")
        frames.append(f.done())
    return frames, 90, 0.0


def pulley():
    n, frames = 64, []
    for i in range(n):
        t = i / n
        s = 70 * window(t, 0.1, 0.85) ** 2
        f = Frame()
        cx, cy, r = 360, 90, 40
        f.line([(300, 40), (420, 40)], GREY, 5)
        f.line([(cx, 40), (cx, cy)], GREY, 3)
        f.circle(cx, cy, r, outline=WHITE, width=4, fill=(30, 32, 40))
        yl, yr = 230 + s, 230 - s
        f.line([(cx - r, cy), (cx - r, yl - 35)], WHITE, 3)
        f.line([(cx + r, cy), (cx + r, yr - 30)], WHITE, 3)
        f.rect(cx - r - 38, yl - 35, cx - r + 38, yl + 35, fill=fade(BLUE, 0.45), outline=BLUE, width=3, r=6)
        f.text(cx - r, yl, "5 kg", WHITE, 18)
        f.rect(cx + r - 30, yr - 30, cx + r + 30, yr + 30, fill=fade(ORANGE, 0.45), outline=ORANGE, width=3, r=6)
        f.text(cx + r, yr, "3 kg", WHITE, 18)
        f.arrow(cx - r - 60, yl - 20, cx - r - 60, yl - 75, MINT, 3, 10)
        f.text(cx - r - 70, yl - 50, "T", MINT, 18, anchor="rm")
        f.arrow(cx - r - 60, yl + 20, cx - r - 60, yl + 85, RED, 3, 10)
        f.text(cx - r - 70, yl + 55, "5g", RED, 18, anchor="rm")
        f.arrow(cx + r + 50, yr - 20, cx + r + 50, yr - 75, MINT, 3, 10)
        f.text(cx + r + 60, yr - 50, "T", MINT, 18, anchor="lm")
        f.arrow(cx + r + 50, yr + 20, cx + r + 50, yr + 70, RED, 3, 10)
        f.text(cx + r + 60, yr + 50, "3g", RED, 18, anchor="lm")
        f.text(130, 400, "5g − T = 5a", WHITE, 18)
        f.text(590, 400, "T − 3g = 3a", WHITE, 18)
        f.text(360, 430, "add: 2g = 8a  ⇒  a = 2.45 m s⁻²", MINT, 18)
        frames.append(f.done(loop_fade(t, 0.04, 0.95)))
    return frames, 80, 0.6


def moments():
    n, frames = 64, []
    for i in range(n):
        t = i / n
        f = Frame()
        x0, x1, y = 100, 620, 220
        L = x1 - x0
        f.rect(x0, y - 10, x1, y + 10, fill=fade(GREY, 0.5), outline=GREY, width=2, r=4)
        for x in (x0 + 10, x1 - 10):
            f.poly([(x, y + 12), (x - 20, y + 50), (x + 20, y + 50)], fill=fade(BLUE, 0.3), outline=BLUE, width=2)
        step = min(3, int(window(t, 0.05, 0.9) * 4))
        # forces
        f.arrow(x0 + L / 2, y + 12, x0 + L / 2, y + 100, RED, 4, 12)
        f.text(x0 + L / 2, y + 118, "60 N (weight at centre)", RED, 15)
        f.arrow(x0 + L / 4, y - 90, x0 + L / 4, y - 12, ORANGE, 4, 12)
        f.text(x0 + L / 4, y - 104, "40 N", ORANGE, 16)
        if step >= 1:
            f.arrow(x1 - 10, y + 100, x1 - 10, y + 12, MINT, 4, 12)
            f.text(x1 - 10, y + 118, "R_B", MINT, 16)
        if step >= 3:
            f.arrow(x0 + 10, y + 100, x0 + 10, y + 12, MINT, 4, 12)
            f.text(x0 + 10, y + 118, "R_A", MINT, 16)
        f.text(x0 + 10, y - 30, "A", WHITE, 18)
        f.text(x1 - 10, y - 30, "B", WHITE, 18)
        f.text(x0 + L / 4, y + 34, "1 m", MUTED, 14, "Regular")
        f.text(x0 + L / 2 + 30, y + 34, "2 m", MUTED, 14, "Regular")
        f.text(x1 - 40, y + 34, "4 m", MUTED, 14, "Regular")
        lines = ["Uniform 4 m rod, 40 N weight 1 m from A",
                 "Moments about A: R_B × 4 = 60 × 2 + 40 × 1",
                 "R_B = 160 ÷ 4 = 40 N",
                 "Resolve vertically: R_A = 100 − 40 = 60 N"]
        f.text(360, 34, lines[0], WHITE, 18)
        if step >= 1:
            f.text(360, 370, lines[1], WHITE, 17)
        if step >= 2:
            f.text(360, 398, lines[2], MINT, 17)
        if step >= 3:
            f.text(360, 426, lines[3], MINT, 17)
        frames.append(f.done(loop_fade(t, 0.03, 0.96)))
    return frames, 110, 0.85


DIAGRAMS = {
    "trig_graphs": trig_graphs, "transformations": transformations, "cobweb": cobweb,
    "newton_raphson": newton_raphson, "trapezium": trapezium, "normal_curve": normal_curve,
    "pulley": pulley, "moments": moments,
}
