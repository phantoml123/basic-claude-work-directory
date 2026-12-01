#!/usr/bin/env python3
"""Builds the app's built-in revision packs from the easy-to-edit text files in tools/content/.

Run from the scroll-revise folder:   python3 tools/build_packs.py

Every topic in tools/content/*.txt becomes one JSON pack in app/src/main/assets/packs/. Files are
read in name order, and topics in the order they're written, which is the order the app shows them.
Old built-in packs there are replaced. The script stops with a clear message if anything is wrong.

A pack's id is the subject's @id plus its topic name, so moving a topic to another file (or adding
topics before it) doesn't change it. Card ids come from each card's own text.

Check one or more files quickly, without building anything (it draws one frame of each new
diagram to make sure its text fits):   python3 tools/build_packs.py --check tools/content/x.txt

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
    f: v = u + at                         a formula from the exam's formula sheet that the question needs,
                                          shown under it (one per line; Physics and Maths only). It must
                                          copy a line of tools/formulas/<@id>.txt exactly. Applies to
                                          every version of the question.
    vf: E = hf                            the same, but only for the version it follows (the main
                                          question, or the alt: above it), when versions need
                                          different formulas.
    tier: exam                            optional, any question type: core (default), exam or stretch (A*).
                                          On a fact (after i:), "tier: stretch" makes it a stretch fact: the
                                          extra knowledge stretch questions need. It only comes up once its
                                          topic's stretch questions do, so its questions must be stretch too.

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

    alt: Another version of the question above   variations of one question card: the app shows a
    = its own answer                             different version each time the card comes back
                                                 (so after a wrong answer you don't just recall the
                                                 answer you saw). Same kind as the question (typed,
                                                 multiple choice or written), testing the same thing
                                                 at the same difficulty; give each its own answers,
                                                 options or mark points, model: and x: lines. tier,
                                                 calc and strict apply to every version.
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

import skills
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


def _sheets():
    """The exam formula sheets, one formula per line (tools/formulas/<subject id>.txt): f: lines must copy one."""
    out = {}
    folder = os.path.join(HERE, "formulas")
    for name in os.listdir(folder) if os.path.isdir(folder) else []:
        if name.endswith(".txt"):
            with open(os.path.join(folder, name), encoding="utf-8") as fh:
                out[name[:-4]] = {l.strip() for l in fh if l.strip() and not l.startswith("#")}
    return out


FORMULAS = _sheets()


MISSING = set()
DIAGRAMS = {}  # file name -> (spec, where)


def slug(s):
    return re.sub(r"[^a-z0-9]+", "-", s.lower()).strip("-")[:40]


def text(s):
    return s.replace("\\n", "\n").strip()


def parse_file(path):
    subject, prefix, packs = None, None, []
    pack = card = target = None
    last_field = None  # (dict, key) that indented continuation lines append to
    skill = None  # the maths skill being written (s:), until a blank line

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
            if not raw.strip():
                skill = None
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
            pack = {"id": f"{prefix}-{slug(name)}", "subject": subject, "name": name,
                    "description": "", "cards": []}
            packs.append(pack)
            card = None
        elif line.startswith(">> "):
            if pack is None:
                fail(lineno, "description before any topic")
            pack["description"] = text(line[3:])
        else:
            m = re.match(r"^(i|q|mc|w|x|img|d|tol|marks|model|alt|=|\*|-|\+|strict|calc|tier|f|vf|s|let|where|step|or|a|slip|dg)(:\s?|\s|$)(.*)$", line)
            if not m:
                fail(lineno, f"don't understand this line: {line[:60]}")
            tag, rest = m.group(1), m.group(3)
            if pack is None:
                fail(lineno, "card before any topic (== ...)")
            if tag in ("let", "where", "step", "or", "a", "slip", "dg") or (tag == "q" and skill is not None and "question" not in skill):
                if skill is None:
                    fail(lineno, f"{tag}: belongs in a maths skill (s:)")
                if tag == "let":
                    name, eq, expr = rest.partition("=")
                    if not eq or not re.fullmatch(r"[A-Za-z_]\w*", name.strip()):
                        fail(lineno, "let: needs a name = value")
                    skill["let"].append((name.strip(), expr.strip()))
                elif tag == "where":
                    skill["where"].append(rest.strip())
                elif tag == "q":
                    skill["question"] = text(rest)
                elif tag == "step":
                    skill["steps"].append(text(rest))
                    skill["ors"].append([])
                elif tag == "or":
                    if not skill["steps"]:
                        fail(lineno, "or: gives another way to earn the step above it, so it needs a step: first")
                    skill["ors"][-1].append(text(rest))
                elif tag == "a":
                    skill["answer"] = text(rest)
                elif tag == "slip":
                    wrong, sep, message = rest.partition(" :: ")
                    if not sep:
                        fail(lineno, "slip: needs the wrong answer :: what to say")
                    skill["slips"].append((wrong.strip(), text(message)))
                elif tag == "dg":
                    skill["diagram"] = rest.strip()
                last_field = None
                continue
            if tag == "s":
                skill = {"type": "skill", "title": text(rest), "let": [], "where": [], "steps": [], "ors": [], "slips": [],
                         "line": lineno, "file": os.path.basename(path)}
                card = target = skill
                pack["cards"].append(skill)
                last_field = None
                continue
            skill = None if tag in ("i", "q", "mc", "w") else skill
            if tag == "i":
                title, sep, body = rest.partition(" :: ")
                card = {"type": "info", "text": text(body) if sep else text(rest)}
                if sep:
                    card["title"] = text(title)
                pack["cards"].append(card)
                target = card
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
                target = card
                last_field = (card, "question")
            elif tag == "alt":
                # Another version of the question above: its answers, options, points, model and
                # explanation lines below belong to it.
                need_card(lineno, ["question", "mc", "written"])
                v = {"question": text(rest)}
                if card["type"] == "mc":
                    v["choices"], v["answer"] = [], None
                elif card["type"] == "question":
                    v["answer"] = []
                else:
                    v["points"] = []
                card.setdefault("variants", []).append(v)
                target = v
                last_field = (v, "question")
            elif tag == "=":
                need_card(lineno, ["question"])
                target["answer"].append(text(rest))
                last_field = None
            elif tag in ("*", "-"):
                need_card(lineno, ["mc"])
                if tag == "*":
                    if target["answer"] is not None:
                        fail(lineno, "more than one right answer (*)")
                    target["answer"] = text(rest)
                target["choices"].append(text(rest))
                last_field = None
            elif tag == "+":
                need_card(lineno, ["written"])
                pm = re.match(r"^(.*?)\s*\{(.+)\}\s*$", rest)
                if not pm:
                    fail(lineno, "mark point needs keywords in {braces | like this}")
                keywords = [k.strip() for k in pm.group(2).split("|") if k.strip()]
                target["points"].append({"text": text(pm.group(1)), "keywords": keywords})
                last_field = None
            elif tag == "marks":
                need_card(lineno, ["written"])
                target["marks"] = int(rest.strip())
            elif tag == "model":
                need_card(lineno, ["written"])
                target["model_answer"] = text(rest)
                last_field = (target, "model_answer")
            elif tag == "tol":
                need_card(lineno, ["question"])
                target["tolerance"] = rest.strip()
            elif tag == "strict":
                need_card(lineno, ["question"])
                card["strict"] = True
            elif tag == "calc":
                need_card(lineno, ["question", "mc", "written", "skill"])
                card["calculator"] = True
            elif tag in ("f", "vf"):
                need_card(lineno, ["question", "mc", "written", "skill"])
                sheet = FORMULAS.get(prefix)
                if sheet is None:
                    fail(lineno, f"{prefix} has no formula sheet (tools/formulas/{prefix}.txt)")
                formula = rest.strip()
                if formula not in sheet:
                    fail(lineno, f"'{formula}' isn't a line of tools/formulas/{prefix}.txt: copy it exactly")
                # f: is for every version of the question; vf: only for the version it follows (the main
                # question, or the alt: above it).
                owner, key = (card, "formulas") if tag == "f" else (target, "own_formulas")
                if formula not in owner.setdefault(key, []):
                    owner[key].append(formula)
            elif tag == "tier":
                need_card(lineno, ["question", "mc", "written", "info", "skill"])
                t = rest.strip().lower()
                if t not in ("core", "exam", "stretch"):
                    fail(lineno, "tier must be core, exam or stretch")
                if t != "core":
                    card["tier"] = t
            elif tag == "x":
                need_card(lineno, ["question", "mc", "written", "skill"])
                target["explanation"] = text(rest)
                last_field = (target, "explanation")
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
    rank = {"core": 0, "exam": 1, "stretch": 2}
    fact_tier = "core"
    cards = []
    for c in pack["cards"]:
        if c["type"] != "skill":
            cards.append(c)
            continue
        # A maths skill: its versions, and a worked example (from the first) that teaches it before it's asked.
        at = f"{c['file']}:{c['line']} ({c['title']})"
        try:
            versions = skills.build(c, at, int(hashlib.sha1((pack["id"] + c["title"]).encode()).hexdigest()[:8], 16))
        except skills.SkillError as e:
            raise BuildError(str(e))
        # A worked example, if the skill has working to show (a one-mark question with no steps has just its fact).
        example = skills.worked(c["title"], versions[0]) if versions[0]["steps"] else None
        if example and c.get("tier"):
            example["tier"] = c["tier"]
        # The example is the first version; the student is asked the others (never the one they've just seen worked).
        built = {"type": "skill", "title": c["title"], "question": c["title"],
                 "instances": (versions[1:] or versions) if example else versions}
        for k in ("tier", "formulas", "calculator"):
            if k in c:
                built[k] = c[k]
        if "own_formulas" in c:
            built["formulas"] = list(dict.fromkeys(built.get("formulas", []) + c["own_formulas"]))
        cards += ([example] if example else []) + [built]
    for c in cards:
        c = dict(c)
        q = c.get("question", c.get("text", ""))[:50]
        # A question can't be easier than its fact (a stretch fact only appears with stretch questions).
        if c["type"] == "info":
            fact_tier = c.get("tier", "core")
        elif rank[c.get("tier", "core")] < rank[fact_tier]:
            raise BuildError(f"{where}: '{q}' is {c.get('tier', 'core')} but its fact is a {fact_tier} fact; "
                             f"make the question {fact_tier} too, or move it under an earlier fact")
        if c["type"] == "info" and not DRAFT and not c.get("example"):
            if "image" not in c:
                raise BuildError(f"{where}: '{q}' needs a diagram (d: or img:)")
            words = len(c["text"].split())
            if words > MAX_WORDS:
                raise BuildError(f"{where}: '{q}' is {words} words; split it (at most {MAX_WORDS})")
        if c["type"] not in ("info", "skill"):
            for v in [c] + c.get("variants", []):
                check_question(v, c["type"], where, v.get("question", "")[:50])
            seen_q = [v["question"] for v in [c] + c.get("variants", [])]
            if len(set(seen_q)) != len(seen_q):
                raise BuildError(f"{where}: '{q}' has two versions with the same wording")
        if c["type"] == "mc":
            c["type"] = "question"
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


# ---- the app's answer marking (data/AnswerMarker.kt), so model answers can be checked here ----

def normalize(s):
    import unicodedata
    s = s.replace("−", "-").replace("π", "pi").replace("√", " sqrt ")
    s = "".join(ch for ch in unicodedata.normalize("NFKD", s) if unicodedata.category(ch) != "Mn")
    s = s.lower().replace("&", " and ")
    s = re.sub(r"(?<=\d),(?=\d{3}(\D|$))", "", s)
    s = re.sub(r"(?<!\d)\.|\.(?!\d)", " ", s)
    s = re.sub(r"-(?!\d)|(?<=\w)-", " ", s)
    s = re.sub(r"[^a-z0-9.+\-]+", " ", s)
    s = re.sub(r"\s+", " ", s).strip()
    return re.sub(r"^(the|a|an) ", "", s)


def _edits(a, b):
    d = [[0] * (len(b) + 1) for _ in range(len(a) + 1)]
    for i in range(len(a) + 1):
        d[i][0] = i
    for j in range(len(b) + 1):
        d[0][j] = j
    for i in range(1, len(a) + 1):
        for j in range(1, len(b) + 1):
            cost = 0 if a[i - 1] == b[j - 1] else 1
            d[i][j] = min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if i > 1 and j > 1 and a[i - 1] == b[j - 2] and a[i - 2] == b[j - 1]:
                d[i][j] = min(d[i][j], d[i - 2][j - 2] + 1)
    return d[len(a)][len(b)]


def _word_matches(word, wanted):
    if wanted.endswith("*"):
        stem = wanted[:-1]
        return word.startswith(stem) or (len(stem) >= 6 and len(word) >= len(stem) and _edits(word[:len(stem)], stem) <= 1)
    if word in (wanted, wanted + "s", wanted + "es"):
        return True
    if re.search(r"\d", wanted):
        return False
    allowed = 2 if len(wanted) >= 9 else 1 if len(wanted) >= 5 else 0
    return allowed > 0 and abs(len(word) - len(wanted)) <= allowed and _edits(word, wanted) <= allowed


def _phrase_hit(words, phrase):
    wanted = []
    for token in phrase.split():
        prefix = token.endswith("*")
        parts = normalize(token.rstrip("*")).split()
        if prefix and parts:
            parts[-1] += "*"
        wanted += parts
    return bool(wanted) and all(any(_word_matches(w, x) for w in words) for x in wanted)


def model_misses(c):
    """Mark points the model answer doesn't earn, if it doesn't earn enough for full marks."""
    words = normalize(c.get("model_answer", "")).split()
    hits = [any(_phrase_hit(words, k) for k in p["keywords"]) for p in c["points"]]
    if sum(hits) >= c.get("marks", len(c["points"])):
        return []
    return [p["text"] for p, h in zip(c["points"], hits) if not h]


def check_question(c, kind, where, q):
    """Check one version of a question (the main one or an alt:)."""
    if kind == "mc":
        if c["answer"] is None:
            raise BuildError(f"{where}: '{q}' has no right answer (*)")
        if len(c["choices"]) < 2:
            raise BuildError(f"{where}: '{q}' needs at least 2 options")
        if len(set(c["choices"])) != len(c["choices"]):
            raise BuildError(f"{where}: '{q}' has duplicate options")
    elif kind == "question":
        if not c["answer"]:
            raise BuildError(f"{where}: '{q}' has no answer (=)")
        bad = [a for a in c["answer"] if not normalize(a)]
        if bad:
            raise BuildError(f"{where}: '{q}': the app can't read the answer {bad[0]!r} (only symbols); use words, or make it multiple choice")
    elif kind == "written":
        if not c["points"]:
            raise BuildError(f"{where}: '{q}' has no mark points (+)")
        if not 1 <= c.get("marks", len(c["points"])) <= len(c["points"]):
            raise BuildError(f"{where}: '{q}' marks must be 1..number of points")
        if c.get("marks", len(c["points"])) > MAX_MARKS:
            raise BuildError(f"{where}: '{q}' is worth more than {MAX_MARKS} marks (add 'marks: N' or split it)")
        if not c.get("model_answer"):
            raise BuildError(f"{where}: '{q}' needs a model: answer")
        missed = model_misses(c)
        if missed:
            raise BuildError(f"{where}: '{q}': its model answer doesn't earn full marks (misses: {'; '.join(missed)}); "
                             f"add a keyword phrase it does contain, or reword it")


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


def check(paths):
    """Validate content files and test-draw their diagrams (first frame only); writes nothing."""
    built = []
    try:
        for path in paths:
            _, packs = parse_file(path)
            for p in packs:
                built.append(finish(p, os.path.basename(path)))
    except BuildError as e:
        sys.exit(f"ERROR {e}")
    errors = []
    for name, (spec, where) in DIAGRAMS.items():
        if os.path.isfile(os.path.join(TEMPLATE_DIR, name)):
            continue
        try:
            heading, draw, sched = templates.parse(spec)
            for p, _ in (sched[0], sched[-1]):
                f = templates.Frame()
                if heading:
                    templates.text_block(f, templates.W / 2, 30, heading, templates.W - 60, 36, 26, templates.MUTED)
                draw(f, p)
        except templates.SpecError as e:
            errors.append(f"{where}: diagram: {e}")
        except Exception as e:  # a bug in a template, or a spec it can't handle
            errors.append(f"{where}: diagram: {type(e).__name__}: {e}")
    if errors:
        sys.exit("ERROR " + "\nERROR ".join(errors))
    for p in built:
        tiers = {"core": 0, "exam": 0, "stretch": 0}
        info = 0
        for c in p["cards"]:
            if c["type"] == "info":
                info += 1
            else:
                tiers[c.get("tier", "core")] += 1
        print(f"OK {p['name']}: {info} facts, {sum(tiers.values())} questions "
              f"(core {tiers['core']}, exam {tiers['exam']}, stretch {tiers['stretch']})")


def main():
    if "--check" in sys.argv:
        check([a for a in sys.argv[1:] if not a.startswith("--")])
        return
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
        dupes = sorted({i for i in ids if ids.count(i) > 1})
        sys.exit("ERROR two topics with the same name in one subject: " + ", ".join(dupes))
    draw_diagrams()
    for f in os.listdir(OUT):
        if f.endswith(".json"):
            os.remove(os.path.join(OUT, f))
    totals = {}
    for n, p in enumerate(built, 1):
        # Named so they sort in order (the app lists packs in file-name order).
        with open(os.path.join(OUT, f"{n:03d}-{p['id']}.json"), "w", encoding="utf-8") as fh:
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
