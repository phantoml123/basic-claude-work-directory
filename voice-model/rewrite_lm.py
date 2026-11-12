"""Usage: python rewrite_lm.py [--strength S] input.txt [output.txt]   (one passage per line)
Uses the LoRA adapter in $VOICE_MODEL (default ./model_lm). Decoding is deterministic.
--strength S scales the adapter (default 1.0). Measured on held-out text: 1.0 keeps names/numbers and stays fluent;
>=1.5 breaks the model (invented names, garbage), so do not raise it much."""
import os, re, sys
from pathlib import Path
import torch
from transformers import AutoTokenizer
from peft import AutoPeftModelForCausalLM

args = sys.argv[1:]
STRENGTH = 1.0
if "--strength" in args:
    i = args.index("--strength"); STRENGTH = float(args[i + 1]); del args[i:i + 2]
here = Path(__file__).parent
mdir = Path(os.environ.get("VOICE_MODEL", here / "model_lm"))
tok = AutoTokenizer.from_pretrained(mdir)
model = AutoPeftModelForCausalLM.from_pretrained(mdir).eval()
for m in model.modules():
    if hasattr(m, "scaling") and isinstance(m.scaling, dict):
        m.scaling["default"] *= STRENGTH

def rewrite_sentence(s):
    x = tok(f"Neutral: {s}\nMine:", return_tensors="pt")
    with torch.no_grad():
        o = model.generate(**x, max_new_tokens=140, do_sample=False, repetition_penalty=1.1, eos_token_id=tok.eos_token_id)
    return tok.decode(o[0][x["input_ids"].shape[1]:], skip_special_tokens=True).strip().split("\nNeutral:")[0]

def rewrite(text):
    return " ".join(rewrite_sentence(s) for s in re.split(r"(?<=[.!?])\s+", text.strip()) if s)

if __name__ == "__main__":
    lines = Path(args[0]).read_text().splitlines()
    res = "\n".join(rewrite(l) if l.strip() else "" for l in lines)
    Path(args[1]).write_text(res + "\n") if len(args) > 1 else print(res)
