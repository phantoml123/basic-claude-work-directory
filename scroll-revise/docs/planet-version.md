# The planet version: whole worlds to colonise

A plan for the next big version of the game. The worlds stay the same and in the same order (the Moon, then Mercury,
Venus, Mars, and the rest of [roadmap.md](roadmap.md)), but each one becomes a **whole globe you can build anywhere
on**, and the game becomes about *where* you build and *how you move things around*, not just what you place next.
A playable demo of the Moon shows the idea (see the end).

## What changes

| Now | The planet version |
|---|---|
| One small circle of ground per world | The whole globe: orbit it, zoom in anywhere, found outposts wherever you choose |
| Every building makes its material from nothing ("drill" anywhere) | What's under the ground differs by region; you **survey** to find it and drill where it's rich |
| One stockpile per world | Each outpost has its own stock; materials have to be **carried** between outposts |
| Power is one number per world | Power is made where the light (or fuel) is, and has to reach where it's used; the night is real |
| Place a building, it pays for the next | Supply chains across the map: ore here, power there, the factory where the routes meet |
| Worlds are mostly the same game with a twist | Each world's geography decides its role; worlds trade what they're best at |

The rule "no layout puzzles" in roadmap.md is replaced: **where** you put things is now the main decision.
Everything else it lists still holds: revision drives everything, no idle play, no automation that plays for you.

## 1. The globe

- **Orbit zoom.** From orbit you see the whole world, lit by the Sun, with your outposts as small lights and your
  routes as thin lines across the surface. Pinch to zoom: past about 400 km up the view tilts towards the horizon and
  the buildings show their detail. Drag to fly over the ground. Tap an outpost or a route to manage it.
- **Scale.** The Moon is 3,474 km across. Buildings are drawn far bigger than life, about 20 km across, so that from
  orbit you can just make them out: a base is a small cluster of shapes and lights on the globe, visible but not
  big. You zoom in to manage and out to plan. An outpost's site is about 280 km across.
- **Real geography.** Each globe is the real world: the Moon's maria, highlands and polar craters, Mercury's Caloris
  basin, Mars's Tharsis volcanoes and Valles Marineris. In the app the maps come from NASA's public data (LRO for the
  Moon, MESSENGER for Mercury, Magellan for Venus, MOLA for Mars), so what you learn about the worlds is true.
- **Outposts.** You found an outpost anywhere (a landing pad and a hub). It gives a **site** about 140 km around it
  where its buildings go, and its own store. Founding one far away means flying the kit there, which costs fuel by
  distance. Bigger hub levels give a bigger site and store.

## 2. Finding what's under the ground

Each world has **resource fields**: background levels by terrain (titanium-rich ilmenite in the dark maria, water ice
in craters that never see the Sun) and hidden **deposits**, rich patches 50 to 150 km across.

1. **Orbital survey** (one per resource, paid in research): a sweep that shows a blurred map of where a resource is
   likely, and counts its signals by region. It tells you where to look, not where to drill.
2. **Survey probes**: tap a spot to drop a probe. It maps about 150 km around it exactly and pins any deposit it
   finds, with its richness. Probes cost research, so you choose where to look; mapping a region with few probes
   is a skill.
3. Later, a **survey rover** maps a site in full detail, and deep scans find the rare deposits (platinum, the epic
   materials).

Deposits are big but **finite**: a rich one lasts many hours of play, then thins. The base has to grow and move
over time. A drill's output is set by the richness under it, so the same building can be great or useless depending
on where you put it.

## 3. Making things

Chains, with each step a building in a site:

- **Raw:** ice (polar craters), ilmenite ore (maria), regolith (everywhere), helium-3 (mare regolith, low), KREEP
  rare earths (Oceanus Procellarum).
- **Refined:** metal and oxygen (smelter, from ore), water then fuel (electrolyser, from ice), silicon (from
  regolith), titanium (from rich ilmenite only).
- **Made:** components (fabricator: metal + silicon), then the advanced parts each world's great project needs.

The buildings carry over from now (drill, ice miner, smelter, assembler, battery, solar, fusion, launch pad...),
remodelled, but each now **needs the right ground** (a drill on a deposit) or **the right light** (solar), and each
**needs its inputs delivered** to its outpost. Specialisations and levels stay.

## 4. Power and night

- Power is made and stored **per outpost**. Buildings without enough power slow down (a brownout, shown in amber).
- **The Moon's night lasts 14 Earth days** (a few minutes of play). An equatorial outpost needs batteries, fuel cells
  or power sent from elsewhere. The crater rims near the south pole see the Sun almost all the time, but the crater
  floors next to them never do: that's where the ice is. So the classic lunar base is a solar farm on a rim, ice
  drills in the dark floor and a power line between them, which is real lunar planning.
- **Power lines** carry power between outposts, losing a little per 100 km.

## 5. Moving things: the routes

Routes join outposts and carry one material each way, as you set them. What makes logistics interesting is the
trade-off between them:

| Route | Cost | Carries | Range | Catch |
|---|---|---|---|---|
| Rover track | cheap (metal) | slowly, a few loads a minute | up to ~300 km | slow and short |
| Maglev rail | expensive (metal + components per km) | a lot | any distance on the ground | big up-front cost |
| Ballistic hopper | a pad at each end | a fair amount | anywhere on the globe | burns fuel per load, by distance |
| Power line | metal per km | power | any | loses some power per 100 km |
| Later: pipeline, orbital tether, launch loop | | | | |

- Routes are drawn on the globe as lines with cargo moving along them, coloured by what they carry. A route that's
  full shows red; an outpost waiting for something shows it, so the bottleneck is visible from orbit.
- Every outpost has a store size, so you plan depots and hubs where routes meet.
- Routes wear and can be cut by events (meteor strikes on the Moon, storms on Mars), so a network with a second
  path is sturdier.

## 6. Each world plays differently

- **The Moon:** learn the loop. Ice and power at the south pole, titanium and helium-3 in the maria, and the long
  night between. The great project, the **Mass Driver**, has to stand near the equator (where launches go best),
  so everything has to reach it.
- **Mercury:** a day 176 Earth days long, so the hot dayside and the frozen nightside move only slowly. Huge solar
  power on the day side but buildings overheat; outposts near the **terminator** (the edge of night) or in polar
  craters do best, and a slow terminator-following route network moves with the Sun. Rich in metals.
- **Venus:** the bases are floating platforms at 55 km, carried around the planet by the winds every 4 days. They
  **drift over the surface**: a dredge can only drop its cable to a deposit while its platform is above it, so you
  plan when and where, and platforms meet to trade as they pass.
- **Mars:** dust storms are **weather systems that move across the globe** (seen from orbit), covering solar
  outposts as they pass. Water ice lies in mid-latitude glaciers, carbon dioxide is everywhere (fuel), and Olympus
  Mons and the equator are the best launch sites.
- **Between worlds:** each world is best at something (the Moon at fuel and helium-3, Mercury at power and metals,
  Venus at carbon, Mars at computing), so trade between them matters more, as roadmap.md already plans: it stays
  optional, but a planet set up for one job pays off.

## 7. Revision still drives it

- Research from cards pays for technology, surveys, probes and outposts, as now; materials come from the bases.
- **No idle play:** time on the bases passes only while the game is open.
- Sessions between Shorts are short, so the base has to be **readable at a glance**: an alerts list (no power,
  store full, route blocked, deposit running out) and one tap to jump to each problem.

## 8. Why it's more fun

- **Real decisions.** A rich ore deposit far from power, or a poor one next to the solar farm? One big hub or many
  small outposts? Rail now or hoppers burning fuel?
- **Discovery.** Surveying and probing is exploring: you don't know what's under the ground until you look.
- **Growth with a shape.** The network spreads over the globe in a pattern that's yours; zooming out shows your
  whole civilisation.
- **Problems that are fun to solve.** Bottlenecks, the night, a deposit running dry, a storm: each with a fix you
  plan for.
- **Each world feels different** because its real geography and physics set the rules.

## 9. The look

Sci-fi but realistic: what a real base would look like in 50 years, the way NASA's concept art and hard sci-fi do it.
Modular hab and process modules, white and grey panels with gold foil insulation, radiator fins, regolith berms
around reactors, landing pads with blast walls, cable trays and pipes, small warning lights, true proportions and
no cartoon shapes. Lit only by the Sun (hard shadows) and their own lights. From orbit the buildings are small but
visible shapes with their lights, and an outpost has a small label; the detail shows as you zoom in. The UI keeps the game's console style (dark glass, cyan lines),
with orbital readouts: altitude, latitude and longitude, local time of day.

## 10. Building it in the app

1. **Globe renderer** (Filament): a cube-sphere planet with a terrain shader (real maps plus fine detail),
   an orbit camera that tilts as it zooms, instanced buildings with levels of detail, route lines with moving cargo,
   overlays for resource maps.
2. **Simulation:** outposts, deposits and their richness, routes with capacity, per-outpost power and stores.
   The engine (`GameEngine`) moves from one store per world to one per outpost.
3. **UI:** survey mode, outpost panel, route builder, alerts list. Study, the tech tree and the system map stay.
4. **Models:** a new set in the realistic style from the Blender pipeline (`tools/models`).
5. **Saves:** a current base becomes the first outpost at Shackleton crater, with its buildings and stock.
6. **Balance:** `BalanceSim` gets virtual players who survey, expand and route, to keep the ~600 h target.

Order: the Moon first (it teaches the loop), then Mercury, Venus and Mars each with their own globe and rule, then
the rest of the roadmap.

## The demo

`demo/planet-moon.html` is a playable web demo of the Moon. It covers orbit zoom, orbital survey and probes, hidden
deposits, outposts and buildings, power with a real day and night, and rover, rail, hopper and power routes with
cargo moving along them. Its goal is the Mass Driver, built near the equator. It's a sketch of how it plays, made to
try the feel before rebuilding the app around it: the models and numbers are placeholders.
