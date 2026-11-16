# Game balance

The game's numbers live in `app/src/main/java/com/scrollrevise/app/game/` (`GameData.kt` for buildings, research, network research and the Relay Network; `Worlds.kt` for each world; `Rewards.kt` for what answers earn). They're tuned with a simulator, `BalanceSim`, which plays the real game rules (`GameEngine`) with model players who revise in sessions. `BalanceTest` checks the targets below and writes the full report to `app/build/balance-report.md`:

```bash
./gradlew testDebugUnitTest --tests '*BalanceTest*'          # every player (about half an hour)
BALANCE_PROFILE=0,10 ./gradlew testDebugUnitTest --tests '*BalanceQuickTest*'   # just some, for tuning
```

## Principles

- **Revision is fixed by the cards.** Nothing in the game changes what an answer earns or what anything costs in research: no research labs that multiply research, no discounts. Everything the game offers helps the bases instead (production, power, wear, materials, drones, rockets). So the only way to go faster is to revise more, and better.
- **Guessing earns nothing** (see `Rewards.kt`): a wrong multiple choice answer, and multiple choice while recent answers are at about chance level, pay nothing. There is no timer: an answer counts however quickly it comes.
- **One subject per world, never twice in a row**: the Moon takes all three, then Mercury (Physics), Venus (Maths), Mars (Computer Science).
- **The other subjects finish earlier worlds.** A world's great project opens the next world before the world is complete; its leftover techs and its network research (in its own subject) are what the other subjects go on. It's a small edge (the bases run better), never a requirement.
- **Every world stands on its own; the Relay Network brings them together.** No world needs trade to be built. The Relay is the one place it's needed: its three relays (one per subject, built in any order) each need carbon, silicon or argon, which only Venus, Mercury or Mars makes, shipped to the Moon by cargo route.
- **No way of playing is far better than the rest**, but they all work.

## Targets (the main player)

| What | Target |
|---|---|
| First building | within 4 minutes |
| This version (the Moon to the Relay Network) | 150–230 h of revision: about the first third of a game long enough to see every card |
| Each world | 28–55 h |
| The Relay Network | 10–40 h |
| Research spent per subject | 28–39% each |
| Other subjects while on a one-subject world | 18–40% of research |
| Something new | never four empty hours in a row, at most three runs of three, 2.5 or more an hour on average |
| Short of power | under 12% of the time on every world |
| Mercury overheated | under 15% of the time |
| Venus sinking | under 10% of the time |
| Buildings lost | 6 or fewer |

Other ways of playing must finish within 0.85–1.6 times the main player's revision, except two that are allowed to be slower but must still finish: trading for everything (up to 2 times: a base leaning on beamed power struggles whenever the window shuts) and Research Labs first (up to 1.8 times: labs speed up buildings, which the game rarely waits on, never research, so a player who pours research into them is spending revision on nothing that moves the game on). Ignoring the network is less revision in all, so it may finish sooner, but not by much (at least 0.75 times). A keen player is faster than the main one by at least 15%, and one finding it hard is slower but still finishes.

## The model players

Each answers cards at a steady pace with a set accuracy, in two 25-minute sessions a day (the bases run at half speed while they're away, up to the daily catch-up allowance). 20% of cards are new facts (3 research); 15% of questions are practice that isn't due yet (40% reward); a wrong typed or written answer earns 2 and a wrong multiple choice answer nothing.

The simulated player behaves sensibly but isn't perfect: it builds one of anything new, researches what it can afford cheapest first (saving for the newest world's next goal, research and materials), keeps power ahead of demand and batteries big enough for the night (or a dust storm), builds or upgrades whichever gives more per research (at levels 3 and 6 picking the power-saving specialisation when power is short, the lighter one when Venus is sinking, otherwise whichever does more), keeps Venus afloat, repairs (by hand, then with a Maintenance Hub), uses cargo routes and beams when it would otherwise be stuck, ships the Relay's carbon, silicon and argon to the Moon (building a Silicon Works or a Launch Pad first if it has to), starts whichever relay it's nearest to affording, and once the Comet Watch is up, sends a rocket after every comet it can reach while keeping fuel back for its routes. It doesn't fold the arrays or call the drones home before a dust storm, so it takes the storm fronts' damage (the Weather Relay comes after Mars). A player revising every subject evenly keeps the newest world's subject for the newest world's research.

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
| Never repairs | 1.3 | 75% | no repairs, no Maintenance Hub |
| Ignores network research | 1.3 | 75% | only the newest world's subject |
| Half on the network | 1.3 | 75% | half its revision finishing earlier worlds |

## Results (current numbers)

| Player | This version | Moon | Mercury | Venus | Mars | Relay Network | Vs main | Buildings lost |
|---|---|---|---|---|---|---|---|---|
| Main | 178 h (214 days) | 30.5 h | 40.5 h | 37.7 h | 35.0 h | 29.8 h | 1.00 | 0 |
| Keen | 123 h (147 days) | 21.5 h | 27.7 h | 25.0 h | 25.1 h | 21.2 h | 0.69 | 0 |
| Finding it hard | 270 h (324 days) | 48.2 h | 59.8 h | 57.2 h | 56.3 h | 41.3 h | 1.52 | 0 |
| All three evenly | 255 h (306 days) | 36.4 h | 96.3 h | 83.1 h | 0.6 h | 37.5 h | 1.43 | 0 |
| Spams cheap buildings | 185 h (222 days) | 29.0 h | 37.7 h | 41.3 h | 34.1 h | 38.3 h | 1.04 | 0 |
| Only upgrades | 171 h (206 days) | 31.2 h | 36.4 h | 32.6 h | 35.5 h | 35.6 h | 0.96 | 0 |
| Rushes the great projects | 162 h (194 days) | 26.7 h | 34.5 h | 30.0 h | 32.0 h | 32.8 h | 0.91 | 0 |
| Research Labs first | 294 h (353 days) | 37.3 h | 56.0 h | 55.1 h | 70.0 h | 73.9 h | 1.65 | 0 |
| Trades whenever it could help | 280 h (336 days) | 30.5 h | 40.5 h | 37.5 h | 135.5 h | 31.3 h | 1.57 | 580 |
| Never repairs | 246 h (295 days) | 30.3 h | 40.4 h | 41.1 h | 94.8 h | 36.7 h | 1.38 | 282 |
| Ignores network research | 148 h (177 days) | 31.2 h | 30.5 h | 28.3 h | 30.0 h | 26.1 h | 0.83 | 0 |
| Half on the network | 188 h (225 days) | 30.5 h | 41.5 h | 39.0 h | 35.7 h | 35.8 h | 1.05 | 0 |

The main player meets every target above (never four empty hours in a row; at most three runs of three).

## What changed while tuning, and why

1. **Later worlds went faster and faster**, because research multipliers (labs, techs) piled up. All research multipliers and discounts are gone (they let the game ask for less revision); each world is priced to be a full chapter instead.
2. **Ignoring the network was the fastest way to play** (145 h against 177 h), because each world only waits on research in its own subject. A bonus for mixing subjects was tried and dropped (it punished players who only go for what the game needs). Instead a world's great project opens the next world before the world is finished, the network research is finite (6 levels a line, so a world reaches 100%), and finishing earlier worlds is what the other subjects go on. Ignoring it is now less revision in all and only a little faster.
3. **The Relay Network was one long job at the end.** It became seven smaller relays with small bonuses each, and then (at the player's request) three relays that each give you something new to do: the **Comet Watch** (catch passing comets from any world), the **Transfer Relay** (send cargo and beams round the Sun when the window's shut, paying for the longer trip) and the **Weather Relay** (storm warnings). Each is a bigger job than one of the seven, so on its own the phase had dry spells while saving up; catching comets is what fills them now.
6. **Mars storms got teeth.** Storms now come at irregular times, and a storm's front damages drones caught out flying and scours open Solar Arrays (1.2% of their condition), so the Weather Relay's warning is worth having. At 3% a storm, a player who never repairs saw Mars take 146 h; 1.2% keeps it a nuisance rather than a wreck.
4. **Some ways of playing never finished**: spamming cheap buildings spent every bit of regolith, so the 9 × 9 survey (300 regolith) never came; a base that never repaired fell apart. The simulated player now saves materials for its next goal (when they fit in storage), and working buildings with their upkeep paid mend most everyday wear themselves (not storms, heat, acid or meteors).
5. **Venus took too long** next to the others; its research prices are 20% lower (it also has three more techs than at first, so the world is no smaller).

## Things to watch

- Materials are rarely what you wait for: the simulated player builds production ahead of need. A less careful player will sometimes wait for metal or regolith, especially on Mercury.
- The numbers assume about 1.3 cards a minute. If real play is much faster or slower, the hours move with it.
- Mars storms now arrive at irregular times, and the front catches drones out (three minutes of repairs, and the load is lost) and scours open arrays. A player who never repairs feels it most.
- Mars is where bases fall apart: a player who never repairs, or who leans on power beamed from Mercury, can get stuck in a loop of collapses there during dust storms (hundreds of buildings lost, though both still finish). A careful player loses none.
- Each relay needs carbon, silicon or argon shipped to the Moon, so Venus, Mercury and Mars each need a Launch Pad (and Mercury a Silicon Works) by then. On a full base that means taking something down to make room; the simulated player does, and the stage's card tells a real player what's missing.
