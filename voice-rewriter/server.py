#!/usr/bin/env python3
"""Voice Rewriter: rewrites text in *your* wording, learned from very few examples.

No dependencies. Run:  ANTHROPIC_API_KEY=sk-... python3 server.py
Then open http://localhost:8000

"Training" = (1) a style profile Claude distils from your before/after pairs and
(2) retrieval of your most similar past rewrites as few-shot examples. This needs
~10 pairs instead of the thousands fine-tuning would need.
"""
import json, os, re, threading, urllib.request, urllib.error
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

ROOT = Path(__file__).parent
DATA = ROOT / "data"
DATA.mkdir(exist_ok=True)
MODEL = os.environ.get("VOICE_MODEL", "claude-sonnet-5-5")
API_KEY = os.environ.get("ANTHROPIC_API_KEY", "")
PORT = int(os.environ.get("PORT", "8000"))
LOCK = threading.Lock()

# Passages chosen to expose different parts of your voice: tone, length, formality,
# opinions, instructions, emotion, and humour.
BUILTIN_SAMPLES = [
    "Thank you for reaching out. I wanted to let you know that we have received your request and will respond within two business days.",
    "The meeting has been rescheduled to Thursday at 3 PM. Please confirm your attendance at your earliest convenience.",
    "I believe that remote work offers significant advantages, including increased flexibility and the elimination of long commutes, although it can lead to feelings of isolation.",
    "To reset your password, navigate to the settings page, select the security tab, and click the button labelled 'Reset'. You will receive an email with further instructions.",
    "Unfortunately, we are unable to offer you the position at this time. We were impressed by your background and encourage you to apply again in the future.",
    "The film was visually stunning, but the plot felt disjointed and the characters lacked depth. Overall, it was an underwhelming experience.",
    "Regular exercise has been shown to improve cardiovascular health, enhance mood, and reduce the risk of chronic disease. Even a short daily walk can make a meaningful difference.",
    "I apologize for the inconvenience caused by the delay. We are working diligently to resolve the issue and appreciate your patience.",
    "Our team is thrilled to announce the launch of our new product, which has been designed from the ground up to simplify your daily workflow.",
    "Honestly, I think we should reconsider the timeline. The current schedule doesn't leave enough room for testing, and rushing it will probably cost us more later.",
    "Congratulations on your promotion! It is a well-deserved recognition of your hard work and dedication over the past several years.",
    "If you are planning to travel abroad, ensure that your passport is valid for at least six months beyond your date of departure and check visa requirements in advance.",
]


def jload(name, default):
    p = DATA / name
    try:
        return json.loads(p.read_text())
    except Exception:
        return default


def jsave(name, obj):
    (DATA / name).write_text(json.dumps(obj, indent=2, ensure_ascii=False))


def claude(system, user, max_tokens=1500):
    if not API_KEY:
        raise RuntimeError("ANTHROPIC_API_KEY is not set. Restart the server with it set.")
    body = json.dumps({
        "model": MODEL, "max_tokens": max_tokens, "system": system,
        "messages": [{"role": "user", "content": user}],
    }).encode()
    req = urllib.request.Request(
        "https://api.anthropic.com/v1/messages", data=body,
        headers={"x-api-key": API_KEY, "anthropic-version": "2023-06-01",
                 "content-type": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=120) as r:
            out = json.load(r)
    except urllib.error.HTTPError as e:
        raise RuntimeError(f"Anthropic API error {e.code}: {e.read().decode()[:300]}")
    return "".join(b.get("text", "") for b in out["content"] if b["type"] == "text").strip()


# ---------- core logic ----------
def tokens(s):
    return set(re.findall(r"[a-z']+", s.lower()))


def closest_pairs(text, pairs, k=6):
    """Pick the k past rewrites most similar to `text` (Jaccard word overlap).
    Ties / no overlap fall back to most recent so there are always examples."""
    t = tokens(text)
    def score(p):
        o = tokens(p["original"])
        return len(t & o) / (len(t | o) or 1)
    ranked = sorted(enumerate(pairs), key=lambda ip: (score(ip[1]), ip[0]), reverse=True)
    return [p for _, p in ranked[:k]]


def train(pairs):
    examples = "\n\n".join(
        f"[{i+1}] ORIGINAL:\n{p['original']}\n    USER'S VERSION:\n{p['rewritten']}"
        for i, p in enumerate(pairs))
    system = ("You are a stylometry expert. Study how a person rewrites text and produce a precise, "
              "actionable style guide that another writer could follow to imitate them exactly.")
    user = f"""Here are {len(pairs)} passages and how the user rewrote each in their own words.

{examples}

Write a style guide (max ~350 words) covering, with concrete evidence from the examples:
- Sentence length and structure; how they join or split sentences
- Register/formality, contractions, slang, person (I/we/you)
- Vocabulary: a table of "they replace X -> with Y" and any pet phrases/openers/sign-offs
- Punctuation and formatting habits (commas, dashes, exclamation marks, caps, emoji)
- What they cut (filler, hedging, politeness) and what they add
- How much they preserve of the original meaning vs. restructure
Output only the guide."""
    return claude(system, user, 1200)


def rewrite(text, pairs, profile):
    system = ("You rewrite text so it sounds like it was written by one specific person. "
              "Keep the meaning and facts identical; change only the wording, rhythm and tone to match "
              "the person's style. Output ONLY the rewritten text, with no preface or notes.")
    shots = "\n\n".join(
        f"ORIGINAL:\n{p['original']}\nTHEIR VERSION:\n{p['rewritten']}"
        for p in closest_pairs(text, pairs))
    user = ""
    if profile:
        user += f"STYLE GUIDE:\n{profile}\n\n"
    user += f"EXAMPLES OF THIS PERSON REWRITING TEXT:\n\n{shots}\n\n"
    user += f"Now rewrite this the way they would:\n\nORIGINAL:\n{text}\nTHEIR VERSION:\n"
    return claude(system, user, 2000)


def generate_samples(existing, n=8):
    system = "You write varied practice passages for a writing-style study."
    user = (f"Write {n} new passages, 1-3 sentences each, deliberately varied in topic, tone and formality "
            "(emails, opinions, instructions, announcements, complaints, casual notes, emotional messages). "
            "Make them written in a bland, generic 'default AI' voice so the reader will want to reword them. "
            "Avoid overlap with these:\n" + "\n".join("- " + s[:80] for s in existing[-10:]) +
            "\nOutput a JSON array of strings only.")
    out = claude(system, user, 1500)
    m = re.search(r"\[.*\]", out, re.S)
    return [s for s in json.loads(m.group(0)) if isinstance(s, str)]


# ---------- HTTP ----------
def state():
    pairs = jload("pairs.json", [])
    samples = jload("samples.json", BUILTIN_SAMPLES)
    done = {p["original"] for p in pairs}
    return {
        "has_key": bool(API_KEY), "model": MODEL,
        "pairs": pairs, "profile": jload("profile.json", {}).get("text", ""),
        "trained_on": jload("profile.json", {}).get("n", 0),
        "todo": [s for s in samples if s not in done],
    }


class H(BaseHTTPRequestHandler):
    def log_message(self, *a): pass

    def send(self, code, obj, ctype="application/json"):
        body = obj if isinstance(obj, bytes) else json.dumps(obj).encode()
        self.send_response(code)
        self.send_header("content-type", ctype)
        self.send_header("content-length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        if self.path == "/api/state":
            return self.send(200, state())
        if self.path in ("/", "/index.html"):
            return self.send(200, (ROOT / "index.html").read_bytes(), "text/html; charset=utf-8")
        self.send(404, {"error": "not found"})

    def do_POST(self):
        try:
            n = int(self.headers.get("content-length", 0))
            req = json.loads(self.rfile.read(n) or b"{}")
            with LOCK:
                self.send(200, self.route(self.path, req))
        except Exception as e:
            self.send(400, {"error": str(e)})

    def route(self, path, req):
        if path == "/api/pair":
            o, r = req["original"].strip(), req["rewritten"].strip()
            if not o or not r:
                raise ValueError("Both fields are required.")
            pairs = [p for p in jload("pairs.json", []) if p["original"] != o]
            pairs.append({"original": o, "rewritten": r})
            jsave("pairs.json", pairs)
            return {"ok": True}
        if path == "/api/delete":
            jsave("pairs.json", [p for p in jload("pairs.json", []) if p["original"] != req["original"]])
            return {"ok": True}
        if path == "/api/generate":
            samples = jload("samples.json", BUILTIN_SAMPLES)
            samples += generate_samples(samples)
            jsave("samples.json", samples)
            return {"ok": True}
        if path == "/api/train":
            pairs = jload("pairs.json", [])
            if len(pairs) < 3:
                raise ValueError("Write at least 3 rewrites first (8-12 is the sweet spot).")
            jsave("profile.json", {"text": train(pairs), "n": len(pairs)})
            return {"ok": True}
        if path == "/api/rewrite":
            pairs = jload("pairs.json", [])
            if not pairs:
                raise ValueError("Add some rewrites of your own first.")
            return {"text": rewrite(req["text"], pairs, jload("profile.json", {}).get("text", ""))}
        raise ValueError("unknown endpoint")


if __name__ == "__main__":
    print(f"Voice Rewriter on http://localhost:{PORT}  (model: {MODEL}, key: {'set' if API_KEY else 'MISSING'})")
    ThreadingHTTPServer(("0.0.0.0", PORT), H).serve_forever()
