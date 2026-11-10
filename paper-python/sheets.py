#!/usr/bin/env python3
"""
Printable PaperPy worksheet (HTML, sized to fit both A4 and US Letter).

    python3 sheets.py            # writes print/paperpy-kit.html
                                 #   page 1  rules
                                 #   page 2  blank worksheet
                                 #   page 3  worked example (examples/01_scores.py, input 6)

`paperpy.py prog.py --prep` fills in the printed part of a sheet (code, names,
hints); `paperpy.py prog.py --sheet key.html` fills in a whole run as an answer key.
Turn the HTML into PDFs with:  node tools/build_pdf.js
"""
from __future__ import annotations

import base64
import html
import math
import os

HERE = os.path.dirname(os.path.abspath(__file__))
FONT = os.path.join(HERE, "fonts", "PatrickHand-latin.woff2")

CODE_ROWS, RAM_ROWS, RAM_CELLS, FRAME_BOXES, FRAME_ROWS, OUT_ROWS = 30, 11, 10, 2, 4, 7
INPUT_CELLS = 20
CELL_CHARS = 4          # characters that fit in one RAM cell
CODE_WIDTH_MM = 66.5    # room for code text in one CODE row
ERRORS = [              # the four ERR boxes: code, which Python errors
    ("S", "SyntaxError · IndentationError"),
    ("?", "Name · Index · KeyError"),
    ("!", "Type · Value · ZeroDivision · AttributeError"),
    ("∞", "never ends: a lap changed nothing"),
]

e = html.escape


# ----------------------------------------------------------------- styles

def _font_face() -> str:
    if not os.path.exists(FONT):
        return ""
    with open(FONT, "rb") as fh:
        data = base64.b64encode(fh.read()).decode()
    return ("@font-face{font-family:'PaperPyHand';font-display:block;"
            f"src:url(data:font/woff2;base64,{data}) format('woff2');}}")


CSS = r"""
:root{
  --rule:#1b1f27; --line:#aab0bb; --faint:#e3e6eb; --muted:#5b6270; --soft:#f4f5f7; --wait:#eceef2;
  --ink:#1d3fae; --err:#b42318; --typed:#262b35; --paper:#ffffff;
  --sans:'Inter','Liberation Sans','Helvetica Neue',Arial,sans-serif;
  --mono:'JetBrains Mono','DejaVu Sans Mono',Menlo,Consolas,monospace;
  --hand:'PaperPyHand','Patrick Hand','Comic Sans MS','Segoe Print',cursive;
}
*{box-sizing:border-box;margin:0;padding:0}
@page{size:auto}
html,body{background:#dfe2e7}
body{font-family:var(--sans);color:var(--rule);-webkit-print-color-adjust:exact;print-color-adjust:exact}
.page{width:190mm;height:260mm;margin:8mm auto;background:var(--paper);position:relative;overflow:hidden;
  display:flex;flex-direction:column;gap:2mm}
@media screen{.page{box-shadow:0 0 0 8mm var(--paper),0 2mm 10mm 8mm rgba(0,0,0,.18);margin:16mm auto}}
@media print{html,body{background:none}.page{margin:0;break-after:page}.page:last-child{break-after:auto}}
.ink{font-family:var(--hand);color:var(--ink);font-size:11.5pt;line-height:1}
.ink s{text-decoration:line-through;text-decoration-thickness:1.2px;opacity:.75}
.typed,.typed *{font-family:var(--mono);color:var(--typed);font-variant-ligatures:none;font-feature-settings:'liga' 0,'calt' 0}
.typed{font-size:7.6pt}

/* header */
.head{height:11mm;display:flex;align-items:center;gap:3mm;border-bottom:.6mm solid var(--rule);flex:none}
.brand{font-weight:800;font-size:15pt;letter-spacing:-.02em;display:flex;align-items:center;gap:1mm}
.brand b{background:var(--rule);color:#fff;border-radius:1.2mm;padding:.3mm 1.4mm;font-weight:800}
.field{font-size:7pt;text-transform:uppercase;letter-spacing:.06em;color:var(--muted);display:flex;align-items:flex-end;gap:1.5mm;white-space:nowrap}
.blank{display:inline-block;border-bottom:.25mm solid var(--line);min-width:34mm;height:5mm;text-transform:none;letter-spacing:0;line-height:5mm;padding-left:1mm}
.blank .ink{font-size:12pt}
.blank .typed{font-size:8.5pt}
.blank.short{min-width:9mm}
.status{margin-left:auto;display:flex;align-items:center;gap:1.4mm;font-size:6.5pt;font-weight:700;letter-spacing:.05em;white-space:nowrap;text-transform:uppercase}
.status .by{font-weight:500;color:var(--muted);text-transform:none;letter-spacing:0}
.chk{width:4.6mm;height:4.6mm;border:.3mm solid var(--rule);border-radius:.8mm;display:grid;place-items:center;flex:none}
.chk .ink{font-size:12pt}
.chk .typed{font-size:8pt;font-weight:800}
.arrow{color:var(--muted);font-weight:400;font-size:9pt}

/* panels */
.main{display:flex;gap:2.5mm;height:194mm;flex:none}
.right{flex:1;display:flex;flex-direction:column;gap:2.5mm;min-width:0}
.panel{border:.35mm solid var(--rule);border-radius:1.5mm;overflow:hidden;position:relative;background:var(--paper)}
.ptitle{height:5mm;display:flex;align-items:center;gap:2mm;padding:0 1.8mm;background:var(--rule);color:#fff;font-size:7pt;font-weight:800;letter-spacing:.12em;white-space:nowrap}
.ptitle small{font-weight:500;letter-spacing:.01em;font-size:6pt;opacity:.82;text-transform:none}
.ptitle small b{font-weight:800;font-family:var(--mono)}
.more{font-size:6pt;color:var(--muted);padding:1mm 1.8mm}

/* code */
.code{width:104mm}
.mhead{display:grid;grid-template-columns:6mm 6mm 1fr 24mm;height:3.8mm;font-size:5.5pt;color:var(--muted);text-transform:uppercase;letter-spacing:.08em;border-bottom:.3mm solid var(--line);align-items:center}
.mhead span{display:grid;place-items:center;height:100%}
.mhead span:nth-child(3){justify-items:start;padding-left:1.4mm}
.mhead span:last-child{background:var(--soft);border-left:.3mm solid var(--line)}
.cl{height:6mm;display:grid;grid-template-columns:6mm 6mm 1fr 24mm;border-bottom:.2mm solid var(--faint);align-items:center}
.cl:last-child{border-bottom:0}
.cl .g{height:100%;border-right:.2mm solid var(--faint);display:grid;place-items:center}
.cl .g .typed{font-size:7pt;font-weight:700;letter-spacing:.02em;color:var(--muted)}
.cl .n{font-family:var(--mono);font-size:6.5pt;color:var(--muted);height:100%;display:flex;align-items:center;justify-content:flex-end;padding-right:1.2mm;border-right:.3mm solid var(--line)}
.cl .t{height:100%;display:flex;align-items:center;white-space:pre;overflow:hidden;padding-left:1.4mm;
  background-image:repeating-linear-gradient(to right,transparent 0,transparent 6.8mm,var(--faint) 6.8mm,var(--faint) 7mm);background-position:1.4mm 0}
.cl.wait .t{background-color:var(--wait)}
.cl .t .typed{font-size:8.27pt}
.cl .m{height:100%;border-left:.3mm solid var(--line);display:flex;align-items:center;padding:0 1mm;overflow:hidden;white-space:nowrap;background:var(--soft)}
.cl .m .ink{font-size:10pt}
.cl .m .it{margin-right:1.7mm}
.cl .m .hint{font-size:5.6pt;color:var(--muted);letter-spacing:.04em}

/* RAM + frames */
.grid{display:grid;grid-template-columns:16mm repeat(10,1fr)}
.grid>div{border-right:.2mm solid var(--faint);border-bottom:.2mm solid var(--line);height:7mm;display:flex;align-items:center;justify-content:center;overflow:hidden;white-space:nowrap;position:relative}
.grid>div.nm{justify-content:flex-start;padding-left:1.2mm;border-right:.3mm solid var(--line);background:var(--soft)}
.grid>div.nm .typed{font-size:7pt}
.grid>div.idx{height:4mm;font-family:var(--mono);font-size:5.5pt;color:var(--muted);background:var(--soft);border-bottom:.3mm solid var(--line)}
.grid>div.idx.nm{font-family:var(--sans);text-transform:uppercase;letter-spacing:.08em;font-size:5pt}
.grid .ink{font-size:11pt}
.grid .typed{font-size:6.8pt}
.grid .ink sup{font-size:7.5pt;margin-right:.6mm;vertical-align:.9mm}
.grid .rowx::after{content:'';position:absolute;left:0;right:0;top:50%;border-top:.35mm solid var(--ink);opacity:.7}
.frames{flex:1;display:flex;flex-direction:column}
.fbox{margin:1.6mm 1.6mm 0;border:.3mm dashed var(--rule);border-radius:1.2mm;position:relative;overflow:hidden}
.fbox .fh{height:5.6mm;display:flex;align-items:center;gap:1.6mm;padding:0 1.4mm;font-size:6pt;color:var(--muted);border-bottom:.3mm solid var(--line);text-transform:uppercase;letter-spacing:.06em;white-space:nowrap}
.fbox .fh .ink{font-size:11pt;text-transform:none;letter-spacing:0}
.fbox .fh .typed{font-size:7.4pt;text-transform:none;letter-spacing:0}
.fbox .fh .blank{min-width:18mm;height:4.4mm}
.fbox .grid{grid-template-columns:14mm repeat(10,1fr)}
.fbox .grid>div{height:6.2mm}
.fbox .ret{height:6mm;display:flex;align-items:center;gap:2mm;padding-left:1.4mm;font-size:6pt;color:var(--muted);background:var(--soft);text-transform:uppercase;letter-spacing:.06em}
.fbox .ret .ink{text-transform:none;letter-spacing:0}
.fbox.dead::after{content:'';position:absolute;inset:0;
  background:linear-gradient(to top right,transparent calc(50% - .3mm),rgba(29,63,174,.28) calc(50% - .3mm),rgba(29,63,174,.28) calc(50% + .3mm),transparent calc(50% + .3mm))}

/* input */
.inp{display:grid;grid-template-columns:repeat(10,1fr)}
.inp>div{height:6.5mm;border-right:.2mm solid var(--faint);border-bottom:.2mm solid var(--line);display:flex;align-items:center;justify-content:center;position:relative;overflow:hidden;white-space:nowrap}
.inp>div:nth-child(10n){border-right:0}
.inp>div i{position:absolute;left:.6mm;top:.3mm;font-style:normal;font-family:var(--mono);font-size:4.6pt;color:var(--muted)}
.inp .typed{font-size:7.4pt}
.inp>div.used::after{content:'';position:absolute;left:12%;right:12%;top:55%;border-top:.45mm solid var(--ink);opacity:.8;transform:rotate(-6deg)}

/* bottom */
.bottom{display:flex;gap:2.5mm;height:49mm;flex:none}
.out{flex:1}
.ol{height:6mm;display:grid;grid-template-columns:6mm 1fr;border-bottom:.2mm solid var(--faint);align-items:center}
.ol:last-child{border-bottom:0}
.ol .n{font-family:var(--mono);font-size:6pt;color:var(--muted);text-align:center;border-right:.3mm solid var(--line);height:100%;display:grid;place-items:center}
.ol .t{padding-left:2mm;white-space:pre;overflow:hidden}
.err{width:66mm;display:flex;flex-direction:column}
.eb{flex:1;padding:1.6mm 2mm;display:flex;flex-direction:column;gap:1mm}
.er{display:grid;grid-template-columns:4.6mm 5mm 1fr;align-items:center;gap:1.2mm;font-size:6pt;color:var(--muted);height:5mm}
.er .sym{font-weight:800;font-size:9pt;color:var(--err);text-align:center}
.er.on{color:var(--rule)}
.el{display:flex;align-items:flex-end;gap:1.5mm;border-bottom:.25mm solid var(--line);font-size:6pt;color:var(--muted);text-transform:uppercase;letter-spacing:.06em;min-height:6.5mm;padding-bottom:.5mm}
.el .ink{font-size:11pt;text-transform:none;letter-spacing:0;line-height:1.1}
.el .typed{text-transform:none;letter-spacing:0}
.el.why{flex:1}
.circ{display:inline-grid;place-items:center;width:4.4mm;height:4.4mm;border:.4mm solid var(--err);border-radius:50%;font-family:var(--sans);font-size:7pt;font-weight:800;line-height:1;color:var(--err)}
.stamp{position:absolute;left:13mm;top:150mm;transform:rotate(-7deg);font-size:13pt;font-weight:800;letter-spacing:.16em;color:var(--err);border:.6mm solid var(--err);border-radius:1.6mm;padding:1.2mm 3mm;background:#fff;z-index:2;opacity:.88;text-align:center}
.stamp small{display:block;font-size:6.5pt;letter-spacing:.04em;font-weight:600;margin-top:.5mm}
"""


def document(pages: list[str], title: str = "PaperPy") -> str:
    return (
        "<!doctype html><html lang='en'><head><meta charset='utf-8'>"
        "<meta name='viewport' content='width=device-width,initial-scale=1'>"
        f"<title>{e(title)}</title><style>{_font_face()}{CSS}{RULES_CSS}</style></head><body>"
        + "".join(pages) + "</body></html>"
    )


# ----------------------------------------------------------------- helpers

def ink(text: str) -> str:
    """Handwriting: what the person writes during the run."""
    return f"<span class='ink'>{text}</span>"


def typed(text: str, style: str = "") -> str:
    """Printed: what paperpy --prep fills in before the run."""
    s = f" style='{style}'" if style else ""
    return f"<span class='typed'{s}>{text}</span>"


def span_of(text: str) -> int:
    return max(1, math.ceil(len(text) / CELL_CHARS))


def cell_history(versions) -> list[dict]:
    """Per-index cell history of a list/dict/set across its versions."""
    cells: list[dict] = []
    for _, snap in versions:
        for i, v in enumerate(snap):
            if i >= len(cells):
                cells.append({"hist": [v], "dead": False})
            elif cells[i]["dead"]:
                cells[i] = {"hist": cells[i]["hist"] + [v], "dead": False}
            elif cells[i]["hist"][-1] != v:
                cells[i]["hist"].append(v)
        for c in cells[len(snap):]:
            c["dead"] = True
    return cells


def entry_rows(entries) -> list[tuple[bool, list]]:
    """One name's RAM entries as sheet rows: (whole row slashed, cells).
    Plain values share a row (old ones slashed); a list/dict gets its own row,
    one item per cell."""
    groups, run = [], []
    for ent in entries:
        if ent.kind == "box":
            if run:
                groups.append(("vals", run))
                run = []
            groups.append(("box", ent))
        else:
            run.append(ent)
    if run:
        groups.append(("vals", run))
    rows = []
    for gi, (kind, data) in enumerate(groups):
        last_group = gi == len(groups) - 1
        cells = []
        if kind == "vals":
            for vi, ent in enumerate(data):
                current = last_group and vi == len(data) - 1
                body = e(ent.text) if current else f"<s>{e(ent.text)}</s>"
                cells.append((ink(body), span_of(ent.text)))
        else:
            for c in cell_history(data.versions):
                old = "".join(f"<sup><s>{e(h)}</s></sup>" for h in c["hist"][:-1])
                cur = e(c["hist"][-1])
                cur = f"<s>{cur}</s>" if c["dead"] else cur
                size = min(1.0, CELL_CHARS / max(1, len(c["hist"][-1])))
                style = f" style='font-size:{11 * max(size, .55):.1f}pt'" if size < 1 else ""
                cells.append((f"<span class='ink'{style}>{old}{cur}</span>", 1))
        rows.append((kind == "box" and not last_group, cells))
    return rows


def grid_rows(rows, max_rows: int, cells_per_row: int = RAM_CELLS) -> tuple[str, int]:
    """HTML for grid rows (name_html, slashed, cells), wrapping long rows;
    returns (html, number of rows that did not fit)."""
    lines = []
    for name, slashed, cells in rows:
        chunk, used, first = [], 0, True
        for body, span in cells:
            span = min(span, cells_per_row)
            if used + span > cells_per_row:
                lines.append((name if first else "〃", slashed, chunk))
                chunk, used, first = [], 0, False
            chunk.append((body, span))
            used += span
        lines.append((name if first else "〃", slashed, chunk))
    out, hidden = [], max(0, len(lines) - max_rows)
    for name, slashed, chunk in lines[:max_rows]:
        out.append(f"<div class='nm'>{name}</div>")
        used = 0
        for body, span in chunk:
            cls = " class='rowx'" if slashed else ""
            out.append(f"<div{cls} style='grid-column:span {span}'>{body}</div>")
            used += span
        out.extend("<div></div>" for _ in range(cells_per_row - used))
    for _ in range(max_rows - min(len(lines), max_rows)):
        out.append("<div class='nm'></div>" + "<div></div>" * cells_per_row)
    return "".join(out), hidden


def marks_html(marks: list[str]) -> str:
    if all(m == "|" for m in marks):
        n = len(marks)
        groups = ["<s>||||</s>"] * (n // 5) + (["|" * (n % 5)] if n % 5 else [])
        return ink(" ".join(groups) if n <= 15 else f"{' '.join(groups[:3])} ({n})")
    if all(m in ("T", "F") for m in marks):
        shown = marks if len(marks) <= 9 else marks[:8] + ["…"]
        return ink("".join(f"<span class='it'>{m}</span>" for m in shown))
    shown = marks if len(marks) <= 7 else marks[:6] + ["…"]
    return ink("".join(f"<s class='it'>{e(m)}</s>" if m != "…" else m for m in shown))


HEAD_HINTS = {"laps": "laps", "T/F": "T / F", "def": "↓ runs when called"}


# ----------------------------------------------------------------- worksheet

def worksheet(prep=None, res=None, stamp: str | None = None, note: str | None = None) -> str:
    """A worksheet page.
    prep (paperpy.Prep): prints the code, names and ?/! hints  -> ready to run.
    res  (paperpy.Result): also writes the run in handwriting -> answer key."""
    err = res.error if res is not None else (prep.error if prep is not None else None)
    err_ink = res is not None
    title = os.path.basename(prep.path) if prep is not None else ""

    # header -----------------------------------------------------------------
    if prep is None:
        box, by = "", ""
    elif prep.error:
        box, by = typed("✗", "color:var(--err)"), "<span class='by'>by paperpy — fix it first</span>"
    else:
        box, by = typed("✓"), "<span class='by'>by paperpy</span>"
    head = (
        "<header class='head'>"
        "<div class='brand'>Paper<b>Py</b></div>"
        f"<div class='field'>program <span class='blank'>{typed(e(title)) if title else ''}</span></div>"
        f"<div class='field'>sheet <span class='blank short'>{ink('1') if res is not None else ''}</span></div>"
        f"<div class='status'><div class='chk'>{box}</div>syntax checked {by}"
        "<span class='arrow'>→</span>run</div>"
        "</header>"
    )

    # code strip -------------------------------------------------------------
    lines = prep.lines if prep is not None else []
    marks = res.marks if res is not None else {}
    rows = []
    for i in range(1, CODE_ROWS + 1):
        g = t = m = ""
        wait = ""
        if i <= len(lines):
            raw = lines[i - 1].rstrip()
            fs = min(8.27, CODE_WIDTH_MM / max(1, len(raw) * 0.6 * 0.3528))
            t = typed(e(raw), f"font-size:{fs:.2f}pt") if raw else ""
            wait = " wait" if i in prep.waits else ""
            if err and err.line == i:
                g = ink(f"<span class='circ'>{e(err.code)}</span>") if err_ink else \
                    f"<span class='circ'>{e(err.code)}</span>"
            elif prep.hints.get(i):
                g = typed(prep.hints[i])
            if marks.get(i):
                m = marks_html(marks[i])
            elif i in prep.heads:
                m = f"<span class='hint'>{HEAD_HINTS[prep.heads[i]]}</span>"
        rows.append(f"<div class='cl{wait}'><div class='g'>{g}</div><div class='n'>{i}</div>"
                    f"<div class='t'>{t}</div><div class='m'>{m}</div></div>")
    more = f"<div class='more'>+{len(lines) - CODE_ROWS} lines on the next sheet</div>" \
        if len(lines) > CODE_ROWS else ""
    code = (
        "<section class='panel code'>"
        "<div class='ptitle'>CODE <small>check: <b>?</b> might be missing · <b>!</b> might not be allowed</small></div>"
        "<div class='mhead'><span>?!</span><span>#</span><span>code</span><span>laps · tests</span></div>"
        + "".join(rows) + more + "</section>"
    )

    # RAM ---------------------------------------------------------------------
    ram_list = []
    if prep is not None:
        scope = res.scopes[0] if res is not None and res.scopes else None
        fixed = dict(prep.names)
        extra = [n for n in (scope.rows if scope else {}) if n not in fixed]
        for name in [n for n, _ in prep.names] + extra:
            label = typed(e(name)) if name in fixed else ink(e(name))
            if fixed.get(name):
                ram_list.append((label, False, [(typed(e(fixed[name])), span_of(fixed[name]))]))
            elif scope and name in scope.rows:
                ram_list += [(label, x, cells) for x, cells in entry_rows(scope.rows[name])]
            else:
                ram_list.append((label, False, []))
    idx = "<div class='idx nm'>name</div>" + "".join(f"<div class='idx'>{n}</div>" for n in range(RAM_CELLS))
    ram_body, hidden = grid_rows(ram_list, RAM_ROWS)
    ram = (
        "<section class='panel'>"
        "<div class='ptitle'>RAM <small>slash the old value · write the new one to its right</small></div>"
        f"<div class='grid'>{idx}{ram_body}</div>"
        + (f"<div class='more'>+{hidden} more rows</div>" if hidden else "")
        + "</section>"
    )

    # INPUT -------------------------------------------------------------------------
    vals = prep.inputs if prep is not None else []
    used = res.inputs_used if res is not None else 0
    cells, n = [], 0
    for i, v in enumerate(vals):
        span = min(span_of(v), 10)
        n += 1
        cls = " class='used'" if i < used else ""
        cells.append(f"<div{cls} style='grid-column:span {span}'><i>{n}</i>{typed(e(v))}</div>")
    filled = sum(min(span_of(v), 10) for v in vals)
    for _ in range(max(0, INPUT_CELLS - filled)):
        n += 1
        cells.append(f"<div><i>{n}</i></div>")
    inp = (
        "<section class='panel'>"
        "<div class='ptitle'>INPUT <small>one value per <b>input()</b>, in order · strike it when taken</small></div>"
        f"<div class='inp'>{''.join(cells)}</div></section>"
    )

    # frames --------------------------------------------------------------------
    boxes = []
    calls = res.scopes[1:] if res is not None else []
    templates = []
    if prep is not None and res is None and prep.frames:
        templates = (prep.frames * FRAME_BOXES)[:FRAME_BOXES]   # one function: both boxes
    for k in range(FRAME_BOXES):
        dead = ""
        if k < len(calls):
            sc = calls[k]
            who = ink(e(sc.label.replace("#", " #")))
            frm = ink(f"L{sc.call_line}") if sc.call_line else ""
            body, _ = grid_rows([(typed(e(n)), x, cells) for n, ents in sc.rows.items()
                                 for x, cells in entry_rows(ents)], FRAME_ROWS)
            ret = ink(e(sc.ret)) if sc.status == "returned" else (ink("✗") if sc.status == "error" else "")
            dead = " dead" if sc.status == "returned" else ""
        elif k < len(templates):
            fn, names = templates[k]
            who = typed(e(fn) + "()") + "<span class='blank' style='min-width:8mm'></span>"
            frm = "<span class='blank short'></span>"
            body, _ = grid_rows([(typed(e(n)), False, []) for n in names], FRAME_ROWS)
            ret = ""
        else:
            who = "<span class='blank'></span>"
            frm = "<span class='blank short'></span>"
            body, _ = grid_rows([], FRAME_ROWS)
            ret = ""
        boxes.append(f"<div class='fbox{dead}'><div class='fh'>call {who} from line {frm}</div>"
                     f"<div class='grid'>{body}</div><div class='ret'>return {ret}</div></div>")
    extra_calls = f"<div class='more'>+{len(calls) - FRAME_BOXES} more calls — continue on a new sheet</div>" \
        if len(calls) > FRAME_BOXES else ""
    frames = (
        "<section class='panel frames'>"
        "<div class='ptitle'>FRAMES <small>one box per call · cross it out when it returns</small></div>"
        + "".join(boxes) + extra_calls + "</section>"
    )

    # OUT -------------------------------------------------------------------------
    outs = res.out if res is not None else []
    ol = []
    for i in range(OUT_ROWS):
        t = ink(e(outs[i][1])) if i < len(outs) else ""
        ol.append(f"<div class='ol'><div class='n'>{i + 1}</div><div class='t'>{t}</div></div>")
    if len(outs) > OUT_ROWS:
        ol[-1] = (f"<div class='ol'><div class='n'>…</div><div class='t more'>+{len(outs) - OUT_ROWS + 1}"
                  " more lines on the next sheet</div></div>")
    out = "<section class='panel out'><div class='ptitle'>OUT</div>" + "".join(ol) + "</section>"

    # ERR -------------------------------------------------------------------------
    mark = ink if err_ink else typed
    rows = []
    for code_, label in ERRORS:
        on = bool(err and err.code == code_)
        tick = mark("✓") if on else ""
        rows.append(f"<div class='er{' on' if on else ''}'><div class='chk'>{tick}</div>"
                    f"<span class='sym'>{code_}</span><span>{label}</span></div>")
    line_c = why_c = ""
    if err:
        line_c = mark(f"L{err.line}" if err.line else "?")
        why_c = mark(e(note or short_note(err)))
    elif res is not None:
        why_c = ink("none — ran to the end")
    errp = (
        "<section class='panel err'><div class='ptitle'>ERR <small>the first error stops the run</small></div>"
        f"<div class='eb'>{''.join(rows)}<div class='el'>line {line_c}</div>"
        f"<div class='el why'>why {why_c}</div></div></section>"
    )

    stamp_html = f"<div class='stamp'>{stamp}</div>" if stamp else ""
    return (
        f"<section class='page sheet'>{stamp_html}{head}"
        f"<div class='main'>{code}<div class='right'>{ram}{inp}{frames}</div></div>"
        f"<div class='bottom'>{out}{errp}</div></section>"
    )


def short_note(err) -> str:
    if err.code == "S":
        return err.msg
    if err.code == "∞":
        if err.kind == "RecursionError":
            return "calls keep stacking: no stopping case"
        return "a lap changed nothing" if err.proven else "still looping — check by hand"
    msg = f"{err.kind}: {err.msg}"
    return msg if len(msg) <= 56 else msg[:53] + "…"


# ----------------------------------------------------------------- rules page

RULES_CSS = r"""
.rules{gap:3.5mm}
.rules .head{height:13mm}
.rules .head .t1{font-weight:800;font-size:13pt;letter-spacing:-.01em}
.rules .head .t2{font-size:8pt;color:var(--muted)}
.rbody{flex:1;display:grid;grid-template-columns:70mm 1fr;gap:7mm;min-height:0}
.side{display:flex;flex-direction:column;gap:5mm}
.lbl{font-size:6.5pt;font-weight:800;letter-spacing:.14em;text-transform:uppercase;color:var(--muted);margin-bottom:1.6mm}
.map{position:relative;width:70mm;height:96mm}
.map>div{position:absolute;border:.3mm solid var(--rule);border-radius:1mm;padding:1mm 1.3mm;overflow:hidden;background:#fff}
.map b{display:block;font-size:6.5pt;letter-spacing:.1em}
.map span{display:block;font-size:5.8pt;line-height:1.25;color:var(--muted);margin-top:.3mm}
.map .hd{border:0;border-bottom:.4mm solid var(--rule);border-radius:0;padding:0 0 .6mm}
.map .hd,.map .row{display:flex;gap:2mm;align-items:center}
.map .hd b,.map .row b,.map .hd span,.map .row span{display:inline;margin:0}
.map .hd{align-items:flex-end}
.errs{display:grid;grid-template-columns:7mm 1fr;gap:1.4mm 2.4mm;align-items:baseline;font-size:7.4pt;line-height:1.3}
.errs .k{font-weight:800;font-size:10pt;color:var(--err);text-align:center}
.legend{display:grid;grid-template-columns:17mm 1fr;gap:1.6mm 2.4mm;align-items:center;font-size:7.4pt;line-height:1.25}
.legend .k{text-align:center}
.legend .k .typed{font-size:8pt;font-weight:700}
.legend .k .ink{font-size:12pt}
.legend .shade{display:inline-block;width:14mm;height:4mm;background:var(--wait);border:.2mm solid var(--line)}
.legend .circ{width:4.6mm;height:4.6mm}
.steps{display:flex;flex-direction:column;gap:4.2mm;font-size:9.1pt;line-height:1.42}
.phase{font-size:6.8pt;font-weight:800;letter-spacing:.14em;text-transform:uppercase;color:#fff;background:var(--rule);border-radius:.8mm;padding:.7mm 2mm;display:flex;gap:2mm;align-items:baseline}
.phase small{font-weight:500;letter-spacing:.01em;text-transform:none;font-size:7.4pt;opacity:.85}
.step{display:grid;grid-template-columns:6.5mm 1fr;gap:1.6mm;align-items:start}
.step .no{width:5.4mm;height:5.4mm;border-radius:50%;background:var(--soft);border:.3mm solid var(--line);display:grid;place-items:center;font-weight:800;font-size:7.4pt;margin-top:.2mm}
.step b{font-weight:800}
.step code,.legend code{font-family:var(--mono);font-size:7.8pt;background:var(--soft);border-radius:.6mm;padding:0 .7mm;font-variant-ligatures:none}
.step .cmd{display:block;font-family:var(--mono);font-size:7.8pt;background:var(--rule);color:#fff;border-radius:.8mm;padding:1mm 2mm;margin:1mm 0 .4mm;font-variant-ligatures:none}
.step .q{font-family:var(--mono);font-weight:800;color:var(--err)}
"""


def rules() -> str:
    """One page: how to use the sheet. Python itself works the way you know it."""
    q = lambda t: f"<span class='q'>{t}</span>"  # noqa: E731

    zones = [  # (left, top, width, height) on a 70 x 96 mm map of the sheet
        ("hd", (0, 0, 70, 4.4), "PaperPy", "header · tick: syntax checked"),
        ("", (0, 5.6, 38.2, 70.2), "CODE", "your program, one line per row · ?/! marks the lines to check · "
                                           "laps · tests on the right · shaded = waits for a call"),
        ("", (39.4, 5.6, 30.6, 31), "RAM", "every variable · slash the old value, write the new one to its right"),
        ("row", (39.4, 37.6, 30.6, 6.6), "INPUT", "values for input()"),
        ("", (39.4, 45.2, 30.6, 30.6), "FRAMES", "one box per function call"),
        ("", (0, 77, 44.6, 19), "OUT", "what the program prints"),
        ("", (45.6, 77, 24.4, 19), "ERR", "first error: tick its kind, line, why"),
    ]
    boxes = []
    for cls, (x, y, w, h), name, desc in zones:
        c = f" class='{cls}'" if cls else ""
        boxes.append(f"<div{c} style='left:{x}mm;top:{y}mm;width:{w}mm;height:{h}mm'>"
                     f"<b>{name}</b><span>{desc}</span></div>")
    sheet_map = f"<div><div class='lbl'>The sheet</div><div class='map'>{''.join(boxes)}</div></div>"

    legend_rows = [
        (typed("?"), "this line reads something that might be missing"),
        (typed("!"), "this line does something that might not be allowed"),
        ("<span class='shade'></span>", "a function body: waits until it's called"),
        (ink("<s>0</s> <s>8</s> 13"), "old values slashed, the last one is current"),
        (ink("→ a"), "the same object as row <code>a</code>"),
        (typed("def L1"), "a function, defined on line 1"),
        (ink("<s>||||</s> ||"), "laps (strike every fifth)"),
        (ink("T F"), "if tests"),
        (ink("<s>8</s> <s>5</s> <s>9</s>"), "for-loop items, struck as they're used"),
        ("<span class='circ'>!</span>", "where the run stopped"),
    ]
    legend = ("<div><div class='lbl'>Marks</div><div class='legend'>"
              + "".join(f"<div class='k'>{k}</div><div>{v}</div>" for k, v in legend_rows)
              + "</div></div>")

    errs = ("<div><div class='lbl'>Errors (tick one in ERR)</div><div class='errs'>"
            "<div class='k'>S</div><div>SyntaxError, IndentationError: nothing runs</div>"
            "<div class='k'>?</div><div>NameError, IndexError, KeyError, or no INPUT value left</div>"
            "<div class='k'>!</div><div>TypeError, ValueError, ZeroDivisionError, AttributeError</div>"
            "<div class='k'>∞</div><div>never ends: a lap that changed nothing</div>"
            "</div></div>")

    def step(n, body):
        return f"<div class='step'><div class='no'>{n}</div><div>{body}</div></div>"

    steps = "".join([
        "<div class='phase'>Before <small>let paperpy do this part</small></div>",
        step(1, "<b>Fill in the sheet.</b> This prints your code, ticks the syntax check, lists the "
                "variables, puts in your inputs and marks every line that can fail:"
                "<span class='cmd'>python3 paperpy.py prog.py --prep -i 6 -i bob</span>"
                "By hand instead: copy one line per row (one indent = one guide), check the syntax, tick the box."),
        step(2, "<b>Write your test inputs</b> in INPUT, in the order the program will ask for them."),
        "<div class='phase'>Run <small>from line 1, pen on the line that's running</small></div>",
        step(3, f"<b>On a marked line, ask first.</b> {q('?')} Is everything it reads there: the variable has "
                f"a value, the index has a cell, the key exists, an INPUT value is left? "
                f"{q('!')} Is what it does allowed for these values? A no is an error, see 8."),
        step(4, "<b>Storing a value:</b> slash the variable's old value and write the new one to its right. "
                "Never erase. A list or dict gets one item per cell (cell number = index). "
                "A second name for the same object: write <code>→ name</code>."),
        step(5, "<b>input():</b> take the first INPUT value that isn't struck, strike it, and copy the prompt "
                "and the value onto the next OUT line."),
        step(6, "<b>Loops and ifs:</b> in <i>laps · tests</i> add a tally for every lap and T or F for every "
                "test. For loops: write the items there and strike each one as it's used."),
        step(7, "<b>Calls:</b> fill the next FRAME box with the function, the call number, the line it came "
                "from and the parameters. On return, write the value at RETURN, cross the box out and carry "
                "on at the calling line."),
        "<div class='phase'>Stop</div>",
        step(8, "<b>The first error stops the run.</b> Circle it in the ?! column, tick its kind in ERR, "
                "write the line and why. OUT keeps what was already printed."),
        step(9, "<b>Never ends:</b> back at the top of a loop, and the last lap slashed nothing in RAM and "
                "struck nothing in INPUT? Then nothing can change: tick ∞."),
        "<div class='phase'>After</div>",
        step(10, "<b>Check your run</b> against the answer key (<code>--sheet key.html</code> draws it as a "
                 "filled-in sheet):<span class='cmd'>python3 paperpy.py prog.py -i 6 -i bob</span>"),
    ])

    head = (
        "<header class='head'><div class='brand'>Paper<b>Py</b></div>"
        "<div><div class='t1'>Rules</div>"
        "<div class='t2'>How to use the sheet. Python itself works the way you already know it.</div></div>"
        "</header>"
    )
    return (f"<section class='page rules'>{head}<div class='rbody'>"
            f"<div class='side'>{sheet_map}{legend}{errs}</div><div class='steps'>{steps}</div>"
            "</div></section>")


# ----------------------------------------------------------------- build

def main():
    import paperpy

    example = os.path.join(HERE, "examples", "01_scores.py")
    p, res = paperpy.prep(example, inputs=["6"]), paperpy.run(example, inputs=["6"])
    p.path = res.path = "01_scores.py"
    os.makedirs(os.path.join(HERE, "print"), exist_ok=True)
    pages = [
        rules(),
        worksheet(),
        worksheet(p, res, note="'best: ' + 9 — str + int",
                  stamp="WORKED EXAMPLE<small>typed: paperpy --prep -i 6 · handwritten: the run</small>"),
    ]
    target = os.path.join(HERE, "print", "paperpy-kit.html")
    with open(target, "w", encoding="utf-8") as fh:
        fh.write(document(pages, "PaperPy kit"))
    print(f"wrote {os.path.relpath(target, HERE)}")


if __name__ == "__main__":
    main()
