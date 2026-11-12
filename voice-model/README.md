# Voice model
Small seq2seq model (flan-t5) fine-tuned on `data/pairs.json` (neutral sentence -> my wording).

- Add more writing: append an essay (list of `[neutral, mine]` pairs) to `data/pairs.json`.
- Use it: edit `input.txt` on GitHub; the *voice-rewrite* Action trains the model and writes `output.txt`.
- Locally: `pip install -r requirements.txt && python train.py && python rewrite.py input.txt`.

Status: with ~7 essays it mostly copies its input and picks up only a few habits. More data is the fix.
