# PaperPy: check a Python program on paper

A worksheet for desk-checking Python by hand, plus a helper that does the
boring parts for you. It copies the code onto the sheet, checks the syntax,
lists the variables, and marks which lines can fail. You do the run. Then it
gives you the answer key to check yourself against.

## Quick start

```bash
python3 paperpy.py my_program.py --prep     # 1. makes my_program-sheet.html: open it, print it
                                            # 2. run the program by hand on the sheet
python3 paperpy.py my_program.py            # 3. answer key: compare it with your sheet
```

No computer at hand? Print `print/paperpy-kit-A4.pdf` (or `-Letter.pdf`).
Page 1 is a blank sheet to copy your code onto, and page 2 is a worked example.

## The sheet

| Zone | Convention |
|---|---|
| **CODE** | `?` in the check column: this line reads something that might be missing. `!`: it does something that might not be allowed. Unmarked lines can't fail. Shaded lines wait until their function is called. Use **laps · tests** for loop tallies, for-loop items and `T`/`F` for if-tests. |
| **RAM** | One row per variable. Slash the old value and write the new one to its right; never erase. A list or dict gets one item per cell (the cell number is the index). `→ a` means the same object as row `a`. |
| **FRAMES** | One box per function call. Cross it out when it returns. |
| **OUT** | What the program prints. |
| **ERR** | Tick one of four boxes, then write the line and why. The first error stops the run. |

| ERR | Covers |
|---|---|
| `S` | SyntaxError, IndentationError (nothing runs) |
| `?` | NameError, IndexError, KeyError: something isn't there |
| `!` | TypeError, ValueError, ZeroDivisionError, AttributeError: something isn't allowed |
| `∞` | never ends: a loop lap that changed nothing in RAM will repeat forever |

Write values the way Python shows them (`'hi'`, `3.0`, `True`, `None`).

## What `--prep` fills in

```
$ python3 paperpy.py examples/01_scores.py --prep
SYNTAX       ✓ checked for you
CODE         11 lines copied · 4 lines shaded: they wait until called
RAM          names listed: avg, scores, label
FRAMES       avg: nums, total, n
HINTS        7 of 10 lines marked (? might be missing · ! might not be allowed); the rest can't fail
sheet ready: 01_scores-sheet.html
```

- The syntax check is ticked, or the broken line is circled `S` if there's a
  syntax error.
- The code is printed with its line numbers.
- Function bodies are shaded and marked "runs when called".
- RAM has every variable name listed, and functions/modules already filled in
  (`def L1`).
- Frame boxes have each function's parameter and local names.
- The `?` / `!` hints appear only on lines that can fail.
- Loop and if lines get a laps or T/F prompt.

Page 2 of the PDF kit shows a prepped sheet after a hand run: the typed parts
come from `--prep` and the handwriting is the run.

## Answer key

```bash
python3 paperpy.py examples/01_scores.py              # what the sheet should say
python3 paperpy.py examples/01_scores.py --trace      # + every RAM write in order
python3 paperpy.py examples/01_scores.py --sheet key.html   # as a filled-in sheet
python3 paperpy.py my_program.py -i 5 -i bob          # answers for input() calls
```

```
SYNTAX       ✓ ok (11 lines)
RUN          16 line steps

RAM
  avg     def L1
  scores  [8, 5, 9] → [8, 5, 9, 6]
          cells  0:8  1:5  2:9  3:6

FRAME avg#1   called from L9
  nums    → scores
  total   0 → 8 → 13 → 22 → 28
  n       8 → 5 → 9 → 6
  ⏎       7.0

OUT
  avg: 7.0   ← L9

LAPS · TESTS  (| = one lap, values = for-loop items, T/F = if tests)
  L3   8 5 9 6

ERR  (!) not allowed at L10   [is it allowed?]
     L10: label = "best: " + max(scores)
     Python says: TypeError: can only concatenate str (not "int") to str
```

The exit code is 0 if the program ran to the end and 1 if it stopped. The `∞`
check is a proof when the program is deterministic. If it reads `input()` or
keeps hidden state (iterators, closures, `random`), the helper falls back to a
step limit and says the result is "not proven".

Only the standard library is needed (Python 3.10+; tested on 3.13).

## Practice programs

| File | Answer |
|---|---|
| `examples/01_scores.py` | `!` L10 |
| `examples/02_countdown.py` | runs clean |
| `examples/03_stuck.py` | `∞` L3 |
| `examples/04_colon.py` | `S` L2 |
| `examples/05_typo.py` | `?` L5 |
| `examples/06_fizz.py` | runs clean |
| `examples/07_alias.py` | `?` L7 |

## Files

```
paperpy.py            prep + answer key
sheets.py             the worksheet (HTML); python3 sheets.py rebuilds print/paperpy-kit.html
tools/build_pdf.js    node tools/build_pdf.js → print/paperpy-kit-A4.pdf and -Letter.pdf
tests/                python3 -m unittest discover -s tests
fonts/                Patrick Hand, for the handwriting on the example (SIL OFL, see OFL.txt)
```

The sheet is 190 × 260 mm, so it prints on A4 and US Letter without scaling.
