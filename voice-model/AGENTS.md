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
Or from Python: `from rewrite_lm import rewrite; rewrite("Plain text.")` (run from this folder). Takes ~1-3 s per sentence on CPU.

## Then YOU clean it up (the model does not do this well)
Treat the model output as the draft of the owner's wording and fix only mechanics:
- Fix punctuation: comma splices that read as errors (keep the owner's mild habit of long, comma-linked sentences where it sounds natural), missing apostrophes (`earths` -> `earth's`, `peoples homes` -> `people's homes`), stray spaces, doubled words.
- Fix grammar slips and clumsy phrasing ("live nearby of" -> "live near"), and anything that changed the meaning of the input. Check every fact/number against the original.
- Do NOT replace the owner's word choices or rewrite it into your own voice. Keep the model's phrasing, connectors ("this means that", "however"), and casual feel wherever it is correct and clear.
- Lowercase proper nouns like "mariana trench" and "cpu" are the owner's style; leave them when consistent.
- Feed text in sentence by sentence (the script already splits sentences); very long single inputs degrade.

## Retrain / add data
Append essays as `[[neutral_sentence, owner_sentence], ...]` lists to `data/pairs.json`, then
`python train_lm.py HuggingFaceTB/SmolLM2-360M-Instruct 6 0` and commit `model_lm/`. More data helps most.
The GitHub Action `voice-rewrite` rewrites `input.txt` -> `output.txt` on push.
