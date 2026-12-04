"""Maths skills: questions with fresh numbers every time, built from a short definition in the content files.

A skill is written in a topic like this (see the notes at the top of build_packs.py):

    s: Power rule                                  the skill's name
    let: a = nz(-9, 9)                             random values (Python expressions, helpers below), in order
    let: n = rint(2, 7)
    where: a != n                                  optional: try again unless this holds
    q: Differentiate y = {c(a)}x^{n}.              the question; {...} is worked out and written in
    dg: ...                                        optional diagram (see diagrams.py), with {...} too
    step: Multiply by the power: {a} × {n} = [{a*n}]
    step: Take one off the power: {n} − 1 = [{n-1}]
    a: dy/dx = [{c(a*n)}x^{n-1}]                    the answer, laid out as it's written, boxes in [ ]
    slip: {c(a)}x^{n-1} :: You took one off the power but didn't multiply by it.
    x: dy/dx = {c(a*n)}x^{n-1}.                     the explanation shown afterwards

A box is [answer] or [answer ; options]: options are "exact" (no decimals), "3sf"/"2dp" (rounded answers accepted
within half a unit in the last place), "tol 1%", or "choose a|b|c" (a box you tap one of a few words or signs into:
[{'maximum' if d < 0 else 'minimum'} ; choose maximum|minimum]). A box whose answer has a letter in it (other than e and π) takes an
expression, checked by working both out at several values (so 3(2x + 1) and 6x + 3 are both right); otherwise it takes
a number, which may be written as a calculation (12/5, 2√3).

The steps are the mark scheme: each is a mark (M1, A1, B1, or - for working with no mark), shown with the answer after
the question is answered, never before (the student does all the working). A slip is a common wrong
final answer and what to say when it's given. Each skill is built into INSTANCES versions (fewer if there aren't that
many different ones), every one checked here: its boxes must read as maths, and no slip may equal the answer.
"""
import math
import random
import re
from fractions import Fraction

INSTANCES = 60


class SkillError(Exception):
    pass


# ---------------------------------------------------------------------------------------------------------------
# The expression reader, the same grammar as the app's MathExpr.kt (so what passes here reads there).

SUPERS = "⁰¹²³⁴⁵⁶⁷⁸⁹"
# Fraction characters, as some keyboards type them.
VULGAR = {"½": "1/2", "⅓": "1/3", "⅔": "2/3", "¼": "1/4", "¾": "3/4", "⅕": "1/5", "⅙": "1/6", "⅛": "1/8"}
FUNCTIONS = ["arcsin", "arccos", "arctan", "cosec", "sqrt", "sin", "cos", "tan", "sec", "csc", "cot", "exp", "abs",
             "log", "ln"]
INVERSE = {"sin": "arcsin", "cos": "arccos", "tan": "arctan"}


def normalise(text):
    t = text.replace("−", "-").replace("–", "-").replace("×", "*").replace("·", "*").replace("÷", "/")
    # As typed on a phone's keyboard too (as MathExpr.normalise): sqrt( ) for a root, pi for π, ** for a power.
    for f, v in VULGAR.items():
        t = t.replace(f, f"({v})")
    t = re.sub("sqrt", "√", t, flags=re.I)
    t = re.sub("pi", "π", t, flags=re.I).replace("**", "^")
    out, i = [], 0
    while i < len(t):
        if t[i] in SUPERS or t[i] in "⁻⁺":
            run = []
            while i < len(t) and (t[i] in SUPERS or t[i] in "⁻⁺"):
                d = t[i]
                run.append("-" if d == "⁻" else "+" if d == "⁺" else str(SUPERS.index(d)))
                i += 1
            out.append("^(" + "".join(run) + ")")
            continue
        out.append(t[i])
        i += 1
    return "".join(out)


class Expr:
    def __init__(self, kind, *args):
        self.kind, self.args = kind, args

    def ev(self, env):
        k, a = self.kind, self.args
        try:
            if k == "num":
                return a[0]
            if k == "var":
                return env.get(a[0], float("nan"))
            if k == "neg":
                return -a[0].ev(env)
            if k == "bin":
                x, y = a[1].ev(env), a[2].ev(env)
                op = a[0]
                if op == "+":
                    return x + y
                if op == "-":
                    return x - y
                if op == "*":
                    return x * y
                if op == "/":
                    return x / y if y != 0 else float("nan")
                return power(x, y)
            if k == "fn":
                x = a[1].ev(env)
                f = a[0]
                return {
                    "sin": math.sin, "cos": math.cos, "tan": math.tan,
                    "sec": lambda v: 1 / math.cos(v), "cosec": lambda v: 1 / math.sin(v), "cot": lambda v: 1 / math.tan(v),
                    "arcsin": math.asin, "arccos": math.acos, "arctan": math.atan,
                    "ln": math.log, "log": math.log10, "exp": math.exp, "sqrt": math.sqrt, "abs": abs,
                }[f](x)
        except (ValueError, ZeroDivisionError, OverflowError):
            return float("nan")
        return float("nan")

    def variables(self):
        if self.kind == "var":
            return {self.args[0]}
        out = set()
        for a in self.args:
            if isinstance(a, Expr):
                out |= a.variables()
        return out


def power(x, y):
    try:
        if x >= 0 or y == math.floor(y):
            return x ** y if not (x == 0 and y < 0) else float("nan")
        for q in (3, 5, 7, 9):
            p = y * q
            if abs(p - round(p)) < 1e-9:
                return (-((-x) ** (1 / q))) ** round(p)
        return float("nan")
    except (OverflowError, ZeroDivisionError):
        return float("nan")


class _Parser:
    def __init__(self, s):
        self.s, self.i = s, 0
        self.bars = 0  # how many |…| we're inside: there a | closes one

    def all(self):
        e = self.expr()
        self.sp()
        if self.i != len(self.s):
            raise ValueError(f"unexpected '{self.s[self.i]}'")
        return e

    def sp(self):
        while self.i < len(self.s) and self.s[self.i] == " ":
            self.i += 1

    def peek(self):
        self.sp()
        return self.s[self.i] if self.i < len(self.s) else None

    def expr(self):
        left = self.term()
        while self.peek() in ("+", "-"):
            op = self.s[self.i]
            self.i += 1
            left = Expr("bin", op, left, self.term())
        return left

    def starts(self, c):
        return c is not None and (c.isdigit() or c == "." or c.isalpha() or c in "(√π|")

    def term(self):
        left = self.unary()
        while True:
            c = self.peek()
            if c in ("*", "/"):
                self.i += 1
                left = Expr("bin", c, left, self.unary())
            elif self.starts(c) and not (c == "|" and self.bars > 0):
                left = Expr("bin", "*", left, self.power())
            else:
                return left

    def unary(self):
        c = self.peek()
        if c == "-":
            self.i += 1
            return Expr("neg", self.unary())
        if c == "+":
            self.i += 1
            return self.unary()
        return self.power()

    def power(self):
        base = self.primary()
        self.sp()
        if self.i < len(self.s) and self.s[self.i] == "^":
            self.i += 1
            if self.peek() == "-":
                self.i += 1
                return Expr("bin", "^", base, Expr("neg", self.power()))
            if self.peek() == "+":
                self.i += 1
            return Expr("bin", "^", base, self.power())
        return base

    def primary(self):
        c = self.peek()
        if c is None:
            raise ValueError("missing a term")
        if c.isdigit() or c == ".":
            st = self.i
            while self.i < len(self.s) and (self.s[self.i].isdigit() or self.s[self.i] == "."):
                self.i += 1
            return Expr("num", float(self.s[st:self.i]))
        if c == "(":
            self.i += 1
            e = self.expr()
            self.expect(")")
            return e
        if c == "|":
            self.i += 1
            self.bars += 1
            e = self.expr()
            self.bars -= 1
            self.expect("|")
            return Expr("fn", "abs", e)
        if c == "√":
            self.i += 1
            return Expr("fn", "sqrt", self.primary() if self.peek() == "(" else self.simple())
        if c == "π":
            self.i += 1
            return Expr("num", math.pi)
        if c.isalpha():
            return self.word()
        raise ValueError(f"unexpected '{c}'")

    def expect(self, c):
        if self.peek() != c:
            raise ValueError(f"expected '{c}'")
        self.i += 1

    def word(self):
        for name in FUNCTIONS:
            if self.s.startswith(name, self.i):
                self.i += len(name)
                fn = "cosec" if name == "csc" else name
                pw = None
                if self.i < len(self.s) and self.s[self.i] == "^":
                    self.i += 1
                    if self.peek() == "(":
                        p = self.primary()
                    elif self.peek() == "-":
                        self.i += 1
                        p = Expr("neg", self.primary())
                    else:
                        p = self.primary()
                    if p.kind == "neg" and p.args[0].kind == "num" and p.args[0].args[0] == 1.0:
                        fn = INVERSE[fn]
                    else:
                        pw = p
                # ln(x), ln|x| or ln x
                arg = self.primary() if self.peek() in ("(", "|") else self.simple()
                e = Expr("fn", fn, arg)
                return Expr("bin", "^", e, pw) if pw is not None else e
        c = self.s[self.i]
        self.i += 1
        return Expr("num", math.e) if c == "e" else Expr("var", c)

    def simple(self):
        e = self.simple_factor()
        if e is None:
            raise ValueError("a function needs something to work on")
        while True:
            save = self.i
            nxt = self.simple_factor()
            if nxt is None:
                self.i = save
                return e
            e = Expr("bin", "*", e, nxt)

    def simple_factor(self):
        c = self.peek()
        if c is None:
            return None
        if c.isalpha() and any(self.s.startswith(n, self.i) for n in FUNCTIONS):
            return None
        if not (c.isdigit() or c == "." or c.isalpha() or c in "π("):
            return None
        return self.power()


def parse(text):
    """The expression in text, or None if it can't be read."""
    try:
        return _Parser(normalise(text)).all()
    except (ValueError, IndexError, KeyError):
        return None


SAMPLES = [0.37, 1.29, 2.71828 / 1.9, 0.83, 1.71, 2.37, 0.61, 1.07, 3.19, 0.23]


def inequality(text):
    """As Inequality.parse in the app: (subject, [(lo, lo_in, hi, hi_in)]) for "x < -2 or x > 3", or None."""
    t = text.replace("<=", "≤").replace(">=", "≥").replace("−", "-").strip()
    ops = re.compile(r"(≤|≥|<|>)")
    if not ops.search(t):
        return None
    subject, union = None, []
    for clause in re.split(r"\s+or\s+|,|∪", t):
        lo, lo_in, hi, hi_in = -math.inf, False, math.inf, False
        for part in re.split(r"\s+and\s+|∩", clause):
            bits = [b.strip() for b in ops.split(part)]
            vals, signs = bits[0::2], bits[1::2]
            if not signs or len(signs) > 2:
                return None
            nums = []
            for v in vals:
                e = parse(v)
                nums.append(None if e is None or e.variables() else e.ev({}))
            if nums.count(None) != 1:
                return None
            at = nums.index(None)
            subject = subject or vals[at]
            def bound(op, value, subject_left):
                nonlocal lo, lo_in, hi, hi_in
                upper = (op in "<≤") == subject_left
                inc = op in "≤≥"
                if upper:
                    hi, hi_in = value, inc
                else:
                    lo, lo_in = value, inc
            if at > 0:
                bound(signs[at - 1], nums[at - 1], False)
            if at < len(signs):
                bound(signs[at], nums[at + 1], True)
        if lo > hi:
            return None
        union.append((lo, lo_in, hi, hi_in))
    return subject, sorted(union)


def in_form(e, form):
    """As BoxMarker.inForm in the app: factorised (a product or power, not a sum) or square (completed square)."""
    top = e.args[0] if e.kind == "neg" else e
    if form == "rationalised":
        def has_root(x):
            if x.kind == "fn":
                return x.args[0] == "sqrt" or has_root(x.args[1])
            if x.kind == "bin":
                if x.args[0] == "^" and x.args[2].kind == "num" and x.args[2].args[0] != int(x.args[2].args[0]):
                    return True
                return has_root(x.args[1]) or has_root(x.args[2])
            return x.kind == "neg" and has_root(x.args[0])
        def below(x):
            if x.kind == "bin":
                return (x.args[0] == "/" and has_root(x.args[2])) or below(x.args[1]) or below(x.args[2])
            if x.kind in ("neg",):
                return below(x.args[0])
            if x.kind == "fn":
                return below(x.args[1])
            return False
        return not below(e)
    if form == "factorised":
        return top.kind == "bin" and top.args[0] in "*^/"
    def terms(x):
        if x.kind == "bin" and x.args[0] in "+-":
            return terms(x.args[1]) + terms(x.args[2])
        if x.kind == "neg":
            return terms(x.args[0])
        return [x]
    def squared(x):
        if x.kind == "neg":
            return squared(x.args[0])
        if x.kind == "bin" and x.args[0] == "^":
            p = x.args[2]
            return p.kind == "num" and p.args[0] == 2.0 and bool(x.args[1].variables())
        if x.kind == "bin" and x.args[0] in "*/":
            a, b = x.args[1], x.args[2]
            return (not a.variables() and squared(b)) or (not b.variables() and squared(a))
        return False
    with_x = [t for t in terms(e) if t.variables()]
    return len(with_x) == 1 and squared(with_x[0])


def equivalent(a, b):
    names = sorted(a.variables() | b.variables())
    compared = 0
    for k in range(len(SAMPLES)):
        env = {n: SAMPLES[(k + 3 * j) % len(SAMPLES)] for j, n in enumerate(names)}
        x, y = a.ev(env), b.ev(env)
        bad_x = isinstance(x, complex) or math.isnan(x) or math.isinf(x)
        bad_y = isinstance(y, complex) or math.isnan(y) or math.isinf(y)
        if bad_x or bad_y:
            if bad_x != bad_y:
                return False
            continue
        if abs(x - y) > 1e-6 * max(1.0, abs(x), abs(y)):
            return False
        compared += 1
    return compared >= 3


# ---------------------------------------------------------------------------------------------------------------
# Helpers for let:, where: and {...}: random values and tidy ways of writing them.

class _Rand:
    rng = random.Random(0)


def rint(lo, hi):
    """A whole number from lo to hi."""
    return _Rand.rng.randint(lo, hi)


def nz(lo, hi):
    """A whole number from lo to hi, not 0."""
    while True:
        v = _Rand.rng.randint(lo, hi)
        if v != 0:
            return v


def pick(*options):
    """One of the options."""
    return _Rand.rng.choice(options)


def F(p, q=1):
    """An exact fraction."""
    return Fraction(p, q)


def num(v):
    """A number as it's written: whole numbers plainly, fractions as p/q, decimals to 6 significant figures."""
    if isinstance(v, bool):
        return str(v)
    if isinstance(v, Fraction):
        if v.denominator == 1:
            return str(v.numerator)
        return f"{v.numerator}/{v.denominator}"
    if isinstance(v, float):
        if v == int(v) and abs(v) < 1e12:
            return str(int(v))
        return f"{v:.6g}"
    return str(v)


def c(v):
    """A coefficient in front of a letter: 1 is left out, −1 is just a minus."""
    v = Fraction(v) if not isinstance(v, float) else v
    if v == 1:
        return ""
    if v == -1:
        return "-"
    s = num(v)
    return f"({s})" if isinstance(v, Fraction) and v.denominator != 1 else s


def s(v):
    """A term added on: + 3 or − 3."""
    return f"- {num(-v)}" if v < 0 else f"+ {num(v)}"


def sc(v):
    """A coefficient added on: + 3, − 3, + or − for ±1."""
    if v == 1:
        return "+ "
    if v == -1:
        return "- "
    return f"- {c(-v)}" if v < 0 else f"+ {c(v)}"


def br(v):
    """A number in brackets if it's negative (for × (−3)), plain otherwise."""
    return f"({num(v)})" if v < 0 else num(v)


def term(coef, var="x", n=1):
    """coef × var^n written tidily (no 1×, no ^1, x^0 is 1)."""
    if coef == 0:
        return "0"
    if n == 0:
        return num(coef)
    p = var if n == 1 else f"{var}^{num(n) if not (isinstance(n, Fraction) and n.denominator != 1) else '(' + num(n) + ')'}"
    return f"{c(coef)}{p}"


def poly(*pairs, var="x"):
    """Terms (coef, power) added up and written tidily, leaving out zero terms: poly((3, 2), (-4, 1), (1, 0))."""
    out = []
    for coef, n in pairs:
        if coef == 0:
            continue
        t = term(abs(coef), var, n)
        if not out:
            out.append(("-" if coef < 0 else "") + t)
        else:
            out.append(("- " if coef < 0 else "+ ") + t)
    return " ".join(out) if out else "0"


def rdec(lo, hi, dp=1):
    """A decimal from lo to hi with dp decimal places (a measurement, a probability): rdec(0.1, 0.9, 2)."""
    k = 10 ** dp
    return round(_Rand.rng.randint(round(lo * k), round(hi * k)) / k, dp)


def sf(v, n=3):
    """v rounded to n significant figures (a float), for writing in a worked answer."""
    if v == 0:
        return 0.0
    return round(v, n - 1 - int(math.floor(math.log10(abs(v)))))


def dp(v, n=2):
    """v rounded to n decimal places."""
    return round(v + 0.0, n)


def binom_pdf(n, p, k):
    """P(X = k) for X ~ B(n, p)."""
    return math.comb(n, k) * p ** k * (1 - p) ** (n - k) if 0 <= k <= n else 0.0


def binom_cdf(n, p, k):
    """P(X ≤ k) for X ~ B(n, p)."""
    return sum(binom_pdf(n, p, i) for i in range(0, min(k, n) + 1)) if k >= 0 else 0.0


def norm_cdf(x, mu=0.0, sigma=1.0):
    """P(X < x) for X ~ N(mu, sigma²) (sigma is the standard deviation)."""
    return 0.5 * (1 + math.erf((x - mu) / (sigma * math.sqrt(2))))


def inv_norm(p, mu=0.0, sigma=1.0):
    """The x with P(X < x) = p for X ~ N(mu, sigma²), by bisection (to about 1e-10)."""
    lo, hi = mu - 12 * sigma, mu + 12 * sigma
    for _ in range(200):
        mid = (lo + hi) / 2
        if norm_cdf(mid, mu, sigma) < p:
            lo = mid
        else:
            hi = mid
    return (lo + hi) / 2


HELPERS = {"rint": rint, "nz": nz, "pick": pick, "F": F, "Fraction": Fraction, "num": num, "c": c, "s": s, "sc": sc,
           "term": term, "poly": poly, "br": br, "gcd": math.gcd, "abs": abs, "min": min, "max": max, "round": round,
           "sqrt": math.sqrt, "pi": math.pi, "e": math.e, "math": math, "int": int, "range": range, "list": list,
           "sum": sum, "len": len, "rdec": rdec, "sf": sf, "dp": dp, "comb": math.comb, "factorial": math.factorial,
           "binom_pdf": binom_pdf, "binom_cdf": binom_cdf, "norm_cdf": norm_cdf, "inv_norm": inv_norm,
           "sin": math.sin, "cos": math.cos, "tan": math.tan, "asin": math.asin, "acos": math.acos, "atan": math.atan,
           "atan2": math.atan2, "radians": math.radians, "degrees": math.degrees, "log": math.log, "exp": math.exp,
           "ln": math.log, "float": float, "sorted": sorted, "zip": zip, "enumerate": enumerate, "all": all, "any": any,
           "tuple": tuple, "str": str, "__builtins__": {}}


def tidy(text):
    """Written-in values made tidy: + − becomes −, a coefficient of 1 goes, ^1 goes, and minus signs are real ones."""
    t = text
    # x − (−2) → x + 2, x + (−3) → x − 3 (after something it's taken from or added to; × (−2) keeps its brackets)
    # (not when it's squared: + (−8)² is + 64; a fraction before a letter keeps its brackets: − (1/2)x)
    def flip(m):
        sign = "-" if m.group(2) == "+" else "+"
        n = m.group(3)
        return f"{m.group(1)}{sign} ({n})" if "/" in n and re.match(r"[\w(]", m.group(4)) else f"{m.group(1)}{sign} {n}"
    # A negative number raised to a power after a sign is bracketed first: − −1² is − (−1)², which is − 1.
    t = re.sub(r"([-−+])\s*[-−](\d[\d.]*)(?=[\^²³])", r"\1 (-\2)", t)
    # Something it's taken from: a number, a bracket, a power, or a lone letter (x, not a word like "is").
    operand = r"(?:(?<=[\d)²³])|(?<![A-Za-z][A-Za-z])(?<=[A-Za-zθπσμλ]))"
    t = re.sub(operand + r"(\s*)([-−+])\s*\([-−](\d[\d.]*(?:/\d[\d.]*)?)\)(?![\^²³])(?=(.?))", flip, t)
    t = re.sub(r"\+\s*[-−]\s*", "- ", t)
    t = re.sub(r"[-−]\s*[-−]\s*", "+ ", t)
    # x − 0 → x, then 3(x + 2)(x) → 3(x + 2)x and (x)² → x² (but f(x), f′(x) and (m) stay)
    t = re.sub(r"(?<=[a-zθ])\s*[-−+]\s*0(?![\w.(√π])", "", t)
    t = re.sub(r"(?<=[\d)])\(([a-zθ])\)", r"\1", t)
    t = re.sub(r"(?<![^\s=+\-−(])\(([a-zθ])\)(?=[\^²³(])", r"\1", t)
    t = re.sub(r"(?<![\d.^/])1(?=[a-zA-Zπθ√(])(?!\s*\))", "", t)
    t = re.sub(r"\^1(?!\d|\.\d)", "", t)
    t = re.sub(r"(^|=\s*)\+\s*", r"\1", t)
    return t


def display(text):
    """For the screen: real minus signs where a hyphen is a minus."""
    t = re.sub(r"(?<=\S) - (?=\S)", " − ", text)
    return re.sub(r"(^|(?<=[\s=(\[^×|]))-(?=[\d\w(√π])", "−", t)


# ---------------------------------------------------------------------------------------------------------------
# Building a skill's versions.

BOX = re.compile(r"\[([^\[\]]*)\]")


def _fill(template, env, where):
    """{...} in template worked out with env."""
    def one(m):
        try:
            v = num(eval(m.group(1), env))
        except Exception as e:  # a mistake in the content file
            raise SkillError(f"{where}: can't work out {{{m.group(1)}}}: {e}")
        # A negative value raised to a power is bracketed: {h}² with h = −2 is (−2)², not −2².
        if v.startswith("-") and m.string[m.end():m.end() + 1] in ("²", "³", "^"):
            v = f"({v})"
        return v
    return re.sub(r"\{([^{}]+)\}", one, template)


def _boxes(line, env, where):
    """A laid-out line with its boxes: the text with ⟦0⟧, ⟦1⟧... where they go, and each box's answer and options."""
    boxes = []

    def one(m):
        body = m.group(1)
        ans, _, opts = body.partition(";")
        answer = tidy(_fill(ans.strip(), env, where))
        choose = [o.strip() for o in opts.split(",") if o.strip().startswith("choose ")]
        if choose:
            # One of a few words or signs to tap: [minimum ; choose maximum|minimum].
            choices = [x.strip() for x in choose[0][len("choose "):].split("|")]
            if answer not in choices:
                raise SkillError(f"{where}: the box answer '{answer}' isn't one of its choices {choices}")
            boxes.append({"answer": answer, "kind": "choice", "choices": choices})
            return f"⟦{len(boxes) - 1}⟧"
        options = [o.strip() for o in opts.split(",") if o.strip()]
        if "inequality" in options:
            # A whole inequality typed in one box: [x < {a} or x > {b} ; inequality].
            if inequality(answer) is None:
                raise SkillError(f"{where}: the box answer '{answer}' doesn't read as an inequality")
            box = {"answer": display(answer), "kind": "inequality"}
            for o in options:
                if re.fullmatch(r"\d+sf", o):
                    box["sf"] = int(o[:-2])
                elif re.fullmatch(r"\d+dp", o):
                    box["dp"] = int(o[:-2])
                elif o.startswith("tol "):
                    box["tolerance"] = o[4:].strip()
                elif o not in ("inequality", "exact"):
                    raise SkillError(f"{where}: unknown option '{o}' for an inequality")
            boxes.append(box)
            return f"⟦{len(boxes) - 1}⟧"
        e = parse(answer)
        if e is None:
            raise SkillError(f"{where}: the box answer '{answer}' doesn't read as maths")
        box = {"answer": answer, "kind": "expression" if e.variables() else "number"}
        for o in [o.strip() for o in opts.split(",") if o.strip()]:
            if o == "exact":
                box["exact"] = True
            elif re.fullmatch(r"\d+sf", o):
                box["sf"] = int(o[:-2])
            elif re.fullmatch(r"\d+dp", o):
                box["dp"] = int(o[:-2])
            elif o.startswith("tol "):
                box["tolerance"] = o[4:].strip()
            elif o == "rationalised":
                box["form"] = "rationalised"
            elif o in ("factorised", "square form"):
                if not e.variables():
                    raise SkillError(f"{where}: '{o}' is for an expression box, not '{answer}'")
                box["form"] = "factorised" if o == "factorised" else "square"
            else:
                raise SkillError(f"{where}: unknown box option '{o}'")
        if box.get("form") and not in_form(e, box["form"]):
            raise SkillError(f"{where}: the box answer '{answer}' isn't in the form it asks for ({box['form']})")
        boxes.append(box)
        return f"⟦{len(boxes) - 1}⟧"

    text = BOX.sub(one, line)
    return {"text": display(tidy(_fill(text, env, where))), "boxes": boxes}


def build(skill, where, seed):
    """A skill (as parsed from the content file) built into its versions (the app's JSON)."""
    for need in ("question", "answer"):
        if need not in skill:
            raise SkillError(f"{where}: a skill needs a q: line and an a: line")
    instances, seen = [], set()
    _Rand.rng = random.Random(seed)
    tries = 0
    while len(instances) < INSTANCES and tries < INSTANCES * 20:
        tries += 1
        env = dict(HELPERS)
        try:
            for name, expr in skill.get("let", []):
                try:
                    env[name] = eval(expr, env)
                except (ZeroDivisionError, ValueError, OverflowError):
                    raise  # these numbers don't work (a division by 0, a root of a negative): draw again
                except Exception as e:
                    raise SkillError(f"{where}: let: {name} = {expr}: {e}")
            if not all(eval(w, env) for w in skill.get("where", [])):
                continue
        except (ZeroDivisionError, ValueError, OverflowError):
            continue
        question = display(tidy(_fill(skill["question"], env, where)))
        if question in seen:
            continue
        seen.add(question)
        inst = {"question": question}
        if "diagram" in skill:
            import diagrams
            inst["diagram"] = _fill(skill["diagram"], env, where)
            try:
                diagrams.check(inst["diagram"])
            except diagrams.DiagramError as e:
                raise SkillError(f"{where}: diagram '{inst['diagram']}': {e}")
        inst["steps"] = []
        ors = skill.get("ors") or [[] for _ in skill.get("steps", [])]
        for st, alts in zip(skill.get("steps", []), ors):
            mark, body = _mark(st, where)
            line = _boxes(body, env, where)
            line["mark"] = mark
            if alts:
                line["or"] = [display(tidy(_fill(a, env, where))) for a in alts]
            inst["steps"].append(line)
        inst["answer"] = _boxes(skill["answer"], env, where)
        if not inst["answer"]["boxes"]:
            raise SkillError(f"{where}: the a: line needs at least one [box]")
        method = [s["mark"] for s in inst["steps"] if s["mark"] != "-"]
        inst["answer"]["mark"] = "A1" if method else "B1"
        if len(method) + 1 > MAX_MARKS:
            raise SkillError(f"{where}: {len(method) + 1} marks; at most {MAX_MARKS} (mark fewer steps, '- |', or split it)")
        if "explanation" in skill:
            inst["explanation"] = display(tidy(_fill(skill["explanation"], env, where)))
        slips = []
        for wrong, message in skill.get("slips", []):
            w = tidy(_fill(wrong, env, where))
            we = parse(w)
            if we is None:
                raise SkillError(f"{where}: the slip '{w}' doesn't read as maths")
            only = inst["answer"]["boxes"][0] if len(inst["answer"]["boxes"]) == 1 else None
            if only and only["kind"] in ("number", "expression") and equivalent(we, parse(only["answer"])):
                continue  # for these numbers the slip gives the right answer: leave it out
            slips.append({"answer": w, "message": display(tidy(_fill(message, env, where)))})
        if slips:
            inst["slips"] = slips
        instances.append(inst)
    if not instances:
        raise SkillError(f"{where}: no versions could be made (check the where: lines)")
    return instances


MAX_MARKS = 4
MARK = re.compile(r"^\s*(M1|A1|B1|-)\s*\|\s*")


def _mark(step, where):
    """A step's mark ("M1 | ...", "A1 | ...", "B1 | ...", or "- | ..." for a line of working with no mark of its own;
    M1 if it doesn't say) and the rest of the line."""
    m = MARK.match(step)
    if not m:
        return "M1", step
    return m.group(1), step[m.end():]
