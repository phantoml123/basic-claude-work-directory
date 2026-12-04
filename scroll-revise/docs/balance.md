# Game balance

The game's numbers live in `app/src/main/java/com/scrollrevise/app/game/` (`GameData.kt` for buildings, research, network research and the Relay Network; `Worlds.kt` for each world; `Rewards.kt` for what answers earn). They're tuned with a simulator, `BalanceSim`, which plays the real game rules (`GameEngine`) with model players who revise in sessions. `BalanceTest` checks the targets below and writes the full report to `app/build/balance-report.md`:

```bash
./gradlew testDebugUnitTest --tests '*BalanceTest*'          # every player (about 7 minutes on 4 cores)
BALANCE_PROFILE=0,10 ./gradlew testDebugUnitTest --tests '*BalanceQuickTest*'   # just some, for tuning
```

## Principles

- **Revision is fixed by the cards.** Nothing in the game changes what an answer earns or what anything costs in research: no research labs that multiply research, no discounts. Everything the game offers helps the bases instead (production, power, wear, materials, drones, rockets). So the only way to go faster is to revise more, and better.
- **Guessing earns nothing** (see `Rewards.kt`): a wrong multiple choice answer, and multiple choice while recent answers are at about chance level, pay nothing. There is no timer: an answer counts however quickly it comes.
- **One subject per world, never twice in a row**: the Moon takes all three, then Mercury (Physics), Venus (Maths), Mars (Computer Science).
- **The other subjects finish earlier worlds.** A world's great project opens the next world before the world is complete; its leftover techs and its network research (in its own subject) are what the other subjects go on. It's a small edge (the bases run better), never a requirement.
- **Every world stands on its own; the Relay Network brings them together.** No world needs trade to be built. The Relay is the one place it's needed: its three relays (one per subject, launched from the Moon's Mass Driver in order: the Asteroid Tracker, the Transfer Relay, the Weather Relay) each need silicon, carbon or argon, which only Mercury, Venus or Mars makes, shipped to the Moon by cargo route. They open as soon as the Mass Driver is finished, so they go up alongside the later worlds, each once its rare material is coming in and it's been saved up for.
- **No way of playing is far better than the rest**, but they all work.

## Materials, energy and each world's character

Research isn't the only thing that holds you back. Materials and energy are slow enough that you plan for them too:
the bases only run while the game is open (there's no catching up on time away), production is slowed per world and per
material (`GameEngine.FLOW_RATES`), every building draws power to run (a machine that makes materials draws it at the
square root of its slowed pace), and an upgrade's or another copy's materials grow faster than its research, so a bigger
base keeps needing more materials too. Supply crates (every ten right answers) bring a set amount, so revising brings
materials as well; later the base's own production takes over. Research prices are untouched.

Difficulty goes up after the Moon, but not just by having less of everything: each world presses in its own way, and
some are richer than the Moon in materials or power.

| World | Materials | Energy | Its own challenge | Where your effort goes |
|---|---|---|---|---|
| **Moon** (easiest) | moderate: regolith easy, metal moderate | moderate: the long night needs some batteries | none really; gentle wear | mostly progress, a little of everything (it teaches the loops) |
| **Mercury** | rich: metal and regolith | rich: strong sun, fission | heat: everything makes heat, and overheating slows the whole base | heat (radiators, molten salt), not mining |
| **Venus** | carbon plentiful (from the air), regolith scarce (dredge only), metal moderate | good by day, long nights | weight and lift: every building weighs, so growth costs lift | lift, and regolith |
| **Mars** (hardest) | moderate | poor: weak sun, dust storms cut solar to a tenth | storms: wear, blackouts, preparing in time | power (fuel cells, batteries, beams in), repairs, storm planning |
| **Relay Network** | needs every world's materials | – | logistics: shipping the rare materials to the Moon; then asteroids to mine | trade and planning across worlds |

How hard a world is shows in where its research goes (the simulator splits it into progress: techs, the great project
and network research; the material economy: producers, drones, storage, labs; energy: generators and batteries; the
world's own challenge: radiators, lift, repairs; and logistics), in how much production a purchase's materials take
against the revision its research takes, and in each world's own pressure (heat, sinking, power cuts, storm damage).
How often you're short of something isn't a good measure on its own: you can always be short if you never invest in
making it.

## Targets (the main player)

| What | Target |
|---|---|
| First building | within 4 minutes |
| This version (the Moon to the Relay Network) | 150–230 h of revision (about 12,000 cards). This part of the game is planned to be a third of the way to an A* in every subject, about 37,000 cards (see below), so this version is about a third of that: the rest will be new content, not slower progress |
| Each world | 28–55 h |
| The Relay Network | the first relay up before Mars is finished; 3–40 h left after Mars |
| Research spent per subject | 28–39% each |
| Other subjects while on a one-subject world | 18–45% of research (the network, and saving for the next relay) |
| Something new | never four empty hours in a row, at most three runs of three, 2.5 or more an hour on average |
| Short of power | Moon and Mercury under 12%; Venus under 15% (its long nights run on batteries alone, so some go short, but less than Mars: lift is its problem); Mars under 30% (its power is the hard part) |
| Mercury overheated | under 15% of the time (a careful player keeps it rare by building radiators: that's where Mercury's challenge goes) |
| Venus sinking | under 10% of the time (likewise, lift cells) |
| Research on progress (techs, great project, network) | Moon ~70%, Mercury ~60%, Venus ~55%, Mars ~50% |
| Research on the material economy | Moon ~15%, Mercury ~8%, Venus ~20%, Mars ~12% |
| Research on energy | Moon ~10%, Mercury ~5%, Venus ~10%, Mars ~25% |
| Research on the world's own challenge | Moon ~5%, Mercury ~25% (heat), Venus ~15% (lift), Mars ~13% (storms, repairs) |
| Production for a purchase's materials, per revision for its research | Moon ~0.5×, Mercury ~0.6× (rich), Venus ~1×, Mars ~1× |
| Waiting for materials with the research in hand | usually under 10 minutes; never stuck (no 10 hours without progress) |
| Buildings lost | 15 or fewer (even a careful player can lose a few on Mars) |

It should be hard even for a player who plays well: the Moon gentle, then each world pressing in its own way, so a good player keeps investing in radiators, lift, power and production rather than only racing the research. No other way of playing may be much faster than the main player (under 0.85 times its revision; ignoring the network research, which is less revision in all, under 0.75), since anything that is would be an exploit. Ways that are plainly worse don't have to keep up: they can be much slower or not finish at all. Never repairing has to cost (it loses more than 20 buildings and finishes later, or not at all). A keen player is faster than the main one by at least 15%, one finding it hard is slower but still finishes, and revising every subject evenly (whatever the game needs) still finishes.

## The model players

Each answers cards at a steady pace with a set accuracy, in two 25-minute sessions a day (the bases only run during the sessions: nothing happens while they're away). 20% of cards are new facts (3 research); 15% of questions are practice that isn't due yet (40% reward); a wrong typed or written answer earns 2 and a wrong multiple choice answer nothing.

The simulated player behaves sensibly but isn't perfect: it builds one of anything new, researches what it can afford cheapest first (saving for the newest world's next goal, research and materials), keeps power ahead of demand and batteries big enough for the night (or a dust storm), builds or upgrades whichever gives more per research (at level 3 picking the power-saving specialisation when power is short, the lighter one when Venus is sinking, otherwise whichever does more), keeps Venus afloat, sheds Mercury's heat (researching Radiator Fins as soon as the base runs hot), repairs (by hand, then with a Drone Bay of maintenance drones, researched as soon as buildings start wearing out), pauses a refinery when it needs to save up what that refinery uses, adds storage when the next thing it wants won't fit, uses cargo routes and beams when it would otherwise be stuck, ships the Relay's silicon, carbon and argon to the Moon (building a Silicon Works or a Launch Pad first if it has to) while it builds up the newer worlds, saves for the next relay once the world making its rare material has finished its great project (its network share goes there first), and once the Asteroid Tracker is up, sends a rocket after every asteroid it can reach while keeping fuel back for its routes, then mines it (all three answers right as often as its accuracy allows: about 42% of the time at 75%). It fabricates with the Olympus AI whenever it's charged. It doesn't fold the arrays or call the drones home before a dust storm, so it takes the storm fronts' damage (the Weather Relay comes after Mars). A player revising every subject evenly keeps the newest world's subject for the newest world's research.

| Player | Cards/min | Right | How it plays |
|---|---|---|---|
| Main | 1.3 | 75% | revises what the next thing needs; about 30% goes on finishing earlier worlds |
| Keen | 1.6 | 90% | as main |
| Finding it hard | 1.0 | 60% | as main |
| All three evenly | 1.3 | 75% | revises the three subjects equally, whatever the game needs |
| Spams cheap buildings | 1.3 | 75% | builds more copies, never upgrades |
| Only upgrades | 1.3 | 75% | upgrades what it has, never builds a second |
| Rushes the great projects | 1.3 | 75% | only what the great project needs |
| Research Labs first | 1.3 | 75% | labs (production) whenever it can |
| Trades whenever it could help | 1.3 | 75% | routes and beams at every chance |
| Never repairs | 1.3 | 75% | no repairs, no Drone Bay (expected to fall apart) |
| Ignores network research | 1.3 | 75% | only the newest world's subject |
| Half on the network | 1.3 | 75% | half its revision finishing earlier worlds |
| Puts a lot into drills | 1.3 | 75% | keeps adding and upgrading Regolith Bores ahead of everything but the next tech |

## Results (current numbers)

| Player | This version | Moon | Mercury | Venus | Mars | Relay Network (after Mars) | Vs main | Buildings lost | Hand repairs |
|---|---|---|---|---|---|---|---|---|---|
| Main | 160 h (12,470 cards, 192 days) | 42.9 h | 34.3 h | 32.9 h | 38.4 h | 9.4 h | 1.00 | 11 | 182 |
| Keen | 120 h (11,543 cards, 144 days) | 28.6 h | 29.6 h | 27.3 h | 25.8 h | 7.8 h | 0.75 | 0 | 203 |
| Finding it hard | 290 h (17,391 cards, 348 days) | 65.1 h | 73.8 h | 65.7 h | 70.0 h | 14.3 h | 1.81 | 41 | 289 |
| All three evenly | 258 h (20,109 cards, 309 days) | 61.7 h | 74.1 h | 40.7 h | 69.7 h | 10.8 h | 1.61 | 0 | 381 |
| Spams cheap buildings | didn't finish (stuck after 116 h) | 68.0 h | – | – | – | – | – | 0 | 16 |
| Only upgrades | didn't finish (stuck after 62 h) | – | – | – | – | – | – | 0 | 0 |
| Rushes the great projects | 160 h (12,464 cards, 192 days) | 42.6 h | 38.4 h | 38.7 h | 24.7 h | 9.6 h | 1.00 | 2 | 126 |
| Research Labs first | didn't finish (stuck after 226 h, on the last relay) | 42.9 h | 34.3 h | 32.9 h | 38.4 h | – | – | 11 | 443 |
| Trades whenever it could help | 167 h (13,060 cards, 201 days) | 42.9 h | 34.3 h | 33.4 h | 39.3 h | 15.5 h | 1.05 | 18 | 207 |
| Never repairs | didn't finish (stuck after 287 h) | 42.8 h | 37.5 h | 37.1 h | 84.7 h | – | – | 501 | 0 |
| Ignores network research | didn't finish (stuck after 177 h) | 48.5 h | 39.2 h | 40.3 h | – | – | – | 42 | 379 |
| Half on the network | 172 h (13,417 cards, 206 days) | 42.9 h | 43.3 h | 42.3 h | 32.4 h | 8.3 h | 1.08 | 1 | 200 |
| Puts a lot into drills | 200 h (15,584 cards, 240 days) | 43.0 h | 54.3 h | 37.2 h | 54.4 h | 8.5 h | 1.25 | 3 | 310 |

The main player meets every target above, every world between 33 and 43 hours, the relays going up alongside the worlds, and 11 buildings lost (10 of them on Mars). A player who struggles (60% right) still finishes, but every world is a long fight (65 to 74 hours each, 41 buildings lost). Putting a lot into drills (a real player's way of playing) finishes a quarter behind. Plainly worse ways of playing get stuck, which is allowed: one that never upgrades or one that never builds a second of anything can't make the Moon's Mass Driver, one that ignores the network research runs out of power on Mars, and one that never repairs falls apart. Building Research Labs first gets as far as the main player and then stalls on the last relay (worth watching: see below).

## How much revision an A* in every subject takes

The game is planned to end with an A* in every subject, as the app grades it (see the README): each question's
knowledge is the lowest of its memory (the chance of a right answer 500 cards from now, learnt per subject from your
own answers), its recent accuracy and its practice (six answers for full marks); each subject's grade is a ladder of
its tiers, the core up to a C, the exam questions to an A and the stretch questions to an A*. Measured with the real
cards and the real scheduler (`CardMasteryTest`, run with `MASTERY=1`); gaps are counted in cards, so this is a number
of cards whatever the daily pace, and the hours are those cards at each student's speed. 6,415 questions:

| Student | An A* in every subject | A third of the way | Grades a third of the way | Grades after this version (12,470 cards) |
|---|---|---|---|---|
| Main (1.3 cards a minute, about 75% right at first) | 111,000 cards: 1,423 h at 1.3 a minute (about 800 h timed by kind of card, 625 h at the tester's pace: see below) | 37,000 cards: 474 h | CS E (42%), Physics U (28%), Maths E (43%) | CS U (15%), Physics U (9%), Maths U (17%) |
| Keen (1.6 cards a minute, about 90% right at first) | 81,000 cards: 844 h | 27,000 cards: 281 h | CS E (41%), Physics U (30%), Maths E (44%) | CS U (20%), Physics U (14%), Maths U (23%) |

**How long those cards really take.** The hours above are the cards at one flat pace (1.3 a minute, 46 s each). The
cards aren't all alike, so `CardMasteryTest` also times each one by what it is: reading at about 200 words a minute (a
few seconds more for a picture), then answering (a tap; a short typed answer, longer with the calculator; or about a
sentence a mark for a written answer, then the AI marking it), then the result, and the explanation when it was wrong.
For the main student's 111,000 cards:

| Kind of card | Share of the cards | Share of the time | Each |
|---|---|---|---|
| Multiple choice | 38% | 28% | 19 s |
| Typed | 23% | 17% | 20 s |
| Typed, with the calculator | 13% | 21% | 42 s |
| Written | 8% | 25% | 78 s |
| New facts | 3% | 2% | 19 s |
| Facts again (after a wrong answer) | 14% | 6% | 12 s |

That's 26 s a card, **about 800 hours** to an A* everywhere. The one real measurement so far agrees it's nearer that
than 1,400: the tester's balance log (app 0.12.0) had 52 cards in 18.4 minutes of revising, 21 s a card, about 5½
hours into their revision, where the timing above gives 27 s; scaled to that, it's **about 625 hours**. (That's a short
sample, early on, and the timer then stopped after 90 s without a touch, so the real figure is if anything a little
more.) So an A* in every subject is about 111,000 cards and somewhere around 600 to 800 hours of revision.

What it shows:

- **The revision sets the length; the game will be made to fit it, not the other way round.** Nothing in the revision
  was cut to fit the game. The game is meant to end at an A* in everything, with this part (the Moon to the Relay
  Network) a third of the way: about 37,000 cards (470 hours) for the main player. This version is 12,470 cards, so it
  is about a third of that third; the rest of the way will be new content.
- **Physics takes longest:** it has the most questions (2,341 against about 2,000), so it's the last to an A*.
- **Grades climb slowly, then quickly:** a third of the way through the cards the grades are still around U to E,
  because most questions are only partly known; they rise fast at the end as the last questions settle and every tier
  fills in.
- **No question is ever left for good:** the longest gap is 20,000 cards. A shorter cap (4,000 was tried) makes an A*
  everywhere impossible: keeping thousands of known questions costs (questions / longest gap) reviews per card, so
  keeping what's known would leave no room to learn the rest (that measurement stalled at about 55%).
- The reviews keep up throughout: never more than about 40 waiting, usually 25.

## What changed while tuning, and why

1. **Later worlds went faster and faster**, because research multipliers (labs, techs) piled up. All research multipliers and discounts are gone (they let the game ask for less revision); each world is priced to be a full chapter instead.
2. **Ignoring the network was the fastest way to play** (145 h against 177 h), because each world only waits on research in its own subject. A bonus for mixing subjects was tried and dropped (it punished players who only go for what the game needs). Instead a world's great project opens the next world before the world is finished, the network research is finite (6 levels a line, so a world reaches 100%), and finishing earlier worlds is what the other subjects go on. Ignoring it is now less revision in all and only a little faster.
3. **The Relay Network was one long job at the end.** It became seven smaller relays with small bonuses each, and then (at the player's request) three relays that each give you something new to do: the **Comet Watch** (catch passing comets from any world), the **Transfer Relay** (send cargo and beams round the Sun when the window's shut, paying for the longer trip) and the **Weather Relay** (storm warnings). Each is a bigger job than one of the seven, so on its own the phase had dry spells while saving up; catching comets filled them (see 9 for what replaced it).
4. **Some ways of playing never finished**: spamming cheap buildings spent every bit of regolith, so the 9 × 9 survey (300 regolith) never came; a base that never repaired fell apart. The simulated player now saves materials for its next goal (when they fit in storage), and (at the time) working buildings with their upkeep paid mended most everyday wear themselves; see 7 for what replaced that.
5. **Venus took too long** next to the others; its research prices are 20% lower (it also has three more techs than at first, so the world is no smaller).
6. **Mars storms got teeth.** Storms now come at irregular times, and a storm's front damages drones caught out flying and scours open Solar Arrays (1.2% of their condition), so the Weather Relay's warning is worth having. At 3% a storm, a player who never repairs saw Mars take 146 h; 1.2% keeps it a nuisance rather than a wreck.
7. **Upkeep is gone.** Buildings used to take metal every hour for upkeep, and working buildings with it paid mended most everyday wear themselves. Now nothing is paid automatically and nothing mends itself: buildings wear at their world's rate and you repair them, for metal, when you choose (or build a Maintenance Hub). Repairs are never free (always at least 1 metal) and only offered below 95%. The Moon's wear was halved (about 200 hours of game time from new to collapse) so it stays the gentle world. The main player now does about four repairs per hour of revision, and its time barely changed (180 h). The player who trades for everything stopped falling into its collapse loop on Mars (183 h, from 376 h). Specialisations that used to cut upkeep now cut wear.

8. **Materials and energy were never what you waited for.** Production was about a hundred times what the bases spent, and time away was caught up. Now the bases only run while the game is open, every material flows at its world's own rate (`GameEngine.FLOW_RATES`), buildings draw two to three times their listed power (a producer at the square root of its slowed pace), and an upgrade's or another copy's materials grow faster than its research (`MATERIAL_STEP` 1.3, `MATERIAL_COPY` 1.2). Research prices are untouched. Each world got its own character rather than one difficulty slider (the table above), and how short you are of something stopped being the measure: the simulator reports where each world's research effort goes and how much production a purchase's materials take against the revision its research takes. A Mercury power death spiral (machines drawing full power at slowed rates) is what led to the square-root rule.
9. **The relays moved into the middle of the game, and comets became asteroids.** The relays open with the Mass Driver and go up in order, each once its world's rare material is coming in, so the Relay Network is no longer one long job at the end. The Comet Watch became the **Asteroid Tracker**: you mine each asteroid with three right answers in its subject, and asteroids are the only source of the epic materials (Axiomite, Quantium, Logicite) that pay for every building's final level and the relay upgrades. The simulated player had to learn to ship a relay's rare material to the Moon while building up a later world: before that, the Tracker sat waiting on silicon for over 30 hours.

10. **It was too easy for a player who plays well.** With Mercury's heat, Venus's lift and Mars's power, the simulated player built what it needed ahead of time and hardly ever overheated, sank or lost power. The Sun's heat is now 2.5 times and every building on Venus weighs twice as much (`SUN_HEAT`, `WEIGHT`), Mars buildings draw 2.6 times their listed power, and every material flows at 85% of what it did. The main player now takes about 169 h, a keen one 120 h; a good player can lose a few buildings on Mars, and one who struggles loses many. Heat and lift still mostly cost research (radiators, lift cells) rather than catching a careful player out: Mars's power and the scarcer materials are what bite. Pushed further (Mars at 2.8 times its power, materials at 80%), even the keen player fell into a power spiral on Mars and got stuck, so that's past "hard but not impossible".

11. **The simulated player was getting in its own way.** Its rule for saving up research for the next goal also applied to buying that goal, so every tech waited for twice its price: the Moon sat for 20 to 26 hours with its techs unbought while research went on growth instead. Fixing that showed what the old rule had been hiding: the player never used a refinery's Force switch (so Assemblers sat idle with metal under the reserve and nothing needing components could be built), kept growing power for a bigger night than it had while saving up for a great project, shipped Mercury's fuel to the Moon while Mercury's Helios Array was waiting for it, never started making a material nobody had (platinum), and held back power and Lift Cells to save research while the base went dark or sank. Each is now what a player would do: buy the goal when it's affordable and otherwise keep its research back; force a refinery when the goal is short of what it makes; never ship away what a world is saving for; and put power, lift and the first of anything new ahead of saving. The game itself only changed in three numbers: Mercury's buildings draw 1.2 times their listed power (from 1.5), and Mercury's and Venus's research prices are 0.9 times the Moon's (from 1.0 and 0.8), so each subject still pays about a third. The simulator also runs about ten times faster: each kind of building's tech bonus is worked out once per tech instead of thousands of times a tick, so the whole test with 13 players takes under five minutes.

12. **Revision gaps counted in cards, and a longer version.** The scheduler now counts gaps in cards shown, not days, with Anki-style ease (see the README); the simulated student's knowledge grows with every right answer rather than resetting on a slip. With that, this version came out at 130 to 145 hours, so research prices were lengthened (`Pace.LENGTH` 2.5, from 1.65), bringing it to 160 hours with every world 33 to 43 hours. Mars, now 38 hours rather than 35, wears buildings a little slower (0.028 an hour, from 0.04, still with storms four times worse), so a careful player loses about ten there, not thirty. And the simulated player learnt one more thing a player does: when nothing has happened for four hours and the base is badly short of power (under half of what it wants), it switches off whatever is filling stores that are already well stocked, so the power reaches what's needed. Without it, a player revising all three subjects evenly could over-build Mars and sit in the dark for the rest of the game.

13. **Venus had less power than Mars.** Venus's nights (about 6 minutes of its 13-minute day) run on batteries alone, and they held only about half of what a night needed: the simulated player spent a quarter of Venus's research on batteries and still had buildings off for about half of every night, 19 to 25% of the time while building Venus, as often as Mars. Venus is meant to be about lift, so its Batteries tech now makes Battery Banks hold twice as much there. Over six seeds Venus is now short of power about 7% of the time (5 to 12%) against Mars's 16% (11 to 22%), still on about a quarter of its nights, and sinks 7 to 11% of the time.

## Things to watch

- Materials are rarely what you wait for: the simulated player builds production ahead of need. A less careful player will sometimes wait for metal or regolith, especially on Mercury.
- The numbers assume about 1.3 cards a minute (46 s a card). Timing each card by what it is gives about 26 s, and the tester's one measurement 21 s (see "How long those cards really take"), so real play is probably nearer 2.3 to 2.8 cards a minute and every hour here comes out at about half that. The game is paced in cards, not hours, so it isn't changed; but this version is then nearer 80 to 90 hours of revision than 160.
- Building Research Labs first now reaches the end of Mars like the main player but stalls on the last relay; worth a look at how its research is split once the relays start.
- Mars storms now arrive at irregular times, and the front catches drones out (three minutes of repairs, and the load is lost) and scours open arrays. A player who never repairs feels it most.
- The simulator was made about four times faster by indexing the lookups the game makes many times a tick (buildings, techs, worlds and specialisations by id, the researched techs, and the storm timetable, which several simulated players now read at once without waiting on each other). The game on the phone gets the same speed-up.
- Nothing mends itself, so a base left alone wears down: about 200 hours of game time from new to collapse on the Moon, much less on the harsh worlds (Mars storms wear four times as fast, and an overheated Mercury base faster the more it has slowed, up to four times). The HUD shows how many buildings need repair, in red once one is close to collapsing.
- Each relay needs carbon, silicon or argon shipped to the Moon, so Venus, Mercury and Mars each need a Launch Pad (and Mercury a Silicon Works) by then. On a full base that means taking something down to make room; the simulated player does, and the stage's card tells a real player what's missing.
