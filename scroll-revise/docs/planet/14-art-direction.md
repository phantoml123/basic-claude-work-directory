# 14. The look

## What it's for

The colony should look like a real one from the future: industrial, functional and full of detail, not cartoonish.
The direction takes its cue from Elite Dangerous's surface settlements and industrial architecture (heavy modular
structures, angular armour, hazard markings, lights everywhere) and from NASA's realistic base concepts (radiators,
regolith berms). It uses its own designs, not copies.

What you've asked for so far:

- **No orange**, anywhere. A new style means new shapes, not new colours.
- **No panels:** surfaces are plain. The detail is in the structure (frames, trusses, tanks, pipes, stairs, lit
  interiors), as in the reference you sent: a lunar industrial base with a tall dark tower whose open, X-braced
  front shows lit floors, a long raised deck with a truss along it, tanks, pipes, a big painted letter on a light
  panel, red warning lights on the tops.
- **Sci-fi machines, not building-site ones:** no bulldozers, excavators or tracked crawlers; machines are gantries,
  rails, masts and enclosed heads.
- **Rockets, not spaceships:** see "Vehicles" below.

## The building language

Every building is made in three layers of detail, so it reads from far away and rewards zooming in:

1. **Big shapes:**
   - chunky modules: angular, chamfered blocks;
   - hexagonal and octagonal plans;
   - cylinders held in ring frames;
   - sloped armour panels;
   - tall masts and trusses.

   Heavy and purposeful, never rounded or toy-like.
2. **Middle detail:**
   - open fronts: a steel frame (X-braced, or window mullions) over lit floors, with lamps and equipment inside;
   - ribs and braces;
   - access hatches and doors;
   - stairs, walkways and railings (for scale);
   - pipe runs and cable trays between parts;
   - radiator fins;
   - airlocks;
   - loading bays.
3. **Fine detail:**
   - vents and grilles;
   - bolts;
   - small antennas;
   - warning lights;
   - hazard chevrons;
   - painted ID codes ("SHK-02");
   - arrows;
   - the colony's own emblem (invented, no real brands);
   - weathering: dust settled on lower surfaces, scorch marks by engines.

## Materials and colour

- **Structure:** plain dark grey blocks with a few large light-grey faces carrying big painted ID marks ("01",
  "ORE 02"); dark steel frames and trusses; white tanks and process columns.
- **Insulation:** dark grey blankets on cryogenic tanks, sensors and some modules (no gold foil).
- **Lit interiors:** soft warm-white light from inside (not orange), floors and equipment seen through the frames.
- **Markings:** pale grey and black hazard stripes, pale ID codes.
- **Lights:** cool white floodlights, blue-white edge lights, red and green navigation lights.
- **Category accents:** only as small lights and thin stripes, in cool colours (white, cyan, blue, green,
  violet). Never orange, amber or copper.
- **The ground around buildings:** levelled regolith, compacted tracks, dust, spoil heaps by mines.

## Vehicles: rockets, not spaceships

Craft are near-future rockets, not science-fiction ships:

- round plated bodies, a nose cone, engine bells under a skirt, landing legs;
- they stand upright on pads, beside a lattice service tower with a crew walkway;
- no wings, wedge hulls, cockpit canopies or engine pods.

The Outpost Hub's pad shows one (the LT-4 lander).

## No pads

Buildings stand straight on the terrain:

- on **levelled ground** cut into the slope;
- or on **steel legs** of different lengths on steeper ground.

There are no circular pads. Landers and hoppers set down on cleared, marked landing strips with blast walls,
rectangular and angular like everything else.

## Lights

The two-week lunar night is half the game on the Moon, so lighting matters:

- **Floodlights** pour pools of light onto the ground around buildings and along roads.
- **Light strips** and glowing windows outline the buildings, and **beacons** blink on masts.
- **Vehicles** carry headlights, so trains and trucks trace the network at night.
- From orbit, a base on the night side is a cluster of lights; on the day side, small but visible shapes.

## Scale

- Buildings are designed at real-world scale, with doors, stairs and railings that make sense.
- On the globe they're drawn **far bigger than life** (about 20 km) so you can just see them from orbit. Up close,
  the ground's small detail (rocks, small craters) is scaled to match them, so the scene still looks right.

## Levels and life

- Each of the four levels **looks different**, as now: bigger, more modules, more detail.
- **Moving parts work**, as now:
  - drills turn;
  - wheels dig;
  - robot arms pick and place;
  - solar arrays track the Sun;
  - radar dishes sweep;
  - doors open for vehicles.
- **Construction** has its own look: drones bring parts, frames go up, panels close in, lights come on.

## From far to near

| Distance | What's drawn |
|---|---|
| Orbit | Small silhouettes and lights; outposts' names and role icons |
| Approach | Simplified models with their lights; vehicles as moving lights |
| Close | Full detail, with normal maps for the fine detail, shadows, working parts |

## The Moon's buildings, in a line each

| Building | Look |
|---|---|
| Outpost Hub | A tall command tower with an open, lit, X-braced front, a raised operations deck with a glazed control room, tanks and a small process plant, a marked landing pad with a rocket and blast walls beside it |
| Solar Array | Tall vertical panels on a lattice mast, turning on a heavy base; cable trays to the hub |
| Battery | Rows of armoured cabinets with status lights and cooling vents |
| Fuel Cell | Gold-foiled tank pairs feeding a boxy plant with pipework |
| Fission / Fusion Reactor | A heavy core building inside a regolith berm, radiator wings, warning markings |
| Regolith Bore / Ore Mine | A truss gantry bridge on two rails over a cut pit, a telescopic mast with a glowing cutter head, a covered truss conveyor to a process plant (an open-fronted block, process columns, silos) |
| Ice Miner | A dome sealed onto the crater floor, frost on its skirts, insulated pipes out |
| Helium-3 Extractor | A rail-mounted processing gantry sweeping a strip of regolith, its heated drum glowing cool white inside |
| Smelter | Long kilns in frames, glowing ends, conveyors and slag heaps |
| Water Plant / Fuel Refinery | Tank farms with level gauges, pipe racks, frost and venting |
| Assembler | A hangar with a gantry crane and robot arms visible through a lit bay door |
| Storage Silo / Vault | Stockyard heaps and silos; the vault a low armoured block with lit slots |
| Launch Complex | A service tower and a rocket on a rectangular launch platform with a flame trench |
| Survey Hangar | A hangar with a roof that opens for drones, an antenna farm |
| Hopper Port | A marked landing strip with a blast wall, a crane and a cargo apron |
| Mass Driver | A long elevated track of coils running up a gentle slope, power buildings along it, a capsule loader at its foot |

## How it's made

- The existing Blender pipeline (`tools/models`) gets a new **kit of detailed parts**:
  - panels, vents, pipes, trusses, stairs, railings;
  - lights, decals, foundations.

  Each building is assembled from the kit, so everything shares one language.
- Fine detail is baked into **normal and ambient-occlusion maps**, keeping the polygon count phone-friendly.
- Materials are proper metal and roughness PBR, lit by the sun and an environment map, so metal looks like metal.
- **You approve the style first:** three buildings (the Hub, the Ore Mine and the Solar Array) are made and rendered
  as preview sheets in daylight and at night. You approve or redirect them before the rest are made.

## In short

- **The goal:** a believable future colony you want to zoom in on.
- **The rule:** one shared industrial language, readable from orbit, detailed up close.
- **The check:** your approval of the first three buildings before the rest.
