"""Usage: python rewrite.py input.txt [output.txt]   (one paragraph per line; blank lines kept)"""
import re, sys
from pathlib import Path
from transformers import AutoTokenizer, AutoModelForSeq2SeqLM

here = Path(__file__).parent
tok = AutoTokenizer.from_pretrained(here / "model")
model = AutoModelForSeq2SeqLM.from_pretrained(here / "model").eval()

def rewrite_sentence(s):
    x = tok("Rewrite in my voice: " + s, return_tensors="pt", truncation=True, max_length=256)
    out = model.generate(**x, max_new_tokens=160, num_beams=4, no_repeat_ngram_size=4)
    return tok.decode(out[0], skip_special_tokens=True)

def rewrite(text):
    # sentence by sentence: the model was mostly trained on sentences
    return " ".join(rewrite_sentence(s) for s in re.split(r"(?<=[.!?])\s+", text.strip()) if s)

if __name__ == "__main__":
    lines = Path(sys.argv[1]).read_text().splitlines()
    res = "\n".join(rewrite(l) if l.strip() else "" for l in lines)
    if len(sys.argv) > 2: Path(sys.argv[2]).write_text(res + "\n")
    else: print(res)
