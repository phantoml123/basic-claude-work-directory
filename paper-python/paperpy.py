#!/usr/bin/env python3
"""
PaperPy answer key.

Runs a Python program the same way the PaperPy paper system does --
PASS 1 (compile: the BICEP scan) and PASS 2 (run: RAM, OUT, FRAMES and the
NAME -> TYPE -> VALUE gates) -- and prints what your paper sheet should say,
so you can check a run you did by hand.

    python3 paperpy.py program.py                 # RAM / FRAMES / OUT / ERR
    python3 paperpy.py program.py --trace         # + every write, in order
    python3 paperpy.py program.py --sheet key.html  # filled-in worksheet page
    python3 paperpy.py program.py -i 5 -i bob     # answers for input() calls

Only the standard library is needed (Python 3.10+).
"""
from __future__ import annotations

import argparse
import ast
import builtins
import inspect
import sys
import types
from collections import Counter
from dataclasses import dataclass, field

# ---------------------------------------------------------------- error codes

# One capital letter per error, written circled on paper: (T) at L10.
ERROR_CODES = {
    "IndentationError": "I",
    "SyntaxError": "S",
    "UnboundLocalError": "N",
    "NameError": "N",
    "TypeError": "T",
    "AttributeError": "A",
    "ZeroDivisionError": "Z",
    "IndexError": "X",
    "KeyError": "K",
    "ValueError": "V",
    "RecursionError": "∞",
}

CODE_INFO = {  # code -> (name, where it is caught on paper)
    "S": ("syntax", "PASS 1"),
    "I": ("indent", "PASS 1"),
    "N": ("name", "NAME gate"),
    "T": ("type", "TYPE gate"),
    "A": ("attribute", "TYPE gate"),
    "Z": ("zero division", "VALUE gate"),
    "X": ("index", "VALUE gate"),
    "K": ("key", "VALUE gate"),
    "V": ("value", "VALUE gate"),
    "∞": ("never ends", "LOOP guard"),
    "?": ("other", "not on the card"),
}

BICEP = {
    "B": "Brackets and quotes must balance",
    "I": "Indent: a ':' line is followed by a deeper block; dedent only to an old level",
    "C": "Colon: if/elif/else/for/while/def/class/try/except/with lines end in ':'",
    "E": "Equals: '=' only stores into a name; tests use '=='",
    "P": "Python words: keywords spelled and used right, print(...) has brackets",
}


def error_code(exc_type: type) -> str:
    for klass in exc_type.__mro__:
        if klass.__name__ in ERROR_CODES:
            return ERROR_CODES[klass.__name__]
    return "?"


def bicep_letter(exc: SyntaxError) -> str:
    """Which BICEP check a compile error belongs to."""
    if isinstance(exc, IndentationError):
        return "I"
    m = (exc.msg or "").lower()
    if any(s in m for s in ("never closed", "unmatched", "does not match", "unterminated")):
        return "B"
    if "expected ':'" in m:
        return "C"
    if "'=='" in m or "cannot assign" in m:
        return "E"
    return "P"


# ------------------------------------------------------------- paper notation

MAX_TEXT = 32
MAX_ITEMS = 12


def paper(v, home: str | None = None, depth: int = 0) -> str:
    """A value the way you write it on paper. The value shows its own type:
    5 int, 5.0 float, '5' str, T/F bool, Ø None, [..] list, ƒL3 function."""
    if v is None:
        return "Ø"
    if v is True:
        return "T"
    if v is False:
        return "F"
    if isinstance(v, (int, float)):
        return repr(v)
    if isinstance(v, str):
        r = repr(v)
        return r if len(r) <= MAX_TEXT else r[: MAX_TEXT - 2] + "…" + r[-1]
    if depth > 2:
        return "…"
    if isinstance(v, (list, tuple, set, frozenset)):
        items = list(v) if not isinstance(v, (set, frozenset)) else sorted(v, key=repr)
        parts = [paper(x, home, depth + 1) for x in items[:MAX_ITEMS]]
        if len(items) > MAX_ITEMS:
            parts.append("…")
        inner = ", ".join(parts)
        if isinstance(v, list):
            return f"[{inner}]"
        if isinstance(v, tuple):
            return f"({inner},)" if len(v) == 1 else f"({inner})"
        return f"{{{inner}}}" if v else "set()"
    if isinstance(v, dict):
        parts = [f"{paper(k, home, depth + 1)}: {paper(x, home, depth + 1)}"
                 for k, x in list(v.items())[:MAX_ITEMS]]
        if len(v) > MAX_ITEMS:
            parts.append("…")
        return "{" + ", ".join(parts) + "}"
    if isinstance(v, range):
        step = f", {v.step}" if v.step != 1 else ""
        return f"range({v.start}, {v.stop}{step})"
    if isinstance(v, types.FunctionType):
        if home and v.__code__.co_filename == home and v.__name__ != "<lambda>":
            return f"ƒL{v.__code__.co_firstlineno}"
        return f"ƒ{v.__name__}"
    if isinstance(v, (types.BuiltinFunctionType, types.MethodType)):
        return f"ƒ{getattr(v, '__name__', '?')}"
    if isinstance(v, types.ModuleType):
        return f"⟨{v.__name__}⟩"
    if isinstance(v, type):
        return f"class {v.__name__}"
    return f"<{type(v).__name__}>"


def snapshot(obj, home) -> tuple:
    """Cell contents of a list / dict / set, one string per RAM cell."""
    if isinstance(obj, list):
        return tuple(paper(x, home, 1) for x in obj)
    if isinstance(obj, dict):
        return tuple(f"{paper(k, home, 1)}:{paper(x, home, 1)}" for k, x in obj.items())
    return tuple(sorted(paper(x, home, 1) for x in obj))


def box_text(obj_type: type, cells: tuple) -> str:
    inner = ", ".join(cells)
    if obj_type is list:
        return f"[{inner}]"
    if obj_type is dict:
        return "{" + inner.replace(":", ": ") + "}"
    return "{" + inner + "}" if cells else "set()"


# ---- loop guard support: is this value fully visible on paper? -------------

SAFE_IMPORTS = {"math", "string"}


def is_plain(v, depth: int = 0) -> bool:
    """True if the whole state of v is written in RAM (no hidden state)."""
    if v is None or isinstance(v, (bool, int, float, str, range)):
        return True
    if isinstance(v, types.FunctionType):
        return v.__closure__ is None and all(
            d is None or isinstance(d, (bool, int, float, str, tuple)) for d in (v.__defaults__ or ()))
    if isinstance(v, types.BuiltinFunctionType):
        return v.__self__ is None or isinstance(v.__self__, types.ModuleType)
    if isinstance(v, types.ModuleType):
        return v.__name__ in SAFE_IMPORTS
    if depth > 8:
        return False
    if isinstance(v, (list, tuple, set, frozenset)):
        return all(is_plain(x, depth + 1) for x in v)
    if isinstance(v, dict):
        return all(is_plain(k, depth + 1) and is_plain(x, depth + 1) for k, x in v.items())
    return False


def guard_allowed(tree: ast.AST) -> bool:
    """The 'a lap that changes nothing never ends' rule only holds when the
    program is deterministic and keeps no hidden state."""
    for node in ast.walk(tree):
        if isinstance(node, (ast.Yield, ast.YieldFrom, ast.Await, ast.ClassDef,
                             ast.Global, ast.Nonlocal)):
            return False
        if isinstance(node, ast.Name) and node.id in ("input", "iter", "next", "open"):
            return False
        if isinstance(node, ast.Import) and any(a.name.split(".")[0] not in SAFE_IMPORTS for a in node.names):
            return False
        if isinstance(node, ast.ImportFrom) and (node.module or "").split(".")[0] not in SAFE_IMPORTS:
            return False
    return True


# ------------------------------------------------------------- data model

@dataclass
class Entry:
    """One thing written in a RAM row."""
    kind: str               # 'v' value | '@' alias | 'box' list/dict/set (cells)
    line: int | None
    text: str = ""
    vtype: type | None = None
    obj: object = None
    versions: list = field(default_factory=list)  # box: [(line, cells), ...]

    def same(self, val, home) -> bool:
        if self.kind in ("@", "box"):
            return val is self.obj
        return type(val) is self.vtype and paper(val, home) == self.text

    def history(self) -> list[str]:
        if self.kind == "box":
            return [box_text(type(self.obj), cells) for _, cells in self.versions]
        return [self.text]


@dataclass
class Scope:
    """The global RAM, or one function FRAME."""
    label: str
    func: str | None = None
    call_line: int | None = None
    def_line: int | None = None
    rows: dict = field(default_factory=dict)      # name -> [Entry, ...]
    ret: str | None = None
    status: str = "active"                        # active | returned | error
    exc_flag: bool = False
    last_line: int | None = None
    laps: dict = field(default_factory=dict)      # while line -> state at last lap


@dataclass
class Header:
    kind: str           # 'if' | 'for' | 'while'
    line: int
    body_start: int
    body_end: int
    targets: list       # for-loop names


@dataclass
class ErrorInfo:
    code: str
    line: int | None
    kind: str
    msg: str
    bicep: str | None = None
    col: int | None = None
    proven: bool = True


@dataclass
class Result:
    path: str
    lines: list
    compiled: bool = False
    scopes: list = field(default_factory=list)
    out: list = field(default_factory=list)       # [(source line, text)]
    error: ErrorInfo | None = None
    steps: int = 0
    executed: set = field(default_factory=set)
    marks: dict = field(default_factory=dict)     # line -> ['|', 'T', "8", ...]
    log: list = field(default_factory=list)
    guard: bool = False
    note: str | None = None


class NeverEnds(BaseException):
    """Raised by the loop guard (BaseException so user `except Exception`
    blocks cannot swallow it)."""

    def __init__(self, line: int, proven: bool):
        super().__init__(line)
        self.line, self.proven = line, proven


def scan_headers(tree: ast.AST) -> dict[int, Header]:
    heads = {}
    for node in ast.walk(tree):
        if isinstance(node, (ast.If, ast.For, ast.While)) and node.body:
            start, end = node.body[0].lineno, node.body[-1].end_lineno
            if start == node.lineno:          # one-line block: nothing to mark
                continue
            kind = {ast.If: "if", ast.For: "for", ast.While: "while"}[type(node)]
            targets = []
            if isinstance(node, ast.For):
                tgt = node.target
                elts = tgt.elts if isinstance(tgt, (ast.Tuple, ast.List)) else [tgt]
                targets = [e.id for e in elts if isinstance(e, ast.Name)]
            heads[node.lineno] = Header(kind, node.lineno, start, end, targets)
    return heads


# ------------------------------------------------------------- the tracer

class Out:
    """Collects printed text, remembering which line printed it."""

    def __init__(self, tracer: "Tracer"):
        self.tracer, self.chunks = tracer, []

    def write(self, s: str) -> int:
        cur = self.tracer.cur
        self.chunks.append((cur[1] if cur else None, str(s)))
        return len(s)

    def flush(self):
        pass

    def lines(self) -> list:
        done, text, src = [], "", None
        for line, chunk in self.chunks:
            parts = chunk.split("\n")
            if src is None:
                src = line
            text += parts[0]
            for part in parts[1:]:
                done.append((src, text))
                text, src = part, (line if part else None)
        if text:
            done.append((src, text))
        return done


class Tracer:
    def __init__(self, path: str, headers: dict, step_limit: int, guard: bool):
        self.path, self.headers = path, headers
        self.step_limit, self.guard = step_limit, guard
        self.steps = 0
        self.ram = Scope("RAM")
        self.scopes = [self.ram]
        self.by_frame: dict = {}
        self.calls = Counter()
        self.owners: dict = {}        # id(obj) -> (obj, scope, name, entry)
        self.log: list = []
        self.cur = None               # (scope, line, frame) running right now
        self.globals = None
        self.skip_globals: set = set()
        self.executed: set = set()
        self.marks: dict = {}
        self.internal: str | None = None

    # -- trace callbacks ---------------------------------------------------
    def on_call_event(self, frame, event, arg):
        code = frame.f_code
        if code.co_filename != self.path:
            return None
        if code.co_name != "<module>":
            if code.co_name.startswith("<") or not code.co_flags & inspect.CO_OPTIMIZED:
                return None            # lambdas, genexprs, class bodies
        try:
            self.enter(frame)
        except RecursionError:
            pass
        except Exception as e:         # never let a tracer bug look like a user error
            self.internal = repr(e)
        return self.on_local_event

    def on_local_event(self, frame, event, arg):
        try:
            if event == "line":
                self.line(frame)
            elif event == "return":
                self.leave(frame, arg)
            elif event == "exception":
                scope = self.by_frame.get(frame)
                if scope:
                    scope.exc_flag = True
        except NeverEnds:
            raise
        except RecursionError:
            pass                       # the user's recursion ran out of room; reported below
        except Exception as e:
            self.internal = repr(e)
        return self.on_local_event

    # -- events ------------------------------------------------------------
    def enter(self, frame):
        self.sync()
        code = frame.f_code
        if code.co_name == "<module>":
            scope, self.globals = self.ram, frame.f_globals
        elif frame in self.by_frame:       # a generator resuming
            scope = self.by_frame[frame]
            scope.status = "active"
        else:
            name = code.co_name
            self.calls[name] += 1
            back = frame.f_back
            call_line = back.f_lineno if back is not None and back.f_code.co_filename == self.path else None
            scope = Scope(f"{name}#{self.calls[name]}", name, call_line, code.co_firstlineno)
            self.scopes.append(scope)
        self.by_frame[frame] = scope
        self.cur = (scope, code.co_firstlineno, frame)
        self.sync()                         # parameters go into the new frame

    def line(self, frame):
        self.steps += 1
        if self.steps > self.step_limit:
            raise NeverEnds(frame.f_lineno, proven=False)
        self.sync()
        scope = self.by_frame.get(frame)
        if scope is None:
            return
        line = frame.f_lineno
        scope.exc_flag = False
        self.executed.add(line)
        self.mark_branch(scope, frame, line)
        self.cur = (scope, line, frame)
        if self.guard:
            self.loop_guard(scope, frame, line)

    def leave(self, frame, value):
        self.sync()
        scope = self.by_frame.get(frame)
        if scope is None:
            return
        prev = self.headers.get(scope.last_line)
        if prev and prev.kind == "if":
            self.marks.setdefault(prev.line, []).append("F")
        scope.last_line = None
        if scope is not self.ram:
            if scope.exc_flag:
                scope.status = "error"
            else:
                scope.status, scope.ret = "returned", paper(value, self.path)
        if not frame.f_code.co_flags & (inspect.CO_GENERATOR | inspect.CO_COROUTINE):
            del self.by_frame[frame]
        back = frame.f_back
        self.cur = (self.by_frame[back], back.f_lineno, back) if back in self.by_frame else None

    # -- RAM bookkeeping -----------------------------------------------------
    def sync(self):
        """Write every change since the last event into RAM, credited to the
        line that was running."""
        if self.cur is None:
            return
        scope, line, frame = self.cur
        if self.globals is not None:
            self.diff(self.ram, self.globals, line, scope)
        if scope is not self.ram:
            self.diff(scope, frame.f_locals, line, scope)
        for obj, owner, name, entry in list(self.owners.values()):
            cells = snapshot(obj, self.path)
            if cells != entry.versions[-1][1]:
                entry.versions.append((line, cells))
                self.log.append((self.steps, scope.label, line, owner.label, name, box_text(type(obj), cells)))

    def diff(self, scope: Scope, mapping, line, where: Scope):
        for name, val in list(mapping.items()):
            if name.startswith(".") or (scope is self.ram and (
                    name in self.skip_globals or (name.startswith("__") and name.endswith("__")))):
                continue
            rows = scope.rows.get(name)
            if rows and rows[-1].same(val, self.path):
                continue
            entry = self.new_entry(scope, name, val, line)
            scope.rows.setdefault(name, []).append(entry)
            self.log.append((self.steps, where.label, line, scope.label, name, entry.history()[-1]))

    def new_entry(self, scope, name, val, line) -> Entry:
        if isinstance(val, (list, dict, set)):
            own = self.owners.get(id(val))
            if own and own[0] is val and own[1].status == "active" and not (own[1] is scope and own[2] == name):
                where = "" if own[1] in (scope, self.ram) else f" ({own[1].label})"
                return Entry("@", line, f"@{own[2]}{where}", obj=val)
            entry = Entry("box", line, obj=val, versions=[(line, snapshot(val, self.path))])
            self.owners[id(val)] = (val, scope, name, entry)
            return entry
        return Entry("v", line, paper(val, self.path), type(val))

    # -- marks on the CODE strip ----------------------------------------------
    def mark_branch(self, scope, frame, line):
        prev = self.headers.get(scope.last_line)
        if prev and scope.last_line != line:
            inside = prev.body_start <= line <= prev.body_end
            marks = self.marks.setdefault(prev.line, [])
            if prev.kind == "if":
                marks.append("T" if inside else "F")
            elif inside and prev.kind == "while":
                marks.append("|")
            elif inside:
                loc = frame.f_locals
                vals = [paper(loc[t], self.path) for t in prev.targets if t in loc]
                marks.append(",".join(vals) if vals else "|")
        scope.last_line = line

    # -- the loop guard --------------------------------------------------------
    def loop_guard(self, scope, frame, line):
        for head in list(scope.laps):
            h = self.headers[head]
            if not h.line <= line <= h.body_end:
                del scope.laps[head]          # we left that loop
        h = self.headers.get(line)
        if not h or h.kind != "while":
            return
        state = self.state_key(frame)
        if state is None:
            scope.laps.pop(line, None)
        elif scope.laps.get(line) == state:
            raise NeverEnds(line, proven=True)
        else:
            scope.laps[line] = state

    def state_key(self, frame):
        parts, f = [], frame
        while f is not None and f in self.by_frame:
            items = []
            for k, v in f.f_locals.items():
                if f.f_code.co_name == "<module>" and (
                        k in self.skip_globals or (k.startswith("__") and k.endswith("__"))):
                    continue
                if not is_plain(v):
                    return None
                items.append((k, repr(v)))
            parts.append((f.f_code.co_name, f.f_lineno, tuple(sorted(items))))
            f = f.f_back
        return repr(parts)


# ------------------------------------------------------------- running

def run(path: str, src: str | None = None, inputs: list[str] | None = None,
        step_limit: int = 5000) -> Result:
    if src is None:
        with open(path, encoding="utf-8") as fh:
            src = fh.read()
    res = Result(path=path, lines=src.splitlines())

    # PASS 1 -- Python compiles the whole file before running a single line.
    try:
        code = compile(src, path, "exec")
    except SyntaxError as e:
        res.error = ErrorInfo(error_code(type(e)), e.lineno, type(e).__name__, e.msg,
                              bicep=bicep_letter(e), col=e.offset)
        return res
    res.compiled = True

    # PASS 2 -- run it.
    tree = ast.parse(src)
    tracer = Tracer(path, scan_headers(tree), step_limit, guard_allowed(tree))
    res.guard = tracer.guard
    g = {"__name__": "__main__", "__file__": path, "__builtins__": builtins}
    tracer.skip_globals = set(g)
    out = Out(tracer)
    answers = list(inputs or [])

    def paper_input(prompt=""):
        out.write(str(prompt))
        if not answers:
            raise EOFError("input() has no answer -- pass one with -i VALUE")
        value = answers.pop(0)
        out.write(value + "\n")
        return value

    saved = sys.stdout, builtins.input, sys.getrecursionlimit()
    sys.stdout, builtins.input = out, paper_input
    sys.setrecursionlimit(300)
    sys.settrace(tracer.on_call_event)
    try:
        exec(code, g)
    except NeverEnds as e:
        how = "a lap changed nothing in RAM" if e.proven else f"still running after {step_limit} steps"
        res.error = ErrorInfo("∞", e.line, "NeverEnds", how, proven=e.proven)
    except SystemExit:
        pass
    except Exception as e:
        ours, tb = [], e.__traceback__
        while tb is not None:
            if tb.tb_frame.f_code.co_filename == path:
                ours.append(tb.tb_lineno)
            tb = tb.tb_next
        line = ours[-1] if ours else None
        msg = str(e) if not isinstance(e, KeyError) else f"key {e} is not in the dict"
        if isinstance(e, RecursionError):
            line = ours[-2] if len(ours) > 1 else line    # the call that keeps recursing
            msg = "frames never stop stacking (no base case reached)"
        res.error = ErrorInfo(error_code(type(e)), line, type(e).__name__, msg)
    finally:
        sys.settrace(None)
        sys.stdout, builtins.input = saved[0], saved[1]
        sys.setrecursionlimit(saved[2])

    res.scopes, res.out, res.steps = tracer.scopes, out.lines(), tracer.steps
    res.executed, res.marks, res.log = tracer.executed, tracer.marks, tracer.log
    if tracer.internal:
        res.note = f"answer-key tracer hiccup (results may be incomplete): {tracer.internal}"
    return res


# ------------------------------------------------------------- text report

def row_history(entries: list[Entry]) -> list[str]:
    return [t for e in entries for t in e.history()]


def squeeze(items: list[str], full: bool, keep: int = 4) -> str:
    if not full and len(items) > 2 * keep + 1:
        items = items[:keep] + [f"…(+{len(items) - 2 * keep})…"] + items[-keep:]
    return " → ".join(items)


def describe(err: ErrorInfo, res: Result) -> list[str]:
    name, where = CODE_INFO.get(err.code, CODE_INFO["?"])
    src = res.lines[err.line - 1].strip() if err.line and err.line <= len(res.lines) else ""
    head = f"ERR  ({err.code}) {name}"
    head += f" at L{err.line}" if err.line else ""
    head += f"   [{where}]"
    out = [head]
    if src:
        out.append(f"     L{err.line}: {src}")
    if err.code in ("S", "I"):
        out.append(f"     BICEP check {err.bicep}: {BICEP[err.bicep]}")
        out.append(f"     Python says: {err.kind}: {err.msg}")
        out.append("     PASS 1 failed, so nothing runs: RAM and OUT stay empty.")
    elif err.kind == "RecursionError":
        out.append("     loop guard: every call opens a new frame and none ever returns "
                   "-- no base case is reached.")
    elif err.code == "∞":
        if err.proven:
            out.append("     loop guard: the lap ended with RAM exactly as it started, "
                       "so the test can never change.")
        else:
            out.append(f"     {err.msg} (not proven: the program reads input or keeps "
                       "hidden state, so check by hand)")
    else:
        out.append(f"     Python says: {err.kind}: {err.msg}")
    return out


def render_text(res: Result, trace: bool = False, full: bool = False) -> str:
    bar = "═" * 64
    w = []
    w.append(f"PaperPy answer key ─ {res.path}")
    w.append(bar)
    if not res.compiled:
        w.append("PASS 1 · COMPILE   ✗ BICEP check failed")
        w.append("")
        w.extend(describe(res.error, res))
        w.append(bar)
        return "\n".join(w)
    w.append(f"PASS 1 · COMPILE   ✓ BICEP clean ({len(res.lines)} lines)")
    w.append(f"PASS 2 · RUN       {res.steps} line steps")

    def scope_rows(scope: Scope):
        width = max([len(n) for n in scope.rows] + [6])
        for name, entries in scope.rows.items():
            w.append(f"  {name:<{width}}  {squeeze(row_history(entries), full)}")
            last = entries[-1]
            if last.kind == "box" and isinstance(last.obj, list) and 0 < len(last.versions[-1][1]) <= 12:
                cells = "  ".join(f"{i}:{c}" for i, c in enumerate(last.versions[-1][1]))
                w.append(f"  {'':<{width}}  cells  {cells}")

    w.append("")
    w.append("RAM")
    if res.scopes and res.scopes[0].rows:
        scope_rows(res.scopes[0])
    else:
        w.append("  (empty)")

    frames = res.scopes[1:]
    shown = frames if full or len(frames) <= 10 else frames[:6] + [None] + frames[-3:]
    for scope in shown:
        if scope is None:
            w.append("")
            w.append(f"  … {len(frames) - 9} more frames (use --full) …")
            continue
        w.append("")
        call = f"   called from L{scope.call_line}" if scope.call_line else ""
        w.append(f"FRAME {scope.label}{call}")
        scope_rows(scope)
        if scope.status == "returned":
            w.append(f"  ⏎       {scope.ret}")
        elif scope.status == "error":
            w.append("  ⏎       ✗ (stopped by the error)")
        else:
            w.append("  ⏎       … (still running when the program stopped)")

    w.append("")
    w.append("OUT")
    if res.out:
        width = max(len(t) for _, t in res.out)
        for src, text in res.out:
            w.append(f"  {text:<{width}}   ← L{src}" if src else f"  {text}")
    else:
        w.append("  (nothing printed)")

    if res.marks:
        w.append("")
        w.append("CODE MARKS  (| = one lap, values = for-loop items, T/F = if tests)")
        for line in sorted(res.marks):
            w.append(f"  L{line:<3} {squeeze(res.marks[line], full, keep=6).replace(' → ', ' ')}")

    w.append("")
    if res.error:
        w.extend(describe(res.error, res))
    else:
        w.append("ERR  none ─ the program ran to the end")

    if trace:
        w.append("")
        w.append("TRACE  (every RAM write, in order)")
        for step, where, line, owner, name, text in res.log:
            place = name if owner == "RAM" else f"{owner}.{name}"
            w.append(f"  #{step:<4} L{line:<3} {place} = {text}")
    if res.note:
        w.append("")
        w.append(f"note: {res.note}")
    w.append(bar)
    return "\n".join(w)


# ------------------------------------------------------------- CLI

def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description="PaperPy answer key: what your paper sheet should say.")
    ap.add_argument("program", help="the .py file you ran on paper")
    ap.add_argument("-i", "--input", action="append", default=[], metavar="VALUE",
                    help="answer for the next input() call (repeat for more)")
    ap.add_argument("--trace", action="store_true", help="also list every RAM write in order")
    ap.add_argument("--full", action="store_true", help="never shorten long histories")
    ap.add_argument("--sheet", metavar="FILE.html", help="also write a filled-in worksheet page")
    ap.add_argument("--steps", type=int, default=5000, help="step limit for the loop guard")
    args = ap.parse_args(argv)

    res = run(args.program, inputs=args.input, step_limit=args.steps)
    print(render_text(res, trace=args.trace, full=args.full))
    if args.sheet:
        import sheets
        with open(args.sheet, "w", encoding="utf-8") as fh:
            fh.write(sheets.document([sheets.worksheet(res)], title="PaperPy answer key"))
        print(f"sheet written: {args.sheet}")
    return 1 if res.error else 0


if __name__ == "__main__":
    sys.exit(main())
