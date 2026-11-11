"""Drawing helpers shared by the diagram scripts (see make_diagrams.py).

Everything is drawn at 2x in final-pixel coordinates (720 x 450) and scaled down, which gives
smooth anti-aliased edges. Frames are saved as a looping GIF with one shared palette.
"""
import functools
import math
import os

from PIL import Image, ImageDraw, ImageEnhance, ImageFont

W, H, S = 720, 450, 2
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "app", "src", "main", "assets", "packs", "images")

BLACK = (0, 0, 0)
WHITE = (242, 243, 245)
MUTED = (150, 156, 170)
DIM = (62, 66, 78)
FAINT = (32, 34, 40)
MINT = (124, 243, 181)
BLUE = (138, 180, 255)
RED = (255, 122, 122)
YELLOW = (255, 209, 102)
PURPLE = (195, 166, 255)
ORANGE = (255, 170, 100)
GREEN = (126, 208, 120)
GREY = (165, 170, 182)
PINK = (255, 150, 210)

FONT_FILES = {
    "Regular": ["/usr/share/fonts/opentype/inter/Inter-Regular.otf", "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"],
    "SemiBold": ["/usr/share/fonts/opentype/inter/Inter-SemiBold.otf", "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"],
    "Bold": ["/usr/share/fonts/opentype/inter/Inter-Bold.otf", "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"],
    # Inter has no logic symbols (∧ ∨ ⊻ ¬), so text containing them uses DejaVu.
    "Symbol": ["/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"],
    "Mono": ["/usr/share/fonts/truetype/jetbrains-mono/JetBrainsMono-Regular.ttf",
             "/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf"],
}


@functools.lru_cache(None)
def font(size, weight="SemiBold"):
    for path in FONT_FILES[weight]:
        if os.path.exists(path):
            return ImageFont.truetype(path, int(size * S))
    return ImageFont.load_default()


# --- timing ---------------------------------------------------------------------------------

def ease(t):
    t = max(0.0, min(1.0, t))
    return t * t * (3 - 2 * t)


def window(t, a, b):
    """0 before a, 1 after b, eased in between."""
    return ease((t - a) / (b - a)) if b > a else float(t >= a)


def pulse(t, centre, width):
    """1 at `centre`, falling to 0 at ± width."""
    return max(0.0, 1 - abs(t - centre) / width)


def loop_fade(t, fade_in=0.05, fade_out=0.9):
    if t < fade_in:
        return ease(t / fade_in)
    if t > fade_out:
        return 1 - ease((t - fade_out) / (1 - fade_out))
    return 1.0


def fade(color, a):
    a = max(0.0, min(1.0, a))
    return tuple(int(c * a) for c in color)


def mix(c1, c2, a):
    a = max(0.0, min(1.0, a))
    return tuple(int(x + (y - x) * a) for x, y in zip(c1, c2))


def lerp(a, b, t):
    return a + (b - a) * t


def angles(n):
    return [2 * math.pi * k / n for k in range(n)]


# --- frame ----------------------------------------------------------------------------------

class Frame:
    def __init__(self):
        self.im = Image.new("RGB", (W * S, H * S), BLACK)
        self.d = ImageDraw.Draw(self.im)

    def circle(self, x, y, r, fill=None, outline=None, width=1):
        self.d.ellipse([(x - r) * S, (y - r) * S, (x + r) * S, (y + r) * S], fill=fill, outline=outline,
                       width=max(1, int(width * S)))

    def ellipse(self, x, y, rx, ry, fill=None, outline=None, width=1):
        self.d.ellipse([(x - rx) * S, (y - ry) * S, (x + rx) * S, (y + ry) * S], fill=fill, outline=outline,
                       width=max(1, int(width * S)))

    def rect(self, x0, y0, x1, y1, fill=None, outline=None, width=1, r=0):
        x0, x1 = min(x0, x1), max(x0, x1)
        y0, y1 = min(y0, y1), max(y0, y1)
        if r:
            self.d.rounded_rectangle([x0 * S, y0 * S, x1 * S, y1 * S], radius=r * S, fill=fill, outline=outline,
                                     width=max(1, int(width * S)))
        else:
            self.d.rectangle([x0 * S, y0 * S, x1 * S, y1 * S], fill=fill, outline=outline, width=max(1, int(width * S)))

    def poly(self, pts, fill=None, outline=None, width=1):
        self.d.polygon([(x * S, y * S) for x, y in pts], fill=fill, outline=outline, width=max(1, int(width * S)))

    def line(self, pts, color, width=2):
        if len(pts) >= 2:
            self.d.line([(x * S, y * S) for x, y in pts], fill=color, width=max(1, int(width * S)), joint="curve")

    def dashed(self, x0, y0, x1, y1, color, width=2, dash=8, gap=6):
        length = math.hypot(x1 - x0, y1 - y0)
        if length == 0:
            return
        ux, uy = (x1 - x0) / length, (y1 - y0) / length
        s = 0.0
        while s < length:
            e = min(length, s + dash)
            self.line([(x0 + ux * s, y0 + uy * s), (x0 + ux * e, y0 + uy * e)], color, width)
            s += dash + gap

    def text(self, x, y, s, color=WHITE, size=20, weight="SemiBold", anchor="mm"):
        if weight != "Mono" and any(ch in "∧∨⊻¬≡⊕∝" for ch in s):
            weight = "Symbol"
        self.d.text((x * S, y * S), s, fill=color, font=font(size, weight), anchor=anchor)

    def arrow(self, x0, y0, x1, y1, color, width=3, head=12):
        ang = math.atan2(y1 - y0, x1 - x0)
        if math.hypot(x1 - x0, y1 - y0) < 1:
            return
        bx, by = x1 - head * 0.8 * math.cos(ang), y1 - head * 0.8 * math.sin(ang)
        self.line([(x0, y0), (bx, by)], color, width)
        p1 = (x1 - head * math.cos(ang - 0.45), y1 - head * math.sin(ang - 0.45))
        p2 = (x1 - head * math.cos(ang + 0.45), y1 - head * math.sin(ang + 0.45))
        self.poly([(x1, y1), p1, p2], fill=color)

    def bolt(self, x, y, size, color, angle=0.0):
        shape = [(-0.15, -1), (0.35, -1), (0.05, -0.15), (0.4, -0.15), (-0.25, 1), (-0.05, 0.1), (-0.4, 0.1)]
        ca, sa = math.cos(angle), math.sin(angle)
        self.poly([(x + size * (px * ca - py * sa), y + size * (px * sa + py * ca)) for px, py in shape], fill=color)

    def box(self, x, y, w, h, label, color=BLUE, fill=None, size=18, text_color=None, r=8, width=2):
        """A labelled box centred on (x, y)."""
        self.rect(x - w / 2, y - h / 2, x + w / 2, y + h / 2, fill=fill or fade(color, 0.18), outline=color, width=width, r=r)
        if label:
            self.text(x, y, label, text_color or WHITE, size)

    def done(self, brightness=1.0):
        small = self.im.resize((W, H), Image.LANCZOS)
        if brightness < 1:
            small = ImageEnhance.Brightness(small).enhance(max(0.0, brightness))
        return small


class Axes:
    """Maps data coordinates into a plot box and draws simple labelled axes."""

    def __init__(self, f, x0, y0, x1, y1, xr, yr):
        self.f, self.x0, self.y0, self.x1, self.y1 = f, x0, y0, x1, y1
        self.xr, self.yr = xr, yr

    def px(self, x, y):
        X = self.x0 + (x - self.xr[0]) / (self.xr[1] - self.xr[0]) * (self.x1 - self.x0)
        Y = self.y1 - (y - self.yr[0]) / (self.yr[1] - self.yr[0]) * (self.y1 - self.y0)
        return X, Y

    def draw(self, xlabel="", ylabel="", color=MUTED, origin=(0, 0)):
        ox, oy = self.px(*origin)
        oy = min(max(oy, self.y0), self.y1)
        ox = min(max(ox, self.x0), self.x1)
        self.f.arrow(self.x0, oy, self.x1 + 10, oy, color, 2, 10)
        self.f.arrow(ox, self.y1, ox, self.y0 - 10, color, 2, 10)
        if xlabel:
            self.f.text(self.x1 + 6, oy + 18, xlabel, color, 16, "Regular", anchor="rm")
        if ylabel:
            self.f.text(ox + 8, self.y0 - 8, ylabel, color, 16, "Regular", anchor="lm")

    def curve(self, fn, color, width=3, x_from=None, x_to=None, steps=160, clip=True):
        a = self.xr[0] if x_from is None else x_from
        b = self.xr[1] if x_to is None else x_to
        pts = []
        for k in range(steps + 1):
            x = a + (b - a) * k / steps
            try:
                y = fn(x)
            except (ValueError, ZeroDivisionError, OverflowError):
                y = None
            if y is None or (clip and not (self.yr[0] - 1e-9 <= y <= self.yr[1] + 1e-9)):
                self.f.line(pts, color, width)
                pts = []
                continue
            pts.append(self.px(x, y))
        self.f.line(pts, color, width)

    def dot(self, x, y, color, r=6):
        X, Y = self.px(x, y)
        self.f.circle(X, Y, r, fill=color)


def save(name, frames, ms, colors=64, start_at=0.0):
    """Save frames as a looping GIF, optionally starting part-way through the loop."""
    start = int(start_at * len(frames))
    frames = frames[start:] + frames[:start]
    sample = Image.new("RGB", (W, H * 6))
    picks = frames[:: max(1, len(frames) // 6)][:6]
    for k, fr in enumerate(picks):
        sample.paste(fr, (0, H * k))
    palette = sample.quantize(colors=colors, method=Image.Quantize.MEDIANCUT)
    quantized = [fr.quantize(palette=palette, dither=Image.Dither.NONE) for fr in frames]
    os.makedirs(OUT, exist_ok=True)
    path = os.path.join(OUT, f"{name}.gif")
    quantized[0].save(path, save_all=True, append_images=quantized[1:], duration=ms, loop=0, optimize=True, disposal=1)
    return path
