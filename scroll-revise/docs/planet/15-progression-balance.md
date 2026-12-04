# 15. Progression and balance

## What it's for

Each world should take about **35 to 45 hours of revision** (roadmap.md), and every part of that time should have
something interesting to do. This document sets what you're doing when, how long things take, and how it's checked
before you play.

## Time

Real time, only while the game is open, with no speed-up, as now.

| Thing | Takes |
|---|---|
| A satellite strip | 15–20 min |
| A scan | 5–10 min |
| A test drill | 10–20 min |
| A small building | 1–3 min |
| A big building | 5–15 min |
| A great project stage | 1–3 h of delivering and building |
| A road | A few minutes per 100 km |
| A rail line | Longer, and more on rough ground |
| A full lunar day and night | ~3 h of play (1½ h day, 1½ h night) |
| Mercury's day and night | Much longer: ~12 h of play, so the dawn is a slow, visible threat |
| Mars's day | As now |
| A large, good deposit | 10–20 h for one level-1 mine |

## The Moon, hour by hour

| When | What you're doing |
|---|---|
| **First 30 minutes** | Land at Shackleton. Scan the marked ice signal, place solar on the lit rim and the Ice Miner on the floor, then a Water Plant and Regolith Bore. Answer cards for your first research. |
| **30 min – 2 h** | Build the Launch Complex and the first survey satellite, and choose its first strip. Metal comes slowly from regolith. Fuel starts flowing. |
| **2 – 6 h** | Point a metals strip over the maria and scan the strongest signals. The first good ore deposit means the first big decision: where to put the second outpost, and how to link it to the pole (a hopper link at first). |
| **6 – 15 h** | Ore mine and smelter on the maria, and the maria outpost's first two-week night. Components and Assembler. Helium-3 survey. More outposts as research allows. |
| **15 – 30 h** | Rail from pole to maria. Discoveries (platinum, a lava tube). Fusion. Level 3 buildings with titanium. Choose the Mass Driver site near the equator and set it to **Gather here**. |
| **30 – 45 h** | Build the Mass Driver in stages, keeping the network flowing. The Relay Network launches and Mercury opens. |

The other worlds get the same hour-by-hour plan when their detailed pages are written (document 9).

## Room to grow: what fills a world

A whole globe holds far more play than one base did, so a world doesn't have to end when its great project is built.
The **main path** (above) stays at 35 to 45 hours. On top of it, each world gets enough content that staying on is
worth it, and what you do there pays back on the worlds after it. Every item is a new goal or decision, never a new
control.

| Content | What it adds | Per world |
|---|---|---|
| **Regions** | Named areas with their own character (the Moon: south pole, north pole, the near-side maria, the highlands, the far side). Opening each one is a goal: an outpost there, linked to the rest. | 4–6 |
| **Network tiers** | Roads, hopper links, rail, then the mass driver. Each tier carries more; upgrading routes as output grows keeps coming back. | 3–4 tiers |
| **Production tiers** | Later products need materials from several regions (alloys, electronics, propellant), so the world has to work as one. | 2–3 tiers above raw materials |
| **Side projects** | Smaller builds with lasting effects: a far-side observatory (better research from one subject), a polar power ring (no night at the poles), a fuel depot in orbit (cheaper launches to the next world). | 2–3 |
| **Events** | Impacts, solar storms and quakes that need repairs, and the chances they bring (a fresh crater with rich ground). | A handful, each with its own look |
| **Mastery** | Three stars for a world: self-sufficient through the night, every region linked, every side project built. Each star gives a small lasting bonus on every later world. | 3 stars |
| **Exports** | Supplying the next world from this one (fuel, components, rare metals) by rocket or mass driver, so an established world keeps working for the new one. | From the second world on |

With all of it, a world can hold another **15 to 25 hours** for players who stay, and the game runs out of things to
do later than it runs out of revision. The simulator's virtual players get a "stays on" profile to check that the
extra content never feels like padding: the same fun checks apply to it as to the main path.

## The balance simulator

The current `BalanceSim` is extended, so the game is tuned before you play it:

- **Virtual players** choose satellite strips, scan the strongest signals, sometimes drill and sometimes gamble,
  found outposts on the best deposits they've found, link them and build. Several kinds play it:
  - careful;
  - a gambler;
  - quick;
  - one who neglects logistics.
- **Many saves:** deposits differ per save, so every check runs across many seeds.
- **It checks:**
  - each world's great project lands inside the 35 to 45 hour target for a typical player;
  - nothing deadlocks;
  - the first mine is running within 30 minutes;
  - there's never a long stretch (over about 10 minutes of play) with nothing worth doing;
  - no single strategy is far better than the rest.
- The **balance log** keeps recording real play, as now, for tuning after you've played.

## Fun checks

On top of the numbers, every system is checked against the fun-first rules in this folder's README:

- a real decision comes up every few minutes;
- nothing takes more than two taps;
- there are rarely more than three alerts at once;
- every timer gives you something to look forward to, never just a wait.

## In short

- **The target:** 35 to 45 hours per world, always something to do.
- **The check:** the simulator and the fun checks, before you play.
