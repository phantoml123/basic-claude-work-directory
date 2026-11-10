# ScrollRevise

An Android app that slips small bits of revision into your YouTube Shorts scrolling.

Switch **Revision mode** on and keep scrolling as normal. Every 5 or so Shorts (a bit random, and you can change it) the screen turns black and shows you one of two things:

- **Quick fact.** A short piece of info. Read it, tap **Got it**, and you're back in Shorts.
- **Question.** You have to answer it before you can go back. Multiple-choice questions are marked straight away. Typed answers are marked too, and small slips in spelling, capitals, "the/a" and number formats don't count against you. You get the right answer and an explanation either way.

Each fact comes with a looping animated diagram, and **its questions come straight after it**, before any other topic. If you come back to a half-finished topic much later, you see the fact again first. Get a question wrong and the fact it was about is shown as a reminder straight away. The next card is that fact again (the full card, with its diagram), and the question comes back a few minutes after that. This happens every time you get it wrong. Ones you get right come back less and less often (after 10 minutes, then 1 hour, 8 hours, 1 day, 3 days, 7 days). So over time it builds up what you know instead of repeating random facts.

The content in the app right now is **placeholder**: two small sample packs (Biology – Cells, Chemistry – Atoms). You can replace them with your own revision without touching any code. See [Making your own revision packs](#making-your-own-revision-packs).

| Home screen | Quick fact | Question (wrong answer) | Typed answer |
|---|---|---|---|
| <img src="docs/1-home.png" width="200"> | <img src="docs/2-info.png" width="200"> | <img src="docs/4-question-wrong.png" width="200"> | <img src="docs/5-typed-correct.png" width="200"> |

One of the diagrams (all 17 are in `app/src/main/assets/packs/images/`):

<img src="app/src/main/assets/packs/images/osmosis.gif" width="420">

---

## Installing it

You need the APK file (`ScrollRevise.apk` / `app-release.apk`). You can get it in any of these ways:

1. **From the Claude chat** where this app was made: download the APK it sent you.
2. **From GitHub Actions**: in this repo, go to **Actions → Build ScrollRevise APK**, open the latest run and download the **ScrollRevise-apk** artifact. It's a zip with the APK inside.
3. **Build it yourself.** See [Building from source](#building-from-source).

Open the APK on your phone. Android will ask you to allow installing apps from that source (your browser or file manager), so allow it.

> Every build is signed with the same key (`app/sideload.keystore`), so a newer APK installs over the old one and **keeps your progress**.

## One-time setup

1. Open **ScrollRevise**.
2. Tap **Open Accessibility settings**. Find **ScrollRevise** (it may be under *Downloaded apps* or *Installed apps*) and switch it on.
   - **If the switch is greyed out or you see "Restricted setting":** Android does this for apps installed from an APK. Tap the switch once anyway and tap **OK** on the message. The **⋮** menu in App info only appears *after* you've seen that message. Then go back to ScrollRevise and tap **Open App info**. Tap **⋮** in the top right, then **Allow restricted settings**, and confirm with your PIN/fingerprint. Then try step 2 again.
3. Back in ScrollRevise, turn on **Revision mode**.
4. Optional: add the **Revision mode** tile to your Quick Settings (pull down the notification shade, tap the pencil/edit button, drag the tile in). Then you can flip it on and off without opening the app.

Tap **Try a card** to see what a card looks like.

## Using it

- **Revision mode on:** cards appear while you watch Shorts in the YouTube app. When a card appears, the video pauses. When you close the card, you're back on the same Short.
- **How often:** "A card about every **N** videos", with a randomness of **± R**. With the default 5 ± 2, a card comes after anywhere from 3 to 7 Shorts.
- **Subjects:** tick the packs you want cards from.
- **Back button on a question:** it won't let you leave until you answer. **I don't know — show me** counts as a wrong answer and shows you the answer. If you press Home instead, the same question is waiting for you next time.
- **Your progress:** answered, accuracy, streak, and how many Shorts it has counted.

## Making your own revision packs

A pack is a small JSON text file. Make one, save it on your phone (e.g. in Downloads), then in the app tap **Import pack** and pick it.

- The first time you import a pack, the sample packs get switched off. Tick them again if you want them back.
- If you import a pack with the same `id` again, it **replaces** the old one and keeps your progress. So you can keep adding cards to the same file over time.
- **With pictures or GIFs:** put the `.json` file and the images in a folder, zip it (on Samsung: My Files → long-press the folder → Compress), and import the `.zip`. In the JSON, point at an image with `"image": "images/osmosis.gif"` (the path inside the zip, next to the `.json`). GIF, PNG, JPG and WebP all work; GIFs animate.

### Format

```json
{
  "id": "history-cold-war",
  "name": "History – Cold War",
  "description": "Optional one-liner shown in the app",
  "cards": [
    {
      "type": "info",
      "title": "The Truman Doctrine (1947)",
      "text": "The USA promised to support any country resisting communism. This is the policy of containment."
    },
    {
      "type": "question",
      "question": "What was the US policy of stopping the spread of communism called?",
      "answer": "containment",
      "explanation": "Containment, first set out in the Truman Doctrine."
    },
    {
      "type": "question",
      "question": "In which year was the Berlin Wall built?",
      "choices": ["1949", "1953", "1961", "1989"],
      "answer": "1961"
    },
    {
      "type": "question",
      "question": "True or false: the Marshall Plan gave economic aid to Western Europe.",
      "choices": ["True", "False"],
      "answer": "True"
    }
  ]
}
```

**Pack fields**

| Field | Needed? | What it is |
|---|---|---|
| `name` | yes | Name shown in the app |
| `id` | recommended | Short unique name (letters/numbers/dashes). It's how re-imports replace the old version. |
| `description` | no | One-liner under the name |
| `cards` | yes | The cards, **in the order you want them introduced** |

**Info card:** `"type": "info"`, `text` (needed), `title` (optional), `image` (optional, see above).

**Question card:** `"type": "question"`, `question`, then either:

- **Multiple choice:** `choices` (2 or more). `answer` is either the exact text of the right choice, or its position counting from 0 (`0` = first). Choices are shuffled when shown, except for 2-option questions like True/False.
- **Typed answer:** leave out `choices`. `answer` is the correct answer (or a list of them). Add more accepted answers with `also_accept: ["...", "..."]`.

Optional on any question:

- `explanation`: shown after answering.
- `strict: true`: turns off spelling tolerance. Use it when a near-miss is a different word, e.g. *neutron* vs *neuron*.
- `about`: the `id` of the info card this question tests. You normally don't need it: a question is about the nearest info card **before** it. The app never asks a question before showing its info card. If you get the question wrong, it shows that card again before asking again.
- `image`: a picture or GIF shown above the question.

Optional on any card: `id`. If you leave it out, one is made from the card's text. Then editing the text resets that card's progress, but moving cards around doesn't.

**How typed answers are marked**

- Capitals, punctuation, extra spaces, accents and a leading "the/a/an" are ignored.
- Numbers are compared by value: `12.0` = `12`, `1,000` = `1000`, `37 degrees` matches `37 °C`.
- 1 spelling slip is allowed in answers of 5+ letters, and 2 in answers of 10+ letters (unless `strict`). Numbers never get spelling tolerance.

**Tips**

- Keep each card small: one fact, one question. You're reading it between Shorts.
- Put a fact right before the questions about it. They're asked straight after the fact, so 1–3 questions per fact works well.
- Typed answers work best when the answer is 1–3 words or a number.

### Let an AI write a pack from your notes

Paste your notes into Claude (or another AI) with something like:

> Turn these revision notes into a ScrollRevise pack. Output only JSON in this format: `{"id": "...", "name": "...", "cards": [...]}`. Cards are either `{"type":"info","title":"...","text":"..."}` (1–3 sentences) or `{"type":"question","question":"...","answer":"...","explanation":"..."}`, where `answer` is 1–3 words or a number. Multiple-choice questions use `"choices": [...]`, and `answer` is the exact text of the right choice. Put each fact just before the questions about it. Add `"strict": true` where a near-miss spelling would be a different word. Notes: …

Save the reply as a `.json` file and import it. If the format is wrong, the app tells you which card and what's wrong.

## Troubleshooting

**Shorts aren't being counted** (the "Shorts counted this session" number doesn't go up)

- Revision mode has to be on: the counter ignores YouTube completely while it's off.
- In the **Detection** section, check it says *Shorts counter is running*, and that *Heard from YouTube* goes up after you scroll in YouTube. If not, redo the one-time setup. Some phones switch accessibility services off after an update or to save battery. Setting ScrollRevise's battery usage to *Unrestricted* helps.
- Turn on **Count any swipe in YouTube** (lenient mode). It counts any big up/down swipe in the YouTube app, not only ones it can confirm are Shorts. Leave it off if normal mode works, since lenient mode can also count scrolling in YouTube's home feed.
- Scrolling comments, the description or any other pop-up panel never counts, in either mode.
- Turn on **Pop-up when a Short is counted** to see each count happen while you scroll.
- Still stuck? Open **Detection log**, tap **Copy** and send it to whoever is helping you. It lists each swipe the counter saw and why it did or didn't count it. It only contains layout names and numbers, never text from YouTube.

**Cards are counted but don't pop up**

- Make sure at least one subject is ticked.
- Xiaomi / Redmi / POCO (MIUI/HyperOS): go to App info → Other permissions and allow **Display pop-up windows while running in the background**. Some other brands have a similar setting.

**Play Protect blocks the install or the accessibility permission**

- In some countries Google Play Protect blocks APKs that ask for accessibility access. If it does, you can tap through the warning ("More details → Install anyway") or turn Play Protect scanning off while you install.

## Privacy

ScrollRevise only listens to the YouTube app (`com.google.android.youtube`, plus ReVanced builds). It only looks at scroll events and layout IDs, never at text, video titles or anything you type. It has no internet permission. Everything, including your progress, stays on your phone.

## How it works (for the curious)

- `ShortsWatcherService` is an accessibility service. When YouTube's full-screen Shorts pager scrolls, `SwipeCounter` works out whether you actually landed on a new video (using item positions, or scroll distance as a fallback). A half-swipe that snaps back doesn't count.
- After the randomised number of videos, it opens `RevisionCardActivity`. That's a black full-screen activity in its own task, which pauses YouTube. Finishing it returns you to the Short.
- `Scheduler` picks the card. First comes any question you dodged. After that it mixes due reviews with the next new card from your ticked packs. Once everything has been seen, it keeps practising whatever is closest to due, plus the occasional fact as a refresher. Spacing uses Leitner boxes (`Leitner`).
- `AnswerMarker` marks typed answers. Packs are parsed by `PackParser`.

```
app/src/main/
  assets/packs/                      sample packs (placeholder content)
  java/com/scrollrevise/app/
    ShortsWatcherService.kt          watches YouTube for Shorts swipes
    RevisionCardActivity.kt          the black card screen
    MainActivity.kt                  home/settings screen
    RevisionTileService.kt           Quick Settings tile
    AppGraph.kt                      wiring + "time for a card?" logic
    detect/SwipeCounter.kt           swipe → new video logic
    data/                            packs, parser, marking, spaced repetition, storage
    ui/                              Compose screens and theme
app/src/test/                        unit tests
tools/make_diagrams.py               draws the sample packs' animated diagrams
```

The diagrams are drawn by `tools/make_diagrams.py` (Python + Pillow): `python3 tools/make_diagrams.py` redraws all of them, `python3 tools/make_diagrams.py osmosis` just one.

## Building from source

Needs JDK 17+ and the Android SDK (Android Studio includes both).

```bash
cd scroll-revise
./gradlew testDebugUnitTest assembleRelease
# APK: app/build/outputs/apk/release/app-release.apk
```

Or open the `scroll-revise` folder in Android Studio and press Run with your phone plugged in (USB debugging on).

Min Android version: 8.0 (API 26).
