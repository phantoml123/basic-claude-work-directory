"""Usage: python rewrite_lm.py [--bold] input.txt [output.txt]  (one passage per line). Uses model_lm/ from train_lm.py
--bold: sample with temperature and penalise copying the input, so wording changes much more (less faithful, needs more cleanup)."""
import re, sys
from pathlib import Path
import torch
from transformers import AutoTokenizer, AutoModelForCausalLM
from peft import AutoPeftModelForCausalLM

here = Path(__file__).parent
tok = AutoTokenizer.from_pretrained(here / "model_lm")
model = AutoPeftModelForCausalLM.from_pretrained(here / "model_lm").eval()

BOLD = "--bold" in sys.argv
sys.argv = [a for a in sys.argv if a != "--bold"]

def rewrite_sentence(s):
    x = tok(f"Neutral: {s}\nMine:", return_tensors="pt")
    with torch.no_grad():
        kw = dict(do_sample=True, temperature=1.0, top_p=0.92, repetition_penalty=1.3) if BOLD else dict(do_sample=False, repetition_penalty=1.1)
        o = model.generate(**x, max_new_tokens=140, eos_token_id=tok.eos_token_id, **kw)
    return tok.decode(o[0][x["input_ids"].shape[1]:], skip_special_tokens=True).strip().split("\nNeutral:")[0]

def rewrite(text):
    return " ".join(rewrite_sentence(s) for s in re.split(r"(?<=[.!?])\s+", text.strip()) if s)

if __name__ == "__main__":
    lines = Path(sys.argv[1]).read_text().splitlines()
    res = "\n".join(rewrite(l) if l.strip() else "" for l in lines)
    Path(sys.argv[2]).write_text(res + "\n") if len(sys.argv) > 2 else print(res)
