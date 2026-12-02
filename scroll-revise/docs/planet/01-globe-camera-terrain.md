# 1. Globe, camera and terrain

## What it's for

You see the whole world as a real globe, and you can fly from orbit down to the ground anywhere on it and back up.
Up close, the terrain looks real: the actual craters, ridges, slopes and shadows of that place. The ground matters
to play: slopes limit what you can build and where roads go, and shadows decide where there's power and where
there's ice.

## The terrain

### Real data for the big shapes

Each world is built from NASA's public data:

| World | Height map | Surface picture | Extra |
|---|---|---|---|
| Moon | LRO's laser altimeter (LOLA) | LRO's wide-angle camera mosaic | Polar sunlight maps (how often each spot is lit), permanently shadowed regions |
| Mercury | MESSENGER's altimeter and stereo models | MESSENGER mosaic | Radar-bright polar craters (ice) |
| Venus | Magellan's radar altimeter | Magellan radar mosaic (the only view of the surface) | Cloud layers on top |
| Mars | MGS's laser altimeter (MOLA) | Viking and THEMIS mosaics | Dust-storm seasons, ice-rich ground |

These give the real shapes down to about 1 km. You'll recognise Shackleton crater, the dark maria, Olympus Mons and
Valles Marineris because they're the real ones.

### Detail beyond the data

Closer than 1 km the game adds detail that follows the same statistics as the real surface:

- smaller craters, down to tens of metres, in the right numbers for the ground's age (more on old highlands, fewer
  on young maria);
- boulders around fresh craters;
- rough and smooth ground;
- on Mars, dunes and dust;
- on Mercury, long cliffs (lobate scarps).

It's generated from a fixed seed per patch of ground, so the same place always looks the same, and the simulation
uses the same heights as the picture.

### What the ground does in the game

- **Slope.** Every point has a slope. Buildings need flat-enough ground (most need under 10°; see document 5), and
  roads and rail need gentle grades (document 7). Steep crater walls are no-go.
- **Sunlight.** Near the poles the Sun skims the horizon, so the terrain's shadows decide which spots are lit. The
  Moon's real polar sunlight maps are used: Shackleton's rim is lit about 90% of the time, and its floor never.
- **Temperature.** It follows from sunlight. Permanently shadowed floors are about −230 °C, which matters for ice and for
  machines (document 9).

### How it's drawn

- The globe is a cube with each face split into a tree of tiles, the "quadtree". Tiles split as you get closer and
  merge as you pull away, so there's always about the same amount of detail on screen.
- Each tile has its own height and normal maps, made from the real data plus the extra detail, in the background
  as you fly.
- Sunlight casts real shadows. From orbit, the Moon's terminator and the long polar shadows show. Up close, your
  buildings cast shadows on the ground and the terrain shadows them.
- Lighting is tuned for each world:
  - **The Moon and Mercury:** the airless soil's flat, bright full-phase look; pitch-black shadows lit only faintly
    by Earthshine.
  - **Mars:** a thin, dusty sky that reddens the light.
  - **Venus:** looking down from the platforms you see only the cloud deck; the surface shows through radar
    (document 9).

## The camera

One continuous camera. No mode switches and no jumps, just three ranges that blend into each other.

| Range | Height above ground | How it looks | Dragging does |
|---|---|---|---|
| **Orbit** | above ~1,500 km | The whole globe, straight on | Turns the globe (it never flips at the poles) |
| **Approach** | ~1,500 km to ~40 km | The view tilts gradually towards the horizon as you descend | Moves you over the ground |
| **Surface** | under ~40 km | Tilted up to ~70°, horizon and sky in view, buildings in detail | Moves you over the ground |

The demo's tilt didn't work because it swung the camera around the wrong point. The real camera works like this:

- **It always looks at a point on the ground** (the point in the middle of the screen). The camera is placed from
  that point: its distance, how far it's tilted (pitch) and which way it faces (heading). Changing the tilt turns
  the camera *around that point*, so the ground you're looking at stays put.
- **The tilt follows the height** by default (straight down from orbit, tilted near the ground). You can override it
  with a two-finger drag up or down, and it eases back as you zoom out.
- **Pinch zooms towards your fingers**, not the middle of the screen, so you can zoom straight into a crater.
- **Dragging keeps the ground under your finger**, at any height. A flick carries on and slows down.
- **Two-finger twist turns the heading.** A compass in the corner shows north; tap it to face north again.
- **The camera never goes into the ground.** It stays a little above the terrain under it and in front of it, so
  you can fly low along a valley.
- **Double tap** zooms in to that spot. Tapping an outpost from orbit flies you there (a smooth arc, about a second
  and a half). A small **orbit** button flies you back up.

## Seeing the data on the globe

The globe can show one layer at a time, picked from a small switch on the side of the screen:

- **Terrain** (default);
- **Survey** (your maps: document 2);
- **Network** (outposts, routes and what's moving: document 7);
- **Power and light** (sunlight and where power flows: document 6).

Layers are drawn onto the terrain in the shader, so they follow the ground, and they fade out close up where
the buildings take over.

## In short

- **You decide:** where to look and how close to go.
- **The game does:** real terrain at every distance, the tilt as you descend, keeping the camera out of the ground.
- **You never:** fight the camera. It always turns round what you're looking at.

## Ties to the other parts

- Surveying draws its signals and deposits on the terrain (document 2).
- Placing buildings and routes reads slope and sunlight from here (documents 5 and 7).
- Events show on the globe:
  - Mars's dust storms move across it;
  - impacts flash and leave fresh craters;
  - Venus's platforms drift over it (document 11).
