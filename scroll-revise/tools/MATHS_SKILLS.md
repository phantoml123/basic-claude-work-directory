# Writing Maths questions (exam-style skills)

Maths questions in ScrollRevise are **exam questions with fresh numbers every time**. Each one is a *skill*: a short
definition in a content file (`tools/content/h640-*.txt`) that `tools/build_packs.py` turns into up to 60 versions,
each with its own numbers, answer and mark scheme. In the app the student sees the question (and its diagram) with its
marks, does the working on paper or on the scratch pad, and types the answer on an answer line (`y = …`) with the
phone's keyboard. Then the mark scheme is shown with each mark ticked or crossed. A right answer gets full marks; a
wrong one loses the answer mark (A1), and the method marks are given for the working (the student ticks them, or the
on-device AI reads them off the scratch pad).

`tools/content/h640-4a-differentiation.txt` is the worked model: read its `s:` blocks before writing any.

## What a topic should look like

- **Facts stay** (`i:` with its `d:` diagram): they teach. Leave them as they are unless a fact is wrong.
- **Calculations become skills** (`s:`): every typed or multiple-choice question whose answer is worked out (a number,
  an expression, an equation, coordinates, a probability, a value of x...) is replaced by a skill testing the same thing.
- **Multiple choice stays only for "which method?", "why?" and "which statement is true?"** questions: things you
  choose, not calculate.
- **Written questions (`w:`) stay** for proofs, explanations and "show that"s.
- **Typed recall questions** (a word or a term as the answer) can stay as they are.
- **Lengths like the other subjects**: most questions short. Aim for roughly **45% one-mark** questions (no steps: just
  `q:` and `a:`), **35% two or three marks**, **20% four marks**. **Never more than 4 marks**: split anything longer
  into two skills (for example "find the stationary points" and "determine their nature").
- **Same amount of questions**: about one to three questions per fact, as now. Replace, don't multiply.
- **Tiers**: keep the tier of the questions you replace (`tier: core`, the default, `exam` or `stretch`). A question
  can't be easier than its fact (a stretch fact needs stretch questions).
- Questions belong to the nearest fact above them, which the app shows first, so put each skill under the fact it uses.

## A skill

```
s: Equation of a tangent                      its name
tier: exam                                    optional
let: a = nz(-3, 3)                            random values, in order (Python; helpers below)
let: p = nz(-2, 3)
let: m = 2*a*p + b
where: m != 0                                 optional: draw again unless this holds (as many as you like)
q: Find the equation of the tangent to y = {poly((a, 2), (b, 1), (k, 0))} at the point where x = {p}.
dg: graph {p-4} {p+4} {lo} {hi}; plot ...     optional diagram (see below)
f: ...                                        optional formula-sheet line, copied exactly from tools/formulas/h640.txt
step: M1 | dy/dx = [{poly((2*a, 1), (b, 0))}]
step: A1 | The gradient at x = {p}: m = [{m}]
step: - | The point: when x = {p}, y = [{y0}]
step: M1 | Put them in y − y₁ = m(x − x₁): y − [{y0}] = [{m}](x − [{p}])
or: y = {m}x + c through ({p}, {y0}): {y0} = {m} × {br(p)} + c, so c = {y0 - m*p}
a: y = [{poly((m, 1), (y0 - m*p, 0))}]
slip: {poly((m, 1), (y0, 0))} :: The tangent goes through ({p}, {y0}): use y − y₁ = m(x − x₁).
x: Put the point and the gradient into y − y₁ = m(x − x₁), then multiply out.
```

A blank line ends a skill. `{...}` is worked out with the version's values and written in.

### The mark scheme: `step:`, `or:` and `a:`

- Each `step:` is a mark in the mark scheme, as in an OCR mark scheme (the student never sees the steps before
  answering: there are no worked examples or filled-in steps; they do all the working and see the mark scheme after):
  - `M1 |` a method mark (the default if you write no tag),
  - `A1 |` an accuracy mark (a correct value that depends on the method before it),
  - `B1 |` an independent mark (a correct fact or value, however it was got),
  - `- |` a line of working with no mark of its own (shown in the mark scheme as part of the working).
- The `a:` line is the **answer line** the student types on, worth one more mark: A1 if any step has a mark, B1 if
  not. So the question's marks are (marked steps) + 1. **At most 4.**
- `or:` lines, right after a step, give **other methods an examiner would accept for that mark**, filled in with the
  version's numbers. Add one wherever a real mark scheme would: y = mx + c instead of y − y₁ = m(x − x₁); factorising,
  the formula or completing the square; substitution or elimination; expanding instead of the chain rule; a different
  order of working; a tree diagram instead of a formula; radians instead of degrees in a calculator check... The
  student ticks the mark if their working matches the step **or** any of its `or:` lines, and the on-device AI is
  told to accept any of them.
- A one-mark question has no steps: just `q:` and `a:` (B1).
- Keep steps short (one line each). Boxes `[...]` in steps hold the values worked out (they're picked out in the
  mark scheme); the student never types into steps, only into the answer line.

### The answer line and its boxes

The answer line is written as the answer is written in the exam, with a box `[...]` for each whole answer typed (never boxes inside an expression, like `(x + [..])² + [..]` or `[..]i + [..]j`: the student types the whole expression in one box, `[(x {s(p)})^2 {s(q)} ; square form]`, `[{a}i {s(b)}j]`):
`dy/dx = [...]`, `y = [...]`, `x = [...] or x = [...]`, `( [...] , [...] )`, `P(X ≤ 3) = [...]`, `[...] m s⁻¹`.
Units and labels go outside the boxes. A box is `[answer]` or `[answer ; options]`:

- a box whose answer has a letter in it (other than e and π) takes an **expression**, checked by working both out at
  several values, so any equivalent form is right (`3(2x + 1)` = `6x + 3`);
- otherwise a **number**, which may be typed as a calculation (`12/5`, `2√3`); exactly equal unless:
  - `3sf` or `2dp`: a rounded answer is right if it's within half a unit of the last place (use these for calculator
    answers: probabilities `4dp` or `3sf`, lengths `3sf`...); give the answer itself unrounded, e.g. `[{p} ; 3sf]`,
  - `tol 1%`: within 1% (readings from graphs, approximations),
  - `exact`: a decimal is sent back to be given exactly (fractions, surds, π);
- `inequality`: the whole box is an inequality, typed as written (`[x < {a} or x > {b} ; inequality]`,
  `[{lo} ≤ x < {hi} ; inequality]`, `[X ≥ {c} ; inequality]`, `[x̄ ≤ {k} ; inequality, 3sf]`) and compared as the set of
  values it allows (`3sf`/`2dp`/`tol` apply to its ends). Never lay out an inequality as boxes (`x [<|>] [..]`).
- `factorised`, `square form`, `rationalised`: the answer must be in that form as well as equal (a product of
  brackets; a(x + p)² + q; no surd on the bottom of a fraction), so typing back the question's expression doesn't pass.
- `choose a|b|c`: one of a few words or signs, typed (`[{'minimum' if d > 0 else 'maximum'} ; choose maximum|minimum]`,
  `[{'>' if up else '<'} ; choose >|<]`, `[{'Reject' if p < 0.05 else 'Do not reject'} ; choose Reject|Do not reject]`).
  The first three letters are enough when only one choice starts with them.

Things the app can read in a box: numbers, + − × ÷ / ^, brackets, x y t θ and other letters, √, π, e, sin cos tan
(and sec cosec cot, arcsin...), ln, log, |x|, implicit multiplication (`3x`, `2(x + 1)`, `x sin x`). Vectors: write
them as `[...]i + [...]j` or as a column `( [...] , [...] )`. Inequalities: `x [> ; choose >|<] [{h}]`.

### Slips and explanations

- `slip: <wrong answer> :: <what went wrong>` — a common wrong final answer (single-box answers) and what to tell a
  student who gives it. Add the one or two mistakes students really make. A slip that comes out equal to the right
  answer for some numbers is left out automatically.
- `x: ...` — the method in a sentence, shown after a wrong answer.

### Choosing the numbers

- Helpers (all in `tools/skills.py`): `rint(lo, hi)`, `nz(lo, hi)` (not 0), `pick(a, b, ...)`, `rdec(lo, hi, dp)`
  (a decimal), `F(p, q)` (an exact fraction), `sf(v, 3)`, `dp(v, 2)`, `comb`, `factorial`, `binom_pdf(n, p, k)`,
  `binom_cdf(n, p, k)` (P(X ≤ k)), `norm_cdf(x, mu, sigma)` (P(X < x)), `inv_norm(p, mu, sigma)`, `sqrt`, `sin`,
  `cos`, `tan`, `asin`, `acos`, `atan`, `atan2`, `radians`, `degrees`, `exp`, `ln`/`log`, `math`, `gcd`, `pi`, `e`.
- Writing them in: `num(v)` (tidy number), `c(v)` (a coefficient: 1 left out, −1 as −), `s(v)` (+ 3 or − 3),
  `sc(v)`, `br(v)` (a negative number in brackets), `term(coef, 'x', n)`, `poly((a, 2), (b, 1), (k, 0))`.
- The text is tidied as an examiner would write it, so a line can follow the formula: `(x − {br(a)})` with a = −2
  shows as (x + 2), `{p} + {q}` with q = −3 as 1 − 3, `(x − {a})` with a = 0 as x, `1x` as x, and a negative value
  before a power is bracketed (`{h}²` with h = −2 is (−2)²). A negative after × keeps its brackets: × (−2).
- Choose ranges that give **nice working** (whole numbers where an exam would have them) and **enough variety** (at
  least 20 different versions). Use `where:` to rule out degenerate cases (a zero gradient, a repeated root, a
  probability of 0 or 1, a negative length...). A `let:` that divides by 0 or takes the root of a negative number
  just draws again.
- Calculator answers: work them out in full in `let:` and give the box `3sf`/`4dp`, as the exam would.

### Diagrams (`dg:`)

Where an exam question would have a diagram (a graph, a triangle, a force diagram, a shaded area, a vector...):
`graph x0 x1 y0 y1 [grid]` (axes) or `space x0 x1 y0 y1` (no axes, equal scales), then `plot f(x) [dash] [accent]`,
`point x y ["P"] [open]`, `line x0 y0 x1 y1 [dash] [arrow] ["label"]`, `vector x0 y0 x1 y1 ["label"]`,
`tangent f(x) at a`, `normal f(x) at a`, `vline x`, `hline y`, `shade f(x) from a to b`, `polygon x0 y0 x1 y1 ...`,
`circle cx cy r`, `label x y "text"`, separated by `;`, with `{...}` for the version's numbers. Use equal scales
(`space`, or a graph window with the same width:height as 4:3) when angles must look right. Preview one with
`python3 tools/diagrams.py '<description>' /tmp/out.png` and look at it.

## Checking your work

Run `python3 tools/build_packs.py --check tools/content/<your file>.txt` after every few skills. It builds every
version of every skill and refuses anything wrong (a box that isn't maths, more than 4 marks, a slip equal to the
answer, a diagram that can't be drawn, a fact without a question, a too-long fact...). It must end with `OK` lines
and no `ERROR`. Also read a few built versions to check the numbers make sense, e.g.:

```
python3 -c "import sys; sys.path.insert(0,'tools'); import build_packs as b
_, packs = b.parse_file('tools/content/<file>.txt')
for p in packs:
    for c in b.finish(p, '<file>.txt')['cards']:
        if c['type'] == 'skill': print(c['instances'][0]['question'], '=>', c['instances'][0]['answer']['boxes'])"
```

Don't run the full build (`build_packs.py` without `--check`), Gradle, or git: those are done once at the end.
