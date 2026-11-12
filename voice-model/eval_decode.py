"""Measure style-strength vs fidelity. Usage: python eval_decode.py input.txt scale [scale ...]"""
import re, sys, torch
from transformers import AutoTokenizer
from peft import AutoPeftModelForCausalLM
import os; MD = os.environ.get("VOICE_MODEL", "model_lm"); tok = AutoTokenizer.from_pretrained(MD)
model = AutoPeftModelForCausalLM.from_pretrained(MD).eval()
base = {}
for n, m in model.named_modules():
    if hasattr(m, "scaling") and isinstance(m.scaling, dict): base[n] = m.scaling["default"]
def set_scale(f):
    for n, m in model.named_modules():
        if n in base: m.scaling["default"] = base[n] * f
def gen(s):
    x = tok(f"Neutral: {s}\nMine:", return_tensors="pt")
    with torch.no_grad():
        o = model.generate(**x, max_new_tokens=140, do_sample=False, repetition_penalty=1.1, eos_token_id=tok.eos_token_id)
    return tok.decode(o[0][x["input_ids"].shape[1]:], skip_special_tokens=True).strip().split("\nNeutral:")[0]
W = lambda s: re.findall(r"[A-Za-z']+", s.lower())
def names(s): return {w.lower() for i, w in enumerate(re.findall(r"[A-Za-z]+", s)) if i and w[0].isupper()}
def nums(s): return set(re.findall(r"\d+", s))
sents = [s for l in open(sys.argv[1]) for s in re.split(r"(?<=[.!?])\s+", l.strip()) if s]
for f in map(float, sys.argv[2:]):
    set_scale(f); outs = [gen(s) for s in sents]
    keep = tot = 0; jac = []; bad = 0
    for s, o in zip(sents, outs):
        for e in names(s) | nums(s):
            tot += 1; keep += e in {w.lower() for w in re.findall(r"[A-Za-z]+|\d+", o)}
        a, b = {w for w in W(s) if len(w) > 3}, {w for w in W(o) if len(w) > 3}
        jac.append(len(a & b) / max(1, len(a | b)))
        bad += (len(nums(o) - nums(s)) > 0)
    print(f"\n##### scale x{f}: entities kept {keep}/{tot}, invented numbers in {bad} sentences, mean word overlap with input {sum(jac)/len(jac):.2f}", flush=True)
    for o in outs: print(" -", o, flush=True)
