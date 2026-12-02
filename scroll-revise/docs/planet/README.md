# The planet version: the full plan

The next big version of the game. The worlds stay the same and in the same order (the Moon, then Mercury, Venus,
Mars and the rest of [../roadmap.md](../roadmap.md)), but each becomes a **whole globe you colonise**: you find what's
under the ground, choose where to build, and move materials and power between your outposts. Building a good base
takes planning, and each world's real geography decides what it's good for.

This folder plans **every part of the game** before any of it is built, so no part gets skipped and ends up dull.
Each document covers one system: what it's for, how it plays, the decisions it gives you, how it looks on screen,
and how it ties into the others.

## Fun first: interesting choices, simple controls

The game should be rich to play but never complicated for the sake of it. Every system follows these rules:

- **Depth comes from decisions, not from operating things.** Where to build, what to look for, what to link, what
  to risk. The game does the operating: satellites fly themselves, drones scan by themselves, trucks drive
  themselves, supplies route themselves.
- **Every action is one or two taps** (or a drag on the globe).
- **What you see is what you get.** No hidden ranges or fiddly maths: a 3-star deposit is a 3-star deposit.
- **No busywork.** You never have to draw paths, tune instruments, manage individual vehicles or fill in forms.
- **Something is always on its way** (a strip being mapped, a scan, a building going up, a train), so short
  sessions between cards always have something to check.
- **The world shows how things are going** (heaps, tanks, trains, lights). Numbers are one tap away.

Each document ends with what you decide, what the game does for you, and what you never have to do.

## The documents

| # | Part | What it covers |
|---|---|---|
| 1 | [Globe, camera and terrain](01-globe-camera-terrain.md) | Real terrain from NASA data, zooming from orbit to the ground, the tilt, controls |
| 2 | [Surveying](02-surveying.md) | Finding resources: satellites that map a strip at a time, scan drones, test drills, discoveries |
| 3 | [Geology and deposits](03-geology-deposits.md) | Where resources really are on each world, what a deposit is, how it runs out |
| 4 | [Materials](04-materials.md) | Every material, how it's stored, how you see it in the world and on screen |
| 5 | [Buildings and production](05-buildings-production.md) | Placing on real ground, construction, extraction, refining chains, levels and specialisations |
| 6 | [Power](06-power-heat.md) | Making, storing and moving power; the night |
| 7 | [Logistics](07-logistics.md) | Roads, rail, hoppers and power lines; automatic supply; bottlenecks |
| 8 | [Outposts and expansion](08-outposts-expansion.md) | Founding outposts, sites, construction drones, wear and repairs |
| 9 | [The worlds](09-worlds.md) | The Moon, Mercury, Venus and Mars in detail, and how the later worlds fit |
| 10 | [Research and revision](10-research-revision.md) | Bits, Sparks and Proofs, the tech tree, Study, overclock and crates (kept as they are) |
| 11 | [Events and hazards](11-events-hazards.md) | What goes wrong on each world, the warning, and the fix |
| 12 | [Between worlds](12-interplanetary.md) | Each world's role, launch sites, trade, relays, asteroids and epics |
| 13 | [The screen](13-ui.md) | A simple UI like the current game's: what's shown, what's one tap away, every flow |
| 14 | [The look](14-art-direction.md) | Realistic sci-fi buildings with lots of detail, terrain, lighting, levels of detail |
| 15 | [Progression and balance](15-progression-balance.md) | What you do in hour 1, 5, 20 and 40 on each world; targets; the balance simulator |
| 16 | [Building it](16-build-plan.md) | How it's made in the app: renderer, simulation, data, saves, phases, tests, risks |
| 17 | [Buildings, part by part](17-buildings-by-component.md) | The component library and what each Moon building is made of |

## The rules this version keeps

From the current game and roadmap.md, unchanged:

- **Revision drives everything.** Research (Bits, Sparks, Proofs) comes only from answering cards. No building or
  tech makes revision worth more. Guessing earns nothing.
- **Real time, only while the game is open.** Nothing is made while it's closed, and there is **no speed-up**.
  Long jobs (a satellite's mapping, a drill core, a rail line) take real time, which is why there's always something
  to come back to between cards.
- **The research system and tech tree stay**: the three research materials, one shared pool, the circular tree,
  four building levels, specialisations at level 3, final levels with epic materials, overclock and supply crates.
- **Rarities stay**: common, rare (titanium, lithium, platinum and each world's own) and epic (from asteroids).
- **Each world has its own subject, its own limits and its own great project.** The relays, asteroids and the
  system map stay.
- **The UI stays a simple console**, like the current game: a few readings at the top, alerts only when something
  needs you, Study, Build and Research at the bottom. Detail is one tap away, never all on screen.

## What changes

- The base is no longer a circle of open ground: it's the **whole globe**, and you choose where every outpost goes.
- **Resources are somewhere.** You have to find them, and finding them is a game of its own (document 2).
- **Each outpost has its own store and power.** Materials and power have to be carried between outposts
  (document 7), so where you build decides how hard the logistics is.
- **Buildings stand on real terrain** with foundations that fit the slope: no pads. They're realistic sci-fi,
  with lots of detail (document 14).
- The old rule "no layout puzzles" is replaced: *where* you put things is now the main decision. Within a site,
  layout stays free (no pipe-laying puzzle); the planning is in choosing sites, what each one does, and how they're
  connected.

## The demo

`demo/planet-moon.html` was a quick sketch to try the globe and zooming. Most of its mechanics are placeholders
and **not** this design:

- its one-tap survey;
- its busy panels;
- its speed buttons;
- its pads;
- its simplified research;
- its building look.

This folder is the design.

## Questions to settle before building

These come up in the documents. Each has a suggested answer, which the plan follows unless you say otherwise.

1. **Within a site, is layout free?** Suggested: yes. Pipes, conveyors and cables are laid automatically, and
   planning happens between sites (document 5).
2. **How many outposts?** Suggested: two at the start, more through research, up to about eight per world
   (document 8).
3. **Real map data size.** Suggested: about 15 to 25 MB per world, downloaded when you first reach that world, like the
   AI model (document 16).
4. **Portrait or landscape?** Suggested: portrait as now, with the globe filling the screen (document 13).
