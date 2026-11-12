# Using the voice model (for Claude sessions)

This repo contains a small LoRA-tuned model (`model_lm/`, on top of `HuggingFaceTB/SmolLM2-360M-Instruct`)
trained on the owner's writing. It rewrites plain text so the *wording* sounds like the owner.
It was trained on ~14 short essays, so it gets the voice mostly right but leaves rough punctuation.

## Run it
```bash
git clone https://github.com/phantoml123/basic-claude-work-directory && cd basic-claude-work-directory/voice-model
pip install -r requirements.txt            # CPU torch is fine; base model downloads from Hugging Face on first run
printf 'Your plain text here. One passage per line.\n' > /tmp/in.txt
python rewrite_lm.py /tmp/in.txt           # prints the rewrite (add a 2nd arg to write a file)
```
Or from Python: `from rewrite_lm.py import rewrite` (run from this folder). ~1-3 s per sentence on CPU.
Decoding is deterministic. Do not raise `--strength` above ~1.1: at 1.5 the model invents names and at 2.0 it outputs garbage (measured).
Do not use sampling/temperature to "change it more": that is what produced invented facts and typos.

## Then fix it up AFTER the fact (the owner wants this step done every time)
The model output is the draft in the owner's wording. Make the punctuation and mechanics proper, and keep the wording:
- Punctuation: comma splices, missing commas after openers ("Overall," "However,"), hyphenation ("steam-powered"), apostrophes (`earths` -> `earth's`), stray spaces/quotes, capitalisation, sentence endings.
- Slips: obvious typos and wrong word forms, and anything that changed the meaning or facts of the input. Check every name, number and direction (e.g. "cheaper" must not become "costlier") against the plain input text.
- Do NOT swap the owner's word choices for yours or rewrite in your own voice. Keep connectors ("this means that", "however") and the casual feel wherever it is correct and clear.
- Lowercase proper nouns like "mariana trench" / "cpu" are the owner's style; leave them when consistent.
- Say briefly what you changed beyond punctuation.

## Retrain / add data
Append essays as `[[neutral_sentence, owner_sentence], ...]` lists to `data/pairs.json`, then
`python train_lm.py HuggingFaceTB/SmolLM2-360M-Instruct 6 0` and commit `model_lm/`. More data helps most.
The GitHub Action `voice-rewrite` rewrites `input.txt` -> `output.txt` on push.
