# Voice model
Small seq2seq model (flan-t5) fine-tuned on `data/pairs.json` (neutral sentence -> my wording).

- Add more writing: append an essay (list of `[neutral, mine]` pairs) to `data/pairs.json`.
- Use it: edit `input.txt` on GitHub; the *voice-rewrite* Action trains the model and writes `output.txt`.
- Locally: `pip install -r requirements.txt && python train.py && python rewrite.py input.txt`.

Current model: `model_lm/` (SmolLM2-360M + LoRA, `train_lm.py`/`rewrite_lm.py`). It captures the voice well but needs punctuation cleanup. See `AGENTS.md` for how other Claude sessions use it. The older T5 scripts (`train.py`/`rewrite.py`) just copy their input and are kept for reference.
