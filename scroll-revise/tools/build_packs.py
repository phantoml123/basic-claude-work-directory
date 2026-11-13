#!/usr/bin/env python3
"""Builds the app's built-in revision packs from the easy-to-edit text files in tools/content/.

Run from the scroll-revise folder:   python3 tools/build_packs.py

Each tools/content/<subject>.txt becomes one JSON pack per topic in app/src/main/assets/packs/.
Old built-in packs there are replaced. The script stops with a clear message if anything is wrong.

Format (one card per tag; indented lines continue the previous line; "\\n" makes a new line):

    @subject Computer Science (H446)      the subject name shown in the app
    @id h446                              short prefix for pack ids

    == 1.1.1 The processor                a new topic (pack)
    >> optional one-line description

    i: Title :: The fact itself.          info card ("Title ::" is optional). Keep it short:
                                          at most 40 words, one idea.
    d: flow Fetch | Decode | Execute      its animated diagram, drawn from a template (see
                                          tools/templates.py for all of them)...
    img: fde_cycle.gif                    ...or a hand-drawn one (in assets/packs/images)

    q: A typed question?                  typed answer...
    = answer                              ...accepted answers, one per line
    = another accepted answer
    tol: 2%                               numeric answers: allowed error
    strict                                no spelling tolerance
    calc                                  show the calculator (any question type; calculations only)
    tier: exam                            optional, any question type: core (default), exam or stretch (A*)

    mc: A multiple choice question?
    * the right answer
    - a wrong answer
    - another wrong answer

    w: A written (explain/describe) question?
    marks: 2                              optional: fewer marks than points = "any 2 from"
    + mark scheme point {keyword phrase | other wording | prefix*}
    + another point {...}
    model: A full-mark answer.

    x: Explanation shown after answering the question above.
    %% a comment line

Questions always belong to the nearest info card above them: the app shows that fact first, and
again whenever the question is got wrong. Every info card needs a diagram (d: or img:).

Template diagrams are drawn into assets/packs/images/t/, named by a hash of the d: line, so only
new or changed ones are drawn; ones no card uses any more are deleted. --draft skips the
"every fact needs a diagram" and "at most 40 words" checks while you're writing.
"""
import hashlib
import json
import os
import re
import sys
from concurrent.futures import ProcessPoolExecutor

import templates

HERE = os.path.dirname(os.path.abspath(__file__))
CONTENT = os.path.join(HERE, "content")
OUT = os.path.join(HERE, "..", "app", "src", "main", "assets", "packs")
IMAGES = os.path.join(OUT, "images")
TEMPLATE_DIR = os.path.join(IMAGES, "t")
MAX_MARKS = 4  # no question is worth more than this
MAX_WORDS = 40
DRAFT = "--draft" in sys.argv


class BuildError(Exception):
    pass


MISSING = set()
DIAGRAMS = {}  # file name -> (spec, where)


def slug(s):
    return re.sub(r"[^a-z0-9]+", "-", s.lower()).strip("-")[:40]


def text(s):
    return s.replace("\\n", "\n").strip()


def parse_file(path):
    subject, prefix, packs = None, None, []
    pack = card = None
    last_field = None  # (dict, key) that indented continuation lines append to

    def fail(lineno, msg):
        raise BuildError(f"{os.path.basename(path)}:{lineno}: {msg}")

    def need_card(lineno, kinds):
        if card is None or card["type"] not in kinds:
            fail(lineno, "this line must follow a " + "/".join(kinds) + " card")

    with open(path, encoding="utf-8") as fh:
        lines = fh.read().split("\n")

    for lineno, raw in enumerate(lines, 1):
        if not raw.strip() or raw.startswith("%%"):
            last_field = None
            continue
        if raw[0] in " \t":
            if last_field is None:
                fail(lineno, "indented line with nothing to continue")
            obj, key = last_field
            obj[key] = obj[key] + " " + raw.strip()
            continue
        line = raw.rstrip()

        if line.startswith("@subject "):
            subject = line[9:].strip()
        elif line.startswith("@id "):
            prefix = line[4:].strip()
        elif line.startswith("== "):
            if not subject or not prefix:
                fail(lineno, "@subject and @id must come before the first topic")
            name = line[3:].strip()
            pack = {"id": f"{prefix}-{len(packs) + 1:02d}-{slug(name)}", "subject": subject, "name": name,
                    "description": "", "cards": []}
            packs.append(pack)
            card = None
        elif line.startswith(">> "):
            if pack is None:
                fail(lineno, "description before any topic")
            pack["description"] = text(line[3:])
        else:
            m = re.match(r"^(i|q|mc|w|x|img|d|tol|marks|model|=|\*|-|\+|strict|calc|tier)(:\s?|\s|$)(.*)$", line)
            if not m:
                fail(lineno, f"don't understand this line: {line[:60]}")
            tag, rest = m.group(1), m.group(3)
            if pack is None:
                fail(lineno, "card before any topic (== ...)")
            if tag == "i":
                title, sep, body = rest.partition(" :: ")
                card = {"type": "info", "text": text(body) if sep else text(rest)}
                if sep:
                    card["title"] = text(title)
                pack["cards"].append(card)
                last_field = (card, "text")
            elif tag in ("q", "mc", "w"):
                kind = {"q": "question", "mc": "mc", "w": "written"}[tag]
                card = {"type": kind, "question": text(rest)}
                if kind == "mc":
                    card["choices"], card["answer"] = [], None
                elif kind == "question":
                    card["answer"] = []
                else:
                    card["points"] = []
                pack["cards"].append(card)
                last_field = (card, "question")
            elif tag == "=":
                need_card(lineno, ["question"])
                card["answer"].append(text(rest))
                last_field = None
            elif tag in ("*", "-"):
                need_card(lineno, ["mc"])
                if tag == "*":
                    if card["answer"] is not None:
                        fail(lineno, "more than one right answer (*)")
                    card["answer"] = text(rest)
                card["choices"].append(text(rest))
                last_field = None
            elif tag == "+":
                need_card(lineno, ["written"])
                pm = re.match(r"^(.*?)\s*\{(.+)\}\s*$", rest)
                if not pm:
                    fail(lineno, "mark point needs keywords in {braces | like this}")
                keywords = [k.strip() for k in pm.group(2).split("|") if k.strip()]
                card["points"].append({"text": text(pm.group(1)), "keywords": keywords})
                last_field = None
            elif tag == "marks":
                need_card(lineno, ["written"])
                card["marks"] = int(rest.strip())
            elif tag == "model":
                need_card(lineno, ["written"])
                card["model_answer"] = text(rest)
                last_field = (card, "model_answer")
            elif tag == "tol":
                need_card(lineno, ["question"])
                card["tolerance"] = rest.strip()
            elif tag == "strict":
                need_card(lineno, ["question"])
                card["strict"] = True
            elif tag == "calc":
                need_card(lineno, ["question", "mc", "written"])
                card["calculator"] = True
            elif tag == "tier":
                need_card(lineno, ["question", "mc", "written"])
                t = rest.strip().lower()
                if t not in ("core", "exam", "stretch"):
                    fail(lineno, "tier must be core, exam or stretch")
                if t != "core":
                    card["tier"] = t
            elif tag == "x":
                need_card(lineno, ["question", "mc", "written"])
                card["explanation"] = text(rest)
                last_field = (card, "explanation")
            elif tag == "d":
                if card is None or card["type"] != "info":
                    fail(lineno, "d: must follow an info card (i:)")
                if "image" in card:
                    fail(lineno, "this card already has a picture")
                spec = rest.strip()
                try:
                    templates.parse(spec)
                except templates.SpecError as e:
                    fail(lineno, f"diagram: {e}")
                name = templates.name_for(spec)
                DIAGRAMS.setdefault(name, (spec, f"{os.path.basename(path)}:{lineno}"))
                card["image"] = "images/t/" + name
            elif tag == "img":
                if card is None:
                    fail(lineno, "img: must follow a card")
                if "image" in card:
                    fail(lineno, "this card already has a picture")
                name = rest.strip()
                if not os.path.isfile(os.path.join(IMAGES, name)):
                    if "--allow-missing-images" not in sys.argv:
                        fail(lineno, f"no image called {name} in assets/packs/images")
                    MISSING.add(name)
                card["image"] = "images/" + name

    return subject, packs


def finish(pack, src):
    """Validate a pack and turn the parsed cards into the app's JSON format."""
    where = f"{src} / {pack['name']}"
    if not pack["cards"]:
        raise BuildError(f"{where}: topic has no cards")
    if pack["cards"][0]["type"] != "info":
        raise BuildError(f"{where}: the first card must be an info card (i:)")
    out, seen_ids = [], set()
    for c in pack["cards"]:
        c = dict(c)
        q = c.get("question", c.get("text", ""))[:50]
        if c["type"] == "info" and not DRAFT:
            if "image" not in c:
                raise BuildError(f"{where}: '{q}' needs a diagram (d: or img:)")
            words = len(c["text"].split())
            if words > MAX_WORDS:
                raise BuildError(f"{where}: '{q}' is {words} words; split it (at most {MAX_WORDS})")
        if c["type"] == "mc":
            if c["answer"] is None:
                raise BuildError(f"{where}: '{q}' has no right answer (*)")
            if len(c["choices"]) < 2:
                raise BuildError(f"{where}: '{q}' needs at least 2 options")
            if len(set(c["choices"])) != len(c["choices"]):
                raise BuildError(f"{where}: '{q}' has duplicate options")
            c["type"] = "question"
        elif c["type"] == "question":
            if not c["answer"]:
                raise BuildError(f"{where}: '{q}' has no answer (=)")
        elif c["type"] == "written":
            if not c["points"]:
                raise BuildError(f"{where}: '{q}' has no mark points (+)")
            if not 1 <= c.get("marks", len(c["points"])) <= len(c["points"]):
                raise BuildError(f"{where}: '{q}' marks must be 1..number of points")
            if c.get("marks", len(c["points"])) > MAX_MARKS:
                raise BuildError(f"{where}: '{q}' is worth more than {MAX_MARKS} marks (add 'marks: N' or split it)")
        # Stable id from the card's own text, so editing other cards doesn't reset its progress.
        key = c["type"] + ":" + (c.get("question") or "") + (c.get("title") or "") + (c.get("text") or "")
        cid = hashlib.sha1(key.encode()).hexdigest()[:10]
        if cid in seen_ids:
            raise BuildError(f"{where}: two identical cards: '{q}'")
        seen_ids.add(cid)
        c["id"] = cid
        out.append(c)
    return {"id": pack["id"], "subject": pack["subject"], "name": pack["name"],
            "description": pack["description"], "cards": out}


def _draw(job):
    name, spec, where = job
    try:
        templates.render(spec, os.path.join(TEMPLATE_DIR, name))
        return None
    except templates.SpecError as e:
        return f"{where}: diagram: {e}"


def draw_diagrams():
    """Draw new template diagrams and delete ones no card uses."""
    os.makedirs(TEMPLATE_DIR, exist_ok=True)
    todo = [(n, spec, where) for n, (spec, where) in DIAGRAMS.items()
            if not os.path.isfile(os.path.join(TEMPLATE_DIR, n))]
    if todo:
        print(f"Drawing {len(todo)} diagram(s)...", flush=True)
        with ProcessPoolExecutor() as pool:
            errors = [e for e in pool.map(_draw, todo, chunksize=4) if e]
        if errors:  # (a diagram is only saved once it has drawn without errors)
            sys.exit("ERROR " + "\nERROR ".join(errors))
    for f in os.listdir(TEMPLATE_DIR):
        if f not in DIAGRAMS:
            os.remove(os.path.join(TEMPLATE_DIR, f))


def main():
    sources = sorted(f for f in os.listdir(CONTENT) if f.endswith(".txt"))
    built = []
    try:
        for src in sources:
            subject, packs = parse_file(os.path.join(CONTENT, src))
            for p in packs:
                built.append(finish(p, src))
    except BuildError as e:
        sys.exit(f"ERROR {e}")

    ids = [p["id"] for p in built]
    if len(ids) != len(set(ids)):
        sys.exit("ERROR duplicate pack ids")
    draw_diagrams()
    for f in os.listdir(OUT):
        if f.endswith(".json"):
            os.remove(os.path.join(OUT, f))
    totals = {}
    for p in built:
        with open(os.path.join(OUT, p["id"] + ".json"), "w", encoding="utf-8") as fh:
            json.dump(p, fh, ensure_ascii=False, indent=1)
        t = totals.setdefault(p["subject"], {"topics": 0, "info": 0, "mc": 0, "typed": 0, "written": 0})
        t["topics"] += 1
        for c in p["cards"]:
            if c["type"] == "info":
                t["info"] += 1
            elif c["type"] == "written":
                t["written"] += 1
            elif "choices" in c:
                t["mc"] += 1
            else:
                t["typed"] += 1
    if MISSING:
        print("WARNING missing images:", ", ".join(sorted(MISSING)))
    size = sum(os.path.getsize(os.path.join(dp, f)) for dp, _, fs in os.walk(IMAGES) for f in fs)
    print(f"diagrams: {len(DIAGRAMS)} from templates, {size / 1e6:.1f} MB of pictures in all")
    for subject, t in totals.items():
        cards = t["info"] + t["mc"] + t["typed"] + t["written"]
        print(f"{subject}: {t['topics']} topics, {cards} cards "
              f"({t['info']} facts, {t['mc']} multiple choice, {t['typed']} typed, {t['written']} written)")


if __name__ == "__main__":
    main()
