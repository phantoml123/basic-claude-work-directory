"""List the question versions in a content file that show no formula from the formula sheet, to go through them.

    python3 tools/formula_gaps.py tools/content/h556-3-electricity.txt [--all]

Each line: the line number of the question (or alt:), its kind (mc, q, w, alt), whether it shows the calculator, and its
text. With --all, versions that already have formulas are listed too, with them. (A question's f: lines count for all its
versions; a vf: line only for the version it follows. See the format notes at the top of build_packs.py.)
"""
import re
import sys


def versions(path):
    """Every question version in the file: (line, kind, text, calculator, formulas)."""
    out = []
    group = None
    with open(path, encoding="utf-8") as fh:
        lines = fh.read().split("\n")
    for i, line in enumerate(lines):
        m = re.match(r"^(mc|q|w|alt):\s*(.*)", line)
        if m:
            if m.group(1) != "alt":
                group = {"f": [], "calc": False, "v": []}
                out.append(group)
            if group is not None:
                group["v"].append([i + 1, m.group(1), m.group(2), []])
            continue
        if group is None:
            continue
        if line.startswith("f: "):
            group["f"].append(line[3:].strip())
        elif line.startswith("vf: "):
            group["v"][-1][3].append(line[4:].strip())
        elif line.strip() == "calc":
            group["calc"] = True
        elif line.startswith("i: ") or line.startswith(">>"):
            group = None
    for g in out:
        for line, kind, text, own in g["v"]:
            yield line, kind, text, g["calc"], g["f"] + own


def main():
    path = sys.argv[1]
    show_all = "--all" in sys.argv
    gaps = 0
    total = 0
    for line, kind, text, calc, formulas in versions(path):
        total += 1
        if formulas and not show_all:
            continue
        if not formulas:
            gaps += 1
        print(f"{line:5} {kind:4}{' calc' if calc else '     '} {text}" + (f"   [{' ; '.join(formulas)}]" if formulas else ""))
    print(f"# {gaps} of {total} question versions show no formula", file=sys.stderr)


if __name__ == "__main__":
    main()
