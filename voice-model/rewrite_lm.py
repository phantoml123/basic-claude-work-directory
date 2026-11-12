"""Usage: python rewrite_lm.py input.txt [output.txt]  (one passage per line). Uses model_lm/ from train_lm.py"""
import re, sys
from pathlib import Path
import torch
from transformers import AutoTokenizer, AutoModelForCausalLM
from peft import AutoPeftModelForCausalLM

here = Path(__file__).parent
tok = AutoTokenizer.from_pretrained(here / "model_lm")
model = AutoPeftModelForCausalLM.from_pretrained(here / "model_lm").eval()

def rewrite_sentence(s):
    x = tok(f"Neutral: {s}\nMine:", return_tensors="pt")
    with torch.no_grad():
        o = model.generate(**x, max_new_tokens=120, do_sample=False, repetition_penalty=1.1, eos_token_id=tok.eos_token_id)
    return tok.decode(o[0][x["input_ids"].shape[1]:], skip_special_tokens=True).strip().split("\nNeutral:")[0]

def rewrite(text):
    return " ".join(rewrite_sentence(s) for s in re.split(r"(?<=[.!?])\s+", text.strip()) if s)

if __name__ == "__main__":
    lines = Path(sys.argv[1]).read_text().splitlines()
    res = "\n".join(rewrite(l) if l.strip() else "" for l in lines)
    Path(sys.argv[2]).write_text(res + "\n") if len(sys.argv) > 2 else print(res)
