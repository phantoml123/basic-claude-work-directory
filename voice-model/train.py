"""Fine-tune a small seq2seq model (flan-t5) to turn neutral text into the user's voice.
Data: data/pairs.json = list of essays, each a list of [neutral, user_version] sentence pairs.
Usage: python train.py [base_model] [epochs]   -> saves to ./model
"""
import json, random, sys
from pathlib import Path
import torch
from transformers import AutoTokenizer, AutoModelForSeq2SeqLM

BASE = sys.argv[1] if len(sys.argv) > 1 else "google/flan-t5-small"
EPOCHS = int(sys.argv[2]) if len(sys.argv) > 2 else 40
PREFIX = "Rewrite in my voice: "
here = Path(__file__).parent

essays = json.loads((here / "data/pairs.json").read_text())
examples = []
for ps in essays:
    for n, u in ps:                       # sentence-level pairs
        examples.append((n, u))
    if len(ps) > 1:                       # plus whole-paragraph pair
        examples.append((" ".join(n for n, _ in ps), " ".join(u for _, u in ps)))
print(f"{len(examples)} training pairs")

torch.manual_seed(0); random.seed(0)
tok = AutoTokenizer.from_pretrained(BASE)
model = AutoModelForSeq2SeqLM.from_pretrained(BASE)
opt = torch.optim.AdamW(model.parameters(), lr=3e-4)
model.train()
for ep in range(EPOCHS):
    random.shuffle(examples); total = 0
    for i in range(0, len(examples), 4):
        b = examples[i:i+4]
        x = tok([PREFIX + n for n, _ in b], return_tensors="pt", padding=True, truncation=True, max_length=256)
        y = tok([u for _, u in b], return_tensors="pt", padding=True, truncation=True, max_length=256).input_ids
        y[y == tok.pad_token_id] = -100
        loss = model(**x, labels=y).loss
        loss.backward(); opt.step(); opt.zero_grad(); total += loss.item()
    if ep % 5 == 0 or ep == EPOCHS - 1:
        print(f"epoch {ep+1}/{EPOCHS} loss {total/ -(-len(examples)//4):.3f}", flush=True)
model.save_pretrained(here / "model"); tok.save_pretrained(here / "model")
