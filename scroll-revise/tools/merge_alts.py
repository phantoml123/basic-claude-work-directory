#!/usr/bin/env python3
"""Adds other versions of questions (alt: blocks) to a content file, from a separate file of them.

    python3 tools/merge_alts.py tools/content/h556-2-mechanics.txt alts.txt          # merge, in place
    python3 tools/merge_alts.py tools/content/h556-2-mechanics.txt alts.txt --dry    # just check

The alts file names each question by its exact main text, then gives its new versions:

    >> A car goes from 0 to 20 m s⁻¹ in 5 s. Acceleration in m s⁻²?
    alt: A cyclist goes from 2 to 8 m s⁻¹ in 3 s. Acceleration in m s⁻²?
    = 2
    x: a = (8 − 2)/3.
    alt: A train goes from 10 to 25 m s⁻¹ in 6 s. Acceleration in m s⁻²?
    = 2.5
    x: a = (25 − 10)/6.

Each question's new versions go at the end of that question's block in the content file (after its
answers, explanation and tier lines). Every ">>" must match exactly one question; the script stops
with a clear message otherwise. Questions that already have versions are skipped unless --again.
"""
import re
import sys

CARD = re.compile(r"^(i|q|mc|w)(:\s?|\s|$)")


def question_text(line):
    m = re.match(r"^(q|mc|w)(:\s?|\s)(.*)$", line)
    return m.group(3).strip() if m else None


def parse_alts(path):
    blocks, current = {}, None
    with open(path, encoding="utf-8") as fh:
        for n, raw in enumerate(fh.read().split("\n"), 1):
            line = raw.rstrip()
            if line.startswith(">> "):
                current = line[3:].strip()
                if current in blocks:
                    sys.exit(f"{path}:{n}: '{current[:60]}' is listed twice")
                blocks[current] = []
            elif not line.strip():
                continue
            elif current is None:
                sys.exit(f"{path}:{n}: lines before the first >>")
            else:
                if not blocks[current] and not line.startswith("alt:"):
                    sys.exit(f"{path}:{n}: each >> must be followed by an alt: line")
                blocks[current].append(line)
    return blocks


def merge(content_path, alts_path, dry=False, again=False):
    lines = open(content_path, encoding="utf-8").read().split("\n")
    alts = parse_alts(alts_path)
    # Where each question's block starts and ends.
    starts = {}
    for i, line in enumerate(lines):
        q = question_text(line)
        if q is not None:
            starts.setdefault(q, []).append(i)
    problems = []
    for q in alts:
        if q not in starts:
            problems.append(f"no question with exactly this text: {q[:70]}")
        elif len(starts[q]) > 1:
            problems.append(f"more than one question with this text: {q[:70]}")
    if problems:
        sys.exit("\n".join(problems))
    inserts = {}
    skipped = 0
    for q, block in alts.items():
        i = starts[q][0]
        j = i + 1
        while j < len(lines) and lines[j].strip() and not CARD.match(lines[j]) and not lines[j].startswith("== "):
            j += 1
        if any(lines[k].startswith("alt:") for k in range(i, j)) and not again:
            skipped += 1
            continue
        inserts[j] = inserts.get(j, []) + block
    out = []
    for k, line in enumerate(lines):
        if k in inserts:
            out.extend(inserts[k])
        out.append(line)
    if len(lines) in inserts:
        out.extend(inserts[len(lines)])
    total = sum(1 for b in alts.values() for l in b if l.startswith("alt:"))
    if not dry:
        open(content_path, "w", encoding="utf-8").write("\n".join(out))
    print(f"{'would add' if dry else 'added'} {total} versions to {len(inserts)} questions"
          + (f" ({skipped} skipped: they already have versions)" if skipped else ""))


if __name__ == "__main__":
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    if len(args) != 2:
        sys.exit(__doc__)
    merge(args[0], args[1], dry="--dry" in sys.argv, again="--again" in sys.argv)
