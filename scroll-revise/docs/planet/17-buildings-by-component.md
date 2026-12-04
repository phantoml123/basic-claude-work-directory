# 17. Buildings, part by part

## What it's for

Every building is made from components. Each component is modelled on its own, in the same detail as the approved
wall bay, and checked close up. The building is then assembled from them. Working one component at a time keeps the
focus on detail; sharing components between buildings keeps the colony in one language.

This document lists every component and what each Moon building is made of, in build order.

## How it works

- **A component** is one script, `tools/models/comp_<name>.py`, that builds the part at its own origin, at real
  scale, from the kit in `real.py` and the shared colours in `palette.py`. Options change its size and fittings
  (number of bays, tank height, insulated or bare).
- **Checking a component:** `tools/models/preview.py <name>` renders it close up on a patch of ground, by day and at
  night. I check each one before it goes into a building.
- **A building** is one script, `tools/models/bld_<name>.py`, that places components (each in its own frame, so
  boolean cuts and lights stay with it), shapes the ground around them, and renders the building for you: a
  three-quarter view by day, the same view at night, and a close-up.
- **Levels:** this round gives each building one full look. The four levels then come from the same components:
  fewer bays, tanks or wings at level 1, more at level 4.

## The shared library

Used by more than one building.

| # | Component | What it is |
|---|---|---|
| L1 | Wall bay ✓ | The approved 5 m slice of a main building: skirt and struts, service wall, dormer band, truss level, upper block |
| L2 | Wing end | Closes a main wing's section at each end: end wall following the section, corner piers, end windows, an airlock |
| L3 | Roof kit | What stands on a flat roof: air-handling boxes, vent stacks, small radiators, a walkway with railings, an antenna and a beacon |
| L4 | Service block | A one-storey chamfered block (skirt, service wall, cornice, flat roof with the roof kit): plant rooms, control rooms, annexes |
| L5 | Airlock and stairs | A personnel airlock with its lamp, steel stairs, landing and railings |
| L6 | Vehicle door | A tall segmented door in a heavy frame, with lamps, guide rails and a lit strip at its seals |
| L7 | Lamp mast | A lattice mast with floodlamp pairs and a red beacon |
| L8 | Pipe rack | Steel portal frames carrying pipes and a cable tray, with bends where it turns |
| L9 | Vertical tank | A domed cylinder held in ring frames on a skirt, with a ladder cage, top platform and nozzles; bare or in a dark insulating blanket |
| L10 | Horizontal tank | A cylinder with domed ends on saddles, with nozzles and a level gauge |
| L11 | Process column | A tall column with platforms, ladder cages and pipes |
| L12 | Silo | A cylinder on legs with a cone bottom, a top walkway and a conveyor head |
| L13 | Covered conveyor | A truss gallery with a curved cover, on trestles |
| L14 | Radiator wing | Dark fin panels on a steel frame, with headers and hinges |
| L15 | Berm | A regolith mound held by sloped retaining walls |
| L16 | Blast wall | Angled sintered panels with buttresses |
| L17 | Cable run | Cable trays on low posts, between buildings |
| L18 | Antenna mast | A mast with a dish, whips and a beacon |
| L19 | Rail track | A raised rail beam on sleepers and footings, for gantries |
| L20 | Rocket | The LT-4: a near-future lander on four legs (round plated body, nose cone, engine bells under a skirt) |

## The Moon's buildings

Each building's own components, then the shared ones it uses.

### 1. Outpost Hub

- **Main wing:** L1 bays along both long sides, L2 at both ends, L3 on the roof.
- **Tower** (new): a tall square tower with chamfered corners, window bands, ribs, a crown of antennas and beacons.
- **Tank group:** three L9.
- **Small process plant:** L4 with two L11 and an L8 to the main wing.
- **Landing strip** (new): sintered apron slabs, edge lights and L16 blast walls, with an L20 rocket.
- L5, L7.

### 2. Solar Array

- **Panel wing** (new): tall vertical panels on a torque tube, with frames and junction boxes.
- **Lattice mast** (new): a square lattice mast carrying the wing.
- **Slewing base** (new): a heavy drum turning on a sintered footing, with drive motors and a cable loop.
- L17 to a combiner box, and on to the nearest building.

### 3. Battery

- **Battery cabinet** (new): an armoured cabinet with doors, status lights and cable glands, and a radiator deck on
  its roof (in vacuum, vents and fans would cool nothing).
- **Cabinet canopy** (new): steel portals over a row of cabinets, carrying a shade roof, cable trays and downlights.
- **Cooling unit** (new): a coolant pump skid (pumps, heat exchanger, expansion tank, valves) feeding L14.
- L14 (two wings), L4 (control room), L17.

### 4. Fuel Cell

- **Fuel cell stack house** (new): a boxy plant with stack housings along it.
- L9 insulated pairs (oxygen, hydrogen), L8, L14 (small), L4.

### 5. Fission Reactor

- **Core building** (new): an octagonal heavy drum building with buttresses.
- **Turbine hall:** L4, long.
- L15 round the core, L14 large wings, L8, L7.

### 6. Fusion Reactor

- **Torus hall** (new): a low ring building with magnet bays.
- L15, L14, L4, L8, L7.

### 7. Regolith Bore and Ore Mine

- **Gantry bridge** (new): a truss bridge on end trucks running on two L19 rails over a cut pit.
- **Cutter mast** (new): a telescopic mast with an enclosed cutter head that glows cool white.
- **Process plant** (new): an open-fronted block with hoppers and screens.
- L13 to the plant, L11, L12.

### 8. Ice Miner

- **Dome** (new): a ribbed dome sealed onto the crater floor, frost on its skirt.
- L8 with insulated pipes, L9, L4.

### 9. Helium-3 Extractor

- **Processing gantry** (new): a gantry on L19 rails with a heated drum, glowing cool white inside.
- **Spoil chute** (new): returns processed regolith behind the gantry, in a ridge.
- A bucket wheel at the front; a hose reel paying out into a trough along the rail to the gas plant (L4).

### 10. Smelter

- **Kiln** (new): a long rotary kiln on tyre rollers in frames, its ends glowing.
- **Slag heaps** (ground shaping).
- L13, L4, L14.

### 11. Water Plant and Fuel Refinery

- **Vent stack** (new): a tall stack with platforms, frost at its top.
- L9 and L10 farms with level gauges, L8, L11, L4.

### 12. Assembler

- **Hangar** (new): a large ribbed hangar body.
- **Gantry crane** (new): an overhead crane on rails beside the hangar.
- **Robot arm** (new): a heavy industrial arm on a pedestal.
- L6 (lit), L4.

### 13. Storage Silo and Vault

- **Stockyard heaps** (ground shaping) between silos.
- **Vault** (new): a low armoured block with lit slots.
- L12, L13.

### 14. Launch Complex

- **Launch platform** (new): a rectangular platform over a flame trench.
- **Service tower** (new): a lattice tower with swing arms and a crew walkway.
- L20 (taller variant), L9 propellant tanks, L16, L7.

### 15. Survey Hangar

- **Opening hangar** (new): a hangar whose roof leaves open for drones.
- **Scan drone** (new): a small drone on the hangar floor.
- L18 antenna farm, L4.

### 16. Hopper Port

- **Cargo container** (new) and **jib crane** (new).
- **Hopper** (new): a small cargo rocket on legs.
- The landing strip from the Outpost Hub, L16.

### 17. Mass Driver

- **Coil segment** (new): a ring coil section of the track.
- **Track pylon** (new): the pylons that carry the track up a gentle slope.
- **Capsule loader** (new): the building at the track's foot.
- L4 power buildings, L14.

## Scripts

Every building has its script in `tools/models/`; its new components are beside it.

| Building | Script | New components |
|---|---|---|
| Outpost Hub | `bld_outpost_hub.py` | `comp_tower`, `comp_tank`, `comp_column`, `comp_pipe_rack`, `comp_service_block`, `comp_roof`, `comp_wing_end`, `comp_airlock`, `comp_rocket`, `comp_blast_wall`, `comp_lamp_mast`, `comp_landing_strip` |
| Solar Array | `bld_solar_array.py` | `comp_slew_base`, `comp_solar_mast`, `comp_panel_wing`, `comp_cable_run` |
| Battery | `bld_battery.py` | `comp_battery_cabinet`, `comp_cabinet_canopy`, `comp_cooling_unit`, `comp_radiator_wing` |
| Fuel Cell | `bld_fuel_cell.py` | `comp_fc_stack` |
| Fission Reactor | `bld_fission.py` | `comp_core_building`, `comp_berm` |
| Fusion Reactor | `bld_fusion.py` | `comp_torus_hall` |
| Regolith Bore / Ore Mine | `bld_regolith_bore.py` | `comp_rail_track`, `comp_gantry_bridge`, `comp_cutter_mast`, `comp_process_plant`, `comp_conveyor`, `comp_silo` |
| Ice Miner | `bld_ice_miner.py` | `comp_ice_dome` |
| Helium-3 Extractor | `bld_he3_extractor.py` | `comp_he3_gantry` |
| Smelter | `bld_smelter.py` | `comp_kiln` |
| Water Plant / Fuel Refinery | `bld_water_plant.py` | `comp_htank`, `comp_vent_stack` |
| Assembler | `bld_assembler.py` | `comp_hangar`, `comp_vehicle_door`, `comp_goliath_crane`, `comp_robot_arm` |
| Storage Silo and Vault | `bld_storage.py` | `comp_vault` |
| Launch Complex | `bld_launch_complex.py` | `comp_launch_platform`, `comp_service_tower` |
| Survey Hangar | `bld_survey_hangar.py` | `comp_opening_hangar`, `comp_scan_drone`, `comp_antenna_mast` |
| Hopper Port | `bld_hopper_port.py` | `comp_hopper`, `comp_cargo_container`, `comp_jib_crane` |
| Mass Driver | `bld_mass_driver.py` | `comp_coil_segment`, `comp_track_pylon`, `comp_capsule_loader` |

The ground is shaped by `scene.py`: footprints levelled, rover tracks, terraced pits (the bore), scraped bands and
spoil ridges (the helium-3 gantry), heaps (slag, stockyards).

## Order

1. The framework: placing components, the shared palette, the preview and building scripts.
2. The Outpost Hub, then the other buildings in the order above. Shared components are made the first time a
   building needs them.
3. Each building is sent for your feedback as soon as it's done, while work goes on with the next.
