"""Animated diagrams for Computer Science (H446)."""
import math

from diagramkit import (BLUE, DIM, FAINT, GREEN, GREY, MINT, MUTED, ORANGE, PINK, PURPLE, RED, WHITE, YELLOW,
                        Axes, Frame, ease, fade, lerp, loop_fade, mix, pulse, window)


def fde_cycle():
    n, frames = 96, []
    steps = [
        ("FETCH", "The address in the PC is copied to the MAR"),
        ("FETCH", "The PC is incremented"),
        ("FETCH", "The address goes along the address bus; read signal on the control bus"),
        ("FETCH", "The instruction comes back along the data bus into the MDR"),
        ("FETCH", "The instruction is copied from the MDR to the CIR"),
        ("DECODE", "The control unit decodes the instruction in the CIR"),
        ("EXECUTE", "The instruction is carried out (here: the ALU adds to the ACC)"),
        ("", ""),
    ]
    pos = {"PC": (90, 120), "MAR": (230, 120), "MDR": (230, 220), "CIR": (90, 220), "CU": (90, 320), "ACC": (230, 320)}
    for i in range(n):
        t = i / n
        step = min(7, int(t * 8))
        local = t * 8 - step
        f = Frame()
        f.rect(20, 60, 400, 380, outline=DIM, width=2, r=14)
        f.text(40, 75, "CPU", MUTED, 16, anchor="lm")
        f.rect(560, 60, 700, 380, outline=DIM, width=2, r=14)
        f.text(630, 80, "Memory", MUTED, 16)
        for k, (addr, val) in enumerate([("19", "LDA 30"), ("20", "ADD 31"), ("21", "STA 30"), ("22", "HLT")]):
            y = 120 + k * 60
            hot = addr == "20" and step in (2, 3)
            f.rect(575, y - 20, 685, y + 20, fill=fade(YELLOW, 0.25) if hot else None, outline=YELLOW if hot else DIM, width=2, r=6)
            f.text(590, y, addr, MUTED, 15, "Mono", anchor="lm")
            f.text(625, y, val, WHITE, 15, "Mono", anchor="lm")
        # buses
        bus = [("address bus", 150, step == 2), ("data bus", 230, step == 3), ("control bus", 310, step == 2)]
        for name, y, active in bus:
            f.line([(400, y), (560, y)], YELLOW if active else DIM, 5 if active else 3)
            f.text(480, y - 14, name, YELLOW if active else MUTED, 14, "Regular")
        pc = "20" if step < 1 or (step == 1 and local < 0.5) else "21"
        values = {"PC": pc, "MAR": "20" if step >= 1 or local > 0.7 else "–",
                  "MDR": "ADD 31" if step >= 4 or (step == 3 and local > 0.7) else "–",
                  "CIR": "ADD 31" if step >= 5 or (step == 4 and local > 0.7) else "–",
                  "CU": "decode" if step >= 5 else "", "ACC": "7 + 5 = 12" if step >= 6 and local > 0.4 else "7"}
        highlight = {0: ["PC", "MAR"], 1: ["PC"], 2: ["MAR"], 3: ["MDR"], 4: ["MDR", "CIR"], 5: ["CIR", "CU"], 6: ["ACC"]}.get(step, [])
        for name, (x, y) in pos.items():
            hot = name in highlight
            f.box(x, y, 120, 54, None, MINT if hot else BLUE, fill=fade(MINT, 0.22) if hot else fade(BLUE, 0.1))
            f.text(x, y - 13, name, MINT if hot else MUTED, 14)
            f.text(x, y + 9, values[name], WHITE, 16, "Mono")
        # moving token
        moves = {0: ("20", pos["PC"], pos["MAR"]), 2: ("20", (400, 150), (560, 150)),
                 3: ("ADD 31", (560, 230), (290, 220)), 4: ("ADD 31", pos["MDR"], pos["CIR"])}
        if step in moves:
            label, a, b = moves[step]
            q = ease(local)
            x, y = lerp(a[0], b[0], q), lerp(a[1], b[1], q)
            f.rect(x - 34, y - 12, x + 34, y + 12, fill=fade(YELLOW, 0.9), r=6)
            f.text(x, y, label, (20, 20, 20), 14, "Mono")
        stage, caption = steps[step]
        if stage:
            f.text(360, 28, stage, {"FETCH": YELLOW, "DECODE": BLUE, "EXECUTE": MINT}[stage], 24, "Bold")
            f.text(360, 418, caption, WHITE, 17, "Regular")
        frames.append(f.done(loop_fade(t, 0.02, 0.95)))
    return frames, 110, 0.3


def pipelining():
    n, frames = 64, []
    cols, rows = 6, 4
    x0, y0, cw, ch = 170, 90, 82, 60
    colors = {"F": YELLOW, "D": BLUE, "E": MINT}
    for i in range(n):
        t = i / n
        clock = window(t, 0.05, 0.8) * cols
        f = Frame()
        f.text(360, 30, "Pipelining: fetch, decode and execute overlap", WHITE, 21)
        for c in range(cols):
            f.text(x0 + c * cw + cw / 2, y0 - 22, f"t{c + 1}", MUTED, 16)
        for r in range(rows):
            f.text(x0 - 20, y0 + r * ch + ch / 2, f"Instruction {r + 1}", MUTED, 16, "Regular", anchor="rm")
            for k, stage in enumerate("FDE"):
                c = r + k
                if c < cols and clock > c:
                    a = min(1.0, (clock - c) * 2)
                    x, y = x0 + c * cw, y0 + r * ch
                    f.rect(x + 4, y + 6, x + cw - 4, y + ch - 6, fill=fade(colors[stage], 0.3 * a), outline=fade(colors[stage], a), width=2, r=8)
                    f.text(x + cw / 2, y + ch / 2, stage, fade(WHITE, a), 20, "Bold")
        cx = x0 + min(clock, cols) * cw
        f.line([(cx, y0 - 8), (cx, y0 + rows * ch + 6)], fade(PINK, 0.8), 2)
        if t > 0.8:
            f.text(360, 370, "4 instructions in 6 steps instead of 12", MINT, 19)
        f.text(250, 410, "F = fetch", YELLOW, 16, "Regular")
        f.text(360, 410, "D = decode", BLUE, 16, "Regular")
        f.text(480, 410, "E = execute", MINT, 16, "Regular")
        frames.append(f.done(loop_fade(t, 0.03, 0.93)))
    return frames, 90, 0.85


def compilation():
    n, frames = 80, []
    stages = ["Lexical analysis", "Syntax analysis", "Code generation", "Optimisation"]
    for i in range(n):
        t = i / n
        stage = min(3, int(window(t, 0.04, 0.9) * 4.0))
        f = Frame()
        f.text(30, 30, "Source:", MUTED, 16, "Regular", anchor="lm")
        f.text(100, 30, "total = total + x   // add x", WHITE, 17, "Mono", anchor="lm")
        for k, name in enumerate(stages):
            x = 95 + k * 177
            on = k <= stage
            f.box(x, 85, 160, 40, name, MINT if k == stage else (BLUE if on else DIM), size=15)
            if k < 3:
                f.arrow(x + 82, 85, x + 95, 85, MUTED, 2, 8)
        if stage == 0:
            f.text(360, 140, "Comments and spaces removed; code split into tokens", MUTED, 16, "Regular")
            for k, (tok, kind) in enumerate([("total", "identifier"), ("=", "operator"), ("total", "identifier"), ("+", "operator"), ("x", "identifier")]):
                x = 120 + k * 120
                f.box(x, 230, 100, 46, tok, PURPLE if kind == "identifier" else ORANGE, size=18)
                f.text(x, 270, kind, MUTED, 13, "Regular")
            f.text(360, 330, "Symbol table: total, x", PURPLE, 17)
        elif stage == 1:
            f.text(360, 140, "Tokens checked against the grammar; abstract syntax tree built", MUTED, 16, "Regular")
            nodes = {"=": (360, 190), "total": (260, 270), "+": (460, 270), "total ": (400, 350), "x": (520, 350)}
            for a, b in [("=", "total"), ("=", "+"), ("+", "total "), ("+", "x")]:
                f.line([nodes[a], nodes[b]], MUTED, 2)
            for name, (x, y) in nodes.items():
                f.circle(x, y, 28, fill=(28, 30, 40), outline=MINT if name.strip() in "=+" else PURPLE, width=2)
                f.text(x, y, name.strip(), WHITE, 18)
        elif stage == 2:
            f.text(360, 140, "The tree is turned into object (machine) code", MUTED, 16, "Regular")
            for k, line in enumerate(["LDA total", "ADD x", "STA total"]):
                f.text(300, 200 + k * 45, line, MINT, 22, "Mono", anchor="lm")
        else:
            f.text(360, 140, "Code made faster / smaller, e.g. redundant instructions removed", MUTED, 16, "Regular")
            for k, (line, keep) in enumerate([("LDA total", True), ("STA total", False), ("LDA total", False), ("ADD x", True), ("STA total", True)]):
                y = 190 + k * 40
                f.text(300, y, line, MINT if keep else fade(RED, 0.8), 20, "Mono", anchor="lm")
                if not keep:
                    f.line([(292, y), (450, y)], RED, 2)
        frames.append(f.done(loop_fade(t, 0.02, 0.95)))
    return frames, 120, 0.1


def _key(f, x, y, color, s=1.0):
    f.circle(x, y, 9 * s, outline=color, width=4 * s)
    f.line([(x + 9 * s, y), (x + 32 * s, y)], color, 4 * s)
    f.line([(x + 24 * s, y), (x + 24 * s, y + 8 * s)], color, 4 * s)
    f.line([(x + 31 * s, y), (x + 31 * s, y + 8 * s)], color, 4 * s)


def _person(f, x, y, name, color):
    f.circle(x, y - 40, 20, fill=fade(color, 0.3), outline=color, width=3)
    f.poly([(x - 34, y + 20), (x + 34, y + 20), (x + 24, y - 14), (x - 24, y - 14)], fill=fade(color, 0.3), outline=color, width=3)
    f.text(x, y + 42, name, WHITE, 20)


def asymmetric():
    n, frames = 80, []
    for i in range(n):
        t = i / n
        f = Frame()
        _person(f, 110, 210, "Alice", BLUE)
        _person(f, 610, 210, "Bob", PINK)
        f.text(610, 290, "public key", MINT, 15, "Regular")
        _key(f, 590, 315, MINT, 0.9)
        f.text(610, 345, "private key (secret)", RED, 15, "Regular")
        _key(f, 590, 370, RED, 0.9)
        phase = int(window(t, 0.03, 0.92) * 4.999)
        q = (window(t, 0.03, 0.92) * 5) % 1
        if phase == 0:
            x = lerp(590, 150, ease(q))
            _key(f, x, 120, MINT)
            f.text(360, 60, "1. Bob shares his public key with anyone", WHITE, 19)
        elif phase == 1:
            _key(f, 150, 120, MINT)
            f.rect(170, 100, 290, 140, fill=fade(WHITE, 0.15), outline=WHITE, width=2, r=6)
            f.text(230, 120, "Hi Bob!", WHITE, 17)
            f.text(360, 60, "2. Alice encrypts her message with Bob's PUBLIC key", WHITE, 19)
        elif phase == 2:
            x = lerp(230, 500, ease(q))
            f.rect(x - 60, 100, x + 60, 140, fill=fade(YELLOW, 0.2), outline=YELLOW, width=2, r=6)
            f.text(x, 120, "x9#Lq!2", YELLOW, 17, "Mono")
            f.text(360, 60, "3. The scrambled message is sent — useless if intercepted", WHITE, 19)
        elif phase == 3:
            f.rect(440, 100, 560, 140, fill=fade(YELLOW, 0.2), outline=YELLOW, width=2, r=6)
            f.text(500, 120, "x9#Lq!2", YELLOW, 17, "Mono")
            _key(f, lerp(590, 470, ease(q)), lerp(370, 165, ease(q)), RED)
            f.text(360, 60, "4. Only Bob's PRIVATE key can decrypt it", WHITE, 19)
        else:
            f.rect(440, 100, 560, 140, fill=fade(MINT, 0.2), outline=MINT, width=2, r=6)
            f.text(500, 120, "Hi Bob!", MINT, 17)
            f.text(360, 60, "The private key was never sent anywhere", MINT, 19)
        frames.append(f.done(loop_fade(t, 0.02, 0.95)))
    return frames, 110, 0.55


def tcpip():
    n, frames = 96, []
    layers = [("Application", YELLOW, "HTTP"), ("Transport", BLUE, "TCP"), ("Internet", MINT, "IP"), ("Link", PURPLE, "MAC")]
    for i in range(n):
        t = i / n
        f = Frame()
        f.text(150, 28, "Sender", WHITE, 18)
        f.text(570, 28, "Receiver", WHITE, 18)
        for k, (name, color, _) in enumerate(layers):
            y = 80 + k * 80
            for x in (150, 570):
                f.box(x, y, 210, 50, None, fade(color, 0.6), fill=fade(color, 0.08))
                f.text(x, y - 33, name, color, 14, "Regular")
        f.line([(150, 330), (150, 395), (570, 395), (570, 330)], DIM, 3)
        f.text(360, 380, "network", MUTED, 14, "Regular")
        # The packet: on the sender it gains a header per layer; on the receiver it loses them.
        p = window(t, 0.03, 0.95)
        if p < 0.45:
            q = p / 0.45
            level = min(3, int(q * 4))
            x, y = 150, 80 + q * 3 * 80 + 0
            headers = level
        elif p < 0.55:
            q = (p - 0.45) / 0.1
            x, y, headers = lerp(150, 570, q), 320, 3
        else:
            q = (p - 0.55) / 0.45
            level = 3 - min(3, int(q * 4))
            x, y, headers = 570, 320 - q * 3 * 80, level
        # Outermost header first: MAC | IP | TCP | data
        parts = [(layers[k][2], layers[k][1]) for k in range(headers, 0, -1)]
        widths = [40] * len(parts) + [64]
        total = sum(widths)
        cx = x - total / 2
        for (label, color), w in zip(parts, widths):
            f.rect(cx, y - 13, cx + w, y + 13, fill=fade(color, 0.85), r=3)
            f.text(cx + w / 2, y, label, (15, 15, 20), 12, "Bold")
            cx += w
        f.rect(cx, y - 13, cx + 64, y + 13, fill=fade(WHITE, 0.85), r=3)
        f.text(cx + 32, y, "data", (15, 15, 20), 13, "Bold")
        f.text(360, 430, "Each layer adds its own header on the way down and removes it on the way up", MUTED, 15, "Regular")
        frames.append(f.done(loop_fade(t, 0.02, 0.97)))
    return frames, 90, 0.4


def stack_queue():
    n, frames = 96, []
    ops_stack = [("push", "A"), ("push", "B"), ("push", "C"), ("pop", None), ("push", "D"), ("pop", None)]
    ops_queue = [("enqueue", "A"), ("enqueue", "B"), ("enqueue", "C"), ("dequeue", None), ("enqueue", "D"), ("dequeue", None)]
    for i in range(n):
        t = i / n
        p = window(t, 0.04, 0.9) * len(ops_stack)
        step = min(len(ops_stack) - 1, int(p))
        q = p - step
        f = Frame()
        f.text(180, 26, "Stack (LIFO)", MINT, 20)
        f.text(520, 26, "Queue (FIFO)", BLUE, 20)
        # stack
        stack = []
        for k in range(step):
            op, v = ops_stack[k]
            stack.append(v) if op == "push" else stack.pop()
        op, v = ops_stack[step]
        f.line([(110, 110), (110, 370), (250, 370), (250, 110)], MUTED, 3)
        for k, item in enumerate(stack):
            y = 345 - k * 52
            leaving = op == "pop" and k == len(stack) - 1
            if leaving:
                y -= ease(q) * 140
                x = 180 + ease(q) * 120
            else:
                x = 180
            f.box(x, y, 110, 44, item, MINT if not leaving else YELLOW, size=20)
        if op == "push":
            y = lerp(70, 345 - len(stack) * 52, ease(q))
            f.box(180, y, 110, 44, v, YELLOW, size=20)
        f.text(180, 400, f"{op}({v})" if v else f"{op}()", YELLOW, 18, "Mono")
        # queue
        queue = []
        for k in range(step):
            op2, v2 = ops_queue[k]
            queue.append(v2) if op2 == "enqueue" else queue.pop(0)
        op2, v2 = ops_queue[step]
        f.line([(370, 180), (680, 180)], MUTED, 3)
        f.line([(370, 260), (680, 260)], MUTED, 3)
        f.text(390, 290, "front", MUTED, 14, "Regular")
        f.text(660, 290, "rear", MUTED, 14, "Regular")
        for k, item in enumerate(queue):
            x = 410 + k * 62
            leaving = op2 == "dequeue" and k == 0
            if leaving:
                x -= ease(q) * 120
            elif op2 == "dequeue":
                x -= ease(q) * 62
            f.box(x, 220, 54, 54, item, BLUE if not leaving else YELLOW, size=20)
        if op2 == "enqueue":
            x = lerp(720, 410 + len(queue) * 62, ease(q))
            f.box(x, 220, 54, 54, v2, YELLOW, size=20)
        f.text(520, 400, f"{op2}({v2})" if v2 else f"{op2}()", YELLOW, 18, "Mono")
        frames.append(f.done(loop_fade(t, 0.02, 0.95)))
    return frames, 100, 0.0


def _gate(f, kind, x, y, out_on):
    """Draw a logic gate symbol centred at (x, y), about 90 x 60."""
    c = MINT if out_on else BLUE
    fill = fade(c, 0.15)
    if kind == "AND":
        pts = [(x - 45, y - 30), (x, y - 30)] + [(x + 30 * math.cos(a), y + 30 * math.sin(a)) for a in [math.pi * (k / 20 - 0.5) for k in range(21)]] + [(x - 45, y + 30)]
        f.poly(pts, fill=fill, outline=c, width=3)
    elif kind in ("OR", "XOR"):
        top = [(x - 45 + 75 * k / 20, y - 30 + 30 * (k / 20) ** 2) for k in range(21)]
        bottom = [(x + 30 - 75 * k / 20, y + 30 - 30 * (1 - k / 20) ** 2) for k in range(21)]
        back = [(x - 45 + 14 * math.sin(math.pi * k / 20), y + 30 - 60 * k / 20) for k in range(21)]
        f.poly(top + bottom + back, fill=fill, outline=c, width=3)
        if kind == "XOR":
            f.line([(x - 55 + 14 * math.sin(math.pi * k / 20), y + 30 - 60 * k / 20) for k in range(21)], c, 3)
    elif kind == "NOT":
        f.poly([(x - 35, y - 28), (x - 35, y + 28), (x + 20, y)], fill=fill, outline=c, width=3)
        f.circle(x + 27, y, 7, outline=c, width=3)
    f.text(x - 8, y, kind, WHITE, 13, "Bold")


def logic_gates():
    n, frames = 80, []
    gates = [("AND", 190, 140, lambda a, b: a & b), ("OR", 530, 140, lambda a, b: a | b),
             ("XOR", 190, 320, lambda a, b: a ^ b), ("NOT", 530, 320, lambda a, b: 1 - a)]
    combos = [(0, 0), (0, 1), (1, 0), (1, 1)]
    for i in range(n):
        t = i / n
        a, b = combos[min(3, int(t * 4))]
        f = Frame()
        f.text(360, 26, f"A = {a}   B = {b}", WHITE, 22, "Mono")
        for kind, x, y, fn in gates:
            out = fn(a, b)
            on_a, on_b = MINT if a else DIM, MINT if b else DIM
            if kind == "NOT":
                f.line([(x - 110, y), (x - 35, y)], on_a, 4)
                f.text(x - 122, y, "A", WHITE, 16)
            else:
                f.line([(x - 110, y - 15), (x - 40, y - 15)], on_a, 4)
                f.line([(x - 110, y + 15), (x - 40, y + 15)], on_b, 4)
                f.text(x - 122, y - 15, "A", WHITE, 16)
                f.text(x - 122, y + 15, "B", WHITE, 16)
            f.line([(x + 34, y), (x + 100, y)], MINT if out else DIM, 4)
            _gate(f, kind, x, y, out)
            f.circle(x + 112, y, 13, fill=fade(MINT, 0.9) if out else (30, 32, 40), outline=MINT if out else DIM, width=2)
            f.text(x + 112, y, str(out), (10, 30, 20) if out else MUTED, 15, "Bold")
            f.text(x, y + 52, kind, MUTED, 15, "Regular")
        frames.append(f.done())
    return frames, 100, 0.0


def kmap():
    n, frames = 60, []
    cols = ["00", "01", "11", "10"]
    ones = {(0, 1), (0, 2), (1, 1), (1, 2), (1, 3)}
    x0, y0, cw, ch = 220, 110, 90, 80
    for i in range(n):
        t = i / n
        g1, g2 = window(t, 0.25, 0.4), window(t, 0.5, 0.65)
        f = Frame()
        f.text(360, 30, "Karnaugh map: group the 1s, then read off each group", WHITE, 19)
        f.text(x0 - 40, y0 - 30, "A \\ BC", MUTED, 16, "Regular")
        for c, lab in enumerate(cols):
            f.text(x0 + c * cw + cw / 2, y0 - 22, lab, WHITE, 18, "Mono")
        for r in range(2):
            f.text(x0 - 25, y0 + r * ch + ch / 2, str(r), WHITE, 18, "Mono")
            for c in range(4):
                x, y = x0 + c * cw, y0 + r * ch
                f.rect(x, y, x + cw, y + ch, outline=DIM, width=2)
                f.text(x + cw / 2, y + ch / 2, "1" if (r, c) in ones else "0", WHITE if (r, c) in ones else DIM, 24, "Bold")
        if g1 > 0:
            f.rect(x0 + cw + 8, y0 + 8, x0 + 3 * cw - 8, y0 + 2 * ch - 8, outline=fade(MINT, g1), width=4, r=18)
        if g2 > 0:
            f.rect(x0 + 2 * cw + 14, y0 + ch + 14, x0 + 4 * cw - 14, y0 + 2 * ch - 14, outline=fade(YELLOW, g2), width=4, r=16)
        f.text(360, 330, "group of 4 (C = 1 throughout)  →  C", fade(MINT, g1), 18)
        f.text(360, 362, "group of 2 (A = 1, B = 1)  →  A ∧ B", fade(YELLOW, g2), 18)
        f.text(360, 410, "Q = C ∨ (A ∧ B)", fade(WHITE, window(t, 0.7, 0.8)), 24, "Bold")
        frames.append(f.done(loop_fade(t, 0.04, 0.94)))
    return frames, 110, 0.85


def adders():
    n, frames = 80, []
    combos = [(0, 0), (0, 1), (1, 0), (1, 1)]
    for i in range(n):
        t = i / n
        a, b = combos[min(3, int(t * 4))]
        s, c = a ^ b, a & b
        f = Frame()
        f.text(250, 30, "Half adder", WHITE, 21)
        col = lambda v: MINT if v else DIM
        f.text(40, 140, "A", WHITE, 20)
        f.text(40, 260, "B", WHITE, 20)
        f.line([(55, 140), (110, 140)], col(a), 4)
        f.line([(55, 260), (110, 260)], col(b), 4)
        f.line([(110, 140), (110, 125), (200, 125)], col(a), 4)
        f.line([(110, 140), (110, 245), (200, 245)], col(a), 4)
        f.line([(110, 260), (140, 260), (140, 155), (200, 155)], col(b), 4)
        f.line([(140, 260), (140, 275), (200, 275)], col(b), 4)
        _gate(f, "XOR", 245, 140, s)
        _gate(f, "AND", 245, 260, c)
        f.line([(279, 140), (370, 140)], col(s), 4)
        f.line([(279, 260), (370, 260)], col(c), 4)
        f.text(400, 140, f"Sum = {s}", MINT if s else MUTED, 19, anchor="lm")
        f.text(400, 260, f"Carry = {c}", MINT if c else MUTED, 19, anchor="lm")
        # truth table
        tx, ty = 560, 330
        f.text(tx, ty - 10, "A  B │ S  C", MUTED, 16, "Mono")
        for k, (x, y) in enumerate(combos):
            row = ty + 22 + k * 22
            hot = (x, y) == (a, b)
            if hot:
                f.rect(tx - 70, row - 11, tx + 70, row + 11, fill=fade(MINT, 0.2), r=4)
            f.text(tx, row, f"{x}  {y} │ {x ^ y}  {x & y}", WHITE if hot else MUTED, 16, "Mono")
        f.text(250, 360, "Sum = A ⊻ B      Carry = A ∧ B", WHITE, 18)
        f.text(250, 400, "A full adder = two half adders + an OR gate", MUTED, 16, "Regular")
        frames.append(f.done())
    return frames, 110, 0.0


def big_o():
    n, frames = 64, []
    for i in range(n):
        t = i / n
        f = Frame()
        ax = Axes(f, 90, 50, 640, 390, (0, 10), (0, 40))
        ax.draw("n (input size)", "time")
        reveal = window(t, 0.05, 0.75) * 10
        curves = [("O(1)", lambda x: 3, GREY), ("O(log n)", lambda x: 4 * math.log2(x) if x > 0 else None, MINT),
                  ("O(n)", lambda x: 2 * x, BLUE), ("O(n²)", lambda x: x * x * 0.6, ORANGE), ("O(2ⁿ)", lambda x: 2 ** x / 4, RED)]
        for name, fn, color in curves:
            if reveal > 0.05:
                ax.curve(fn, color, 4, x_from=0.01, x_to=max(0.02, reveal))
                # label at the end of the visible part
                end = reveal
                while end > 0.05:
                    try:
                        y = fn(end)
                    except ValueError:
                        y = None
                    if y is not None and y <= 40:
                        break
                    end -= 0.05
                y = fn(end) if end > 0.05 else None
                if y is not None and t > 0.2:
                    X, Y = ax.px(end, y)
                    steep = name in ("O(2ⁿ)",)
                    f.text(X - 8 if steep else min(X + 8, 690), Y + (6 if steep else -4), name, color, 17, anchor="rm" if steep else "lm")
        frames.append(f.done(loop_fade(t, 0.03, 0.93)))
    return frames, 90, 0.85


def binary_search():
    n, frames = 84, []
    arr = [3, 8, 12, 17, 21, 26, 30, 37, 42, 48, 53, 59, 64, 70, 77]
    target = 59
    steps, lo, hi = [], 0, len(arr) - 1
    while lo <= hi:
        mid = (lo + hi) // 2
        steps.append((lo, hi, mid))
        if arr[mid] == target:
            break
        lo, hi = (mid + 1, hi) if arr[mid] < target else (lo, mid - 1)
    for i in range(n):
        t = i / n
        k = min(len(steps) - 1, int(window(t, 0.04, 0.85) * len(steps)))
        lo, hi, mid = steps[k]
        found = arr[mid] == target
        f = Frame()
        f.text(360, 34, f"Binary search for {target}", WHITE, 22)
        cw = 44
        x0 = 360 - len(arr) * cw / 2
        for j, v in enumerate(arr):
            x = x0 + j * cw
            inside = lo <= j <= hi
            color = YELLOW if j == mid else (BLUE if inside else DIM)
            if found and j == mid:
                color = MINT
            f.rect(x + 2, 170, x + cw - 2, 220, fill=fade(color, 0.3 if inside or j == mid else 0.08), outline=color, width=2, r=6)
            f.text(x + cw / 2, 195, str(v), WHITE if inside else fade(WHITE, 0.35), 17, "Bold")
            f.text(x + cw / 2, 240, str(j), MUTED, 12, "Regular")
        for label, j, color, dy in [("low", lo, BLUE, 130), ("high", hi, BLUE, 130), ("mid", mid, YELLOW, 275)]:
            x = x0 + j * cw + cw / 2
            if label == "high" and hi == lo:
                continue
            f.text(x, dy if label != "mid" else dy + 15, label, color, 15)
        msg = "found it!" if found else (f"{arr[mid]} < {target}: discard the lower half" if arr[mid] < target else f"{arr[mid]} > {target}: discard the upper half")
        f.text(360, 350, f"Step {k + 1}: middle item is {arr[mid]}", WHITE, 19)
        f.text(360, 385, msg, MINT if found else MUTED, 18, "Regular")
        frames.append(f.done(loop_fade(t, 0.02, 0.95)))
    return frames, 110, 0.5


def bubble_sort():
    arr = [5, 1, 4, 2, 8, 3]
    states = []
    a = arr[:]
    for p in range(len(a) - 1):
        swapped = False
        for j in range(len(a) - 1 - p):
            states.append((a[:], j, False, p))
            if a[j] > a[j + 1]:
                a[j], a[j + 1] = a[j + 1], a[j]
                swapped = True
                states.append((a[:], j, True, p))
        if not swapped:
            break
    states.append((a[:], -1, False, None))
    frames = []
    for s_idx, (vals, j, did_swap, p) in enumerate(states):
        for rep in range(3):
            f = Frame()
            f.text(360, 34, "Bubble sort: compare neighbours, swap if out of order", WHITE, 19)
            sorted_from = len(vals) - (p if p is not None else len(vals))
            for k, v in enumerate(vals):
                x = 160 + k * 80
                h = v * 32
                color = YELLOW if k in (j, j + 1) else (MINT if p is None or k >= sorted_from else BLUE)
                if did_swap and k in (j, j + 1):
                    color = PINK
                f.rect(x, 360 - h, x + 60, 360, fill=fade(color, 0.6), outline=color, width=2, r=4)
                f.text(x + 30, 380, str(v), WHITE, 18, "Bold")
            label = "sorted!" if p is None else (f"pass {p + 1}: swap" if did_swap else f"pass {p + 1}: compare {vals[j]} and {vals[j + 1]}")
            f.text(360, 420, label, MINT if p is None else MUTED, 18, "Regular")
            frames.append(f.done())
    frames += [frames[-1]] * 8
    return frames, 150, 0.0


def merge_sort():
    n, frames = 84, []
    rows = [
        [[38, 27, 43, 3, 9, 82, 10, 5]],
        [[38, 27, 43, 3], [9, 82, 10, 5]],
        [[38, 27], [43, 3], [9, 82], [10, 5]],
        [[38], [27], [43], [3], [9], [82], [10], [5]],
        [[27, 38], [3, 43], [9, 82], [5, 10]],
        [[3, 27, 38, 43], [5, 9, 10, 82]],
        [[3, 5, 9, 10, 27, 38, 43, 82]],
    ]
    for i in range(n):
        t = i / n
        shown = window(t, 0.04, 0.85) * len(rows)
        f = Frame()
        f.text(360, 22, "Merge sort: split until single items, then merge in order", WHITE, 18)
        for r, groups in enumerate(rows):
            a = min(1.0, max(0.0, shown - r))
            if a <= 0:
                continue
            y = 60 + r * 54
            color = BLUE if r <= 3 else MINT
            cw, gap = 38, 18
            total = sum(len(g) for g in groups) * cw + (len(groups) - 1) * gap
            x = 360 - total / 2
            for g in groups:
                f.rect(x - 2, y - 18, x + len(g) * cw + 2, y + 18, outline=fade(color, a), width=2, r=6)
                for v in g:
                    f.text(x + cw / 2, y, str(v), fade(WHITE, a), 16, "Bold")
                    x += cw
                x += gap
            f.text(40, y, "split" if 1 <= r <= 3 else ("merge" if r >= 4 else ""), fade(color, a), 14, "Regular", anchor="lm")
        frames.append(f.done(loop_fade(t, 0.02, 0.95)))
    return frames, 110, 0.9


def traversal():
    n, frames = 96, []
    nodes = {"A": (360, 90), "B": (230, 200), "C": (490, 200), "D": (160, 310), "E": (300, 310)}
    edges = [("A", "B"), ("A", "C"), ("B", "D"), ("B", "E")]
    post, bfs = ["D", "E", "B", "C", "A"], ["A", "B", "C", "D", "E"]
    for i in range(n):
        t = i / n
        first = t < 0.5
        order = post if first else bfs
        local = (t if first else t - 0.5) * 2
        count = min(5, int(window(local, 0.05, 0.85) * 5.999))
        f = Frame()
        f.text(360, 30, "Depth-first (post-order)" if first else "Breadth-first", YELLOW if first else BLUE, 22)
        f.text(360, 56, "left subtree, right subtree, then the node" if first else "level by level, left to right (uses a queue)", MUTED, 16, "Regular")
        for a, b in edges:
            f.line([nodes[a], nodes[b]], DIM, 3)
        for name, (x, y) in nodes.items():
            visited = name in order[:count]
            color = (YELLOW if first else BLUE) if visited else DIM
            f.circle(x, y, 30, fill=fade(color, 0.3) if visited else (24, 26, 32), outline=color, width=3)
            f.text(x, y, name, WHITE, 20, "Bold")
            if visited:
                f.circle(x + 26, y - 26, 12, fill=color)
                f.text(x + 26, y - 26, str(order.index(name) + 1), (15, 15, 20), 13, "Bold")
        f.text(360, 400, "  ".join(order[:count]), WHITE, 26, "Mono")
        frames.append(f.done())
    return frames, 110, 0.0


def dijkstra():
    pos = {"A": (110, 230), "B": (270, 110), "C": (270, 350), "D": (460, 110), "E": (460, 350), "F": (620, 230)}
    edges = {("A", "B"): 4, ("A", "C"): 2, ("B", "C"): 1, ("B", "D"): 5, ("C", "E"): 8, ("C", "D"): 8, ("D", "E"): 2, ("D", "F"): 6, ("E", "F"): 3}
    adj = {k: [] for k in pos}
    for (a, b), w in edges.items():
        adj[a].append((b, w))
        adj[b].append((a, w))
    dist = {k: math.inf for k in pos}
    prev = {k: None for k in pos}
    dist["A"] = 0
    visited, snaps = [], []
    while len(visited) < len(pos):
        u = min((k for k in pos if k not in visited), key=lambda k: dist[k])
        visited.append(u)
        for v, w in adj[u]:
            if v not in visited and dist[u] + w < dist[v]:
                dist[v], prev[v] = dist[u] + w, u
        snaps.append((list(visited), dict(dist), dict(prev), u))
    path, node = [], "F"
    while node:
        path.append(node)
        node = prev[node]
    frames = []
    for s_idx in range(len(snaps) + 2):
        snap = snaps[min(s_idx, len(snaps) - 1)]
        vis, d, pv, cur = snap
        final = s_idx >= len(snaps)
        for rep in range(10):
            f = Frame()
            f.text(360, 30, "Dijkstra: visit the closest unvisited node, update its neighbours", WHITE, 18)
            for (a, b), w in edges.items():
                on_path = final and a in path and b in path and abs(path.index(a) - path.index(b)) == 1
                f.line([pos[a], pos[b]], MINT if on_path else DIM, 5 if on_path else 3)
                mx, my = (pos[a][0] + pos[b][0]) / 2, (pos[a][1] + pos[b][1]) / 2
                f.circle(mx, my, 13, fill=(20, 22, 28))
                f.text(mx, my, str(w), MUTED, 15)
            for name, (x, y) in pos.items():
                color = YELLOW if (name == cur and not final) else (MINT if name in vis else BLUE)
                f.circle(x, y, 30, fill=fade(color, 0.3), outline=color, width=3)
                f.text(x, y - 6, name, WHITE, 19, "Bold")
                dv = d[name]
                f.text(x, y + 13, "∞" if dv == math.inf else str(dv), color, 14)
            msg = f"Shortest A → F = {d['F']}:  " + " → ".join(reversed(path)) if final else f"Visit {cur} (distance {d[cur]})"
            f.text(360, 420, msg, MINT if final else WHITE, 19)
            frames.append(f.done())
    return frames, 90, 0.0


DIAGRAMS = {
    "fde_cycle": fde_cycle, "pipelining": pipelining, "compilation": compilation, "asymmetric": asymmetric,
    "tcpip": tcpip, "stack_queue": stack_queue, "logic_gates": logic_gates, "kmap": kmap, "adders": adders,
    "big_o": big_o, "binary_search": binary_search, "bubble_sort": bubble_sort, "merge_sort": merge_sort,
    "traversal": traversal, "dijkstra": dijkstra,
}
