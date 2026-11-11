# ScrollRevise

An Android app that slips small bits of revision into your YouTube Shorts scrolling.

Switch **Revision mode** on and keep scrolling as normal. Every 5 or so Shorts (a bit random, and you can change it) the screen turns black and shows you one card:

- **Quick fact.** A short piece of info, often with a looping animated diagram. Read it, tap **Got it**, and you're back in Shorts.
- **Question.** You have to answer it before you can go back. There are three kinds:
  - **Multiple choice**, marked straight away.
  - **Typed answer**: a word, a term or a number. Small spelling slips don't count against you. Numbers are compared by value, so units, `3.0×10^8`, `3e8` and fractions all work, and calculation questions allow a little rounding.
  - **Written answer**: "explain" or "describe" questions worth 1–4 marks. You write a sentence or two and it's marked against the mark scheme points (see [How written answers are marked](#how-written-answers-are-marked)).
- **Calculator.** Questions that need one (Physics and Maths calculations) have a **Calculator** button that opens a scientific calculator under the question. Other questions don't have one. That includes Computer Science, because calculators aren't allowed in the H446 exams.

Each question's fact **comes first**. A topic's questions follow its fact straight away, before any other topic. If you come back to a half-finished topic much later, you see the fact again first. Get a question wrong and the fact is shown as a reminder straight away. The next card is that fact again (the full card, with its diagram), and the question comes back a few minutes after that. This happens every time you get it wrong. Ones you get right come back less and less often (after 10 minutes, then 1 hour, 8 hours, 1 day, 3 days, 7 days). So over time it builds up what you know instead of repeating random facts.

| Home screen | Quick fact | Wrong answer | Written answer | Calculator |
|---|---|---|---|---|
| <img src="docs/1-home.png" width="160"> | <img src="docs/2-info.png" width="160"> | <img src="docs/3-question-wrong.png" width="160"> | <img src="docs/4-written.png" width="160"> | <img src="docs/5-calculator.png" width="160"> |

One of the 48 diagrams (they're all in `app/src/main/assets/packs/images/`):

<img src="app/src/main/assets/packs/images/fde_cycle.gif" width="420">

---

## What's in it

Three OCR A Level subjects are built in, written from the current specifications. Each subject is split into topics that follow the specification's own numbering and headings. The cards cover what the specification lists and leave out what it doesn't.

| Subject | Topics | Cards | Facts | Multiple choice | Typed | Written | With calculator |
|---|---|---|---|---|---|---|---|
| Computer Science (H446) | 24 | 455 | 143 | 179 | 51 | 82 | 0 |
| Physics A (H556) | 24 | 531 | 164 | 135 | 159 | 73 | 139 |
| Maths B MEI (H640) | 32 | 372 | 106 | 116 | 120 | 30 | 48 |

<details><summary><b>Computer Science (H446)</b>: the topics</summary>

Component 01 (Computer systems) is sections 1.1–1.5 and component 02 (Algorithms and programming) is sections 2.1–2.3. The programming project (component 03/04) is coursework, not an exam, so it isn't included.

- 1.1.1 Structure and function of the processor (28 cards)
- 1.1.2 Types of processor (10)
- 1.1.3 Input, output and storage (14)
- 1.2.1 Systems software (28)
- 1.2.2 Applications generation (22)
- 1.2.3 Software development (20)
- 1.2.4 Types of programming language (22)
- 1.3.1 Compression, encryption and hashing (15)
- 1.3.2 Databases (28)
- 1.3.3 Networks (25)
- 1.3.4 Web technologies (18)
- 1.4.1 Data types (44)
- 1.4.2 Data structures (24)
- 1.4.3 Boolean algebra (22)
- 1.5.1 Computing related legislation (11)
- 1.5.2 Moral and ethical issues (16)
- 2.1.1 Thinking abstractly (9)
- 2.1.2 Thinking ahead (10)
- 2.1.3 Thinking procedurally (5)
- 2.1.4 Thinking logically (4)
- 2.1.5 Thinking concurrently (4)
- 2.2.1 Programming techniques (20)
- 2.2.2 Computational methods (19)
- 2.3.1 Algorithms (37)

</details>

<details><summary><b>Physics A (H556)</b>: the topics</summary>

Modules 1–6. Module 1 covers the practical skills that are tested in the written papers (1.1). The practical endorsement (1.2) is assessed in class, not on paper, so it isn't included.

- 1.1 Practical skills (11 cards)
- 2.1 Physical quantities and units (14)
- 2.2 Making measurements and analysing data (13)
- 2.3 Scalars and vectors (10)
- 3.1 Motion (23)
- 3.2 Forces in action (26)
- 3.3 Work, energy and power (14)
- 3.4 Materials (13)
- 3.5 Newton's laws of motion and momentum (14)
- 4.1 Charge and current (14)
- 4.2 Energy, power and resistance (25)
- 4.3 Electrical circuits (17)
- 4.4 Waves (49)
- 4.5 Quantum physics (23)
- 5.1 Thermal physics (32)
- 5.2 Circular motion (8)
- 5.3 Oscillations (17)
- 5.4 Gravitational fields (19)
- 5.5 Astrophysics and cosmology (44)
- 6.1 Capacitors (18)
- 6.2 Electric fields (19)
- 6.3 Electromagnetism (21)
- 6.4 Nuclear and particle physics (57)
- 6.5 Medical imaging (30)

</details>

<details><summary><b>Maths B MEI (H640)</b>: the topics</summary>

Pure maths, statistics and mechanics, grouped the way the MEI specification groups its content. Mechanics uses g = 9.8 m s⁻².

- Pure: Proof (10 cards)
- Pure: Algebra and equations (16)
- Pure: Surds, indices and proportion (14)
- Pure: Partial fractions and rational expressions (6)
- Pure: Polynomials and functions (18)
- Pure: Graphs, curve sketching and transformations (9)
- Pure: Coordinate geometry (11)
- Pure: Parametric equations (6)
- Pure: The binomial expansion (8)
- Pure: Sequences and series (15)
- Pure: Trigonometry 1 (16)
- Pure: Trigonometry 2 (22)
- Pure: Exponentials and logarithms (20)
- Pure: Differentiation (27)
- Pure: Integration (20)
- Pure: Differential equations (4)
- Pure: Numerical methods (14)
- Pure: Vectors (6)
- Statistics: Sampling (8)
- Statistics: Data presentation and interpretation (14)
- Statistics: Summary measures and outliers (10)
- Statistics: Probability (11)
- Statistics: The binomial distribution and discrete distributions (8)
- Statistics: The Normal distribution (9)
- Statistics: Hypothesis testing (binomial) (7)
- Statistics: Hypothesis tests for a mean and for correlation (10)
- Mechanics: Models and units (5)
- Mechanics: Kinematics in one dimension (12)
- Mechanics: Kinematics in two dimensions and projectiles (10)
- Mechanics: Forces and equilibrium (12)
- Mechanics: Newton's laws of motion (9)
- Mechanics: Moments (5)

</details>

> The content was written carefully against the specifications, and every numerical answer was checked. Still, it's revision notes, not an official OCR resource. If something disagrees with your teacher or textbook, trust them, and fix the card (see [Changing the built-in content](#changing-the-built-in-content)).

## Installing it

You need the APK file (`ScrollRevise.apk` / `app-release.apk`). You can get it in any of these ways:

1. **From the Claude chat** where this app was made: download the APK it sent you.
2. **From GitHub Actions**: in this repo, go to **Actions → Build ScrollRevise APK**, open the latest run and download the **ScrollRevise-apk** artifact. It's a zip with the APK inside.
3. **Build it yourself.** See [Building from source](#building-from-source).

Open the APK on your phone. Android will ask you to allow installing apps from that source (your browser or file manager), so allow it.

> Every build is signed with the same key (`app/sideload.keystore`), so a newer APK installs over the old one and **keeps your settings and progress**.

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
- **Subjects:** tick a subject to get cards from all of it, or tap its name to open its topic list and tick just the topics you want (for example, only what you've been taught so far). Each line shows how many cards you've seen and mastered.
- **Which card comes next:** it picks a ticked subject at random and carries on with that subject's first unfinished topic, in specification order, mixed with reviews of cards that are due.
- **Back button on a question:** it won't let you leave until you answer. **I don't know — show me** counts as a wrong answer and shows you the answer. If you press Home instead, the same question is waiting for you next time.
- **Your progress:** answered, accuracy, streak, and how many Shorts it has counted.

### How written answers are marked

Each written question has a mark scheme: a list of points, each with the key words or phrases that earn it. Your answer gets a point if it contains one of them. Spelling slips, plurals and capitals don't matter. If a question is worth fewer marks than it has points, you see "Any 2 of these", like a real "any two from" mark scheme.

After marking you see each point with ✓ or ✗, then a model answer. Keyword marking can miss a correct answer that's worded differently. If you're sure you made a point, tap **I said this** under it to give yourself the mark. If that takes you to full marks, the question counts as right.

A written question only counts as right with full marks. Otherwise it comes back later, after its fact, like any wrong answer.

### The calculator

On calculation questions, tap **Calculator**. It has the usual scientific keys: sin/cos/tan and their inverses (switch between degrees and radians with **Angles: DEG/RAD**), ln, log, eˣ, 10ˣ, √, x², xʸ, π, e, nCr, **×10ˣ** for standard form, and **Ans**. Press an operator straight after **=** to carry on from the answer. **Use answer** copies the result into the answer box. It's written out to 10 significant figures, so round it if the question asks for fewer.

## Changing the built-in content

The built-in subjects are written in plain text files in `tools/content/` (one or more per subject) and turned into the app's packs by a script. To fix or add a card:

1. Edit the right file in `tools/content/` (h446 = Computer Science, h556 = Physics, h640 = Maths).
2. Run `python3 tools/build_packs.py` from the `scroll-revise` folder. It checks every card and stops with the file and line number if something's wrong.
3. Rebuild the app (or push to GitHub and let Actions build it).

The format, one card per line:

```
@subject Physics A (H556)          subject name shown in the app
@id h556c                          short prefix for the pack ids

== 5.3 Oscillations                a new topic
>> One-line description            (optional)

i: Simple harmonic motion :: Acceleration is proportional to displacement and directed towards equilibrium: a = −ω²x.
img: shm.gif                       diagram for the fact above (from assets/packs/images)

q: An oscillator has A = 0.050 m and ω = 10 rad s⁻¹. What is its maximum speed (in m s⁻¹)?
= 0.5                              accepted answer (add more "=" lines for alternatives)
tol: 2%                            numbers: allowed error (optional)
calc                               show the calculator
x: v_max = ωA = 10 × 0.050 = 0.5 m s⁻¹.     explanation shown after answering

mc: In SHM, where is the speed greatest?
* At the equilibrium position      the right answer
- At maximum displacement          wrong answers
- Halfway between

w: State the defining equation of SHM and explain what the minus sign means.
marks: 2                           optional: fewer than the points = "any 2 of these"
+ a = −ω²x: acceleration is proportional to displacement {proportional | ω²x}
+ The minus sign means acceleration is towards equilibrium {opposite | towards | equilibrium}
model: a = −ω²x: the acceleration is proportional to the displacement and always towards equilibrium.

%% a comment
```

- Lines starting with spaces continue the line above. `\n` starts a new line in the card.
- In a written question, `{a | b | c}` lists the key words or phrases for that point. Every word of a phrase has to appear in the answer. A `*` at the end of a word matches anything starting with it, e.g. `collid*` matches *collide*, *collides* and *collision*. The unit tests (`./gradlew testDebugUnitTest`) check that every model answer gets full marks from its own mark scheme, so run them after editing.
- `strict` on a typed question turns off spelling tolerance (for when a near miss is a different word).
- Questions belong to the nearest fact above them.

The diagrams are drawn with Python and Pillow by `tools/make_diagrams.py`. The drawings themselves are in `tools/diagrams_cs.py`, `diagrams_physics.py` and `diagrams_maths.py`.

```bash
python3 tools/make_diagrams.py              # redraw all of them
python3 tools/make_diagrams.py shm tcpip    # just these
python3 tools/make_diagrams.py --list       # names
python3 tools/render_sheet.py shm           # contact sheet of frames, to check a drawing
```

## Making your own packs

You can also add your own revision (another subject, or your own notes) without building anything. A pack is a JSON text file. Save it on your phone (e.g. in Downloads), then in the app tap **Import pack** and pick it. It shows up alongside the built-in subjects.

- If you import a pack with the same `id` again, it **replaces** the old one and keeps your progress. So you can keep adding cards to the same file over time.
- **With pictures or GIFs:** put the `.json` file and the images in a folder, zip it (on Samsung: My Files → long-press the folder → Compress), and import the `.zip`. In the JSON, point at an image with `"image": "images/diagram.gif"` (the path inside the zip, next to the `.json`). GIF, PNG, JPG and WebP all work; GIFs animate.

### Format

```json
{
  "id": "history-cold-war",
  "name": "The Truman Doctrine and containment",
  "subject": "History",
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
      "type": "written",
      "question": "Explain why the USA introduced the Marshall Plan.",
      "points": [
        { "text": "To rebuild Western Europe's economies after the war", "keywords": ["rebuild", "recover*", "economic"] },
        { "text": "Because poverty made communism more attractive / to contain communism", "keywords": ["communis*", "contain*"] }
      ],
      "marks": 2,
      "model_answer": "To help Western Europe's economies recover, because the USA believed poverty made communism more attractive. It was part of containment."
    }
  ]
}
```

**Pack fields**

| Field | Needed? | What it is |
|---|---|---|
| `name` | yes | Topic name shown in the app |
| `id` | recommended | Short unique name (letters/numbers/dashes). It's how re-imports replace the old version. |
| `subject` | no | Packs with the same subject are grouped together in the app, one per topic |
| `description` | no | One-liner under the name |
| `cards` | yes | The cards, **in the order you want them introduced** |

**Info card:** `"type": "info"`, `text` (needed), `title` (optional), `image` (optional, see above).

**Question card:** `"type": "question"`, `question`, then either:

- **Multiple choice:** `choices` (2 or more). `answer` is either the exact text of the right choice, or its position counting from 0 (`0` = first). Choices are shuffled when shown, except for 2-option questions like True/False.
- **Typed answer:** leave out `choices`. `answer` is the correct answer (or a list of them). Add more accepted answers with `also_accept: ["...", "..."]`. For numbers, `"tolerance": "2%"` allows that much error.

**Written card:** `"type": "written"`, `question`, `points` (the mark scheme: each has `text` and a list of `keywords`), and optionally `marks` (if fewer than the number of points, it's "any N of these") and `model_answer`.

Optional on any question:

- `explanation`: shown after answering.
- `calculator: true`: shows the calculator button.
- `strict: true`: turns off spelling tolerance. Use it when a near miss is a different word, e.g. *neutron* vs *neuron*.
- `about`: the `id` of the info card this question tests. You normally don't need it: a question is about the nearest info card **before** it. The app never asks a question before showing its info card. If you get the question wrong, it shows that card again before asking again.
- `image`: a picture or GIF shown above the question.

Optional on any card: `id`. If you leave it out, one is made from the card's text. Then editing the text resets that card's progress, but moving cards around doesn't.

**How typed answers are marked**

- Capitals, punctuation, extra spaces, accents and a leading "the/a/an" are ignored.
- Numbers are compared by value: `12.0` = `12`, `1,000` = `1000`, `3.0 × 10^8`, `3e8` and `300000000` are the same, `1/2` = `0.5`, and units after the number are ignored (`37 degrees` matches `37 °C`).
- 1 spelling slip is allowed in answers of 5+ letters, and 2 in answers of 10+ letters (unless `strict`). Numbers never get spelling tolerance.

### Let an AI write a pack from your notes

Paste your notes into Claude (or another AI) with something like:

> Turn these revision notes into a ScrollRevise pack. Output only JSON in this format: `{"id": "...", "name": "...", "subject": "...", "cards": [...]}`. Cards are either `{"type":"info","title":"...","text":"..."}` (1–3 sentences), `{"type":"question","question":"...","answer":"...","explanation":"..."}` where `answer` is 1–3 words or a number (multiple-choice questions add `"choices": [...]`, and `answer` is the exact text of the right choice), or `{"type":"written","question":"...","points":[{"text":"...","keywords":["...","..."]}],"marks":2,"model_answer":"..."}` for explain/describe questions. Put each fact just before the questions about it. Add `"calculator": true` to calculation questions. Notes: …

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

- Make sure at least one topic is ticked.
- Xiaomi / Redmi / POCO (MIUI/HyperOS): go to App info → Other permissions and allow **Display pop-up windows while running in the background**. Some other brands have a similar setting.

**Play Protect blocks the install or the accessibility permission**

- In some countries Google Play Protect blocks APKs that ask for accessibility access. If it does, you can tap through the warning ("More details → Install anyway") or turn Play Protect scanning off while you install.

## Privacy

ScrollRevise only listens to the YouTube app (`com.google.android.youtube`, plus ReVanced builds). It only looks at scroll events and layout IDs, never at text, video titles or anything you type. It has no internet permission. Everything, including your progress, stays on your phone.

## How it works (for the curious)

- `ShortsWatcherService` is an accessibility service. When YouTube's full-screen Shorts pager scrolls, `SwipeCounter` works out whether you actually landed on a new video (using item positions, or scroll distance as a fallback). A half-swipe that snaps back doesn't count. `ShortsViewRules` decides which scrolling views are the Shorts pager and which are panels like comments.
- After the randomised number of videos, it opens `RevisionCardActivity`. That's a black full-screen activity in its own task, which pauses YouTube. Finishing it returns you to the Short.
- `Scheduler` picks the card. In order: a question you dodged; the fact for a question you just got wrong; the rest of a topic you've started; then due reviews mixed with the next new topic. Spacing uses Leitner boxes (`Leitner`).
- `AnswerMarker` marks typed and written answers. `Calculator` is the calculator's expression evaluator. Packs are parsed by `PackParser`.

```
app/src/main/
  assets/packs/                      built-in packs (generated by tools/build_packs.py)
  assets/packs/images/               the animated diagrams (generated by tools/make_diagrams.py)
  java/com/scrollrevise/app/
    ShortsWatcherService.kt          watches YouTube for Shorts swipes
    RevisionCardActivity.kt          the black card screen
    MainActivity.kt                  home/settings screen
    RevisionTileService.kt           Quick Settings tile
    AppGraph.kt                      wiring + "time for a card?" logic
    detect/                          swipe → new video logic, pager vs panel rules, detection log
    data/                            packs, parser, marking, calculator, spaced repetition, storage
    ui/                              Compose screens (cards, calculator, home) and theme
app/src/test/                        unit tests (including checks on every built-in card)
tools/content/                       the built-in subjects, in the easy-to-edit text format
tools/build_packs.py                 text format → pack JSON
tools/make_diagrams.py               draws the diagrams (diagrams_*.py, diagramkit.py)
```

## Building from source

Needs JDK 17+ and the Android SDK (Android Studio includes both).

```bash
cd scroll-revise
./gradlew testDebugUnitTest assembleRelease
# APK: app/build/outputs/apk/release/app-release.apk
```

Or open the `scroll-revise` folder in Android Studio and press Run with your phone plugged in (USB debugging on).

Min Android version: 8.0 (API 26).
