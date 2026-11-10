#!/usr/bin/env python3
"""
Printable PaperPy pages (HTML, sized to fit both A4 and US Letter).

    python3 sheets.py            # writes print/paperpy-kit.html
                                 #   page 1  reference card
                                 #   page 2  blank worksheet
                                 #   page 3  worked example (examples/01_scores.py)

`paperpy.py prog.py --sheet key.html` uses worksheet() to fill a sheet in.
Turn the HTML into PDFs with:  node tools/build_pdf.js
"""
from __future__ import annotations

import base64
import html
import math
import os

HERE = os.path.dirname(os.path.abspath(__file__))
FONT = os.path.join(HERE, "fonts", "PatrickHand-latin.woff2")

CODE_ROWS, RAM_ROWS, RAM_CELLS, FRAME_BOXES, FRAME_ROWS, OUT_ROWS = 29, 13, 10, 2, 4, 7
CELL_CHARS = 4          # characters that fit in one RAM cell
GATES = {"S": "PASS 1", "I": "PASS 1", "N": "NAME gate", "T": "TYPE gate", "A": "TYPE gate",
         "Z": "VALUE gate", "X": "VALUE gate", "K": "VALUE gate", "V": "VALUE gate",
         "∞": "LOOP guard", "?": "—"}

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
  --rule:#1b1f27; --line:#aab0bb; --faint:#e3e6eb; --muted:#5b6270; --soft:#f4f5f7;
  --ink:#1d3fae; --err:#b42318; --paper:#ffffff;
  --sans:'Inter','Liberation Sans','Helvetica Neue',Arial,sans-serif;
  --mono:'JetBrains Mono','DejaVu Sans Mono',Menlo,Consolas,monospace;
  --hand:'PaperPyHand','Patrick Hand','Comic Sans MS','Segoe Print',cursive;
}
*{box-sizing:border-box;margin:0;padding:0}
@page{size:auto;margin:0}
html,body{background:#dfe2e7}
body{font-family:var(--sans);color:var(--rule);-webkit-print-color-adjust:exact;print-color-adjust:exact}
.page{width:190mm;height:260mm;margin:8mm auto;background:var(--paper);position:relative;overflow:hidden;
  display:flex;flex-direction:column;gap:2mm;padding:0}
@media screen{.page{box-shadow:0 0 0 8mm var(--paper),0 2mm 10mm 8mm rgba(0,0,0,.18);margin:16mm auto}}
@media print{html,body{background:none}.page{margin:0;break-after:page}.page:last-child{break-after:auto}}
.ink{font-family:var(--hand);color:var(--ink);font-size:11.5pt;line-height:1}
.ink s,.ink .x{text-decoration:line-through;text-decoration-thickness:1.2px;opacity:.75}
.mono,code,.c,.cl .n,.tbl td:first-child,.grid>div.idx{font-variant-ligatures:none;font-feature-settings:'liga' 0,'calt' 0}
.mono{font-family:var(--mono)}
.muted{color:var(--muted)}

/* ---------- sheet header */
.head{height:11mm;display:flex;align-items:center;gap:4mm;border-bottom:.6mm solid var(--rule);flex:none}
.brand{font-weight:800;font-size:15pt;letter-spacing:-.02em;display:flex;align-items:center;gap:1mm}
.brand b{background:var(--rule);color:#fff;border-radius:1.2mm;padding:.3mm 1.4mm;font-weight:800}
.field{font-size:7pt;text-transform:uppercase;letter-spacing:.06em;color:var(--muted);display:flex;align-items:flex-end;gap:1.5mm}
.blank{display:inline-block;border-bottom:.25mm solid var(--line);min-width:34mm;height:5mm;text-transform:none;letter-spacing:0;color:var(--ink);font-family:var(--hand);font-size:12pt;line-height:5mm;padding-left:1mm}
.blank.short{min-width:12mm}
.passes{margin-left:auto;display:flex;align-items:center;gap:1.2mm;font-size:6.5pt;font-weight:700;letter-spacing:.05em;white-space:nowrap}
.passes .lt{font-size:7pt;font-weight:800;margin-left:.8mm;color:var(--rule)}
.chk{width:4.6mm;height:4.6mm;border:.3mm solid var(--rule);border-radius:.8mm;display:grid;place-items:center;font-size:6pt;font-weight:700;position:relative}
.chk .ink{font-size:12pt}
.arrow{color:var(--muted);font-weight:400;font-size:9pt}

/* ---------- panels */
.main{display:flex;gap:2.5mm;height:186mm;flex:none}
.right{flex:1;display:flex;flex-direction:column;gap:2.5mm;min-width:0}
.panel{border:.35mm solid var(--rule);border-radius:1.5mm;overflow:hidden;position:relative;background:var(--paper)}
.ptitle{height:5mm;display:flex;align-items:center;gap:2mm;padding:0 1.8mm;background:var(--rule);color:#fff;font-size:7pt;font-weight:800;letter-spacing:.12em}
.ptitle small{font-weight:500;letter-spacing:.01em;font-size:6pt;opacity:.8;text-transform:none}
.ptitle .sp{margin-left:auto}

/* code strip */
.code{width:104mm}
.cl{height:6mm;display:grid;grid-template-columns:6mm 6mm 1fr 24mm;border-bottom:.2mm solid var(--faint);align-items:center}
.cl:last-child{border-bottom:0}
.cl .g{height:100%;border-right:.2mm solid var(--faint);display:grid;place-items:center}
.cl .n{font-family:var(--mono);font-size:6.5pt;color:var(--muted);text-align:right;padding-right:1.2mm;height:100%;display:flex;align-items:center;justify-content:flex-end;border-right:.3mm solid var(--line)}
.cl .t{height:100%;display:flex;align-items:center;white-space:nowrap;overflow:hidden;
  background-image:repeating-linear-gradient(to right,transparent 0,transparent 6.8mm,var(--faint) 6.8mm,var(--faint) 7mm);background-position:1.2mm 0;padding-left:1.4mm}
.cl .t .ink{font-size:11.5pt}
.cl .m{height:100%;border-left:.3mm solid var(--line);display:flex;align-items:center;gap:.9mm;padding:0 1mm;overflow:hidden;white-space:nowrap;background:var(--soft)}
.cl .m .ink{font-size:10pt}
.cl .m .it{margin-right:1.7mm}
.mhead{display:grid;grid-template-columns:12mm 1fr 24mm;height:3.8mm;font-size:5.5pt;color:var(--muted);text-transform:uppercase;letter-spacing:.08em;border-bottom:.3mm solid var(--line);align-items:center}
.mhead span:first-child{padding-left:1.2mm}
.mhead span:nth-child(2){padding-left:1.4mm}
.mhead span:last-child{text-align:center;background:var(--soft);height:100%;display:grid;place-items:center;border-left:.3mm solid var(--line)}

/* RAM + frames grid */
.grid{display:grid;grid-template-columns:16mm repeat(10,1fr)}
.grid>div{border-right:.2mm solid var(--faint);border-bottom:.2mm solid var(--line);height:7mm;display:flex;align-items:center;justify-content:center;overflow:hidden;white-space:nowrap;position:relative}
.grid>div.nm{justify-content:flex-start;padding-left:1.2mm;border-right:.3mm solid var(--line);background:var(--soft)}
.grid>div.idx{height:4mm;font-family:var(--mono);font-size:5.5pt;color:var(--muted);background:var(--soft);border-bottom:.3mm solid var(--line)}
.grid>div.idx.nm{font-family:var(--sans);text-transform:uppercase;letter-spacing:.08em;font-size:5pt}
.grid .ink{font-size:11pt}
.grid .ink sup{font-size:7.5pt;margin-right:.6mm;vertical-align:.9mm}
.grid .rowx::after{content:'';position:absolute;left:0;right:0;top:50%;border-top:.35mm solid var(--ink);opacity:.7}
.frames{flex:1;display:flex;flex-direction:column}
.fbox{margin:1.6mm 1.6mm 0;border:.3mm dashed var(--rule);border-radius:1.2mm;position:relative;overflow:hidden}
.fbox .fh{height:5.6mm;display:flex;align-items:center;gap:2mm;padding:0 1.4mm;font-size:6pt;color:var(--muted);border-bottom:.3mm solid var(--line);text-transform:uppercase;letter-spacing:.06em}
.fbox .fh .ink{font-size:11pt;text-transform:none;letter-spacing:0}
.fbox .grid{grid-template-columns:14mm repeat(10,1fr)}
.fbox .grid>div{height:6.2mm}
.fbox .ret{height:6mm;display:flex;align-items:center;gap:2mm;padding-left:1.4mm;font-size:6.5pt;color:var(--muted);background:var(--soft)}
.fbox.dead::after{content:'';position:absolute;inset:0;
  background:linear-gradient(to top right,transparent calc(50% - .35mm),rgba(29,63,174,.28) calc(50% - .3mm),rgba(29,63,174,.28) calc(50% + .3mm),transparent calc(50% + .35mm))}
.more{font-size:6pt;color:var(--muted);padding:1mm 1.8mm}

/* bottom */
.bottom{display:flex;gap:2.5mm;height:49mm;flex:none}
.out{flex:1}
.ol{height:6mm;display:grid;grid-template-columns:6mm 1fr;border-bottom:.2mm solid var(--faint);align-items:center}
.ol:last-child{border-bottom:0}
.ol .n{font-family:var(--mono);font-size:6pt;color:var(--muted);text-align:center;border-right:.3mm solid var(--line);height:100%;display:grid;place-items:center}
.ol .t{padding-left:2mm;white-space:pre;overflow:hidden}
.err{width:62mm;display:flex;flex-direction:column}
.errbody{flex:1;display:grid;grid-template-columns:17mm 1fr;gap:0 2mm;padding:2mm;align-items:start}
.bigc{width:15mm;height:15mm;border:.35mm dashed var(--line);border-radius:50%;display:grid;place-items:center;grid-row:span 2}
.bigc.on{border:.6mm solid var(--err)}
.bigc .ink{font-size:24pt;color:var(--err)}
.ef{font-size:6pt;color:var(--muted);text-transform:uppercase;letter-spacing:.06em;border-bottom:.25mm solid var(--line);height:6.5mm;display:flex;align-items:flex-end;gap:1.5mm;padding-bottom:.5mm}
.ef .ink{font-size:11.5pt;text-transform:none;letter-spacing:0}
.enote{grid-column:1 / -1;margin-top:3mm;font-size:6pt;color:var(--muted);border-bottom:.25mm solid var(--line);min-height:13mm;padding-bottom:.6mm;display:flex;align-items:flex-end;gap:1.5mm;text-transform:uppercase;letter-spacing:.06em}
.enote .ink{font-size:10pt;line-height:1.15;text-transform:none;letter-spacing:0}
.circ{display:inline-grid;place-items:center;width:4.2mm;height:4.2mm;border:.3mm solid currentColor;border-radius:50%;font-size:6pt;font-weight:800;line-height:1}
.ink .circ{font-family:var(--sans);font-size:6.5pt;color:var(--err);border-width:.4mm}
.foot{height:7mm;flex:none;display:flex;align-items:center;gap:2.2mm;font-size:6pt;color:var(--muted);border-top:.3mm solid var(--line);white-space:nowrap}
.foot .circ{width:3.6mm;height:3.6mm;font-size:5.4pt;margin-right:.4mm}
.foot b{color:var(--rule)}
.foot .seq{margin-left:auto;font-weight:700;color:var(--rule);letter-spacing:.04em}
.stamp{position:absolute;left:13mm;top:132mm;transform:rotate(-7deg);font-size:13pt;font-weight:800;letter-spacing:.16em;color:var(--err);border:.6mm solid var(--err);border-radius:1.6mm;padding:1.2mm 3mm;background:#fff;z-index:2;opacity:.85}
.stamp small{display:block;font-size:6.5pt;letter-spacing:.06em;font-weight:600;text-align:center;margin-top:.4mm}

/* ---------- reference card */
.card .head{height:13mm}
.card .sub{font-size:7.5pt;color:var(--muted)}
.cols{flex:1;columns:3;column-gap:4mm;column-fill:auto;font-size:6.9pt;line-height:1.32;min-height:0}
.sec{break-inside:avoid;margin-bottom:2.4mm}
.sec h3{font-size:7pt;font-weight:800;letter-spacing:.1em;text-transform:uppercase;background:var(--rule);color:#fff;padding:.6mm 1.4mm;border-radius:.8mm;margin-bottom:1mm;display:flex;gap:1.5mm;align-items:center}
.sec h3 span{font-weight:500;letter-spacing:.02em;text-transform:none;opacity:.8;margin-left:auto;font-size:6pt}
.sec p{margin:.6mm 0}
.sec code,.sec .c{font-family:var(--mono);font-size:6.3pt;background:var(--soft);border-radius:.6mm;padding:0 .5mm;box-decoration-break:clone;-webkit-box-decoration-break:clone}
.sec ul{list-style:none}
.chips{display:flex;flex-wrap:wrap;gap:.7mm 1mm;align-items:baseline}
.chips code{white-space:nowrap}
.sec li{padding-left:2.6mm;position:relative;margin:.5mm 0}
.sec li::before{content:'›';position:absolute;left:.4mm;color:var(--muted);font-weight:800}
.sec ol{padding-left:3.6mm}
.sec ol li{padding-left:.4mm}
.sec ol li::before{content:none}
.kv{display:grid;grid-template-columns:auto 1fr;gap:.6mm 1.6mm;align-items:baseline}
.kv>.k{font-weight:800;font-size:8pt;text-align:center;min-width:4.2mm}
.kv.wide{grid-template-columns:12.5mm 1fr}
.kv.wide>.k{text-align:left;font-size:7pt}
.tbl{width:100%;border-collapse:collapse;font-size:6.3pt}
.tbl td,.tbl th{border-bottom:.2mm solid var(--faint);padding:.45mm .6mm;text-align:left;vertical-align:top}
.tbl th{font-size:5.6pt;text-transform:uppercase;letter-spacing:.06em;color:var(--muted);border-bottom:.3mm solid var(--line)}
.tbl td:first-child{font-family:var(--mono);font-weight:700;white-space:nowrap}
.tbl .bad{color:var(--err)}
.flow{display:flex;align-items:center;gap:1mm;flex-wrap:wrap;font-weight:700;font-size:6.6pt}
.flow span{border:.3mm solid var(--rule);border-radius:.8mm;padding:.2mm 1.1mm}
.flow i{font-style:normal;color:var(--muted)}
.tip{background:var(--soft);border-left:.6mm solid var(--rule);padding:.8mm 1.4mm;margin-top:1mm;border-radius:0 .8mm .8mm 0}
.codes{display:grid;grid-template-columns:repeat(2,1fr);gap:.5mm 2mm}
.codes div{display:flex;gap:1.2mm;align-items:center}
.codes .circ{color:var(--err)}
.mini{display:grid;grid-template-columns:repeat(5,1fr);border:.3mm solid var(--line);border-radius:.8mm;overflow:hidden;font-size:6pt;text-align:center;margin:.8mm 0}
.mini div{padding:.6mm 0;border-right:.2mm solid var(--faint)}
.mini .h{background:var(--soft);font-family:var(--mono);font-size:5.4pt;color:var(--muted)}
.mini .v{font-family:var(--hand);color:var(--ink);font-size:9pt}
.hand{font-family:var(--hand);color:var(--ink);font-size:9pt}
"""


def document(pages: list[str], title: str = "PaperPy") -> str:
    return (
        "<!doctype html><html lang='en'><head><meta charset='utf-8'>"
        "<meta name='viewport' content='width=device-width,initial-scale=1'>"
        f"<title>{e(title)}</title><style>{_font_face()}{CSS}</style></head><body>"
        + "".join(pages) + "</body></html>"
    )


# ----------------------------------------------------------------- helpers

def circ(code: str) -> str:
    return f"<span class='circ'>{e(code)}</span>"


def ink(text: str, cls: str = "") -> str:
    return f"<span class='ink {cls}'>{text}</span>"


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


def display_rows(scope) -> list[tuple[str, bool, list]]:
    """Turn a scope into sheet rows: (name, whole-row-slashed, cells).
    A cell is (html, span)."""
    rows = []
    for name, entries in scope.rows.items():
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
            rows.append((name, kind == "box" and not last_group, cells))
    return rows


def grid_rows(rows, max_rows: int, cells_per_row: int = RAM_CELLS) -> tuple[str, int]:
    """HTML for grid rows, wrapping long rows; returns (html, rows hidden)."""
    lines = []
    for name, slashed, cells in rows:
        chunk, used, first = [], 0, True
        for body, span in cells:
            span = min(span, cells_per_row)
            if used + span > cells_per_row:          # row full: continue below
                lines.append((name if first else "〃", slashed, chunk))
                chunk, used, first = [], 0, False
            chunk.append((body, span))
            used += span
        lines.append((name if first else "〃", slashed, chunk))
    out, hidden = [], max(0, len(lines) - max_rows)
    for name, slashed, chunk in lines[:max_rows]:
        out.append(f"<div class='nm'>{ink(e(name))}</div>")
        used = 0
        for body, span in chunk:
            x = " rowx" if slashed else ""
            out.append(f"<div class='{x.strip()}' style='grid-column:span {span}'>{body}</div>")
            used += span
        out.extend("<div></div>" for _ in range(cells_per_row - used))
    for _ in range(max_rows - min(len(lines), max_rows)):
        out.append("<div class='nm'></div>" + "<div></div>" * cells_per_row)
    return "".join(out), hidden


def marks_html(marks: list[str]) -> str:
    if not marks:
        return ""
    if all(m == "|" for m in marks):
        n = len(marks)
        groups = ["<s>||||</s>"] * (n // 5) + (["|" * (n % 5)] if n % 5 else [])
        txt = " ".join(groups) if n <= 15 else f"{' '.join(groups[:3])} ({n})"
        return ink(txt)
    if all(m in ("T", "F") for m in marks):
        shown = marks if len(marks) <= 9 else marks[:8] + ["…"]
        return ink("".join(f"<span class='it'>{m}</span>" for m in shown))
    shown = marks if len(marks) <= 7 else marks[:6] + ["…"]
    return ink("".join(f"<s class='it'>{e(m)}</s>" if m != "…" else m for m in shown))


# ----------------------------------------------------------------- worksheet

def worksheet(res=None, title: str | None = None, stamp: str | None = None,
              note: str | None = None) -> str:
    """A worksheet page. With `res` (a paperpy.Result) it comes filled in."""
    filled = res is not None
    err = res.error if filled else None
    prog = title or (os.path.basename(res.path) if filled else "")

    # header ---------------------------------------------------------------
    boxes = []
    for L in "BICEP":
        mark = ""
        if filled:
            if res.compiled:
                mark = ink("✓")
            elif err and err.bicep == L:
                mark = "<span class='ink' style='color:var(--err)'>✗</span>"
        boxes.append(f"<span class='lt'>{L}</span><div class='chk'>{mark}</div>")
    run_mark = ink("✓") if filled and res.compiled else ""
    head = (
        "<header class='head'>"
        "<div class='brand'>Paper<b>Py</b></div>"
        f"<div class='field'>program <span class='blank'>{e(prog)}</span></div>"
        f"<div class='field'>sheet <span class='blank short'>{'1' if filled else ''}</span></div>"
        "<div class='passes'>COMPILE&nbsp;" + "".join(boxes) +
        f"<span class='arrow'>→</span>RUN<div class='chk'>{run_mark}</div></div>"
        "</header>"
    )

    # code strip ---------------------------------------------------------
    code_lines = res.lines if filled else []
    rows = []
    for i in range(1, CODE_ROWS + 1):
        gutter = text = marks = ""
        if filled and i <= len(code_lines):
            raw = code_lines[i - 1].rstrip()
            stripped = raw.lstrip(" ")
            level = (len(raw) - len(stripped)) / 4
            text = (f"<span style='display:inline-block;width:{level * 7:.1f}mm'></span>" if level else "") \
                + ink(e(stripped))
            if err and err.line == i:
                gutter = ink(circ(err.code))
            elif i in res.executed:
                gutter = ink("✓")
            marks = marks_html(res.marks.get(i, []))
        rows.append(f"<div class='cl'><div class='g'>{gutter}</div><div class='n'>{i}</div>"
                    f"<div class='t'>{text}</div><div class='m'>{marks}</div></div>")
    more = ""
    if filled and len(code_lines) > CODE_ROWS:
        more = f"<div class='more'>+{len(code_lines) - CODE_ROWS} lines on the next sheet</div>"
    code = (
        "<section class='panel code'>"
        "<div class='ptitle'>CODE <small>pass 1: BICEP every line · pass 2: ✓ each line as it runs</small></div>"
        "<div class='mhead'><span>✓ · line</span><span>program — one indent = one guide</span><span>laps · tests</span></div>"
        + "".join(rows) + more + "</section>"
    )

    # RAM ----------------------------------------------------------------
    idx = "<div class='idx nm'>name</div>" + "".join(f"<div class='idx'>{n}</div>" for n in range(RAM_CELLS))
    ram_body, hidden = grid_rows(display_rows(res.scopes[0]) if filled and res.scopes else [], RAM_ROWS)
    ram = (
        "<section class='panel'>"
        "<div class='ptitle'>RAM <small>slash the old value · write the new one to its right · never erase</small></div>"
        f"<div class='grid'>{idx}{ram_body}</div>"
        + (f"<div class='more'>+{hidden} more rows</div>" if hidden else "")
        + "</section>"
    )

    # frames -------------------------------------------------------------
    frames = res.scopes[1:] if filled else []
    boxes = []
    for k in range(FRAME_BOXES):
        sc = frames[k] if k < len(frames) else None
        if sc is not None:
            label = ink(e(sc.label))
            back = ink(f"↩L{sc.call_line}") if sc.call_line else ""
            body, _ = grid_rows(display_rows(sc), FRAME_ROWS)
            if sc.status == "returned":
                ret = ink(e(sc.ret))
            elif sc.status == "error":
                ret = ink("✗", "")
            else:
                ret = ""
            dead = " dead" if sc.status == "returned" else ""
        else:
            label = "<span class='blank short' style='min-width:22mm'></span>"
            back = "<span class='blank short'></span>"
            body, _ = grid_rows([], FRAME_ROWS)
            ret, dead = "", ""
        boxes.append(
            f"<div class='fbox{dead}'><div class='fh'>call {label} return to {back}</div>"
            f"<div class='grid'>{body}</div><div class='ret'>⏎ return {ret}</div></div>"
        )
    extra = ""
    if len(frames) > FRAME_BOXES:
        extra = f"<div class='more'>+{len(frames) - FRAME_BOXES} more frames — continue on a new sheet</div>"
    frm = (
        "<section class='panel frames'>"
        "<div class='ptitle'>FRAMES <small>one box per function call · slash it when it returns</small></div>"
        + "".join(boxes) + extra + "</section>"
    )

    # OUT ----------------------------------------------------------------
    outs = res.out if filled else []
    ol = []
    for i in range(OUT_ROWS):
        t = ink(e(outs[i][1])) if i < len(outs) else ""
        ol.append(f"<div class='ol'><div class='n'>{i + 1}</div><div class='t'>{t}</div></div>")
    if len(outs) > OUT_ROWS:
        ol[-1] = (f"<div class='ol'><div class='n'>…</div><div class='t more'>+{len(outs) - OUT_ROWS + 1}"
                  " more lines on the next sheet</div></div>")
    out = (
        "<section class='panel out'>"
        "<div class='ptitle'>OUT <small>one print = one line · strings lose their quotes</small></div>"
        + "".join(ol) + "</section>"
    )

    # ERR ----------------------------------------------------------------
    code_c = line_c = gate_c = note_c = ""
    on = ""
    if filled:
        if err:
            on = " on"
            code_c = ink(e(err.code))
            line_c = ink(f"L{err.line}" if err.line else "?")
            gate = GATES.get(err.code, "")
            if err.code in ("S", "I") and err.bicep:
                gate += f" · {err.bicep}"
            gate_c = ink(e(gate))
            note_c = ink(e(note or short_note(err, res)))
        else:
            gate_c = ink("none")
            note_c = ink("✓ ran to the end")
    errp = (
        "<section class='panel err'>"
        "<div class='ptitle'>ERR <small>the first error stops the run</small></div>"
        f"<div class='errbody'><div class='bigc{on}'>{code_c}</div>"
        f"<div class='ef'>line {line_c}</div>"
        f"<div class='ef'>caught by {gate_c}</div>"
        f"<div class='enote'>why {note_c}</div></div>"
        "</section>"
    )

    foot = (
        "<footer class='foot'>"
        + "".join(f"<span>{circ(c)}{n}</span>" for c, n in
                  [("S", "syntax"), ("I", "indent"), ("N", "name"), ("T", "type"), ("A", "attribute"),
                   ("Z", "÷0"), ("X", "index"), ("K", "key"), ("V", "value")])
        + "<span><b>∞</b> loops</span>"
        "<span class='seq'>NAME → TYPE → VALUE → WRITE</span></footer>"
    )
    stamp_html = f"<div class='stamp'>{stamp}</div>" if stamp else ""
    return (
        f"<section class='page sheet'>{stamp_html}{head}"
        f"<div class='main'>{code}<div class='right'>{ram}{frm}</div></div>"
        f"<div class='bottom'>{out}{errp}</div>{foot}</section>"
    )


def short_note(err, res) -> str:
    """What a person would jot in the ERR box."""
    if err.code in ("S", "I"):
        return f"{err.msg}"
    if err.code == "∞":
        if err.kind == "RecursionError":
            return "frames keep stacking: no base case"
        return "a lap changed nothing in RAM" if err.proven else "still looping — check by hand"
    msg = err.msg
    return msg if len(msg) <= 60 else msg[:57] + "…"


# ----------------------------------------------------------------- card

def card() -> str:
    def sec(title, body, note=""):
        n = f"<span>{note}</span>" if note else ""
        return f"<div class='sec'><h3>{title}{n}</h3>{body}</div>"

    c = lambda s: f"<code>{e(s)}</code>"  # noqa: E731

    sheet = sec("The sheet", """
      <div class='kv wide'>
        <div class='k'>CODE</div><div>the program, one line per row. ✓ a line when it runs.</div>
        <div class='k'>RAM</div><div>one row per variable: <i>name</i> then values →</div>
        <div class='k'>FRAMES</div><div>one box per function call.</div>
        <div class='k'>OUT</div><div>what <code>print</code> shows, one line each.</div>
        <div class='k'>ERR</div><div>the first error, circled, with its line.</div>
      </div>
      <div class='tip'>Two passes, like real Python: <b>compile</b> the whole page first, then <b>run</b>.
      Keep your pen tip on the line that is running.</div>""")

    pass1 = sec("Pass 1 · Compile = BICEP", """
      <p>Scan every line once before running anything.</p>
      <div class='kv'>
        <div class='k'>B</div><div><b>Brackets</b> &amp; quotes balance: <code>( [ { ' "</code> each closes.</div>
        <div class='k'>I</div><div><b>Indent</b>: after a <code>:</code> line go one guide deeper; come back only to a guide used before.</div>
        <div class='k'>C</div><div><b>Colon</b> ends every <code>if elif else for while def class try except with</code> line.</div>
        <div class='k'>E</div><div><b>Equals</b>: <code>=</code> stores into a name, tests use <code>==</code>. <code>if x = 3:</code> ✗ <code>3 = x</code> ✗</div>
        <div class='k'>P</div><div><b>Python words</b>: <code>elif</code> not <code>else if</code>; <code>print(…)</code> needs brackets; no keyword as a name.</div>
      </div>
      <div class='tip'>Fail → write <span class='hand'><span class='circ' style='color:var(--err)'>S</span> L2 · C</span>
      in ERR and stop. <b>Nothing runs</b>, so OUT stays empty — Python compiles the whole file first.
      While scanning, draw a bar down the left of each block and skip <code>def</code> bodies (they run only when called).</div>""")

    pass2 = sec("Pass 2 · Run — every line", """
      <div class='flow'><span>NAME</span><i>→</i><span>TYPE</span><i>→</i><span>VALUE</span><i>→</i><span>WRITE</span></div>
      <div class='kv' style='margin-top:1mm'>
        <div class='k'><span class='circ' style='color:var(--err)'>N</span></div><div><b>NAME gate</b>: every name you <i>read</i> has a row in the frame, in RAM, or is a built-in. No row → Ⓝ <span class='muted'>(typo, used before set, forgot quotes)</span>.</div>
        <div class='k'><span class='circ' style='color:var(--err)'>T</span></div><div><b>TYPE gate</b>: both sides of each operator fit the TYPE GRID; the method exists for that type (else Ⓐ).</div>
        <div class='k'><span class='circ' style='color:var(--err)'>V</span></div><div><b>VALUE gate</b>: ÷ by 0 → Ⓩ · index outside −len … len−1 → Ⓧ · missing key → Ⓚ · bad convert <code>int('3.5')</code> → Ⓥ.</div>
        <div class='k'>✎</div><div><b>WRITE</b>: store into RAM / print into OUT, ✓ the line, move on.</div>
      </div>
      <div class='tip'><b>Gate only what can fail.</b> <code>x = 5</code> or <code>print('hi')</code> read no names and do no maths: skip the gates.
      An error stops the run; OUT keeps what was already printed.</div>""")

    values = sec("Writing values", f"""
      <table class='tbl'>
        <tr><td>5</td><td>int</td><td>5.0</td><td>float — always write the point</td></tr>
        <tr><td>'5'</td><td>str</td><td>T F</td><td>True / False</td></tr>
        <tr><td>Ø</td><td>None</td><td>[8, 5]</td><td>list (uses the cells)</td></tr>
        <tr><td>{{'a': 1}}</td><td>dict</td><td>(1, 2)</td><td>tuple</td></tr>
        <tr><td>ƒL3</td><td colspan='3'>function whose <code>def</code> is on line 3</td></tr>
        <tr><td>@a</td><td colspan='3'>the <i>same</i> list/dict as row <i>a</i> (not a copy)</td></tr>
      </table>
      <p class='muted'><b>The value is the type</b>: strings always keep their quotes and floats their point, so you never need a type column.</p>""")

    ram = sec("RAM rules", f"""
      <ul>
        <li>New value: <b>slash</b> the old one, write the new one to its right. Never erase — the row is your history.</li>
        <li>Current value = the last one not slashed.</li>
        <li><b>Lists use the cells</b>: cell number = index.
          <div class='mini'><div class='h'>0</div><div class='h'>1</div><div class='h'>2</div><div class='h'>3</div><div class='h'>4</div>
          <div class='v'>8</div><div class='v'>5</div><div class='v'><s>9</s> 7</div><div class='v'>6</div><div class='v'></div></div>
          {c('append(v)')} next empty cell · {c('pop()')} slash the last cell · {c('L[i] = v')} slash cell i, write v in it · {c('len')} = live cells.</li>
        <li>{c('b = a')} with a list/dict → write <span class='hand'>@a</span> in b's row. Changes through b go in a's row. Copy only with {c('a[:]')} or {c('list(a)')}.</li>
        <li>{c('def f(...):')} → write <span class='hand'>f &nbsp;ƒL1</span> in RAM, nothing else.</li>
        <li>Mutators return Ø: {c('x = L.append(3)')} makes x = Ø. Same for sort, reverse, insert, remove.</li>
      </ul>""")

    grid = sec("Type grid", """
      <table class='tbl'>
        <tr><th>op</th><th>works</th><th class='bad'>Ⓣ type error</th></tr>
        <tr><td>+</td><td>num+num · s+s · L+L</td><td class='bad'>s+num · L+num · s+L</td></tr>
        <tr><td>-</td><td>num−num</td><td class='bad'>any s or L</td></tr>
        <tr><td>*</td><td>num*num · s*int · L*int</td><td class='bad'>s*s · s*float</td></tr>
        <tr><td>/</td><td>num/num → <b>always float</b> (6/2 = 3.0)</td><td class='bad'>s, L</td></tr>
        <tr><td>// % **</td><td>num (int if both int)</td><td class='bad'>s, L</td></tr>
        <tr><td>&lt; &gt; &lt;= &gt;=</td><td>num·num · s·s · L·L</td><td class='bad'>s vs num</td></tr>
        <tr><td>== != and or not</td><td>anything — never fails</td><td></td></tr>
        <tr><td>x in y</td><td>y is s/L/dict/tuple; for s, x is s</td><td class='bad'>1 in 'ab' · 1 in 5</td></tr>
        <tr><td>a[i]</td><td>a is s/L/tuple, i is int</td><td class='bad'>s['a'] · 5[0]</td></tr>
        <tr><td>len(x)</td><td>s L dict tuple</td><td class='bad'>len(5)</td></tr>
        <tr><td>s[0] = …</td><td></td><td class='bad'>str &amp; tuple can't change</td></tr>
        <tr><td>f(a, b)</td><td>f is ƒ, args = params</td><td class='bad'>5() · wrong count</td></tr>
      </table>
      <p class='muted'>num = int, float or bool (T = 1, F = 0). L = list, s = str.</p>""")

    flow = sec("Flow", f"""
      <ul>
        <li>{c('if / elif / else')}: test top-down, jot <span class='hand'>T</span>/<span class='hand'>F</span> in <i>laps · tests</i>; run the first T block, skip the rest.</li>
        <li>{c('for x in seq:')} first time, write seq beside the header ({c('range(4)')} → 0 1 2 3, {c('range(a, b)')} → a … b−1). Each lap: strike the next item, write it in x's row. None left → jump below the block.</li>
        <li>{c('while test:')} T → tally <span class='hand'>|</span> and run the block; F → jump below.</li>
        <li>{c('break')} → below the loop · {c('continue')} → back to the header.</li>
        <li>False: {c('0  0.0  \'\'  []  {}')} Ø F — everything else is true.</li>
      </ul>
      <div class='tip'><b>LOOP GUARD</b> — back at a {c('while')} header: did this lap slash anything in RAM?
      No → the test can never change → write <b>∞</b> at that line and stop. (Not for loops that read input.)</div>""")

    funcs = sec("Functions → frames", f"""
      <ol>
        <li>Call {c('f(a, b)')}: NAME gate on f (needs a <span class='hand'>ƒL</span> row), TYPE gate: args = params.</li>
        <li>Draw a frame: <span class='hand'>call f#1 · return to ↩L9</span> (call count, calling line). Parameters are its first rows.</li>
        <li>Inside, look in the frame first, then RAM. Writes go in the frame (unless {c('global x')}).</li>
        <li>{c('return v')} → write <span class='hand'>⏎ v</span>, slash the frame, go back to ↩ and put v where the call was. No return → ⏎ Ø.</li>
      </ol>
      <p class='muted'>Recursion = one new frame per call. Frames that never stop stacking → ∞.</p>""")

    printing = sec("Print → OUT", f"""
      <ul>
        <li>One {c('print')} = one OUT line; values joined by one space.</li>
        <li>Strings lose their quotes: {c("print('hi', 5)")} → <span class='hand'>hi 5</span>. Inside lists they keep them: <span class='hand'>['a', 1]</span>.</li>
        <li>T → True · F → False · Ø → None · floats keep the point: 7.0</li>
        <li>{c("sep='-'")} replaces the space · {c("end=''")} keeps the next print on the same line · {c('print()')} = empty line.</li>
        <li>f-strings: swap each {c('{x}')} for how x would print.</li>
      </ul>""")

    gotchas = sec("Gotchas", f"""
      <div class='chips'>{c('7//2 = 3')} {c('-7//2 = -4')} <span>floors</span> {c('-7 % 3 = 2')} {c('2**-1 = 0.5')}
      {c('int(3.9) = 3')} {c('round(2.5) = 2')} {c('round(3.5) = 4')} <span>to even</span>
      {c("'3'*2 = '33'")} {c('True+1 = 2')} {c('0.1+0.2 = 0.30000000000000004')} <span>write ≈0.3</span></div>""")

    order = sec("Order of operations", """
      <div class='flow' style='font-size:6.2pt'><span>( )</span><i>›</i><span>f(x) a[i] .m()</span><i>›</i><span>**</span><i>›</i><span>-x</span><i>›</i><span>* / // %</span><i>›</i><span>+ -</span><i>›</i><span>&lt; == in</span><i>›</i><span>not</span><i>›</i><span>and</span><i>›</i><span>or</span></div>
      <p class='muted' style='margin-top:1mm'>Write a reduced step in the margin only when 3+ operations remain.</p>""")

    codes = sec("Error codes", f"""
      <div class='codes'>
        <div>{circ('S')} syntax <span class='muted'>pass 1</span></div><div>{circ('I')} indent <span class='muted'>pass 1</span></div>
        <div>{circ('N')} name</div><div>{circ('T')} type</div>
        <div>{circ('A')} attribute (no such method)</div><div>{circ('Z')} zero division</div>
        <div>{circ('X')} index</div><div>{circ('K')} key</div>
        <div>{circ('V')} value</div><div><b style='width:4.2mm;text-align:center'>∞</b> never ends</div>
      </div>
      <p class='muted' style='margin-top:1mm'>Write it circled, with its line: <span class='hand'><span class='circ' style='color:var(--err)'>T</span> L10</span> = TypeError on line 10.</p>""")

    builtins_ = sec("Always defined", f"""
      <p>{c('print len range int float str bool input abs round min max sum sorted list dict type enumerate zip')}</p>
      <p><b>str</b> upper lower strip split replace find join count startswith ·
      <b>list</b> append pop insert remove index count sort reverse extend ·
      <b>dict</b> get keys values items</p>""")

    head = (
        "<header class='head'><div class='brand'>Paper<b>Py</b></div>"
        "<div><div style='font-weight:800;font-size:10pt'>Run Python on paper</div>"
        "<div class='sub'>Reference card — keep it beside your worksheet</div></div>"
        "<div class='passes' style='font-size:6.5pt'>COMPILE <span class='arrow'>→</span> RUN "
        "<span class='arrow'>→</span> NAME · TYPE · VALUE · WRITE</div></header>"
    )
    body = (sheet + pass1 + pass2 + values + ram + grid + flow + funcs + printing + order
            + codes + gotchas + builtins_)
    return f"<section class='page card'>{head}<div class='cols'>{body}</div></section>"


# ----------------------------------------------------------------- build

def main():
    import paperpy

    example = os.path.join(HERE, "examples", "01_scores.py")
    res = paperpy.run(example)
    res.path = "01_scores.py"
    os.makedirs(os.path.join(HERE, "print"), exist_ok=True)
    pages = [card(), worksheet(),
             worksheet(res, stamp="WORKED EXAMPLE<small>made by: python3 paperpy.py examples/01_scores.py --sheet</small>",
                       note="'best: ' + 9 is str + int: not in the TYPE grid")]
    target = os.path.join(HERE, "print", "paperpy-kit.html")
    with open(target, "w", encoding="utf-8") as fh:
        fh.write(document(pages, "PaperPy kit"))
    print(f"wrote {os.path.relpath(target, HERE)}")


if __name__ == "__main__":
    main()
