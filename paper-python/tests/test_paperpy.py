"""Tests for the PaperPy answer key.   python3 -m unittest discover -s tests"""
import os
import sys
import textwrap
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, ROOT)

import paperpy  # noqa: E402
import sheets  # noqa: E402


def run(src, **kw):
    return paperpy.run("<test>", textwrap.dedent(src).lstrip("\n"), **kw)


def out(res):
    return [t for _, t in res.out]


def ram(res, name):
    return paperpy.row_history(res.scopes[0].rows[name])


class Examples(unittest.TestCase):
    """Every shipped example gives the documented answer."""

    def ex(self, name, **kw):
        return paperpy.run(os.path.join(ROOT, "examples", name), **kw)

    def test_scores_type_error(self):
        res = self.ex("01_scores.py")
        self.assertEqual((res.error.code, res.error.line), ("T", 10))
        self.assertEqual(out(res), ["avg: 7.0"])
        frame = res.scopes[1]
        self.assertEqual(frame.label, "avg#1")
        self.assertEqual(frame.call_line, 9)
        self.assertEqual(frame.ret, "7.0")
        self.assertEqual(paperpy.row_history(frame.rows["nums"]), ["@scores"])
        self.assertEqual(paperpy.row_history(frame.rows["total"]), ["0", "8", "13", "22", "28"])
        self.assertEqual(res.marks[3], ["8", "5", "9", "6"])

    def test_countdown_clean(self):
        res = self.ex("02_countdown.py")
        self.assertIsNone(res.error)
        self.assertEqual(out(res), ["3", "2", "1", "go!"])
        self.assertEqual(res.marks[2], ["|", "|", "|"])

    def test_stuck_loop_guard(self):
        res = self.ex("03_stuck.py")
        self.assertEqual((res.error.code, res.error.line, res.error.proven), ("∞", 3, True))

    def test_colon_syntax(self):
        res = self.ex("04_colon.py")
        self.assertFalse(res.compiled)
        self.assertEqual((res.error.code, res.error.line, res.error.bicep), ("S", 2, "C"))
        self.assertEqual(res.out, [])

    def test_typo_name(self):
        res = self.ex("05_typo.py")
        self.assertEqual((res.error.code, res.error.line), ("N", 5))
        self.assertEqual(out(res), ["cost 12"])

    def test_fizz_marks(self):
        res = self.ex("06_fizz.py")
        self.assertIsNone(res.error)
        self.assertEqual(res.marks[2], list("FFTFFT"))
        self.assertEqual(res.marks[4], list("FTTF"))

    def test_alias(self):
        res = self.ex("07_alias.py")
        self.assertEqual(ram(res, "b"), ["@a"])
        self.assertEqual(ram(res, "a"), ["[1, 2]", "[1, 2, 3]"])
        self.assertEqual(ram(res, "c")[-1], "[99, 2, 3]")
        self.assertEqual((res.error.code, res.error.line), ("X", 7))


class Pass1(unittest.TestCase):
    def letter(self, src):
        res = run(src)
        self.assertFalse(res.compiled)
        return res.error.code, res.error.bicep

    def test_bicep_letters(self):
        self.assertEqual(self.letter("x = (1, 2\n"), ("S", "B"))
        self.assertEqual(self.letter("x = 'abc\n"), ("S", "B"))
        self.assertEqual(self.letter("if True:\nprint(1)\n"), ("I", "I"))
        self.assertEqual(self.letter("while x < 3\n    x = 1\n"), ("S", "C"))
        self.assertEqual(self.letter("if x = 3:\n    pass\n"), ("S", "E"))
        self.assertEqual(self.letter("3 = x\n"), ("S", "E"))
        self.assertEqual(self.letter("print 'hi'\n"), ("S", "P"))

    def test_syntax_error_anywhere_means_no_output(self):
        res = run("print('first')\nprint('second'\n")
        self.assertEqual(res.out, [])


class Gates(unittest.TestCase):
    def code(self, src):
        return run(src).error.code

    def test_codes(self):
        self.assertEqual(self.code("print(5 / 0)"), "Z")
        self.assertEqual(self.code("d = {}\nd['k']"), "K")
        self.assertEqual(self.code("int('3.5')"), "V")
        self.assertEqual(self.code("'abc'.append(1)"), "A")
        self.assertEqual(self.code("len(5)"), "T")
        self.assertEqual(self.code("def f():\n    print(y)\n    y = 1\nf()"), "N")  # UnboundLocalError

    def test_output_before_error_is_kept(self):
        res = run("print('a')\nprint(1 + 'b')\nprint('never')")
        self.assertEqual(out(res), ["a"])
        self.assertEqual((res.error.code, res.error.line), ("T", 2))


class LoopGuard(unittest.TestCase):
    def test_no_false_alarm_nested(self):
        res = run("""
            for i in [1, 1, 1]:
                j = 0
                while j < 1:
                    j += 1
            print('ok')
        """)
        self.assertIsNone(res.error)

    def test_no_false_alarm_hidden_state(self):
        res = run("""
            def counter():
                c = 0
                def inc():
                    nonlocal c
                    c += 1
                    return c
                return inc
            tick = counter()
            x = 0
            while tick() < 4:
                pass
            print('done')
        """)
        self.assertIsNone(res.error)
        self.assertEqual(out(res), ["done"])

    def test_one_line_loop(self):
        res = run("x = 1\nwhile x: pass\n")
        self.assertEqual(res.error.code, "∞")

    def test_input_falls_back_to_step_limit(self):
        res = run("x = input()\nwhile x:\n    pass\n", inputs=["go"], step_limit=200)
        self.assertEqual(res.error.code, "∞")
        self.assertFalse(res.error.proven)

    def test_recursion(self):
        res = run("def f(n):\n    return f(n + 1)\nf(0)\n")
        self.assertEqual((res.error.code, res.error.line), ("∞", 2))


class RamNotation(unittest.TestCase):
    def test_values_show_their_type(self):
        res = run("a = 5\nb = 5.0\nc = '5'\nd = True\ne = None\nf = 6 / 2\n")
        self.assertEqual([ram(res, n)[-1] for n in "abcdef"], ["5", "5.0", "'5'", "T", "Ø", "3.0"])

    def test_function_row(self):
        res = run("x = 1\n\ndef f():\n    return 2\n")
        self.assertEqual(ram(res, "f"), ["ƒL3"])

    def test_mutator_returns_none(self):
        res = run("L = [3, 1]\nx = L.sort()\n")
        self.assertEqual(ram(res, "x"), ["Ø"])
        self.assertEqual(ram(res, "L"), ["[3, 1]", "[1, 3]"])

    def test_returned_list_is_not_an_alias(self):
        res = run("def mk():\n    out = [1]\n    return out\nr = mk()\nr.append(2)\n")
        self.assertEqual(ram(res, "r"), ["[1]", "[1, 2]"])

    def test_print_forms(self):
        res = run("print('hi', 5, 7.0, True, None, ['a', 1])\nprint('a', end='')\nprint('b')\nprint()\n")
        self.assertEqual(out(res), ["hi 5 7.0 True None ['a', 1]", "ab", ""])

    def test_input_answers(self):
        res = run("n = input('n? ')\nprint(int(n) * 2)\n", inputs=["21"])
        self.assertEqual(out(res), ["n? 21", "42"])


class Sheets(unittest.TestCase):
    def test_every_example_renders(self):
        for name in sorted(os.listdir(os.path.join(ROOT, "examples"))):
            res = paperpy.run(os.path.join(ROOT, "examples", name))
            page = sheets.document([sheets.worksheet(res)])
            self.assertIn("class='page sheet'", page, name)

    def test_kit_pages(self):
        page = sheets.document([sheets.card(), sheets.worksheet()])
        self.assertEqual(page.count("class='page "), 2)


if __name__ == "__main__":
    unittest.main()
