#!/usr/bin/env python3
"""Draws the looping animated diagrams (GIFs) for the built-in sample packs.

Run from the scroll-revise folder:

    python3 tools/make_diagrams.py            # all of them
    python3 tools/make_diagrams.py osmosis    # just one

Needs Pillow and the Inter font (falls back to DejaVu Sans). Writes
app/src/main/assets/packs/images/<name>.gif. Each diagram is a function below; coordinates are
in final pixels (720 x 450) and everything is drawn at 2x then scaled down for smooth edges.
"""
import functools
import math
import os
import random
import sys

from PIL import Image, ImageDraw, ImageEnhance, ImageFont

W, H, S = 720, 450, 2
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "app", "src", "main", "assets", "packs", "images")

WHITE = (242, 243, 245)
MUTED = (150, 156, 170)
DIM = (62, 66, 78)
MINT = (124, 243, 181)
BLUE = (138, 180, 255)
RED = (255, 122, 122)
YELLOW = (255, 209, 102)
PURPLE = (195, 166, 255)
ORANGE = (255, 170, 100)
GREEN = (126, 208, 120)
GREY = (165, 170, 182)

FONT_FILES = {
    "Regular": ["/usr/share/fonts/opentype/inter/Inter-Regular.otf", "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"],
    "SemiBold": ["/usr/share/fonts/opentype/inter/Inter-SemiBold.otf", "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"],
    "Bold": ["/usr/share/fonts/opentype/inter/Inter-Bold.otf", "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"],
}


@functools.lru_cache(None)
def font(size, weight="SemiBold"):
    for path in FONT_FILES[weight]:
        if os.path.exists(path):
            return ImageFont.truetype(path, int(size * S))
    return ImageFont.load_default()


def ease(t):
    t = max(0.0, min(1.0, t))
    return t * t * (3 - 2 * t)


def window(t, a, b):
    """0 before a, 1 after b, eased in between."""
    return ease((t - a) / (b - a)) if b > a else float(t >= a)


def fade(color, a):
    a = max(0.0, min(1.0, a))
    return tuple(int(c * a) for c in color)


def mix(c1, c2, a):
    return tuple(int(x + (y - x) * a) for x, y in zip(c1, c2))


def lerp(a, b, t):
    return a + (b - a) * t


def angles(n):
    return [2 * math.pi * k / n for k in range(n)]


class Frame:
    def __init__(self):
        self.im = Image.new("RGB", (W * S, H * S), (0, 0, 0))
        self.d = ImageDraw.Draw(self.im)

    def circle(self, x, y, r, fill=None, outline=None, width=1):
        self.d.ellipse([(x - r) * S, (y - r) * S, (x + r) * S, (y + r) * S], fill=fill, outline=outline,
                       width=max(1, int(width * S)))

    def ellipse(self, x, y, rx, ry, fill=None, outline=None, width=1):
        self.d.ellipse([(x - rx) * S, (y - ry) * S, (x + rx) * S, (y + ry) * S], fill=fill, outline=outline,
                       width=max(1, int(width * S)))

    def rrect(self, x0, y0, x1, y1, r, fill=None, outline=None, width=1):
        self.d.rounded_rectangle([x0 * S, y0 * S, x1 * S, y1 * S], radius=r * S, fill=fill, outline=outline,
                                 width=max(1, int(width * S)))

    def poly(self, pts, fill=None, outline=None, width=1):
        self.d.polygon([(x * S, y * S) for x, y in pts], fill=fill, outline=outline, width=max(1, int(width * S)))

    def line(self, pts, color, width=2):
        self.d.line([(x * S, y * S) for x, y in pts], fill=color, width=max(1, int(width * S)), joint="curve")

    def text(self, x, y, s, color=WHITE, size=22, weight="SemiBold", anchor="mm"):
        self.d.text((x * S, y * S), s, fill=color, font=font(size, weight), anchor=anchor)

    def arrow(self, x0, y0, x1, y1, color, width=3, head=13):
        ang = math.atan2(y1 - y0, x1 - x0)
        bx, by = x1 - head * 0.8 * math.cos(ang), y1 - head * 0.8 * math.sin(ang)
        self.line([(x0, y0), (bx, by)], color, width)
        p1 = (x1 - head * math.cos(ang - 0.45), y1 - head * math.sin(ang - 0.45))
        p2 = (x1 - head * math.cos(ang + 0.45), y1 - head * math.sin(ang + 0.45))
        self.poly([(x1, y1), p1, p2], fill=color)

    def bolt(self, x, y, size, color, angle=0.0):
        """A little lightning bolt (energy) centred on x, y."""
        shape = [(-0.15, -1), (0.35, -1), (0.05, -0.15), (0.4, -0.15), (-0.25, 1), (-0.05, 0.1), (-0.4, 0.1)]
        ca, sa = math.cos(angle), math.sin(angle)
        pts = [(x + size * (px * ca - py * sa), y + size * (px * sa + py * ca)) for px, py in shape]
        self.poly(pts, fill=color)

    def done(self, brightness=1.0):
        small = self.im.resize((W, H), Image.LANCZOS)
        if brightness < 1:
            small = ImageEnhance.Brightness(small).enhance(max(0.0, brightness))
        return small


def loop_fade(t, fade_in=0.06, fade_out=0.9):
    """Brightness for diagrams that build up and then restart: fade in, hold, fade out."""
    if t < fade_in:
        return ease(t / fade_in)
    if t > fade_out:
        return 1 - ease((t - fade_out) / (1 - fade_out))
    return 1.0


# --- shared chemistry bits ------------------------------------------------------------------

def cluster(n, ball_r):
    """Centres for n balls of radius ball_r, packed into a rough circle (sunflower spiral), inside first."""
    golden = math.pi * (3 - math.sqrt(5))
    c = 1.08 * ball_r
    return [(c * math.sqrt(k + 0.4) * math.cos(k * golden), c * math.sqrt(k + 0.4) * math.sin(k * golden))
            for k in range(n)]


def nucleus(f, cx, cy, protons, neutrons, r=12, highlight=(), glow=0.0, seed=1):
    """Draws protons (red) and neutrons (grey). highlight: indices (into the drawn list) to ring.
    The list is ordered inside-out; the last `extra` balls are the outermost."""
    kinds = ["p"] * protons + ["n"] * neutrons
    random.Random(seed).shuffle(kinds)
    pos = cluster(len(kinds), r)
    order = sorted(range(len(kinds)), key=lambda k: -math.hypot(*pos[k]))  # draw outer first
    for k in order:
        x, y = cx + pos[k][0], cy + pos[k][1]
        if kinds[k] == "p":
            f.circle(x, y, r, fill=(150, 52, 52), outline=RED, width=2)
        else:
            f.circle(x, y, r, fill=(70, 73, 82), outline=GREY, width=2)
    for k in highlight:
        x, y = cx + pos[k][0], cy + pos[k][1]
        f.circle(x, y, r + 3 + 2 * glow, outline=YELLOW, width=3)
    return kinds, pos


def electron(f, x, y, color=BLUE, r=7, halo=0.0):
    if halo > 0:
        f.circle(x, y, r + 4 + 4 * halo, outline=fade(color, 0.5), width=2)
    f.circle(x, y, r, fill=color)


# --- Biology ---------------------------------------------------------------------------------

def cells():
    n, frames = 48, []
    for i in range(n):
        t = i / n
        f = Frame()
        # Animal cell: soft wobbling outline, nucleus with DNA inside.
        cx, cy = 180, 200
        pts = []
        for a in angles(140):
            wob = 5 * math.sin(3 * a + 2 * math.pi * t) + 3 * math.sin(5 * a - 2 * math.pi * t)
            pts.append((cx + (122 + wob) * math.cos(a), cy + (112 + wob) * math.sin(a)))
        f.poly(pts, fill=(12, 34, 25), outline=MINT, width=4)
        f.circle(cx + 8, cy - 4, 46, fill=(48, 36, 78), outline=PURPLE, width=3)
        for k in range(3):
            strand = [(cx + 8 - 30 + x, cy - 4 - 16 + k * 16 + 5 * math.sin(x / 6 + 2 * math.pi * t + k * 2))
                      for x in range(0, 61, 2)]
            f.line(strand, (220, 200, 255), 3)
        f.text(cx, 355, "Animal cell", WHITE, 24)
        f.text(cx, 387, "DNA inside a nucleus", MUTED, 19, "Regular")

        # Bacterium: capsule, loop of DNA, plasmids, waving tail. No nucleus.
        bx, by = 495, 200
        tail = [(bx + 138 + x, by + 11 * math.sin(x / 11 - 4 * math.pi * t) * min(1, x / 18)) for x in range(0, 66, 2)]
        f.line(tail, BLUE, 3)
        f.rrect(bx - 140, by - 72, bx + 140, by + 72, 72, fill=(13, 24, 46), outline=BLUE, width=4)
        rot = 2 * math.pi * t
        loop = [(bx - 22 + (48 + 5 * math.sin(9 * a + 2 * rot)) * math.cos(a),
                 by + (34 + 5 * math.sin(9 * a + 2 * rot)) * math.sin(a)) for a in angles(200)]
        f.poly(loop, outline=YELLOW, width=3)
        f.circle(bx + 78, by - 26, 12, outline=YELLOW, width=3)
        f.circle(bx + 86, by + 26, 9, outline=YELLOW, width=3)
        f.text(bx, 355, "Bacterium", WHITE, 24)
        f.text(bx, 387, "no nucleus: DNA loop + plasmids", MUTED, 19, "Regular")
        frames.append(f.done())
    return frames, 60


def mitochondria():
    n, frames = 48, []
    cx, cy, rx, ry = 360, 205, 205, 100
    rng = random.Random(3)
    inputs = [(rng.random(), rng.uniform(-60, 60), rng.choice(["g", "o"])) for _ in range(9)]
    for i in range(n):
        t = i / n
        f = Frame()
        glow = 0.5 + 0.5 * math.sin(2 * math.pi * t)
        f.ellipse(cx, cy, rx, ry, fill=mix((40, 22, 10), (70, 40, 14), glow * 0.5), outline=ORANGE, width=5)
        # Inner membrane folded into cristae: fingers from top and bottom, alternating.
        inner = []
        rx2, ry2, sp = rx - 20, ry - 18, 36
        for a in angles(900):
            x, y = rx2 * math.cos(a), ry2 * math.sin(a)
            if abs(x) < rx2 * 0.85:
                shift = 0 if y < 0 else sp
                bump = max(0.0, math.cos((x + shift) / sp * math.pi)) ** 10
                y *= 1 - 0.78 * bump
            inner.append((cx + x, cy + y))
        f.poly(inner, fill=(58, 32, 14), outline=(255, 196, 140), width=3)
        # Glucose (yellow) and oxygen (blue) flowing in from the left.
        for phase, dy, kind in inputs:
            p = (t + phase) % 1.0
            x = lerp(20, cx - rx + 70, p)
            y = cy + dy * (1 - p * 0.6)
            a = min(1.0, p * 5, (1 - p) * 4)
            if kind == "g":
                f.rrect(x - 8, y - 8, x + 8, y + 8, 3, fill=fade(YELLOW, a))
            else:
                f.circle(x, y, 8, fill=fade(BLUE, a))
        # Energy released on the right.
        for k in range(4):
            p = (t * 2 + k / 4) % 1.0
            ang = -0.6 + k * 0.4
            dist = rx + 10 + 70 * p
            x, y = cx + dist * math.cos(ang), cy + (ry + 10 + 70 * p) * math.sin(ang) * 0.9
            f.bolt(x, y, 16, fade(YELLOW, min(1.0, (1 - p) * 2.2)), angle=ang)
        f.text(110, 50, "glucose + oxygen", MUTED, 20, "Regular")
        f.text(620, 50, "energy", YELLOW, 22)
        f.text(cx, 360, "mitochondrion", WHITE, 24)
        f.text(cx, 392, "where aerobic respiration happens", MUTED, 19, "Regular")
        frames.append(f.done())
    return frames, 60


def ribosome():
    n, frames = 56, []
    path = [(360, 214), (360, 150), (330, 100), (270, 72), (200, 70), (140, 92), (110, 140)]
    seg = [math.dist(path[k], path[k + 1]) for k in range(len(path) - 1)]
    total = sum(seg)

    def along(s):
        s = max(0.0, min(total, s))
        for k, L in enumerate(seg):
            if s <= L:
                a = s / L
                return lerp(path[k][0], path[k + 1][0], a), lerp(path[k][1], path[k + 1][1], a)
            s -= L
        return path[-1]

    colors = [MINT, BLUE, YELLOW, PURPLE, RED, ORANGE]
    for i in range(n):
        t = i / n
        f = Frame()
        bright = loop_fade(t, 0.04, 0.9)
        # mRNA sliding through the ribosome.
        shift = (t * 0.88 * 4 * 16) % 64
        f.line([(30, 312), (690, 312)], (110, 116, 130), 4)
        for k in range(-1, 44):
            x = 30 + k * 16 - shift
            if 30 <= x <= 690:
                f.line([(x, 312), (x, 298)], colors[k % 4], 4)
        f.ellipse(360, 262, 98, 58, fill=(62, 52, 98), outline=PURPLE, width=3)
        f.ellipse(360, 336, 84, 30, fill=(50, 42, 80), outline=PURPLE, width=3)
        # Amino acids join one by one into a growing protein chain.
        grow = min(1.0, t / 0.86)
        length = grow * (total - 4)
        beads = int(length // 26) + 1
        pts = [along(length - j * 26) for j in range(beads)]
        if len(pts) > 1:
            f.line(pts, (150, 156, 170), 3)
        for j, (x, y) in enumerate(pts):
            f.circle(x, y, 11, fill=colors[j % len(colors)])
        f.text(520, 262, "ribosome", WHITE, 24, anchor="lm")
        f.text(590, 110, "protein chain", MINT, 21)
        f.text(360, 395, "mRNA: the instructions", MUTED, 19, "Regular")
        frames.append(f.done(bright))
    return frames, 70


def plant_cell():
    n, frames = 60, []
    x0, y0, x1, y1 = 150, 55, 570, 355
    # Chloroplasts stream round the cell, between vacuole and membrane.
    lane = [(200, 95), (520, 95), (530, 105), (530, 305), (520, 315), (200, 315), (190, 305), (190, 105)]
    seg = [math.dist(lane[k], lane[(k + 1) % len(lane)]) for k in range(len(lane))]
    total = sum(seg)

    def along(s):
        s %= total
        for k, L in enumerate(seg):
            if s <= L:
                a = s / L
                p, q = lane[k], lane[(k + 1) % len(lane)]
                return lerp(p[0], q[0], a), lerp(p[1], q[1], a)
            s -= L
        return lane[0]

    for i in range(n):
        t = i / n
        f = Frame()
        f.rrect(x0, y0, x1, y1, 34, fill=(10, 26, 12), outline=GREEN, width=14)
        f.rrect(x0 + 13, y0 + 13, x1 - 13, y1 - 13, 24, outline=MINT, width=2)
        pulse = 3 * math.sin(2 * math.pi * t)
        f.rrect(250 - pulse, 125 - pulse, 470 + pulse, 285 + pulse, 50, fill=(22, 38, 78), outline=BLUE, width=3)
        f.text(360, 205, "vacuole", BLUE, 22)
        for k in range(8):
            x, y = along(total * (k / 8 + t / 2))
            f.ellipse(x, y, 19, 11, fill=(46, 120, 50), outline=(150, 230, 140), width=2)
            for dx in (-8, 0, 8):
                f.line([(x + dx, y - 5), (x + dx, y + 5)], (20, 70, 24), 2)
        f.line([(118, 120), (150, 132)], MUTED, 2)
        f.text(75, 112, "cell wall", GREEN, 21)
        f.line([(600, 205), (548, 205)], MUTED, 2)
        f.text(650, 205, "chloroplast", (150, 230, 140), 19)
        f.text(360, 400, "Only in plant cells: wall, chloroplasts, permanent vacuole", MUTED, 18, "Regular")
        frames.append(f.done())
    return frames, 60


def membrane():
    n, frames = 60, []
    rng = random.Random(5)
    small = [(rng.uniform(80, 360), k / 6) for k in range(6)]
    big = [(rng.uniform(90, 350), k / 3 + 0.15) for k in range(3)]
    for i in range(n):
        t = i / n
        f = Frame()
        f.rrect(352, 50, 720, 380, 0, fill=(10, 30, 22))
        f.rrect(226, 50, 262, 380, 0, fill=(36, 80, 38), outline=GREEN, width=2)
        for y in range(56, 380, 22):
            f.line([(230, y), (258, y + 14)], (90, 160, 90), 2)
        for y in range(56, 382, 15):
            f.circle(322, y, 5.5, fill=MINT)
            f.circle(342, y, 5.5, fill=MINT)
            f.line([(327, y), (337, y)], fade(MINT, 0.5), 2)
        for y, phase in small:  # small particles pass through both
            p = (t + phase) % 1.0
            x = lerp(30, 640, p)
            a = min(1.0, p * 6, (1 - p) * 6)
            f.circle(x, y + 10 * math.sin(p * 7), 7, fill=fade(BLUE, a))
        for y, phase in big:  # big ones get through the wall but bounce off the membrane
            p = (t + phase) % 1.0
            x = lerp(40, 298, 1 - abs(1 - 2 * p))
            a = min(1.0, p * 6, (1 - p) * 6)
            f.circle(x, y, 12, fill=fade(RED, a))
        f.text(244, 28, "cell wall", GREEN, 20)
        f.text(372, 28, "membrane", MINT, 20, anchor="lm")
        f.text(150, 412, "wall: strength and support", MUTED, 18, "Regular")
        f.text(510, 412, "membrane: controls what gets in", MUTED, 18, "Regular")
        f.text(560, 215, "inside the cell", fade(MINT, 0.7), 19, "Regular")
        frames.append(f.done())
    return frames, 60


def diffusion():
    n, frames = 64, []
    rng = random.Random(7)
    parts = []
    for _ in range(46):
        start = (rng.uniform(78, 220), rng.uniform(68, 312))
        end = (rng.uniform(78, 642), rng.uniform(68, 312))
        parts.append((start, end, rng.uniform(0, 6.28), rng.uniform(2, 4)))
    for i in range(n):
        t = i / n
        f = Frame()
        bright = loop_fade(t, 0.05, 0.88)
        f.rrect(60, 50, 660, 330, 18, outline=DIM, width=3)
        p = window(t, 0.08, 0.75)
        for (sx, sy), (ex, ey), ph, fr in parts:
            x = lerp(sx, ex, p) + 3 * math.sin(fr * 2 * math.pi * t + ph)
            y = lerp(sy, ey, p) + 3 * math.cos(fr * 2 * math.pi * t + ph)
            f.circle(x, y, 7, fill=MINT)
        f.text(150, 395, "high concentration", WHITE, 20)
        f.arrow(262, 395, 452, 395, YELLOW, 4, 16)
        f.text(565, 395, "low concentration", WHITE, 20)
        f.text(360, 430, "particles spread out until they're even", MUTED, 18, "Regular")
        frames.append(f.done(bright))
    return frames, 65


def osmosis():
    n, frames = 64, []
    rng = random.Random(11)
    left_water = [(rng.uniform(80, 340), rng.uniform(0, 1), rng.uniform(0, 6.28)) for _ in range(26)]
    right_water = [(rng.uniform(380, 640), rng.uniform(0, 1), rng.uniform(0, 6.28)) for _ in range(12)]
    left_sugar = [(rng.uniform(90, 330), rng.uniform(0.2, 0.9), rng.uniform(0, 6.28)) for _ in range(3)]
    right_sugar = [(rng.uniform(390, 630), rng.uniform(0.15, 0.95), rng.uniform(0, 6.28)) for _ in range(9)]
    crossers = [(rng.uniform(0.25, 0.9), k / 7) for k in range(7)]
    for i in range(n):
        t = i / n
        f = Frame()
        bright = loop_fade(t, 0.05, 0.9)
        p = window(t, 0.08, 0.82)
        top_l, top_r = lerp(125, 165, p), lerp(125, 85, p)
        bottom = 330
        f.rrect(60, 60, 660, bottom + 12, 16, outline=DIM, width=3)
        f.rrect(66, top_l, 357, bottom + 6, 6, fill=(18, 36, 76))
        f.rrect(363, top_r, 654, bottom + 6, 6, fill=(18, 36, 76))

        def place(items, top, r, color):
            for x, depth, ph in items:
                y = lerp(top + r + 6, bottom - r, depth)
                f.circle(x + 3 * math.sin(2 * math.pi * t * 2 + ph), y + 3 * math.cos(2 * math.pi * t * 2 + ph), r, fill=color)

        place(left_water, top_l, 5, BLUE)
        place(right_water, top_r, 5, BLUE)
        place(left_sugar, top_l, 13, ORANGE)
        place(right_sugar, top_r, 13, ORANGE)
        for depth, phase in crossers:  # water crossing to the concentrated side
            q = (t * 2 + phase) % 1.0
            x = lerp(300, 420, q)
            y = lerp(max(top_l, top_r) + 20, bottom - 10, depth)
            f.circle(x, y, 5, fill=fade((190, 215, 255), min(1.0, q * 5, (1 - q) * 5)))
        for y in range(62, bottom + 10, 18):
            f.line([(360, y), (360, y + 9)], PURPLE, 4)
        f.text(360, 33, "partially permeable membrane", PURPLE, 19)
        f.text(210, 372, "dilute", WHITE, 22)
        f.text(510, 372, "concentrated", WHITE, 22)
        f.text(210, 400, "lots of water", MUTED, 18, "Regular")
        f.text(510, 400, "lots of dissolved sugar", MUTED, 18, "Regular")
        f.text(360, 432, "water moves into the concentrated side", BLUE, 18)
        frames.append(f.done(bright))
    return frames, 65


def active_transport():
    n, frames = 64, []
    rng = random.Random(13)
    soil = [(rng.uniform(70, 560), rng.uniform(70, 160), rng.uniform(0, 6.28)) for _ in range(4)]
    cell = [(rng.uniform(70, 590), rng.uniform(285, 370), rng.uniform(0, 6.28)) for _ in range(17)]
    for i in range(n):
        t = i / n
        f = Frame()
        f.rrect(0, 252, 720, 390, 0, fill=(10, 30, 22))
        for x in range(10, 715, 18):
            if 326 <= x <= 394:
                continue
            f.circle(x, 202, 6, fill=fade(MINT, 0.8))
            f.circle(x, 242, 6, fill=fade(MINT, 0.8))
            f.line([(x, 208), (x, 236)], fade(MINT, 0.35), 2)
        f.rrect(330, 186, 390, 258, 14, fill=(64, 42, 100), outline=PURPLE, width=3)
        for x, y, ph in soil + cell:
            f.circle(x + 4 * math.sin(2 * math.pi * t + ph), y + 4 * math.cos(2 * math.pi * t * 2 + ph), 8, fill=ORANGE)
        # One ion carried in, against the gradient, using energy.
        if t < 0.35:
            q = ease(t / 0.35)
            x, y = lerp(180, 360, q), lerp(100, 160, q)
            a = min(1.0, t / 0.08)
        elif t < 0.5:
            x, y, a = 360, lerp(160, 222, ease((t - 0.35) / 0.15)), 1.0
        elif t < 0.75:
            q = ease((t - 0.5) / 0.25)
            x, y, a = lerp(360, 470, q), lerp(222, 318, q), 1.0
        else:
            x, y, a = 470, 318, 1 - ease((t - 0.82) / 0.18)
        f.circle(x, y, 10, fill=fade(YELLOW, a), outline=fade(WHITE, a), width=2)
        flash = max(0.0, 1 - abs(t - 0.42) / 0.1)
        if flash > 0:
            f.bolt(430, 200, 22 + 6 * flash, fade(YELLOW, flash), angle=0.3)
            f.text(470, 168, "energy from respiration", fade(YELLOW, flash), 19, anchor="lm")
        f.text(20, 36, "soil water: few mineral ions (low)", MUTED, 19, "Regular", anchor="lm")
        f.text(20, 418, "root hair cell: lots of ions (high)", MINT, 19, "Regular", anchor="lm")
        f.arrow(660, 90, 660, 350, fade(WHITE, 0.8), 3, 14)
        f.text(660, 66, "low", WHITE, 18)
        f.text(660, 372, "high", WHITE, 18)
        frames.append(f.done())
    return frames, 65


def magnification():
    n, frames = 64, []
    for i in range(n):
        t = i / n
        f = Frame()
        bright = loop_fade(t, 0.04, 0.9)
        f.text(360, 34, "magnification = image size ÷ real size", WHITE, 22)
        f.circle(110, 210, 5, fill=(12, 40, 28), outline=MINT, width=2)
        f.text(110, 252, "real", WHITE, 20)
        f.text(110, 278, "0.05 mm", MUTED, 18, "Regular")
        f.arrow(150, 210, 268, 210, fade(WHITE, 0.8), 3, 14)
        g = window(t, 0.12, 0.58)
        r = lerp(5, 135, g)
        cx, cy = 470, 212
        f.circle(cx, cy, r, fill=(12, 40, 28), outline=MINT, width=max(2, 4 * g))
        if r > 20:
            f.circle(cx + r * 0.15, cy - r * 0.1, r * 0.32, fill=(48, 36, 78), outline=PURPLE, width=max(1, 3 * g))
        shown = window(t, 0.58, 0.68)
        f.text(cx, 375, "image: 5 mm", fade(WHITE, shown), 20)
        f.text(209, 190, "×100", fade(MINT, shown), 22)
        f.text(360, 420, "5 ÷ 0.05 = 100, so ×100", fade(MINT, window(t, 0.66, 0.76)), 22)
        frames.append(f.done(bright))
    return frames, 65


# --- Chemistry -------------------------------------------------------------------------------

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
        legend = [(RED, (150, 52, 52), "proton"), (GREY, (70, 73, 82), "neutron"), (BLUE, BLUE, "electron")]
        for k, (outline, fill, name) in enumerate(legend):
            x = 190 + k * 150
            f.circle(x, 400, 9, fill=fill, outline=outline, width=2)
            f.text(x + 18, 400, name, WHITE, 19, "Regular", anchor="lm")
        f.text(600, 120, "shells", MUTED, 19, "Regular")
        f.line([(565, 128), (492, 160)], DIM, 2)
        f.text(130, 120, "nucleus", MUTED, 19, "Regular")
        f.line([(168, 128), (330, 188)], DIM, 2)
        frames.append(f.done())
    return frames, 60


def charges():
    n, frames = 64, []
    items = [(170, RED, (110, 38, 38), "+", "proton", "+1"),
             (360, GREY, (60, 62, 70), "0", "neutron", "0"),
             (550, BLUE, (26, 44, 88), "−", "electron", "−1")]
    for i in range(n):
        t = i / n
        f = Frame()
        bright = loop_fade(t, 0.03, 0.92)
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
        frames.append(f.done(bright))
    return frames, 65


def atomic_number():
    n, frames = 64, []
    for i in range(n):
        t = i / n
        f = Frame()
        bright = loop_fade(t, 0.03, 0.92)
        count = min(6, int(window(t, 0.06, 0.6) * 6 + 0.0001))
        kinds = ["p"] * 6 + ["n"] * 6
        random.Random(4).shuffle(kinds)
        protons = [k for k, kind in enumerate(kinds) if kind == "p"]
        nucleus(f, 220, 190, 6, 6, r=15, highlight=protons[:count], seed=4)
        f.text(220, 320, f"protons: {count}", WHITE, 26)
        done = window(t, 0.6, 0.7)
        f.rrect(440, 95, 610, 285, 18, fill=(14, 36, 26), outline=MINT, width=4)
        f.text(462, 126, "6", mix(WHITE, YELLOW, done), 28, anchor="lm")
        f.text(525, 200, "C", WHITE, 78, "Bold")
        f.text(525, 262, "carbon", MUTED, 19, "Regular")
        f.text(360, 395, "atomic number = number of protons = 6", fade(MINT, done), 22)
        frames.append(f.done(bright))
    return frames, 65


def mass_number():
    n, frames = 64, []
    for i in range(n):
        t = i / n
        f = Frame()
        bright = loop_fade(t, 0.03, 0.92)
        a1, a2, a3 = window(t, 0.08, 0.18), window(t, 0.36, 0.46), window(t, 0.64, 0.74)
        f.rrect(250, 70, 420, 300, 18, fill=(16, 26, 48), outline=BLUE, width=4)
        f.text(272, 104, "23", mix(WHITE, YELLOW, a1), 30, anchor="lm")
        f.text(335, 190, "Na", WHITE, 68, "Bold")
        f.text(272, 268, "11", mix(WHITE, YELLOW, a2), 30, anchor="lm")
        if a1 > 0.02:
            f.line([(318, 104), (448, 104)], fade(MUTED, a1), 2)
        f.text(460, 96, "mass number", fade(WHITE, a1), 22, anchor="lm")
        f.text(460, 122, "protons + neutrons", fade(MUTED, a1), 18, "Regular", anchor="lm")
        if a2 > 0.02:
            f.line([(318, 268), (448, 268)], fade(MUTED, a2), 2)
        f.text(460, 260, "atomic number", fade(WHITE, a2), 22, anchor="lm")
        f.text(460, 286, "protons", fade(MUTED, a2), 18, "Regular", anchor="lm")
        f.text(335, 375, "neutrons = 23 − 11 = 12", fade(MINT, a3), 28)
        frames.append(f.done(bright))
    return frames, 65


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
        # Make sure the two outermost balls are neutrons: they're the "extra" two.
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
    return frames, 60


def shell_slots(counts):
    out = []
    for shell, c in enumerate(counts):
        for k in range(c):
            out.append((shell, k, c))
    return out


def shells():
    n, frames = 72, []
    cx, cy, radii = 250, 212, [58, 102, 146]
    slots = shell_slots([2, 8, 1])
    for i in range(n):
        t = i / n
        f = Frame()
        bright = loop_fade(t, 0.03, 0.92)
        shown = min(11, int(window(t, 0.05, 0.62) * 11 + 0.0001))
        for r in radii:
            f.circle(cx, cy, r, outline=DIM, width=2)
        f.circle(cx, cy, 24, fill=(150, 52, 52), outline=RED, width=2)
        f.text(cx, cy, "Na", WHITE, 18, "Bold")
        spin = 2 * math.pi * t * 0.5
        for idx, (shell, k, c) in enumerate(slots[:shown]):
            a = 2 * math.pi * k / c + (spin if shell % 2 == 0 else -spin) - math.pi / 2
            newest = idx == shown - 1 and shown < 11
            electron(f, cx + radii[shell] * math.cos(a), cy + radii[shell] * math.sin(a),
                     MINT if shell == 2 else BLUE, 7, halo=1.0 if newest else 0.0)
        counts = [min(2, shown), min(8, max(0, shown - 2)), min(1, max(0, shown - 10))]
        full = [2, 8, 1]
        f.text(560, 120, "sodium: 11 electrons", WHITE, 22)
        parts = []
        for s in range(3):
            if counts[s] > 0:
                parts.append((str(counts[s]), WHITE if counts[s] == full[s] else MUTED))
        x = 520
        for k, (s, color) in enumerate(parts):
            if k:
                f.text(x, 212, ",", MUTED, 40, "Bold", anchor="lm")
                x += 22
            f.text(x, 212, s, MINT if (k == 2) else color, 46, "Bold", anchor="lm")
            x += 34
        f.text(560, 275, "fill from the inside out:", MUTED, 18, "Regular")
        f.text(560, 302, "2, then 8, then 8", MUTED, 18, "Regular")
        frames.append(f.done(bright))
    return frames, 70


def groups():
    n, frames = 60, []
    atoms = [(130, "Li", [2, 1], "2,1"), (355, "Na", [2, 8, 1], "2,8,1"), (585, "K", [2, 8, 8, 1], "2,8,8,1")]
    for i in range(n):
        t = i / n
        f = Frame()
        glow = 0.5 + 0.5 * math.sin(2 * math.pi * t * 2)
        f.text(360, 34, "Group 1: one electron in the outer shell", MINT, 21)
        for cx, sym, counts, label in atoms:
            cy = 195
            radii = [26 + 22 * k for k in range(len(counts))]
            for r in radii:
                f.circle(cx, cy, r, outline=DIM, width=2)
            f.circle(cx, cy, 13, fill=(150, 52, 52), outline=RED, width=2)
            for s, c in enumerate(counts):
                spin = 2 * math.pi * t * (1 if s % 2 == 0 else -1)
                for k in range(c):
                    a = 2 * math.pi * k / c + spin - math.pi / 2
                    x, y = cx + radii[s] * math.cos(a), cy + radii[s] * math.sin(a)
                    if s == len(counts) - 1:
                        electron(f, x, y, MINT, 6, halo=glow)
                    else:
                        electron(f, x, y, fade(BLUE, 0.7), 5)
            f.text(cx, 330, sym, WHITE, 28, "Bold")
            f.text(cx, 364, label, MUTED, 19, "Regular")
        frames.append(f.done())
    return frames, 60


def noble_gas():
    n, frames = 64, []
    cx, cy = 280, 205
    for i in range(n):
        t = i / n
        f = Frame()
        glow = 0.5 + 0.5 * math.sin(2 * math.pi * t * 2)
        f.circle(cx, cy, 52, outline=DIM, width=2)
        f.circle(cx, cy, 108, outline=fade(MINT, 0.35 + 0.35 * glow), width=3)
        f.circle(cx, cy, 20, fill=(150, 52, 52), outline=RED, width=2)
        f.text(cx, cy, "Ne", WHITE, 15, "Bold")
        for k in range(2):
            a = 2 * math.pi * (t + k / 2)
            electron(f, cx + 52 * math.cos(a), cy + 52 * math.sin(a), fade(BLUE, 0.8), 6)
        for k in range(8):
            a = 2 * math.pi * (-t / 2 + k / 8)
            electron(f, cx + 108 * math.cos(a), cy + 108 * math.sin(a), MINT, 7, halo=glow * 0.6)
        # Another atom comes close and just bounces off.
        if t < 0.45:
            q = ease(t / 0.45)
            x, y = lerp(700, 412, q), lerp(110, 168, q)
        else:
            q = ease((t - 0.45) / 0.45)
            x, y = lerp(412, 700, q), lerp(168, 330, q)
        a = min(1.0, t / 0.08, (1 - t) / 0.08)
        f.circle(x, y, 16, fill=fade((90, 70, 20), a), outline=fade(YELLOW, a), width=3)
        bump = max(0.0, 1 - abs(t - 0.45) / 0.12)
        if bump > 0:
            f.text(470, 128, "no reaction", fade(YELLOW, bump), 20, anchor="lm")
        f.text(cx, 355, "neon: 2,8", WHITE, 24)
        f.text(cx, 386, "outer shell full, so it doesn't react", MINT, 19, "Regular")
        frames.append(f.done())
    return frames, 60


DIAGRAMS = {
    "cells": cells, "mitochondria": mitochondria, "ribosome": ribosome, "plant_cell": plant_cell,
    "membrane": membrane, "diffusion": diffusion, "osmosis": osmosis, "active_transport": active_transport,
    "magnification": magnification, "atom": atom, "charges": charges, "atomic_number": atomic_number,
    "mass_number": mass_number, "isotopes": isotopes, "shells": shells, "groups": groups, "noble_gas": noble_gas,
}

# Diagrams that build up and restart start the GIF here, with everything showing, so the first frame
# (what you see straight away, and all that very old phones show) is the complete diagram.
START_AT = {
    "ribosome": 0.87, "diffusion": 0.8, "osmosis": 0.86, "magnification": 0.8, "charges": 0.8,
    "atomic_number": 0.8, "mass_number": 0.8, "shells": 0.8,
}


COLORS = 72


def save(name, frames, ms):
    sample = Image.new("RGB", (W, H * 6))
    picks = frames[:: max(1, len(frames) // 6)][:6]
    for k, fr in enumerate(picks):
        sample.paste(fr, (0, H * k))
    palette = sample.quantize(colors=COLORS, method=Image.Quantize.MEDIANCUT)
    quantized = [fr.quantize(palette=palette, dither=Image.Dither.NONE) for fr in frames]
    path = os.path.join(OUT, f"{name}.gif")
    quantized[0].save(path, save_all=True, append_images=quantized[1:], duration=ms, loop=0, optimize=True, disposal=1)
    return path


def main():
    os.makedirs(OUT, exist_ok=True)
    names = sys.argv[1:] or list(DIAGRAMS)
    for name in names:
        frames, ms = DIAGRAMS[name]()
        start = int(START_AT.get(name, 0.0) * len(frames))
        path = save(name, frames[start:] + frames[:start], ms)
        print(f"{name:18s} {len(frames)} frames  {os.path.getsize(path) // 1024} KB")


if __name__ == "__main__":
    main()
