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
        res = self.ex("01_scores.py", inputs=["6"])
        self.assertEqual((res.error.code, res.error.line), ("!", 11))
        self.assertEqual(out(res), ["score? 6", "avg: 7.0"])
        self.assertEqual(ram(res, "extra"), ["'6'"])
        self.assertEqual(res.inputs_used, 1)
        frame = res.scopes[1]
        self.assertEqual(frame.label, "avg#1")
        self.assertEqual(frame.call_line, 10)
        self.assertEqual(frame.ret, "7.0")
        self.assertEqual(paperpy.row_history(frame.rows["nums"]), ["→ scores"])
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
        self.assertEqual((res.error.code, res.error.line), ("S", 2))
        self.assertEqual(res.out, [])

    def test_typo_name(self):
        res = self.ex("05_typo.py")
        self.assertEqual((res.error.code, res.error.line), ("?", 5))
        self.assertEqual(out(res), ["cost 12"])

    def test_fizz_marks(self):
        res = self.ex("06_fizz.py")
        self.assertIsNone(res.error)
        self.assertEqual(res.marks[2], list("FFTFFT"))
        self.assertEqual(res.marks[4], list("FTTF"))

    def test_alias(self):
        res = self.ex("07_alias.py")
        self.assertEqual(ram(res, "b"), ["→ a"])
        self.assertEqual(ram(res, "a"), ["[1, 2]", "[1, 2, 3]"])
        self.assertEqual(ram(res, "c")[-1], "[99, 2, 3]")
        self.assertEqual((res.error.code, res.error.line), ("?", 7))


class Syntax(unittest.TestCase):
    def test_all_syntax_errors_are_S(self):
        for src in ["x = (1, 2\n", "if True:\nprint(1)\n", "while x < 3\n    x = 1\n",
                    "if x = 3:\n    pass\n", "print 'hi'\n", "break\n"]:
            res = run(src)
            self.assertFalse(res.compiled, src)
            self.assertEqual(res.error.code, "S", src)

    def test_syntax_error_anywhere_means_no_output(self):
        res = run("print('first')\nprint('second'\n")
        self.assertEqual(res.out, [])


class Gates(unittest.TestCase):
    def code(self, src):
        return run(src).error.code

    def test_codes(self):
        # ? not there
        self.assertEqual(self.code("d = {}\nd['k']"), "?")
        self.assertEqual(self.code("[1][5]"), "?")
        self.assertEqual(self.code("print(zz)"), "?")
        self.assertEqual(self.code("def f():\n    print(y)\n    y = 1\nf()"), "?")  # UnboundLocalError
        self.assertEqual(self.code("import nosuchmodule_xyz"), "?")
        # ! not allowed
        self.assertEqual(self.code("print(5 / 0)"), "!")
        self.assertEqual(self.code("int('3.5')"), "!")
        self.assertEqual(self.code("'abc'.append(1)"), "!")
        self.assertEqual(self.code("len(5)"), "!")

    def test_output_before_error_is_kept(self):
        res = run("print('a')\nprint(1 + 'b')\nprint('never')")
        self.assertEqual(out(res), ["a"])
        self.assertEqual((res.error.code, res.error.line), ("!", 2))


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

    def test_input_loop_is_proven(self):
        res = run("x = input()\nwhile x:\n    pass\n", inputs=["go"], step_limit=200)
        self.assertEqual(res.error.code, "∞")
        self.assertTrue(res.error.proven)

    def test_loop_that_takes_input_is_not_stuck(self):
        res = run("while input() != 'q':\n    pass\nprint('done')\n", inputs=["a", "a", "q"])
        self.assertIsNone(res.error)
        self.assertEqual(res.inputs_used, 3)

    def test_hidden_state_falls_back_to_step_limit(self):
        res = run("it = iter([1, 1])\nx = 1\nwhile x:\n    pass\n", step_limit=200)
        self.assertEqual(res.error.code, "∞")
        self.assertFalse(res.error.proven)

    def test_recursion(self):
        res = run("def f(n):\n    return f(n + 1)\nf(0)\n")
        self.assertEqual((res.error.code, res.error.line), ("∞", 2))


class RamNotation(unittest.TestCase):
    def test_values_written_as_python_shows_them(self):
        res = run("a = 5\nb = 5.0\nc = '5'\nd = True\ne = None\nf = 6 / 2\n")
        self.assertEqual([ram(res, n)[-1] for n in "abcdef"], ["5", "5.0", "'5'", "True", "None", "3.0"])

    def test_function_row(self):
        res = run("x = 1\n\ndef f():\n    return 2\n")
        self.assertEqual(ram(res, "f"), ["def L3"])

    def test_dict_with_colon_in_text(self):
        res = run("d = {'a:b': 1}\n")
        self.assertEqual(ram(res, "d"), ["{'a:b': 1}"])

    def test_mutator_returns_none(self):
        res = run("L = [3, 1]\nx = L.sort()\n")
        self.assertEqual(ram(res, "x"), ["None"])
        self.assertEqual(ram(res, "L"), ["[3, 1]", "[1, 3]"])

    def test_returned_list_is_not_an_alias(self):
        res = run("def mk():\n    out = [1]\n    return out\nr = mk()\nr.append(2)\n")
        self.assertEqual(ram(res, "r"), ["[1]", "[1, 2]"])

    def test_print_forms(self):
        res = run("print('hi', 5, 7.0, True, None, ['a', 1])\nprint('a', end='')\nprint('b')\nprint()\n")
        self.assertEqual(out(res), ["hi 5 7.0 True None ['a', 1]", "ab", ""])

    def test_input_answers(self):
        res = run("n = input('n? ')\nprint(int(n) * 2)\n", inputs=["21", "unused"])
        self.assertEqual(out(res), ["n? 21", "42"])
        self.assertEqual((res.inputs, res.inputs_used), (["21", "unused"], 1))

    def test_running_out_of_input_is_not_there(self):
        res = run("a = input()\nb = input()\n", inputs=["1"])
        self.assertEqual((res.error.code, res.error.line), ("?", 2))


class Prep(unittest.TestCase):
    """The parts paperpy fills in before you run anything."""

    def test_scores(self):
        p = paperpy.prep(os.path.join(ROOT, "examples", "01_scores.py"), inputs=["6"])
        self.assertIsNone(p.error)
        self.assertEqual(p.names, [("avg", "def L1"), ("scores", None), ("extra", None), ("label", None)])
        self.assertEqual(p.frames, [("avg", ["nums", "total", "n"])])
        self.assertEqual(p.waits, {2, 3, 4, 5})
        self.assertEqual(p.heads, {1: "def", 3: "laps"})
        self.assertEqual(p.hints, {3: "?", 4: "?!", 5: "?!", 8: "?", 9: "?!", 10: "?!", 11: "?!", 12: "?"})
        self.assertEqual((p.inputs, p.reads_input), (["6"], 1))

    def test_lines_that_cannot_fail_get_no_hint(self):
        p = paperpy.prep("<t>", "x = 5\nprint('hi')\nL = [1, 2]\n")
        self.assertEqual(p.hints, {})

    def test_input_line_might_run_out(self):
        p = paperpy.prep("<t>", "name = input('name? ')\nn = int(input())\n")
        self.assertEqual(p.hints, {1: "?", 2: "?!"})

    def test_hint_kinds(self):
        p = paperpy.prep("<t>", "a = b\nc = 1 + 2\nd = e[0]\nf = int('7')\nif g < 3:\n    pass\n")
        self.assertEqual(p.hints, {1: "?", 2: "!", 3: "?", 4: "!", 5: "?!"})

    def test_names_in_order_with_fixed_values(self):
        p = paperpy.prep("<t>", "import math\nfor i in range(3):\n    total = i\n"
                         "def f(a, *rest):\n    global g\n    g = 1\n    loc = a\n")
        self.assertEqual(p.names, [("math", "module math"), ("i", None), ("total", None), ("f", "def L4")])
        self.assertEqual(p.frames, [("f", ["a", "rest", "loc"])])

    def test_syntax_error(self):
        p = paperpy.prep(os.path.join(ROOT, "examples", "04_colon.py"))
        self.assertEqual((p.error.code, p.error.line), ("S", 2))


class Sheets(unittest.TestCase):
    def test_every_example_renders(self):
        for name in sorted(os.listdir(os.path.join(ROOT, "examples"))):
            path = os.path.join(ROOT, "examples", name)
            p, res = paperpy.prep(path), paperpy.run(path)
            for page in (sheets.worksheet(p), sheets.worksheet(p, res)):
                self.assertIn("class='page sheet'", page, name)

    def test_input_row(self):
        path = os.path.join(ROOT, "examples", "01_scores.py")
        p = paperpy.prep(path, inputs=["6", "7"])
        page = sheets.worksheet(p, paperpy.run(path, inputs=["6", "7"]))
        self.assertIn("class='used' style='grid-column:span 1'><i>1</i>", page)
        self.assertIn("<div style='grid-column:span 1'><i>2</i>", page)   # 7 was never taken

    def test_kit_has_rules_page(self):
        page = sheets.document([sheets.rules(), sheets.worksheet()])
        self.assertEqual(page.count("class='page "), 2)
        self.assertIn("Rules", page)

    def test_blank_sheet(self):
        page = sheets.document([sheets.worksheet()])
        self.assertEqual(page.count("class='page "), 1)

    def test_cli_prep_writes_sheet(self):
        import contextlib
        import io
        import tempfile
        with tempfile.TemporaryDirectory() as tmp:
            target = os.path.join(tmp, "s.html")
            with contextlib.redirect_stdout(io.StringIO()):
                code = paperpy.main([os.path.join(ROOT, "examples", "02_countdown.py"), "--prep", target])
            self.assertEqual(code, 0)
            with open(target, encoding="utf-8") as fh:
                self.assertIn("while n &gt; 0:", fh.read())


if __name__ == "__main__":
    unittest.main()
