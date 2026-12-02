# ScrollRevise

An Android app that slips small bits of revision into your YouTube Shorts scrolling.

Switch **Revision mode** on and keep scrolling as normal. Every 5 or so Shorts (a bit random, and you can change it) the screen turns black and shows you one card:

- **Quick fact.** One small idea (40 words at most) with a looping animated diagram. Read it, tap **Got it**, and you're back in Shorts.
- **Question.** You have to answer it before you can go back. There are three kinds:
  - **Multiple choice**, marked straight away.
  - **Typed answer**: a word, a term or a number. Small spelling slips don't count against you. Numbers are compared by value, so units, `3.0×10^8`, `3e8` and fractions all work, and calculation questions allow a little rounding.
  - **Written answer**: "explain" or "describe" questions worth 1–4 marks. You write a sentence or two and it's marked against the mark scheme points (see [How written answers are marked](#how-written-answers-are-marked)). If you download the optional on-device AI, it also checks your wording, so a point made in your own words still gets the mark.
  - **Maths skill question**: an exam-style question with fresh numbers every time, so you work it out rather than remember it. You type the answer, and see the mark scheme with each mark ticked; the on-device AI can read your scratch-pad working for the method marks. See [Maths skills](#maths-skills).
- **Space base game.** Answer questions to earn research and build 3D bases across the Solar System, starting from an empty patch of ground on the Moon. See [The space base game](#the-space-base-game).
- **Where it's from.** Every card shows its subject and section at the top, e.g. *PHYSICS A (H556)* over *5.3 Oscillations*.
- **Calculator.** Questions that need one (Physics and Maths calculations) have a **Calculator** button that opens a scientific calculator under the question. Other questions don't have one. That includes Computer Science, because calculators aren't allowed in the H446 exams.

**Not too much at once:** the facts are bite-sized, and each one's questions come straight after it, so you learn a little, get tested on it, then learn the next bit. A question's fact always **comes first**. If you come back to a half-finished topic much later, you see the fact again first. Get a question wrong and the fact is shown as a reminder straight away, under the answer, and the question comes back 3 cards later. Get it wrong again and it waits a little longer each time (9 cards, then 27, then every 40), so a question you can't do yet doesn't come back every few cards and hold up everything else, but still comes back about every half hour of revision until you've got it. If you read its fact a while ago (more than 20 cards before), the full fact card comes back first.

**Gaps are counted in cards, not days** (like Anki, but counting the cards you've done in between rather than the days gone by): a question comes back once enough other cards have been shown, so it works the same whether you revise ten minutes a day or three hours, and a day off doesn't leave a pile of reviews waiting. A new question you get right comes back 5 cards later to check it stuck, then 25 cards later, and after that each right answer makes its gap 2.5 times longer (62, then 155 cards), but only when it's due: answering one again early doesn't move it on, because the gap is what makes it stick. Each time a question you know well is right again it gets a little easier (as Anki's "easy" does), so its gaps grow faster (410, 1,148, 3,386, 10,497 cards), up to 20,000 cards at most (about 250 hours of revision): however well you know a question, it always comes back. (Not much less than that: with 6,362 questions, keeping them all costs one review per card for every 6,362 cards of gap you take away, so any shorter cap and keeping what you know would leave no room to learn the rest.) Slip on one you knew and you relearn it (the fact, then the question a few cards later) and carry on from half its gap rather than from the start; and each slip makes that question come back a little more often from then on, so the ones you find hard get more practice and the ones you know get out of the way. So over time it builds up what you know instead of repeating random facts.

**Grades, not just "seen":** every section (topic) of a subject has a grade, A* to U, and so does each subject, on the home screen. They're worked out from how well you know each question in them, which has to be shown three ways (it's the lowest of the three):
- **memory:** the chance you'd still get it right after about 500 more cards of other revision without seeing it again (worked out from how long it has been lasting between reviews and how long since you last saw it, on the forgetting curve spaced repetition uses), so something you only just read doesn't count yet;
- **accuracy:** how often you've got it right lately (recent answers count most), so one you keep slipping on can't count as known;
- **practice:** one right answer can't count for much, and full marks take at least six.

It's checked against you: every time a question comes back, the estimate is compared with whether you got it right, and each subject's estimates adjust to match how fast *you* forget it, so the grades follow what you actually know.

A section's grade is a ladder of its three tiers: the **core** questions (the basics) are worth 62% of it, so knowing them all well is a **C**; the **exam** questions are the next 23%, taking you from a C to an **A**; and the **stretch** questions the last 15%, from an A to an **A*** (about half of them, on top of everything else). Within each tier it's the average over its questions by marks (a 4-mark written question counts four times a 1-mark one), with the ones you haven't met yet counting as nothing; a section without stretch questions shares their part out between the others. Boundaries go up in tens: 90% for an A*, 80% an A, down to 40% an E. A subject's grade is the same ladder over all its questions, and the home screen shows its core, exam and stretch parts separately. After each answer the card shows the section's grade (and what it was before), and how many times you've answered that question and how often you've been right. The game is planned to end with an A* in every subject.

**Reviews before new topics:** when reviews start to pile up, new topics give way (fewer and fewer of them, and none once about 30 reviews are waiting), so what you've learnt doesn't slip while you race ahead. Reviews come most at risk first: a question you just got wrong comes before one you've known for months.

**No answers to memorise:** every question comes in three versions (the same idea with different numbers, the other way round, or a different example), and each time a card comes back you get the next version. So when a question you got wrong comes back, you have to work it out again rather than remember the answer you were shown.

| Home screen | Quick fact | Wrong answer | Written answer | Calculator |
|---|---|---|---|---|
| <img src="docs/1-home.png" width="160"> | <img src="docs/2-info.png" width="160"> | <img src="docs/3-question-wrong.png" width="160"> | <img src="docs/4-written.png" width="160"> | <img src="docs/5-calculator.png" width="160"> |

Every fact has its own diagram: about 2,500 in all, in `app/src/main/assets/packs/images/`. One of them:

<img src="app/src/main/assets/packs/images/fde_cycle.gif" width="420">

---

## What's in it

Three OCR A Level subjects are built in, written from the current specifications. Each subject is split into topics that follow the specification's own numbering and headings. The cards cover what the specification lists and leave out what it doesn't.

| Subject | Topics | Cards | Facts (each with a diagram) | Multiple choice | Typed | Written | With calculator | With formula-sheet lines |
|---|---|---|---|---|---|---|---|---|
| Computer Science (H446) | 24 | 3,060 | 1,048 | 1,009 | 700 | 303 | 0 | 0 |
| Physics A (H556) | 28 | 3,623 | 1,282 | 1,090 | 1,002 | 249 | 751 | 1,184 |
| Maths B MEI (H640) | 33 | 2,922 | 913 | 629 | 1,297 | 83 | 1,290 | 176 |

All 6,362 questions have at least one other version (65,744 other versions in all, most of them the fresh numbers of the 1,289 Maths questions, which come in up to 60 versions each; see above). Maths's typed questions are its exam-style questions (1,289), all with a calculator. Questions come in three tiers: **core** (facts and definitions), **exam** (exam-style questions) and **stretch** (A\*). You can't choose: a topic's exam questions come up once you've got every core question in it right at least once, and its stretch questions, with the extra facts they need, once you've got every exam one right at least once.

<details><summary><b>Computer Science (H446)</b>: the topics</summary>

Component 01 (Computer systems) is sections 1.1–1.5 and component 02 (Algorithms and programming) is sections 2.1–2.3. The programming project (component 03/04) is coursework, not an exam, so it isn't included.
- 1.1.1 Structure and function of the processor (193 cards)
- 1.1.2 Types of processor (86)
- 1.1.3 Input, output and storage (141)
- 1.2.1 Systems software (226)
- 1.2.2 Applications generation (129)
- 1.2.3 Software development (122)
- 1.2.4 Types of programming language (137)
- 1.3.1 Compression, encryption and hashing (129)
- 1.3.2 Databases (164)
- 1.3.3 Networks (150)
- 1.3.4 Web technologies (133)
- 1.4.1 Data types (243)
- 1.4.2 Data structures (170)
- 1.4.3 Boolean algebra (107)
- 1.5.1 Computing related legislation (95)
- 1.5.2 Moral and ethical issues (133)
- 2.1.1 Thinking abstractly (45)
- 2.1.2 Thinking ahead (41)
- 2.1.3 Thinking procedurally (27)
- 2.1.4 Thinking logically (35)
- 2.1.5 Thinking concurrently (26)
- 2.2.1 Programming techniques (196)
- 2.2.2 Computational methods (75)
- 2.3.1 Algorithms (257)

</details>

<details><summary><b>Physics A (H556)</b>: the topics</summary>

Modules 1–6. Module 1 covers the practical skills and the apparatus and techniques the written papers can ask about (1.1 and 1.2); there are also topics for the specification's mathematical requirements for practical work (5e) and the twelve practical activity groups (PAG1–12), as the written papers test them, and **Practical and data skills**: calculations, estimates, uncertainties, planning an experiment, energy reasoning and reading graphs, the know-how the long questions draw on. The practical endorsement itself is assessed in class, not on paper, so it isn't included.
- 1.1 Practical skills (69 cards)
- 1.2 Practical apparatus and techniques (60)
- 2.1 Physical quantities and units (76)
- 2.2 Making measurements and analysing data (70)
- 2.3 Scalars and vectors (52)
- 5e Mathematical requirements for practical work (72)
- 5g Practical activity groups (PAG1 to PAG12) (19)
- Practical and data skills (50)
- 3.1 Motion (126)
- 3.2 Forces in action (142)
- 3.3 Work, energy and power (64)
- 3.4 Materials (79)
- 3.5 Newton's laws of motion and momentum (70)
- 4.1 Charge and current (70)
- 4.2 Energy, power and resistance (190)
- 4.3 Electrical circuits (142)
- 4.4 Waves (300)
- 4.5 Quantum physics (113)
- 5.1 Thermal physics (228)
- 5.2 Circular motion (89)
- 5.3 Oscillations (147)
- 5.4 Gravitational fields (160)
- 5.5 Astrophysics and cosmology (258)
- 6.1 Capacitors (149)
- 6.2 Electric fields (126)
- 6.3 Electromagnetism (169)
- 6.4 Nuclear and particle physics (331)
- 6.5 Medical imaging (202)

</details>

<details><summary><b>Maths B MEI (H640)</b>: the topics</summary>

Pure maths, statistics and mechanics, grouped the way the MEI specification groups its content. Mechanics uses g = 9.8 m s⁻². **The large data set (LDS 10)** is the pre-release data set for H640/02 in June 2028 (country data from the CIA World Factbook and the World Bank): what's in it, what each field means, its quirks and its key features, worked out from OCR's own spreadsheet.
- Pure: Proof (76 cards)
- Pure: Algebra and equations (120)
- Pure: Surds, indices and proportion (96)
- Pure: Partial fractions and rational expressions (41)
- Pure: Polynomials and functions (141)
- Pure: Graphs, curve sketching and transformations (88)
- Pure: Coordinate geometry (71)
- Pure: Parametric equations (46)
- Pure: The binomial expansion (61)
- Pure: Sequences and series (107)
- Pure: Trigonometry 1 (109)
- Pure: Trigonometry 2 (141)
- Pure: Exponentials and logarithms (158)
- Pure: Differentiation (237)
- Pure: Integration (159)
- Pure: Differential equations (61)
- Pure: Numerical methods (98)
- Pure: Vectors (98)
- Statistics: Sampling (62)
- Statistics: Data presentation and interpretation (108)
- Statistics: Summary measures and outliers (71)
- Statistics: Probability (74)
- Statistics: The binomial distribution and discrete distributions (74)
- Statistics: The Normal distribution (75)
- Statistics: Hypothesis testing (binomial) (68)
- Statistics: Hypothesis tests for a mean and for correlation (66)
- Statistics: The large data set (LDS 10) (44)
- Mechanics: Models and units (39)
- Mechanics: Kinematics in one dimension (99)
- Mechanics: Kinematics in two dimensions and projectiles (86)
- Mechanics: Forces and equilibrium (84)
- Mechanics: Newton's laws of motion (66)
- Mechanics: Moments (50)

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
- **Subjects:** tick a subject to get cards from all of it, or tap its name to open its topic list and tick just the topics you want (for example, only what you've been taught so far). Each line shows how many cards you've seen and its grade (how well you know it, A* to U); a subject also shows how well you know its core, exam and stretch parts.
- **Maths is drawn as maths:** formulas written on one line in the cards (T = 2π√(l/g), y = k/x, x^(1/2)) are shown with real square roots, stacked fractions and raised powers.
- **Which card comes next:** it picks a ticked subject at random and carries on with that subject's first unfinished topic, in specification order, mixed with reviews of cards that are due. Computer Science's two papers (component 1, computer systems, and component 2, algorithms and programming) run side by side: its next new topic comes from whichever paper is further behind, so both move on together.
- **From the formula sheet:** a Physics or Maths question that needs a formula or constant from the exam's own formula sheet (the OCR Physics A data, formulae and relationships booklet, or the MEI Maths B formula pages) shows just that line, under the question, so you never need to look it up. Questions that ask you to recall a formula don't show it.
- **Ask AI:** once the AI model is downloaded (see *On-device AI* below), every card has an **Ask AI** button that opens a chat about the card. Ask what you don't understand and the model, on your phone, thinks it through for a little while (its thoughts show as it goes; **Answer now** cuts that short), then answers; then ask a follow-up, and it carries on from what it said. It's told you've already read the card, so it doesn't read it back to you: it answers what you asked with something the card doesn't say (the reason behind it, an example with numbers, a link to another topic, a common exam mistake). On a question you haven't answered yet it only gives hints, and isn't even told the answer; once you've answered, it'll explain why the answer is what it is. When it's done thinking, **Thought for 0:42** shows what it thought.
- **Back button on a question:** it won't let you leave until you answer. **I don't know — show me** counts as a wrong answer and shows you the answer. If you press Home instead, the same question is waiting for you next time.
- **Revision time:** how long you've revised today, with this week's bars (coloured by subject), your day streak, and **History** for every day. It counts all the time a fact or question card is on screen, however long, including reading the answers (not time with the app closed or the screen off). Questions never show a timer.
- **Daily goal:** set how long you aim to revise each day with **−** and **+** under Revision time (in quarter hours, up to 6 hours; it starts at 2 hours). A bar shows how today is going, the week's bars have the goal as a dashed line, and the game's Study terminal shows today's time against it. With **Remind me** on, if you didn't reach your goal yesterday and haven't reached it yet today, a small notification at about 6 pm tells you how far off you were (at most one a day; Android asks once whether the app may show notifications).
- **Your progress:** answered, accuracy, streak, and how many Shorts it has counted.
- **Written answers:** every answer you write to an explain or describe question is kept, with the question and the marks it got (from Shorts and from the game's Study terminal alike). Under **Written answers** on the home screen, **Export** makes a Word document for one subject: each topic in specification order, then each question with its number of marks, the date, your answer and your mark, plus a summary at the top. It's a plain record of questions, answers and marks (nothing about how you revised), for independent study evidence or to show a teacher. Each version of a question appears once, with your latest answer.

### How written answers are marked

Each written question has a mark scheme: a list of points, each with the key words or phrases that earn it. Your answer gets a point if it contains one of them. Spelling slips, plurals and capitals don't matter. If a question is worth fewer marks than it has points, you see "Any 2 of these", like a real "any two from" mark scheme.

After marking you see each point with ✓ or ✗, then a model answer. Keyword marking can miss a correct answer that's worded differently. If you're sure you made a point, tap **I said this** under it to give yourself the mark. If that takes you to full marks, the question counts as right.

A written question only counts as right with full marks. Otherwise it comes back later, like any wrong answer.

### Maths skills

Maths isn't a recall subject, so its methods are taught and practised as **skills** rather than facts to remember: every calculation in every Maths topic is an exam-style question with fresh numbers. Most are short, as in the other subjects (about half are one-mark questions; none is worth more than 4 marks, and longer exam questions are split into parts). Multiple choice is kept for "which method?" and "why?" questions, and written answers for proofs and explanations.

- **Fresh numbers every time.** Each skill comes in up to 60 versions with different numbers and signs, so you have to do the maths, not remember an answer.
- **Exam questions.** Each question is set out as in the exam, with its marks: you do the working yourself, on paper or on the scratch pad, and type the answer on the answer line (`y = …`, `( … , … )`) with your phone's keyboard: powers as `x^3`, roots as `sqrt(2)`, π as `pi`, fractions as `3/4`. Any equivalent answer is right: `3(2x + 1)` and `6x + 3`, `x^-2` and `1/x^2`, `12/5` and `2.4`, `ln|x|`, `½x`; the parts of an answer like `x = … or x = …` in either order. Where the question asks for a form (factorised, completed square, no surd on the bottom), an equal answer in another form is sent back to put in that form. Inequalities are typed as written (`x < −2 or x > 3`, `−1 ≤ x < 4`, `X ≥ 7`, with `<=` for ≤) and compared as the set of values they allow. Where a question wants an exact answer, a decimal is sent back to you to give exactly; something that can't be read as maths (`3x +`) is sent back too, not marked wrong. A word answer can be shortened (`min` for minimum).
- **Marked like an exam.** Then you see the mark scheme, as OCR write them: method marks (M1), accuracy marks (A1) and independent marks (B1), each ticked or crossed, with the **other methods an examiner accepts** listed under a mark (y = mx + c through the point as well as y − y₁ = m(x − x₁), the formula as well as factorising...). A right answer gets full marks. A wrong one loses the answer mark, and the method marks are given for your working: by the on-device AI from your scratch pad (see below), or by you, tapping **I got this** on each step your working got right. (It only counts as right, for when it comes back, with full marks.)
- **The AI reads your working.** With the quick model (Bonsai 2 4B) and its vision part (367 MB, downloaded with it), get a question wrong with working on the scratch pad and the AI copies out your handwriting, then marks it against the mark scheme's method marks, quoting the line of working that earns each one (so it can't give a mark for working that isn't there). Like the written-answer marking, it can only add marks. It takes the phone a little while (see `VisionMarkingTest`).
- **Common slips spotted.** If your answer is a known mistake (multiplying by the power but not taking one off, forgetting the chain rule's inside derivative, v du/dx − u dv/dx the wrong way round), it says what went wrong.
- **Diagrams** where a question needs one: tangent and normal questions draw the curve, the point and the line.
- **A scratch pad** under each question for your working: write with a stylus (pressing harder draws thicker), turn it over for the eraser, Undo and Clear; a finger still scrolls the card unless you switch **Finger draws** on. **Full screen** opens it over the whole screen with the question at the top (a finger draws there too). It's cleared when you move on.
- **A calculator** on every Maths question, as every Maths paper allows one.
- Multiple choice is kept only for "which method?" and "why" questions; calculations are typed.

### On-device AI (optional)

Keyword marking can be harsh when you get the idea right but word it your own way, and some cards need explaining. So the app can run an AI model **on your phone**: PrismML's **Bonsai** models, compressed builds of Alibaba's Qwen (Apache 2.0 licence) with their weights squeezed to three values each. Nothing is ever sent anywhere. It marks written answers and answers **Ask AI**. There are two sizes; choose one on the home screen:

| Model | Download | Phone RAM | Speed | Marking test |
|---|---|---|---|---|
| **Bonsai 2 4B** · Quick (the default) | 0.95 GB | about 4 GB | about 7 words a second: marking takes about 10 seconds after you tap Mark | 44 of 44 decisions right |
| **Bonsai 2.5 27B** · Best, slow | 6.0 GB | about 12 GB | about 1 word a second: marking takes about half a minute after you tap Mark, and an Ask AI reply a few minutes | 44 of 44 decisions right |

The marking test is `MarkingQualityTest`: 20 answers to real questions from the packs (answers that make the points in everyday words, answers that don't, and some that make only some of them), 44 decisions in all, each one's right verdict decided beforehand, run through the app's own prompt and engine. On the same 4-core computer the 4B reads and writes about six or seven times as fast as the 27B (the 27B took 41 seconds to read an answer after Mark and 25 to write its verdicts; the 4B 6 and 4); a phone is about the same. The 27B knows more and slips less, so it's the better tutor for **Ask AI**, if you can wait. (Bonsai 2.5 27B came out in November 2026 and replaces Bonsai 2 27B. PrismML also offer a version with a built-in draft head (multi-token prediction) that writes 1.4 to 2 times as fast on graphics cards and phone AI chips; measured on a computer's processor, as the app runs it, it was only about 20% faster, and with PrismML's newest engine about 30%, so the app doesn't use it yet. Their phone AI-chip build isn't released.) The 9B model marked no better than the 4B (42 of 44) and took twice as long, and the 2B got only 32 of 44, giving marks to plainly wrong answers, so neither is offered.

1. On the home screen, under **On-device AI**, pick a model and tap **Download**. Android downloads it in the background with a notification, so you can carry on using your phone. Wi-Fi is best.
2. When the download finishes, the app checks the file is complete and undamaged (its SHA-256 checksum must match the published one). This takes a little while and shows *Checking the file is complete…* if the app is open. Only then is the model used.
3. **Use AI marking** is then on. Answer a written question and tap **Mark my answer**. The keyword marks show straight away. Then the AI reads your answer and every point you didn't get, and judges them all in one go, one line per point (a short reason, then yes or no). Each point turns ✓ the moment its line is written, with *Given by the on-device AI* under it. If that takes you to full marks, the question counts as right.

What to know:

- It can only **add** marks. It never takes away a mark the keywords gave you, and **I said this** still works.
- Marking answers straight away rather than reasoning first (it marks well without, and on a phone reasoning would take minutes per answer), and always picks the likeliest words, so the same answer always gets the same marks. **Ask AI** does reason first, briefly: up to about 250 words' worth for the 4B (about a minute on a phone) and 130 for the 27B, steered straight onto the subject ("The student is really asking…") so it doesn't spend its thinking going over its instructions; **Answer now** ends the thinking whenever you like.
- **Marking is quick to finish.** Everything that's the same whatever you write (the instructions, the question and every mark scheme point) is read while you're still typing, so after you tap Mark only your answer is left (about 47 words' worth instead of 85). The 27B also answers each point with a bare yes or no rather than a reason first; it still got all 44 decisions right. On a 4-core computer that cut the 27B's wait after Mark from 66 seconds to 26 (the 4B's from 10 to 7).
- **Test speed** (under the model, once it's downloaded) tries the model on a few numbers of your phone's cores, keeps the fastest, and tells you how fast it reads and writes and about how long marking takes. Try it once after downloading.
- It runs on your phone's fast cores only. A phone's small, slow cores would hold the others up: the work is shared out evenly and every step waits for the last core to finish.
- **It reads ahead.** Before it writes anything a model has to read what it's given, and that's the slow part. So while you're reading the question and typing your answer, it's already read its instructions (how to mark, and how to reply) and the question; when you tap **Mark my answer** only your answer and the points are left (about 85 words instead of 290). Likewise **Ask AI** reads the card as soon as you open it, so only your question is left when you ask. The card shows how far it's got and for how long, and **Stop** on Ask AI ends it there. If it fails, you keep the keyword marks and the card tells you. If you close the card before it finishes, the keyword marks stand.
- Switching models takes effect on the next card. A model you've moved on from stays on your phone until you delete it (the home screen offers to, with how much space it frees).
- Earlier versions used Gemma 4 E2B (2.6 GB) and Bonsai 2 27B (5.9 GB). This version deletes those files, so you get the space back; if you used the 27B, download Bonsai 2.5 27B in its place.
- Turn **Use AI marking** off to stop using it for marking, or delete a model to free its space.

### The calculator

On any Physics or Maths question with a number in it (and any question marked as a calculation), tap **Calculator**. It has the usual scientific keys: sin/cos/tan and their inverses (switch between degrees and radians with **Angles: DEG/RAD**), ln, log, eˣ, 10ˣ, √, x², xʸ, π, e, nCr, **×10ˣ** for standard form, and **Ans**. Press an operator straight after **=** to carry on from the answer. **Use answer** copies the result into the answer box. It's written out to 10 significant figures, so round it if the question asks for fewer.

## The space base game

Tap **Play** on the home screen. You start with an empty patch of ground by Shackleton crater near the Moon's south pole and spread across the inner Solar System: the **Moon**, then **Mercury**, **Venus** and **Mars**, with the **Relay Network** going up alongside them once the Moon's Mass Driver is finished: three relay satellites that each give you something new to do (the first one finds asteroids to mine). Once Mars's great project and all three relays are done, it's free play: keep building, finish every world and carry on revising. Later worlds (Ceres, the moons of Jupiter, Saturn and Neptune, and Pluto) and bigger system projects (a Dyson swarm, a fusion torch fleet and an interstellar starship) are shown as **Coming soon** (the full plan for every one is in [docs/roadmap.md](docs/roadmap.md)): the whole game is planned to end with an A* in all three A Levels (about 111,000 cards for a typical student, fewer for a quick and accurate one: some 600 to 800 hours of revision, by how long each kind of card takes; see [docs/balance.md](docs/balance.md)), with this part (the Moon to the Relay Network) a third of the way there. This version is the start of it, about 12,500 cards for a typical player: 160 hours at 1.3 cards a minute (two 25-minute sessions a day: around six and a half months), though by how long each kind of card takes it's probably nearer 80 to 90 hours; more content will fill the rest.

**Revision is what builds the base.** The **Study** terminal in the game opens an endless run of cards: pick the research you want to earn (Bits, Sparks or Proofs) and you get that subject's next cards, with the same spaced repetition, question versions, AI marking and calculator as Shorts. Nothing comes up until you've picked, and switching to another research (or leaving) doesn't count a fact as read. Study covers the whole screen (the base stops behind it), and it shows your **saving list**: anything you've starred in the tech tree, the build tray or a building's card (☆), with each price as what you have against what it costs, marked **ready** once you can afford it. Doing it takes it off the list. It's styled like the rest of the game so it doesn't feel like leaving it. Every answer earns research:
- **Bits** (cyan data cubes) from Computer Science
- **Sparks** (golden energy orbs) from Physics
- **Proofs** (violet crystals) from Maths

The game doesn't choose how hard the cards are: it gives you the next card for that subject, and the card system's own scheduling and tiers do the rest. Shorts are completely separate and don't help the game.

- **How much research:** a right answer earns 10 (exam-tier questions 15, stretch 22). Written answers pay per mark. A new fact earns 3 the first time. Questions that aren't due yet earn 40%, so proper revision beats repeating easy ones. A wrong typed or written answer still earns 2.
- **Guessing earns nothing.** A wrong multiple choice answer earns nothing, and while your recent multiple choice answers are coming out at about chance level (under 40% of the last 20), multiple choice earns nothing until your accuracy recovers. There is no timer: an answer counts however quickly you give it, and speed never earns more.
- **Nothing changes what revision is worth.** No building, tech or upgrade makes an answer earn more research or makes anything cheaper in research: how much revision the game takes is fixed by the cards. Everything in the game helps the bases instead (more production, less power, less wear, cheaper materials, faster drones and rockets).
- **Overclock:** each right answer gives 30 seconds of +50% production (up to 10 minutes stacked). Every 10 right answers brings a supply crate to the world you're looking at.
- **Research** unlocks buildings, pushes the base's circle further out (from a radius of 2.5 up to 6.5 on the Moon) and pays for upgrades. It's one shared pool across all your worlds. The Moon takes all three subjects; Mercury, Venus and Mars each take only their own.
- **Building** is free placement: open **Build**, pick a building from its category (Power, Extraction, Refining & Storage, Logistics, Special) and drag it anywhere inside the base's circle, turned whichever way you like (⟳ turns it in 45° steps), as long as it doesn't overlap another building. As you drag it over the base, a see-through hologram of the building itself stands on the ground where it would go, blue-green where it fits and red where it doesn't (moving a building shows it the same way). Each building has its own size on the ground (a Solar Array is small, a Fusion Reactor or a great project big). There's no grid, no lander and no deposits to sit on: everything stands straight on the ground.
- **Four levels.** Each building has four levels, each a big step (2.4 times as good at level 2, 5 times at 3, 9 times at 4) and each with its own look. **Level 2** also takes **components**, made from metal in an **Assembler**. **Level 3** takes more components and the building's **rare material** (titanium for extraction, storage and logistics buildings, lithium for power and energy storage, platinum for refineries and special buildings), and you choose how to specialise it, one of two, for good. **Level 4** is the **final level** (its button purple): it also takes a little **epic material** and gives the building its own strong ability, for example a Regolith Bore becomes a **Core Bore** (twice the regolith, and it never wears), a Battery a **Supercapacitor** (holds two and a half times as much), a Drone Bay a **Swarm Hangar** (three more drones) and a Launch Pad a **Spaceport** (two more rockets). Tap a building for its card: what it makes and uses, a **Repair** button once it's worn, and **Upgrade** (which shows exactly what changes before you confirm); moving, removing, **Pause** and "power first" are under its **⋯** button.
- **Specialisations** at level 3 change only that building, for example:
  - a Regolith Bore: **Twin Augers** (50% more regolith, for 30% more power) or **Quiet Motor** (40% less power);
  - a Solar Array: **Multi-Junction Cells** (40% more power) or **Featherweight Frames** (half the weight, for a floating city);
  - a Sabatier Reactor: **Twin Reactors** or **Argon Trap** (three times the argon, for the Relay);
  - a Launch Pad: **Second Gantry** (one more rocket) or **Quick Turnaround** (half the power, and wears out half as fast).

  None of them touches research. The simulated player takes the power saver when power is short, the lighter one when Venus is sinking, and otherwise whichever does more.
- **One store for everything.** A world's materials are shared by all its buildings, held in its **Storage Silos**. Refineries (Smelters, Assemblers, Fuel and Titanium Refineries and so on) leave a quarter of the store of each thing they use (at least 50) for you to build with; **Pause** a refinery to save up more of what it uses, and it uses no power and makes nothing while it's paused. **Force on** does the opposite: the refinery keeps going and uses what it needs right down, leaving none in store.
- **Materials** come in three rarities, shown by the colour behind their icons: **grey, common** (regolith, metal, ice, water, rocket fuel, helium-3 and components: the everyday ones), **yellow, rare** (titanium, lithium and platinum, refined slowly on any world, and each world's own: silicon from Mercury, carbon from Venus, argon from Mars) and **purple, epic** (Axiomite, Quantium and Logicite, found only inside asteroids, a few at a time). Epics are kept at a base like anything else and shipped by cargo route.
- **Power:** solar panels follow the Sun and stop at night; batteries, fuel cells, fission and fusion keep things going. Without enough power the lowest-priority buildings switch off until there's enough again (mark the important ones as priority).
- **Only while you play.** Time on your bases only passes while the game is open (Study included): close it and everything waits, exactly as you left it. Nothing is made while you're away, so everything you build comes from time spent in the game.
- **The screen** is a mission-control console over the base (dark glass, cut corners, thin cyan lines, Chakra Petch lettering):
  - along the top: your world (tap for the map) and your Bits, Sparks and Proofs;
  - a status strip: power to spare each second (or how many buildings are off for lack of it), time until dusk or dawn, and the weather on Mars;
  - an energy bar: the batteries, yellow for what's stored against grey for the room left (red when it's low), with ▲ while charging, ▼ while draining, and stored/total;
  - a materials bar: every material with its amount and how fast it's changing (amber when storage is full);
  - alerts only when something needs you;
  - along the bottom: **Study**, **Build** and **Research**.

  **Build** opens a tray of buildings in categories, each with its picture and price: drag one up onto the base and it's built where you let go (green where it fits, red where it doesn't). **Research** is a tech tree of round nodes, branching up and down; tap one to see what it does and research it. Tap a reading on the HUD for a short explanation. Power is a rate: "+5/s" means five units every second, all the time, which fills the batteries. Buildings with moving parts work while they're powered: drill bits spin and plunge, fans and radar dishes turn, pistons pump, rollers and drums roll; the Assembler's robot arms fetch parts from their racks and set them on the turntable; solar panels follow the Sun and fold away for a dust storm. Buildings without moving parts stay still.
- **Controls:** drag with one finger to orbit round the base (side to side to turn, up and down to tilt from the horizon to nearly overhead), and pinch to zoom. Tilt down and zoom in close to see the horizon and the sky.
- **The map:** tap the world's name at the top for the Solar System map: every world on its orbit (the ones you've founded, with how complete they are; the next one to found; locked ones; and the ones still to come), the relays where they work once they're up, asteroids the Asteroid Tracker has spotted (and your rockets waiting at them), power beams and rockets in flight. Each planet and moon is drawn as a globe in the game's style, turned so its sunlit side faces the Sun. Pinch to zoom (about the middle of the screen) and drag to look around, and tap anything for its card: **Go** to a base, launch a colony rocket, start or upgrade a relay, or send a rocket after an asteroid. Its **Trade** tab has the transfer windows, cargo routes and beams.
- **Balance log:** the game always records a log for balancing it, from the first time it's opened. It notes everything that matters: every build, upgrade, repair, collapse, tech, world, route and flight, each time the game is opened, and every 5 minutes of play a snapshot of each world's materials, power and buildings, with the research earned and answers given. Each snapshot also splits your time in the game into **revising** and **not revising** (AFK), so a pile of materials from leaving the game open can be told apart from the balance being too generous. Tap **LOG** at the top to **Export log** (shares it as a text file, to send to whoever is tuning the game) or **Clear and start again**. After about 25 hours of play it starts a new file, keeping the previous one, and the export includes both.
- Time spent playing doesn't count as revision time. Only time on cards does.

### The worlds

Each world has its own subject, its own scenery, its own buildings and its own problem to solve. Its **great project** opens the next world and gives something to the whole network. No two worlds in a row use the same subject.

| World | Subject | The catch | Great project, and what it gives the network |
|---|---|---|---|
| The Moon | all three | The lunar night. Gentle: buildings barely wear out here. | **Mass Driver**: an electromagnetic rail that will launch the Relay Network. Opens Mercury. |
| Mercury | Physics | **Heat.** Everything the base uses turns into heat and the Sun bakes it by day. Radiator Fins and Molten Salt Stores shed and soak it up; an overheated base slows down and wears out fast. | **Helios Array**: Mercury's power beams reach further. Opens Venus. Its **Silicon Works** make the silicon for the Asteroid Tracker's solar wings. |
| Venus | Maths | **Lift and acid.** The base is a round floating platform 55 km up, above the clouds, which grows as you push its circle out. Lift Cells hold it up; if the city gets heavier than they can lift, it sinks into the heat (everything slows down and wears faster) until you add lift. The sulphuric acid clouds wear buildings out (Surface Dredges, down at 460 °C, five times as fast). Its sunlight is strong but its nights are long, with nothing but batteries to see them through (Battery Banks hold twice as much here). | **Sky Foundry**: carbon composites, so buildings on every world need less metal. Opens Mars. |
| Mars | Computer Science | **Power.** Weak sunlight and dust storms that black out the panels. Fuel cells, fission, efficient code, or power beamed from Mercury or Venus. The storms come at irregular times, and when one arrives it damages drones caught out flying and scours open solar arrays: fold the arrays and call the drones home in time (the controls appear on the HUD, and in the arrays' and Drone Bays' cards). | **Olympus Data Core**: a planet-scale computer. Once its first stage has compiled, its **AI** soaks up Mars's spare power (after the batteries are full, or before them if you give it priority); fully charged, tap **Fabricate** (on its card, or the HUD) for a load of any basic material at any of your bases, and it starts charging again. Its Sabatier Reactors also keep the argon from the air, for the Weather Relay's ion thrusters. |

### Finishing a world

A world's great project opens the next one **before the world itself is finished**. Each world shows how complete it is: its techs, plus its **network research**, which opens when its great project is done and helps every world:

| World | Network research (6 levels each) |
|---|---|
| The Moon | Logistics Network (rockets carry more), Optimal Paths (drones bring back more), Prefabricated Parts (less metal and regolith) |
| Mercury | Superconductors (less power), Ion Drives (rockets use less fuel), Phased Arrays (beams deliver more) |
| Venus | Composite Tanks (less boils off between worlds), Composite Hulls (buildings wear out more slowly) |
| Mars | Interplanetary Automation (every building works faster), Network AI (drones bring back more each trip) |

While you build up a one-subject world, finishing off the earlier worlds is what your other subjects go on: about a quarter to a third of your revision for a typical player, so no subject is left for long. None of it is needed to go on, and none of it changes what revision is worth: it makes the bases run better.

### The Relay Network

As soon as the Mass Driver is finished, the Moon can start launching the **Relay Network**: three relay satellites, one after another, **in this order**: the Asteroid Tracker, the Transfer Relay, then the Weather Relay. Each costs research in one subject, then the Mass Driver throws its payloads into orbit one by one. Each needs a lot of materials, including the rare one only one world makes, shipped to the Moon by cargo route (the relay's card says what and from where), so each goes up once you've reached that world and saved up for it, not straight away. Each gives you something new to do:

| Relay | Research | Payloads | What it does |
|---|---|---|---|
| **Asteroid Tracker** | Sparks | metal and **silicon from Mercury** | Spots asteroids passing through. Each is on the map for a while; send a rocket from **any** world with a free one, and once it gets there you mine it (see below). A world whose orbit is further from the asteroid's path has a longer, dearer trip (and too far, it'll be gone before the rocket gets there). |
| **Transfer Relay** | Proofs | metal and **carbon from Venus** | Sits high above the Sun, where it can see every world. Switch it on for a cargo route or a power beam and, when the Sun's in the way, it goes by way of the relay instead of waiting. It pays for both legs: fuel, flight time, boil-off and beam losses. Inner worlds are nearer the relay; going by it is always at least a step longer than going direct. |
| **Weather Relay** | Bits | metal and **argon from Mars** | Warns you before each dust storm on Mars (and, later, other worlds' weather): a countdown on the HUD, and a warning two minutes before, wherever you are, in time to fold the arrays and call the drones home. |

Each relay can then be **upgraded** with a different epic material (and metal), on its card or the map's:

| Relay | Upgrade with | What the upgrade does |
|---|---|---|
| Asteroid Tracker | Quantium | Shows what kind each asteroid is before a rocket gets there, and spots them twice as often. |
| Transfer Relay | Axiomite | Routes and beams by way of the relay take the direct distance: no extra step. |
| Weather Relay | Logicite | Warns twice as early. |

When Mars's great project and all three relays are done, this version is complete.

### Asteroids and mining

The Asteroid Tracker spots an asteroid every hour or so of play (twice as often upgraded). There are three kinds, and you don't know which until your rocket reaches it: a **Mathsteroid** (violet-grey rock with Axiomite crystals), a **Physicoid** (rusty iron rock with glowing seams of Quantium) or a **Computoid** (dark basalt with Logicite circuit traces). Your rocket waits there for as long as you like; tap **Mine it** (on the HUD, or the asteroid's card on the map):
- the asteroid fills the screen in 3D: **drag to spin it**;
- you get **three quick questions** in its subject (multiple choice or a typed answer, never a written one; ones you've met before come first). They're real revision: they count towards your revision time, earn research and move the cards on as usual;
- each right answer fires a **mining charge** that curves round to its own spot on the rock (spread out over it, round the back too, not just where you're looking) and sticks there;
- with all three in, the charges flash faster and faster and **blow it apart**: cracks of light split the rock, a white-hot flash and a fireball, a shock ring in its subject's colour and a spray of sparks, and the rock itself flies apart along its fracture lines into a few big chunks and many smaller fragments (they fit back together into that very asteroid, with rough, freshly broken faces where they parted, and its crystals, cubes or glowing seams go with the pieces they're on), with grit and a cloud of dust drifting away after them. Then you see what was inside, card by card on its rarity's colour: plenty of the basics, sometimes a rare material, and a little of its kind's **epic**. It goes to the base the rocket came from (as much as its storage holds);
- **one wrong answer and it gets away**, with nothing, and the rocket flies home empty. Leaving part-way through lets it go too (leaving before the first question doesn't).

Epic materials are for the best things in the game: every building's **final level**, the **relay upgrades**, and later the Dyson Swarm, whose upgrade will take all three.

### Moving things between worlds

Launch Pads send rockets of supplies along routes, transmitters beam power to receivers on other worlds, and colony rockets found new bases. A cargo route needs somewhere to land at the other end: a **Landing Pad** (or a Launch Pad). Each world can stand on its own, so trade is never needed to build a world, though it's often worth it. The one place it's needed is the Relay Network, whose relays are built from silicon, carbon and argon shipped to the Moon from Mercury, Venus and Mars (and epics found by a rocket from one world can be shipped to another).

Every pad has **one bay**, at every level. You see each rocket go: the bay's doors slide open under the deck, a lift brings the rocket up out of its shaft, it fires and climbs away, the lift sinks back and the doors close. A Launch Pad's level sets how many rockets it has out at once, and they take turns in the bay, one at a time. A rocket arriving comes down onto the pad as the doors open and the lift rises to meet it, sinks into the shaft to unload, then rises again and flies home.

Plan around:
- **Transfer windows.** The worlds go round the Sun at different speeds, so each pair is only lined up some of the time (about 58%). Beams and rockets only work while the window is open (or by way of the Transfer Relay, at a price); the map's **Trade** tab shows when each one opens and closes.
- **Distance.** A beam loses more the further it goes: 58% of the power arrives at the next world out, down to about a third three worlds away (the Helios Array and Phased Arrays improve this). Rockets burn fuel for every load, more for longer trips.
- **Transit loss.** Ice, water, fuel and helium-3 partly boil away on the way: 10% for each step between worlds (less with Composite Tanks).

### Keeping a base running

Buildings slowly wear out, and on the harder worlds a base can fall apart if it's neglected:
- **Wear:** every building slowly wears down: very slowly on the Moon (about 200 hours of game time from new to collapsing), faster on the other worlds, and four times as fast in a Mars dust storm, faster the more an overheated Mercury base has slowed (up to four times), and up to three times in a sinking Venus city. A worn building works less well, and one that wears right down collapses and is lost. Great projects never collapse.
- **Nothing repairs itself, and nothing is paid automatically.** Tap a worn building and **Repair** it: it costs metal (never less than 1), and it's only offered once a building is below 95%. The HUD shows how many buildings need repair (in red once one is close to collapsing). Once a base is established you can build a **Drone Bay** of maintenance drones, which fly out and repair the most worn buildings first, paying the metal as they go (it holds 2 drones, plus 1 per upgrade); it's your choice to build one.
- **Power:** a shortage doesn't damage anything, but buildings without power stop. Tap the power or battery reading on the HUD for the full picture: what's making power and what's using it, the batteries (and how long until they're full or empty), and how the night will go.

### How the 3D models are made

Every building and the scenery are built by Python scripts in `tools/models/`, using Blender's Python module (`bpy`). There are no hand-made model files. The buildings (`sb.py` and the `sb_*.py` scripts) are round and symmetrical, streamlined rather than strutted, each with its own size and its own colours, standing straight on the ground, and every part joined to the building: what a building does shows in its shape (a bore's spiral flutes and ore chutes, a smelter's glowing troughs, a Launch Pad's propellant spheres and floodlight masts). Each level has its own look. Each world's ground (craters, dunes, cliffs, salt spots, ice) and sky are generated by `scenery.py`, Venus's floating platform by `venus.py`; Earth and Jupiter use NASA's real maps (public domain, see `tools/models/nasa/SOURCE.txt`). The game draws them with [Filament](https://github.com/google/filament).

The Solar System map's planets and moons are made by `map_sprites.py` from real maps of each one, simplified into a few bold colours and lit in the same cartoon style (map credits in `tools/models/maps/SOURCE.txt`: Solar System Scope under CC BY 4.0, NASA, Steve Albers and Björn Jónsson), and its project icons (Relay satellite, Dyson collectors, fusion torch ship, starship) by `map_icons.py`. The little 3D icons on the game's screens (materials, research, power and so on) and the building pictures in the Build tray are rendered by `ui_icons.py` in the same style.

The game's lettering is [Chakra Petch](https://github.com/m4rc1e/Chakra-Petch) (SIL Open Font License; the licence is in `app/src/main/assets/licenses/`).

Venus's clouds aren't models: they're a real volume, drawn by a shader (`VenusClouds.kt`) that marches each pixel's view ray through a block of 3D cloud noise below the city and lights it with the Sun and the sky. The phone compiles the shader the first time you visit Venus (in the background) and keeps it. `venus_clouds.py` makes the noise and runs the same steps for the scene previews.

```bash
python3 -m venv venv && venv/bin/pip install bpy numpy pillow
venv/bin/python tools/models/build_models.py --env                 # every model -> app/src/main/assets/game/models
venv/bin/python tools/models/build_models.py --only drill --preview drill.png --no-export   # a preview render
venv/bin/python tools/models/build_models.py --scene venus --scene-dir previews              # a world's scene, as the game shows it
```

Parts named `spin_*` (drills, dishes, fans, beacons) spin in the game, `sun_*` parts (solar panels) turn to face the sun, and `roll_*`, `bob_*` and `swing_*` parts roll, plunge and swing. The Assembler's arms (`arm_*`, `elbow_*`, `wrist_*`) carry, in each arm's glTF extras, the joint angles that put its gripper on its rack and on the turntable (`assembler_reach.py` works them out), and a `held_*` part it shows while carrying one.

Without a phone, `scene_preview.py` draws a world and its buildings the way the game lights them (WebGL in the bundled Chromium: same models, sun, ambient light, exposure and tone mapping), and `building_frames.py` renders a building's moving parts frame by frame as the game moves them, to check for parts that pass through each other or float. `moon_regolith.py` recolours the Moon's ground, `solar_struts.py` holds the Solar Array's panels on, `fix_gaps.py` puts a stem under any turning part left hanging in the air, `fix_bore.py` makes the Regolith Bore's auger two solid helical blades fixed to its shaft, and `fix_icedrill.py` gives the Ice Miner's drill a borehole to plunge into. A pad's `bay_*`, `door_*` and `lift_*` parts are its bay, doors and lift, and the rocket's `plume` its exhaust. `tools/models/pad_show.py --out DIR` renders a video of the pads at work with the game's own timings. `--env-only --only terrain_mars sky_mars` rebuilds just some of the scenery.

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
d: eq a = −ω²x | a :: acceleration | ω :: angular frequency | x :: displacement
                                   the fact's animated diagram (see below), or instead…
img: shm.gif                       …a hand-drawn one from assets/packs/images

q: An oscillator has A = 0.050 m and ω = 10 rad s⁻¹. What is its maximum speed (in m s⁻¹)?
= 0.5                              accepted answer (add more "=" lines for alternatives)
tol: 2%                            numbers: allowed error (optional)
calc                               show the calculator
tier: exam                         optional: core (default), exam, or stretch (A*), see below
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

- Keep facts small: one idea, **at most 40 words**. Every fact needs a diagram (`d:` or `img:`). The build refuses anything else; `--draft` relaxes these two checks while you're writing.
- Lines starting with spaces continue the line above. `\n` starts a new line in the card.
- In a written question, `{a | b | c}` lists the key words or phrases for that point. Every word of a phrase has to appear in the answer. A `*` at the end of a word matches anything starting with it, e.g. `collid*` matches *collide*, *collides* and *collision*. The unit tests (`./gradlew testDebugUnitTest`) check that every model answer gets full marks from its own mark scheme, so run them after editing.
- `f: v = u + at` under a Physics or Maths question shows that formula (in a "From the formula sheet" box) under the question, in every version. `vf:` does the same for just the version it follows (put it after that version's answers), for when versions need different formulas. The text must be copied exactly from a line of the subject's sheet in `tools/formulas/` (`h556.txt`, `h640.txt`, one formula per line); the build refuses anything else.
- `strict` on a typed question turns off spelling tolerance (for when a near miss is a different word).
- Questions belong to the nearest fact above them.
- No question is worth more than **4 marks** (the build refuses more).
- `tier:` sets how hard a question is. **core** (the default) covers facts and definitions. **exam** questions only come up once you've got every core question in that topic right at least once. **stretch** (A\*) questions only come up once you've got every exam question in the topic right at least once. `tier: stretch` on a fact makes it a stretch fact (the extra knowledge stretch questions need), which only comes up with them.
- `alt:` after a question gives it another version: the same kind of question, testing the same thing at the same difficulty, with its own answers (or options, or mark points), `model:` and `x:`. The app shows the next version each time the card comes back. `tier`, `calc` and `strict` apply to every version. The build checks each version like a question of its own, and refuses two versions with the same wording.

### Maths skills (s:)

A skill is written in a topic like this (all of it is in `tools/skills.py`):

```
s: Power rule                                   the skill's name
let: a = nz(-9, 9)                              random values, in order: rint(lo, hi), nz(lo, hi) (not 0), pick(...), F(p, q) fractions
let: n = rint(2, 8)
where: a != n                                   optional: draw again unless this holds
q: Differentiate y = {term(a, 'x', n)}.          the question; {...} is worked out (term, poly, c, s, sc, br, num write things tidily)
dg: graph -3 3 -5 5; plot {a}x^2; ...            optional diagram, with {...} too (see below)
step: Multiply by the power: {a} × {n} = [{a*n}]
step: Take one off the power: {n} − 1 = [{n-1}]
a: dy/dx = [{term(a*n, 'x', n-1)}]               the answer, laid out as it's written, with boxes in [ ]
slip: {term(a, 'x', n-1)} :: You took one off the power but didn't multiply by it.
x: Multiply by the power, then take one off it.
```

Each `step:` is a mark in the mark scheme (shown only after answering; there are no worked examples or filled-in steps): `step: M1 | ...` (a method mark, the default), `A1 |`, `B1 |`, or `- |` for working with no mark of its own; `or:` lines after a step give other methods an examiner accepts for that mark. `a:` is the answer line the student types on, worth one more mark (A1, or B1 if no step has a mark); at most 4 marks in all. The full guide for writing Maths questions is `tools/MATHS_SKILLS.md`. A box is `[answer]` or `[answer ; options]`: `exact` (no decimals), `3sf` or `2dp` (rounded answers accepted), `tol 1%`, or `choose a|b` (one of a few words or signs, typed). A box with a letter in its answer takes an expression, checked by working both out at several values; otherwise a number. `tier:`, `f:`, `calc` and `x:` work as for other questions. `build_packs.py` builds each skill into up to 60 different versions and checks every one: every box must read as maths (with the same reader the app uses), no slip may equal the answer, and every diagram must draw. Numbers that don't work (a division by 0) are drawn again.

A question diagram (`dg:`) is a list of commands separated by `;`: `graph x0 x1 y0 y1 [grid]` (axes) or `space x0 x1 y0 y1` (no axes, equal scales), `plot f(x) [dash] [accent]`, `point x y ["P"] [open]`, `line x0 y0 x1 y1 [dash] [arrow] ["label"]`, `vector`, `tangent f(x) at a`, `normal f(x) at a`, `vline x`, `hline y`, `shade f(x) from a to b`, `polygon x0 y0 x1 y1 ...`, `circle cx cy r`, `label x y "text"`. Preview one with `python3 tools/diagrams.py '<description>' out.png`.

### Diagrams

Most diagrams come from a one-line `d:` description, drawn by `tools/templates.py` when you run `build_packs.py` (into `assets/packs/images/t/`, named by a hash of the line, so only new or changed ones are redrawn). Each is complete in its first frame, then a highlight walks through its parts in order:

| `d:` line | Draws |
|---|---|
| `flow A \| B \| C` | boxes joined by arrows, with a dot travelling along them |
| `cycle A \| B \| C \| D` | boxes round a loop |
| `eq F = ma \| F :: force \| m :: mass` | an equation; each symbol lights up with its meaning |
| `vs Left \| a \| b \|\| Right \| c \| d` | two columns compared row by row |
| `list First \| Second :: detail` | numbered key points |
| `tree Root \| Child \| Child` | a root with branches |
| `stack Top :: detail \| Middle \| Bottom` | layers, top to bottom |
| `term Idea \| point \| point` | a key idea with linked points |
| `code x = 0\nx = x + 1 @ 1 2 2` | code, stepping through the lines in the order given |
| `grid A ; B \| 0 ; 1` | a table (rows `\|`, cells `;`) |
| `bits 128,64,…,1 = 0,1,…,1` | binary place values adding up |
| `scale A \| B \| C @ left @ right` | an ordered scale |
| `bars Label :: 12 \| Label :: 30 @ unit` | a bar chart |
| `graph x^2 :: y = x² ; pt 1,1 @ -3 3 -1 9 equal @ x @ y` | curves traced by a dot (`equal` keeps the axes to the same scale) |

`Title :: small print` works in any box, and `Heading ## ` at the start adds a heading. Text must be readable on a phone, so the build stops if a diagram's text would be too small: shorten it. Use `abs(…)` or `∣` rather than `|` inside a diagram, because `|` separates its parts.

The hand-drawn diagrams (`img:`) are made with Python and Pillow by `tools/make_diagrams.py`; the drawings are in `tools/diagrams_cs.py`, `diagrams_physics.py` and `diagrams_maths.py`.

```bash
python3 tools/make_diagrams.py              # redraw all of them
python3 tools/make_diagrams.py shm tcpip    # just these
python3 tools/make_diagrams.py --list       # names
python3 tools/render_sheet.py out.png shm   # contact sheet of frames, to check a drawing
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
- If the home screen says **Android stopped the Shorts counter**, Android has switched the accessibility service off (it does this after an app crash, an update, or to save battery). Tap the button to go to Accessibility settings and turn ScrollRevise off and on again. The counter runs in its own process, so a crash elsewhere in the app no longer takes it down; if the app did crash, the home screen shows what happened, with a **Copy** button.
- Still stuck? Open **Detection log**, tap **Copy** and send it to whoever is helping you. It lists each swipe the counter saw and why it did or didn't count it. It only contains layout names and numbers, never text from YouTube.

**Cards are counted but don't pop up**

- Make sure at least one topic is ticked.
- Xiaomi / Redmi / POCO (MIUI/HyperOS): go to App info → Other permissions and allow **Display pop-up windows while running in the background**. Some other brands have a similar setting.

**The on-device AI doesn't seem to do anything**

- Check the **On-device AI** section on the home screen. It should say **Use AI marking** with the switch on. If the download stopped, it shows why (no space, lost connection) and a **Try again** button.
- It only runs on written questions, and only when the keywords didn't already give you full marks.
- **"Invalid flatbuffer" / the download finished instantly (version 0.6.0 only):** 0.6.0 wrongly treated the model as ready as soon as the download started. Install 0.6.1 or newer over it. If the download is still running, it carries on and is checked when it finishes. If you already deleted it, just download it again.
- If the model couldn't load or marking failed, the reason is shown in red under the switch. The card itself says *The AI couldn't check this one* and you keep the keyword marks. It needs a phone with about 12 GB of RAM; on a phone with less, it says so.

**Play Protect blocks the install or the accessibility permission**

- In some countries Google Play Protect blocks APKs that ask for accessibility access. If it does, you can tap through the warning ("More details → Install anyway") or turn Play Protect scanning off while you install.

## Privacy

ScrollRevise only listens to the YouTube app (`com.google.android.youtube`, plus ReVanced builds). It only looks at scroll events and layout IDs, never at text, video titles or anything you type. It uses the internet for one thing only: downloading the AI marking model from Hugging Face (`huggingface.co`), and only if you tap **Download**. Your answers are marked on your phone and are never sent anywhere. Everything, including your progress, stays on your phone.

## How it works (for the curious)

- `ShortsWatcherService` is an accessibility service. When YouTube's full-screen Shorts pager scrolls, `SwipeCounter` works out whether you actually landed on a new video (using item positions, or scroll distance as a fallback). A half-swipe that snaps back doesn't count. `ShortsViewRules` decides which scrolling views are the Shorts pager and which are panels like comments.
- After the randomised number of videos, it opens `RevisionCardActivity`. That's a black full-screen activity in its own task, which pauses YouTube. Finishing it returns you to the Short.
- `ShortsWatcherService` runs in its own process (`:watcher`), with its counters and status in their own files (`WatcherBridge`), so the rest of the app can crash or be closed without Android switching the service off. `App` keeps the last crash in a file for the home screen to show.
- `Scheduler` picks the card. In order: a question or fact you left without finishing; the fact for a question you just got wrong, if you read it a while ago (`Scheduler.RELEARN_AFTER`); the rest of a topic you've started; then due reviews (the most overdue for its gap first) mixed with the next new topic, which gives way as reviews pile up (`Scheduler.BACKLOG`). A fact only counts as seen once you've moved on from it (or had it on screen for a few seconds), so its questions never come up before it. Spacing (`Spacing`) is counted on the card clock (`Settings.cardClock`: how many cards have been shown) in the style of Anki: a quick check, then a gap that grows by each question's own ease when it's right when due, half the gap and a lower ease on a slip; wrong answers in a row wait longer each time (`Spacing.retryGap`: 3, 9, 27, then 40 cards). `PaceTest` (opt-in) measures how fast a student gets on to new material, with one question they can never get right. How well each question is known (`Knowledge`) is the lowest of memory (FSRS's forgetting curve, 500 cards ahead, its stabilities scaled per subject from your answers: `Settings.recallScale`), recent accuracy (`CardProgress.recent`) and practice; sections and subjects turn it into a `Grade` as a ladder of tiers (`Knowledge.TIER_SHARE`: core up to a C, exam to an A, stretch to an A*), each tier averaged by marks. Progress saved by earlier versions, with times, is moved onto the card clock once (`ProgressStore.moveToCardClock`). `CardMasteryTest` and `StuckCardsTest` (opt-in, slow) run a simulated student through all the real cards to check the reviews keep up.
- `AnswerMarker` marks typed and written answers. `Calculator` is the calculator's expression evaluator. Packs are parsed by `PackParser`.
- On-device AI: `ModelStore` downloads the model with Android's `DownloadManager` into the app's own storage (left out of backups). The file only counts as ready once the download manager reports success and its SHA-256 matches; `ModelDownloadReceiver` runs that check as soon as the download finishes. The engine is [PrismML's fork of llama.cpp](https://github.com/PrismML-Eng/llama.cpp) (the only one that runs Bonsai's ternary weights), a trimmed copy of which is in `app/src/main/cpp/llama.cpp` (CPU only; the commit is in `PRISM_COMMIT`), with its `tools/mtmd` for reading pictures. It's built for every ARM generation, and the best version for the phone is picked when it starts. `llm_bridge.cpp` is a small JNI bridge (`LlamaNative`). `Llm` writes the prompt in the model's chat format, and `AiMarker` uses it to mark (`MarkingPrompt`: reasoning off; every missed point in one prompt, one line each, read as each line is written) and for Ask AI (`AskPrompt`: a chat, with the card and the conversation; reasoning on, with a budget in tokens that the bridge enforces by closing the reasoning for the model, and `finishThinking` for Answer now; streamed). `Llm.threads` picks the fast cores, and the speed test (`AiMarker.speedTest`, `Llm.speed`) can choose another number of threads for the phone (`Settings.aiThreads`). Maths skills: `maths/MathExpr` reads and compares expressions, `maths/BoxMarker` marks answer boxes, `maths/Diagram` and `ui/DiagramView` draw question diagrams, `ui/SkillQuestion` is the question with its answer line and mark scheme, and `ui/ScratchPad` the working pad (with full screen, and `picture()` for the AI); a skill's versions travel as `QuestionCard.skillVersions`, picked like other versions. `AskQualityTest` (opt-in, like `MarkingQualityTest`) runs real cards and questions through Ask AI and writes out what it thought and said, to read over. `LlamaBridgeTest` runs the real bridge with a real model on a computer when `LLM_TEST_LIB` and `LLM_TEST_MODEL` are set (the small Bonsai 2 2B is enough to test it).

```
app/src/main/
  assets/packs/                      built-in packs (generated by tools/build_packs.py)
  assets/packs/images/               hand-drawn diagrams (tools/make_diagrams.py)
  assets/packs/images/t/             template diagrams (from the d: lines, by tools/build_packs.py)
  java/com/scrollrevise/app/
    ShortsWatcherService.kt          watches YouTube for Shorts swipes
    RevisionCardActivity.kt          the black card screen
    MainActivity.kt                  home/settings screen
    RevisionTileService.kt           Quick Settings tile
    AppGraph.kt                      wiring + "time for a card?" logic
    detect/                          swipe → new video logic, pager vs panel rules, detection log
    data/                            packs, parser, marking, calculator, spaced repetition, storage, written answer log (Word export)
    ai/                              on-device AI: model download, prompts, the llama.cpp engine (native code in app/src/main/cpp)
    game/                            the game: rules (GameEngine), worlds (Worlds), buildings and research (GameData), rewards, save
    game/render/                     the 3D view (Filament), including Venus's volumetric clouds
    game/ui/                         the game's screens: HUD, build tray, tech tree, building cards, map, Study panel
    ui/                              Compose screens (cards, calculator, home) and theme
app/src/test/                        unit tests (including checks on every built-in card)
tools/content/                       the built-in subjects, in the easy-to-edit text format
tools/models/                        Blender scripts that build the game's 3D models
tools/build_packs.py                 text format → pack JSON
tools/templates.py                   the d: diagram templates
tools/make_diagrams.py               draws the hand-drawn diagrams (diagrams_*.py, diagramkit.py)
```

## Building from source

Needs JDK 17+ and the Android SDK (Android Studio includes both), with the NDK (29.0.14206865) and CMake (3.31.6) for the on-device AI engine: Android Studio's SDK Manager installs them, or `sdkmanager "ndk;29.0.14206865" "cmake;3.31.6"`.

```bash
cd scroll-revise
./gradlew testDebugUnitTest assembleRelease
# APK: app/build/outputs/apk/release/app-release.apk
```

Or open the `scroll-revise` folder in Android Studio and press Run with your phone plugged in (USB debugging on).

Min Android version: 8.0 (API 26). Animated diagrams need Android 9+; older phones show each diagram's first frame. The APK is about 349 MB: about 138 MB of diagrams, 175 MB of 3D scenery, buildings and asteroids for the game (each world's ground is a detailed 4096 × 4096 texture, and each asteroid comes in four shapes with the pieces it breaks into), about 13 MB for the on-device AI engine and 16 MB for the 3D engine (including the compiler for Venus's cloud shader). The AI model itself is a separate download (0.95 to 5.9 GB, by size), only if you want it. It only runs on 64-bit ARM phones, which is nearly every phone from the last several years.
