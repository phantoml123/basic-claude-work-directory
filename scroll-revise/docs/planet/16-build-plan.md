# 16. Building it

## How the game is put together

### Map data for each world

- **Real data:** height, surface picture, polar sunlight and the broad resource regions, prepared from NASA's public
  data into compact tiles.
- **Size:** about 15 to 25 MB per world. Each world's data **downloads when you first reach it**, like the AI model,
  so the app doesn't grow much.

### The simulation

Plain Kotlin, with no rendering, so it can be unit-tested and run by the balance simulator.

| Part | Does |
|---|---|
| **Globe** | Height, slope and sunlight at any point; deposits (placed per save from the seed) |
| **Survey** | Satellites and their strips, signals, scans, test drills, discoveries |
| **Outposts** | Each outpost's store and power |
| **Buildings** | Production, levels and wear, as now, per outpost |
| **Links** | Paths over the terrain, levels, capacity, cuts and repairs |
| **Supply** | Automatic supply: what each outpost needs, from where, by priority and the Share/Keep/Gather settings |
| **Events** | Night, impacts, storms and each world's own |
| **Research** | Unchanged: research materials, tech tree, Study, overclock and crates |
| **Saves** | Everything above. **Old saves carry over**: your current Moon base becomes Shackleton Base, with your buildings, research and tech kept. |

### The renderer (Filament, as now)

- **Terrain:** the globe as a cube of tiles that split as you get closer and merge as you pull away, built in the
  background from the real data plus generated detail; shadows from the Sun.
- **The camera** that always turns round the point you're looking at, tilts as you descend and never goes into the
  ground (document 1).
- **Buildings** as instanced models with three levels of detail, links drawn onto the terrain, vehicles, lights, and
  the layers (survey, network, power) painted onto the terrain.
- **Air** for Mars and Venus.

### The screen

The current Compose console, with the new cards and flows (document 13).

### Phone budget

- At least 30 fps on mid-range phones, 60 on recent ones.
- Memory and battery kept in check by limiting how many terrain tiles and detailed buildings are drawn at once.

## The order it's built in

| Phase | What | You see |
|---|---|---|
| **0. Prove the risky parts** | Terrain and camera on the phone (the Moon's globe, zooming to the ground). The style test of three buildings. The survey loop running in the simulator. | Renders and a test build to try the camera and the look, before anything else is built on them |
| **1. A playable Moon** | The globe, camera and terrain; outposts; buildings on deposits; the survey loop; power; roads and hopper links; automatic supply; the new screens; old saves carried over | A build you can play from Shackleton through your first few outposts |
| **2. The whole Moon** | All the Moon's buildings, rail, events, the Mass Driver, balance | The Moon from start to Mercury, tuned |
| **3. Mercury, Venus, Mars** | Each world's twist, buildings and data | The whole current game on globes |
| **4. Later worlds** | Ceres onwards, as roadmap.md | |

## Testing

- **Unit tests** for the simulation: survey, supply, links, power and saves.
- The **balance simulator** across many seeds (document 15).
- **Screenshot tests** for the new screens, as now.
- **On-phone checks** of frame rate and memory at each phase.
- The **balance log** in real play.

## Risks and how they're handled

| Risk | Handling |
|---|---|
| Terrain too heavy for phones | Prove it first (phase 0); fewer, coarser tiles if needed |
| The app gets too big | Per-world downloads |
| The game gets complicated again | Every new mechanic must pass the README's fun-first rules and have an "In short" that fits in three lines |
| Art takes too long | The shared kit of parts; your approval of the style before making the rest |
| Old saves break | Carry-over tested on real saves before release |

## In short

- **First:** prove the terrain, camera and look on your phone.
- **Then:** a playable Moon, then the whole Moon, then the other worlds.
- **All along:** tested, simulated and checked against the fun-first rules.
