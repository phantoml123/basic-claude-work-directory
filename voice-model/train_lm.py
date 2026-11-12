"""LoRA fine-tune a small decoder LM: 'Neutral: ...\nMine:' -> user's wording.
Usage: python train_lm.py [base_model] [epochs] [holdout_essays] [out_dir]   -> ./model_lm (LoRA adapter)"""
import json, os, random, sys
from pathlib import Path
import torch
from transformers import AutoTokenizer, AutoModelForCausalLM
from peft import LoraConfig, get_peft_model

BASE = sys.argv[1] if len(sys.argv) > 1 else "HuggingFaceTB/SmolLM2-360M-Instruct"
EPOCHS = int(sys.argv[2]) if len(sys.argv) > 2 else 4
HOLD = int(sys.argv[3]) if len(sys.argv) > 3 else 0
here = Path(__file__).parent
fmt = lambda n: f"Neutral: {n}\nMine:"

def build(essays):
    ex = []
    for ps in essays:
        ex += [tuple(p) for p in ps]
        if len(ps) > 1: ex.append((" ".join(n for n, _ in ps), " ".join(u for _, u in ps)))
    return ex

essays = json.loads((here / "data/pairs.json").read_text())
alt = here / "data/pairs_alt.json"   # second, shorter neutral phrasing of every sentence (data augmentation)
if alt.exists() and os.environ.get("USE_ALT", "0") == "1":   # opt-in: USE_ALT=1
    essays = essays + json.loads(alt.read_text())
train_ex = build(essays[:len(essays) - HOLD] if HOLD else essays)
held = [tuple(p) for e in essays[len(essays) - HOLD:] for p in e] if HOLD else []
print(len(train_ex), "train pairs,", len(held), "held-out", flush=True)

torch.manual_seed(0); random.seed(0)
tok = AutoTokenizer.from_pretrained(BASE)
model = get_peft_model(AutoModelForCausalLM.from_pretrained(BASE, torch_dtype=torch.float32),
    LoraConfig(r=16, lora_alpha=32, lora_dropout=0.05, target_modules="all-linear", task_type="CAUSAL_LM"))
opt = torch.optim.AdamW([p for p in model.parameters() if p.requires_grad], lr=2e-4)

def enc(n, u):
    a = tok(fmt(n))["input_ids"]; b = tok(" " + u)["input_ids"] + [tok.eos_token_id]
    return torch.tensor([a + b]), torch.tensor([[-100] * len(a) + b])

model.train(); step = 0
for ep in range(EPOCHS):
    random.shuffle(train_ex); tot = 0
    for n, u in train_ex:
        ids, lab = enc(n, u)
        loss = model(input_ids=ids, labels=lab).loss / 4
        loss.backward(); tot += loss.item() * 4; step += 1
        if step % 4 == 0: opt.step(); opt.zero_grad()
    print(f"epoch {ep+1}/{EPOCHS} loss {tot/len(train_ex):.3f}", flush=True)
OUT = here / (sys.argv[4] if len(sys.argv) > 4 else "model_lm"); model.save_pretrained(OUT); tok.save_pretrained(OUT)

model.eval()
def gen(n):
    x = tok(fmt(n), return_tensors="pt")
    with torch.no_grad():
        o = model.generate(**x, max_new_tokens=120, do_sample=False, repetition_penalty=1.1, eos_token_id=tok.eos_token_id)
    return tok.decode(o[0][x["input_ids"].shape[1]:], skip_special_tokens=True).strip().split("\nNeutral:")[0]
print("\n=== HELD-OUT ===")
for n, u in held: print("N:", n, "\nGEN:", gen(n), "\nREAL:", u, "\n")
print("=== UNSEEN ===")
for l in open("/tmp/test.txt"): print("N:", l.strip(), "\nGEN:", gen(l.strip()), "\n")
