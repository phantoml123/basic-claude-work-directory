# 5. Buildings and production

## What it's for

Buildings turn the ground into a working colony. In the planet version a building's **place** matters as much as
its type:

- a mine has to sit on a deposit, and where on the deposit decides its grade;
- a solar tower wants a lit rim;
- a reactor wants room and a berm around it;
- everything needs flat-enough ground.

Buildings also need their inputs **at their outpost**, which ties production to logistics.

## Placing on real ground

- **Drag from the build tray** onto the terrain, as now. A see-through hologram of the building stands where it
  would go, blue-green where it fits and red where it doesn't. It turns in 45° steps, as now.
- **No pads.** Every building has its own footprint (rectangular or angular, never a circle) and stands on a
  foundation that fits the slope:
  - **Graded platform**: the ground is levelled with a cut on the high side and fill on the low side, faced with
    bricks. Used on gentle slopes.
  - **Adjustable piers**: steel legs of different lengths under a level frame, for steeper ground up to the
    building's limit. You can see the legs lengthen down the slope.
  - **Berms**: heaped regolith round reactors and fuel tanks, for shielding and blast protection.
- **Slope limits** depend on the building: most need under 10°, tall towers and launch facilities under 5°,
  excavators and rovers' garages up to 15°. The hologram shows the slope under it and turns red past the limit.
- **Ground checks shown while dragging:**
  - a mine shows the deposit grade under it (from your survey estimate, as a fuzzy bar);
  - a solar tower shows how often that spot is lit;
  - a reactor shows its exclusion ring (nothing else within it).
- **Within a site, layout is free.** Pipes, conveyors and cables are laid automatically from each building to the
  nearest one that needs what it makes, and they're drawn in the world (pipe racks, conveyors, cable trays on low
  frames). There's no pipe-laying puzzle; the planning is in choosing sites and what each one does (documents 7
  and 8).

## Construction

- Placing a building **reserves** its materials from the outpost's store. If they're not all there, it waits,
  and the saving list and logistics orders can be told to bring them (document 7).
- **Construction drones** from the outpost's Drone Bay carry the materials to the site and build it. You can see
  them flying between the store and the site. More drones means more buildings going up at once.
- It **takes real time**: small buildings about 2 to 5 minutes, large ones 15 to 30 minutes, great projects hours
  in stages. You see it rise in steps:
  1. the ground is graded;
  2. the frame goes up;
  3. the panels go on;
  4. the lights come on.
- You can cancel and get the materials back, and reorder the queue.

## The Moon's buildings

The current game's buildings carry over and are remodelled (document 14). Some are new because of the new chains.
Rates are level 1, per minute, to be tuned. Levels multiply output as now (2.4×, 5×, 9×).

### Core
| Building | Does | Notes |
|---|---|---|
| **Outpost Hub** | Command, comms, a small store of each class, two construction drones | Founding an outpost places it (document 8) |
| **Drone Bay** | More construction and repair drones | |
| **Control Centre** | More outposts (part of the outpost limit), longer site radius | Researched |

### Power (document 6)
| Building | Does | Ground |
|---|---|---|
| **Solar Tower** | Tall vertical panels that turn to follow a low Sun: the best for the poles | Lit rims; under 5° |
| **Solar Field** | Rows of tilting panels: the best at low latitudes | Open, flat ground |
| **Battery Bank** | Stores power | |
| **Fuel Cell Plant** | Power from hydrogen and oxygen, giving back water | |
| **Fission Reactor** | Steady power from thorium; needs radiators and a berm | 1 km exclusion ring |
| **Fusion Reactor** | Big steady power from helium-3 (late) | Exclusion ring |
| **Radiator Array** | Sheds heat for reactors and refineries | Works best in shadow or at night |

### Extraction
| Building | Does | Ground |
|---|---|---|
| **Regolith Excavator** | Regolith, anywhere | Under 15° |
| **Ilmenite Mine** | An open pit that widens over time: ilmenite ore by grade | On an ilmenite deposit |
| **Ice Mine** | A heated dome over the crater floor that drives off the ice as vapour and freezes it back out | On an ice deposit, usually in permanent shadow: needs power brought in |
| **Helium-3 Harvester** | A huge crawler that roams the deposit, heating regolith and releasing its gases | Moves across a deposit on its own |
| **KREEP Mine** | Ore for thorium | On a KREEP deposit |
| **Deep Bore** | Ore from deep deposits (platinum-group metals) | On a deposit, slowly |

### Processing
| Building | In → out (level 1, per minute) | Notes |
|---|---|---|
| **Ice Plant** | 10 ice → 9 water | Filters out the carbon dioxide and other volatiles in polar ice |
| **Electrolyser** | 9 water → 1 hydrogen + 8 oxygen | Uses a lot of power |
| **Smelter** | 20 ilmenite ore + a little hydrogen → 6 metal + 2 oxygen + titanium slag | The hydrogen mostly comes back |
| **Titanium Refinery** | Titanium slag → titanium (slowly) | Rare material |
| **Sinter Works** | 20 regolith → 10 bricks | Power only; the spoil from mines can be used too |
| **Assembler** | 6 metal → 3 components | |
| **Fuel Plant** | 1 hydrogen + 6 oxygen → 7 rocket fuel | Liquefies; needs radiators |
| **Thorium Works** | KREEP ore → thorium | |

### Storage (document 4)
Stockyard, Silo, Tank Farm, Cryo Tanks (with cryocooler upgrade), Warehouse, Vault.

### Logistics (document 7)
Truck Depot, Rail Terminal, Pump Station, Hopper Port, Launch Complex, Relay Tower, Power Pylon.

### Survey (document 2)
Data Centre, Survey Hangar, Rover Garage, Drill Rig, Seismic Kit.

### The great project
**Mass Driver**: a 10+ km electromagnetic rail up a gentle slope near the equator, built in stages (document 9).

## How output is worked out

- An **extractor's output** = its base rate × the grade under it × a hardness factor, less a little for depth.
  The card shows the **grade it's working now**, which changes as it moves through the deposit (document 3).
- A **refinery** runs as fast as its inputs, power and output space allow, as now: the slowest of the three sets the
  pace, and its card says which.
- **Pause** and **Force on** stay as now: a refinery leaves a share of each input for you to build with unless
  forced on.
- **Priority** stays: when power is short, low-priority buildings switch off first.

## Levels, specialisations and finals (kept)

Every building keeps four levels:

- level 2 needs components;
- level 3 needs the building's rare material and a one-of-two specialisation;
- level 4 needs epic material for a strong final ability.

New buildings get theirs in the same spirit, for example:

- **Ilmenite Mine:** level 3 *Wide Pit* (works 50% more of the deposit at once) or *Selective Mining* (only the
  richest ground: higher grade, the deposit lasts longer).
- **Ice Mine:** level 3 *Cold Trap Dome* (no boil-off losses) or *Fast Thaw* (more ice, more power).
- **Solar Tower:** level 3 *Taller Mast* (lit more often at the poles) or *Dust Shield* (wears less).
- **Helium-3 Harvester:** final *Deep Sweep* (the deposit's grade counts double).

## Why it's interesting

- Where on a deposit to put a mine is a choice you can get right, with cores to guide you.
- Each building's need for the right ground, light and inputs means sites specialise, and links between them
  matter.
- Construction takes time and drones, so what you build first is a decision.
- Chains loop back: a smelter's oxygen makes fuel, mines' spoil makes bricks, and fuel cells give back water.

## On screen

- **Build tray** as now, with categories: Power, Extraction, Processing, Storage, Logistics, Survey, Special. Each
  shows its picture and price.
- **Building card** (tap a building):
  - its picture, name and level;
  - one status line ("Running", "Waiting for ore", "No power", "Store full");
  - its inputs and outputs as icons with rates;
  - for extractors, the grade bar and tonnage left;
  - Upgrade, Pause, Priority and Move.
- **Construction**: a ring round the building fills as it goes up, and the drones are visible doing the work.

## Ties to the other parts

- Ground, slope and light: document 1. Deposits: document 3. Materials: document 4.
- Power and radiators: document 6. Bringing inputs and taking outputs away: document 7.
- Drones, wear and repairs, outposts: document 8. The look of every building: document 14.
