# PaperPy: check a Python program on paper

A worksheet for desk-checking Python by hand, plus a helper that does the
boring parts for you. It copies the code onto the sheet, checks the syntax,
lists the variables, fills in your test inputs, and marks which lines can fail.
You do the run. Then it gives you the answer key to check yourself against.

## Quick start

```bash
python3 paperpy.py my_program.py --prep -i 6 -i bob   # 1. makes my_program-sheet.html: print it
                                                      # 2. run the program by hand on the sheet
python3 paperpy.py my_program.py -i 6 -i bob          # 3. answer key: compare it with your sheet
```

`-i` gives the values the program's `input()` calls will receive, in order.
Leave it out if the program doesn't read input.

No computer at hand? Print `print/paperpy-kit-A4.pdf` (or `-Letter.pdf`):

| Page | |
|---|---|
| 1 | **Rules**: how to use the sheet, on one page |
| 2 | Blank worksheet: print as many as you need |
| 3 | Worked example: a sheet made with `--prep -i 6`, then run by hand |

## The sheet

| Zone | Convention |
|---|---|
| **CODE** | `?` in the check column: this line reads something that might be missing. `!`: it does something that might not be allowed. Unmarked lines can't fail. Shaded lines wait until their function is called. Use **laps · tests** for loop tallies, for-loop items and `T`/`F` for if-tests. |
| **RAM** | One row per variable. Slash the old value and write the new one to its right; never erase. A list or dict gets one item per cell (the cell number is the index). `→ a` means the same object as row `a`. |
| **INPUT** | Your test inputs, in order. Each `input()` takes the first value that isn't struck: strike it, and copy the prompt and value into OUT. |
| **FRAMES** | One box per function call. Cross it out when it returns. |
| **OUT** | What the program prints. |
| **ERR** | Tick one of four boxes, then write the line and why. The first error stops the run. |

| ERR | Covers |
|---|---|
| `S` | SyntaxError, IndentationError (nothing runs) |
| `?` | NameError, IndexError, KeyError, or no INPUT value left: something isn't there |
| `!` | TypeError, ValueError, ZeroDivisionError, AttributeError: something isn't allowed |
| `∞` | never ends: a loop lap that changed nothing in RAM or INPUT will repeat forever |

Write values the way Python shows them (`'6'`, `3.0`, `True`, `None`).

## What `--prep` fills in

```
$ python3 paperpy.py examples/01_scores.py --prep -i 6
SYNTAX       ✓ checked for you
CODE         12 lines copied · 4 lines shaded: they wait until called
RAM          names listed: avg, scores, extra, label
FRAMES       avg: nums, total, n
INPUT        6
HINTS        8 of 11 lines marked (? might be missing · ! might not be allowed); the rest can't fail
sheet ready: 01_scores-sheet.html
```

- The syntax check is ticked, or the broken line is circled `S` if there's a
  syntax error.
- The code is printed with its line numbers.
- Function bodies are shaded and marked "runs when called".
- RAM has every variable name listed, and functions/modules already filled in
  (`def L1`).
- Frame boxes have each function's parameter and local names.
- Your `-i` values are printed in INPUT.
- The `?` / `!` hints appear only on lines that can fail. A line with
  `input()` gets `?`, because INPUT can run out.
- Loop and if lines get a laps or T/F prompt.

## Answer key

```bash
python3 paperpy.py examples/01_scores.py -i 6                  # what the sheet should say
python3 paperpy.py examples/01_scores.py -i 6 --trace          # + every RAM write in order
python3 paperpy.py examples/01_scores.py -i 6 --sheet key.html # as a filled-in sheet
```

```
SYNTAX       ✓ ok (12 lines)
RUN          17 line steps

RAM
  avg     def L1
  scores  [8, 5, 9] → [8, 5, 9, 6]
          cells  0:8  1:5  2:9  3:6
  extra   '6'

FRAME avg#1   called from L10
  nums    → scores
  total   0 → 8 → 13 → 22 → 28
  n       8 → 5 → 9 → 6
  ⏎       7.0

INPUT   used: 6

OUT
  score? 6   ← L8
  avg: 7.0   ← L10

LAPS · TESTS  (| = one lap, values = for-loop items, T/F = if tests)
  L3   8 5 9 6

ERR  (!) not allowed at L11   [is it allowed?]
     L11: label = "best: " + max(scores)
     Python says: TypeError: can only concatenate str (not "int") to str
```

INPUT values the program never asked for are listed as "left over".

The exit code is 0 if the program ran to the end and 1 if it stopped. The `∞`
check is a proof (inputs included). If the program keeps state the helper
can't see (iterators, closures, `random`), it falls back to a step limit and
says the result is "not proven".

Only the standard library is needed (Python 3.10+; tested on 3.13).

## Practice programs

| File | Run with | Answer |
|---|---|---|
| `examples/01_scores.py` | `-i 6` | `!` L11 |
| `examples/02_countdown.py` | | runs clean |
| `examples/03_stuck.py` | | `∞` L3 |
| `examples/04_colon.py` | | `S` L2 |
| `examples/05_typo.py` | | `?` L5 |
| `examples/06_fizz.py` | | runs clean |
| `examples/07_alias.py` | | `?` L7 |
| `examples/08_total.py` | `-i 4 -i 5 -i q` | runs clean (prints `total 9`) |

## Files

```
paperpy.py            prep + answer key
sheets.py             rules page + worksheet (HTML); python3 sheets.py rebuilds print/paperpy-kit.html
tools/build_pdf.js    node tools/build_pdf.js → print/paperpy-kit-A4.pdf and -Letter.pdf
tests/                python3 -m unittest discover -s tests
fonts/                Patrick Hand, for the handwriting on the example (SIL OFL, see OFL.txt)
```

The pages are 190 × 260 mm, so they print on A4 and US Letter without scaling.
