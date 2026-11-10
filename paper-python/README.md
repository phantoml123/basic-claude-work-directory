# PaperPy: run Python on paper

PaperPy turns a sheet of paper into a Python computer. You **compile** a program
the way Python does: one scan finds syntax errors before anything runs. Then
you **run** it line by line, storing variables in a grid (**RAM**), writing
what `print` shows in an output box (**OUT**), and putting each line through
three quick checks (**gates**) that catch errors as they happen, the way
Python would.

It's built to be fast with a pen:

- The value shows its own type (`5`, `5.0`, `'5'`), so you never write a type column.
- You never erase. You slash the old value and write the new one beside it, so
  each row becomes its own history.
- List items sit in numbered cells, so indexing is reading a column number.
- Errors are a single circled letter plus a line number: `Ⓣ10`.
- You only check a line where something can actually go wrong.

```
paper-python/
├── print/paperpy-kit-A4.pdf       ← print this (or the -Letter.pdf)
│     page 1  reference card       keep beside you
│     page 2  blank worksheet      print as many as you like
│     page 3  worked example       a filled-in sheet to copy from
├── paperpy.py                     answer key: checks a paper run
├── sheets.py                      builds the printable pages
├── examples/                      small programs to practise on
└── tests/                         python3 -m unittest discover -s tests
```

---

## 1. The sheet

| Zone | What goes there |
|---|---|
| **CODE** | The program, one line per row, with line numbers printed. Faint guides mark each indent level. ✓ a line when it runs. The grey **laps · tests** column records loop laps and `if` results. |
| **RAM** | One row per variable: the name, then values left to right. The header numbers the cells `0 1 2 …` so lists can be read by index. |
| **FRAMES** | One box per function call: its parameters and local variables, plus the value it returns. |
| **OUT** | Exactly what the program prints, one line per `print`. |
| **ERR** | The first error: a circled code, the line, which check caught it, and why. |

A program runs in two passes, like real Python: **COMPILE**, then **RUN**.
Keep your pen tip on the line that's running.

## 2. Pass 1: Compile = BICEP

Scan **every line once** before running anything, checking five things:

| | Check | Catches |
|---|---|---|
| **B** | **Brackets** and quotes balance: `( [ {` and `'` `"` each close | `x = (1, 2`, `'abc` |
| **I** | **Indent**: after a `:` line, go one guide deeper. Come back out only to a guide you already used | missing or extra indentation |
| **C** | **Colon** ends every `if elif else for while def class try except with` line | `if x > 5` |
| **E** | **Equals**: `=` stores into a name, and tests use `==` | `if x = 3:`, `3 = x` |
| **P** | **Python words**: `elif` (not `else if`), `print(...)` with brackets, no keyword used as a name | `print 'hi'`, `for = 3` |

If a check fails, write `Ⓢ` (or `Ⓘ` for indentation), the line number and the
letter in ERR, for example **`Ⓢ L2 · C`**, then stop. **Nothing runs and OUT
stays empty.** Real Python compiles the whole file first, so even a mistake on
the last line means the first line never prints.

While you scan, draw a bar down the left of each block and skip `def` bodies.
They only run when the function is called.

## 3. Pass 2: Run, one line at a time

Every line goes through the same four steps:

```
NAME  →  TYPE  →  VALUE  →  WRITE
```

| Gate | Question | Fail → |
|---|---|---|
| **NAME** | Does every name I *read* have a row (in the current frame, in RAM, or as a built-in)? | `Ⓝ` NameError: typo, used before being set, forgot the quotes in `print(hi)` |
| **TYPE** | Do both sides of each operator fit the **type grid**? Does the type have this method? | `Ⓣ` TypeError, `Ⓐ` AttributeError |
| **VALUE** | Dividing by 0? Index outside `−len … len−1`? Key missing? Bad conversion? | `Ⓩ` ÷0, `Ⓧ` IndexError, `Ⓚ` KeyError, `Ⓥ` ValueError |
| **WRITE** | Store the result in RAM, or print it to OUT. ✓ the line and move on | |

**Only check what can fail.** `x = 5` or `print('hi')` reads no names and does
no maths, so skip the gates and just write. Most lines in a real program take
one or two seconds.

When a gate fails, Python stops right there. Write the circled code and line
in ERR. **OUT keeps everything printed before the error**, the same as a real
terminal.

## 4. Writing values: the value is the type

| Write | Type | Rule |
|---|---|---|
| `5` | int | |
| `5.0` | float | always write the decimal point |
| `'5'` | str | always keep the quotes in RAM |
| `T` / `F` | bool | |
| `Ø` | None | |
| `[8, 5]` `{'a': 1}` `(1, 2)` | list, dict, tuple | lists go in cells |
| `ƒL3` | function | its `def` is on line 3 |
| `@a` | alias | the *same* list or dict as row `a`, not a copy |

Because strings always keep their quotes and floats keep their point, the TYPE
gate is a quick look, not a lookup.

## 5. RAM rules

- **New value:** slash the old one and write the new one to its right. Never
  erase. The current value is the last one that isn't slashed.
- **Lists use the cells.** The cell number is the index.
  - `L.append(v)`: write v in the next empty cell.
  - `L.pop()`: slash the last live cell (that's the value it returns).
  - `L[i] = v`: slash cell i and write v in it.
  - `len(L)`: the number of live cells.
- **`b = a` where a is a list or dict:** write `@a` in b's row. Any change made
  through b goes in **a's** row, because they're the same object. Only `a[:]`
  and `list(a)` make a real copy.
- **`def f(...):`:** write `f  ƒL1` in RAM and nothing else.
- **Mutating methods return Ø.** `x = L.append(3)` sets x to `Ø`. The same goes
  for `sort`, `reverse`, `insert` and `remove`.

## 6. The type grid

`num` means int, float or bool (`T` = 1, `F` = 0). `s` is a string, `L` a list.

| Operation | Works | `Ⓣ` TypeError |
|---|---|---|
| `+` | num+num, s+s, L+L | s+num, L+num, s+L |
| `-` | num−num | anything with s or L |
| `*` | num*num, s*int, L*int | s*s, s*float |
| `/` | num/num → **always float** (`6/2` = `3.0`) | s, L |
| `//` `%` `**` | num (int if both are int) | s, L |
| `<` `>` `<=` `>=` | num vs num, s vs s, L vs L | s vs num |
| `==` `!=` `and` `or` `not` | anything (never fails) | |
| `x in y` | y is s, L, dict or tuple; for a string y, x must be a string | `1 in 'ab'`, `1 in 5` |
| `a[i]` | a is s, L or tuple; i is an int | `s['a']`, `5[0]` |
| `len(x)` | s, L, dict, tuple | `len(5)` |
| `s[0] = …` | | strings and tuples can't change |
| `f(a, b)` | f is a function, number of args = number of params | `5()`, wrong count |

## 7. Flow

- **`if / elif / else`:** test from the top down and jot `T`/`F` in the
  *laps · tests* column. Run the first block that's T and skip the rest.
- **`for x in seq:`:** the first time, write the sequence beside the header
  (`range(4)` → `0 1 2 3`, `range(a, b)` → `a … b−1`). Each lap, strike the
  next item and write it in x's row. When none are left, jump below the block.
- **`while test:`:** if T, add a tally mark `|` and run the block. If F, jump
  below it.
- **`break`** jumps below the loop. **`continue`** goes back to the header.
- **False values:** `0`, `0.0`, `''`, `[]`, `{}`, `Ø` and `F`. Everything else
  counts as true.

### The loop guard (catching infinite loops)

Each time you get back to a `while` header, ask yourself: **did this lap slash
anything in RAM?** If not, everything the test reads is exactly as it was, so
the test can never change. Write **`∞`** at that line and stop. This is a
*proof*, not a guess, as long as the loop doesn't read `input()`.

## 8. Functions and frames

1. **Call `f(a, b)`.** Run the NAME gate on `f` (it needs an `ƒL` row in RAM),
   then the TYPE gate: the number of arguments must equal the number of
   parameters.
2. **Draw a frame:** `call f#1 · return to ↩L9`. That's the call count and the
   line you'll return to. The parameters are its first rows.
3. **Inside the function,** look names up in the frame first, then in RAM.
   Writes go into the frame (unless the function says `global x`). Reading a
   name the function only sets later is `Ⓝ`.
4. **`return v`:** write `⏎ v`, slash the frame, go back to the ↩ line, and
   put v where the call was. With no `return`, the value is `⏎ Ø`.

Recursion gives one new frame per call. Frames that never stop stacking are
`∞`.

## 9. Print → OUT

- One `print` makes one OUT line, with the values joined by single spaces.
- Strings lose their quotes: `print('hi', 5)` → `hi 5`. **Inside lists they
  keep them:** `['a', 1]`.
- `T` → `True`, `F` → `False`, `Ø` → `None`. Floats keep their point: `7.0`.
- `sep='-'` replaces the space, and `end=''` keeps the next print on the same
  line. `print()` prints an empty line.
- **f-strings:** replace each `{x}` with how x would print.

## 10. Error codes

| | Error | Caught by |
|---|---|---|
| `Ⓢ` | SyntaxError | PASS 1 (B, C, E, P) |
| `Ⓘ` | IndentationError | PASS 1 (I) |
| `Ⓝ` | NameError | NAME gate |
| `Ⓣ` | TypeError | TYPE gate |
| `Ⓐ` | AttributeError (no such method) | TYPE gate |
| `Ⓩ` | ZeroDivisionError | VALUE gate |
| `Ⓧ` | IndexError | VALUE gate |
| `Ⓚ` | KeyError | VALUE gate |
| `Ⓥ` | ValueError | VALUE gate |
| `∞` | never ends (infinite loop or recursion) | loop guard |

Write it circled with its line: `Ⓣ10` means a TypeError on line 10.

---

## 11. Worked example

`examples/01_scores.py`, which is page 3 of the PDF kit:

```python
 1  def avg(nums):
 2      total = 0
 3      for n in nums:
 4          total = total + n
 5      return total / len(nums)
 6
 7  scores = [8, 5, 9]
 8  scores.append(6)
 9  print("avg:", avg(scores))
10  label = "best: " + max(scores)
11  print(label)
```

**Pass 1:** all five BICEP checks pass. Draw block bars, and skip lines 2–5
(the body of `def`).

**Pass 2:**

| Line | What you do | Sheet afterwards |
|---|---|---|
| 1 | `def`: write a row in RAM | RAM `avg  ƒL1` |
| 7 | literal list, so no gates. Fill the cells | RAM `scores  8 │ 5 │ 9` |
| 8 | NAME ✓ (scores), TYPE ✓ (list has `append`): next empty cell | `scores  8 │ 5 │ 9 │ 6` |
| 9 | NAME ✓ (avg is `ƒL1`), 1 arg for 1 param ✓. Draw frame `avg#1 ↩L9` with `nums  @scores` | |
| 2 | `total = 0` | frame `total  0` |
| 3–4 ×4 | write `8 5 9 6` beside line 3 and strike one per lap. TYPE ✓ int+int each time | `total  0̸ 8̸ 13̸ 22̸ 28`, `n  8̸ 5̸ 9̸ 6` |
| 5 | VALUE ✓ (len is 4, not 0). `28 / 4` = `7.0` (`/` always gives a float) | `⏎ 7.0`, slash the frame |
| 9 | back at ↩L9: `print("avg:", 7.0)` | OUT `avg: 7.0` |
| 10 | `max(scores)` = `9`. TYPE gate: `'best: ' + 9` is **s + num**, which the grid doesn't allow | ERR `Ⓣ L10` |

The run stops. OUT holds `avg: 7.0`, and line 11 never runs, exactly as in
real Python:

```
avg: 7.0
Traceback (most recent call last):
  File "01_scores.py", line 10, in <module>
TypeError: can only concatenate str (not "int") to str
```

---

## 12. Check your paper run: `paperpy.py`

The answer key runs a program the same way the paper system does and prints
what your sheet should say: RAM rows with full history, frames, OUT (with the
line that printed each output line), the laps/tests marks, and the error code
with the gate that catches it.

```bash
python3 paperpy.py examples/01_scores.py             # the answer key
python3 paperpy.py examples/06_fizz.py --trace       # + every RAM write in order
python3 paperpy.py examples/01_scores.py --sheet key.html   # filled-in worksheet
python3 paperpy.py my_prog.py -i 5 -i bob            # answers for input() calls
```

```
PaperPy answer key ─ examples/01_scores.py
════════════════════════════════════════════════════════════════
PASS 1 · COMPILE   ✓ BICEP clean (11 lines)
PASS 2 · RUN       16 line steps

RAM
  avg     ƒL1
  scores  [8, 5, 9] → [8, 5, 9, 6]
          cells  0:8  1:5  2:9  3:6

FRAME avg#1   called from L9
  nums    @scores
  total   0 → 8 → 13 → 22 → 28
  n       8 → 5 → 9 → 6
  ⏎       7.0

OUT
  avg: 7.0   ← L9

CODE MARKS  (| = one lap, values = for-loop items, T/F = if tests)
  L3   8 5 9 6

ERR  (T) type at L10   [TYPE gate]
     L10: label = "best: " + max(scores)
     Python says: TypeError: can only concatenate str (not "int") to str
════════════════════════════════════════════════════════════════
```

It only needs the standard library (Python 3.10+; tested on 3.13). The exit code is 0 if the
program ran to the end and 1 if it stopped with an error.

### Practice programs

| File | What it shows | Answer |
|---|---|---|
| `01_scores.py` | function frame, alias, list cells | `Ⓣ L10` |
| `02_countdown.py` | while loop and tallies | runs clean |
| `03_stuck.py` | loop guard | `∞ L3` (`i` never changes) |
| `04_colon.py` | BICEP **C** | `Ⓢ L2 · C`, empty OUT |
| `05_typo.py` | NAME gate | `Ⓝ L5` (`qtty`) |
| `06_fizz.py` | if/elif/else T/F marks | runs clean |
| `07_alias.py` | `@a` vs a real copy | `Ⓧ L7` |

Try each one on paper first, then check it with the answer key.

### Rebuilding the printables

```bash
python3 sheets.py            # print/paperpy-kit.html (card, blank sheet, example)
node tools/build_pdf.js      # print/paperpy-kit-A4.pdf and -Letter.pdf
```

The pages are 190 × 260 mm, so they fit both A4 and US Letter without scaling.
The handwriting font on the example page is Patrick Hand (SIL Open Font
License, `fonts/OFL.txt`).

## 13. Scope

The paper system covers the core of Python: variables, arithmetic, strings,
lists, dicts, tuples, `if`/`for`/`while`, functions and recursion, `print`,
`input` and the common built-ins. Classes, generators, `try/except` and
imports run fine in the answer key, but the card doesn't have shorthand for
them. Write them out longhand in a frame if you need to. The answer key's
loop guard only *proves* a loop is infinite when the program is deterministic
and has no hidden state. If the program reads `input()` or uses
`random`/iterators/closures, it falls back to a step limit and says the result
is "not proven".
