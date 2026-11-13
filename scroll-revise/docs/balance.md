# Moon base balance

The game's numbers (costs, rates, rewards) live in `app/src/main/java/com/scrollrevise/app/game/GameData.kt`. They're tuned with a simulator, `BalanceSim`, which plays the real game rules (`GameEngine`) with model players who revise in sessions. `BalanceTest` checks the targets below on every build and writes the full report to `app/build/balance-report.md`:

```bash
./gradlew testDebugUnitTest --tests '*BalanceTest*'
```

## Targets

These targets apply to the first region (the Shackleton crater rim, finished by building all three stages of the Mass Driver).

| What | Target | Why |
|---|---|---|
| First building | within 4 minutes | You see something happen straight away. A new base starts with 20 of each research. |
| Typical player finishes the region | 8–13 h of revision | About two weeks at two 25-minute sessions a day. |
| Keen player | 5–10 h | Better revision should be rewarded, but not wildly. |
| Struggling player | 10–20 h | Still gets there. |
| Something new | every hour, about every 10 minutes on average | Research, a building, an upgrade or a drone. |
| Research spent per subject | 28–39% each | All three subjects are needed about equally. |
| What you wait for | mostly research | Revision drives progress; materials shouldn't be a grind. |
| Short of power | under 8% of the time | The lunar night is a mechanic, not a punishment. |
| One subject only | at least half of that subject's research in 3 h, and progress every hour after | Never a dead end. |
| One subject vs all three | all three clearly faster | Balanced revision is the best choice. |

## The model players

Each player answers cards at a steady pace with a set accuracy. 20% of cards are new facts (3 research); 15% of questions are practice that isn't due yet (40% reward); wrong answers earn 2. Between sessions the base runs at half speed for up to 2 hours.

The simulated player behaves sensibly but isn't perfect:
- builds one of anything it has just unlocked;
- researches whatever it can afford, cheapest first;
- keeps power ahead of demand and batteries big enough for the night;
- builds or upgrades whichever gives more output per research spent;
- adds storage when a goal won't fit;
- sends drones to whatever is in short supply;
- swaps research 3 for 1 only when stuck on a subject it isn't revising.

| Player | Cards/min | Right | Sessions |
|---|---|---|---|
| Typical | 1.3 | 75% | 2 × 25 min a day |
| Keen | 1.6 | 90% | 2 × 25 min |
| Finding it hard | 1.0 | 60% | 2 × 25 min |
| Mostly Shorts | 1.3 | 75% | 1 × 25 min, plus 40 Shorts questions a day |
| One subject only | 1.3 | 75% | 2 × 25 min, one subject |

## Results (current numbers)

| Player | Finishes after | Research spent (Bits / Sparks / Proofs) | Short of power | New things per hour |
|---|---|---|---|---|
| Typical | 10.7 h (13 days) | 36% / 32% / 33% | 1% | 18, 9, 6, 7, 3, 7, 6, 2, 7, 1, 12 |
| Keen | 8.3 h (10 days) | 37% / 33% / 31% | 1% | 23, 9, 8, 11, 7, 9, 2, 13, 2 |
| Finding it hard | 18.0 h (22 days) | 37% / 35% / 29% | 1% | 14, 8, 4, 5, 4, 4, 3, 6, 10, 1, … |
| Mostly Shorts | 4.6 h in the game (11 days) | 36% / 32% / 32% | 3% | 17, 23, 23, 12, 7 |
| Physics only | not in 8.3 h | 18% / 66% / 16% (swapped) | 1% | 20, 6, 6, 5, 3, 1, 4, 5 |
| Computer Science only | not in 8.3 h | 57% / 26% / 17% (swapped) | 23% | 18, 5, 8, 3, 3, 5, 4, 2 |
| Maths only | not in 8.3 h | 28% / 20% / 52% (swapped) | 35% | 15, 11, 10, 6, 7, 6, 4, 4 |

When the typical player gets each research:

| Revision time | Research |
|---|---|
| 0–1 h | Drilling, Ice Prospecting, Survey 5 × 5, Logistics, Solar Power, Sintering, Water Processing, Smelting, Survey 7 × 7, Comms Link, Research Lab |
| 1–2 h | Energy Storage, Cargo Drones |
| 2–3 h | Astronomy, Hot Furnaces, Automation I |
| 3–4 h | Night Shift, Ice Drills, Better Filters, Smart Grid, Learning Theory |
| 4–5 h | Bigger Pods, Diamond Bits |
| 5–6 h | Survey 9 × 9, Drone Swarms, Flight Dynamics |
| 6–7 h | Better Cells, Automation II, Optimised Geometry |
| 7–8 h | Fusion Power |
| 8–9 h | Survey 11 × 11 |
| 9–10 h | Mass Driver, then its three stages |

## What changed while tuning, and why

1. **Spamming beat upgrading.** New buildings were cheaper than upgrades, so a simulated base filled up with 53 battery banks and 16 level-1 drills.
   - Fix: each extra copy of a building now costs 30% more than the last.
   - Fix: a level is worth ×1.8 output for ×2.2 cost, so upgrading competes with building new.
2. **Physics paid for all the infrastructure**, so Physics research was what everyone waited for, and the typical player took 17 h.
   - Fix: infrastructure costs are spread across the subjects.
   - Fix: the biggest late costs were cut (drones rise 25% each instead of 45%; the Mass Driver stages are cheaper).
3. **Nights were brutal**: bases were short of power 24% of the time.
   - Fix: batteries hold three times as much and the night is a little shorter.
   - Fix: Smart Grid (−20% power use) arrives mid-game.
4. **Slow start**: the first building came at 18 minutes.
   - Fix: a new base starts with 20 of each research.
5. **Late-game lull**: an hour could pass with nothing new.
   - Fix: six smaller mid-game researches were added (two per subject).
   - Fix: the endgame needs real amounts of materials, so growing production matters again.
6. **One subject was a dead end**: a Physics-only player ran out of things to do after 3 hours.
   - Fix: research can be swapped 3 for 1. It's never a dead end, but all three subjects are about twice as fast.
7. **Single subjects started with nothing to build** (Computer Science-only couldn't make power at all).
   - Fix: the lander makes a little more power and regolith.
   - Fix: supply crates always include some of every basic resource.

## Things to watch

- Computer Science-only and Maths-only players are short of power for a lot of the time, because power is a Physics branch (they can swap for it). That's intended: it nudges towards revising Physics too.
- Materials are almost never what you're waiting for. The simulated player builds production ahead of need; a less careful player will sometimes wait for metal or helium-3.
- The numbers assume about 1.3 cards a minute. If real play is much faster or slower, the targets move with it, so retune `GameData` and rerun the tests.
